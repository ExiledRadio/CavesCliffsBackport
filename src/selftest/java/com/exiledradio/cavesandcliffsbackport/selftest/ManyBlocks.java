package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Blending;
import com.exiledradio.cavesandcliffsbackport.upgrade.OldChunks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockColored;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A mod of the test build only: with {@code -Dcavesandcliffsbackport.manyblocks=<n>} it registers n blocks before the
 * family does, then one of each kind the world upgrade tells apart, so all of these (and the family's own blocks) get
 * ids over 4095. Without the property it adds nothing. {@link UpgradeSelfTest} puts them into the old world and looks
 * for them after the upgrade. A small n gives the same blocks ids below 4096: the land must come out the same.
 */
@Mod(modid = ManyBlocks.ID, name = "Many Blocks (self-test)", version = "1", acceptableRemoteVersions = "*",
        dependencies = "before:backportcore;before:cavesandcliffsbackport")
@Mod.EventBusSubscriber(modid = ManyBlocks.ID)
public final class ManyBlocks {

    static final String ID = "aaa_manyblocks";
    private static final int COUNT = Integer.getInteger("cavesandcliffsbackport.manyblocks", 0);
    private static final String FILE = "upgrade-manyblocks.txt";

    /** A plant: no collision. */
    private static final class Flower extends Block {
        Flower() {
            super(Material.PLANTS);
        }

        @Nullable
        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return NULL_AABB;
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) {
            return false;
        }

        @Override
        public boolean isFullCube(IBlockState state) {
            return false;
        }
    }

    private static final class Leaves extends BlockLeaves {
        Leaves() {
            setDefaultState(blockState.getBaseState().withProperty(CHECK_DECAY, false).withProperty(DECAYABLE, false));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, CHECK_DECAY, DECAYABLE);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return (state.getValue(DECAYABLE) ? 0 : 4) | (state.getValue(CHECK_DECAY) ? 8 : 0);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(DECAYABLE, (meta & 4) == 0).withProperty(CHECK_DECAY, (meta & 8) != 0);
        }

        @Override
        public BlockPlanks.EnumType getWoodType(int meta) {
            return BlockPlanks.EnumType.OAK;
        }

        @Override
        public List<ItemStack> onSheared(ItemStack item, IBlockAccess world, BlockPos pos, int fortune) {
            return NonNullList.create();
        }
    }

    @SubscribeEvent
    public static void blocks(RegistryEvent.Register<Block> event) {
        if (COUNT <= 0) {
            return;
        }
        for (int i = 0; i < COUNT; i++) {
            event.getRegistry().register(new Block(Material.ROCK).setRegistryName(ID, "fill_" + i));
        }
        event.getRegistry().register(new Block(Material.ROCK).setRegistryName(ID, "cube"));
        event.getRegistry().register(new BlockColored(Material.ROCK).setRegistryName(ID, "colored"));
        event.getRegistry().register(new Flower().setRegistryName(ID, "flower"));
        event.getRegistry().register(new Leaves().setRegistryName(ID, "leaves"));
        event.getRegistry().register(new BlockFence(Material.WOOD, MapColor.WOOD).setRegistryName(ID, "fence"));
    }

    private static Block block(String name) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation(ID, name));
    }

    private static final int LEAVES = 12;

    /**
     * Into every chunk of the square: under the ground a block with no properties and one of 15 colors, on it a flower,
     * a fence and a column of leaves. The list goes to a file: x y z name meta, whether 1.12 populated the chunk, and
     * the height the block stands on.
     */
    static void place(Check check, WorldServer world, int x0, int z0, int side) throws Exception {
        if (COUNT <= 0) {
            return;
        }
        for (String name : new String[] {"cube", "colored", "flower", "leaves", "fence"}) {
            int id = Block.getIdFromBlock(block(name));
            check.ok(id > 4095 == COUNT > 4095, name + " has a block id " + (COUNT > 4095 ? "over" : "below") + " 4096 (" + id + ")");
        }
        int family = Block.getIdFromBlock(ForgeRegistries.BLOCKS.getValue(new ResourceLocation(CavesAndCliffsBackport.MOD_ID, "deepslate")));
        CavesAndCliffsBackport.LOGGER.info("MANYBLOCKS cube {}, deepslate {}", Block.getIdFromBlock(block("cube")), family);
        List<String> lines = new ArrayList<>();
        for (int cx = x0; cx < x0 + side; cx++) {
            for (int cz = z0; cz < z0 + side; cz++) {
                for (int y = 20; y < 24; y++) {
                    put(world, cx, cz, 8, y, 12, block("cube").getDefaultState(), 0, lines);
                }
                for (int m = 1; m < 16; m++) {
                    put(world, cx, cz, 12, 29 + m, 12, block("colored").getStateFromMeta(m), 0, lines);
                }
                int y = top(world, cx, cz, 2, 2);
                put(world, cx, cz, 2, y, 2, block("flower").getDefaultState(), y, lines);
                y = top(world, cx, cz, 6, 2);
                put(world, cx, cz, 6, y, 2, block("fence").getDefaultState(), y, lines);
                y = top(world, cx, cz, 2, 6);
                for (int i = 0; i < LEAVES; i++) {
                    put(world, cx, cz, 2, y + i, 6, block("leaves").getDefaultState(), y, lines);
                }
            }
        }
        try (PrintWriter out = new PrintWriter(world.getMinecraftServer().getFile(FILE), "UTF-8")) {
            for (String line : lines) {
                out.println(line);
            }
        }
    }

    private static int top(WorldServer world, int cx, int cz, int lx, int lz) {
        return world.getChunk(cx, cz).getHeight(new BlockPos(lx, 0, lz));
    }

    private static void put(WorldServer world, int cx, int cz, int lx, int y, int lz, IBlockState state, int base, List<String> lines) {
        BlockPos pos = new BlockPos((cx << 4) + lx, y, (cz << 4) + lz);
        world.setBlockState(pos, state, 2 | 16);
        lines.add(pos.getX() + " " + y + " " + pos.getZ() + " " + state.getBlock().getRegistryName().getPath() + " "
                + state.getBlock().getMetaFromState(state) + " " + world.getChunk(cx, cz).isTerrainPopulated() + " " + base);
    }

    private static List<String[]> placed(World world) throws Exception {
        File f = world.getMinecraftServer().getFile(FILE);
        if (COUNT <= 0 || !f.isFile()) {
            return Collections.emptyList();
        }
        List<String[]> out = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new FileReader(f))) {
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                out.add(line.split(" "));
            }
        }
        return out;
    }

    /** Every placed block is as it was in the chunks 1.12 had populated; the others are logged. */
    static void stillThere(Check check, WorldServer world) throws Exception {
        List<String[]> placed = placed(world);
        if (placed.isEmpty()) {
            return;
        }
        int[] same = new int[2];
        Map<String, Integer> changed = new TreeMap<>();
        Map<String, Integer> changedNew = new TreeMap<>();
        for (String[] p : placed) {
            BlockPos pos = new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            boolean populated = Boolean.parseBoolean(p[5]);
            IBlockState now = world.getBlockState(pos);
            if (now.getBlock() == block(p[3]) && now.getBlock().getMetaFromState(now) == Integer.parseInt(p[4])) {
                same[populated ? 0 : 1]++;
            } else {
                (populated ? changed : changedNew).merge(p[3] + "->" + now.getBlock().getRegistryName(), 1, Integer::sum);
            }
        }
        CavesAndCliffsBackport.LOGGER.info("MANYBLOCKS {} the same and {} changed in populated chunks; {} the same and {} changed in unpopulated ones",
                same[0], changed, same[1], changedNew);
        check.ok(same[0] > 0 && changed.isEmpty(), "the modded blocks are unchanged in populated chunks (" + same[0]
                + " the same, changed: " + changed + ")");
        // Unpopulated chunks also get 1.18's features from y 0 up, and those take a block the terrain has no code for as
        // stone: ores and rock patches replace some, whatever the ids are. Known, and only logged: compare the runs.
        check.ok(same[1] > 0, "modded blocks are left in unpopulated chunks (" + same[1] + " the same, changed: " + changedNew + ")");
    }

    /** Blending reads them as what they are, from the save and from the loaded chunk: plants and leaves are no ground. */
    static void blending(Check check, WorldServer world, int cx, int cz, @Nullable OldChunks.OldChunk saved) throws Exception {
        List<String[]> placed = placed(world);
        if (placed.isEmpty() || saved == null) {
            return;
        }
        Chunk loaded = world.getChunk(cx, cz);
        OldChunks.OldChunk live = new OldChunks(world).refresh(loaded);
        String wrong = null;
        for (OldChunks.OldChunk c : new OldChunks.OldChunk[] {saved, live}) {
            Blending.OldBlocks old = OldChunks.blocks(c);
            for (String[] p : placed) {
                int x = Integer.parseInt(p[0]);
                int y = Integer.parseInt(p[1]);
                int z = Integer.parseInt(p[2]);
                if (x >> 4 != cx || z >> 4 != cz) {
                    continue;
                }
                boolean ground = !p[3].equals("flower") && !p[3].equals("leaves");
                if (old.ground(x & 15, y, z & 15) != ground) {
                    wrong = p[3] + (ground ? " is not" : " is") + " ground";
                }
                int base = Integer.parseInt(p[6]);
                if (base > 0 && old.surfaceHeight(x & 15, z & 15) >= base) {
                    wrong = "the surface under " + p[3] + " at y " + base + " is at " + old.surfaceHeight(x & 15, z & 15);
                }
            }
        }
        check.ok(wrong == null, "blending reads the blocks over 4095 in chunk " + cx + "," + cz + " as they are"
                + (wrong == null ? "" : ": " + wrong));
    }
}
