package com.exiledradio.cavesandcliffsbackport.caves;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.height.HeightContent;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.LegacyCaves;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The 1.12.2 overrides (docs/CAVE_OVERRIDE.md). Caves: 1.18's caves in place of 1.12's in worlds with 1.12 terrain,
 * carved into the 1.12 chunk by {@link LegacyCaves} where vanilla's MapGenCaves would run (see
 * {@link CaveWeights.OldCaves}). Surface: a new Default world is made as a Caves &amp; Cliffs world.
 *
 * <p>Both are decided when the overworld is made and saved in {@code data/cavesandcliffsbackport_overrides.dat}, so
 * a world keeps what it was made with: an existing world keeps 1.12 caves unless {@code overrideExistingWorlds} is
 * on, and the master switch off turns the caves override off everywhere.
 */
public final class CaveOverride {

    private static final String FILE = CavesAndCliffsBackport.MOD_ID + "_overrides.dat";

    /** Per world folder: whether the world was made with the caves override. */
    private static final Map<String, Boolean> MADE_WITH_CAVES = new java.util.concurrent.ConcurrentHashMap<>();
    /** Self-tests: the choice in place of the saved one, or null. */
    private static volatile Boolean forced;

    private CaveOverride() {
    }

    /**
     * Server overworld being constructed (height.HeightHooks.worldConstructed), before its world type is read for its
     * height, biome provider and generator. Reads or makes the world's choice; a new Default world with the surface
     * override becomes a Caves &amp; Cliffs world here.
     */
    public static void worldConstructed(World world, File dir, WorldInfo info) {
        NBTTagCompound tag = choice(dir, info);
        WorldType ours = HeightContent.worldType();
        if (tag.getBoolean("Surface") && ours != null && info.getTerrainType() == WorldType.DEFAULT) {
            // level.dat is written at the game's next save; until then it may still say default.
            info.setTerrainType(ours);
        }
    }

    /** True when 1.18 caves replace 1.12's in this world's new chunks. */
    public static boolean active(World world) {
        if (world == null || world.isRemote) {
            return false;
        }
        ModConfig.Caves c = ModConfig.caves;
        if (!c.override112Caves) {
            return false;
        }
        Boolean made = forced;
        if (made == null) {
            File dir = world.getSaveHandler().getWorldDirectory();
            if (dir == null) {
                return false;
            }
            made = MADE_WITH_CAVES.get(dir.getAbsolutePath());
            if (made == null) {
                made = choice(dir, world.getWorldInfo()).getBoolean("Caves");
            }
        }
        return made || c.overrideExistingWorlds;
    }

    /**
     * The Create New World notice for a new world of this type (caves.client.OverrideNotice): the lang key of what the
     * overrides will change, or null when they change nothing (the Caves &amp; Cliffs type, Superflat, Debug, or every
     * override off). Surface wins: a Default world made as a Caves &amp; Cliffs world has 1.18 caves anyway.
     */
    public static String createNoticeKey(WorldType type) {
        WorldType ours = HeightContent.worldType();
        if (type == null || type == ours || HeightContent.isModernType(type) || type == WorldType.FLAT
                || type == WorldType.DEBUG_ALL_BLOCK_STATES) {
            return null;
        }
        ModConfig.Caves c = ModConfig.caves;
        if (type == WorldType.DEFAULT && c.override112Surface && ours != null && HeightContent.allowed()) {
            return CavesAndCliffsBackport.MOD_ID + ".createworld.surface";
        }
        if (c.override112Caves && (c.overrideNoiseCaves || c.overrideCarvers)) {
            return CavesAndCliffsBackport.MOD_ID + ".createworld.caves";
        }
        return null;
    }

