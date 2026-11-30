package com.exiledradio.cavesandcliffsbackport.common;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;

import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.IForgeRegistry;

import java.lang.reflect.Field;
import java.util.BitSet;

/**
 * Free ids in a registry, for blocks made per installed mod (deepslate forms of modded ores, raw ore blocks). 1.12.2
 * has 4096 block ids; a big pack can use nearly all of them, and one block past the limit crashes the game at startup
 * ("Invalid id 4096 - maximum id range exceeded"). JustEnoughIDs and RoughlyEnoughIDs raise the limit, which this
 * reads from the registry itself.
 */
public final class BlockIds {

    /** Ids left for mods that register after this mod. */
    public static final int RESERVE = 32;

    private static Field availability;
    private static Field max;
    private static Field min;
    private static boolean looked;
    private static boolean warned;

    private BlockIds() {
    }

    /** @return how many more entries the registry takes, or {@link Integer#MAX_VALUE} when it can't be read */
    public static int free(IForgeRegistry<?> registry) {
        if (!(registry instanceof ForgeRegistry)) {
            return Integer.MAX_VALUE;
        }
        try {
            if (!looked) {
                looked = true;
                availability = ForgeRegistry.class.getDeclaredField("availabilityMap");
                availability.setAccessible(true);
                max = ForgeRegistry.class.getDeclaredField("max");
                max.setAccessible(true);
                min = ForgeRegistry.class.getDeclaredField("min");
                min.setAccessible(true);
            }
            if (availability == null) {
                return Integer.MAX_VALUE;
            }
            BitSet used = (BitSet) availability.get(registry);
            long room = (long) max.getInt(registry) - min.getInt(registry) + 1 - used.cardinality();
            return (int) Math.max(0, Math.min(Integer.MAX_VALUE, room));
        } catch (Exception e) {
            availability = null;
            return Integer.MAX_VALUE;
        }
    }

    /** @return whether one more block of this kind fits while leaving {@link #RESERVE} ids for other mods */
    public static boolean room(IForgeRegistry<?> registry, String what) {
        if (free(registry) > RESERVE) {
            return true;
        }
        if (!warned) {
            warned = true;
            CavesAndCliffsBackport.LOGGER.warn("The block id limit is almost reached ({} ids left), so {} and any after it "
                    + "are not added. Install JustEnoughIDs or RoughlyEnoughIDs to raise the limit.", free(registry), what);
        }
        return false;
    }
}
