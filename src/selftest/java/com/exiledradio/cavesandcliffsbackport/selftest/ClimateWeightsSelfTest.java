package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.terrain.core.BiomeSource;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Climate;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ClimateWeights;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ColumnCache;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Editions;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;

import java.util.Arrays;
import java.util.Locale;

/**
 * Backport Core's biome weights in the 1.18 terrain ({@link ClimateWeights}), on seed 12345's climate at a grid other
 * than the calibration's: all 1 is the plain climate; each weight scales its biome's share (0 none, below 1 a subset
 * of its weight-1 places, above 1 a superset); a border only moves between biomes of one kind (land, ocean, river,
 * shore); underground biomes scale at depth; and two at once settle together.
 */
final class ClimateWeightsSelfTest implements SelfTest {

    private static final long SEED = 12345L;
    private static final int GRID = 96;
    private static final int SPACING = 320;
    private static final int OFFSET = 137;
    /** Quart y levels for the underground shares (y -56 to 40). */
    private static final int[] QYS = {-14, -10, -6, -2, 2, 6, 10};

    @Override
    public String name() {
        return "climateweights";
    }

    @Override
    public void run(Check c) throws Exception {
        int editions = Editions.ALL;
        OverworldNoise noise = new OverworldNoise(SEED, editions);
        Climate plain = new Climate(editions);
        Sample base = sample(noise, plain);

        double[] ones = weights();
        ones[Biomes.NETHER_WASTES] = 3.0D;
        c.ok(ClimateWeights.create(noise, editions, ones, null).leafCount() == plain.leafCount()
                && Arrays.equals(sample(noise, ClimateWeights.create(noise, editions, ones, null)).surface, base.surface),
                "every overworld weight 1 (a nether biome's ignored): the plain climate, every column the same");

        one(c, noise, editions, base, Biomes.MANGROVE_SWAMP, 5.0D);
        one(c, noise, editions, base, Biomes.MANGROVE_SWAMP, 0.5D);
        one(c, noise, editions, base, Biomes.MANGROVE_SWAMP, 0.0D);
        one(c, noise, editions, base, Biomes.WARM_OCEAN, 3.0D);
        one(c, noise, editions, base, Biomes.CHERRY_GROVE, 2.0D);
        one(c, noise, editions, base, Biomes.PALE_GARDEN, 0.25D);
        one(c, noise, editions, base, Biomes.BAMBOO_JUNGLE, 2.0D);
        one(c, noise, editions, base, Biomes.DAPPLED_FOREST, 0.0D);
        one(c, noise, editions, base, Biomes.LUSH_CAVES, 2.0D);
        one(c, noise, editions, base, Biomes.DRIPSTONE_CAVES, 0.5D);
        one(c, noise, editions, base, Biomes.DEEP_DARK, 2.0D);
        one(c, noise, editions, base, Biomes.SULFUR_CAVES, 0.0D);

        double[] two = weights();
        two[Biomes.WARM_OCEAN] = 3.0D;
        two[Biomes.LUKEWARM_OCEAN] = 0.5D;
        StringBuilder log = new StringBuilder();
        Sample s = sample(noise, ClimateWeights.create(noise, editions, two, log));
        ratio(c, base, s, Biomes.WARM_OCEAN, 3.0D, "warm ocean x3 with lukewarm x0.5");
        ratio(c, base, s, Biomes.LUKEWARM_OCEAN, 0.5D, "lukewarm ocean x0.5 with warm x3");
        System.out.println("SELFTEST CLIMATEWEIGHTS warm 3 + lukewarm 0.5: " + log);
    }

    private static double[] weights() {
        double[] w = new double[Biomes.COUNT];
        Arrays.fill(w, 1.0D);
        return w;
    }

