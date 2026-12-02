package com.exiledradio.cavesandcliffsbackport.terrain.core;

/**
 * The overworld's vanilla noise settings presets (1.18.2's NoiseGeneratorSettings.OVERWORLD, LARGE_BIOMES and
 * AMPLIFIED, the same in every newer version the editions cover).
 * <ul>
 *   <li>{@link #LARGE_BIOMES}: the temperature, vegetation, continentalness and erosion noises are the "_large" ones
 *       (their own seeds, from the noise's name, and a first octave 2 lower: everything 4 times wider). Ridges, the
 *       shift and every cave noise are Normal's.</li>
 *   <li>{@link #AMPLIFIED}: TerrainShaper.overworld(true) (positive offsets doubled, factors through
 *       1.25 - 6.25 / (f + 5), jaggedness doubled; only the splines' constants are transformed), the top slide
 *       starting at the very top instead of 64 blocks below it, and a bottom slide toward 0.4 instead of 0.1171875.</li>
 * </ul>
 * Surface rules, carvers, features and structures are the same in all three.
 */
public final class Presets {
    private Presets() {
    }

    public static final int NORMAL = 0;
    public static final int LARGE_BIOMES = 1;
    public static final int AMPLIFIED = 2;
    public static final int COUNT = 3;

    private static final String[] NAMES = {"normal", "large_biomes", "amplified"};

    /** The preset's vanilla name ("normal", "large_biomes", "amplified"). */
    public static String name(int preset) {
        return preset >= 0 && preset < COUNT ? NAMES[preset] : NAMES[NORMAL];
    }

    /** The preset by vanilla name (case and "-"/"_" ignored; "large" and "largebiomes" too), or -1. */
    public static int byName(String name) {
        if (name == null) {
            return -1;
        }
        String n = name.trim().toLowerCase(java.util.Locale.ROOT).replace("-", "").replace("_", "").replace(" ", "");
        if (n.startsWith("minecraft:")) {
            n = n.substring("minecraft:".length());
        }
        switch (n) {
            case "normal":
            case "default":
            case "overworld":
                return NORMAL;
            case "large":
            case "largebiomes":
                return LARGE_BIOMES;
            case "amplified":
                return AMPLIFIED;
            default:
                return -1;
        }
    }
}
