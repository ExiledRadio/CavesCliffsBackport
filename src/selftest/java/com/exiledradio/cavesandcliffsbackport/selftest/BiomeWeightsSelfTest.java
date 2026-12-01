package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.worldgen.BiomeWeights;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.common.CaveRegions;
import com.exiledradio.cavesandcliffsbackport.common.PacketCaveRegions;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import java.util.Random;

/**
 * Backport Core's {@code biomes.weights} on the 1.12 cave regions: weight 1 is today's regions to the block, 0 none, 2 about twice
 * the share; the thresholds reach clients; and the census of seed 12345 (every 16 blocks over +-8192, three heights)
 * for weights 1, 0 and 3, logged as "SELFTEST CENSUS".
 */
final class BiomeWeightsSelfTest implements SelfTest {

    @Override
    public String name() {
        return "biomeweights";
    }

    @Override
    public void run(Check c) throws Exception {
        String[] saved = CoreConfig.biomes.weights;
        try {
            parser(c);
            weightOne(c);
            weightZero(c);
            weightTwo(c);
            cap(c);
            packet(c);
            census(c);
        } finally {
            CoreConfig.biomes.weights = saved;
        }
    }

    private static void set(String lush, String dripstone) {
        CoreConfig.biomes.weights = new String[] {"cavesandcliffsbackport:lush_caves=" + lush, "cavesandcliffsbackport:dripstone_caves=" + dripstone};
    }

    private void parser(Check c) {
        String id = CavesAndCliffsBackport.MOD_ID;
        String[] lines = {"cavesandcliffsbackport:lush_caves=3", "dripstone_caves=nope", "other=5", "gamedropsbackport:dripstone_caves=0"};
        c.eq(3.0D, BiomeWeights.parse(lines, id, "lush_caves", 1.0D, CavesAndCliffsBackport.LOGGER), "a namespaced key is read");
        c.eq(1.0D, BiomeWeights.parse(lines, id, "dripstone_caves", 1.0D, CavesAndCliffsBackport.LOGGER),
                "an unreadable number is 1, and another mod's line is not this mod's");
        c.eq(1.0D, BiomeWeights.parse(new String[0], id, "lush_caves", 1.0D, CavesAndCliffsBackport.LOGGER), "a missing line is 1");
        c.eq(1.0D, BiomeWeights.parse(new String[] {"lush_caves=-2"}, id, "lush_caves", 1.0D, CavesAndCliffsBackport.LOGGER), "a negative number is 1");
        c.ok(BiomeWeights.registered(id, "lush_caves") != null && BiomeWeights.registered(id, "dripstone_caves") != null,
                "both cave biomes are on Core's Biome Weights page");
        CoreConfig.biomes.weights = new String[] {"cavesandcliffsbackport:lush_caves=2"};
        c.eq(2.0D, CavesAndCliffsBackport.BIOME_WEIGHTS.get("lush_caves"), "Core's list is what this mod reads");
    }

    /** The noise test as it was before weights, for comparison. */
    private static CaveRegions.Region old(long key, int x, int y, int z) {
        double n = CaveRegions.noiseKeyed(key, x, y, z);
        return n > 0.40 ? CaveRegions.Region.DRIPSTONE : n < -0.40 ? CaveRegions.Region.LUSH : CaveRegions.Region.NONE;
    }

    private void weightOne(Check c) {
        CoreConfig.biomes.weights = new String[] {"lush_caves=1", "dripstone_caves=1"};
        c.ok(CaveRegions.threshold(1.0D) == CaveRegions.THRESHOLD, "weight 1 is exactly the old threshold");
        c.ok(CaveRegions.lushThreshold() == 0.40 && CaveRegions.dripstoneThreshold() == 0.40, "both at 0.40 by default");
        long seed = 12345L, key = CaveRegions.key(seed);
        Random r = new Random(5);
        int differ = 0, inRegions = 0;
        for (int i = 0; i < 200000; i++) {
            int x = r.nextInt(40000) - 20000, y = r.nextInt(128), z = r.nextInt(40000) - 20000;
            CaveRegions.Region now = CaveRegions.at(seed, x, y, z);
            if (now != old(key, x, y, z)) {
                differ++;
            }
            if (now != CaveRegions.Region.NONE) {
                inRegions++;
            }
        }
        c.eq(0, differ, "weight 1 gives today's regions at 200000 positions");
        c.ok(inRegions > 20000, "and those include regions: " + inRegions);
        // An empty list is weight 1 too.
        CoreConfig.biomes.weights = new String[0];
        c.ok(CaveRegions.lushThreshold() == 0.40 && CaveRegions.dripstoneThreshold() == 0.40, "no lines: the old threshold");
    }

