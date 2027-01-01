package com.exiledradio.cavesandcliffsbackport.deepslate;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.common.BlockBasic;
import com.exiledradio.cavesandcliffsbackport.common.Content;
import com.exiledradio.cavesandcliffsbackport.compat.orestonevariants.OreStoneVariants;
import com.exiledradio.cavesandcliffsbackport.copper.CopperContent;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * 1.17's raw ores for other mods' metal ores (see docs/MODDED_RAW_ORES.md).
 *
 * <h2>Which metals</h2>
 * A fixed list of the metals 1.12.2 mods put in stone ({@link #KNOWN}) plus {@code deepslate.moddedRawOresExtra}, so
 * the items and blocks are registered the same in every game whatever the ore dictionary says at registration time.
 * Each gets {@code raw_<metal>} and {@code raw_<metal>_block}. A metal becomes <em>active</em> when one of stream O1's
 * confirmed ores ({@link ModdedOres}) is listed under {@code ore<Metal>} and smelts to something: only then is it in
 * the creative menu and JEI, with drops, smelting and recipes. Iron, gold and copper ores of other mods use this
 * mod's own raw iron, raw gold and raw copper.
 *
 * <h2>Drops</h2>
 * An active metal's ores, the stone ore and its deepslate form, drop the raw item where they would drop themselves,
 * with 1.17's ore Fortune; Silk Touch keeps the ore ({@code deepslate.moddedRawOreDrops}).
 *
 * <h2>Ore dictionary</h2>
 * {@code raw<Metal>}, and every {@code ore*} name of the ores that drop it, so ore-processing machines take the raw
 * item as they take the ore ({@code deepslate.rawOreOreNames} leaves the second out). Raw iron, gold and copper get
 * {@code oreIron}, {@code oreGold} and {@code oreCopper} the same way. {@link RawOreMachines} gives the big machines
 * their own raw recipes at {@code deepslate.rawOreMachineYield}.
 */
@Mod.EventBusSubscriber(modid = CavesAndCliffsBackport.MOD_ID)
public final class ModdedRawOres {

    /**
     * Metals of 1.12.2 mods' Overworld ores, by ore dictionary name. Order is registration order; never reorder or
     * remove (a removed item is a missing item in old worlds), only append.
     */
    static final String[] KNOWN = {"Tin", "Silver", "Lead", "Aluminum", "Nickel", "Platinum", "Iridium", "Mithril",
            "Uranium", "Osmium", "Thorium", "Boron", "Lithium", "Magnesium", "Zinc", "Tungsten", "Titanium", "Cobalt",
            "Bismuth", "Antimony", "Cadmium", "Manganese", "Chromium", "Yellorium", "Adamantine", "ColdIron", "Copper",
            "Umbrium"};

    /** Other spellings of a metal's ore dictionary name: ore and ingot names that mean the same metal. */
    private static final Map<String, String> SAME = new LinkedHashMap<String, String>();

    static {
        SAME.put("Aluminium", "Aluminum");
        SAME.put("Bauxite", "Aluminum");
        SAME.put("Yellorite", "Yellorium");
        SAME.put("Chrome", "Chromium");
        SAME.put("Coldiron", "ColdIron");
        SAME.put("Wolfram", "Tungsten");
    }

    private static final Pattern NAME = Pattern.compile("[A-Z][A-Za-z0-9]*");

    /** One raw metal: its item, storage block and what this game made of it. */
    public static final class Metal {
        public final String name;
        /** raw_ + the name in snake case: raw_tin, raw_cold_iron. */
        public final String path;
        Item raw;
        @Nullable
        Block block;
        /** This mod's own raw iron, gold or copper: not ours to register here. */
        final boolean own;
        volatile boolean active;
        /** The ores that drop it: originals and their deepslate forms. */
        final Set<Block> oreBlocks = Collections.newSetFromMap(new java.util.IdentityHashMap<Block, Boolean>());
        final Map<Block, Set<Integer>> oreMetas = new java.util.IdentityHashMap<Block, Set<Integer>>();
        /** The stone ores (not deepslate forms) that drop it, first confirmed first. */
        final Set<IBlockState> stoneOres = new java.util.LinkedHashSet<IBlockState>();
        /** Every ore dictionary name of its ores (oreTin, oreAluminium...). */
        final Set<String> oreNames = new TreeSet<String>();
        final Set<String> registered = new HashSet<String>();
        /** What one raw item smelts into, and its experience: the ore's. */
        ItemStack ingot = ItemStack.EMPTY;
        float experience;
        /** The mods whose ores drop it. */
        final Set<String> mods = new TreeSet<String>();
        boolean recipes;

        Metal(String name, boolean own) {
            this.name = name;
            this.path = "raw_" + snake(name);
            this.own = own;
        }

        public boolean active() {
            return this.active;
        }

        public Item raw() {
            return this.raw;
        }

        @Nullable
        public Block block() {
            return this.block;
        }

        public ItemStack ingot() {
            return this.ingot;
        }

        public float experience() {
            return this.experience;
        }

        public Set<String> oreNames() {
            return Collections.unmodifiableSet(this.oreNames);
        }

        /** The stone ores that drop it, first confirmed first (mod load order): a modded ore vein uses the first. */
        public List<IBlockState> stoneOres() {
            return new ArrayList<IBlockState>(this.stoneOres);
        }

        public Set<String> mods() {
            return Collections.unmodifiableSet(this.mods);
        }

        public boolean own() {
            return this.own;
        }

        /** @return whether a block state is one of the ores that drop this */
        public boolean dropsFrom(IBlockState st) {
            Set<Integer> metas = this.oreMetas.get(st.getBlock());
            if (metas == null) {
                return false;
            }
            try {
                return metas.contains(st.getBlock().getMetaFromState(st));
            } catch (RuntimeException e) {
                return false;
            }
        }

        @Override
        public String toString() {
            return this.name;
        }
    }

    private static final Map<String, Metal> METALS = new LinkedHashMap<String, Metal>();

    private ModdedRawOres() {
    }

    public static boolean enabled() {
        return ModdedOres.enabled() && ModConfig.deepslate.moddedRawOres;
    }

    static String snake(String camel) {
        return camel.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    /** The metal an ore dictionary suffix names, after {@link #SAME}. */
    static String canonical(String suffix) {
        String s = SAME.get(suffix);
        return s != null ? s : suffix;
    }

    /** @return every metal, active or not, in registration order */
    public static Collection<Metal> metals() {
        return Collections.unmodifiableCollection(METALS.values());
    }

    @Nullable
    public static Metal metal(String name) {
        return METALS.get(canonical(name));
    }

    /** The metals of the vanilla-named raw items this mod has anyway. */
    private static boolean ownMetal(String name) {
        return "Iron".equals(name) || "Gold".equals(name) || "Copper".equals(name) && CopperContent.enabled();
    }

    private static List<String> names() {
        List<String> out = new ArrayList<String>();
        if (DeepslateContent.enabled()) {
            // Raw iron and gold are the deepslate stream's (deepslate.enabled); with only its ores on there are none.
            out.add("Iron");
            out.add("Gold");
        }
        for (String k : KNOWN) {
            out.add(k);
        }
        for (String e : ModConfig.deepslate.moddedRawOresExtra) {
            String t = e == null ? "" : e.trim();
            if (t.isEmpty()) {
                continue;
            }
            if (!NAME.matcher(t).matches()) {
                CavesAndCliffsBackport.LOGGER.warn("deepslate.moddedRawOresExtra: \"{}\" is not an ore dictionary metal name (Tin, ColdIron); ignored.", e);
                continue;
            }
            t = canonical(t);
            if (!out.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Registration

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        if (!enabled()) {
            return;
        }
        IForgeRegistry<Block> r = event.getRegistry();
        for (String n : names()) {
            if (METALS.containsKey(n)) {
                continue;
            }
            Metal m = new Metal(n, ownMetal(n));
            if (!m.own && !com.exiledradio.cavesandcliffsbackport.common.BlockIds.room(r, "raw " + n)) {
                continue;
            }
            METALS.put(n, m);
            if (!m.own) {
                // As vanilla's raw iron block: 5 hard, 6 resistant, a pickaxe; the level is set from its ores.
                m.block = Content.block(r, m.path + "_block",
                        new BlockBasic(Material.ROCK, MapColor.IRON, SoundType.STONE, 5.0F, 6.0F), "pickaxe");
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void registerItems(RegistryEvent.Register<Item> event) {
        if (METALS.isEmpty()) {
            return;
        }
        IForgeRegistry<Item> r = event.getRegistry();
        for (Metal m : METALS.values()) {
            if (m.own) {
                m.raw = "Iron".equals(m.name) ? DeepslateContent.rawIron : "Gold".equals(m.name) ? DeepslateContent.rawGold : CopperContent.rawCopper;
                // The raw iron, gold and copper fix: vanilla's own ores already drop them, so machines need them as ores.
                m.oreNames.add("ore" + m.name);
                aliasOreNames(m);
                continue;
            }
            ItemModdedRawOre raw = new ItemModdedRawOre(m);
            raw.setRegistryName(Content.id(m.path));
            raw.setTranslationKey(CavesAndCliffsBackport.MOD_ID + "." + m.path);
            r.register(raw);
            m.raw = raw;
            ItemModdedRawOre.RawBlockItem bi = new ItemModdedRawOre.RawBlockItem(m.block, m);
            bi.setRegistryName(m.block.getRegistryName());
            r.register(bi);
            register(m, "raw" + m.name, new ItemStack(raw));
            register(m, "blockRaw" + m.name, new ItemStack(bi));
            for (Map.Entry<String, String> e : SAME.entrySet()) {
                if (e.getValue().equals(m.name) && !"Bauxite".equals(e.getKey())) {
                    register(m, "raw" + e.getKey(), new ItemStack(raw));
                    register(m, "blockRaw" + e.getKey(), new ItemStack(bi));
                }
            }
        }
    }

    private static void register(Metal m, String name, ItemStack stack) {
        if (m.registered.add(name + "@" + stack.getItem().getRegistryName())) {
            OreDictionary.registerOre(name, stack);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Activation: from stream O1's confirmed ores

    /**
     * From {@link ModdedOres} each time an ore is confirmed under an ore name, and from post-init and load-complete
     * for all of them: ties the ore to its metal, and gives the raw item that ore name.
     */
    static void oreConfirmed(ModdedOres.Form f, String oreName) {
        if (METALS.isEmpty() || !oreName.startsWith("ore") || oreName.length() <= 3) {
            return;
        }
        Metal m = METALS.get(canonical(oreName.substring(3)));
        if (m == null || m.raw == null) {
            return;
        }
        add(m, f.original.getBlock(), f.meta, f.originalName.getNamespace());
        m.stoneOres.add(f.original);
        if (f.block != null) {
            add(m, f.block, 0, f.originalName.getNamespace());
        }
        // Every ore name of this ore (IE's bauxite is oreAluminum and oreBauxite).
        for (String n : f.oreNames) {
            m.oreNames.add(n);
        }
        m.oreNames.add(oreName);
        aliasOreNames(m);
    }

    private static void add(Metal m, Block b, int meta, String mod) {
        m.oreBlocks.add(b);
        Set<Integer> metas = m.oreMetas.get(b);
        if (metas == null) {
            metas = new HashSet<Integer>();
            m.oreMetas.put(b, metas);
        }
        metas.add(meta);
        m.mods.add(mod);
    }

    /** Gives the raw item its ores' ore names, unless {@code deepslate.rawOreOreNames} says not to. */
    private static void aliasOreNames(Metal m) {
        if (!RawOreNames.allowed()) {
            return;
        }
        for (String n : m.oreNames) {
            if (RawOreNames.allowed(n)) {
                register(m, n, new ItemStack(m.raw));
            }
        }
    }

    /** Post-init and load-complete: which metals are active, their smelting, recipes and harvest levels. */
    static void activate() {
        if (METALS.isEmpty()) {
            return;
        }
        for (ModdedOres.Form f : ModdedOres.forms()) {
            if (f.confirmed) {
                for (String n : new ArrayList<String>(f.oreNames)) {
                    oreConfirmed(f, n);
                }
            }
        }
        FurnaceRecipes furnace = FurnaceRecipes.instance();
        for (Metal m : METALS.values()) {
            if (m.active) {
                continue;
            }
            if (m.own) {
                // Always active: vanilla's (or this mod's copper) ore drops it whatever other mods add.
                ItemStack res = furnace.getSmeltingResult(new ItemStack(m.raw));
                if (!res.isEmpty()) {
                    m.ingot = res.copy();
                    m.ingot.setCount(1);
                    m.experience = furnace.getSmeltingExperience(res);
                    m.active = true;
                }
                continue;
            }
            if (m.oreBlocks.isEmpty()) {
                continue;
            }
            // What the ore smelts into, from its first original that smelts.
            ItemStack ingot = ItemStack.EMPTY;
            for (Block b : m.oreBlocks) {
                if (ModdedOres.isForm(b)) {
                    continue;
                }
                Item i = Item.getItemFromBlock(b);
                for (int meta : m.oreMetas.get(b)) {
                    ItemStack o = new ItemStack(i, 1, i.getHasSubtypes() ? meta : 0);
                    ItemStack res = o.isEmpty() ? ItemStack.EMPTY : furnace.getSmeltingResult(o);
                    if (!res.isEmpty()) {
                        ingot = res.copy();
                        m.experience = furnace.getSmeltingExperience(res);
                        break;
                    }
                }
                if (!ingot.isEmpty()) {
                    break;
                }
            }
            if (ingot.isEmpty() && !m.own) {
                List<ItemStack> ingots = OreDictionary.getOres("ingot" + m.name, false);
                if (!ingots.isEmpty()) {
                    ingot = ingots.get(0).copy();
                    m.experience = 0.7F;
                }
            }
            if (ingot.isEmpty()) {
                CavesAndCliffsBackport.LOGGER.info("Raw ores: {}'s ores smelt into nothing; no raw {}.", m.name, m.name.toLowerCase(Locale.ROOT));
                continue;
            }
            ingot.setCount(1);
            m.ingot = ingot;
            m.active = true;
            if (m.own) {
                continue;
            }
            if (furnace.getSmeltingResult(new ItemStack(m.raw)).isEmpty()) {
                furnace.addSmeltingRecipe(new ItemStack(m.raw), ingot.copy(), m.experience);
            }
            int level = 0;
            for (Block b : m.oreBlocks) {
                for (int meta : m.oreMetas.get(b)) {
                    try {
                        level = Math.max(level, b.getHarvestLevel(b.getStateFromMeta(meta)));
                    } catch (RuntimeException ignored) {
                        // Level 0.
                    }
                }
            }
            m.block.setHarvestLevel("pickaxe", Math.max(level, 0));
            if (!m.recipes) {
                m.recipes = true;
                ItemStack block = new ItemStack(m.block);
                shaped(m.path + "_block", block, "XXX", "XXX", "XXX", 'X', new ItemStack(m.raw));
                shaped(m.path + "_from_block", new ItemStack(m.raw, 9), "X", 'X', block);
            }
        }
    }

    private static void shaped(String name, ItemStack out, Object... recipe) {
        ShapedOreRecipe sr = new ShapedOreRecipe(Content.id(name), out, recipe);
        sr.setRegistryName(Content.id(name));
        ForgeRegistries.RECIPES.register(sr);
    }

    // ---------------------------------------------------------------------------------------------
    // Drops

    /** @return the raw item an active metal's ore drops, or null */
    @Nullable
    public static Metal dropFor(IBlockState st) {
        Block b = st.getBlock();
        for (Metal m : METALS.values()) {
            if (m.active && m.oreBlocks.contains(b) && m.dropsFrom(st)) {
                return m;
            }
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void harvest(BlockEvent.HarvestDropsEvent event) {
        if (METALS.isEmpty() || !ModConfig.deepslate.moddedRawOreDrops || event.isSilkTouching()) {
            return;
        }
        IBlockState variantOf = OreStoneVariants.ore(event.getState());
        IBlockState st = variantOf != null ? variantOf : event.getState();
        Metal m = dropFor(st);
        if (m == null || m.raw == null) {
            return;
        }
        Item ore = Item.getItemFromBlock(st.getBlock());
        if (ore == net.minecraft.init.Items.AIR) {
            return;
        }
        int meta = 0;
        try {
            meta = ore.getHasSubtypes() ? st.getBlock().getMetaFromState(st) : 0;
        } catch (RuntimeException ignored) {
            // Meta 0.
        }
        final int itemMeta = meta;
        // Only the ore itself is replaced, so other drops (a mod's bonus gems) stay.
        Predicate<ItemStack> isOre = s -> s.getItem() == ore && (!ore.getHasSubtypes() || s.getMetadata() == itemMeta);
        int dropped = event.getDrops().stream().filter(isOre).mapToInt(ItemStack::getCount).sum();
        boolean replaced = event.getDrops().removeIf(isOre);
        if (replaced) {
            // Ore Stone Variants' dense ores drop several.
            int count = variantOf != null ? dropped : 1;
            event.getDrops().add(new ItemStack(m.raw, count * fortune(event.getWorld().rand, event.getFortuneLevel())));
        }
    }

    /** 1.17's ore Fortune: how many raw ores one ore drops. */
    static int fortune(java.util.Random rand, int level) {
        return level > 0 ? Math.max(rand.nextInt(level + 2) - 1, 0) + 1 : 1;
    }

    // ---------------------------------------------------------------------------------------------
    // Names

    /** "Raw %s" in the current language, for a metal with no name of its own in the lang files. */
    public static final String FORMAT_KEY = "gui." + CavesAndCliffsBackport.MOD_ID + ".raw_ore";
    public static final String BLOCK_FORMAT_KEY = "gui." + CavesAndCliffsBackport.MOD_ID + ".raw_ore_block";

    @SuppressWarnings("deprecation")
    static String displayName(String key, Metal m, boolean block) {
        String full = key + ".name";
        if (net.minecraft.util.text.translation.I18n.canTranslate(full)) {
            return net.minecraft.util.text.translation.I18n.translateToLocal(full).trim();
        }
        String words = m.name.replaceAll("([a-z0-9])([A-Z])", "$1 $2");
        String fmt = block ? BLOCK_FORMAT_KEY : FORMAT_KEY;
        if (!net.minecraft.util.text.translation.I18n.canTranslate(fmt)) {
            return block ? "Block of Raw " + words : "Raw " + words;
        }
        return net.minecraft.util.text.translation.I18n.translateToLocalFormatted(fmt, words);
    }

    // ---------------------------------------------------------------------------------------------
    // Report

    /** Lines for the modded-ores report. */
    public static List<String> report() {
        List<String> out = new ArrayList<String>();
        for (Metal m : METALS.values()) {
            if (m.active) {
                out.add(m.name + "\t-> " + m.raw.getRegistryName() + "\tsmelts into " + m.ingot.getItem().getRegistryName()
                        + (m.ingot.getHasSubtypes() ? ":" + m.ingot.getMetadata() : "") + "\tores of " + String.join(" ", m.mods)
                        + "\t" + String.join(" ", m.oreNames) + (RawOreNames.allowed() ? "" : "\t(no ore* names: deepslate.rawOreOreNames)"));
            }
        }
        return out;
    }

    /** For tests: whether Loader has a mod. */
    static boolean loaded(String modid) {
        return Loader.isModLoaded(modid);
    }

    /** For {@link RawOreMachines}: the active metals. */
    static List<Metal> active() {
        List<Metal> out = new ArrayList<Metal>();
        for (Metal m : METALS.values()) {
            if (m.active) {
                out.add(m);
            }
        }
        return out;
    }
}
