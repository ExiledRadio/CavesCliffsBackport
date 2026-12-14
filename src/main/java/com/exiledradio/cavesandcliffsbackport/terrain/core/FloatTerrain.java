package com.exiledradio.cavesandcliffsbackport.terrain.core;

/**
 * 26.3's overworld noise router (NoiseRouterData), in floats and in its order of operations: what
 * {@link OverworldNoise} answers with in a world that has it ({@link OverworldNoise#floats}).
 *
 * <p>1.18.2's terrain is computed in doubles, 26.3's in floats. The shape is the same, but a block whose density is
 * within a rounding error of 0 can be rock in one and air in the other: about one column in ten thousand differs
 * somewhere, one in seventy thousand at the surface. One such block under a village's jigsaw moves every piece after it.
 */
final class FloatTerrain {
    private final OverworldNoise n;
    private final boolean amplified;

    FloatTerrain(OverworldNoise n, boolean amplified) {
        this.n = n;
        this.amplified = amplified;
    }

    private static float clamp(float v, float min, float max) {
        return v < min ? min : Math.min(v, max);
    }

    /** LerpFunction: the ends exactly. */
    private static float lerp(float alpha, float first, float second) {
        return alpha == 0.0F ? first : alpha == 1.0F ? second : first + alpha * (second - first);
    }

    /** yClampedGradient. */
    private static float gradient(int y, int from, int to, float fromValue, float toValue) {
        float factor = (toValue - fromValue) / (float) (to - from);
        return fromValue + (float) (Math.max(from, Math.min(to, y)) - from) * factor;
    }

    /** mappedNoise: remap(noise, -1, 1, min, max). */
    private static float mapped(float noise, float min, float max) {
        float factor = (max - min) / 2.0F;
        float offset = min - -1.0F * factor;
        return offset == 0.0F ? noise * factor : noise * factor + offset;
    }

    // ---- per column ----

    float shiftX(int x, int z) {
        return n.shift.floats.get((double) x * 0.25D, 0.0D, (double) z * 0.25D) * 4.0F;
    }

    float shiftZ(int x, int z) {
        return n.shift.floats.get((double) z * 0.25D, (double) x * 0.25D, 0.0D) * 4.0F;
    }

    static float shifted(DoubleNoise noise, int x, int z, double shiftX, double shiftZ) {
        return noise.floats.get((double) x * 0.25D + shiftX, 0.0D, (double) z * 0.25D + shiftZ);
    }

    static float ridgesFolded(float ridges) {
        return (Math.abs(Math.abs(ridges) + -0.6666667F) + -0.33333334F) * -3.0F;
    }

    static float depth(int y, float offset) {
        return gradient(y, -64, 320, 1.5F, -1.5F) + offset;
    }

    private static float gradientDensity(float depth, float factor) {
        float d = depth * factor;
        return (d > 0.0F ? d : d * 0.25F) * 4.0F;
    }

    private float slide(float v, int y) {
        float top = gradient(y, amplified ? 304 : 240, amplified ? 320 : 256, 1.0F, 0.0F);
        float bottom = gradient(y, -64, -40, 0.0F, 1.0F);
        return lerp(bottom, amplified ? 0.4F : 0.1171875F, lerp(top, -0.078125F, v));
    }

    /** preliminarySurfaceLevel: findTopSurface, down from the height the gradient alone puts the ground at. */
    int preliminarySurface(float offset, float factor) {
        float bound = clamp((0.2734375F / factor - offset) * -128.0F + 128.0F, -40.0F, 320.0F);
        for (int y = (int) Math.floor((double) (bound / 8.0F)) * 8; y >= -64; y -= 8) {
            float d = clamp(gradientDensity(depth(y, offset), factor) + -0.703125F, -64.0F, 64.0F);
            if (slide(d, y) + -0.390625F > 0.0F) {
                return y;
            }
        }
        return -64;
    }

    // ---- at a noise corner ----

    float slopedCheese(int x, int y, int z, float offset, float factor, float jaggedness) {
        float jag = 0.0F;
        if (jaggedness != 0.0F) {
            float j = n.jagged.floats.at(x, y, z, 1500.0D, 0.0D);
            jag = jaggedness * (j > 0.0F ? j : j * 0.5F);
        }
        return gradientDensity(depth(y, offset) + jag, factor) + n.base3d.computeF(x, y, z);
    }

    private static float weird(DoubleNoise noise, float rarity, int x, int y, int z) {
        double scale = 1.0D / (double) rarity;
        return Math.abs(noise.floats.at(x, y, z, scale, scale) * rarity);
    }

    private float roughness(int x, int y, int z) {
        float mod = mapped(n.spaghettiRoughnessModulator.floats.at(x, y, z, 1.0D, 1.0D), 0.0F, -0.1F);
        return mod * (Math.abs(n.spaghettiRoughness.floats.at(x, y, z, 1.0D, 1.0D)) + -0.4F);
    }

