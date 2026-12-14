package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.caves.CaveOverride;
import com.exiledradio.cavesandcliffsbackport.caves.CaveWeights;
import com.exiledradio.cavesandcliffsbackport.height.HeightContent;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import net.minecraft.world.gen.MapGenBase;
import net.minecraft.world.gen.MapGenCaves;
import net.minecraft.world.gen.MapGenRavine;
import net.minecraft.world.storage.WorldInfo;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * The 1.12.2 overrides (docs/CAVE_OVERRIDE.md): with the caves override off, 1.12's carvers are vanilla's byte for
 * byte; on, 1.18's caves are carved instead, never through water, lava or ice, never into the surface with openings
 * off, with biomes unchanged; the choice is saved per world (new worlds take the switch, existing ones keep 1.12);
 * the surface override makes a new Default world a Caves &amp; Cliffs one and leaves an existing one alone.
 */
final class CaveOverrideSelfTest implements SelfTest {

    private static final int CHUNKS = 8;
    private static final int BASE = 3000;

    @Override
    public String name() {
        return "caveoverride";
    }

    @Override
    public void run(Check c) throws Exception {
        ModConfig.Caves saved = copy(ModConfig.caves);
        try {
            restore(new ModConfig.Caves());
            masterOff(c);
            carving(c);
            openingsOff(c);
            switches(c);
            realGenerator(c);
            savedChoice(c);
            surface(c);
            notices(c);
        } finally {
            restore(saved);
            CaveOverride.forceForTest(null);
        }
    }

    // ---- config ----

