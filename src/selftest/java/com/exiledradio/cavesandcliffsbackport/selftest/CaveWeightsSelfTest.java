package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.caves.CaveWeights;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.CaveSettings;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BiomeSource;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Carvers;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ChunkFiller;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Climate;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ColumnCache;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import com.exiledradio.cavesandcliffsbackport.terrain.core.SurfaceBuilder;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.MapGenBase;
import net.minecraft.world.gen.MapGenCaves;
import net.minecraft.world.gen.MapGenRavine;

import java.util.Arrays;

/**
 * The {@code caves} category's carver and noise cave settings (docs/CAVE_WEIGHTS.md): the defaults are vanilla's
 * instance and give the same blocks as before; chance 0 and kinds off leave no caves; ranges hold; a higher chance
 * carves more; 1.12's wrapped generators are vanilla's at the defaults.
 */
final class CaveWeightsSelfTest implements SelfTest {

    private static final long SEED = 12345L;
    /** Chunks per measurement: a 7 x 7 block. */
    private static final int R = 3;

    @Override
    public String name() {
        return "caveweights";
    }

    @Override
    public void run(Check c) throws Exception {
        ModConfig.Caves saved = copy(ModConfig.caves);
        // The 1.12 wrappers are measured as 1.12's: the 1.18 cave override (caveoverride's own test) is off here.
        com.exiledradio.cavesandcliffsbackport.caves.CaveOverride.forceForTest(false);
        try {
            defaults(c);
            noCaves(c);
            carverRange(c);
            noiseRange(c);
            moreCaves(c);
            oldCarvers(c);
        } finally {
            restore(saved);
            com.exiledradio.cavesandcliffsbackport.caves.CaveOverride.forceForTest(null);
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

    private static void reset() throws IllegalAccessException {
        restore(new ModConfig.Caves());
    }

    private static void allOff() throws IllegalAccessException {
        reset();
        ModConfig.Caves k = ModConfig.caves;
        k.caveChance = 0;
        k.extraCaveChance = 0;
        k.canyonChance = 0;
        k.cheeseCaves = false;
        k.spaghettiCaves = false;
        k.entranceCaves = false;
        k.noodleCaves = false;
    }

    // ---- measuring ----

    /**
     * Open (air, cave air, water, lava) blocks per y (index y + 64) over the 7 x 7 chunks around 0, 0, as the noise
     * fill, the surface and the carvers leave them (before features, which react to caves: geodes, for one).
     */
    private static long[] open() {
        long[] byY = new long[Pipeline.HEIGHT];
        OverworldNoise noise = new OverworldNoise(SEED);
        ColumnCache columns = new ColumnCache(noise);
        BiomeSource biomes = new BiomeSource(noise, columns, new Climate());
        ChunkFiller filler = new ChunkFiller(noise, columns);
        SurfaceBuilder surface = new SurfaceBuilder(noise, columns, biomes);
        Carvers carvers = new Carvers(noise, columns, surface);
        char[] b = new char[16 * 16 * Pipeline.HEIGHT];
        for (int cx = -R; cx <= R; cx++) {
            for (int cz = -R; cz <= R; cz++) {
                filler.fill(cx, cz, b);
                surface.build(cx, cz, b);
                carvers.carve(cx, cz, b);
                for (int i = 0; i < b.length; i++) {
                    int code = b[i];
                    if (code == BlockCodes.AIR || code == BlockCodes.CAVE_AIR || code == BlockCodes.WATER
                            || code == BlockCodes.LAVA) {
                        byY[i % Pipeline.HEIGHT]++;
                    }
                }
            }
        }
        return byY;
    }

    private static long sum(long[] byY, int fromY, int toY) {
        long n = 0;
        for (int y = fromY; y <= toY; y++) {
            n += byY[y - Pipeline.MIN_Y];
        }
        return n;
    }

    // ---- checks ----

    private void defaults(Check c) throws Exception {
        reset();
        c.ok(CaveSettings.current() == CaveSettings.VANILLA, "the default settings are vanilla's own instance");
        c.ok(CaveSettings.current().noiseVanilla(), "by default no noise cave kind is closed anywhere");
        c.eq(1.0D, CaveSettings.current().chance(CaveSettings.CAVE), "cave chance 1");
        c.eq(-56, CaveSettings.current().minY(CaveSettings.CAVE), "cave from y -56");
        c.eq(180, CaveSettings.current().maxY(CaveSettings.CAVE), "cave to y 180");
        c.eq(47, CaveSettings.current().maxY(CaveSettings.CAVE_EXTRA_UNDERGROUND), "deep caves to y 47");
        c.eq(10, CaveSettings.current().minY(CaveSettings.CANYON), "canyons from y 10");
        c.eq(67, CaveSettings.current().maxY(CaveSettings.CANYON), "canyons to y 67");
        ModConfig.caves.caveChance = 2;
        c.ok(CaveSettings.current() != CaveSettings.VANILLA, "a changed setting gives new settings");
        reset();
        c.ok(CaveSettings.current() == CaveSettings.VANILLA, "and back to vanilla's when undone");
        // The same seed made with the settings at vanilla twice, once through a changed snapshot in between.
        long[] a = open();
        ModConfig.caves.canyonChance = 20;
        open();
        reset();
        long[] b = open();
        c.ok(Arrays.equals(a, b), "default chunks are the same after the settings were changed and changed back");
        CavesAndCliffsBackport.LOGGER.info("SELFTEST CAVEWEIGHTS default open blocks y-60..-10 {} y-10..60 {} 60..200 {}",
            sum(a, -60, -10), sum(a, -10, 60), sum(a, 60, 200));
    }

    /** v minus base, per y, never under 0: the blocks the setting opened. */
    private static long[] carved(long[] v, long[] base) {
        long[] d = new long[v.length];
        for (int i = 0; i < v.length; i++) {
            d[i] = Math.max(0L, v[i] - base[i]);
        }
        return d;
    }

    private long[] closedBase;

    private void noCaves(Check c) throws Exception {
        allOff();
        long[] off = open();
        closedBase = off;
        reset();
        long[] on = open();
        long deepOn = sum(on, -60, -40);
        long deepOff = sum(off, -60, -40);
        c.ok(deepOn > 1000, "there are caves deep down by default (" + deepOn + ")");
        c.eq(0L, deepOff, "with every carver at 0 and every noise cave off, nothing is open at y -60..-40");
    }

    private void carverRange(Check c) throws Exception {
        allOff();
        ModConfig.caves.caveChance = 6.6;
        ModConfig.caves.caveMinY = -40;
        ModConfig.caves.caveMaxY = -30;
        long[] d = carved(open(), closedBase);
        long all = sum(d, -63, 319);
        long above = sum(d, 20, 319);
        c.ok(all > 500, "cave carvers started at y -40..-30 carve (" + all + ")");
        c.ok(above * 100 <= all, "hardly anything above y 20 (" + above + " of " + all + ")");
    }

    private void noiseRange(Check c) throws Exception {
        allOff();
        ModConfig.caves.cheeseCaves = true;
        ModConfig.caves.cheeseMinY = -40;
        ModConfig.caves.cheeseMaxY = 0;
        long[] d = carved(open(), closedBase);
        c.ok(sum(d, -40, 0) > 0, "cheese caves open inside y -40..0 (" + sum(d, -40, 0) + ")");
        // 8 blocks of closing, then up to one noise cell (8 blocks) of interpolation.
        c.eq(0L, sum(d, -63, -57) + sum(d, 17, 319), "and nothing changes under y -56 or over y 16");
        allOff();
        ModConfig.caves.noodleCaves = true;
        ModConfig.caves.noodleMinY = 0;
        ModConfig.caves.noodleMaxY = 30;
        d = carved(open(), closedBase);
        c.ok(sum(d, 0, 30) > 0, "noodles open inside y 0..30 (" + sum(d, 0, 30) + ")");
        c.eq(0L, sum(d, -63, -17) + sum(d, 47, 319), "noodles in y 0..30 change nothing under y -16 or over y 46");
    }

    private void moreCaves(Check c) throws Exception {
        reset();
        long base = sum(open(), -55, 40);
        ModConfig.caves.caveChance = 4;
        ModConfig.caves.canyonChance = 20;
        long more = sum(open(), -55, 40);
        c.ok(more > base, "higher chances carve more (" + base + " -> " + more + ")");
    }

    // ---- 1.12 ----

    private static ChunkPrimer stone() {
        ChunkPrimer p = new ChunkPrimer();
        IBlockState s = Blocks.STONE.getDefaultState();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 1; y < 100; y++) {
                    p.setBlockState(x, y, z, s);
                }
            }
        }
        return p;
    }

    /** Open blocks per y over 64 chunks carved by gen. */
    private static long[] carve(Check c, MapGenBase gen) {
        long[] byY = new long[256];
        for (int cx = 0; cx < 8; cx++) {
            for (int cz = 0; cz < 8; cz++) {
                ChunkPrimer p = stone();
                gen.generate(c.world, cx + 4000, cz + 4000, p);
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = 1; y < 100; y++) {
                            if (p.getBlockState(x, y, z).getBlock() != Blocks.STONE) {
                                byY[y]++;
                            }
                        }
                    }
                }
            }
        }
        return byY;
    }

    private static long total(long[] v, int from, int to) {
        long n = 0;
        for (int y = from; y <= to; y++) {
            n += v[y];
        }
        return n;
    }

    private void oldCarvers(Check c) throws Exception {
        reset();
        long[] vanillaCaves = carve(c, new MapGenCaves());
        c.ok(Arrays.equals(vanillaCaves, carve(c, new CaveWeights.OldCaves())), "1.12 caves at the defaults are vanilla's");
        long[] vanillaRavines = carve(c, new MapGenRavine());
        c.ok(Arrays.equals(vanillaRavines, carve(c, new CaveWeights.OldRavines())), "1.12 ravines at the defaults are vanilla's");
        c.ok(total(vanillaCaves, 1, 99) > 0, "vanilla 1.12 caves carve something in 64 chunks");

        ModConfig.caves.oldCaveChance = 0;
        ModConfig.caves.oldRavineChance = 0;
        c.eq(0L, total(carve(c, new CaveWeights.OldCaves()), 1, 99), "1.12 cave chance 0: none");
        c.eq(0L, total(carve(c, new CaveWeights.OldRavines()), 1, 99), "1.12 ravine chance 0: none");

        reset();
        ModConfig.caves.oldCaveChance = 7;
        long always = total(carve(c, new CaveWeights.OldCaves()), 1, 99);
        c.ok(always > total(vanillaCaves, 1, 99), "1.12 cave chance 7 carves more than vanilla");
        ModConfig.caves.oldRavineChance = 20;
        c.ok(total(carve(c, new CaveWeights.OldRavines()), 1, 99) > total(vanillaRavines, 1, 99),
            "1.12 ravine chance 20 carves more than vanilla");

        reset();
        ModConfig.caves.oldCaveChance = 7;
        ModConfig.caves.oldCaveMinY = 70;
        ModConfig.caves.oldCaveMaxY = 80;
        long[] high = carve(c, new CaveWeights.OldCaves());
        long low = total(high, 1, 40);
        long all = total(high, 1, 99);
        c.ok(all > 0 && low * 50 <= all, "1.12 caves started at y 70..80 stay high (" + low + " of " + all + " under y 40)");
        c.eq(70.0D, CaveWeights.mapY(0, 0, 126, 70, 80), "vanilla's lowest start maps to the min");
        c.eq(80.0D, CaveWeights.mapY(126, 0, 126, 70, 80), "vanilla's highest start maps to the max");
    }
}
