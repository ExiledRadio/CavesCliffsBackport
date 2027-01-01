package com.exiledradio.cavesandcliffsbackport.deepslate;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.common.ModSounds;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.Nullable;
import java.io.File;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Stream O1: deepslate forms of every other mod's stone ores.
 *
 * <h2>Finding them</h2>
 * Candidates are picked at the last moment block registration allows - this mod's {@code Register<Block>} handler at
 * LOWEST priority, after every mod's own - by registry name (an "ore" word in it, or in the state's properties:
 * Galacticraft's ores are {@code basic_block_core} with {@code ore_tin_gc}) and by state (rock, a full opaque
 * cube, breakable, no tile entity), one per metadata. Nether and End ores (by name) and this family's own ores are left
 * out, as are those in {@code deepslate.moddedOresExclude}. Every candidate gets a block and an item, since registration
 * can't wait; it becomes a <em>confirmed</em> ore once the ore dictionary lists it under an {@code ore*} name. An
 * unconfirmed candidate is never generated, has no creative tab and so is not in JEI either.
 *
 * <p>{@code deepslate.moddedOresInclude} names ores whose mods give them no {@code ore*} name (Super Ores, Scaling
 * Health's crystal ore): they skip the name test and are confirmed without the ore dictionary, here and for stream O2's
 * ore heights ({@link #includedOre}). The state test, the exclude list and the Nether and End tests still apply.
 *
 * <h2>What the form is</h2>
 * {@link BlockModdedDeepslateOre}: 1.18's deepslate ore rules (hardness 1.5 times the stone ore's, at least 4.5; same
 * harvest tool and level, drops, experience and Fortune; deepslate's sound), plus the original's ore dictionary names
 * and smelting. Its texture is made on the client ({@code deepslate.client.ModdedOreTextures}).
 *
 * <h2>Where it is placed</h2>
 * {@link DeepslateLayer} (Default worlds) swaps a confirmed ore in the deepslate layer for its form. Caves &amp; Cliffs
 * worlds ask {@link #deepslateForm(IBlockState)} where they place a modded ore in deepslate.
 *
 * <p>The list goes to the log and to {@code config/cavesandcliffsbackport-modded-ores.txt}.
 */
@Mod.EventBusSubscriber(modid = CavesAndCliffsBackport.MOD_ID)
public final class ModdedOres {

    /** Registry paths of the forms start with this: {@code deepslate/<modid>/<name>[_<meta>]}. */
    public static final String PREFIX = "deepslate/";

    /** "Deepslate %s" in the current language; the original's name goes in. */
    public static final String FORMAT_KEY = "gui." + CavesAndCliffsBackport.MOD_ID + ".deepslate_ore";
    /** "true" in languages that put the original's name after a word of their own in lower case (Dutch, Polish, ...). */
    public static final String LOWERCASE_KEY = FORMAT_KEY + ".lowercase";

    /** An "ore" word in a registry path: ore, ores, ore_copper, copper_ore, oreCopper (lowered), copperore. */
    private static final Pattern ORE_WORD = Pattern.compile("(^|[_./-])ores?($|[_./-])|^ore[a-z]|[a-z]ores?$");
    /**
     * Words ending in "ore" that are not ores, each a whole word: at the start of the name or after {@code _ . / -}
     * (reactor_core, spore_blossom), never the end of a longer one (crystalore, synctumore, zincore are ores).
     */
    private static final Pattern NOT_ORE = Pattern.compile("(^|[_./-])(core|store|spore|shore|score|more|chore|snore|swore|bore|"
            + "lore|fore|adore|ignore|explore|restore|sycamore|hardcore|folklore|semaphore|sophomore)s?($|[_./-])");
    /** Blocks of other planets, whose ores lie in the planet's own stone: Galacticraft's {@code basic_block_moon}. */
    private static final Pattern PLANET = Pattern.compile("(^|_)(moon|mars|venus|asteroids?)($|_)");
    /**
     * Ores that lie in a rock of their own, which their block shows (HBM's Nuclear Tech: graphite schist's
     * {@code ore_gneiss_iron}, its volcanic basalt and the sellafite of a crater): never in deepslate.
     */
    private static final Pattern OWN_ROCK = Pattern.compile("(^|_)(gneiss|schist|basalt|sellafield)($|_)");
    /** Nether and End ores, by registry path or ore dictionary name. */
    private static final Pattern NETHER_END = Pattern.compile("nether|hell|(^|[_./-])end($|[_./-])|endstone|end_stone|theend|"
            + "(^|[_./-])ender_?ore|^oreend|^oreender");

    /**
     * Nether and End ores by ore dictionary name or translation key, where words run together (oreClathrateEnder,
     * oreNetherCopper): their hosts, and glowstone, which only the Nether has.
     */
    private static final Pattern NETHER_END_NAME = Pattern.compile("nether|hell|ender|endstone|end_stone|glowstone|soulsand|soul_sand");

    /** End ores whose names don't say so (name:meta): Biomes O' Plenty's amethyst and Quark's biotite, in end stone. */
    private static final Set<String> KNOWN_END = new HashSet<String>(java.util.Arrays.asList(
            "biomesoplenty:gem_ore:0", "quark:biotite_ore:0", "synctum:obsidiansynctumore:0"));

    /** A candidate: one metadata of another mod's stone ore, and its deepslate form. */
    public static final class Form {
        public final ResourceLocation originalName;
        public final int meta;
        public final IBlockState original;
        public final float originalHardness;
        BlockModdedDeepslateOre block;
        ItemModdedDeepslateOre item;
        /** Listed under an ore* name in the ore dictionary. */
        volatile boolean confirmed;
        /** Listed under a Nether or End ore name: never confirmed. */
        boolean netherOrEnd;
        /** Mined with something other than a pickaxe: a sand or gravel host (oil sand), which deepslate is not. */
        boolean notStone;
        final Set<String> oreNames = new TreeSet<String>();
        private final Set<String> registeredNames = new HashSet<String>();
        boolean smelting;
        /** Listed in deepslate.moddedOresInclude: confirmed without an ore dictionary name. */
        boolean included;
        /**
         * A deepslate ore of the same metal that another mod or the pack already has (RLCraft Dregora's
         * contenttweaker:deepslate_lead_ore): placed in our form's stead, so the pack's own recipes and quests find it.
         */
        @Nullable
        volatile IBlockState existing;

        Form(ResourceLocation originalName, int meta, IBlockState original, float originalHardness) {
            this.originalName = originalName;
            this.meta = meta;
            this.original = original;
            this.originalHardness = originalHardness;
        }

        public BlockModdedDeepslateOre block() {
            return this.block;
        }

        public ItemModdedDeepslateOre item() {
            return this.item;
        }

        /** What deepslate gets: the existing deepslate ore of this metal if there is one, else our form. */
        public IBlockState placed() {
            IBlockState e = this.existing;
            return e != null ? e : this.block.getDefaultState();
        }

        public boolean confirmed() {
            return this.confirmed;
        }

        public boolean included() {
            return this.included;
        }

        public Set<String> oreNames() {
            return Collections.unmodifiableSet(this.oreNames);
        }

        Item originalItem() {
            return Item.getItemFromBlock(this.original.getBlock());
        }

        /** The original's item metadata: the block's metadata when the item has subtypes. */
        int originalItemMeta() {
            Item i = originalItem();
            return i.getHasSubtypes() ? this.meta : 0;
        }

        /** @return the original ore as an item, or empty if it has none */
        public ItemStack originalStack() {
            Item i = originalItem();
            return i == Items.AIR ? ItemStack.EMPTY : new ItemStack(i, 1, originalItemMeta());
        }

        /** A drop that is the original ore itself becomes this form, as a deepslate ore drops itself. */
        ItemStack swapSelf(ItemStack s) {
            Item i = originalItem();
            if (!s.isEmpty() && i != Items.AIR && s.getItem() == i && (!i.getHasSubtypes() || s.getMetadata() == originalItemMeta())) {
                return new ItemStack(this.item, s.getCount());
            }
            return s;
        }

        /** "Deepslate " + the original's name, in the current language (on a server, English). */
        @SuppressWarnings("deprecation")
        String displayName() {
            ItemStack o = originalStack();
            String name;
            try {
                name = o.isEmpty() ? this.original.getBlock().getLocalizedName() : o.getDisplayName();
            } catch (RuntimeException e) {
                name = this.originalName.getPath();
            }
            if (net.minecraft.util.text.translation.I18n.canTranslate(LOWERCASE_KEY)
                    && "true".equals(net.minecraft.util.text.translation.I18n.translateToLocal(LOWERCASE_KEY).trim())
                    && !name.isEmpty()) {
                int first = name.codePointAt(0);
                name = new String(Character.toChars(Character.toLowerCase(first))) + name.substring(Character.charCount(first));
            }
            if (!net.minecraft.util.text.translation.I18n.canTranslate(FORMAT_KEY)) {
                return "Deepslate " + name;
            }
            return net.minecraft.util.text.translation.I18n.translateToLocalFormatted(FORMAT_KEY, name);
        }

        @Override
        public String toString() {
            return this.originalName + (this.meta != 0 ? ":" + this.meta : "");
        }
    }

    private static final List<Form> FORMS = new ArrayList<Form>();
    private static final Map<Block, List<Form>> BY_BLOCK = new IdentityHashMap<Block, List<Form>>();
    private static final Map<IBlockState, Form> BY_STATE = new HashMap<IBlockState, Form>();
    private static final Map<Block, Form> BY_FORM = new IdentityHashMap<Block, Form>();
    /** Left out, with why, for the report. */
    private static final Map<String, String> LEFT_OUT = new java.util.TreeMap<String, String>();

    private ModdedOres() {
    }

    public static boolean enabled() {
        return DeepslateContent.oresEnabled() && ModConfig.deepslate.moddedOres;
    }

    /** @return every candidate, confirmed or not, in registration order */
    public static List<Form> forms() {
        return Collections.unmodifiableList(FORMS);
    }

    /** @return the form a block is, or null if it is not one */
    @Nullable
    public static Form form(Block block) {
        return BY_FORM.get(block);
    }

    public static boolean isForm(Block block) {
        return BY_FORM.containsKey(block);
    }

    /**
     * The lookup for whatever places ores: the deepslate form of a stone ore state.
     *
     * @return the deepslate form's state, or null when the state is not another mod's confirmed stone ore (or the
     *         setting is off)
     */
    @Nullable
    public static IBlockState deepslateForm(IBlockState stoneOre) {
        Form f = BY_STATE.get(stoneOre);
        return f != null && f.confirmed ? f.placed() : null;
    }

    /** Adds every confirmed ore's states to {@link DeepslateLayer}'s swaps. */
    static void addSwaps(Map<IBlockState, IBlockState> swaps) {
        for (Map.Entry<IBlockState, Form> e : BY_STATE.entrySet()) {
            if (e.getValue().confirmed && !swaps.containsKey(e.getKey())) {
                swaps.put(e.getKey(), e.getValue().placed());
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Finding candidates

    static boolean familyNamespace(String ns) {
        return "minecraft".equals(ns) || CavesAndCliffsBackport.MOD_ID.equals(ns) || ns.endsWith("backport")
                || ns.startsWith("backportcore");
    }

    public static boolean oreName(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        return ORE_WORD.matcher(p).find() && !NOT_ORE.matcher(p).find();
    }

    /** An ore told by its state's property values, in a block that holds other things too. */
    private static boolean oreByState(ResourceLocation block, IBlockState state) {
        if (PLANET.matcher(block.getPath()).find()) {
            return false;
        }
        for (Comparable<?> value : state.getProperties().values()) {
            if (value instanceof net.minecraft.util.IStringSerializable && oreName(((net.minecraft.util.IStringSerializable) value).getName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean anyOreByState(ResourceLocation name, Block block) {
        for (IBlockState state : block.getBlockState().getValidStates()) {
            if (oreByState(name, state)) {
                return true;
            }
        }
        return false;
    }

    static boolean netherOrEnd(String name) {
        return NETHER_END.matcher(name.toLowerCase(Locale.ROOT)).find();
    }

    /**
     * A Nether or End ore told by what registration already knows: the block's translation key, and the state's
     * property values (Thermal Foundation's ore_fluid has type=glowstone and type=ender in one block with its
     * Overworld ores).
     */
    private static boolean netherOrEndByState(Block b, IBlockState st) {
        try {
            if (NETHER_END_NAME.matcher(b.getTranslationKey().toLowerCase(Locale.ROOT)).find()) {
                return true;
            }
            for (Comparable<?> v : st.getProperties().values()) {
                String s = v.toString().toLowerCase(Locale.ROOT);
                if (NETHER_END_NAME.matcher(s).find() || NETHER_END.matcher(s).find()) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
            // Told later, by the ore dictionary.
        }
        return false;
    }

    /** The registry name or its namespace is in the list (modid:name, modid:name:meta or modid:*). */
    private static boolean listed(Set<String> list, ResourceLocation name, int meta) {
        return list.contains(name.getNamespace() + ":*") || list.contains(name.toString())
                || list.contains(name + ":" + meta);
    }

    /** The list names the block itself, with or without a metadata (modid:* does not count). */
    private static boolean namedAnyMeta(Set<String> list, ResourceLocation name) {
        if (list.contains(name.toString())) {
            return true;
        }
        String prefix = name + ":";
        for (String s : list) {
            if (s.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /** As {@link #listed}, for some metadata of the block. */
    private static boolean listedAnyMeta(Set<String> list, ResourceLocation name) {
        if (list.isEmpty()) {
            return false;
        }
        if (list.contains(name.getNamespace() + ":*") || list.contains(name.toString())) {
            return true;
        }
        String prefix = name + ":";
        for (String s : list) {
            if (s.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // The include list (deepslate.moddedOresInclude): ores by name, for both streams

    private static final Pattern INCLUDE_ENTRY = Pattern.compile("[a-z0-9_.-]+:(\\*|[a-z0-9_./-]+(:[0-9]{1,2})?)");
    @Nullable
    private static Set<String> include;
    private static final Set<String> WARNED = new HashSet<String>();

    /** {@code deepslate.moddedOresInclude}, lowered, read once: a change needs a restart. */
    private static synchronized Set<String> include() {
        if (include == null) {
            Set<String> s = new LinkedHashSet<String>();
            for (String e : ModConfig.deepslate.moddedOresInclude) {
                String t = e == null ? "" : e.trim().toLowerCase(Locale.ROOT);
                if (t.isEmpty()) {
                    continue;
                }
                if (!INCLUDE_ENTRY.matcher(t).matches()) {
                    CavesAndCliffsBackport.LOGGER.warn("deepslate.moddedOresInclude: \"{}\" is not modid:name, modid:name:meta or "
                            + "modid:*; ignored.", e);
                    continue;
                }
                s.add(t);
            }
            include = s;
        }
        return include;
    }

    /** Whether {@code deepslate.moddedOresInclude} lists this block and metadata (by name, name:meta or modid:*). */
    public static boolean included(ResourceLocation name, int meta) {
        Set<String> in = include();
        return !in.isEmpty() && listed(in, name, meta);
    }

    /** A full opaque cube of rock with no tile entity that can be broken: what an ore in stone is. */
    private static boolean rockCube(Block b, IBlockState st, float hardness) {
        try {
            return st.getBlock() == b && st.getMaterial() == Material.ROCK && st.isOpaqueCube() && st.isFullCube()
                    && !b.hasTileEntity(st) && hardness >= 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Why a block is a Nether or End ore, by what registration knows, or null. */
    @Nullable
    private static String netherOrEndReason(ResourceLocation name, Block b, @Nullable IBlockState st, int meta) {
        if (netherOrEnd(name.getPath())) {
            return "Nether or End ore";
        }
        if (name.getNamespace().contains("nether")) {
            return "Nether or End ore (a Nether mod's)";
        }
        if (st != null && (KNOWN_END.contains(name + ":" + meta) || netherOrEndByState(b, st))) {
            return "Nether or End ore";
        }
        return null;
    }

    /** An included block left out: warned once, and listed in the report. */
    private static void includedLeftOut(String what, String reason) {
        synchronized (LEFT_OUT) {
            LEFT_OUT.put(what, reason + "; listed in deepslate.moddedOresInclude, which takes only Overworld ores in stone");
        }
        synchronized (WARNED) {
            if (!WARNED.add(what)) {
                return;
            }
        }
        CavesAndCliffsBackport.LOGGER.warn("deepslate.moddedOresInclude lists {}, left out: {}.", what, reason);
    }

    /**
     * Stream O2's lookup ({@link com.exiledradio.cavesandcliffsbackport.ores.ModdedOres}): a state the include list
     * makes an overworld ore. As for a deepslate form, it must be a full block of rock and no Nether or End ore.
     */
    public static boolean includedOre(Block b, IBlockState st) {
        ResourceLocation name = b.getRegistryName();
        if (name == null || familyNamespace(name.getNamespace()) || include().isEmpty()) {
            return false;
        }
        int meta;
        try {
            meta = b.getMetaFromState(st);
        } catch (RuntimeException e) {
            return false;
        }
        if (!included(name, meta) || !rockCube(b, st, field(b, "blockHardness", "field_149782_v"))) {
            return false;
        }
        String why = netherOrEndReason(name, b, st, meta);
        if (why != null) {
            if (namedAnyMeta(include(), name) || oreName(name.getPath())) {
                includedLeftOut(name + (meta != 0 ? ":" + meta : ""), why);
            }
            return false;
        }
        return true;
    }

    private static float field(Block b, String mcp, String srg) {
        try {
            return ReflectionHelper.findField(Block.class, mcp, srg).getFloat(b);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return Float.NaN;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        if (!enabled()) {
            return;
        }
        IForgeRegistry<Block> r = event.getRegistry();
        Set<String> exclude = new HashSet<String>();
        for (String s : ModConfig.deepslate.moddedOresExclude) {
            exclude.add(s.trim().toLowerCase(Locale.ROOT));
        }
        Set<String> include = include();
        SoundType sound = ModSounds.type("block.deepslate");
        for (Block b : new ArrayList<Block>(r.getValuesCollection())) {
            ResourceLocation name = b.getRegistryName();
            if (name == null || familyNamespace(name.getNamespace())) {
                continue;
            }
            // An included block skips the name filter.
            boolean anyIncluded = listedAnyMeta(include, name);
            boolean byName = oreName(name.getPath());
            if (!byName && !anyIncluded && !anyOreByState(name, b)) {
                continue;
            }
            // Named outright (not only through modid:*): what is left out of it is reported, as an ore-named block's is.
            boolean named = anyIncluded && namedAnyMeta(include, name);
            String why = netherOrEndReason(name, b, null, 0);
            if (why != null) {
                if (named || anyIncluded && byName) {
                    includedLeftOut(name.toString(), why);
                } else if (byName) {
                    LEFT_OUT.put(name.toString(), why);
                }
                continue;
            }
            if (name.getPath().toLowerCase(Locale.ROOT).contains("deepslate")) {
                LEFT_OUT.put(name.toString(), "already a deepslate ore");
                continue;
            }
            Set<Integer> metas = new TreeSet<Integer>();
            for (IBlockState s : b.getBlockState().getValidStates()) {
                try {
                    metas.add(b.getMetaFromState(s));
                } catch (RuntimeException ignored) {
                    // A state the block can't save: never generated as an ore either.
                }
            }
            float hardness = field(b, "blockHardness", "field_149782_v");
            float resistance = field(b, "blockResistance", "field_149781_w");
            for (int meta : metas) {
                boolean inc = anyIncluded && listed(include, name, meta);
                String what = name + (meta != 0 ? ":" + meta : "");
                IBlockState st;
                try {
                    st = b.getStateFromMeta(meta);
                } catch (RuntimeException e) {
                    continue;
                }
                if (!byName && !inc && !oreByState(name, st)) {
                    continue;
                }
                if (!rockCube(b, st, hardness)) {
                    // Only an ore named outright is reported: modid:* takes the mod's rock blocks and nothing else.
                    if (named && (include.contains(name.toString()) || include.contains(name + ":" + meta))) {
                        LEFT_OUT.put(what, "listed in deepslate.moddedOresInclude, but not a full block of rock without a tile entity");
                    }
                    continue;
                }
                if (listed(exclude, name, meta)) {
                    LEFT_OUT.put(what, "excluded by deepslate.moddedOresExclude");
                    continue;
                }
                why = netherOrEndReason(name, b, st, meta);
                if (why != null) {
                    if (inc) {
                        includedLeftOut(what, why);
                    } else {
                        LEFT_OUT.put(what, why);
                    }
                    continue;
                }
                if (!com.exiledradio.cavesandcliffsbackport.common.BlockIds.room(r, "the deepslate form of " + what)) {
                    LEFT_OUT.put(what, "no block ids left (install JustEnoughIDs or RoughlyEnoughIDs)");
                    continue;
                }
                Form f = new Form(name, meta, st, hardness);
                if (inc) {
                    // Confirmed without an ore dictionary name; a Nether or End one, or a shovel's, still drops out.
                    f.included = true;
                    f.confirmed = true;
                }
                // 1.18: deepslate ores are 4.5 against stone ores' 3, so 1.5 times; never below 4.5. Blast resistance stays.
                float ours = Math.max(4.5F, hardness * 1.5F);
                float res = resistance >= 0 ? resistance / 3.0F : 3.0F;
                BlockModdedDeepslateOre block = new BlockModdedDeepslateOre(f, sound, ours, res);
                f.block = block;
                String path = PREFIX + name.getNamespace() + "/" + name.getPath() + (meta != 0 ? "_" + meta : "");
                block.setRegistryName(new ResourceLocation(CavesAndCliffsBackport.MOD_ID, path));
                block.setTranslationKey(CavesAndCliffsBackport.MOD_ID + ".deepslate_ore");
                r.register(block);
                FORMS.add(f);
                BY_FORM.put(block, f);
                List<Form> list = BY_BLOCK.get(b);
                if (list == null) {
                    list = new ArrayList<Form>();
                    BY_BLOCK.put(b, list);
                }
                list.add(f);
                for (IBlockState s : b.getBlockState().getValidStates()) {
                    try {
                        if (b.getMetaFromState(s) == meta) {
                            BY_STATE.put(s, f);
                        }
                    } catch (RuntimeException ignored) {
                        // As above.
                    }
                }
            }
        }
        for (String e : include) {
            String[] p = e.split(":");
            boolean found = "*".equals(p[1]) ? Loader.isModLoaded(p[0]) : r.containsKey(new ResourceLocation(p[0], p[1]));
            if (!found) {
                LEFT_OUT.put(e, "listed in deepslate.moddedOresInclude, but no such " + ("*".equals(p[1]) ? "mod" : "block"));
                CavesAndCliffsBackport.LOGGER.warn("deepslate.moddedOresInclude lists {}: no such {}.", e, "*".equals(p[1]) ? "mod" : "block");
            }
        }
        CavesAndCliffsBackport.LOGGER.info("Modded ores: {} candidates for deepslate forms.", FORMS.size());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void registerItems(RegistryEvent.Register<Item> event) {
        if (FORMS.isEmpty()) {
            return;
        }
        IForgeRegistry<Item> r = event.getRegistry();
        for (Form f : FORMS) {
            f.item = new ItemModdedDeepslateOre(f.block);
            f.item.setRegistryName(f.block.getRegistryName());
            r.register(f.item);
        }
        sweepOreDictionary();
    }

    // ---------------------------------------------------------------------------------------------
    // Confirming them, ore dictionary and smelting

    @SubscribeEvent
    public static void oreRegistered(OreDictionary.OreRegisterEvent event) {
        if (!FORMS.isEmpty()) {
            consider(event.getName(), event.getOre());
        }
    }

    private static void sweepOreDictionary() {
        for (String name : OreDictionary.getOreNames()) {
            if (name.startsWith("ore")) {
                for (ItemStack s : new ArrayList<ItemStack>(OreDictionary.getOres(name, false))) {
                    consider(name, s);
                }
            }
        }
    }

    private static void consider(String name, ItemStack stack) {
        if (!name.startsWith("ore") || stack.isEmpty() || !(stack.getItem() instanceof ItemBlock)) {
            return;
        }
        List<Form> forms = BY_BLOCK.get(((ItemBlock) stack.getItem()).getBlock());
        if (forms == null) {
            return;
        }
        boolean wild = stack.getMetadata() == OreDictionary.WILDCARD_VALUE;
        int meta = wild ? -1 : stack.getItem().getMetadata(stack.getMetadata());
        boolean netherEnd = netherOrEnd(name) || NETHER_END_NAME.matcher(name.toLowerCase(Locale.ROOT)).find();
        for (Form f : forms) {
            if (!wild && f.meta != meta) {
                continue;
            }
            if (netherEnd || netherOrEndKey(f)) {
                f.netherOrEnd = true;
                f.confirmed = false;
                continue;
            }
            if (f.netherOrEnd) {
                continue;
            }
            if (!stoneHost(f)) {
                f.notStone = true;
                f.confirmed = false;
                continue;
            }
            if (ownRock(f) && !f.included) {
                // Its form stays registered (worlds hold it), hidden and never placed; the ore still drops raw ore.
                ModdedRawOres.oreConfirmed(f, name);
                continue;
            }
            f.confirmed = true;
            f.oreNames.add(name);
            if (f.item != null && f.registeredNames.add(name)) {
                OreDictionary.registerOre(name, new ItemStack(f.item));
            }
            ModdedRawOres.oreConfirmed(f, name);
        }
    }

    private static boolean ownRock(Form f) {
        return OWN_ROCK.matcher(f.originalName.getPath().toLowerCase(Locale.ROOT)).find();
    }

    /** The original is mined with a pickaxe (or with no tool at all), as an ore in stone is. */
    private static boolean stoneHost(Form f) {
        try {
            String tool = f.original.getBlock().getHarvestTool(f.original);
            return tool == null || "pickaxe".equals(tool);
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static boolean netherOrEndKey(Form f) {
        try {
            ItemStack o = f.originalStack();
            String key = o.isEmpty() ? f.original.getBlock().getTranslationKey() : o.getTranslationKey();
            return NETHER_END_NAME.matcher(key.toLowerCase(Locale.ROOT)).find();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** From post-init and load-complete: every late ore dictionary name, and the smelting results. */
    public static void postInit() {
        if (FORMS.isEmpty()) {
            return;
        }
        sweepOreDictionary();
        findExisting();
        // A harvest tool set in init or later.
        for (Form f : FORMS) {
            if (f.confirmed && !stoneHost(f)) {
                f.notStone = true;
                f.confirmed = false;
            }
            // An included ore has no ore dictionary name to be told by: its item's translation key (Ender ... Ore).
            if (f.included && f.confirmed && netherOrEndKey(f)) {
                f.netherOrEnd = true;
                f.confirmed = false;
            }
            if (f.included && !f.confirmed) {
                includedLeftOut(f.toString(), f.netherOrEnd ? "Nether or End ore" : f.notStone
                        ? "not mined with a pickaxe (a sand or gravel ore)" : "not an ore");
            }
        }
        FurnaceRecipes furnace = FurnaceRecipes.instance();
        for (Form f : FORMS) {
            if (f.smelting || !f.confirmed) {
                continue;
            }
            ItemStack o = f.originalStack();
            ItemStack result = o.isEmpty() ? ItemStack.EMPTY : furnace.getSmeltingResult(o);
            if (!result.isEmpty() && furnace.getSmeltingResult(new ItemStack(f.item)).isEmpty()) {
                furnace.addSmeltingRecipe(new ItemStack(f.item), result.copy(), furnace.getSmeltingExperience(result));
                f.smelting = true;
            }
        }
        ModdedRawOres.activate();
        RawOreMachines.run();
    }

    /**
     * A confirmed form whose metal already has a deepslate ore in another mod or the pack (left out above as "already a
     * deepslate ore") places that one instead: deepslate_lead_ore, lead_deepslate_ore or deepslate_ore_lead, by the
     * metal of the form's ore* name. The first block in registry order wins.
     */
    private static void findExisting() {
        if (!ModConfig.deepslate.moddedOresUseExisting) {
            return;
        }
        Map<String, Block> byPath = new HashMap<String, Block>();
        for (Block b : net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS.getValuesCollection()) {
            ResourceLocation n = b.getRegistryName();
            if (n == null || familyNamespace(n.getNamespace()) || b instanceof BlockModdedDeepslateOre) {
                continue;
            }
            String path = n.getPath().toLowerCase(Locale.ROOT);
            if (path.contains("deepslate") && !byPath.containsKey(path)) {
                byPath.put(path, b);
            }
        }
        if (byPath.isEmpty()) {
            return;
        }
        for (Form f : FORMS) {
            if (!f.confirmed || f.existing != null) {
                continue;
            }
            for (String ore : f.oreNames) {
                if (ore.length() <= 3) {
                    continue;
                }
                String metal = ore.substring(3).replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
                Block b = null;
                for (String path : new String[] {"deepslate_" + metal + "_ore", metal + "_deepslate_ore", "deepslate_ore_" + metal}) {
                    b = byPath.get(path);
                    if (b != null) {
                        break;
                    }
                }
                if (b != null) {
                    f.existing = b.getDefaultState();
                    break;
                }
            }
        }
    }

    /** From load-complete: the last ore dictionary names and smelting, then the list for the log and the report. */
    public static void loadComplete() {
        if (!enabled()) {
            return;
        }
        postInit();
        PackDeepslateOreDrops.find();
        List<String> ores = new ArrayList<String>();
        for (Form f : FORMS) {
            if (f.confirmed) {
                ores.add(f.toString());
            }
        }
        CavesAndCliffsBackport.LOGGER.info("Modded ores with deepslate forms ({}): {}", ores.size(), ores);
        if (ModdedRawOres.enabled()) {
            RawOreMachines.loadComplete();
            CavesAndCliffsBackport.LOGGER.info("Raw ores for other mods' ores: {}", ModdedRawOres.report());
        }
        try {
            writeReport(new File(Loader.instance().getConfigDir(), CavesAndCliffsBackport.MOD_ID + "-modded-ores.txt"));
        } catch (Exception e) {
            CavesAndCliffsBackport.LOGGER.warn("Could not write the modded ore report.", e);
        }
    }

    private static void writeReport(File file) throws Exception {
        PrintWriter out = new PrintWriter(new OutputStreamWriter(new java.io.FileOutputStream(file), StandardCharsets.UTF_8));
        try {
            out.println("# Caves & Cliffs Backport: other mods' ores and their deepslate forms.");
            out.println("# Written at every game start. Leave an ore out with deepslate.moddedOresExclude (modid:name, modid:name:meta or modid:*).");
            out.println("# Add an ore its mod gives no ore* ore dictionary name with deepslate.moddedOresInclude (the same forms); it is marked \"included by config\".");
            out.println("#");
            out.println("# Deepslate forms (generated in deepslate):");
            for (Form f : FORMS) {
                if (f.confirmed) {
                    out.println(f + "\t-> " + (f.existing != null ? f.existing.getBlock().getRegistryName() + " (its own, placed in deepslate)"
                            : f.block.getRegistryName()) + "\thardness " + f.block.getBlockHardness(f.block.getDefaultState(), null, null)
                            + "\t" + String.join(" ", f.oreNames) + (f.smelting ? "\tsmelts" : "") + (f.included ? "\tincluded by config" : ""));
                }
            }
            out.println();
            out.println("# Candidates that are not ores (no ore* ore dictionary name, a Nether or End one, or not mined with a pickaxe): never generated, hidden.");
            for (Form f : FORMS) {
                if (!f.confirmed) {
                    out.println(f + "\t-> " + f.block.getRegistryName() + (f.netherOrEnd ? "\tNether or End ore"
                            : f.notStone ? "\tnot mined with a pickaxe (a sand or gravel ore)"
                            : ownRock(f) ? "\tlies in a rock of its own" : "\tnot in the ore dictionary"));
                }
            }
            if (ModdedRawOres.enabled()) {
                out.println();
                out.println("# Raw ores (deepslate.moddedRawOres): metal -> raw item, what it smelts into, the mods whose ores drop it, its ore names.");
                for (String line : ModdedRawOres.report()) {
                    out.println(line);
                }
                for (String line : RawOreMachines.report()) {
                    out.println(line);
                }
            }
            out.println();
            out.println("# Left out:");
            synchronized (LEFT_OUT) {
                for (Map.Entry<String, String> e : LEFT_OUT.entrySet()) {
                    out.println(e.getKey() + "\t" + e.getValue());
                }
            }
        } finally {
            out.close();
        }
    }

    /** Every original ore block that has at least one form, for the client. */
    public static Set<Block> originals() {
        return new LinkedHashSet<Block>(BY_BLOCK.keySet());
    }

    /** For tests: the reason an ore was left out, or null. */
    @Nullable
    public static String leftOut(String name) {
        return LEFT_OUT.get(name);
    }
}
