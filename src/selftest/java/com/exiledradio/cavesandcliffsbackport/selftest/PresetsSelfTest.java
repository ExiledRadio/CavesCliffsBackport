package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.terrain.ModdedBiomes;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain;
import com.exiledradio.cavesandcliffsbackport.terrain.WorldOptions;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ChunkFiller;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Climate;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Presets;
import net.minecraft.world.WorldServer;

import java.util.Arrays;
import java.util.TreeSet;

/**
 * The Customize screen's settings ({@code presets}, part of "all"): the generator options string (WorldOptions) read
 * and written, the modded share's region weights, and each vanilla preset generating. The fill checksums are the
 * terrain core's on three chunks of seed 42, recorded when the core matched vanilla 1.18.2's Normal, Large Biomes and
 * Amplified block for block (TerrainCheck, docs/TERRAIN_CORE.md); a change to any of them changes the checksum.
 */
final class PresetsSelfTest implements SelfTest {

    private static final int[][] CHUNKS = {{0, 0}, {5, -3}, {-40, 22}};
    private static final long[] FILL = {638618464508L, -639462730961L, 1137700199594L};

    @Override
    public String name() {
        return "presets";
    }

    @Override
    public void run(Check check) throws Exception {
        options(check);
        weights(check);
        fill(check);
        generate(check);
        world(check, check.world);
    }

    /** The generator options string, both ways. */
    private static void options(Check check) {
        check.eq(WorldOptions.DEFAULT, WorldOptions.parse("", null), "an empty generator options string is Normal");
        check.eq(WorldOptions.DEFAULT, WorldOptions.parse(null, null), "no generator options string is Normal");
        check.eq(Presets.AMPLIFIED, WorldOptions.parse("amplified", null).preset, "a bare preset name: amplified");
        check.eq(Presets.LARGE_BIOMES, WorldOptions.parse(" Large_Biomes ", null).preset, "a bare preset name: large_biomes");
        check.eq(Presets.LARGE_BIOMES, WorldOptions.parse("largeBiomes", null).preset, "a bare preset name: largeBiomes");
        StringBuilder problem = new StringBuilder();
        check.eq(WorldOptions.DEFAULT, WorldOptions.parse("mountains", problem), "an unknown preset is Normal");
        check.ok(problem.length() > 0, "an unknown preset is reported (" + problem + ")");
        problem.setLength(0);
        check.eq(WorldOptions.DEFAULT, WorldOptions.parse("{\"preset\":", problem), "broken JSON is Normal");
        check.ok(problem.length() > 0, "broken JSON is reported (" + problem + ")");
        // A 1.12 Customized world's JSON (Default type's options) has none of our keys: Normal, nothing else.
        check.eq(WorldOptions.DEFAULT, WorldOptions.parse("{\"coordinateScale\":684.412,\"seaLevel\":63}", null),
                "another generator's JSON reads as Normal");
        WorldOptions full = WorldOptions.parse("{\"preset\":\"amplified\",\"moddedShare\":75,\"regionSize\":4,"
                + "\"excludedMods\":[\"Traverse\",\"defiledlands\"],\"future\":1}", null);
        check.eq(Presets.AMPLIFIED, full.preset, "JSON: the preset");
        check.eq(75, full.moddedShare, "JSON: the modded share");
        check.eq(4, full.regionSize, "JSON: the region size");
        check.eq(new TreeSet<>(Arrays.asList("defiledlands", "traverse")), full.excludedMods, "JSON: the excluded mods, lowercase");
        check.eq(full, WorldOptions.parse(full.write(), null), "JSON written reads back the same");
        check.eq("", WorldOptions.DEFAULT.write(), "Normal with the config's settings writes an empty string");
        check.eq("large_biomes", WorldOptions.DEFAULT.withPreset(Presets.LARGE_BIOMES).write(), "a preset alone writes its name");
        WorldOptions clamped = WorldOptions.parse("{\"moddedShare\":250,\"regionSize\":12}", null);
        check.eq(100, clamped.moddedShare, "the share is at most 100");
        check.eq(6, clamped.regionSize, "the region size is at most 6");
        check.eq(2, WorldOptions.parse("{\"regionSize\":0}", null).regionSize, "the region size is at least 2");
    }

