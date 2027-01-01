package com.exiledradio.cavesandcliffsbackport.terrain.core;

import static com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes.*;

import java.util.Arrays;

/**
 * Codes for an ore that remembers which stone it replaced: {@code coal_ore[host=granite]}. 1.18.2 has no such states. They
 * are for a mod with an ore block per stone (Ore Stone Variants), and are placed only with {@link Decorator#hostedOres} on.
 *
 * <p>The codes exist in every game, and after all others, because chunks held on disk keep the numbers: a world that loses
 * the mod reads them as the plain ore, and no other code's number depends on them.
 */
final class HostedOres {
    private static final int[] HOSTS = {GRANITE, DIORITE, ANDESITE, TUFF};
    private static final int[] ORES = {COAL_ORE, IRON_ORE, GOLD_ORE, REDSTONE_ORE, EMERALD_ORE, LAPIS_ORE, DIAMOND_ORE, COPPER_ORE,
        DEEPSLATE_COAL_ORE, DEEPSLATE_IRON_ORE, DEEPSLATE_GOLD_ORE, DEEPSLATE_REDSTONE_ORE, DEEPSLATE_EMERALD_ORE, DEEPSLATE_LAPIS_ORE,
        DEEPSLATE_DIAMOND_ORE, DEEPSLATE_COPPER_ORE};
    /** By host's fixed code * FIXED + the ore's: the hosted code, or -1. */
    private static final int[] CODES = new int[FIXED * FIXED];

    static {
        Arrays.fill(CODES, -1);
        for (int host : HOSTS) {
            for (int ore : ORES) {
                // Deepslate ores replace deepslate and tuff only.
                if (host != TUFF && state(ore).startsWith("deepslate_")) {
                    continue;
                }
                CODES[host * FIXED + ore] = register(with(state(ore), state(host)));
            }
        }
    }

    private HostedOres() {
    }

    /** The ore's state with the host added, its properties sorted by name: {@code redstone_ore[host=tuff,lit=false]}. */
    private static String with(String ore, String host) {
        int bracket = ore.indexOf('[');
        return bracket < 0 ? ore + "[host=" + host + "]" : ore.substring(0, bracket) + "[host=" + host + "," + ore.substring(bracket + 1);
    }

    /** Registers the codes, if they are not yet. */
    static void init() {
    }

    /** The code of an ore set over {@code host}: the hosted one, or the ore itself where there is none. */
    static int over(int host, int ore) {
        int code = host < FIXED && ore < FIXED ? CODES[host * FIXED + ore] : -1;
        return code < 0 ? ore : code;
    }
}
