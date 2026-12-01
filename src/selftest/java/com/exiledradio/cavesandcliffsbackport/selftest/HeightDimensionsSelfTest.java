package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.height.HeightDimensions;
import com.exiledradio.cavesandcliffsbackport.height.HeightDimensionsPacket;
import com.exiledradio.cavesandcliffsbackport.height.HeightHooks;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * Other dimensions from y -64 to 319 ({@code height.dimensions}, {@code height.HeightDimensions}), on the dev server in
 * a Default world, two servers on one world ({@code tools/height/dimensions.sh}):
 *
 * <ul>
 *   <li>{@code heightdims1}, the list {@code -1, 1, 1801, 1802} (plus Twilight Forest's dimension when it is installed):
 *       the Nether, the End and a dimension of this test's own (an overworld-like generator, as a mining dimension
 *       mod's) run from y -64 to 319, with their height saved in their own folder; their own terrain is where it was
 *       and the space below 0 and above 255 is empty; blocks, light and the void work there; 1802, listed but with a
 *       region file already, keeps y 0 to 255; 1803, not listed, too; the overworld stays a Default 0-255 world; mob
 *       spawn heights stay vanilla's; the client notice carries the extended ones. Places blocks at -60 and 300 in each
 *       extended dimension, then saves.</li>
 *   <li>{@code heightdims2}, the same world with the list emptied: the extended dimensions stay extended (their saves say
 *       so) and their blocks at -60 and 300 came back from disk; 1802 and 1803 stay 0-255.</li>
 * </ul>
 */
public final class HeightDimensionsSelfTest implements SelfTest {

    /** This test's own dimensions: listed and new; listed with a region file already; not listed. */
    static final int OWN = 1801;
    static final int OLD = 1802;
    static final int UNLISTED = 1803;

    private static DimensionType type;

    /** An overworld-like dimension of another mod (as a mining dimension): the world type's own generator. */
    public static final class TestProvider extends WorldProviderSurface {
        @Override
        public DimensionType getDimensionType() {
            return type;
        }
    }

    private final String phase;

    HeightDimensionsSelfTest(String phase) {
        this.phase = phase;
    }

    @Override
    public String name() {
        return phase;
    }

    private static void info(String s) {
        CavesAndCliffsBackport.LOGGER.info("SELFTEST INFO {}", s);
    }

    /** Registers this test's dimensions (once per server) so they load like any mod's. */
    private static void register() {
        if (type == null) {
            type = DimensionType.register("cc_selftest_dim", "_ccselftest", OWN, TestProvider.class, false);
        }
        for (int id : new int[] {OWN, OLD, UNLISTED}) {
            if (!DimensionManager.isDimensionRegistered(id)) {
                DimensionManager.registerDimension(id, type);
            }
        }
    }

    private static WorldServer load(int dim) {
        WorldServer w = DimensionManager.getWorld(dim);
        if (w == null) {
            DimensionManager.initDimension(dim);
            w = DimensionManager.getWorld(dim);
        }
        return w;
    }

    /** Twilight Forest's dimension id when it is installed, else null. */
    @Nullable
    private static Integer twilight() {
        if (!Loader.isModLoaded("twilightforest")) {
            return null;
        }
        for (DimensionType t : DimensionType.values()) {
            if ("twilight_forest".equals(t.getName())) {
                int[] ids = DimensionManager.getDimensions(t);
                return ids.length > 0 ? ids[0] : null;
            }
        }
        return null;
    }

    @Override
    public void run(Check check) throws Exception {
        register();
        File save = HeightHooks.saveDirectory(check.world);
        if ("heightdims1".equals(phase)) {
            // The dimension listed though it existed before: a region file before it ever loads.
            File region = new File(save, "DIM" + OLD + "/region");
            region.mkdirs();
            new File(region, "r.0.0.mca").createNewFile();
            first(check, save);
        } else {
            second(check, save);
        }
    }

    // ---------------------------------------------------------------------------------------------

    private static void first(Check check, File save) throws Exception {
        parsing(check);
        Integer tf = twilight();
        Set<Integer> expectListed = new HashSet<Integer>(Arrays.asList(-1, 1, OWN, OLD));
        if (tf != null) {
            expectListed.add(tf);
        }
        check.eq(expectListed, new HashSet<Integer>(HeightDimensions.listed()),
                "height.dimensions (tools/height/dimensions.sh) lists -1, 1, " + OWN + ", " + OLD + (tf == null ? "" : ", " + tf));

        WorldServer over = check.world;
        check.ok(!Heights.isExtended(over) && Heights.minY(over) == 0 && Heights.maxY(over) == 256,
                "the overworld (Default) stays y 0-255");
        check.ok(!new File(save, "data/" + HeightHooks.DATA_FILE).isFile()
                        || saved(new File(save, "data/" + HeightHooks.DATA_FILE))[0] == 0,
                "the overworld's saved height is 0-255");

        // The Nether: y -64..319, its terrain 0..127 under its bedrock roof, nothing below 0 or above 255.
        WorldServer nether = load(-1);
        extended(check, nether, save, "DIM-1", "the Nether");
        check.eq(128, nether.provider.getActualHeight(), "the Nether's actual height stays 128 (its roof, portals)");
        check.eq(320, nether.getHeight(), "the Nether's world height is 320");
        Chunk c = nether.getChunk(20, 20);
        int netherrack = 0;
        int bedrockFloor = 0;
        int bedrockRoof = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                bedrockFloor += c.getBlockState(x, 0, z).getBlock() == Blocks.BEDROCK ? 1 : 0;
                bedrockRoof += c.getBlockState(x, 127, z).getBlock() == Blocks.BEDROCK ? 1 : 0;
                for (int y = 1; y < 127; y++) {
                    netherrack += c.getBlockState(x, y, z).getBlock() == Blocks.NETHERRACK ? 1 : 0;
                }
            }
        }
        check.ok(netherrack > 5000, "the Nether's own terrain is there (" + netherrack + " netherrack in a chunk)");
        check.eq(256, bedrockFloor, "bedrock at y 0 in every column");
        check.eq(256, bedrockRoof, "bedrock at y 127 in every column");
        emptyOutside(check, c, "the Nether");
        blocksAndLight(check, nether, "the Nether");
        Random r = new Random(1);
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int i = 0; i < 5000; i++) {
            int y = Heights.spawnY(r, 128, nether);
            lowest = Math.min(lowest, y);
            highest = Math.max(highest, y);
        }
        check.ok(lowest == -64 && highest == 127, "mob spawn attempts in the Nether run from its bottom, as 1.18's "
                + "(y " + lowest + " to " + highest + ")");
        check.ok(Heights.spawnY(new Random(1), 128, check.world) >= 0, "the overworld (Default) keeps vanilla's draw from y 0");

        // The End: y -64..319, its void 64 below the bottom.
        WorldServer end = load(1);
        extended(check, end, save, "DIM1", "the End");
        check.eq(-128.0D, Heights.voidY(end), "the End's void starts at y -128");
        Chunk ec = end.getChunk(0, 0);
        int endStone = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 256; y++) {
                    endStone += ec.getBlockState(x, y, z).getBlock() == Blocks.END_STONE ? 1 : 0;
                }
            }
        }
        check.ok(endStone > 500, "the End's island is there (" + endStone + " end stone in chunk 0, 0)");
        blocksAndLight(check, end, "the End");

        // Another mod's dimension (this test's own, with an overworld-like generator).
        WorldServer own = load(OWN);
        extended(check, own, save, "DIM" + OWN, "dimension " + OWN);
        Chunk oc = own.getChunk(12, -7);
        int stone = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 1; y < 40; y++) {
                    stone += oc.getBlockState(x, y, z).getBlock() == Blocks.STONE ? 1 : 0;
                }
            }
        }
        check.ok(stone > 3000, "dimension " + OWN + "'s own terrain is there (" + stone + " stone below y 40)");
        check.eq(Blocks.BEDROCK, oc.getBlockState(3, 0, 3).getBlock(), "dimension " + OWN + " has its bedrock at y 0");
        emptyOutside(check, oc, "dimension " + OWN);
        blocksAndLight(check, own, "dimension " + OWN);

        if (tf != null) {
            WorldServer twilight = load(tf);
            extended(check, twilight, save, "DIM" + tf, "Twilight Forest");
            Chunk tc = twilight.getChunk(3, 3);
            int solid = 0;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = 0; y < 256; y++) {
                        solid += tc.getBlockState(x, y, z).getMaterial().isSolid() ? 1 : 0;
                    }
                }
            }
            check.ok(solid > 3000, "Twilight Forest's own terrain is there (" + solid + " solid blocks in chunk 3, 3)");
            emptyOutside(check, tc, "Twilight Forest");
            blocksAndLight(check, twilight, "Twilight Forest");
        } else {
            info("Twilight Forest is not installed: its dimension is not checked");
        }

        // Listed, but generated before: refused, with its height recorded as 0-255.
        WorldServer old = load(OLD);
        check.ok(!Heights.isExtended(old), "dimension " + OLD + " (listed, but with a region file already) keeps y 0-255");
        int[] oldSaved = saved(new File(save, "DIM" + OLD + "/data/" + HeightHooks.DATA_FILE));
        check.ok(oldSaved != null && oldSaved[0] == 0 && oldSaved[1] == 256, "its saved height is 0-255");
        check.ok(old.isOutsideBuildHeight(new BlockPos(0, -1, 0)) && old.isOutsideBuildHeight(new BlockPos(0, 256, 0)),
                "dimension " + OLD + ": y -1 and 256 are outside the world");

        // Not listed: vanilla, and nothing written for it.
        WorldServer unlisted = load(UNLISTED);
        check.ok(!Heights.isExtended(unlisted), "dimension " + UNLISTED + " (not listed) keeps y 0-255");
        check.ok(!new File(save, "DIM" + UNLISTED + "/data/" + HeightHooks.DATA_FILE).isFile(),
                "nothing is written for a dimension that is not listed");

        clients(check, new int[] {-1, 1, OWN}, tf, new int[] {OLD, UNLISTED, 0});

        // For heightdims2: a block at -60 and one at 300 in each extended dimension, saved.
        int[] dims = tf == null ? new int[] {-1, 1, OWN} : new int[] {-1, 1, OWN, tf};
        for (int d : dims) {
            WorldServer w = DimensionManager.getWorld(d);
            w.setBlockState(new BlockPos(8, -60, 8), Blocks.GOLD_BLOCK.getDefaultState(), 2);
            w.setBlockState(new BlockPos(8, 300, 8), Blocks.DIAMOND_BLOCK.getDefaultState(), 2);
            w.saveAllChunks(true, null);
            w.getChunkProvider().flushToDisk();
        }
        info("dimensions " + Arrays.toString(dims) + " saved with blocks at y -60 and 300");
    }

    private static void second(Check check, File save) throws Exception {
        check.eq(0, HeightDimensions.listed().size(), "height.dimensions is empty now (tools/height/dimensions.sh)");
        Integer tf = twilight();
        int[] dims = tf == null ? new int[] {-1, 1, OWN} : new int[] {-1, 1, OWN, tf};
        for (int d : dims) {
            WorldServer w = load(d);
            String name = "dimension " + d;
            check.ok(Heights.isExtended(w) && Heights.minY(w) == -64 && Heights.maxY(w) == 320,
                    name + " stays y -64 to 319 though no longer listed (its save says so)");
            check.eq(Blocks.GOLD_BLOCK, w.getBlockState(new BlockPos(8, -60, 8)).getBlock(), name + ": the block at y -60 came back from disk");
            check.eq(Blocks.DIAMOND_BLOCK, w.getBlockState(new BlockPos(8, 300, 8)).getBlock(), name + ": the block at y 300 came back from disk");
        }
        check.ok(!Heights.isExtended(load(OLD)), "dimension " + OLD + " stays y 0-255");
        check.ok(!Heights.isExtended(load(UNLISTED)), "dimension " + UNLISTED + " stays y 0-255");
        check.ok(!Heights.isExtended(check.world), "the overworld stays y 0-255");
        clients(check, new int[] {-1, 1, OWN}, tf, new int[] {OLD, UNLISTED, 0});
    }

    // ---------------------------------------------------------------------------------------------

    /** Bad entries and the overworld are left out of the list. */
    private static void parsing(Check check) {
        String[] was = ModConfig.height.dimensions;
        try {
            ModConfig.height.dimensions = new String[] {" -1 ", "nether", "0", "", "7", "-1"};
            check.eq(Arrays.asList(-1, 7), new java.util.ArrayList<Integer>(HeightDimensions.listed()),
                    "height.dimensions: ' -1 ' and '7' are read; 'nether', '0' and '' are left out; a repeat counts once");
            check.ok(!HeightDimensions.isListed(0), "the overworld is never a listed dimension");
        } finally {
            ModConfig.height.dimensions = was;
        }
    }

    private static void extended(Check check, WorldServer w, File save, String folder, String name) throws Exception {
        check.ok(w != null && Heights.isExtended(w) && Heights.minY(w) == -64 && Heights.maxY(w) == 320,
                name + " runs from y -64 to 319");
        if (w == null) {
            return;
        }
        check.eq(24, Heights.sections(w), name + ": 24 sections a chunk");
        int[] s = saved(new File(save, folder + "/data/" + HeightHooks.DATA_FILE));
        check.ok(s != null && s[0] == -64 && s[1] == 320, name + ": its height is saved in " + folder + "/data");
        check.ok(w.isOutsideBuildHeight(new BlockPos(0, -65, 0)) && !w.isOutsideBuildHeight(new BlockPos(0, -64, 0))
                        && !w.isOutsideBuildHeight(new BlockPos(0, 319, 0)) && w.isOutsideBuildHeight(new BlockPos(0, 320, 0)),
                name + ": the build height is -64..319");
    }

    /** A freshly generated chunk has nothing below 0 or above 255: those sections are empty. */
    private static void emptyOutside(Check check, Chunk c, String name) {
        ExtendedBlockStorage[] all = c.getBlockStorageArray();
        int filled = 0;
        for (int slot = 16; slot < all.length; slot++) {
            if (all[slot] != Chunk.NULL_BLOCK_STORAGE && !all[slot].isEmpty()) {
                filled++;
            }
        }
        check.eq(24, all.length, name + ": its chunks have 24 sections");
        check.eq(0, filled, name + ": a new chunk has nothing below y 0 or above 255");
    }

    /** Blocks at the extremes, block light below 0, and nothing outside. */
    private static void blocksAndLight(Check check, WorldServer w, String name) {
        BlockPos base = new BlockPos(100, 0, 100);
        // Light updates need the chunks around loaded (World.checkLightFor's isAreaLoaded, 17 blocks).
        for (int cx = (base.getX() >> 4) - 2; cx <= (base.getX() >> 4) + 2; cx++) {
            for (int cz = (base.getZ() >> 4) - 2; cz <= (base.getZ() >> 4) + 2; cz++) {
                w.getChunk(cx, cz);
            }
        }
        for (int y : new int[] {-64, -1, 256, 319}) {
            BlockPos p = new BlockPos(base.getX(), y, base.getZ());
            w.setBlockState(p, Blocks.STONE.getDefaultState(), 2);
            check.eq(Blocks.STONE, w.getBlockState(p).getBlock(), name + ": a block set at y " + y + " is there");
            w.setBlockToAir(p);
        }
        check.ok(!w.setBlockState(new BlockPos(base.getX(), -65, base.getZ()), Blocks.STONE.getDefaultState(), 2),
                name + ": nothing is set at y -65");
        BlockPos lamp = new BlockPos(base.getX() + 2, -40, base.getZ() + 2);
        w.setBlockState(lamp, Blocks.GLOWSTONE.getDefaultState(), 3);
        check.eq(14, w.getLightFor(EnumSkyBlock.BLOCK, lamp.up()), name + ": glowstone at y -40 lights the block above it");
        w.setBlockToAir(lamp);
        Block b = w.getBlockState(lamp).getBlock();
        check.eq(Blocks.AIR, b, name + ": the lamp is gone again");
    }

    /** The client notice: the extended dimensions, and a round trip through the packet. */
    private static void clients(Check check, int[] extended, @Nullable Integer tf, int[] not) {
        Set<Integer> sent = new HashSet<Integer>();
        for (int d : HeightDimensions.extendedForClients()) {
            sent.add(d);
        }
        for (int d : extended) {
            check.ok(sent.contains(d), "clients are told dimension " + d + " is extended");
        }
        if (tf != null) {
            check.ok(sent.contains(tf), "clients are told Twilight Forest's dimension is extended");
        }
        for (int d : not) {
            check.ok(!sent.contains(d), "clients are not told dimension " + d + " is extended");
        }
        ByteBuf buf = Unpooled.buffer();
        int[] ids = HeightDimensions.extendedForClients();
        new HeightDimensionsPacket(ids).toBytes(buf);
        HeightDimensionsPacket back = new HeightDimensionsPacket();
        back.fromBytes(buf);
        check.ok(Arrays.equals(ids, back.dimensions()), "the notice carries " + Arrays.toString(ids) + " intact");
    }

    @Nullable
    private static int[] saved(File file) throws Exception {
        if (!file.isFile()) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            NBTTagCompound tag = CompressedStreamTools.readCompressed(in);
            return new int[] {tag.getInteger("MinY"), tag.getInteger("MaxY")};
        }
    }
}
