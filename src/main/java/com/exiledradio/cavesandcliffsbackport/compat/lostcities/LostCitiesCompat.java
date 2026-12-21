package com.exiledradio.cavesandcliffsbackport.compat.lostcities;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.height.HeightContent;

import net.minecraft.world.WorldType;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;

/**
 * The Lost Cities (McJty's, 1.12.2) on the 1.18 terrain: the {@code lc_cavescliffs} world type, Lost Cities' cities,
 * highways and railways built over a Caves &amp; Cliffs world from y -64 to 319 (the user's choice, 2026-12-21, after
 * a player asked for it). The name follows Lost Cities' own adapters ({@code lc_<type>}, its adaptingWorldTypes
 * setting), which build its cities on another world type's terrain; ours keeps the whole 1.18 chunk (its height,
 * biomes, caves, features and structures) and lets Lost Cities change only what it builds over
 * ({@link LostCitiesOverlay}).
 *
 * <p>Plain {@code lostcities} worlds are another matter: Lost Cities' own 1.12 terrain from y 0 up, and 1.18's below,
 * as OTG and RTG worlds ({@code height.otherWorldTypes} lists it).
 *
 * <p>This class names no Lost Cities class, so it loads without the mod.
 */
public final class LostCitiesCompat {

    /** The world type's name ({@code lc_} and Caves &amp; Cliffs, within 1.12's 16 letters for a world type). */
    public static final String NAME = "lc_cavescliffs";
    public static final String MOD_ID = "lostcities";

    @Nullable
    private static WorldType type;

    private LostCitiesCompat() {
    }

    /** Init: registers the world type when Lost Cities is installed and the Caves &amp; Cliffs type exists. */
    public static void init() {
        if (!Loader.isModLoaded(MOD_ID) || !HeightContent.allowed() || HeightContent.worldType() == null) {
            return;
        }
        for (WorldType t : WorldType.WORLD_TYPES) {
            if (t != null && NAME.equalsIgnoreCase(t.getName())) {
                CavesAndCliffsBackport.LOGGER.warn("Lost Cities: another mod registered a world type '{}' already; "
                        + "Lost Cities' cities on the 1.18 terrain are not offered.", NAME);
                return;
            }
        }
        try {
            type = Impl.make();
            CavesAndCliffsBackport.LOGGER.info("Lost Cities: world type '{}' registered (its cities on the 1.18 terrain).", NAME);
        } catch (LinkageError | RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.error("Lost Cities: could not register world type '{}' (an unexpected Lost "
                    + "Cities version?).", NAME, e);
        }
    }

    /** Whether this is the {@code lc_cavescliffs} type: a world from y -64 to 319 made by the 1.18 generator. */
    public static boolean isType(@Nullable WorldType t) {
        return t != null && t == type;
    }

    /** Keeps the Lost Cities classes out of this one. */
    private static final class Impl {
        static WorldType make() {
            return new LostCitiesWorldType(NAME);
        }
    }
}
