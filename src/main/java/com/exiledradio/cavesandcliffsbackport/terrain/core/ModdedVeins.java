package com.exiledradio.cavesandcliffsbackport.terrain.core;

import java.util.Arrays;

/**
 * Large ore veins for other mods' metals, made as 1.18's OreVeinifier makes copper and iron veins (a toggle noise whose
 * sign picks the band, two ridged noises for the ribbon, a gap noise, 70% of the ribbon solid, 2% raw ore blocks
 * among the ores, granite or tuff filler), from noises and a positional random of their own. Nothing here is
 * vanilla's: the noises are keyed by {@code cavesandcliffsbackport:} names, so they share no state with vanilla's and
 * vanilla's veins, which the noise fill makes, are untouched.
 *
 * <p>It runs on a finished chunk ({@link #find}) and only reports positions: a modded vein block goes where the
 * finished chunk has plain stone or deepslate, so vanilla's veins, ore blobs, caves and features stay exactly where
 * they are. The caller places the blocks.
 *
 * <p>Bands, as vanilla's: the toggle's positive side is the upper band (y 0 to 50, granite filler, like copper), the
 * negative side the lower band (y -60 to -8, tuff filler, like iron). Which of a band's metals a vein is comes from a
 * slow 2D selector noise, cut into equal shares. The frequency moves the toggle threshold so that the veins fill
 * {@code frequency} times the volume vanilla's veins fill (1: the same, 0.4 strength as vanilla).
 *
 * <p>One instance per thread; it keeps its scratch arrays between chunks.
 */
public final class ModdedVeins {
    public static final int KIND_ORE = 0;
    public static final int KIND_RAW = 1;
    public static final int KIND_GRANITE = 2;
    public static final int KIND_TUFF = 3;

    private static final int MIN_Y = OverworldNoise.MIN_Y;
    private static final int HEIGHT = OverworldNoise.HEIGHT;
    /** Cells of 4 x 8 x 4 from y -64; layers 0..14 reach y 55, over both bands (-60 to 50). */
    private static final int CELL_LAYERS = 15;
    private static final int CORNER_LAYERS = CELL_LAYERS + 1;
    private static final int CORNERS = 5 * 5 * CORNER_LAYERS;
    private static final float VANILLA_THRESHOLD = 0.4F;

    private final DoubleNoise toggle;
    private final DoubleNoise veinA;
    private final DoubleNoise veinB;
    private final DoubleNoise gap;
    private final DoubleNoise selector;
    private final Xoroshiro.Positional random;
    private final int[] upper;
    private final int[] lower;
    private final double[] upperCuts;
    private final double[] lowerCuts;
    private final double threshold;
    private final double richTop;

    private final double[] tog = new double[CORNERS];
    private final double[] edge = new double[4 * CORNER_LAYERS];
    private final double[] a = new double[CORNERS];
    private final double[] b = new double[CORNERS];
    private final boolean[] abDone = new boolean[CORNERS];
    private final double[] sel = new double[256];
    private final boolean[] selDone = new boolean[256];
    private int[] out = new int[256];
    private int count;

    /**
     * @param upper metal numbers of the upper band, in order (any int under 256, returned by {@link #metal})
     * @param lower the lower band's
     * @param frequency the veins' volume as a share of vanilla's veins' (0 for none)
     */
    public ModdedVeins(OverworldNoise noise, int[] upper, int[] lower, double frequency) {
        Xoroshiro.Positional p = noise.positional;
        this.toggle = new DoubleNoise(p.fromHashOf("cavesandcliffsbackport:modded_ore_veininess"), -8, 1.0D);
        this.veinA = new DoubleNoise(p.fromHashOf("cavesandcliffsbackport:modded_ore_vein_a"), -7, 1.0D);
        this.veinB = new DoubleNoise(p.fromHashOf("cavesandcliffsbackport:modded_ore_vein_b"), -7, 1.0D);
        this.gap = new DoubleNoise(p.fromHashOf("cavesandcliffsbackport:modded_ore_gap"), -5, 1.0D);
        this.selector = new DoubleNoise(p.fromHashOf("cavesandcliffsbackport:modded_ore_vein_metal"), -9, 1.0D, 1.0D);
        this.random = p.fromHashOf("cavesandcliffsbackport:modded_ore").forkPositional();
        this.upper = upper.clone();
        this.lower = lower.clone();
        double[] samples = selectorSamples();
        this.upperCuts = cuts(samples, this.upper.length);
        this.lowerCuts = cuts(samples, this.lower.length);
        this.threshold = frequency == 1.0D ? (double) VANILLA_THRESHOLD : thresholdFor(frequency);
        this.richTop = this.threshold + (double) 0.2F;
    }