    /**
     * What the overrides would change in the new chunks of this existing world, as one lang key, or null for nothing:
     * for the load confirmation (upgrade.LoadChanges). Only the caves override with overrideExistingWorlds can change
     * an existing world; Surface never does. Reads the saved choice and writes nothing.
     */
    public static String loadChange(File worldDir, WorldInfo info) {
        ModConfig.Caves c = ModConfig.caves;
        if (worldDir == null || !c.override112Caves || !c.overrideExistingWorlds
                || !(c.overrideNoiseCaves || c.overrideCarvers)) {
            return null;
        }
        WorldType type = info == null ? null : info.getTerrainType();
        if (type == null || HeightContent.isModernType(type) || type == WorldType.FLAT
                || type == WorldType.DEBUG_ALL_BLOCK_STATES) {
            return null;
        }
        NBTTagCompound tag = read(new File(new File(worldDir, "data"), FILE));
        boolean made = tag != null ? tag.getBoolean("Caves") : !hasRegions(worldDir);
        return made ? null : CavesAndCliffsBackport.MOD_ID + ".loadchange.caves";
    }

    /** Self-tests: the caves choice in place of the world's saved one (null: the saved one again). */
    public static void forceForTest(Boolean caves) {
        forced = caves;
    }

    /**
     * The world's saved choice, made now when it has none: a world without region files is new and takes the
     * switches; an existing one keeps 1.12 caves and its surface. Usually made from the overworld's construction;
     * from the first carve when the height patches are off.
     */
    private static synchronized NBTTagCompound choice(File dir, WorldInfo info) {
        File file = new File(new File(dir, "data"), FILE);
        NBTTagCompound tag = read(file);
        if (tag == null) {
            boolean fresh = !hasRegions(dir);
            ModConfig.Caves c = ModConfig.caves;
            tag = new NBTTagCompound();
            tag.setBoolean("Caves", fresh && c.override112Caves);
            boolean surface = fresh && c.override112Surface && info != null && info.getTerrainType() == WorldType.DEFAULT
                    && HeightContent.allowed() && HeightContent.worldType() != null;
            tag.setBoolean("Surface", surface);
            write(file, tag);
            if (surface) {
                CavesAndCliffsBackport.LOGGER.info("New Default world made with 1.18 terrain (caves.override112Surface): "
                        + "it is a Caves & Cliffs world.");
            }
        }
        MADE_WITH_CAVES.put(dir.getAbsolutePath(), tag.getBoolean("Caves"));
        return tag;
    }

    // ---- carving ----

    private static final class Work {
        long seed;
        LegacyCaves caves;
        final char[] blocks = new char[Pipeline.VOLUME];
        /** The primer's codes at y 0..255, index (x * 16 + z) * 256 + y. */
        final char[] before = new char[16 * 16 * 256];
        final Map<IBlockState, Character> codes = new IdentityHashMap<>();
        /** The neighbor chunks' planes beside this chunk's sides (LegacyCaves.carve's outside). */
        final char[][] outside = new char[4][16 * 256];
        final char[][] sides = new char[4][];
    }

    /**
     * Per world, the blocks each recent chunk's carve changed on its outer ring, with what they were, for
     * {@link #populate}. Recent chunks only: a chunk populates soon after its neighbors are made; one that waits
     * longer (unloaded at the edge of the explored area) loses its record and keeps its carve as it is.
     */
    private static final Map<World, Map<Long, Ring>> RINGS = new java.util.WeakHashMap<>();
    private static final int RING_CHUNKS = 8192;

    private static final class Ring {
        int n;
        int[] at = new int[64];
        IBlockState[] was = new IBlockState[64];

        void add(int lx, int y, int lz, IBlockState state) {
            if (n == at.length) {
                at = Arrays.copyOf(at, n * 2);
                was = Arrays.copyOf(was, n * 2);
            }
            at[n] = (lx << 12) | (lz << 8) | y;
            was[n++] = state;
        }

        IBlockState get(int lx, int y, int lz) {
            int key = (lx << 12) | (lz << 8) | y;
            for (int i = 0; i < n; i++) {
                if (at[i] == key) {
                    return was[i];
                }
            }
            return null;
        }
    }

