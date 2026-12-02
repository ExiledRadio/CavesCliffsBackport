package com.exiledradio.cavesandcliffsbackport.goat;

import com.exiledradio.backportcore.goat.Goats;
import com.exiledradio.cavesandcliffsbackport.ModConfig;

/**
 * Stream Gt: goats and screaming goats.
 *
 * <p>The goat is Backport Core's since Core 1.6.0 ({@code backportcore:goat}, Core's {@code goat.Goats}): this mod's
 * goat moved there unchanged, so Wild Update Backport no longer needs a copy of it. Here are only this mod's part:
 * asking Core for the goat with this mod's settings (the owner's, so they win over Wild Update's), the boat
 * advancement ({@code cavesandcliffsbackport:husbandry/ride_a_boat_with_a_goat}, which Core grants), and the kids'
 * renderer ({@code client.GoatClient}). A world's {@code cavesandcliffsbackport:goat} and its sound events become
 * Core's as it loads, with every saved tag.
 */
public final class GoatContent {

    /** Granted by Core's goat: a player and a goat in the same boat. */
    public static final String BOAT_ADVANCEMENT = Goats.BOAT_ADVANCEMENT;

    /** This mod's goat settings, handed to Core. */
    static final Goats.Settings SETTINGS = new Goats.Settings() {
        @Override
        public boolean enabled() {
            return ModConfig.goats.enabled;
        }

        @Override
        public int spawnWeight() {
            return ModConfig.goats.spawnWeight;
        }

        @Override
        public String[] spawnBiomes() {
            return ModConfig.goats.spawnBiomes;
        }

        @Override
        public boolean ramming() {
            return ModConfig.goats.ramming;
        }
    };

    private GoatContent() {
    }

    /** From pre-init: asks Core for the goat, even with goats off (Core then registers none). */
    public static void preInit() {
        Goats.request(com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport.MOD_ID, SETTINGS);
    }

    public static boolean enabled() {
        return ModConfig.goats.enabled;
    }

    /** @return true once Core's goat is registered in this game */
    public static boolean on() {
        return Goats.registered();
    }
}