    /** The toggle strength veins need: 0.4 for vanilla's volume, lower for more. */
    public double threshold() {
        return threshold;
    }

    /** Whether any vein can generate. */
    public boolean active() {
        return (upper.length > 0 || lower.length > 0) && threshold <= 1.0D;
    }

    private double toggleAt(int x, int y, int z) {
        return toggle.getValue((double) x * 1.5D, (double) y * 1.5D, (double) z * 1.5D);
    }

    private double[] selectorSamples() {
        double[] s = new double[64 * 64];
        for (int i = 0; i < 64; i++) {
            for (int j = 0; j < 64; j++) {
                s[i * 64 + j] = selector.getValue((double) (i * 211 - 6752), 0.0D, (double) (j * 211 - 6752));
            }
        }
        Arrays.sort(s);
        return s;
    }

    /** n - 1 cut points that split the selector's values into n equal shares. */
    private static double[] cuts(double[] sorted, int n) {
        double[] c = new double[Math.max(n - 1, 0)];
        for (int k = 1; k < n; k++) {
            c[k - 1] = sorted[k * sorted.length / n];
        }
        return c;
    }

    /**
     * The toggle strength at which the veins fill {@code frequency} times what they fill at vanilla's 0.4, from a fixed
     * sample of the toggle over both bands.
     */
    private double thresholdFor(double frequency) {
        if (frequency <= 0.0D) {
            return 2.0D;
        }
        double[] s = new double[48 * 48 * 12];
        int n = 0;
        for (int i = 0; i < 48; i++) {
            for (int j = 0; j < 48; j++) {
                for (int k = 0; k < 12; k++) {
                    s[n++] = Math.abs(toggleAt(i * 37 - 888, -60 + k * 9, j * 37 - 888));
                }
            }
        }
        Arrays.sort(s);
        int above = 0;
        for (double v : s) {
            if (v >= (double) VANILLA_THRESHOLD) {
                above++;
            }
        }
        int want = (int) Math.round(above * frequency);
        if (want <= 0) {
            return 2.0D;
        }
        if (want >= s.length) {
            return 0.05D;
        }
        return Math.max(0.05D, s[s.length - want]);
    }