    private void one(Check c, OverworldNoise noise, int editions, Sample base, int biome, double weight) {
        double[] w = weights();
        w[biome] = weight;
        StringBuilder log = new StringBuilder();
        Sample s = sample(noise, ClimateWeights.create(noise, editions, w, log));
        String what = Biomes.name(biome) + " x" + weight;
        System.out.println("SELFTEST CLIMATEWEIGHTS " + what + ": " + log);
        ratio(c, base, s, biome, weight, what);
        boolean deep = s.deep(biome);
        int[] b0 = deep ? base.under : base.surface;
        int[] b1 = deep ? s.under : s.surface;
        int lost = 0, gained = 0, crossed = 0, others = 0;
        for (int i = 0; i < b0.length; i++) {
            if (b0[i] == biome && b1[i] != biome) {
                lost++;
            }
            if (b0[i] != biome && b1[i] == biome) {
                gained++;
            }
            if (!deep && b0[i] != b1[i] && category(b0[i]) != category(b1[i])) {
                crossed++;
            }
            if (b0[i] != b1[i] && b0[i] != biome && b1[i] != biome) {
                others++;
            }
        }
        if (weight > 1.0D) {
            c.ok(lost == 0, what + ": keeps every weight-1 place (lost " + lost + ")");
        } else {
            c.ok(gained == 0, what + ": only within its weight-1 places (gained " + gained + ")");
        }
        c.ok(crossed == 0, what + ": no border moves between land, ocean, river and shore (" + crossed + ")");
        c.ok(others == 0, what + ": no other biome trades places with a third (" + others + ")");
    }

    private static void ratio(Check c, Sample base, Sample s, int biome, double weight, String what) {
        double b = base.share(biome), got = s.share(biome);
        String text = String.format(Locale.ROOT, "%s: %.3f%% -> %.3f%%", what, 100.0D * b, 100.0D * got);
        if (!c.ok(b > 0.0D, what + ": the biome is in seed 12345's sample (" + b + ")")) {
            return;
        }
        if (weight == 0.0D) {
            c.ok(got == 0.0D, text + ", none at 0");
        } else {
            double r = got / b / weight;
            c.ok(r > 0.75D && r < 1.33D, text + String.format(Locale.ROOT, ", %.2f of the weight", r));
        }
    }

    private static int category(int b) {
        if (b >= Biomes.WARM_OCEAN && b <= Biomes.DEEP_FROZEN_OCEAN) {
            return 1;
        }
        if (b == Biomes.RIVER || b == Biomes.FROZEN_RIVER) {
            return 2;
        }
        if (b == Biomes.BEACH || b == Biomes.SNOWY_BEACH || b == Biomes.STONY_SHORE) {
            return 3;
        }
        return b == Biomes.MUSHROOM_FIELDS ? 4 : 0;
    }

    private static final class Sample {
        final int[] surface = new int[GRID * GRID];
        final int[] under = new int[GRID * GRID * QYS.length];

        boolean deep(int biome) {
            return biome == Biomes.LUSH_CAVES || biome == Biomes.DRIPSTONE_CAVES || biome == Biomes.DEEP_DARK
                    || biome == Biomes.SULFUR_CAVES || biome == Biomes.ICE_CAVES;
        }

        double share(int biome) {
            int[] a = deep(biome) ? under : surface;
            int n = 0;
            for (int v : a) {
                n += v == biome ? 1 : 0;
            }
            return n / (double) a.length;
        }
    }

    private static Sample sample(OverworldNoise noise, Climate climate) {
        Sample s = new Sample();
        BiomeSource source = new BiomeSource(noise, new ColumnCache(noise), climate);
        Climate.Column col = climate.newColumn();
        long[] t = new long[7];
        for (int gx = 0; gx < GRID; gx++) {
            for (int gz = 0; gz < GRID; gz++) {
                int qx = ((gx - GRID / 2) * SPACING + OFFSET) >> 2;
                int qz = ((gz - GRID / 2) * SPACING + OFFSET) >> 2;
                int i = gx * GRID + gz;
                source.target(qx, 0, qz, t);
                climate.column(col, t[Climate.TEMPERATURE], t[Climate.HUMIDITY], t[Climate.CONTINENTALNESS],
                        t[Climate.EROSION], t[Climate.WEIRDNESS]);
                s.surface[i] = climate.biome(col, 0L);
                for (int y = 0; y < QYS.length; y++) {
                    s.under[i * QYS.length + y] = source.biome(qx, QYS[y], qz);
                }
            }
        }
        return s;
    }
}
