package com.exiledradio.cavesandcliffsbackport.terrain;

import com.exiledradio.backportcore.structure.DecorationRegion;
import com.exiledradio.backportcore.structure.StructureSteps;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Decorator;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Marks;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Region;
import com.exiledradio.cavesandcliffsbackport.terrain.core.XoroRandom;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Data packs' structures in the 1.18 terrain, built where 26.4 builds them: at the start of their decoration step,
 * before that step's features (Backport Core's {@code StructureSteps.stamp}). A house is there when the trees are
 * planted, so none grows inside it, and the snow falls on its roof.
 *
 * <p>The terrain core's chunks hold codes, not 1.12 states. A block the core has a code for keeps it, so features
 * know the structure's dirt and logs; every other state (with its water and its tile entity's data) gets one of the
 * codes from {@link BlockCodes#RESERVED} up, which this world keeps in {@code structure_blocks.dat}: held chunks and
 * the decoration journal hold codes, so a code is on disk before a chunk holds it, and never changes its meaning.
 *
 * <p>Used only by the thread that decorates and writes chunks (the server's, or Multi-Core's worldgen thread).
 */
final class StructureBlocks implements Decorator.StructureStep {

    /** The world whose structures have the reserved codes: they mean one world's blocks at a time. */
    @Nullable
    private static StructureBlocks active;

    private static final class Entry {
        final IBlockState state;
        final boolean water;
        @Nullable
        final NBTTagCompound tile;

        Entry(IBlockState state, boolean water, @Nullable NBTTagCompound tile) {
            this.state = state;
            this.water = water;
            this.tile = tile;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Entry && ((Entry) o).state == state && ((Entry) o).water == water
                    && java.util.Objects.equals(((Entry) o).tile, tile);
        }

        @Override
        public int hashCode() {
            return (state.hashCode() * 31 + (tile == null ? 0 : tile.hashCode())) * 2 + (water ? 1 : 0);
        }
    }

    private final WorldServer world;
    private final StateMap map;
    private final File file;
    @Nullable
    private RandomAccessFile out;
    /** By code - RESERVED. */
    private final List<Entry> entries = new ArrayList<Entry>();
    private final Map<Entry, Integer> codes = new HashMap<Entry, Integer>();
    /** The core's own code of a 1.12 state, where it stands for nothing more. */
    private final Map<IBlockState, Integer> own = new HashMap<IBlockState, Integer>();
    private int ownCount;
    private boolean full;

    private final XoroRandom random = new XoroRandom(0L);

    private StructureBlocks(WorldServer world, StateMap map, File dir) {
        this.world = world;
        this.map = map;
        this.file = new File(dir, "structure_blocks.dat");
    }

    /** @return this world's, its codes read; null where another world has the codes or they can't be read */
    @Nullable
    static synchronized StructureBlocks open(WorldServer world, StateMap map, File dir) {
        if (active != null && active.world != world) {
            CavesAndCliffsBackport.LOGGER.warn("Data packs' structures in {} are built after its trees: {} has the block "
                    + "codes.", world.provider.getDimensionType().getName(), active.world.getWorldInfo().getWorldName());
            return null;
        }
        StructureBlocks s = new StructureBlocks(world, map, dir);
        try {
            s.read();
        } catch (IOException e) {
            CavesAndCliffsBackport.LOGGER.error("Could not read {}; data packs' structures are built after the trees.", s.file, e);
            return null;
        }
        active = s;
        return s;
    }

    void close() {
        synchronized (StructureBlocks.class) {
            if (active == this) {
                active = null;
            }
        }
        if (out != null) {
            try {
                out.close();
            } catch (IOException e) {
                CavesAndCliffsBackport.LOGGER.debug("Closing {}", file, e);
            }
            out = null;
        }
    }

    int size() {
        return entries.size();
    }

    // ---- the codes

    /** Entries one after another: the data's length (four bytes), then the data. */
    private void read() throws IOException {
        if (!file.isFile()) {
            return;
        }
        byte[] all = java.nio.file.Files.readAllBytes(file.toPath());
        int at = 0;
        while (at + 4 <= all.length) {
            int n = (all[at] & 255) << 24 | (all[at + 1] & 255) << 16 | (all[at + 2] & 255) << 8 | all[at + 3] & 255;
            if (n <= 0 || at + 4 + n > all.length) {
                break;
            }
            NBTTagCompound tag = CompressedStreamTools.read(new DataInputStream(new ByteArrayInputStream(all, at + 4, n)));
            // A block whose mod is gone reads as air, and keeps its number.
            add(new Entry(NBTUtil.readBlockState(tag.getCompoundTag("state")), tag.getBoolean("water"),
                    tag.hasKey("tile", 10) ? tag.getCompoundTag("tile") : null));
            at += 4 + n;
        }
        if (at < all.length) {
            // The game stopped while writing it, so no chunk holds it yet.
            try (RandomAccessFile f = new RandomAccessFile(file, "rw")) {
                f.setLength(at);
            }
        }
    }

    private int add(Entry e) {
        int code = BlockCodes.RESERVED + entries.size();
        entries.add(e);
        codes.putIfAbsent(e, code);
        BlockCodes.reserve(code, "pack/" + e.state.getBlock().getRegistryName().getPath(), flags(e));
        int f = (e.water ? StateMap.WATER : 0) | (e.tile != null || e.state.getBlock().hasTileEntity(e.state) ? StateMap.PACK : 0);
        map.put(code, e.state, f);
        return code;
    }

    private void write(Entry e) throws IOException {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("state", NBTUtil.writeBlockState(new NBTTagCompound(), e.state));
        tag.setBoolean("water", e.water);
        if (e.tile != null) {
            tag.setTag("tile", e.tile);
        }
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        CompressedStreamTools.write(tag, new DataOutputStream(data));
        byte[] b = data.toByteArray();
        byte[] record = java.util.Arrays.copyOf(new byte[] {(byte) (b.length >>> 24), (byte) (b.length >>> 16), (byte) (b.length >>> 8),
                (byte) b.length}, b.length + 4);
        System.arraycopy(b, 0, record, 4, b.length);
        if (out == null) {
            file.getParentFile().mkdirs();
            out = new RandomAccessFile(file, "rw");
            out.seek(out.length());
        }
        out.write(record);
    }

    /** The code of a block, made if it is new; -1 where none can be had. */
    private int code(IBlockState state, boolean water, @Nullable NBTTagCompound tile) {
        if (!water && tile == null) {
            if (ownCount != BlockCodes.count()) {
                for (int c = ownCount; c < BlockCodes.count(); c++) {
                    // Not a TILE one: the terrain makes no tile entity for those (a bed, a chest), and a structure's needs it.
                    if (map.flags(c) == 0) {
                        own.putIfAbsent(map.state(c), c);
                    }
                }
                ownCount = BlockCodes.count();
            }
            Integer c = own.get(state);
            if (c != null) {
                return c;
            }
        }
        Entry e = new Entry(state, water, tile);
        Integer known = codes.get(e);
        if (known != null) {
            return known;
        }
        // The last tenth is kept for blocks without data, so data can never use up the codes the blocks need.
        int max = BlockCodes.MAX_RESERVED;
        if (entries.size() >= (tile == null ? max : max - max / 10)) {
            if (!full) {
                full = true;
                CavesAndCliffsBackport.LOGGER.warn("This world's data pack structures have more different containers than the "
                        + "terrain can tell apart ({}); new ones are empty.", entries.size());
            }
            return tile == null ? -1 : code(state, water, null);
        }
        try {
            write(e);
        } catch (IOException ex) {
            CavesAndCliffsBackport.LOGGER.error("Could not write {}.", file, ex);
            return -1;
        }
        return add(e);
    }

    /** {@code BlockCodes}' F_* bits of a 1.12 state: what the heightmaps and the features ask of it. */
    private static int flags(Entry e) {
        IBlockState s = e.state;
        Material m = s.getMaterial();
        if (m == Material.AIR) {
            return BlockCodes.F_REPLACEABLE;
        }
        int f = BlockCodes.F_NOT_AIR;
        if (m.blocksMovement()) {
            f |= BlockCodes.F_BLOCKS_MOTION;
        }
        if (m.isSolid()) {
            f |= BlockCodes.F_SOLID;
        }
        if (m.isReplaceable()) {
            f |= BlockCodes.F_REPLACEABLE;
        }
        if (m.isLiquid()) {
            f |= BlockCodes.F_LIQUID | BlockCodes.F_FLUID;
        }
        if (e.water) {
            f |= BlockCodes.F_FLUID;
        }
        if (e.water || m == Material.WATER) {
            f |= BlockCodes.F_WATER;
        }
        Block b = s.getBlock();
        if (b instanceof BlockLeaves || m == Material.LEAVES) {
            f |= BlockCodes.F_LEAVES;
        }
        if (s.isFullCube() && m.blocksMovement()) {
            f |= BlockCodes.F_STURDY;
        }
        if (s.isOpaqueCube()) {
            f |= BlockCodes.F_SOLID_RENDER;
        }
        if (s.isTopSolid()) {
            f |= BlockCodes.F_TOP_FULL;
        }
        if (b instanceof BlockSlab && !((BlockSlab) b).isDouble() && s.getValue(BlockSlab.HALF) == BlockSlab.EnumBlockHalf.BOTTOM
                || b instanceof BlockStairs && s.getValue(BlockStairs.HALF) == BlockStairs.EnumHalf.BOTTOM) {
            f |= BlockCodes.F_BOTTOM_FULL;
        }
        return f;
    }

    /** The tile entity of a {@link StateMap#PACK} code's block, for its place. */
    @Nullable
    TileEntity tile(int code, BlockPos pos) {
        Entry e = entries.get(code - BlockCodes.RESERVED);
        return StructureSteps.tile(world, pos, e.state, e.tile);
    }

    // ---- decoration

    @Override
    public void step(Region region, int cx, int cz, int step, long decorationSeed) {
        StructureSteps.stamp(world, cx, cz, step, new Target(region, decorationSeed));
    }

    private final class Target implements DecorationRegion.Target {
        private final Region region;
        private final long decorationSeed;

        Target(Region region, long decorationSeed) {
            this.region = region;
            this.decorationSeed = decorationSeed;
        }

        @Override
        public void treeOverPath(int x, int y, int z) {
            region.mark(x, y, z, Marks.POST);
        }

        @Override
        public int minY() {
            return Pipeline.MIN_Y;
        }

        @Override
        public int maxYExclusive() {
            return Pipeline.MIN_Y + Pipeline.HEIGHT;
        }

        @Override
        public boolean readable(int x, int z) {
            return region.canRead(x, z);
        }

        @Override
        public IBlockState get(int x, int y, int z) {
            return map.state(region.get(x, y, z));
        }

        @Override
        public boolean water(int x, int y, int z) {
            int code = region.get(x, y, z);
            if ((BlockCodes.flags(code) & BlockCodes.F_WATER) == 0) {
                return false;
            }
            IBlockState state = map.state(code);
            return !(state.getBlock() instanceof BlockLiquid) || state.getValue(BlockLiquid.LEVEL) == 0;
        }

        @Override
        public boolean set(int x, int y, int z, IBlockState state, boolean water, @Nullable NBTTagCompound tile) {
            if (!region.canWrite(x, z)) {
                return false;
            }
            int code = code(state, water, tile);
            return code >= 0 && region.set(x, y, z, code);
        }

        @Override
        public int height(String heightmap, int x, int z) {
            switch (heightmap) {
                case "WORLD_SURFACE_WG":
                    return region.worldSurfaceWg(x, z);
                case "OCEAN_FLOOR_WG":
                    return region.oceanFloor(x, z);
                case "WORLD_SURFACE":
                    return region.height(Region.WORLD_SURFACE, x, z);
                case "OCEAN_FLOOR":
                    return region.height(Region.OCEAN_FLOOR, x, z);
                case "MOTION_BLOCKING_NO_LEAVES":
                    return region.height(Region.MOTION_BLOCKING_NO_LEAVES, x, z);
                default:
                    return region.height(Region.MOTION_BLOCKING, x, z);
            }
        }

        @Override
        public Random random(int index, int step) {
            random.setFeatureSeed(decorationSeed, index, step);
            return new DecorationRandom(random);
        }
    }

    /** WorldgenRandom: java.util.Random's draws over the decoration random's bits. */
    private static final class DecorationRandom extends Random {
        private static final long serialVersionUID = 1L;
        private final transient XoroRandom from;

        DecorationRandom(XoroRandom from) {
            super(0L);
            this.from = from;
        }

        @Override
        protected int next(int bits) {
            return from.next(bits);
        }
    }
}
