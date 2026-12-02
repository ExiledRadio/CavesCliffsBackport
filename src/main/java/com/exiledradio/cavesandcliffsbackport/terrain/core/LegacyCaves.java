package com.exiledradio.cavesandcliffsbackport.terrain.core;

import static com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes.*;

/**
 * 1.18's caves cut into a chunk of 1.12 terrain (docs/CAVE_OVERRIDE.md): the noise caves, the carvers and the
 * aquifer, from the same seed and noise as the 1.18 terrain, so they line up with it below y 0 in a hybrid world.
 *
 * <p>The chunk comes in {@link Pipeline}'s layout (index (x * 16 + z) * HEIGHT + y - MIN_Y), with the 1.12 primer's
 * blocks as block codes at y 0..255, BEDROCK below and AIR above. Codes 1.18's carvers do not know (another mod's
 * blocks) are passed as BEDROCK, so nothing carves them.
 *
 * <p>1.18 decides between "near the surface" (entrances only) and "underground" (cheese, spaghetti, noodles) from
 * the sloped cheese, the terrain's own density. 1.12 terrain has none, so each block's comes from its column's 1.12
 * height: initial_density with the offset that puts depth 0 at that height, and a fixed factor.
 *
 * <p>Original water, lava and ice never change, and nothing next to them is carved, 1.12's rule (MapGenCaves and
 * MapGenRavine skip a tunnel segment beside water): oceans, rivers and lakes never drain into caves. Not even a block
 * the aquifer would fill with the same fluid: that water would carry the lake on into the cave's air beyond it.
 * Across the chunk's sides the same rule holds against the neighbor chunks the caller knows ({@code outside}): their
 * water, lava and ice as they stand.
 *
 * One instance per thread.
 */
public final class LegacyCaves {
    private static final int MIN_Y = OverworldNoise.MIN_Y;
    private static final int HEIGHT = OverworldNoise.HEIGHT;
    /** The primer's top. */
    public static final int TOP = 255;
    /** 1.12's lava level: carved blocks under y 10 are lava (MapGenCaves, MapGenRavine). */
    public static final int LAVA_BELOW = 10;
    /** The sloped cheese's factor: about 1.18's for plains and gentle hills. */
    private static final double FACTOR = 4.0D;
    /** With openings off, nothing within this many blocks of the 1.12 surface is carved. */
    public static final int OPENING_DEPTH = 8;

    private static final int FIELDS = OverworldNoise.TERMS + 4;
    private static final int F_TOGGLE = OverworldNoise.TERMS;
    private static final int LEVELS = 33;

    private final OverworldNoise noise;
    private final ChunkFiller.Aquifer aquifer;
    private final Carvers carvers;
    /** Per column, the highest solid block (not air, water, lava or ice); -1 for none. */
    private final int[] heights = new int[256];
    private final double[] corners = new double[5 * 5 * LEVELS * FIELDS];
    private char[] original = new char[0];
    /** The 4 neighbor planes for this carve, or null entries for neighbors not known (see {@link #carve}). */
    private char[][] outside = new char[4][];
    private boolean aquifers;
    private int minX;
    private int minZ;

    public LegacyCaves(long seed) {
        this.noise = new OverworldNoise(seed);
        this.aquifer = new ChunkFiller.Aquifer(noise, new ColumnCache(noise));
        this.aquifer.lavaLevel = LAVA_BELOW;
        this.aquifer.surfaceSource = this::surfaceAt;
        this.carvers = new Carvers(seed, (x, y, z) -> fluid(x, y, z, 0.0D));
    }

    /**
     * Carves chunk cx, cz in place.
     *
     * @param noiseCaves cheese, spaghetti, noodle and entrance caves
     * @param carve      1.18's carvers
     * @param aquifers   1.18's aquifer decides what fills carved space; else air, lava under y 10
     * @param openings   caves may open at the surface; else nothing within 8 blocks of it changes
     */
    public void carve(int cx, int cz, char[] b, boolean noiseCaves, boolean carve, boolean aquifers, boolean openings) {
        carve(cx, cz, b, noiseCaves, carve, aquifers, openings, null);
    }