    private static Map<Long, Ring> rings(World world) {
        synchronized (RINGS) {
            return RINGS.computeIfAbsent(world, w -> new java.util.LinkedHashMap<Long, Ring>(256, 0.75F, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, Ring> eldest) {
                    return size() > RING_CHUNKS;
                }
            });
        }
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | (cz & 0xFFFFFFFFL);
    }

    /** The loaded, already generated chunk cx, cz, or null. Never loads or generates one. */
    private static Chunk loaded(World world, int cx, int cz) {
        if (world.getChunkProvider() instanceof net.minecraft.world.gen.ChunkProviderServer) {
            return ((net.minecraft.world.gen.ChunkProviderServer) world.getChunkProvider()).getLoadedChunk(cx, cz);
        }
        return null;
    }

    /**
     * The neighbor chunks' columns beside this chunk's sides, as block codes (LegacyCaves.carve's outside). Water or lava
     * the neighbor's own carve made (its ring record) reads as air: only original water and lava (lakes, rivers, the
     * sea) stop this chunk's carve at the side. Counting the neighbor's cave water and lava too walled every cave pool
     * and lava lake that crossed a chunk side with a line of stone along the chunk grid.
     */
    private static void readSides(Work w, World world, int cx, int cz) {
        int[][] off = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        Map<Long, Ring> rings;
        synchronized (RINGS) {
            rings = RINGS.get(world);
        }
        char air = code(w, net.minecraft.init.Blocks.AIR.getDefaultState());
        java.util.BitSet carved = new java.util.BitSet(1 << 16);
        for (int s = 0; s < 4; s++) {
            int nx = cx + off[s][0];
            int nz = cz + off[s][1];
            Chunk n = loaded(world, nx, nz);
            if (n == null) {
                w.sides[s] = null;
                continue;
            }
            Ring ring = null;
            if (rings != null) {
                synchronized (RINGS) {
                    ring = rings.get(key(nx, nz));
                }
            }
            carved.clear();
            if (ring != null) {
                for (int i = 0; i < ring.n; i++) {
                    carved.set(ring.at[i]);
                }
            }
            char[] plane = w.outside[s];
            for (int along = 0; along < 16; along++) {
                int x = s == 0 ? 15 : s == 1 ? 0 : along;
                int z = s == 2 ? 15 : s == 3 ? 0 : along;
                for (int y = 0; y < 256; y++) {
                    IBlockState state = n.getBlockState(x, y, z);
                    plane[along * 256 + y] = liquid(state) && carved.get((x << 12) | (z << 8) | y) ? air : code(w, state);
                }
            }
            w.sides[s] = plane;
        }
    }

    /**
     * The rule across chunk sides once both chunks are there: a chunk's carve sees a neighbor only if that neighbor was
     * generated first and is still loaded, and a neighbor is sometimes made while the chunk itself is still being made.
     * When chunk cx, cz populates, it and its +x and +z neighbors all exist: along those two sides, a block a carve
     * changed (its ring record) that is still open (air, water or lava) and lies beside water or lava the other chunk's
     * carve did not make goes back to what that carve found; where both carves opened the two blocks and only one holds
     * fluid (each chunk's aquifer reads its own 1.12 surface, which differs across the side), the fluid one goes back.
     * Before anything decorates the chunk.
     */
    @SubscribeEvent
    public static void populate(PopulateChunkEvent.Pre event) {
        World world = event.getWorld();
        if (world.isRemote) {
            return;
        }
        Map<Long, Ring> rings;
        synchronized (RINGS) {
            rings = RINGS.get(world);
        }
        if (rings == null) {
            return;
        }
        int cx = event.getChunkX();
        int cz = event.getChunkZ();
        seam(world, rings, cx, cz, cx + 1, cz);
        seam(world, rings, cx, cz, cx, cz + 1);
    }

    /** One side between chunk a (west or north) and chunk b (east or south). */
    private static void seam(World world, Map<Long, Ring> rings, int ax, int az, int bx, int bz) {
        Ring ra;
        Ring rb;
        synchronized (RINGS) {
            ra = rings.get(key(ax, az));
            rb = rings.get(key(bx, bz));
        }
        if (ra == null && rb == null) {
            return;
        }
        Chunk a = loaded(world, ax, az);
        Chunk b = loaded(world, bx, bz);
        if (a == null || b == null) {
            return;
        }
        boolean east = bx != ax;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int along = 0; along < 16; along++) {
            int alx = east ? 15 : along;
            int alz = east ? along : 15;
            int blx = east ? 0 : along;
            int blz = east ? along : 0;
            for (int y = 0; y < 256; y++) {
                IBlockState sa = a.getBlockState(alx, y, alz);
                IBlockState sb = b.getBlockState(blx, y, blz);
                IBlockState wasA = ra == null ? null : ra.get(alx, y, alz);
                IBlockState wasB = rb == null ? null : rb.get(blx, y, blz);
                if (wasA != null && open(sa) && wasB == null && liquid(sb)) {
                    world.setBlockState(pos.setPos((ax << 4) + alx, y, (az << 4) + alz), wasA, 2 | 16);
                } else if (wasB != null && open(sb) && wasA == null && liquid(sa)) {
                    world.setBlockState(pos.setPos((bx << 4) + blx, y, (bz << 4) + blz), wasB, 2 | 16);
                } else if (wasA != null && wasB != null && liquid(sa) != liquid(sb) && open(sa) && open(sb)) {
                    // Both carved, one side filled and the other not: each chunk's aquifer reads its own 1.12 surface,
                    // which differs across the side. The filled block goes back, so no fluid hangs over the opening.
                    if (liquid(sa)) {
                        world.setBlockState(pos.setPos((ax << 4) + alx, y, (az << 4) + alz), wasA, 2 | 16);
                    } else {
                        world.setBlockState(pos.setPos((bx << 4) + blx, y, (bz << 4) + blz), wasB, 2 | 16);
                    }
                }
            }
        }
    }

    private static boolean liquid(IBlockState state) {
        Material m = state.getMaterial();
        return m == Material.WATER || m == Material.LAVA;
    }

    private static boolean open(IBlockState state) {
        return state.getMaterial() == Material.AIR || liquid(state);
    }

    private static final ThreadLocal<Work> WORK = ThreadLocal.withInitial(Work::new);

    private static final int MIN_Y = -64;
    private static final int HEIGHT = 384;

    /** Carves chunk cx, cz of 1.12 terrain with 1.18's caves, as the switches say. */
    public static void carve(World world, int cx, int cz, ChunkPrimer primer) {
        ModConfig.Caves c = ModConfig.caves;
        if (!c.overrideNoiseCaves && !c.overrideCarvers) {
            return;
        }
        Work w = WORK.get();
        long seed = world.getSeed();
        if (w.caves == null || w.seed != seed) {
            w.caves = new LegacyCaves(seed);
            w.seed = seed;
        }
        char[] b = w.blocks;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int base = (lx * 16 + lz) * HEIGHT - MIN_Y;
                for (int y = MIN_Y; y < 0; y++) {
                    b[base + y] = (char) BlockCodes.BEDROCK;
                }
                int at = (lx * 16 + lz) * 256;
                for (int y = 0; y < 256; y++) {
                    char code = code(w, primer.getBlockState(lx, y, lz));
                    b[base + y] = code;
                    w.before[at + y] = code;
                }
                for (int y = 256; y < 320; y++) {
                    b[base + y] = (char) BlockCodes.AIR;
                }
            }
        }
        readSides(w, world, cx, cz);
        w.caves.carve(cx, cz, b, c.overrideNoiseCaves, c.overrideCarvers, c.overrideAquifers, c.overrideSurfaceOpenings,
            w.sides);
        Ring ring = new Ring();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int base = (lx * 16 + lz) * HEIGHT - MIN_Y;
                for (int y = 0; y < 256; y++) {
                    int now = b[base + y];
                    if (now == w.before[(lx * 16 + lz) * 256 + y]) {
                        continue;
                    }
                    IBlockState state;
                    if (now == BlockCodes.AIR) {
                        state = Blocks.AIR.getDefaultState();
                    } else if (now == BlockCodes.WATER) {
                        state = Blocks.WATER.getDefaultState();
                    } else if (now == BlockCodes.LAVA) {
                        // Under water: 26.x makes the same lava and hardens it as soon as the chunk ticks.
                        state = y < 255 && b[base + y + 1] == BlockCodes.WATER ? Blocks.OBSIDIAN.getDefaultState()
                            : Blocks.LAVA.getDefaultState();
                    } else if (now == BlockCodes.GRASS_BLOCK) {
                        // The dirt under a carver's new opening, under the column's grass: the biome's top block, as
                        // 1.12's MapGenCaves does.
                        Biome biome = world.getBiome(pos.setPos((cx << 4) + lx, 0, (cz << 4) + lz));
                        state = biome.topBlock;
                    } else {
                        continue;
                    }
                    if (lx == 0 || lx == 15 || lz == 0 || lz == 15) {
                        ring.add(lx, y, lz, primer.getBlockState(lx, y, lz));
                    }
                    primer.setBlockState(lx, y, lz, state);
                }
            }
        }
        Map<Long, Ring> rings = rings(world);
        synchronized (RINGS) {
            if (ring.n > 0) {
                rings.put(key(cx, cz), ring);
            } else {
                rings.remove(key(cx, cz));
            }
        }
    }

    /**
     * The block code a 1.12 block carves as: the codes 1.18's carvers replace for the blocks 1.12's carvers replace,
     * fluids and ice as themselves, and BEDROCK (never carved) for anything else, other mods' blocks included.
     */
    private static char code(Work w, IBlockState state) {
        Character known = w.codes.get(state);
        if (known != null) {
            return known;
        }
        char c = (char) codeOf(state);
        w.codes.put(state, c);
        return c;
    }

    private static int codeOf(IBlockState state) {
        Material m = state.getMaterial();
        if (m == Material.AIR) {
            return BlockCodes.AIR;
        }
        if (m == Material.WATER) {
            return BlockCodes.WATER;
        }
        if (m == Material.LAVA) {
            return BlockCodes.LAVA;
        }
        if (m == Material.ICE || m == Material.PACKED_ICE) {
            return BlockCodes.ICE;
        }
        Block b = state.getBlock();
        if (b == Blocks.STONE) {
            return BlockCodes.STONE;
        }
        if (b == Blocks.DIRT) {
            return BlockCodes.DIRT;
        }
        if (b == Blocks.GRASS) {
            return BlockCodes.GRASS_BLOCK;
        }
        if (b == Blocks.MYCELIUM) {
            return BlockCodes.MYCELIUM;
        }
        if (b == Blocks.SAND) {
            return BlockCodes.SAND;
        }
        if (b == Blocks.GRAVEL) {
            return BlockCodes.GRAVEL;
        }
        if (b == Blocks.SANDSTONE || b == Blocks.RED_SANDSTONE) {
            return BlockCodes.SANDSTONE;
        }
        if (b == Blocks.HARDENED_CLAY || b == Blocks.STAINED_HARDENED_CLAY) {
            return BlockCodes.TERRACOTTA;
        }
        return BlockCodes.BEDROCK;
    }

    // ---- the saved choice ----

    private static boolean hasRegions(File dir) {
        String[] files = new File(dir, "region").list();
        if (files != null) {
            for (String f : files) {
                if (f.endsWith(".mca")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static NBTTagCompound read(File file) {
        if (!file.isFile()) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            return CompressedStreamTools.readCompressed(in);
        } catch (IOException e) {
            CavesAndCliffsBackport.LOGGER.warn("Could not read {} ({}); deciding the overrides again.", file, e.toString());
            return null;
        }
    }

    private static void write(File file, NBTTagCompound tag) {
        file.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            CompressedStreamTools.writeCompressed(tag, out);
        } catch (IOException e) {
            CavesAndCliffsBackport.LOGGER.error("Could not write {}.", file, e);
        }
    }
}
