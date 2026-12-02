package com.exiledradio.cavesandcliffsbackport.terrain;

import com.exiledradio.cavesandcliffsbackport.terrain.core.Presets;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * A Caves &amp; Cliffs world's own terrain settings, kept in its generator options string (level.dat's
 * {@code generatorOptions}: the Customize screen writes it on Create World, a server takes it from server.properties'
 * {@code generator-settings}). Empty, or a world made before these settings, means Normal with the config's modded
 * biome settings.
 *
 * <p>The string is either a preset name alone ({@code normal}, {@code large_biomes}, {@code amplified}) or JSON:
 * <pre>
 * {"preset":"large_biomes","moddedShare":75,"regionSize":4,"excludedMods":["traverse"]}
 * </pre>
 * Every key is optional. {@code preset} is the vanilla noise settings (seeds match vanilla's world of that type);
 * {@code moddedShare} the percent of the world in other mods' biome regions (0 to 100; absent: the config's region
 * weights); {@code regionSize} TerraBlender's region size, 2 to 6 (absent: the config's); {@code excludedMods} mods
 * whose biomes stay out of this world, on top of the config's list. Unknown keys are ignored, so a newer version's
 * string still loads.
 */
public final class WorldOptions {

    public static final WorldOptions DEFAULT = new WorldOptions(Presets.NORMAL, -1, -1, new TreeSet<String>());

    /** {@link Presets}. */
    public final int preset;
    /** Percent of the world in modded regions, or -1 for the config's weights. */
    public final int moddedShare;
    /** TerraBlender's region size, or -1 for the config's. */
    public final int regionSize;
    /** Mod ids whose biomes stay out of this world (lowercase). */
    public final Set<String> excludedMods;

    public WorldOptions(int preset, int moddedShare, int regionSize, Set<String> excludedMods) {
        this.preset = preset >= 0 && preset < Presets.COUNT ? preset : Presets.NORMAL;
        this.moddedShare = moddedShare < 0 ? -1 : Math.min(100, moddedShare);
        this.regionSize = regionSize < 0 ? -1 : Math.max(2, Math.min(6, regionSize));
        this.excludedMods = java.util.Collections.unmodifiableSet(new TreeSet<String>(excludedMods));
    }

    /**
     * The options in a generator options string. Never null: a string this version cannot read is reported in
     * problem (when given) and means Normal.
     */
    public static WorldOptions parse(@Nullable String options, @Nullable StringBuilder problem) {
        if (options == null || options.trim().isEmpty()) {
            return DEFAULT;
        }
        String s = options.trim();
        if (!s.startsWith("{")) {
            int p = Presets.byName(s);
            if (p < 0) {
                note(problem, "unknown preset '" + s + "'");
                return DEFAULT;
            }
            return new WorldOptions(p, -1, -1, new TreeSet<String>());
        }
        try {
            JsonElement root = new JsonParser().parse(s);
            if (!root.isJsonObject()) {
                note(problem, "not a JSON object");
                return DEFAULT;
            }
            JsonObject o = root.getAsJsonObject();
            int preset = Presets.NORMAL;
            if (o.has("preset")) {
                preset = Presets.byName(o.get("preset").getAsString());
                if (preset < 0) {
                    note(problem, "unknown preset '" + o.get("preset").getAsString() + "'");
                    preset = Presets.NORMAL;
                }
            }
            int share = o.has("moddedShare") ? (int) Math.round(o.get("moddedShare").getAsDouble()) : -1;
            int size = o.has("regionSize") ? o.get("regionSize").getAsInt() : -1;
            Set<String> excluded = new TreeSet<String>();
            if (o.has("excludedMods") && o.get("excludedMods").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("excludedMods")) {
                    String id = e.getAsString().trim().toLowerCase(Locale.ROOT);
                    if (!id.isEmpty()) {
                        excluded.add(id);
                    }
                }
            }
            return new WorldOptions(preset, share, size, excluded);
        } catch (RuntimeException e) {
            note(problem, "unreadable (" + e.getMessage() + ")");
            return DEFAULT;
        }
    }

    private static void note(@Nullable StringBuilder problem, String text) {
        if (problem != null) {
            problem.append(text);
        }
    }

    /** The generator options string: a bare preset name when nothing else is set, "" for all defaults. */
    public String write() {
        if (moddedShare < 0 && regionSize < 0 && excludedMods.isEmpty()) {
            return preset == Presets.NORMAL ? "" : Presets.name(preset);
        }
        JsonObject o = new JsonObject();
        o.addProperty("preset", Presets.name(preset));
        if (moddedShare >= 0) {
            o.addProperty("moddedShare", moddedShare);
        }
        if (regionSize >= 0) {
            o.addProperty("regionSize", regionSize);
        }
        if (!excludedMods.isEmpty()) {
            JsonArray a = new JsonArray();
            for (String id : excludedMods) {
                a.add(id);
            }
            o.add("excludedMods", a);
        }
        return o.toString();
    }

    public WorldOptions withPreset(int p) {
        return new WorldOptions(p, moddedShare, regionSize, excludedMods);
    }

    public WorldOptions withModdedShare(int share) {
        return new WorldOptions(preset, share, regionSize, excludedMods);
    }

    public WorldOptions withRegionSize(int size) {
        return new WorldOptions(preset, moddedShare, size, excludedMods);
    }

    public WorldOptions withExcluded(String modid, boolean excluded) {
        Set<String> set = new TreeSet<String>(excludedMods);
        if (excluded) {
            set.add(modid.toLowerCase(Locale.ROOT));
        } else {
            set.remove(modid.toLowerCase(Locale.ROOT));
        }
        return new WorldOptions(preset, moddedShare, regionSize, set);
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof WorldOptions)) {
            return false;
        }
        WorldOptions o = (WorldOptions) other;
        return preset == o.preset && moddedShare == o.moddedShare && regionSize == o.regionSize
                && excludedMods.equals(o.excludedMods);
    }

    @Override
    public int hashCode() {
        return ((preset * 31 + moddedShare) * 31 + regionSize) * 31 + excludedMods.hashCode();
    }

    @Override
    public String toString() {
        String w = write();
        return w.isEmpty() ? "normal" : w;
    }
}