    /** The modded share sets vanilla's region weight; the config's weights stand without one. */
    private static void weights(Check check) {
        int[] config = {ModConfig.height.vanillaRegionWeight, ModConfig.height.bopRegionWeight,
                ModConfig.height.bopRareRegionWeight, ModConfig.height.otherModsRegionWeight};
        check.ok(Arrays.equals(config, ModdedBiomes.weights(true, true, -1)), "no share: the config's weights");
        check.eq(0, ModdedBiomes.weights(true, true, 100)[0], "a share of 100%: no vanilla region");
        int[] half = ModdedBiomes.weights(true, true, 50);
        int modded = half[1] + half[2] + half[3];
        check.eq(modded, half[0], "a share of 50%: vanilla's weight equals the modded regions'");
        int[] quarter = ModdedBiomes.weights(false, true, 25);
        check.eq(quarter[3] * 3, quarter[0], "a share of 25% with only the other mods' region: vanilla three times it");
    }

    /** Each preset's noise fill, against the checksums of the core when it matched vanilla. */
    private static void fill(Check check) {
        char[] out = new char[16 * 16 * 384];
        for (int p = 0; p < Presets.COUNT; p++) {
            ChunkFiller filler = new ChunkFiller(new OverworldNoise(42L, 0, p));
            long sum = 0L;
            for (int[] c : CHUNKS) {
                filler.fill(c[0], c[1], out);
                sum = sum * 31L + Arrays.hashCode(out);
            }
            check.eq(FILL[p], sum, Presets.name(p) + ": seed 42's fill is vanilla's");
        }
    }

    /**
     * Each preset through the whole pipeline (fill, surface, carvers, features), a 3x3 area: Amplified's ground goes
     * far higher than Normal's, and Large Biomes has different biomes from Normal's at the same seed.
     */
    private static void generate(Check check) {
        int[] highest = new int[Presets.COUNT];
        byte[][] biomes = new byte[Presets.COUNT][];
        for (int p = 0; p < Presets.COUNT; p++) {
            OverworldNoise noise = new OverworldNoise(12345L, 0, p);
            Pipeline pipeline = new Pipeline(noise, new Climate(0), 0, 256);
            try {
                int top = Integer.MIN_VALUE;
                java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
                for (int i = 0; i < 9; i++) {
                    Pipeline.Proto proto = pipeline.finish(30 + i / 3, -20 + i % 3);
                    check.ok(proto != null && proto.blocks != null, Presets.name(p) + " generates chunk " + i);
                    if (proto == null || proto.blocks == null) {
                        return;
                    }
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            for (int y = 319; y > top; y--) {
                                if (proto.get(x, y, z) != 0) {
                                    top = y;
                                    break;
                                }
                            }
                        }
                    }
                    all.write(proto.surfaceBiomes, 0, proto.surfaceBiomes.length);
                }
                highest[p] = top;
                biomes[p] = all.toByteArray();
            } finally {
                pipeline.shutdown();
            }
        }
        check.ok(highest[Presets.AMPLIFIED] > highest[Presets.NORMAL] + 20, "Amplified's ground (y " + highest[Presets.AMPLIFIED]
                + ") is far above Normal's (y " + highest[Presets.NORMAL] + ")");
        check.ok(!Arrays.equals(biomes[Presets.LARGE_BIOMES], biomes[Presets.NORMAL]), "Large Biomes has its own biomes");
    }

    /** The test world's own preset is the one its generator options name. */
    private static void world(Check check, WorldServer world) {
        if (!ModernTerrain.owns(world)) {
            return;
        }
        ModernGenerator g = (ModernGenerator) world.getChunkProvider().chunkGenerator;
        int expected = WorldOptions.parse(world.getWorldInfo().getGeneratorOptions(), null).preset;
        check.eq(expected, g.preset(), "the world's generator runs the preset its options name ("
                + Presets.name(expected) + ")");
    }
}