    private void weightZero(Check c) {
        set("0", "0");
        long seed = 12345L;
        Random r = new Random(6);
        int found = 0;
        for (int i = 0; i < 200000; i++) {
            if (CaveRegions.at(seed, r.nextInt(40000) - 20000, r.nextInt(128), r.nextInt(40000) - 20000) != CaveRegions.Region.NONE) {
                found++;
            }
        }
        c.eq(0, found, "weight 0: no region anywhere");
        boolean may = false;
        for (int x = -4096; x < 4096 && !may; x += 64) {
            may = CaveRegions.mayContain(seed, CaveRegions.Region.LUSH, x, 0, 4, 124)
                    || CaveRegions.mayContain(seed, CaveRegions.Region.DRIPSTONE, x, 0, 4, 124);
        }
        c.ok(!may, "weight 0: mayContain says no");
        // One off, the other on: the other is unchanged.
        set("0", "1");
        r = new Random(7);
        int lush = 0, dripDiffer = 0;
        long key = CaveRegions.key(seed);
        for (int i = 0; i < 100000; i++) {
            int x = r.nextInt(40000) - 20000, y = r.nextInt(128), z = r.nextInt(40000) - 20000;
            CaveRegions.Region now = CaveRegions.at(seed, x, y, z);
            if (now == CaveRegions.Region.LUSH) {
                lush++;
            }
            if ((now == CaveRegions.Region.DRIPSTONE) != (old(key, x, y, z) == CaveRegions.Region.DRIPSTONE)) {
                dripDiffer++;
            }
        }
        c.ok(lush == 0 && dripDiffer == 0, "lush 0, dripstone 1: no lush, dripstone as before (" + lush + ", " + dripDiffer + ")");
    }

    private static double[] shares(long seed, int samples, int seedR) {
        Random r = new Random(seedR);
        int lush = 0, drip = 0;
        for (int i = 0; i < samples; i++) {
            CaveRegions.Region at = CaveRegions.at(seed, r.nextInt(200000) - 100000, r.nextInt(128), r.nextInt(200000) - 100000);
            if (at == CaveRegions.Region.LUSH) {
                lush++;
            } else if (at == CaveRegions.Region.DRIPSTONE) {
                drip++;
            }
        }
        return new double[] {(double) lush / samples, (double) drip / samples};
    }

    private void weightTwo(Check c) {
        for (long seed : new long[] {12345L, -77L, 98765432123L}) {
            set("1", "1");
            double[] one = shares(seed, 300000, 8);
            set("2", "2");
            double[] two = shares(seed, 300000, 8);
            double lush = two[0] / one[0], drip = two[1] / one[1];
            c.ok(lush > 1.75 && lush < 2.25, "seed " + seed + ": weight 2 about doubles lush: " + one[0] + " -> " + two[0]);
            c.ok(drip > 1.75 && drip < 2.25, "seed " + seed + ": weight 2 about doubles dripstone: " + one[1] + " -> " + two[1]);
            // Higher keeps every default region (a lower threshold contains the old tail).
            set("2", "2");
            c.ok(CaveRegions.lushThreshold() < 0.40 && CaveRegions.dripstoneThreshold() < 0.40, "weight 2 lowers both thresholds");
        }
        set("0.5", "0.5");
        double half = CaveRegions.lushThreshold();
        c.ok(half > 0.40 && half < 1.0, "weight 0.5 raises the threshold: " + half);
        c.ok(Math.abs(CaveRegions.share(half) / CaveRegions.share(0.40) - 0.5) < 0.01, "and halves the measured share");
    }

