package com.exiledradio.cavesandcliffsbackport.deepslate;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;

import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * {@code deepslate.rawOreOreNames}: whether raw ores also get their ores' {@code ore*} names. The ore dictionary is one
 * list for every mod, so a mod ID in the setting (a mod that treats every {@code ore*} entry as a block) turns the names
 * off for the whole game while that mod is installed; an ore name turns off that one; {@code *} turns them all off.
 */
public final class RawOreNames {

    @Nullable
    private static Set<String> names;
    @Nullable
    private static Boolean allowed;
    @Nullable
    private static String why;

    private RawOreNames() {
    }

    private static synchronized void read() {
        if (allowed != null) {
            return;
        }
        Set<String> n = new LinkedHashSet<String>();
        boolean all = true;
        String reason = null;
        for (String e : ModConfig.deepslate.rawOreOreNames) {
            String t = e == null ? "" : e.trim();
            if (t.isEmpty()) {
                continue;
            }
            if ("*".equals(t)) {
                all = false;
                reason = "*";
            } else if (t.startsWith("ore") && t.length() > 3 && Character.isUpperCase(t.charAt(3))) {
                n.add(t);
            } else if (Loader.isModLoaded(t)) {
                all = false;
                reason = reason == null ? t : reason + ", " + t;
            }
        }
        names = n;
        allowed = all;
        why = reason;
        if (!all) {
            CavesAndCliffsBackport.LOGGER.info("Raw ores: no ore* names for raw ores (deepslate.rawOreOreNames: {}).", reason);
        }
    }

    /** @return whether raw ores get ore* names at all in this game */
    public static boolean allowed() {
        read();
        return allowed;
    }

    /** @return whether a raw ore may be listed under this ore name */
    public static boolean allowed(String oreName) {
        read();
        return allowed && !names.contains(oreName);
    }

    /** @return the setting entries that turned the names off, or null */
    @Nullable
    public static String why() {
        read();
        return why;
    }
}