    private static ModConfig.Caves copy(ModConfig.Caves from) throws IllegalAccessException {
        ModConfig.Caves to = new ModConfig.Caves();
        for (java.lang.reflect.Field f : ModConfig.Caves.class.getFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                f.set(to, f.get(from));
            }
        }
        return to;
    }

    private static void restore(ModConfig.Caves saved) throws IllegalAccessException {
        for (java.lang.reflect.Field f : ModConfig.Caves.class.getFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                f.set(ModConfig.caves, f.get(saved));
            }
        }
    }

    // ---- a 1.12-like chunk ----

    static int height(int x, int z) {
        return (int) (66 + 18 * Math.sin(x / 40.0D) * Math.cos(z / 55.0D));
    }

    /** Bedrock at 0, stone, three dirt, grass on top; sand under water to y 63 where the ground is lower. */
    private static ChunkPrimer terrain(int cx, int cz) {
        ChunkPrimer p = new ChunkPrimer();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int h = height((cx << 4) + x, (cz << 4) + z);
                p.setBlockState(x, 0, z, Blocks.BEDROCK.getDefaultState());
                for (int y = 1; y <= Math.max(h, 63); y++) {
                    IBlockState s;
                    if (y < h - 3) {
                        s = Blocks.STONE.getDefaultState();
                    } else if (y < h) {
                        s = Blocks.DIRT.getDefaultState();
                    } else if (y == h) {
                        s = h < 63 ? Blocks.SAND.getDefaultState() : Blocks.GRASS.getDefaultState();
                    } else {
                        s = Blocks.WATER.getDefaultState();
                    }
                    p.setBlockState(x, y, z, s);
                }
            }
        }
        return p;
    }

    private static final class Result {
        final ChunkPrimer[] before = new ChunkPrimer[CHUNKS * CHUNKS];
        final ChunkPrimer[] after = new ChunkPrimer[CHUNKS * CHUNKS];
        double ms;
    }

    private static Result carve(Check c, MapGenBase gen) {
        Result r = new Result();
        long t = 0;
        for (int i = 0; i < CHUNKS * CHUNKS; i++) {
            int cx = BASE + i / CHUNKS;
            int cz = BASE + i % CHUNKS;
            r.before[i] = terrain(cx, cz);
            r.after[i] = terrain(cx, cz);
            long t0 = System.nanoTime();
            gen.generate(c.world, cx, cz, r.after[i]);
            t += System.nanoTime() - t0;
        }
        r.ms = t / 1e6 / (CHUNKS * CHUNKS);
        return r;
    }

    private static boolean same(Result a, Result b) {
        for (int i = 0; i < a.after.length; i++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = 0; y < 256; y++) {
                        if (a.after[i].getBlockState(x, y, z) != b.after[i].getBlockState(x, y, z)) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    private static boolean fluid(Block b) {
        return b == Blocks.WATER || b == Blocks.FLOWING_WATER || b == Blocks.LAVA || b == Blocks.FLOWING_LAVA
            || b == Blocks.ICE || b == Blocks.PACKED_ICE;
    }

    /** Counts: [0] opened blocks under y 40, [1] all opened, [2] original fluid changed, [3] opening next to other fluid, [4] changed within 8 of the surface, [5] surface top blocks opened. */
    private static long[] tally(Result r) {
        long[] n = new long[6];
        for (int i = 0; i < r.after.length; i++) {
            ChunkPrimer b = r.before[i];
            ChunkPrimer a = r.after[i];
            int cx = BASE + i / CHUNKS;
            int cz = BASE + i % CHUNKS;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int h = height((cx << 4) + x, (cz << 4) + z);
                    for (int y = 0; y < 256; y++) {
                        IBlockState was = b.getBlockState(x, y, z);
                        IBlockState now = a.getBlockState(x, y, z);
                        if (was == now) {
                            continue;
                        }
                        if (fluid(was.getBlock())) {
                            n[2]++;
                        }
                        Block nb = now.getBlock();
                        boolean open = nb == Blocks.AIR || nb == Blocks.WATER || nb == Blocks.LAVA;
                        if (open) {
                            n[1]++;
                            if (y < 40) {
                                n[0]++;
                            }
                            if (y == h && h >= 63) {
                                n[5]++;
                            }
                            int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
                            for (int[] o : d) {
                                int nx = x + o[0];
                                int ny = y + o[1];
                                int nz = z + o[2];
                                if (nx < 0 || nx > 15 || nz < 0 || nz > 15 || ny < 0 || ny > 255) {
                                    continue;
                                }
                                Block w = b.getBlockState(nx, ny, nz).getBlock();
                                if (fluid(w) && w != nb) {
                                    n[3]++;
                                }
                            }
                        }
                        if (y > h - 8) {
                            n[4]++;
                        }
                    }
                }
            }
        }
        return n;
    }

    // ---- tests ----

    private void masterOff(Check c) {
        CaveOverride.forceForTest(true);
        ModConfig.caves.override112Caves = false;
        c.ok(same(carve(c, new MapGenCaves()), carve(c, new CaveWeights.OldCaves())),
            "override112Caves off: 1.12 caves are vanilla's");
        c.ok(same(carve(c, new MapGenRavine()), carve(c, new CaveWeights.OldRavines())),
            "override112Caves off: 1.12 ravines are vanilla's");
        ModConfig.caves.override112Caves = true;
        CaveOverride.forceForTest(false);
        c.ok(same(carve(c, new MapGenCaves()), carve(c, new CaveWeights.OldCaves())),
            "a world made without the override keeps vanilla 1.12 caves");
    }

    private void carving(Check c) {
        CaveOverride.forceForTest(true);
        Result vanilla = carve(c, new MapGenCaves());
        Result modern = carve(c, new CaveWeights.OldCaves());
        long[] v = tally(vanilla);
        long[] m = tally(modern);
        CavesAndCliffsBackport.LOGGER.info("caveoverride: 1.12 caves {} open ({} under y 40), {} ms/chunk; 1.18 caves {} open ({} under y 40), "
            + "{} surface openings, {} ms/chunk", v[1], v[0], String.format("%.2f", vanilla.ms), m[1], m[0], m[5],
            String.format("%.2f", modern.ms));
        c.ok(!same(vanilla, modern), "override on: the caves are not 1.12's");
        c.ok(m[0] > 0, "override on: caves under y 40 (" + m[0] + ")");
        c.eq(0L, m[2], "override on: no original water, lava or ice changes");
        c.eq(0L, m[3], "override on: no new opening touches a different original fluid");
        c.ok(m[5] > 0, "override on: some caves open at the surface (" + m[5] + ")");
        int wet = 0, hard = 0;
        for (ChunkPrimer p : modern.after) {
            for (int i = 0; i < 256; i++) {
                for (int y = 1; y < 20; y++) {
                    if (p.getBlockState(i & 15, y + 1, i >> 4).getBlock() == Blocks.WATER) {
                        Block below = p.getBlockState(i & 15, y, i >> 4).getBlock();
                        wet += below == Blocks.LAVA ? 1 : 0;
                        hard += below == Blocks.OBSIDIAN ? 1 : 0;
                    }
                }
            }
        }
        c.eq(0, wet, "override on: no lava right under water");
        CavesAndCliffsBackport.LOGGER.info("SELFTEST caveoverride: {} obsidian under water", hard);
        Result ravines = carve(c, new CaveWeights.OldRavines());
        c.eq(0L, tally(ravines)[1], "override on: 1.12 ravines carve nothing (1.18 canyons run with the caves)");
    }

    private void openingsOff(Check c) {
        CaveOverride.forceForTest(true);
        ModConfig.caves.overrideSurfaceOpenings = false;
        long[] m = tally(carve(c, new CaveWeights.OldCaves()));
        ModConfig.caves.overrideSurfaceOpenings = true;
        c.eq(0L, m[4], "openings off: nothing within 8 blocks of the surface changes");
        c.ok(m[0] > 0, "openings off: caves still under y 40");
    }

    private void switches(Check c) {
        CaveOverride.forceForTest(true);
        long all = tally(carve(c, new CaveWeights.OldCaves()))[1];
        ModConfig.caves.overrideNoiseCaves = false;
        long carvers = tally(carve(c, new CaveWeights.OldCaves()))[1];
        ModConfig.caves.overrideNoiseCaves = true;
        ModConfig.caves.overrideCarvers = false;
        long noise = tally(carve(c, new CaveWeights.OldCaves()))[1];
        ModConfig.caves.overrideNoiseCaves = false;
        long none = tally(carve(c, new CaveWeights.OldCaves()))[1];
        ModConfig.caves.overrideNoiseCaves = true;
        ModConfig.caves.overrideCarvers = true;
        c.ok(carvers > 0 && carvers < all, "noise caves off: carvers alone carve less (" + carvers + " of " + all + ")");
        c.ok(noise > 0 && noise < all, "carvers off: noise caves alone carve less (" + noise + " of " + all + ")");
        c.eq(0L, none, "noise caves and carvers off: nothing");
        ModConfig.caves.overrideAquifers = false;
        Result dry = carve(c, new CaveWeights.OldCaves());
        ModConfig.caves.overrideAquifers = true;
        long lavaHigh = 0;
        for (ChunkPrimer p : dry.after) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = 1; y < 63; y++) {
                        Block b = p.getBlockState(x, y, z).getBlock();
                        if (b == Blocks.LAVA && y >= 10) {
                            lavaHigh++;
                        }
                    }
                }
            }
        }
        c.eq(0L, lavaHigh, "aquifers off: no lava at y 10 and up");
    }

    /**
     * A real 1.12 overworld generator for this seed: the same biomes with the override on and off. Then its time per
     * chunk with each, best of three alternating rounds after a warm-up, on fresh chunks every round.
     */
    private void realGenerator(Check c) {
        CaveOverride.forceForTest(false);
        byte[][] off = biomes(c, 5000);
        CaveOverride.forceForTest(true);
        byte[][] on = biomes(c, 5000);
        boolean same = true;
        for (int i = 0; i < off.length; i++) {
            same &= Arrays.equals(off[i], on[i]);
        }
        c.ok(same, "1.12 generator: biomes the same with the override on and off");
        double bestOff = Double.MAX_VALUE;
        double bestOn = Double.MAX_VALUE;
        // The same chunks both ways, the order swapped every round.
        for (int round = 0; round < 6; round++) {
            int at = 6000 + round * 10;
            for (int k = 0; k < 2; k++) {
                boolean modern = (round + k) % 2 == 1;
                CaveOverride.forceForTest(modern);
                long t0 = System.nanoTime();
                biomes(c, at);
                double ms = (System.nanoTime() - t0) / 1e6 / 64;
                if (round > 1) {
                    if (modern) {
                        bestOn = Math.min(bestOn, ms);
                    } else {
                        bestOff = Math.min(bestOff, ms);
                    }
                }
            }
        }
        CavesAndCliffsBackport.LOGGER.info("caveoverride: 1.12 generator (generateChunk, no population), best of 4 x 64 chunks: "
            + "{} ms/chunk with 1.12 caves, {} with 1.18 caves", String.format("%.2f", bestOff), String.format("%.2f", bestOn));
    }

    private static byte[][] biomes(Check c, int at) {
        ChunkGeneratorOverworld gen = new ChunkGeneratorOverworld(c.world, c.world.getSeed(), true, "");
        byte[][] out = new byte[64][];
        for (int i = 0; i < 64; i++) {
            Chunk chunk = gen.generateChunk(at + i / 8, at + i % 8);
            out[i] = chunk.getBiomeArray().clone();
        }
        return out;
    }

    private void savedChoice(Check c) throws Exception {
        CaveOverride.forceForTest(null);
        File fresh = Files.createTempDirectory("ccoverride").toFile();
        File old = Files.createTempDirectory("ccoverride").toFile();
        new File(old, "region").mkdirs();
        new File(old, "region/r.0.0.mca").createNewFile();
        WorldInfo info = new WorldInfo(c.world.getWorldInfo().cloneNBTCompound(null));
        info.setTerrainType(WorldType.DEFAULT);
        CaveOverride.worldConstructed(c.world, fresh, info);
        CaveOverride.worldConstructed(c.world, old, info);
        c.ok(saved(fresh).getBoolean("Caves"), "a new world is made with the caves override");
        c.ok(!saved(old).getBoolean("Caves"), "an existing world keeps 1.12 caves");
        c.eq(WorldType.DEFAULT, info.getTerrainType(), "surface override off: a new Default world stays Default");
    }

    private void surface(Check c) throws Exception {
        CaveOverride.forceForTest(null);
        ModConfig.caves.override112Surface = true;
        try {
            File fresh = Files.createTempDirectory("ccsurface").toFile();
            File old = Files.createTempDirectory("ccsurface").toFile();
            new File(old, "region").mkdirs();
            new File(old, "region/r.0.0.mca").createNewFile();
            WorldInfo a = new WorldInfo(c.world.getWorldInfo().cloneNBTCompound(null));
            a.setTerrainType(WorldType.DEFAULT);
            WorldInfo b = new WorldInfo(c.world.getWorldInfo().cloneNBTCompound(null));
            b.setTerrainType(WorldType.DEFAULT);
            CaveOverride.worldConstructed(c.world, fresh, a);
            CaveOverride.worldConstructed(c.world, old, b);
            if (HeightContent.allowed() && HeightContent.worldType() != null) {
                c.eq(HeightContent.worldType(), a.getTerrainType(), "surface override: a new Default world is made as Caves & Cliffs");
                c.ok(saved(fresh).getBoolean("Surface"), "surface override: saved with the world");
                // Loaded again with level.dat still saying default (written at the next save): it switches again.
                WorldInfo again = new WorldInfo(c.world.getWorldInfo().cloneNBTCompound(null));
                again.setTerrainType(WorldType.DEFAULT);
                CaveOverride.worldConstructed(c.world, fresh, again);
                c.eq(HeightContent.worldType(), again.getTerrainType(), "surface override: kept when level.dat lags");
            } else {
                c.eq(WorldType.DEFAULT, a.getTerrainType(), "surface override with extended height off: stays Default");
            }
            c.eq(WorldType.DEFAULT, b.getTerrainType(), "surface override: an existing Default world keeps its terrain");
            c.ok(!saved(old).getBoolean("Surface"), "surface override: not saved for an existing world");
        } finally {
            ModConfig.caves.override112Surface = false;
        }
    }

    /** The Create New World notice key and the load-change query (upgrade.LoadChanges). */
    private void notices(Check c) throws Exception {
        restore(new ModConfig.Caves());
        String caves = CavesAndCliffsBackport.MOD_ID + ".createworld.caves";
        c.eq(caves, CaveOverride.createNoticeKey(WorldType.DEFAULT), "notice: Default gets the caves notice");
        c.eq(caves, CaveOverride.createNoticeKey(WorldType.AMPLIFIED), "notice: Amplified gets the caves notice");
        c.eq(null, CaveOverride.createNoticeKey(HeightContent.worldType()), "notice: none for the Caves & Cliffs type");
        c.eq(null, CaveOverride.createNoticeKey(WorldType.FLAT), "notice: none for Superflat");
        ModConfig.caves.override112Surface = true;
        if (HeightContent.allowed() && HeightContent.worldType() != null) {
            c.eq(CavesAndCliffsBackport.MOD_ID + ".createworld.surface", CaveOverride.createNoticeKey(WorldType.DEFAULT),
                    "notice: Default gets the surface notice with the surface override");
        }
        c.eq(caves, CaveOverride.createNoticeKey(WorldType.LARGE_BIOMES), "notice: Large Biomes keeps the caves notice");
        ModConfig.caves.override112Caves = false;
        c.eq(null, CaveOverride.createNoticeKey(WorldType.LARGE_BIOMES), "notice: none with every override off");
        restore(new ModConfig.Caves());

        File old = Files.createTempDirectory("ccload").toFile();
        new File(old, "region").mkdirs();
        new File(old, "region/r.0.0.mca").createNewFile();
        File made = Files.createTempDirectory("ccload").toFile();
        WorldInfo info = new WorldInfo(c.world.getWorldInfo().cloneNBTCompound(null));
        info.setTerrainType(WorldType.DEFAULT);
        CaveOverride.worldConstructed(c.world, made, info);
        c.eq(null, CaveOverride.loadChange(old, info), "load change: none without overrideExistingWorlds");
        ModConfig.caves.overrideExistingWorlds = true;
        c.eq(CavesAndCliffsBackport.MOD_ID + ".loadchange.caves", CaveOverride.loadChange(old, info),
                "load change: an existing 1.12-caves world would get 1.18 caves");
        c.ok(!new File(old, "data/" + CavesAndCliffsBackport.MOD_ID + "_overrides.dat").exists(),
                "load change: writes nothing");
        c.eq(null, CaveOverride.loadChange(made, info), "load change: none for a world made with the override");
        restore(new ModConfig.Caves());
    }

    private static NBTTagCompound saved(File dir) throws Exception {
        try (FileInputStream in = new FileInputStream(new File(dir, "data/" + CavesAndCliffsBackport.MOD_ID + "_overrides.dat"))) {
            return CompressedStreamTools.readCompressed(in);
        }
    }
}