    /**
     * Carves chunk cx, cz in place, with what lies across its sides where known.
     *
     * @param outside null, or 4 planes of the neighbor chunks' block codes next to this chunk's sides, each
     *                {@code [along * 256 + y]} for y 0..255: [0] the -x neighbor's column beside lx 0 (along = lz),
     *                [1] the +x neighbor's beside lx 15, [2] the -z neighbor's beside lz 0 (along = lx), [3] the +z
     *                neighbor's beside lz 15; a null plane for a neighbor not generated yet
     */
    public void carve(int cx, int cz, char[] b, boolean noiseCaves, boolean carve, boolean aquifers, boolean openings,
                      char[][] outside) {
        for (int i = 0; i < 4; i++) {
            this.outside[i] = outside == null ? null : outside[i];
        }
        this.minX = cx << 4;
        this.minZ = cz << 4;
        this.aquifers = aquifers;
        if (original.length != b.length) {
            original = new char[b.length];
        }
        System.arraycopy(b, 0, original, 0, b.length);
        int maxTop = -1;
        for (int col = 0; col < 256; col++) {
            int base = col * HEIGHT - MIN_Y;
            int h = -1;
            for (int y = TOP; y >= 0; y--) {
                int c = b[base + y];
                if (c != AIR && !fluid(c)) {
                    h = y;
                    break;
                }
            }
            heights[col] = h;
            maxTop = Math.max(maxTop, h);
        }
        if (maxTop < 0) {
            return;
        }
        if (aquifers) {
            aquifer.begin(cx, cz);
        }
        if (noiseCaves) {
            noiseCaves(b, maxTop);
        }
        if (carve) {
            carvers.carveLegacy(cx, cz, b, TOP);
        }
        guard(b, openings);
    }

    private static boolean fluid(int code) {
        return code == WATER || code == LAVA || code == ICE;
    }

    /** The preliminary surface level the aquifer reads: the nearest column of this chunk's 1.12 height. */
    private int surfaceAt(int x, int z) {
        int lx = Math.max(0, Math.min(15, x - minX));
        int lz = Math.max(0, Math.min(15, z - minZ));
        return heights[lx * 16 + lz];
    }

    /** What carved space at a density not above 0 becomes: AIR, WATER or LAVA, or -1 to leave it. */
    private int fluid(int x, int y, int z, double density) {
        if (!aquifers) {
            return y < LAVA_BELOW ? LAVA : AIR;
        }
        int c = aquifer.computeSubstance(x, y, z, density);
        return c == AIR || c == WATER || c == LAVA ? c : -1;
    }

    /**
     * The stand-in sloped cheese at y in a column whose top solid block is h: depth 0 at the first air above it, as in
     * 1.18, where the top block is the last one with density above 0.
     */
    static double sloped(int h, int y) {
        double offset = -OverworldNoise.clampedMap((double) (h + 1), -64.0D, 320.0D, 1.5D, -1.5D);
        return OverworldNoise.initialDensity(y, offset, FACTOR);
    }

