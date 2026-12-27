package com.exiledradio.cavesandcliffsbackport.deepslate;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.copper.CopperContent;

import com.google.common.collect.ForwardingMap;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Other mods' ore-processing machines get raw ore recipes of their own ({@code deepslate.rawOreMachineYield}).
 *
 * <p>Each recipe is the machine's own recipe for the metal's ore, with the raw ore in and the output scaled: three
 * thirds (REDUCED, current Mekanism's raw ore numbers) or the same (FULL). Where a machine has chance outputs, the
 * fraction is a chance (1 raw ore: 1 dust and 33% another); where it has none, the input is a stack (3 raw ores: 4
 * dust), with a 1-raw-ore recipe after it for the odd one. Each recipe goes where the machine finds it before the ore
 * recipe, which with the ore dictionary names ({@link RawOreNames}) would match the raw ore too.
 *
 * <p>Covered: Thermal Expansion's Pulverizer, Mekanism's Enrichment, Purification, Chemical Injection and Chemical
 * Dissolution chambers, Immersive Engineering's Crusher and Arc Furnace, NuclearCraft's Manufactory and Melter, Tech
 * Reborn's Grinder and Industrial Grinder, Ender IO's SAG Mill, and Tinkers' Construct's smeltery (always the ore's own
 * amount, as in today's Tinkers' Construct; needed where the ore names are off, as with Mekanism). Any other machine sees the raw ore through its ore
 * dictionary names and gives the full amount (or nothing, with the names off). Everything is by reflection: none of
 * these mods is needed to build or run.
 */
public final class RawOreMachines {

    /** Machine -> what it got, for the report. */
    private static final Map<String, String> REPORT = new LinkedHashMap<String, String>();
    /** machine/metal pairs done, so a second pass (load-complete) adds nothing twice. */
    private static final Set<String> DONE = new LinkedHashSet<String>();
    private static boolean registered;

    private RawOreMachines() {
    }

    static boolean reduced() {
        return ModConfig.deepslate.rawOreMachineYield == ModConfig.RawOreYield.REDUCED;
    }

    /** REDUCED: two thirds, current Mekanism's raw ore numbers at every tier (3 raw ores -> 4 dust, 1 -> 2 clumps, 3 -> 8 shards, 3 -> 2000 mB). */
    public static double factor() {
        return reduced() ? 2.0 / 3.0 : 1.0;
    }

    /**
     * The smallest input stack (1, 2 or 4) whose output, scaled, is a whole number: 1 for FULL; 2 for an ore that
     * gives 2 (3 raw ores, 4 dust), as Mekanism's.
     */
    public static int batch(int count) {
        if (!reduced()) {
            return 1;
        }
        for (int n = 1; n <= 3; n++) {
            if (n * count * 2 % 3 == 0) {
                return n;
            }
        }
        return 3;
    }

    public static int scaled(int count, int n) {
        return reduced() ? n * count * 2 / 3 : n * count;
    }

    /** From post-init and load-complete. */
    static void run() {
        if (!ModdedRawOres.enabled()) {
            return;
        }
        if (!registered) {
            registered = true;
            MinecraftForge.EVENT_BUS.register(new RawOreMachines());
        }
        OreLists.rawLast();
        List<ModdedRawOres.Metal> metals = ModdedRawOres.active();
        boolean aliases = RawOreNames.allowed();
        machine("thermalexpansion", "Thermal Expansion Pulverizer", () -> Thermal.pulverizer(metals, aliases));
        machine("thermalfoundation", "Thermal Foundation Forge Lexicon", () -> Thermal.lexicon(metals, aliases));
        machine("mekanism", "Mekanism chambers", () -> Mek.run(metals, aliases));
        machine("immersiveengineering", "Immersive Engineering Crusher and Arc Furnace", () -> IE.run(metals));
        machine("nuclearcraft", "NuclearCraft Manufactory and Melter", () -> NC.run(metals));
        machine("techreborn", "Tech Reborn Grinder", () -> TR.grinderReport(metals));
        machine("techreborn", "Tech Reborn Industrial Grinder", () -> TR.industrialReport(metals));
        machine("enderio", "Ender IO SAG Mill", () -> EIO.run(metals));
        machine("tconstruct", "Tinkers' Construct smeltery", () -> TiC.run(metals));
    }

    static void loadComplete() {
        run();
    }

    private interface Job {
        String run() throws Exception;
    }

    private static void machine(String mod, String name, Job job) {
        if (!Loader.isModLoaded(mod)) {
            return;
        }
        try {
            String what = job.run();
            if (what != null && !what.isEmpty()) {
                String before = REPORT.get(name);
                REPORT.put(name, before == null ? what : before + "; " + what);
            }
        } catch (Throwable t) {
            REPORT.put(name, "failed (" + t + "): its raw ore recipes are the ore's, at full yield, through the ore names");
            CavesAndCliffsBackport.LOGGER.warn("Raw ores: could not add {} recipes; that machine gives raw ores the ore's yield.", name, t);
        }
    }

    public static List<String> report() {
        List<String> out = new ArrayList<String>();
        out.add("# Machines with raw ore recipes of their own (deepslate.rawOreMachineYield = " + ModConfig.deepslate.rawOreMachineYield + "):");
        for (Map.Entry<String, String> e : REPORT.entrySet()) {
            out.add(e.getKey() + "\t" + e.getValue());
        }
        out.add("# Other machines take raw ores " + (RawOreNames.allowed() ? "through their ore names, at the ore's full yield."
                : "only if they take raw<Name>: the ore names are off (deepslate.rawOreOreNames: " + RawOreNames.why() + ")."));
        return out;
    }

    /**
     * The first time each machine/metal pair is seen: true. False, every time, for a pair a script took out
     * ({@code mods.backport.RawOreMachines}, applied as scripts load, so before this runs in post-init).
     */
    private static boolean first(String machine, ModdedRawOres.Metal m) {
        if (!com.exiledradio.backportcore.tweak.RecipeTweaks.RAW_ORE_MACHINE_RECIPES.isEmpty()
                && !com.exiledradio.backportcore.tweak.RecipeTweaks.RAW_ORE_MACHINE_RECIPES.keeps(
                        new com.exiledradio.backportcore.tweak.TweakRawOreRecipe(modOf(machine), raw(m, 1)))) {
            if (DONE.add(machine + "/" + m.name + "/removed")) {
                String before = REPORT.get("Removed by scripts");
                REPORT.put("Removed by scripts", (before == null ? "" : before + ", ") + machine + " " + m.name);
            }
            return false;
        }
        return DONE.add(machine + "/" + m.name);
    }

    /** The mod a machine key belongs to: {@code mek.enrichment} is mekanism's. */
    static String modOf(String machine) {
        String prefix = machine.substring(0, machine.indexOf('.') < 0 ? machine.length() : machine.indexOf('.'));
        switch (prefix) {
            case "te": return "thermalexpansion";
            case "tf": return "thermalfoundation";
            case "mek": return "mekanism";
            case "ie": return "immersiveengineering";
            case "nc": return "nuclearcraft";
            case "tr": return "techreborn";
            case "eio": return "enderio";
            case "tic": return "tconstruct";
            default: return prefix;
        }
    }

    /** For {@code /backporttweaks raworemachines}: what each machine got, and what scripts took out. */
    public static List<String> probe() {
        List<String> out = new ArrayList<String>();
        for (Map.Entry<String, String> e : REPORT.entrySet()) {
            out.add(e.getKey() + ": " + e.getValue());
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // The metal's ores, as stacks

    /** One ore stack of the metal, to find the machines' ore recipes by: vanilla's own for iron and gold. */
    public static ItemStack oreStack(ModdedRawOres.Metal m) {
        if (m.own()) {
            Block b = "Iron".equals(m.name) ? Blocks.IRON_ORE : "Gold".equals(m.name) ? Blocks.GOLD_ORE : copperOre();
            if (b != null) {
                return new ItemStack(b);
            }
        }
        for (Block b : m.oreBlocks) {
            if (ModdedOres.isForm(b)) {
                continue;
            }
            Item i = Item.getItemFromBlock(b);
            for (int meta : m.oreMetas.get(b)) {
                return new ItemStack(i, 1, i.getHasSubtypes() ? meta : 0);
            }
        }
        for (ItemStack s : OreDictionary.getOres("ore" + m.name, false)) {
            if (s.getItem() != m.raw && s.getItem() instanceof net.minecraft.item.ItemBlock) {
                return s.copy();
            }
        }
        return ItemStack.EMPTY;
    }

    @Nullable
    private static Block copperOre() {
        return CopperContent.enabled() ? Block.getBlockFromName(CavesAndCliffsBackport.MOD_ID + ":copper_ore") : null;
    }

    static ItemStack raw(ModdedRawOres.Metal m, int n) {
        return new ItemStack(m.raw, n);
    }

    static boolean same(ItemStack a, ItemStack b) {
        return !a.isEmpty() && !b.isEmpty() && a.getItem() == b.getItem()
                && (a.getMetadata() == b.getMetadata() || a.getMetadata() == OreDictionary.WILDCARD_VALUE || b.getMetadata() == OreDictionary.WILDCARD_VALUE);
    }

    static ItemStack sized(ItemStack s, int count) {
        ItemStack c = s.copy();
        c.setCount(count);
        return c;
    }

    // ---------------------------------------------------------------------------------------------
    // Reflection

    static Class<?> cls(String name) throws ClassNotFoundException {
        return Class.forName(name, true, RawOreMachines.class.getClassLoader());
    }

    static Field field(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // The superclass.
            }
        }
        throw new NoSuchFieldException(c.getName() + "." + name);
    }

    static Object get(Object o, String name) throws ReflectiveOperationException {
        return field(o.getClass(), name).get(o);
    }

    static Object getStatic(Class<?> c, String name) throws ReflectiveOperationException {
        return field(c, name).get(null);
    }

    static Method method(Class<?> c, String name, Class<?>... params) throws NoSuchMethodException {
        Method m = c.getMethod(name, params);
        m.setAccessible(true);
        return m;
    }

    // ---------------------------------------------------------------------------------------------
    // Thermal Expansion

    static final class Thermal {

        /** Raw ore -> its Pulverizer recipe, for the map wrapper (ore names on) or for the record. */
        static final Map<Item, Object> RAW = new HashMap<Item, Object>();
        static Field itemField;

        static String pulverizer(List<ModdedRawOres.Metal> metals, boolean aliases) throws Exception {
            Class<?> pm = cls("cofh.thermalexpansion.util.managers.machine.PulverizerManager");
            Class<?> recipe = cls("cofh.thermalexpansion.util.managers.machine.PulverizerManager$PulverizerRecipe");
            Method getRecipe = method(pm, "getRecipe", ItemStack.class);
            Constructor<?> make = recipe.getDeclaredConstructor(ItemStack.class, ItemStack.class, ItemStack.class, int.class, int.class);
            make.setAccessible(true);
            Method addRecipe = method(pm, "addRecipe", int.class, ItemStack.class, ItemStack.class, ItemStack.class, int.class);
            int added = 0;
            for (ModdedRawOres.Metal m : metals) {
                if (!first("te.pulverizer", m)) {
                    continue;
                }
                ItemStack ore = oreStack(m);
                Object r = ore.isEmpty() ? null : getRecipe.invoke(null, ore);
                if (r == null) {
                    DONE.remove("te.pulverizer/" + m.name);
                    continue;
                }
                ItemStack primary = (ItemStack) method(recipe, "getPrimaryOutput").invoke(r);
                ItemStack secondary = (ItemStack) method(recipe, "getSecondaryOutput").invoke(r);
                int chance = (Integer) method(recipe, "getSecondaryOutputChance").invoke(r);
                int energy = (Integer) method(recipe, "getEnergy").invoke(r);
                if (aliases && !reduced()) {
                    // The ore names already give the ore's recipe.
                    continue;
                }
                int n = batch(primary.getCount());
                ItemStack in = raw(m, n);
                ItemStack out = sized(primary, scaled(primary.getCount(), n));
                int ch = secondary.isEmpty() ? 0 : Math.min(100, (int) Math.round(chance * n * factor()));
                int en = (int) Math.round(energy * n * factor());
                Object ours = make.newInstance(in, out, secondary.isEmpty() ? ItemStack.EMPTY : secondary.copy(), ch, en);
                if (aliases) {
                    // Thermal keys recipes by ore name: the raw ore's key is the ore's. Its own recipe is found first by a map wrapper.
                    RAW.put(m.raw, ours);
                } else {
                    addRecipe.invoke(null, en, in, out, secondary.isEmpty() ? ItemStack.EMPTY : secondary.copy(), ch);
                }
                added++;
            }
            if (aliases && !RAW.isEmpty()) {
                wrap();
            }
            return added == 0 ? "" : added + " raw ores (" + (reduced() ? "3 raw ores -> 4 dust" : "as the ore") + ")";
        }

        /** Puts the raw ores' recipes in front of the Pulverizer's map: again after each refresh (world load). */
        static void wrap() {
            if (RAW.isEmpty()) {
                return;
            }
            try {
                Class<?> pm = cls("cofh.thermalexpansion.util.managers.machine.PulverizerManager");
                Field f = field(pm, "recipeMap");
                Object map = f.get(null);
                if (map instanceof RawFirst) {
                    return;
                }
                if (itemField == null) {
                    itemField = field(cls("cofh.core.inventory.ComparableItemStack"), "item");
                }
                @SuppressWarnings("unchecked")
                Map<Object, Object> m = (Map<Object, Object>) map;
                f.set(null, new RawFirst(m));
            } catch (ReflectiveOperationException | RuntimeException e) {
                CavesAndCliffsBackport.LOGGER.warn("Raw ores: could not give Thermal Expansion's Pulverizer its raw ore recipes.", e);
            }
        }

        static String lexicon(List<ModdedRawOres.Metal> metals, boolean aliases) throws Exception {
            if (!aliases) {
                return "";
            }
            // The Lexicon swaps things that share an ore name: raw ore for ore block, mined again with Fortune.
            Method add = method(cls("cofh.thermalfoundation.util.LexiconManager"), "addBlacklistEntry", ItemStack.class);
            int n = 0;
            for (ModdedRawOres.Metal m : metals) {
                if (first("tf.lexicon", m)) {
                    add.invoke(null, new ItemStack(m.raw));
                    n++;
                }
            }
            return n == 0 ? "" : n + " raw ores kept out of transmutation";
        }
    }

    /** The Pulverizer's recipe map, asked for a raw ore's own recipe first. */
    static final class RawFirst extends ForwardingMap<Object, Object> {
        private final Map<Object, Object> delegate;

        RawFirst(Map<Object, Object> delegate) {
            this.delegate = delegate;
        }

        @Override
        protected Map<Object, Object> delegate() {
            return this.delegate;
        }

        @Override
        public Object get(@Nullable Object key) {
            if (key != null && Thermal.itemField != null && Thermal.itemField.getDeclaringClass().isInstance(key)) {
                try {
                    Object ours = Thermal.RAW.get(Thermal.itemField.get(key));
                    if (ours != null) {
                        return ours;
                    }
                } catch (IllegalAccessException ignored) {
                    // The map's own.
                }
            }
            return super.get(key);
        }

        @Override
        public Collection<Object> values() {
            // getRecipeList (JEI) lists the raw ores' recipes too.
            List<Object> all = new ArrayList<Object>(super.values());
            all.addAll(Thermal.RAW.values());
            return all;
        }
    }

    @SubscribeEvent
    public void worldLoad(WorldEvent.Load event) {
        // Thermal rebuilds its maps when IDs are remapped (joining a world).
        if (!Thermal.RAW.isEmpty()) {
            Thermal.wrap();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tinkers' Construct

    /** Also Tinkers' Antique, which keeps the mod id and the classes. */
    private static final class TiC {

        static String run(List<ModdedRawOres.Metal> metals) throws Exception {
            Class<?> registry = cls("slimeknights.tconstruct.library.TinkerRegistry");
            java.lang.reflect.Method getMelting = registry.getMethod("getMelting", ItemStack.class);
            java.lang.reflect.Method register = registry.getMethod("registerMelting", ItemStack.class,
                    net.minecraftforge.fluids.Fluid.class, int.class);
            Field output = cls("slimeknights.tconstruct.library.smeltery.MeltingRecipe").getField("output");
            int added = 0;
            for (ModdedRawOres.Metal m : metals) {
                ItemStack ore = oreStack(m);
                if (m.raw == null || ore.isEmpty() || getMelting.invoke(null, raw(m, 1)) != null) {
                    continue; // it melts by its ore names, or by a recipe of the pack's
                }
                Object recipe = getMelting.invoke(null, ore);
                FluidStack melted = recipe == null ? null : (FluidStack) output.get(recipe);
                if (melted != null && first("tic", m)) {
                    register.invoke(null, raw(m, 1), melted.getFluid(), melted.amount);
                    added++;
                }
            }
            return added == 0 ? "" : added + " raw ores melt as their ores";
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Mekanism

    static final class Mek {

        static final String[] TYPES = {"ENRICHMENT_CHAMBER", "PURIFICATION_CHAMBER", "CHEMICAL_INJECTION_CHAMBER", "CHEMICAL_DISSOLUTION_CHAMBER"};

        static ItemStack inputStack(Object input) throws ReflectiveOperationException {
            for (String f : new String[] {"ingredient", "itemStack"}) {
                try {
                    Object s = get(input, f);
                    if (s instanceof ItemStack) {
                        return (ItemStack) s;
                    }
                } catch (NoSuchFieldException ignored) {
                    // The other name.
                }
            }
            return ItemStack.EMPTY;
        }

        static void setInputStack(Object input, ItemStack s) throws ReflectiveOperationException {
            for (String f : new String[] {"ingredient", "itemStack"}) {
                try {
                    Field fl = field(input.getClass(), f);
                    if (fl.getType() == ItemStack.class) {
                        fl.set(input, s);
                        return;
                    }
                } catch (NoSuchFieldException ignored) {
                    // The other name.
                }
            }
        }

        static String run(List<ModdedRawOres.Metal> metals, boolean aliases) throws Exception {
            Class<?> type = cls("mekanism.common.recipe.RecipeHandler$Recipe");
            Method get = method(type, "get");
            Method put = null;
            for (Method mm : type.getMethods()) {
                if ("put".equals(mm.getName()) && mm.getParameterCount() == 1) {
                    put = mm;
                }
            }
            Class<?> gasStack = cls("mekanism.api.gas.GasStack");
            Field amount = field(gasStack, "amount");
            List<String> done = new ArrayList<String>();
            for (String t : TYPES) {
                Object recipeType = getStatic(type, t);
                @SuppressWarnings("unchecked")
                Map<Object, Object> map = (Map<Object, Object>) get.invoke(recipeType);
                int added = 0;
                for (ModdedRawOres.Metal m : metals) {
                    if (!first("mek." + t, m)) {
                        continue;
                    }
                    ItemStack ore = oreStack(m);
                    Object oreRecipe = null;
                    for (Object r : new ArrayList<Object>(map.values())) {
                        if (same(inputStack(get(r, "recipeInput")), ore)) {
                            oreRecipe = r;
                            break;
                        }
                    }
                    if (oreRecipe == null) {
                        DONE.remove("mek." + t + "/" + m.name);
                        continue;
                    }
                    if (aliases && !reduced()) {
                        continue;
                    }
                    Object copy = method(oreRecipe.getClass(), "copy").invoke(oreRecipe);
                    Object input = get(copy, "recipeInput");
                    Object output = get(copy, "recipeOutput");
                    Object out = get(output, "output");
                    int n;
                    if (out instanceof ItemStack) {
                        ItemStack o = (ItemStack) out;
                        n = batch(o.getCount());
                        field(output.getClass(), "output").set(output, sized(o, scaled(o.getCount(), n)));
                    } else if (out != null && gasStack.isInstance(out)) {
                        Object g = method(gasStack, "copy").invoke(out);
                        n = batch(amount.getInt(g));
                        amount.setInt(g, scaled(amount.getInt(g), n));
                        field(output.getClass(), "output").set(output, g);
                    } else {
                        continue;
                    }
                    setInputStack(input, raw(m, n));
                    // The input caches its hash when built: recompute it for the raw ore, or lookups miss the recipe.
                    try {
                        field(input.getClass(), "ingredientHash").setInt(input, (Integer) method(input.getClass(), "hashIngredients").invoke(input));
                    } catch (NoSuchFieldException ignored) {
                        // An input that hashes when asked (AdvancedMachineInput).
                    }
                    // With the ore names on, Mekanism made the raw ore an ore recipe of its own (its key can differ from ours): drop it.
                    for (java.util.Iterator<Map.Entry<Object, Object>> it = map.entrySet().iterator(); it.hasNext(); ) {
                        if (inputStack(get(it.next().getValue(), "recipeInput")).getItem() == m.raw) {
                            it.remove();
                        }
                    }
                    put.invoke(recipeType, copy);
                    added++;
                }
                if (added > 0) {
                    done.add(t.toLowerCase(java.util.Locale.ROOT).replace('_', ' ') + " " + added);
                }
            }
            if (aliases) {
                // The Combiner makes "the" ore of a name: never a raw ore.
                Object combiner = getStatic(type, "COMBINER");
                @SuppressWarnings("unchecked")
                Map<Object, Object> map = (Map<Object, Object>) get.invoke(combiner);
                for (Object r : map.values()) {
                    Object output = get(r, "recipeOutput");
                    Object out = get(output, "output");
                    if (out instanceof ItemStack) {
                        for (ModdedRawOres.Metal m : metals) {
                            if (((ItemStack) out).getItem() == m.raw) {
                                ItemStack ore = oreStack(m);
                                if (!ore.isEmpty()) {
                                    field(output.getClass(), "output").set(output, sized(ore, ((ItemStack) out).getCount()));
                                }
                            }
                        }
                    }
                }
            }
            return String.join(", ", done);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Immersive Engineering

    static final class IE {

        static String run(List<ModdedRawOres.Metal> metals) throws Exception {
            Class<?> crusher = cls("blusunrize.immersiveengineering.api.crafting.CrusherRecipe");
            Class<?> arc = cls("blusunrize.immersiveengineering.api.crafting.ArcFurnaceRecipe");
            @SuppressWarnings("unchecked")
            List<Object> crushers = (List<Object>) getStatic(crusher, "recipeList");
            @SuppressWarnings("unchecked")
            List<Object> arcs = (List<Object>) getStatic(arc, "recipeList");
            Method findCrusher = method(crusher, "findRecipe", ItemStack.class);
            Method findArc = method(arc, "findRecipe", ItemStack.class, NonNullList.class);
            Constructor<?> newCrusher = crusher.getConstructor(ItemStack.class, Object.class, int.class);
            Constructor<?> newArc = arc.getConstructor(ItemStack.class, Object.class, ItemStack.class, int.class, int.class, Object[].class);
            Method secondary = method(crusher, "addToSecondaryOutput", Object[].class);
            Method energy = method(crusher, "getTotalProcessEnergy");
            Method time = method(crusher, "getTotalProcessTime");
            float crusherEnergyMod = ((Number) getStatic(crusher, "energyModifier")).floatValue();
            float arcEnergyMod = ((Number) getStatic(arc, "energyModifier")).floatValue();
            float arcTimeMod = ((Number) getStatic(arc, "timeModifier")).floatValue();
            int c = 0;
            int a = 0;
            for (ModdedRawOres.Metal m : metals) {
                ItemStack ore = oreStack(m);
                if (ore.isEmpty()) {
                    continue;
                }
                if (first("ie.crusher", m)) {
                    Object r = findCrusher.invoke(null, ore);
                    if (r != null && (reduced() || !RawOreNames.allowed())) {
                        ItemStack out = (ItemStack) get(r, "output");
                        double want = out.getCount() * factor();
                        int base = (int) Math.floor(want);
                        double frac = want - base;
                        int e = (int) Math.round((Integer) energy.invoke(r) / Math.max(crusherEnergyMod, 1e-6f) * factor());
                        Object ours = newCrusher.newInstance(sized(out, Math.max(base, 1)), raw(m, 1), e);
                        List<Object> sec = new ArrayList<Object>();
                        if (base >= 1 && frac > 1e-9) {
                            sec.add(sized(out, 1));
                            sec.add((float) frac);
                        }
                        ItemStack[] so = (ItemStack[]) get(r, "secondaryOutput");
                        float[] sc = (float[]) get(r, "secondaryChance");
                        if (so != null && sc != null) {
                            for (int i = 0; i < so.length && i < sc.length; i++) {
                                sec.add(so[i].copy());
                                sec.add((float) (sc[i] * factor()));
                            }
                        }
                        if (!sec.isEmpty()) {
                            secondary.invoke(ours, (Object) sec.toArray());
                        }
                        crushers.add(0, ours);
                        c++;
                    } else if (r == null) {
                        DONE.remove("ie.crusher/" + m.name);
                    }
                }
                if (first("ie.arc", m)) {
                    Object r = findArc.invoke(null, ore, NonNullList.create());
                    if (r != null && (reduced() || !RawOreNames.allowed())) {
                        ItemStack out = (ItemStack) get(r, "output");
                        ItemStack slag = (ItemStack) get(r, "slag");
                        int t = (int) Math.round((Integer) time.invoke(r) / Math.max(arcTimeMod, 1e-6f));
                        int ept = t <= 0 ? 0 : (int) Math.round((Integer) energy.invoke(r) / Math.max(arcEnergyMod, 1e-6f) / t);
                        int n = batch(out.getCount());
                        Object batch = newArc.newInstance(sized(out, scaled(out.getCount(), n)), raw(m, n), slag.copy(), t, ept, new Object[0]);
                        method(arc, "setSpecialRecipeType", String.class).invoke(batch, "Ores");
                        int single = (int) Math.floor(out.getCount() * factor());
                        if (n > 1 && single >= 1) {
                            Object one = newArc.newInstance(sized(out, single), raw(m, 1), slag.copy(), t, ept, new Object[0]);
                            method(arc, "setSpecialRecipeType", String.class).invoke(one, "Ores");
                            arcs.add(0, one);
                        }
                        arcs.add(0, batch);
                        a++;
                    } else if (r == null) {
                        DONE.remove("ie.arc/" + m.name);
                    }
                }
            }
            return (c + a) == 0 ? "" : "crusher " + c + ", arc furnace " + a;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // NuclearCraft

    static final class NC {

        static String run(List<ModdedRawOres.Metal> metals) throws Exception {
            Class<?> recipes = cls("nc.recipe.NCRecipes");
            Class<?> handler = cls("nc.recipe.AbstractRecipeHandler");
            Method fluidStack = method(handler, "fluidStack", String.class, int.class);
            List<String> done = new ArrayList<String>();
            for (String name : new String[] {"manufactory", "melter"}) {
                Object h = getStatic(recipes, name);
                if (h == null) {
                    continue;
                }
                Method list = method(h.getClass(), "getRecipeList");
                Method add = method(h.getClass(), "addRecipe", Object[].class);
                int added = 0;
                for (ModdedRawOres.Metal m : metals) {
                    if (!first("nc." + name, m)) {
                        continue;
                    }
                    ItemStack ore = oreStack(m);
                    Object oreRecipe = null;
                    for (Object r : new ArrayList<Object>((List<?>) list.invoke(h))) {
                        List<?> ins = (List<?>) method(r.getClass(), "itemIngredients").invoke(r);
                        if (ins.size() != 1) {
                            continue;
                        }
                        List<?> stacks = (List<?>) method(ins.get(0).getClass(), "getInputStackList").invoke(ins.get(0));
                        boolean hit = false;
                        boolean ours = false;
                        for (Object s : stacks) {
                            hit |= s instanceof ItemStack && same((ItemStack) s, ore);
                            ours |= s instanceof ItemStack && ((ItemStack) s).getItem() == m.raw && stacks.size() == 1;
                        }
                        if (ours) {
                            oreRecipe = null;
                            break;
                        }
                        if (hit && oreRecipe == null) {
                            oreRecipe = r;
                        }
                    }
                    if (oreRecipe == null) {
                        DONE.remove("nc." + name + "/" + m.name);
                        continue;
                    }
                    if (RawOreNames.allowed() && !reduced()) {
                        continue;
                    }
                    List<?> itemOut = (List<?>) method(oreRecipe.getClass(), "itemProducts").invoke(oreRecipe);
                    List<?> fluidOut = (List<?>) method(oreRecipe.getClass(), "fluidProducts").invoke(oreRecipe);
                    List<?> extras = (List<?>) method(oreRecipe.getClass(), "extras").invoke(oreRecipe);
                    // Its inputs take a stack size: Mekanism's batches (3 raw ores -> 4 dust), exact.
                    List<Object> args = new ArrayList<Object>();
                    if (!itemOut.isEmpty()) {
                        ItemStack o = (ItemStack) method(itemOut.get(0).getClass(), "getStack").invoke(itemOut.get(0));
                        int n = batch(o.getCount());
                        args.add(raw(m, n));
                        args.add(sized(o, scaled(o.getCount(), n)));
                    } else if (!fluidOut.isEmpty()) {
                        FluidStack o = (FluidStack) method(fluidOut.get(0).getClass(), "getStack").invoke(fluidOut.get(0));
                        int n = batch(o.amount);
                        args.add(raw(m, n));
                        args.add(fluidStack.invoke(null, o.getFluid().getName(), scaled(o.amount, n)));
                    } else {
                        continue;
                    }
                    args.addAll(extras);
                    add.invoke(h, (Object) args.toArray());
                    added++;
                }
                if (added > 0) {
                    method(h.getClass(), "refreshCache").invoke(h);
                    done.add(name + " " + added);
                }
            }
            return String.join(", ", done);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tech Reborn

    static final class TR {

        static String grinderReport(List<ModdedRawOres.Metal> metals) throws Exception {
            int g = grinder(metals);
            return g == 0 ? "" : g + " raw ores";
        }

        static String industrialReport(List<ModdedRawOres.Metal> metals) throws Exception {
            int ig = industrial(metals);
            return ig == 0 ? "" : ig + " raw ores";
        }

        static int grinder(List<ModdedRawOres.Metal> metals) throws Exception {
            Object handler = getStatic(cls("techreborn.api.recipe.Recipes"), "grinder");
            if (handler == null) {
                return 0;
            }
            Class<?> rh = handler.getClass();
            Method find = method(rh, "findRecipe", ItemStack.class);
            Method create = method(rh, "createRecipe");
            @SuppressWarnings("unchecked")
            Deque<Object> queue = (Deque<Object>) field(rh, "recipes").get(handler);
            int added = 0;
            for (ModdedRawOres.Metal m : metals) {
                if (!first("tr.grinder", m)) {
                    continue;
                }
                ItemStack ore = oreStack(m);
                Object r = ore.isEmpty() ? null : find.invoke(handler, ore);
                if (r == null) {
                    DONE.remove("tr.grinder/" + m.name);
                    continue;
                }
                if (RawOreNames.allowed() && !reduced()) {
                    continue;
                }
                Class<?> rc = r.getClass();
                ItemStack[] outs = (ItemStack[]) method(rc, "getItemOutputs").invoke(r);
                int ept = (Integer) method(rc, "getEnergyCostPerTick").invoke(r);
                int dur = (Integer) method(rc, "getOperationDuration").invoke(r);
                if (outs.length == 0) {
                    continue;
                }
                int n = batch(outs[0].getCount());
                int single = (int) Math.floor(outs[0].getCount() * factor());
                if (n > 1 && single >= 1) {
                    queue.addFirst(build(create, handler, raw(m, 1), outs, 1, ept, dur));
                }
                queue.addFirst(build(create, handler, raw(m, n), outs, n, ept, dur));
                added++;
            }
            return added;
        }

        private static Object build(Method create, Object handler, ItemStack in, ItemStack[] outs, int n, int ept, int dur) throws Exception {
            Object nr = create.invoke(handler);
            Class<?> c = nr.getClass();
            method(c, "withInput", ItemStack.class).invoke(nr, in);
            for (int i = 0; i < outs.length; i++) {
                if (outs[i] == null || outs[i].isEmpty()) {
                    continue;
                }
                int count = i == 0 ? scaled(outs[i].getCount(), n) : (int) Math.floor(outs[i].getCount() * n * factor());
                if (count > 0) {
                    method(c, "withOutput", ItemStack.class).invoke(nr, sized(outs[i], count));
                }
            }
            method(c, "withEnergyCostPerTick", int.class).invoke(nr, ept);
            method(c, "withOperationDuration", int.class).invoke(nr, Math.max(1, (int) Math.round(dur * n * factor())));
            return nr;
        }

        static int industrial(List<ModdedRawOres.Metal> metals) throws Exception {
            Class<?> ig = cls("techreborn.api.recipe.machines.IndustrialGrinderRecipe");
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) getStatic(cls("reborncore.api.recipe.RecipeHandler"), "recipeList");
            Constructor<?> make = ig.getConstructor(Object.class, FluidStack.class, ItemStack.class, ItemStack.class, ItemStack.class,
                    ItemStack.class, int.class, int.class, boolean.class);
            int added = 0;
            for (ModdedRawOres.Metal m : metals) {
                if (!first("tr.industrial", m)) {
                    continue;
                }
                ItemStack ore = oreStack(m);
                List<Object> found = new ArrayList<Object>();
                for (Object r : new ArrayList<Object>(list)) {
                    if (!ig.isInstance(r)) {
                        continue;
                    }
                    List<?> ins = (List<?>) method(ig, "getInputs").invoke(r);
                    for (Object in : ins) {
                        if (in instanceof ItemStack && same((ItemStack) in, ore)) {
                            found.add(r);
                        }
                    }
                }
                if (found.isEmpty()) {
                    DONE.remove("tr.industrial/" + m.name);
                    continue;
                }
                if (RawOreNames.allowed() && !reduced()) {
                    continue;
                }
                for (Object r : found) {
                    @SuppressWarnings("unchecked")
                    List<ItemStack> outs = (List<ItemStack>) method(ig, "getOutputs").invoke(r);
                    if (outs.isEmpty()) {
                        continue;
                    }
                    FluidStack fluid = (FluidStack) get(r, "fluidStack");
                    int tick = (Integer) method(ig, "tickTime").invoke(r);
                    int eu = (Integer) method(ig, "euPerTick").invoke(r);
                    int n = batch(outs.get(0).getCount());
                    // Its constructor skips null outputs, not empty ones.
                    ItemStack[] o = new ItemStack[4];
                    for (int i = 0; i < 4; i++) {
                        if (i >= outs.size() || outs.get(i) == null || outs.get(i).isEmpty()) {
                            o[i] = null;
                        } else {
                            int count = i == 0 ? scaled(outs.get(i).getCount(), n) : (int) Math.floor(outs.get(i).getCount() * n * factor());
                            o[i] = count > 0 ? sized(outs.get(i), count) : null;
                        }
                    }
                    FluidStack f = fluid == null ? null : new FluidStack(fluid, (int) Math.round(fluid.amount * n * factor()));
                    list.add(0, make.newInstance(raw(m, n), f, o[0], o[1], o[2], o[3], Math.max(1, (int) Math.round(tick * n * factor())), eu, false));
                }
                added++;
            }
            return added;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Ender IO

    static final class EIO {

        static String run(List<ModdedRawOres.Metal> metals) throws Exception {
            Class<?> mgrClass = cls("crazypants.enderio.base.recipe.sagmill.SagMillRecipeManager");
            Object mgr = method(mgrClass, "getInstance").invoke(null);
            Class<?> level = cls("crazypants.enderio.base.recipe.RecipeLevel");
            Object ignore = getStatic(level, "IGNORE");
            Method find = method(mgrClass, "getRecipeForInput", level, ItemStack.class);
            @SuppressWarnings("unchecked")
            List<Object> recipes = (List<Object>) method(mgrClass, "getRecipes").invoke(mgr);
            Class<?> recipe = cls("crazypants.enderio.base.recipe.Recipe");
            Class<?> output = cls("crazypants.enderio.base.recipe.RecipeOutput");
            Class<?> input = cls("crazypants.enderio.base.recipe.RecipeInput");
            Class<?> iInput = cls("crazypants.enderio.base.recipe.IRecipeInput");
            Class<?> bonus = cls("crazypants.enderio.base.recipe.RecipeBonusType");
            Constructor<?> newOut = output.getConstructor(ItemStack.class, float.class, float.class);
            Constructor<?> newIn = input.getConstructor(ItemStack.class);
            Object outArray = java.lang.reflect.Array.newInstance(output, 0);
            Constructor<?> newRecipe = recipe.getConstructor(iInput, int.class, bonus, level, outArray.getClass());
            int added = 0;
            for (ModdedRawOres.Metal m : metals) {
                if (!first("eio.sag", m)) {
                    continue;
                }
                ItemStack ore = oreStack(m);
                Object r = ore.isEmpty() ? null : find.invoke(mgr, ignore, ore);
                if (r == null || !recipe.isInstance(r)) {
                    DONE.remove("eio.sag/" + m.name);
                    continue;
                }
                if (RawOreNames.allowed() && !reduced()) {
                    continue;
                }
                Object[] outs = (Object[]) method(recipe, "getOutputs").invoke(r);
                List<Object> ours = new ArrayList<Object>();
                boolean firstOut = true;
                for (Object o : outs) {
                    ItemStack s = (ItemStack) method(output, "getOutput").invoke(o);
                    float ch = (Float) method(output, "getChance").invoke(o);
                    float xp = (Float) method(output, "getExperiance").invoke(o);
                    if (s.isEmpty()) {
                        continue;
                    }
                    if (firstOut && ch >= 1.0F) {
                        firstOut = false;
                        double want = s.getCount() * factor();
                        int base = (int) Math.floor(want);
                        if (base >= 1) {
                            ours.add(newOut.newInstance(sized(s, base), 1.0F, xp));
                        }
                        if (want - base > 1e-9) {
                            ours.add(newOut.newInstance(sized(s, 1), (float) (want - base), 0.0F));
                        }
                    } else {
                        ours.add(newOut.newInstance(s.copy(), (float) (ch * factor()), xp));
                    }
                }
                Object arr = java.lang.reflect.Array.newInstance(output, ours.size());
                for (int i = 0; i < ours.size(); i++) {
                    java.lang.reflect.Array.set(arr, i, ours.get(i));
                }
                int energy = (Integer) method(recipe, "getEnergyRequired").invoke(r);
                Object b = method(recipe, "getBonusType").invoke(r);
                Object lv = method(recipe, "getRecipeLevel").invoke(r);
                Object nr = newRecipe.newInstance(newIn.newInstance(raw(m, 1)), (int) Math.round(energy * factor()), b, lv, arr);
                recipes.add(0, nr);
                added++;
            }
            return added == 0 ? "" : added + " raw ores";
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Ore dictionary order

    /**
     * Moves the raw ores to the end of every ore name they share with ores, so whatever takes "the" ore of a name (the
     * first: Mekanism's Combiner, Tech Reborn's recipes, Immersive Engineering's Excavator) gets an ore block.
     */
    static final class OreLists {

        static void rawLast() {
            if (!RawOreNames.allowed()) {
                return;
            }
            try {
                Field f = field(OreDictionary.class, "idToStack");
                @SuppressWarnings("unchecked")
                List<List<ItemStack>> lists = (List<List<ItemStack>>) f.get(null);
                for (ModdedRawOres.Metal m : ModdedRawOres.metals()) {
                    if (m.raw == null) {
                        continue;
                    }
                    for (String name : m.oreNames) {
                        if (!OreDictionary.doesOreNameExist(name)) {
                            continue;
                        }
                        List<ItemStack> l = lists.get(OreDictionary.getOreID(name));
                        List<ItemStack> raws = new ArrayList<ItemStack>();
                        for (ItemStack s : l) {
                            if (s.getItem() == m.raw) {
                                raws.add(s);
                            }
                        }
                        if (!raws.isEmpty() && raws.size() < l.size()) {
                            l.removeAll(raws);
                            l.addAll(raws);
                        }
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                CavesAndCliffsBackport.LOGGER.debug("Raw ores: could not reorder the ore dictionary.", e);
            }
        }
    }
}
