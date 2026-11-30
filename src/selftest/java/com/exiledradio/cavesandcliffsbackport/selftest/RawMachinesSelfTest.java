package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.deepslate.ModdedRawOres;
import com.exiledradio.cavesandcliffsbackport.deepslate.RawOreMachines;
import com.exiledradio.cavesandcliffsbackport.deepslate.RawOreNames;

import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.oredict.OreDictionary;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * A pack test, not a dev one: on a server with the real machine mods (a jar built with {@code -Pselftest},
 * {@code -Dcavesandcliffsbackport.selftest=rawmachines}), every active metal's raw ore is looked up in each machine the
 * way the machine looks up its input, and must find the raw ore's own recipe at three quarters of the ore's output.
 * Every lookup goes to the log, raw ore against ore.
 */
public final class RawMachinesSelfTest implements SelfTest {

    @Override
    public String name() {
        return "rawmachines";
    }

    private static Object invoke(Object target, String name, Object... args) throws Exception {
        Class<?> c = target instanceof Class ? (Class<?>) target : target.getClass();
        for (Method m : c.getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                Class<?>[] p = m.getParameterTypes();
                boolean fits = true;
                for (int i = 0; i < p.length; i++) {
                    if (args[i] != null && !box(p[i]).isInstance(args[i])) {
                        fits = false;
                    }
                }
                if (fits) {
                    m.setAccessible(true);
                    return m.invoke(target instanceof Class ? null : target, args);
                }
            }
        }
        throw new NoSuchMethodException(c.getName() + "." + name);
    }

    private static Class<?> box(Class<?> c) {
        return c == int.class ? Integer.class : c == float.class ? Float.class : c == boolean.class ? Boolean.class : c;
    }

    private static Object field(Object o, String name) throws Exception {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException ignored) {
                // Up.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object stat(String cls, String name) throws Exception {
        Field f = Class.forName(cls).getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    @Override
    public void run(Check c) {
        boolean reduced = RawOreMachines.factor() < 1;
        CavesAndCliffsBackport.LOGGER.info("RAWMACHINES ore names {}, yield {}", RawOreNames.allowed() ? "on" : "off (" + RawOreNames.why() + ")",
                reduced ? "reduced" : "full");
        for (String line : RawOreMachines.report()) {
            CavesAndCliffsBackport.LOGGER.info("RAWMACHINES report {}", line);
        }
        for (ModdedRawOres.Metal m : ModdedRawOres.metals()) {
            if (!m.active()) {
                continue;
            }
            ItemStack ore = RawOreMachines.oreStack(m);
            if (ore.isEmpty()) {
                continue;
            }
            String w = m.name;
            CavesAndCliffsBackport.LOGGER.info("RAWMACHINES metal {} ore {} raw {}", w, ore.getItem().getRegistryName() + ":" + ore.getMetadata(),
                    m.raw().getRegistryName());
            try {
                if (Loader.isModLoaded("thermalexpansion")) {
                    Class<?> pm = Class.forName("cofh.thermalexpansion.util.managers.machine.PulverizerManager");
                    Object or = invoke(pm, "getRecipe", ore);
                    Object rr = invoke(pm, "getRecipe", new ItemStack(m.raw(), 3));
                    if (or != null) {
                        ItemStack op = (ItemStack) invoke(or, "getPrimaryOutput");
                        c.ok(rr != null, w + ": the Pulverizer has a raw ore recipe");
                        if (rr != null) {
                            ItemStack in = (ItemStack) invoke(rr, "getInput");
                            ItemStack rp = (ItemStack) invoke(rr, "getPrimaryOutput");
                            log("TE pulverizer", w, ore, op.getCount(), in.getCount(), rp.getCount());
                            c.ok(in.getItem() == m.raw(), w + ": the Pulverizer finds the raw ore's own recipe, not the ore's");
                            c.eq(RawOreMachines.scaled(op.getCount(), in.getCount()), rp.getCount(), w + ": Pulverizer output");
                        }
                    }
                }
                if (Loader.isModLoaded("mekanism")) {
                    Class<?> type = Class.forName("mekanism.common.recipe.RecipeHandler$Recipe");
                    for (String t : new String[] {"ENRICHMENT_CHAMBER", "PURIFICATION_CHAMBER", "CHEMICAL_INJECTION_CHAMBER", "CHEMICAL_DISSOLUTION_CHAMBER"}) {
                        Map<?, ?> map = (Map<?, ?>) invoke(stat("mekanism.common.recipe.RecipeHandler$Recipe", t), "get");
                        Object oreR = null, rawR = null;
                        for (Object r : map.values()) {
                            Object in = field(r, "recipeInput");
                            ItemStack s;
                            try {
                                s = (ItemStack) field(in, "ingredient");
                            } catch (NoSuchFieldException e) {
                                s = (ItemStack) field(in, "itemStack");
                            }
                            if (s.getItem() == ore.getItem() && s.getMetadata() == ore.getMetadata()) {
                                oreR = r;
                            }
                            if (s.getItem() == m.raw()) {
                                rawR = r;
                            }
                        }
                        if (oreR != null && rawR != null) {
                            // What the machine finds for a raw ore stack: its own lookup (equality, not identity).
                            Object oreIn = field(oreR, "recipeInput");
                            Object probe;
                            try {
                                field(oreIn, "gasType");
                                probe = oreIn.getClass().getConstructor(ItemStack.class, Class.forName("mekanism.api.gas.Gas"))
                                        .newInstance(new ItemStack(m.raw(), 3), field(oreIn, "gasType"));
                            } catch (NoSuchFieldException e) {
                                probe = oreIn.getClass().getConstructor(ItemStack.class).newInstance(new ItemStack(m.raw(), 3));
                            }
                            Object found = map.get(probe);
                            int raws = 0;
                            for (Object r : map.values()) {
                                Object in = field(r, "recipeInput");
                                Object st;
                                try {
                                    st = field(in, "ingredient");
                                } catch (NoSuchFieldException e) {
                                    st = field(in, "itemStack");
                                }
                                if (((ItemStack) st).getItem() == m.raw()) {
                                    raws++;
                                }
                            }
                            if (raws > 1) {
                                CavesAndCliffsBackport.LOGGER.info("RAWMACHINES Mekanism {} {}: {} raw ore entries", t, w, raws);
                            }
                            c.ok(found != null, w + ": Mekanism " + t + " finds a recipe for a raw ore stack (its own lookup)");
                            rawR = found;
                        }
                        if (oreR != null) {
                            c.ok(rawR != null, w + ": Mekanism " + t + " has a raw ore recipe");
                            if (rawR != null) {
                                Object oo = field(field(oreR, "recipeOutput"), "output");
                                Object ro = field(field(rawR, "recipeOutput"), "output");
                                Object ri = field(rawR, "recipeInput");
                                ItemStack rs;
                                try {
                                    rs = (ItemStack) field(ri, "ingredient");
                                } catch (NoSuchFieldException e) {
                                    rs = (ItemStack) field(ri, "itemStack");
                                }
                                int oc = oo instanceof ItemStack ? ((ItemStack) oo).getCount() : (Integer) field(oo, "amount");
                                int rc = ro instanceof ItemStack ? ((ItemStack) ro).getCount() : (Integer) field(ro, "amount");
                                log("Mekanism " + t, w, ore, oc, rs.getCount(), rc);
                                c.eq(RawOreMachines.scaled(oc, rs.getCount()), rc, w + ": Mekanism " + t + " output");
                            }
                        }
                    }
                    if (type == null) {
                        c.fail("no Mekanism recipe type");
                    }
                }
                if (Loader.isModLoaded("immersiveengineering")) {
                    Class<?> cr = Class.forName("blusunrize.immersiveengineering.api.crafting.CrusherRecipe");
                    Object or = invoke(cr, "findRecipe", ore);
                    Object rr = invoke(cr, "findRecipe", new ItemStack(m.raw()));
                    if (or != null) {
                        c.ok(rr != null && rr != or, w + ": IE's Crusher finds a raw ore recipe of its own");
                        if (rr != null) {
                            double mean = crusherMean(rr), oreMean = crusherMean(or);
                            CavesAndCliffsBackport.LOGGER.info("RAWMACHINES IE crusher {}: 1 ore -> {}, 1 raw -> {} on average", w, oreMean, mean);
                            c.ok(Math.abs(mean - oreMean * RawOreMachines.factor()) < 1e-3, w + ": IE Crusher, " + mean + " per raw ore against " + oreMean);
                        }
                    }
                    Class<?> arc = Class.forName("blusunrize.immersiveengineering.api.crafting.ArcFurnaceRecipe");
                    Object ao = invoke(arc, "findRecipe", ore, NonNullList.create());
                    Object ar = invoke(arc, "findRecipe", new ItemStack(m.raw(), 3), NonNullList.create());
                    if (ao != null) {
                        c.ok(ar != null && ar != ao, w + ": IE's Arc Furnace finds a raw ore recipe of its own");
                        if (ar != null) {
                            int oc = ((ItemStack) field(ao, "output")).getCount();
                            int rc = ((ItemStack) field(ar, "output")).getCount();
                            int n = (Integer) field(field(ar, "input"), "inputSize");
                            log("IE arc furnace", w, ore, oc, n, rc);
                            c.eq(RawOreMachines.scaled(oc, n), rc, w + ": IE Arc Furnace output");
                        }
                    }
                }
                if (Loader.isModLoaded("nuclearcraft")) {
                    for (String h : new String[] {"manufactory", "melter"}) {
                        Object handler = stat("nc.recipe.NCRecipes", h);
                        Object ri = invoke(handler, "getRecipeInfoFromInputs", Collections.singletonList(new ItemStack(m.raw(), 3)), new ArrayList<Object>());
                        Object oi = invoke(handler, "getRecipeInfoFromInputs", Collections.singletonList(ore), new ArrayList<Object>());
                        if (oi != null) {
                            c.ok(ri != null, w + ": NuclearCraft " + h + " has a raw ore recipe");
                            if (ri != null) {
                                Object rr = invoke(ri, "getRecipe");
                                Object orr = invoke(oi, "getRecipe");
                                c.ok(rr != orr, w + ": NuclearCraft " + h + " finds the raw ore's own recipe");
                                CavesAndCliffsBackport.LOGGER.info("RAWMACHINES NC {} {}: ore {} raw {}", h, w, invoke(orr, "toString"), invoke(rr, "toString"));
                            }
                        }
                    }
                }
                if (Loader.isModLoaded("techreborn")) {
                    Object g = stat("techreborn.api.recipe.Recipes", "grinder");
                    Object or = invoke(g, "findRecipe", ore);
                    Object rr = invoke(g, "findRecipe", new ItemStack(m.raw(), 3));
                    if (or != null) {
                        c.ok(rr != null && rr != or, w + ": Tech Reborn's Grinder finds a raw ore recipe of its own");
                        if (rr != null) {
                            ItemStack[] oo = (ItemStack[]) invoke(or, "getItemOutputs");
                            ItemStack[] ro = (ItemStack[]) invoke(rr, "getItemOutputs");
                            log("TR grinder", w, ore, oo[0].getCount(), 3, ro[0].getCount());
                            c.eq(RawOreMachines.scaled(oo[0].getCount(), RawOreMachines.batch(oo[0].getCount())), ro[0].getCount(), w + ": TR Grinder output");
                        }
                    }
                }
                if (Loader.isModLoaded("enderio")) {
                    Class<?> mgrC = Class.forName("crazypants.enderio.base.recipe.sagmill.SagMillRecipeManager");
                    Object mgr = invoke(mgrC, "getInstance");
                    Object ignore = stat("crazypants.enderio.base.recipe.RecipeLevel", "IGNORE");
                    Object or = invoke(mgr, "getRecipeForInput", ignore, ore);
                    Object rr = invoke(mgr, "getRecipeForInput", ignore, new ItemStack(m.raw()));
                    if (or != null) {
                        c.ok(rr != null && rr != or, w + ": Ender IO's SAG Mill finds a raw ore recipe of its own");
                        if (rr != null) {
                            ItemStack first = (ItemStack) invoke(((Object[]) invoke(or, "getOutputs"))[0], "getOutput");
                            double mean = sagMean(rr, first), oreMean = sagMean(or, first);
                            CavesAndCliffsBackport.LOGGER.info("RAWMACHINES EIO sag {}: 1 ore -> {}, 1 raw -> {} on average", w, oreMean, mean);
                            c.ok(Math.abs(mean - oreMean * RawOreMachines.factor()) < 1e-3, w + ": EIO SAG Mill, " + mean + " per raw ore against " + oreMean);
                        }
                    }
                }
            } catch (Exception e) {
                c.fail(w + ": " + e);
                CavesAndCliffsBackport.LOGGER.error("RAWMACHINES " + w, e);
            }
        }
        List<ItemStack> unused = OreDictionary.getOres("oreTin", false);
        c.ok(unused != null, "ore dictionary readable");
    }

    /** The average count of a crusher recipe's main output, its chance outputs of the same dust included. */
    private static double crusherMean(Object r) throws Exception {
        ItemStack prim = (ItemStack) field(r, "output");
        float[] ch = (float[]) field(r, "secondaryChance");
        ItemStack[] so = (ItemStack[]) field(r, "secondaryOutput");
        double mean = prim.getCount();
        for (int i = 0; ch != null && so != null && i < ch.length && i < so.length; i++) {
            if (so[i].getItem() == prim.getItem() && so[i].getMetadata() == prim.getMetadata()) {
                mean += ch[i] * so[i].getCount();
            }
        }
        return mean;
    }

    private static double sagMean(Object r, ItemStack first) throws Exception {
        double mean = 0;
        for (Object o : (Object[]) invoke(r, "getOutputs")) {
            ItemStack s = (ItemStack) invoke(o, "getOutput");
            if (s.getItem() == first.getItem() && s.getMetadata() == first.getMetadata()) {
                mean += s.getCount() * Math.min(1.0F, (Float) invoke(o, "getChance"));
            }
        }
        return mean;
    }

    private static void log(String machine, String metal, ItemStack ore, int oreOut, int rawIn, int rawOut) {
        CavesAndCliffsBackport.LOGGER.info("RAWMACHINES {} {}: 1 ore -> {}, {} raw -> {}", machine, metal, oreOut, rawIn, rawOut);
    }
}