    private float entrances(int x, int y, int z, float roughness, float closeEntrance, float closeSpaghetti) {
        float big = n.caveEntrance.floats.at(x, y, z, 0.75D, 0.5D) + 0.37F + gradient(y, -10, 30, 0.3F, 0.0F) + closeEntrance;
        float r = n.spaghetti3dRarity.floats.at(x, y, z, 2.0D, 1.0D);
        float rarity = r < -0.5F ? 0.75F : r < 0.0F ? 1.0F : r < 0.5F ? 1.5F : 2.0F;
        float thickness = mapped(n.spaghetti3dThickness.floats.at(x, y, z, 1.0D, 1.0D), -0.065F, -0.088F);
        float tunnels = clamp(Math.max(weird(n.spaghetti3d1, rarity, x, y, z), weird(n.spaghetti3d2, rarity, x, y, z))
            + thickness, -1.0F, 1.0F);
        return Math.min(big, roughness + tunnels + closeSpaghetti);
    }

    private float spaghetti2d(int x, int y, int z) {
        float r = n.spaghetti2dModulator.floats.at(x, y, z, 2.0D, 1.0D);
        float rarity = r < -0.75F ? 0.5F : r < -0.5F ? 0.75F : r < 0.5F ? 1.0F : r < 0.75F ? 2.0F : 3.0F;
        float cave = weird(n.spaghetti2d, rarity, x, y, z);
        float elevation = mapped(n.spaghetti2dElevation.floats.at(x, y, z, 1.0D, 0.0D), -8.0F, 8.0F);
        float thickness = mapped(n.spaghetti2dThickness.floats.at(x, y, z, 2.0D, 1.0D), -0.6F, -1.3F);
        float layer = Math.abs(elevation + gradient(y, -64, 320, 8.0F, -40.0F)) + thickness;
        return clamp(Math.max(cave + thickness * 0.083F, layer * layer * layer), -1.0F, 1.0F);
    }

    private float pillars(int x, int y, int z) {
        float v = n.pillar.floats.at(x, y, z, 25.0D, 0.3D) * 2.0F
            + mapped(n.pillarRareness.floats.at(x, y, z, 1.0D, 1.0D), 0.0F, -2.0F);
        float thickness = mapped(n.pillarThickness.floats.at(x, y, z, 1.0D, 1.0D), 0.0F, 1.1F);
        return v * (thickness * thickness * thickness);
    }

    /** The density under the interpolator, slid, before its 0.64; the cave settings as {@link OverworldNoise#mainDensity}. */
    float mainDensity(int x, int y, int z, float sloped, CaveSettings caves) {
        boolean vanilla = caves.noiseVanilla();
        float closeSpaghetti = vanilla ? 0.0F : (float) (OverworldNoise.CLOSE * caves.closed(CaveSettings.SPAGHETTI, y));
        float closeEntrance = vanilla ? 0.0F : (float) (OverworldNoise.CLOSE * caves.closed(CaveSettings.ENTRANCES, y));
        float roughness = roughness(x, y, z);
        float entrances = entrances(x, y, z, roughness, closeEntrance, closeSpaghetti);
        float v;
        if (sloped >= -1000000.0F && sloped < 1.5625F) {
            v = Math.min(sloped, entrances * 5.0F);
        } else {
            float layer = n.caveLayer.floats.at(x, y, z, 1.0D, 8.0D);
            float cheese = n.caveCheese.floats.at(x, y, z, 1.0D, 0.6666666666666666D);
            float base = layer * layer * 4.0F
                + (clamp(cheese + 0.27F, -1.0F, 1.0F) + clamp(sloped * -0.64F + 1.5F, 0.0F, 0.5F));
            if (!vanilla) {
                base += (float) (OverworldNoise.CLOSE * caves.closed(CaveSettings.CHEESE, y));
            }
            float tunnels = Math.min(Math.min(base, entrances), spaghetti2d(x, y, z) + roughness + closeSpaghetti);
            float pillars = pillars(x, y, z);
            v = Math.max(tunnels, pillars >= -1000000.0F && pillars < 0.03F ? -1000000.0F : pillars);
        }
        return slide(v, y);
    }

    float noodleToggle(int x, int y, int z) {
        return n.noodle.floats.at(x, y, z, 1.0D, 1.0D);
    }

    float noodleThickness(int x, int y, int z) {
        return mapped(n.noodleThickness.floats.at(x, y, z, 1.0D, 1.0D), -0.05F, -0.1F);
    }

    static float noodleRidge(DoubleNoise noise, int x, int y, int z) {
        return noise.floats.at(x, y, z, 2.6666666666666665D, 2.6666666666666665D);
    }

    // ---- at a block ----

    static float noodleDensity(float toggle, float thickness, float ridgeA, float ridgeB) {
        return toggle >= -1000000.0F && toggle < 0.0F ? 64.0F
            : thickness + Math.max(Math.abs(ridgeA), Math.abs(ridgeB)) * 1.5F;
    }

    /** The interpolated density (its 0.64 already in) squeezed, against the noodle caves. */
    static float finalDensity(float main, float noodle) {
        float c = clamp(main, -1.0F, 1.0F);
        return Math.min(c / 2.0F - c * c * c / 24.0F, noodle);
    }
}
