package com.exiledradio.cavesandcliffsbackport.common;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;

/**
 * {@code biomes.weights}: how often each of this mod's cave biomes generates, as {@code biome=number}. 1 is the
 * default share, 2 doubles it, 0 turns it off. The same setting, same shape, is in every backport that adds a biome
 * (Nether Update's nether biomes started it). Here the biomes are the regions of {@link CaveRegions}, read on 1.12
 * terrain only; the 1.18 terrain places its lush and dripstone caves by 1.18's climate.
 */
public final class BiomeWeights {

    private BiomeWeights() {
    }

    /** @return the weight for {@code name} (no namespace) in these lines; 1 when it is missing or unreadable */
    public static double get(String[] lines, String name) {
        double out = 1.0D;
        if (lines == null) {
            return out;
        }
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String key = line.substring(0, eq).trim();
            int colon = key.indexOf(':');
            if (colon >= 0) {
                key = key.substring(colon + 1);
            }
            if (!key.equals(name)) {
                continue;
            }
            try {
                double w = Double.parseDouble(line.substring(eq + 1).trim());
                if (w >= 0.0D && !Double.isNaN(w) && !Double.isInfinite(w)) {
                    out = w;
                } else {
                    CavesAndCliffsBackport.LOGGER.warn("biomes.weights: '{}' is not 'biome=number' (0 or more)", line);
                }
            } catch (NumberFormatException e) {
                CavesAndCliffsBackport.LOGGER.warn("biomes.weights: '{}' is not 'biome=number'", line);
            }
        }
        return out;
    }
}