    private void noiseCaves(char[] b, int maxTop) {
        CaveSettings caves = CaveSettings.current();
        double[] c = corners;
        for (int i = 0; i <= 4; i++) {
            for (int k = 0; k <= 4; k++) {
                int x = minX + i * 4;
                int z = minZ + k * 4;
                // Only up to the highest column of the cells around this corner: blocks above it are air.
                int top = -1;
                for (int lx = Math.max(0, i * 4 - 4); lx < Math.min(16, i * 4 + 4); lx++) {
                    for (int lz = Math.max(0, k * 4 - 4); lz < Math.min(16, k * 4 + 4); lz++) {
                        top = Math.max(top, heights[lx * 16 + lz]);
                    }
                }
                int levels = top < 0 ? 0 : Math.min(LEVELS, (top >> 3) + 2);
                for (int j = 0; j < levels; j++) {
                    int y = j * 8;
                    int at = ((i * 5 + k) * LEVELS + j) * FIELDS;
                    noise.caveTerms(x, y, z, caves, c, at);
                    c[at + F_TOGGLE] = noise.noodleToggle(x, y, z, caves);
                    c[at + F_TOGGLE + 1] = noise.noodleThickness(x, y, z);
                    c[at + F_TOGGLE + 2] = noise.noodleRidgeA(x, y, z);
                    c[at + F_TOGGLE + 3] = noise.noodleRidgeB(x, y, z);
                }
            }
        }
        double[] v = new double[FIELDS];
        for (int lx = 0; lx < 16; lx++) {
            int i = lx >> 2;
            double tx = (lx & 3) / 4.0D;
            for (int lz = 0; lz < 16; lz++) {
                int k = lz >> 2;
                double tz = (lz & 3) / 4.0D;
                int col = lx * 16 + lz;
                int h = heights[col];
                int base = col * HEIGHT - MIN_Y;
                for (int y = 0; y <= h; y++) {
                    int code = b[base + y];
                    if (!Carvers.replaceable(code) || code == WATER) {
                        continue;
                    }
                    int j = y >> 3;
                    double ty = (y & 7) / 8.0D;
                    int a000 = ((i * 5 + k) * LEVELS + j) * FIELDS;
                    int a100 = (((i + 1) * 5 + k) * LEVELS + j) * FIELDS;
                    int a001 = ((i * 5 + k + 1) * LEVELS + j) * FIELDS;
                    int a101 = (((i + 1) * 5 + k + 1) * LEVELS + j) * FIELDS;
                    for (int f = 0; f < FIELDS; f++) {
                        double x00 = c[a000 + f] + tx * (c[a100 + f] - c[a000 + f]);
                        double x01 = c[a001 + f] + tx * (c[a101 + f] - c[a001 + f]);
                        double x10 = c[a000 + FIELDS + f] + tx * (c[a100 + FIELDS + f] - c[a000 + FIELDS + f]);
                        double x11 = c[a001 + FIELDS + f] + tx * (c[a101 + FIELDS + f] - c[a001 + FIELDS + f]);
                        double y0 = x00 + tz * (x01 - x00);
                        double y1 = x10 + tz * (x11 - x10);
                        v[f] = y0 + ty * (y1 - y0);
                    }
                    double main = OverworldNoise.caveDensity(v[OverworldNoise.TERM_CHEESE],
                        v[OverworldNoise.TERM_TUNNELS], v[OverworldNoise.TERM_PILLARS],
                        v[OverworldNoise.TERM_ENTRANCES5], sloped(h, y), y);
                    double noodle = OverworldNoise.noodleDensity(v[F_TOGGLE], v[F_TOGGLE + 1], v[F_TOGGLE + 2],
                        v[F_TOGGLE + 3]);
                    double d = OverworldNoise.finalDensity(main, noodle);
                    if (d > 0.0D) {
                        continue;
                    }
                    int sub = fluid(minX + lx, y, minZ + lz, d);
                    if (sub >= 0) {
                        b[base + y] = (char) sub;
                    }
                }
            }
        }
    }

    /**
     * Puts back what may not change: original water, lava and ice; anything carved next to one of them (or next to
     * fluid across a known side); with openings off, anything within 8 blocks of the surface.
     */
    private void guard(char[] b, boolean openings) {
        char[] o = original;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int col = lx * 16 + lz;
                int base = col * HEIGHT - MIN_Y;
                int limit = openings ? Integer.MAX_VALUE : heights[col] - OPENING_DEPTH;
                for (int y = 0; y <= TOP; y++) {
                    int at = base + y;
                    int now = b[at];
                    int was = o[at];
                    if (now == was) {
                        continue;
                    }
                    if (fluid(was) || y > limit) {
                        b[at] = (char) was;
                        continue;
                    }
                    if (now == GRASS_BLOCK) {
                        // A carver's grass for dirt under a new opening: kept unless that opening was put back.
                        continue;
                    }
                    if (touches(o, lx, y, lz, at, now) || touchesOutside(lx, y, lz, now)) {
                        b[at] = (char) was;
                    }
                }
            }
        }
        // Grass a carver put over an opening the guard closed again goes back to dirt.
        for (int col = 0; col < 256; col++) {
            int base = col * HEIGHT - MIN_Y;
            for (int y = 0; y < TOP; y++) {
                int at = base + y;
                if (b[at] == GRASS_BLOCK && o[at] != GRASS_BLOCK && b[at + 1] == o[at + 1]) {
                    b[at] = o[at];
                }
            }
        }
    }

    /** True when a neighbor of the block held original fluid. */
    private static boolean touches(char[] o, int lx, int y, int lz, int at, int now) {
        return fluid(o[at + 1]) || (y > 0 && fluid(o[at - 1]))
            || (lx > 0 && fluid(o[at - 16 * HEIGHT])) || (lx < 15 && fluid(o[at + 16 * HEIGHT]))
            || (lz > 0 && fluid(o[at - HEIGHT])) || (lz < 15 && fluid(o[at + HEIGHT]));
    }

    /** True when a known neighbor chunk's block across this chunk's side holds fluid. */
    private boolean touchesOutside(int lx, int y, int lz, int now) {
        char[][] out = outside;
        return (lx == 0 && out[0] != null && fluid(out[0][lz * 256 + y]))
            || (lx == 15 && out[1] != null && fluid(out[1][lz * 256 + y]))
            || (lz == 0 && out[2] != null && fluid(out[2][lx * 256 + y]))
            || (lz == 15 && out[3] != null && fluid(out[3][lx * 256 + y]));
    }
}
