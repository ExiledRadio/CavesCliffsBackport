package com.exiledradio.cavesandcliffsbackport.deepslate.client;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * The image work behind {@link OreBackgrounds}: an ore texture drawn on one look of a rock (1.12.2's stone, 1.14's,
 * 1.17's deepslate) with only that rock changed to the one in use. A pixel that is the old rock's at its place becomes
 * the new rock's; every other pixel is the ore's (its specks and the shading drawn around them) and stays exactly as
 * it was. Plain {@code java.awt} images, no game classes, so {@code tools/oretextures} runs the very same code.
 */
final class OreBackground {

    /** A pixel this close (per channel) to the rock at its place is the rock. */
    static final int SAME = 3;
    /** A pixel this close is a faint copy of the rock, unless it touches the ore: then it is the ore's shading. */
    static final int FAINT = 14;
    /** An ore was drawn on a rock when at least this share of its pixels are the rock's at their place... */
    static final double MATCH = 0.20;
    /** ...and that many times more than a moved copy of the rock matches (a rock has few greys: some match by chance). */
    static final double OVER_CHANCE = 1.3;
    /** An ore with less than this share of its rock exact is drawn on a faint copy of it (Immersive Engineering's). */
    static final double EXACT = 0.60;
    /** Overlay layers (more see-through pixels than this) have no rock of their own. */
    static final double LAYER = 0.10;

    /** A rock with more colors than this (a detailed resource pack's) is told by place only. */
    static final int MAX_SHADES = 32;

    private static final double[][] SHIFTS = {{0.5, 0.5}, {0.3125, 0.1875}, {0.1875, 0.6875}};

    /** One look a rock can have, and the look in use now. */
    static final class Rock {
        final BufferedImage look, now;

        Rock(BufferedImage look, BufferedImage now) {
            this.look = look;
            this.now = now;
        }
    }

    private OreBackground() {
    }

    /** @return the share of the frame's pixels that are the rock's at their place */
    static double share(int[] px, int[] rock, int tolerance) {
        int n = 0;
        for (int i = 0; i < px.length; i++) {
            if (same(px[i], rock[i], tolerance)) {
                n++;
            }
        }
        return n / (double) px.length;
    }

    private static boolean same(int p, int rock, int tolerance) {
        return (p >>> 24) >= 128 && (rock >>> 24) >= 128 && OrePainter.distance(p, rock) <= tolerance;
    }

    /** @return {@link #share} when the ore was drawn on this rock, else 0 */
    static double drawnOn(int[] px, int[] rock, int w, int f) {
        double at = share(px, rock, SAME);
        if (at < MATCH) {
            return 0;
        }
        for (double[] s : SHIFTS) {
            int dx = (int) (s[0] * w), dy = (int) (s[1] * f);
            int[] moved = new int[rock.length];
            for (int y = 0; y < f; y++) {
                for (int x = 0; x < w; x++) {
                    moved[y * w + x] = rock[((y + dy) % f) * w + (x + dx) % w];
                }
            }
            if (at < OVER_CHANCE * share(px, moved, SAME)) {
                return 0;
            }
        }
        return at;
    }

    /**
     * @param ore   an ore texture (any size; animation frames stacked downward)
     * @param rocks every look of every rock it may have been drawn on, those in use included
     * @return the ore on the rock in use, or null when it needs no change (drawn on that one already, or on none)
     */
    @Nullable
    static BufferedImage swap(BufferedImage ore, List<Rock> rocks) {
        int w = ore.getWidth(), h = ore.getHeight(), f = OrePainter.frame(ore);
        if (w < 1 || f < 1 || f > h || w > 512) {
            return null;
        }
        int[] first = OrePainter.firstFrame(ore);
        if (OrePainter.clear(first) >= LAYER) {
            return null;
        }
        Rock best = null;
        double most = 0;
        for (Rock r : rocks) {
            double at = drawnOn(first, OrePainter.scaled(r.look, w, f), w, f);
            if (at > most) {
                most = at;
                best = r;
            }
        }
        if (best == null || equal(best.look, best.now)) {
            return null;
        }
        // A rock at a higher resolution (a 32x resource pack's under a 16x ore) shows at its own: the ore is enlarged by
        // whole pixels, nearest.
        int[] was = OrePainter.scaled(best.look, w, f);
        int k = OrePainter.scale(w, best.now.getWidth());
        int[] now = OrePainter.scaled(best.now, w * k, f * k);
        BufferedImage out = new BufferedImage(w * k, h * k, BufferedImage.TYPE_INT_ARGB);
        for (int top = 0; top + f <= h; top += f) {
            int[] px = ore.getRGB(0, top, w, f, null, 0, w);
            boolean[] rock = rockPixels(px, was, w, f);
            for (int y = 0; y < f * k; y++) {
                for (int x = 0; x < w * k; x++) {
                    int at = y / k * w + x / k;
                    out.setRGB(x, top * k + y, rock[at] ? now[y * w * k + x] | 0xFF000000 : px[at]);
                }
            }
        }
        return out;
    }

    /** @return per pixel of one frame, whether it is the rock */
    static boolean[] rockPixels(int[] px, int[] was, int w, int f) {
        // The rock's own greys, also off their places: 1.17's ores moved some of the stone's pixels around their specks.
        java.util.Set<Integer> shades = new java.util.HashSet<Integer>();
        for (int c : was) {
            shades.add(c & 0xFFFFFF);
        }
        boolean moved = shades.size() <= MAX_SHADES;
        boolean faintCopy = share(px, was, SAME) < EXACT * share(px, was, FAINT);
        boolean[] rock = new boolean[px.length];
        for (int y = 0; y < f; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                rock[i] = same(px[i], was[i], SAME) || moved && (px[i] >>> 24) >= 128 && shades.contains(px[i] & 0xFFFFFF)
                        || same(px[i], was[i], FAINT) && (faintCopy || !touchesOre(px, was, w, f, x, y));
            }
        }
        return rock;
    }

    private static boolean touchesOre(int[] px, int[] was, int w, int f, int x, int y) {
        for (int v = Math.max(0, y - 1); v <= Math.min(f - 1, y + 1); v++) {
            for (int u = Math.max(0, x - 1); u <= Math.min(w - 1, x + 1); u++) {
                if (!same(px[v * w + u], was[v * w + u], FAINT)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean equal(BufferedImage a, BufferedImage b) {
        int w = a.getWidth(), h = a.getHeight();
        return w == b.getWidth() && h == b.getHeight()
                && java.util.Arrays.equals(a.getRGB(0, 0, w, h, null, 0, w), b.getRGB(0, 0, w, h, null, 0, w));
    }
}
