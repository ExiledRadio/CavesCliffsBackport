package com.exiledradio.cavesandcliffsbackport.upgrade.ffd;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;

import javax.annotation.Nullable;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Farmer's Future Delight's names and what each is in the backport family, from {@code ffd/mapping.txt} (made by
 * {@code tools/ffd/generate.py} from registry dumps of both). A name may list several targets (the same block in more
 * than one backport); the first one installed is used. Everything here is resolved against the live registries, so
 * a target whose backport is not installed is skipped.
 */
public final class FfdTable {

    public static final String MOD_ID = "farmers_future_delight";

    private static FfdTable instance;

    /** Block name to 16 lists of (target name, target meta), by meta. */
    private final Map<String, List<String[]>[]> blocks = new HashMap<>();
    /** Item name to (target name, target meta or "*"). */
    private final Map<String, List<String[]>> items = new HashMap<>();
    private final Map<String, List<String>> entities = new HashMap<>();
    /** Registry ("ENCHANTMENTS", "POTIONS", "POTION_TYPES") + " " + name to targets. */
    private final Map<String, List<String>> others = new HashMap<>();

    private FfdTable() {
    }

    public static synchronized FfdTable get() {
        if (instance == null) {
            instance = new FfdTable();
            instance.load();
        }
        return instance;
    }

    public static boolean isFfd(@Nullable ResourceLocation name) {
        return name != null && MOD_ID.equals(name.getNamespace());
    }

    public static boolean isFfd(@Nullable String name) {
        return name != null && name.startsWith(MOD_ID + ":");
    }

    @SuppressWarnings("unchecked")
    private void load() {
        InputStream in = FfdTable.class.getResourceAsStream("/assets/" + CavesAndCliffsBackport.MOD_ID + "/ffd/mapping.txt");
        if (in == null) {
            CavesAndCliffsBackport.LOGGER.error("Farmer's Future Delight conversion: ffd/mapping.txt is missing from the jar.");
            return;
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                String[] p = line.split(" ");
                switch (p[0]) {
                    case "B":
                        List<String[]>[] metas = blocks.get(p[1]);
                        if (metas == null) {
                            metas = new List[16];
                            blocks.put(p[1], metas);
                        }
                        int meta = Integer.parseInt(p[2]);
                        if (metas[meta] == null) {
                            metas[meta] = new ArrayList<>(1);
                        }
                        String core = shared(p[3]);
                        if (core != null) {
                            metas[meta].add(new String[] {core, p[4]});
                        }
                        metas[meta].add(new String[] {p[3], p[4]});
                        break;
                    case "I":
                        List<String[]> list = items.computeIfAbsent(p[1], k -> new ArrayList<>(1));
                        String coreItem = shared(p[3]);
                        if (coreItem != null) {
                            list.add(new String[] {coreItem, p[4]});
                        }
                        list.add(new String[] {p[3], p[4]});
                        break;
                    case "E":
                        entities.computeIfAbsent(p[1], k -> new ArrayList<>(1)).add(p[2]);
                        break;
                    case "R":
                        others.computeIfAbsent(p[1] + " " + p[2], k -> new ArrayList<>(1)).add(p[3]);
                        break;
                    default:
                        break;
                }
            }
        } catch (Exception e) {
            CavesAndCliffsBackport.LOGGER.error("Farmer's Future Delight conversion: could not read ffd/mapping.txt.", e);
        }
    }

    /** What an FFD block at this meta is now, or null when no installed backport has it (it becomes air). */
    @Nullable
    @SuppressWarnings("deprecation")
    public IBlockState block(String name, int meta) {
        List<String[]>[] metas = blocks.get(name);
        if (metas == null || metas[meta & 15] == null) {
            return null;
        }
        for (String[] t : metas[meta & 15]) {
            Block b = present(ForgeRegistries.BLOCKS, t[0]);
            if (b != null) {
                return b.getStateFromMeta(Integer.parseInt(t[1]));
            }
        }
        return null;
    }

    /** Whether the table knows this FFD block at all (installed or not). */
    public boolean knowsBlock(String name) {
        return blocks.containsKey(name);
    }

    /** (item name, meta or -1 to keep the stack's) for an FFD item, or null. */
    @Nullable
    public Object[] item(String name) {
        List<String[]> list = items.get(name);
        if (list == null) {
            return null;
        }
        for (String[] t : list) {
            if (present(ForgeRegistries.ITEMS, t[0]) != null) {
                return new Object[] {t[0], "*".equals(t[1]) ? -1 : Integer.parseInt(t[1])};
            }
        }
        return null;
    }

    @Nullable
    public String entity(String name) {
        List<String> list = entities.get(name);
        if (list != null) {
            for (String t : list) {
                if (present(ForgeRegistries.ENTITIES, t) != null) {
                    return t;
                }
            }
        }
        return null;
    }

    /** An enchantment, potion or potion type of FFD's: the installed target's name, or null. */
    @Nullable
    public String other(String registry, String name) {
        List<String> list = others.get(registry + " " + name);
        if (list == null) {
            return null;
        }
        IForgeRegistry<?> reg = "ENCHANTMENTS".equals(registry) ? ForgeRegistries.ENCHANTMENTS
                : "POTIONS".equals(registry) ? ForgeRegistries.POTIONS : ForgeRegistries.POTION_TYPES;
        for (String t : list) {
            if (present(reg, t) != null) {
                return t;
            }
        }
        return null;
    }

    /** Every item target name in use (for the remaps: a target two FFD items share cannot take an id twice). */
    Map<String, Integer> itemTargetCounts(Iterable<ResourceLocation> names) {
        Map<String, Integer> counts = new HashMap<>();
        for (ResourceLocation n : names) {
            Object[] t = item(n.toString());
            if (t != null) {
                counts.merge((String) t[0], 1, Integer::sum);
            }
        }
        return counts;
    }

    /**
     * Backport Core 1.5.1's name for a Village &amp; Pillage or Update Aquatic block it took over (its shared blocks:
     * stripped logs and wood, the five woods' trapdoors, buttons and pressure plates, blue ice, sea pickles), tried
     * before the older name; null for any other name. Same states and metadata, so the meta carries over.
     */
    @Nullable
    static String shared(String target) {
        int colon = target.indexOf(':');
        String ns = target.substring(0, colon);
        String path = target.substring(colon + 1);
        if (!"villagerbackport".equals(ns) && !"updateaquaticbackport".equals(ns)) {
            return null;
        }
        boolean shared = path.matches("stripped_(oak|spruce|birch|jungle|acacia|dark_oak)_(log|wood)")
                || path.matches("(spruce|birch|jungle|acacia|dark_oak)_(trapdoor|button|pressure_plate)")
                || "blue_ice".equals(path) || "sea_pickle".equals(path);
        return shared ? "backportcore:" + path : null;
    }

    @Nullable
    static <T extends IForgeRegistryEntry<T>> T present(IForgeRegistry<T> reg, String name) {
        ResourceLocation rl = new ResourceLocation(name);
        return reg.containsKey(rl) ? reg.getValue(rl) : null;
    }
}
