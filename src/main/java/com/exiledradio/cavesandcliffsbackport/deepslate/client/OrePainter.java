package com.exiledradio.cavesandcliffsbackport.deepslate.client;

import java.awt.image.BufferedImage;
import java.util.List;

/**
 * The image work behind modded deepslate ore textures: an ore texture minus the stone it was drawn on is the ore's
 * overlay, and the overlay drawn over deepslate is the deepslate ore. Plain {@code java.awt} images; every image is
 * read into ARGB first, so palette and keyed-transparency PNGs come out right.
 */
final class OrePainter {

    /** How far (per channel) a pixel may be from the stone under it and still count as stone. */
    static final int TOLERANCE = 14;
    /** How far (per channel) a pixel anywhere may be from one of the stone's own shades and still count as stone. */
    static final int SHADE = 3;
    /** A stone with more shades than this (a detailed resource pack's) is matched by place only. */
    static final int MAX_SHADES = 256;
    /** An ore texture matches a base when at least this share of its pixels are the base's. */
    static final double MATCH = 0.25;
    /** A texture with at least this share of see-through pixels is an overlay layer, used as it is. */
    static final double LAYER = 0.10;

    /** "Undefined" in a base: matches nothing. */
    static final int NONE = 0;

    private OrePainter() {
    }

    static BufferedImage argb(BufferedImage in) {
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        out.getGraphics().drawImage(in, 0, 0, null);
        return out;
    }

    /** The side of one animation frame: frames stack downward and are square. */
    static int frame(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        return h % w == 0 ? w : h;
    }

    /** The first frame's pixels (w x f, row by row). */
    static int[] firstFrame(BufferedImage img) {
        int w = img.getWidth(), f = Math.min(frame(img), img.getHeight());
        return img.getRGB(0, 0, w, f, null, 0, w);
    }