    private void cap(Check c) {
        set("1000", "1000");
        c.ok(CaveRegions.lushThreshold() == CaveRegions.MIN_THRESHOLD && CaveRegions.dripstoneThreshold() == CaveRegions.MIN_THRESHOLD,
                "a huge weight stops at the minimum threshold");
        long seed = 12345L;
        Random r = new Random(9);
        int touching = 0;
        for (int i = 0; i < 100000; i++) {
            int x = r.nextInt(40000) - 20000, y = 1 + r.nextInt(126), z = r.nextInt(40000) - 20000;
            CaveRegions.Region here = CaveRegions.at(seed, x, y, z);
            if (here == CaveRegions.Region.NONE) {
                continue;
            }
            CaveRegions.Region other = here == CaveRegions.Region.LUSH ? CaveRegions.Region.DRIPSTONE : CaveRegions.Region.LUSH;
            for (int d = -1; d <= 1; d += 2) {
                if (CaveRegions.at(seed, x + d, y, z) == other || CaveRegions.at(seed, x, y + d, z) == other
                        || CaveRegions.at(seed, x, y, z + d) == other) {
                    touching++;
                }
            }
        }
        c.eq(0, touching, "at the cap, lush and dripstone never touch");
        CavesAndCliffsBackport.LOGGER.info("SELFTEST CENSUS cap: one tail at most {}% of the underground",
                String.format("%.2f", 100 * CaveRegions.share(CaveRegions.MIN_THRESHOLD)));
    }

    private void packet(Check c) {
        set("0", "3");
        ByteBuf buf = Unpooled.buffer();
        new PacketCaveRegions(42L, true, true, CaveRegions.lushThreshold(), CaveRegions.dripstoneThreshold()).toBytes(buf);
        PacketCaveRegions back = new PacketCaveRegions();
        back.fromBytes(buf);
        ByteBuf again = Unpooled.buffer();
        back.toBytes(again);
        again.skipBytes(9);
        c.ok(Double.isInfinite(again.readDouble()) && again.readDouble() == CaveRegions.dripstoneThreshold(),
                "the packet carries the server's thresholds, infinite for off");
        // A server from before weights sends 9 bytes: the default thresholds.
        ByteBuf old = Unpooled.buffer();
        old.writeLong(42L);
        old.writeByte(3);
        PacketCaveRegions fromOld = new PacketCaveRegions();
        fromOld.fromBytes(old);
        ByteBuf out = Unpooled.buffer();
        fromOld.toBytes(out);
        out.skipBytes(9);
        c.ok(out.readDouble() == 0.40 && out.readDouble() == 0.40, "a packet without thresholds means 0.40");
    }

    /** Seed 12345, every 16 blocks over +-8192 in x and z, at y 12, 32 and 52. */
    private void census(Check c) {
        long seed = 12345L;
        String[] weights = {"1", "0", "3"};
        double[] lushShare = new double[3];
        for (int w = 0; w < weights.length; w++) {
            set(weights[w], weights[w]);
            long lush = 0, drip = 0, n = 0;
            for (int x = -8192; x < 8192; x += 16) {
                for (int z = -8192; z < 8192; z += 16) {
                    for (int y = 12; y <= 52; y += 20) {
                        CaveRegions.Region at = CaveRegions.at(seed, x, y, z);
                        if (at == CaveRegions.Region.LUSH) {
                            lush++;
                        } else if (at == CaveRegions.Region.DRIPSTONE) {
                            drip++;
                        }
                        n++;
                    }
                }
            }
            lushShare[w] = (double) lush / n;
            CavesAndCliffsBackport.LOGGER.info("SELFTEST CENSUS seed 12345 weight {}: lush {}% dripstone {}% (thresholds {} / {}, {} samples)",
                    weights[w], String.format("%.3f", 100.0 * lush / n), String.format("%.3f", 100.0 * drip / n),
                    String.format("%.4f", CaveRegions.lushThreshold()), String.format("%.4f", CaveRegions.dripstoneThreshold()), n);
        }
        c.eq(0.0D, lushShare[1], "census: weight 0 has no lush");
        double ratio = lushShare[2] / lushShare[0];
        c.ok(ratio > 2.6 && ratio < 3.4, "census: weight 3 about triples lush: x" + ratio);
    }
}