    /**
     * The vein blocks of finished chunk cx, cz (blocks as Pipeline: index (x * 16 + z) * 384 + (y + 64)), at plain
     * stone or deepslate below maxY. Returns how many; read them with {@link #at}.
     */
    public int find(int cx, int cz, char[] blocks, int maxY) {
        count = 0;
        if (!active()) {
            return 0;
        }
        int baseX = cx << 4;
        int baseZ = cz << 4;
        // The toggle changes over ~170 blocks: sampled at the chunk's four corners and interpolated to the 5 x 5 grid.
        for (int yi = 0; yi < CORNER_LAYERS; yi++) {
            int y = MIN_Y + yi * 8;
            // As vanilla's toggle: 0 outside y -60 to 50, which thins the veins at the bands' outer ends.
            boolean in = y >= -60 && y <= 50;
            edge[yi] = in ? toggleAt(baseX, y, baseZ) : 0.0D;
            edge[CORNER_LAYERS + yi] = in ? toggleAt(baseX + 16, y, baseZ) : 0.0D;
            edge[2 * CORNER_LAYERS + yi] = in ? toggleAt(baseX, y, baseZ + 16) : 0.0D;
            edge[3 * CORNER_LAYERS + yi] = in ? toggleAt(baseX + 16, y, baseZ + 16) : 0.0D;
        }
        for (int xi = 0; xi <= 4; xi++) {
            double fx = (double) xi / 4.0D;
            for (int zi = 0; zi <= 4; zi++) {
                double fz = (double) zi / 4.0D;
                int col = (xi * 5 + zi) * CORNER_LAYERS;
                for (int yi = 0; yi < CORNER_LAYERS; yi++) {
                    double z0 = edge[yi] + fx * (edge[CORNER_LAYERS + yi] - edge[yi]);
                    double z1 = edge[2 * CORNER_LAYERS + yi] + fx * (edge[3 * CORNER_LAYERS + yi] - edge[2 * CORNER_LAYERS + yi]);
                    tog[col + yi] = z0 + fz * (z1 - z0);
                }
            }
        }
        Arrays.fill(abDone, false);
        Arrays.fill(selDone, false);
        double t = threshold;
        for (int xi = 0; xi < 4; xi++) {
            for (int zi = 0; zi < 4; zi++) {
                for (int yi = 0; yi < CELL_LAYERS; yi++) {
                    int cellY = MIN_Y + yi * 8;
                    if (cellY >= maxY) {
                        break;
                    }
                    int c000 = (xi * 5 + zi) * CORNER_LAYERS + yi;
                    int c100 = c000 + 5 * CORNER_LAYERS;
                    int c001 = c000 + CORNER_LAYERS;
                    int c101 = c100 + CORNER_LAYERS;
                    double max = 0.0D;
                    max = Math.max(max, Math.abs(tog[c000]));
                    max = Math.max(max, Math.abs(tog[c000 + 1]));
                    max = Math.max(max, Math.abs(tog[c100]));
                    max = Math.max(max, Math.abs(tog[c100 + 1]));
                    max = Math.max(max, Math.abs(tog[c001]));
                    max = Math.max(max, Math.abs(tog[c001 + 1]));
                    max = Math.max(max, Math.abs(tog[c101]));
                    max = Math.max(max, Math.abs(tog[c101 + 1]));
                    // The interpolated toggle stays within its corners, and the fade only lowers it.
                    if (max < t) {
                        continue;
                    }
                    cell(baseX, baseZ, xi, zi, yi, c000, c100, c001, c101, blocks, maxY);
                }
            }
        }
        return count;
    }

    private void ab(int corner, int x, int y, int z) {
        if (!abDone[corner]) {
            abDone[corner] = true;
            a[corner] = veinA.getValue((double) x * 4.0D, (double) y * 4.0D, (double) z * 4.0D);
            b[corner] = veinB.getValue((double) x * 4.0D, (double) y * 4.0D, (double) z * 4.0D);
        }
    }

    private void cell(int baseX, int baseZ, int xi, int zi, int yi, int c000, int c100, int c001, int c101,
                      char[] blocks, int maxY) {
        int cellY = MIN_Y + yi * 8;
        int x0 = baseX + xi * 4;
        int z0 = baseZ + zi * 4;
        ab(c000, x0, cellY, z0);
        ab(c000 + 1, x0, cellY + 8, z0);
        ab(c100, x0 + 4, cellY, z0);
        ab(c100 + 1, x0 + 4, cellY + 8, z0);
        ab(c001, x0, cellY, z0 + 4);
        ab(c001 + 1, x0, cellY + 8, z0 + 4);
        ab(c101, x0 + 4, cellY, z0 + 4);
        ab(c101 + 1, x0 + 4, cellY + 8, z0 + 4);
        // The ribbon needs both |a| and |b| under 0.08 (veinRidged < 0); each interpolated value stays within its
        // corners, so a cell where either is 0.08 or more away from 0 at all eight corners on one side has none.
        if (!near(a, c000, c100, c001, c101) || !near(b, c000, c100, c001, c101)) {
            return;
        }
        for (int dx = 0; dx < 4; dx++) {
            double tx = (double) dx / 4.0D;
            int lx = xi * 4 + dx;
            for (int dz = 0; dz < 4; dz++) {
                double tz = (double) dz / 4.0D;
                int lz = zi * 4 + dz;
                int colAt = (lx * 16 + lz) * HEIGHT;
                for (int dy = 0; dy < 8; dy++) {
                    int y = cellY + dy;
                    if (y >= maxY) {
                        break;
                    }
                    int at = colAt + (y - MIN_Y);
                    int code = blocks[at];
                    if (code != BlockCodes.STONE && code != BlockCodes.DEEPSLATE) {
                        continue;
                    }
                    double ty = (double) dy / 8.0D;
                    double toggle = lerp(tog, c000, c100, c001, c101, tx, ty, tz);
                    boolean up = toggle > 0.0D;
                    int[] metals = up ? upper : lower;
                    if (metals.length == 0) {
                        continue;
                    }
                    double strength = Math.abs(toggle);
                    int above = (up ? 50 : -8) - y;
                    int below = y - (up ? 0 : -60);
                    if (below < 0 || above < 0) {
                        continue;
                    }
                    int edge = Math.min(above, below);
                    double fade = OverworldNoise.clampedMap((double) edge, 0.0D, 20.0D, -0.2D, 0.0D);
                    if (strength + fade < threshold) {
                        continue;
                    }
                    // The ribbon first (no random drawn): it rules out most of the rock.
                    if (OverworldNoise.veinRidged(lerp(a, c000, c100, c001, c101, tx, ty, tz),
                            lerp(b, c000, c100, c001, c101, tx, ty, tz)) >= 0.0D) {
                        continue;
                    }
                    int x = baseX + lx;
                    int z = baseZ + lz;
                    Xoroshiro r = random.at(x, y, z);
                    if (r.nextFloat() > 0.7F) {
                        continue;
                    }
                    int metal = metals.length == 1 ? metals[0] : metals[pick(up ? upperCuts : lowerCuts, select(lx, lz, x, z))];
                    double richness = OverworldNoise.clampedMap(strength, threshold, richTop, (double) 0.1F, (double) 0.3F);
                    int kind;
                    if ((double) r.nextFloat() < richness && gap.getValue((double) x, (double) y, (double) z) > (double) -0.3F) {
                        kind = r.nextFloat() < 0.02F ? KIND_RAW : KIND_ORE;
                    } else {
                        kind = up ? KIND_GRANITE : KIND_TUFF;
                    }
                    add(at | kind << 17 | metal << 19);
                }
            }
        }
    }