    /** An image scaled to w x h by nearest pixel, as Minecraft scales a 16x texture against a 32x one. */
    static int[] scaled(BufferedImage img, int w, int h) {
        int[] out = new int[w * h];
        int sw = img.getWidth(), sh = Math.min(img.getHeight(), img.getWidth());
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out[y * w + x] = img.getRGB(x * sw / w, y * sh / h);
            }
        }
        return out;
    }

    static boolean close(int a, int b) {
        return (b >>> 24) >= 128 && near(a, b, TOLERANCE);
    }

    /** The largest per-channel difference of two colors. */
    static int distance(int a, int b) {
        int d = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            d = Math.max(d, Math.abs(((a >> shift) & 255) - ((b >> shift) & 255)));
        }
        return d;
    }

    static boolean near(int a, int b, int tolerance) {
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs(((a >> shift) & 255) - ((b >> shift) & 255)) > tolerance) {
                return false;
            }
        }
        return true;
    }

    /** @return the share of see-through pixels */
    static double clear(int[] px) {
        int n = 0;
        for (int p : px) {
            if ((p >>> 24) < 128) {
                n++;
            }
        }
        return n / (double) px.length;
    }

    /** @return the share of the texture's pixels that are the base's */
    static double match(int[] px, int[] base) {
        int n = 0;
        for (int i = 0; i < px.length && i < base.length; i++) {
            if (close(px[i], base[i])) {
                n++;
            }
        }
        return n / (double) px.length;
    }

    /**
     * A mod's own stone: per pixel, the color most of its ore textures agree on (at least half of them, and two).
     *
     * @return the base, {@link #NONE} where they don't agree; or null when fewer than three textures are given
     */
    static int[] consensus(List<int[]> textures) {
        if (textures.size() < 3) {
            return null;
        }
        int len = textures.get(0).length;
        int need = Math.max(2, (textures.size() + 1) / 2);
        int[] base = new int[len];
        for (int i = 0; i < len; i++) {
            int best = NONE, bestCount = 0;
            for (int[] a : textures) {
                int count = 0;
                for (int[] b : textures) {
                    if (close(a[i], b[i])) {
                        count++;
                    }
                }
                if (count > bestCount) {
                    bestCount = count;
                    best = a[i];
                }
            }
            base[i] = bestCount >= need ? best | 0xFF000000 : NONE;
        }
        return base;
    }

    /**
     * Paints the deepslate ore: every pixel of the ore that is none of the bases (and not see-through) over deepslate.
     *
     * @param bases the stones the ore may have been drawn on, each the size of one frame
     */
    static BufferedImage paint(BufferedImage ore, List<int[]> bases, BufferedImage deepslate) {
        return paint(ore, bases, deepslate, null);
    }

    /**
     * @param oreMask the pixels (of one frame) to draw as ore, from the texture's family; null to tell them by color
     */
    static BufferedImage paint(BufferedImage ore, List<int[]> bases, BufferedImage deepslate, boolean[] oreMask) {
        return paint(ore, bases, deepslate, deepslate, oreMask);
    }

    /**
     * @param vanillaDeepslate 1.17's deepslate: the ore's greys move by its brightness, so that a resource pack's deepslate
     *                         changes the rock behind the ore and not the ore
     */
    static BufferedImage paint(BufferedImage ore, List<int[]> bases, BufferedImage deepslate, BufferedImage vanillaDeepslate, boolean[] oreMask) {
        int w = ore.getWidth(), h = ore.getHeight(), f = frame(ore);
        int[] ds = scaled(deepslate, w, f);
        // Deepslate at a higher resolution (a 32x resource pack's under a 16x ore) shows at its own: the ore is
        // enlarged by whole pixels, nearest, and deepslate's own pixels fill in around the specks.
        int k = scale(w, deepslate.getWidth());
        int[] fine = k == 1 ? ds : scaled(deepslate, w * k, f * k);
        // How much darker deepslate is than the stone the ore was drawn on: what its grey pixels move by.
        double stoneLuma = bases.isEmpty() ? 0 : meanLuma(bases.get(0));
        int shift = stoneLuma == 0 ? 0 : (int) Math.round(meanLuma(vanillaDeepslate == deepslate ? ds : scaled(vanillaDeepslate, w, f)) - stoneLuma);
        // The stone's own shades: an ore drawn on a moved or older copy of the stone keeps them, off their places.
        java.util.Set<Integer> shades = new java.util.HashSet<Integer>();
        for (int[] b : bases) {
            for (int c : b) {
                if ((c >>> 24) >= 128) {
                    shades.add(c & 0xFFFFFF);
                }
            }
        }
        BufferedImage out = new BufferedImage(w * k, h * k, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h * k; y++) {
            for (int x = 0; x < w * k; x++) {
                int local = (y / k % f) * w + x / k;
                int fineAt = (y % (f * k)) * w * k + x;
                int p = ore.getRGB(x / k, y / k);
                boolean stone = (p >>> 24) < 128;
                if (oreMask != null) {
                    stone |= local >= oreMask.length || !oreMask[local];
                    out.setRGB(x, y, stone ? fine[fineAt] | 0xFF000000 : onDeepslate(p, shift));
                    continue;
                }
                for (int[] b : bases) {
                    stone |= close(p, b[local]);
                }
                if (!stone && shades.size() <= MAX_SHADES) {
                    for (int s : shades) {
                        if (near(p, s, SHADE)) {
                            stone = true;
                            break;
                        }
                    }
                }
                out.setRGB(x, y, stone ? fine[fineAt] | 0xFF000000 : onDeepslate(p, shift));
            }
        }
        return out;
    }

    /** @return how many times a texture w wide is enlarged to show a base this wide at its own resolution (at most 512 wide) */
    static int scale(int w, int baseWidth) {
        if (baseWidth <= w || baseWidth % w != 0) {
            return 1;
        }
        return Math.min(baseWidth / w, Math.max(1, 512 / w));
    }

    /** A pixel of this chroma (largest channel minus smallest) or less is grey and moves the whole shift. */
    static final int GREY = 8;
    /** A pixel of this chroma or more is colored and keeps its color. */
    static final int COLORED = 64;

    /**
     * An ore pixel as 1.17 draws it on deepslate. Mojang kept the colored pixels of each speck and redrew the grey ones
     * (the speck's shading, silver and white specks) in deepslate's own greys: each keeps its contrast with the rock
     * around it, moved by deepslate's brightness minus the stone's (stone's 162 / 143 / 92 became 121 / 100 / 48).
     * Here the move is weighted by how grey the pixel is.
     */
    static int onDeepslate(int p, int shift) {
        int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
        int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
        double weight = chroma <= GREY ? 1 : chroma >= COLORED ? 0 : (COLORED - chroma) / (double) (COLORED - GREY);
        int d = (int) Math.round(shift * weight);
        return 0xFF000000 | channel(r, d) << 16 | channel(g, d) << 8 | channel(b, d);
    }

    /** One channel moved by d; a dark one never below a quarter of itself (vanilla's coal: 37 became 10). */
    private static int channel(int c, int d) {
        return Math.min(255, Math.max(c + d, c / 4));
    }

    /** The mean luminance of the defined (opaque) pixels. */
    static double meanLuma(int[] px) {
        double sum = 0;
        int n = 0;
        for (int c : px) {
            if ((c >>> 24) >= 128) {
                sum += 0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255);
                n++;
            }
        }
        return n == 0 ? 0 : sum / n;
    }
}
