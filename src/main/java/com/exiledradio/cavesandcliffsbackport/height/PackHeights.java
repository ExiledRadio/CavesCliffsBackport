package com.exiledradio.cavesandcliffsbackport.height;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * The heights data packs ask for: Backport Core (1.10.0 and later) makes the dimensions a world's packs describe, and
 * one whose {@code dimension_type} goes below y 0 or above y 255 gets the extended height as it is first made.
 */
public final class PackHeights {
    private static boolean looked;
    private static Method heights;

    private PackHeights() {
    }

    /** Whether a data pack makes the dimension, and beyond y 0 to 255. Server side, as its world is constructed. */
    public static synchronized boolean wants(int dimension) {
        if (!looked) {
            looked = true;
            try {
                heights = Class.forName("com.exiledradio.backportcore.worldgen.pack.host.PackWorlds").getMethod("heights", int.class);
            } catch (ClassNotFoundException e) {
                // An older Core: it makes no dimensions.
                heights = null;
            } catch (NoSuchMethodException e) {
                CavesAndCliffsBackport.LOGGER.warn("Extended height: this Backport Core does not say how tall data packs' dimensions are.");
            }
        }
        if (heights == null) {
            return false;
        }
        try {
            int[] range = (int[]) heights.invoke(null, dimension);
            return range != null && (range[0] < 0 || range[1] > 256);
        } catch (IllegalAccessException | InvocationTargetException e) {
            CavesAndCliffsBackport.LOGGER.warn("Extended height: the heights of data packs' dimension {} can't be read.", dimension, e);
            return false;
        }
    }
}