    private static final double RIBBON = -(double) -0.08F;

    /** Whether the interpolated value can come within the ribbon's 0.08 of 0 in this cell. */
    private static boolean near(double[] v, int c000, int c100, int c001, int c101) {
        double min = Math.min(Math.min(Math.min(v[c000], v[c000 + 1]), Math.min(v[c100], v[c100 + 1])),
            Math.min(Math.min(v[c001], v[c001 + 1]), Math.min(v[c101], v[c101 + 1])));
        double max = Math.max(Math.max(Math.max(v[c000], v[c000 + 1]), Math.max(v[c100], v[c100 + 1])),
            Math.max(Math.max(v[c001], v[c001 + 1]), Math.max(v[c101], v[c101 + 1])));
        return min < RIBBON && max > -RIBBON;
    }

    private double select(int lx, int lz, int x, int z) {
        int c = lx * 16 + lz;
        if (!selDone[c]) {
            selDone[c] = true;
            sel[c] = selector.getValue((double) x, 0.0D, (double) z);
        }
        return sel[c];
    }

    private static int pick(double[] cuts, double v) {
        int i = 0;
        while (i < cuts.length && v >= cuts[i]) {
            i++;
        }
        return i;
    }

    /** Trilinear: the cell's corners at c (x0 z0), c100 (x1 z0), c001 (x0 z1), c101 (x1 z1), each +1 for y1. */
    private static double lerp(double[] v, int c000, int c100, int c001, int c101, double tx, double ty, double tz) {
        double x00 = v[c000] + tx * (v[c100] - v[c000]);
        double x10 = v[c000 + 1] + tx * (v[c100 + 1] - v[c000 + 1]);
        double x01 = v[c001] + tx * (v[c101] - v[c001]);
        double x11 = v[c001 + 1] + tx * (v[c101 + 1] - v[c001 + 1]);
        double y0 = x00 + ty * (x10 - x00);
        double y1 = x01 + ty * (x11 - x01);
        return y0 + tz * (y1 - y0);
    }

    private void add(int v) {
        if (count == out.length) {
            out = Arrays.copyOf(out, count * 2);
        }
        out[count++] = v;
    }

    /** The i-th position found: the blocks index ({@link #index}), its {@link #kind} and {@link #metal}. */
    public int at(int i) {
        return out[i];
    }

    public static int index(int packed) {
        return packed & 0x1FFFF;
    }

    public static int kind(int packed) {
        return packed >>> 17 & 3;
    }

    public static int metal(int packed) {
        return packed >>> 19;
    }
}
