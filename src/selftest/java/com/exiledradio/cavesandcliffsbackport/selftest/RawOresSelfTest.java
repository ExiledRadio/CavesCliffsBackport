package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.copper.CopperContent;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres;
import com.exiledradio.cavesandcliffsbackport.deepslate.ModdedRawOres;
import com.exiledradio.cavesandcliffsbackport.deepslate.RawOreMachines;
import com.exiledradio.cavesandcliffsbackport.deepslate.RawOreNames;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

import java.util.List;

/**
 * Raw ores for other mods' metal ores ({@link ModdedRawOres}), on {@link StandInOres}' tin ore (oreTin, ingotTin):
 * every built-in metal is registered, only tin (and this mod's own iron, gold and copper) is active; ore dictionary
 * names, ore names first in their lists; smelting into one ingot with the ore's experience; the 9-to-1 recipes; the
 * stone ore and its deepslate form drop raw tin with 1.17's Fortune, Silk Touch and the setting keep the ore; the
 * stand-in copper ore drops this mod's raw copper; the raw block's harvest level; names; the machine yield numbers.
 */
public final class RawOresSelfTest implements SelfTest {

    @Override
    public String name() {
        return "rawores";
    }

    private static BlockPos at;

    private static List<ItemStack> harvest(Check c, IBlockState st, Item drop, int meta, int fortune, boolean silk) {
        NonNullList<ItemStack> drops = NonNullList.create();
        drops.add(new ItemStack(drop, 1, meta));
        ForgeEventFactory.fireBlockHarvesting(drops, c.world, at, st, fortune, 1.0F, silk, null);
        return drops;
    }

    private static int count(List<ItemStack> l, Item i) {
        int n = 0;
        for (ItemStack s : l) {
            if (s.getItem() == i) {
                n += s.getCount();
            }
        }
        return n;
    }

    @Override
    public void run(Check c) {
        at = c.area();
        c.ok(ModdedRawOres.enabled(), "deepslate.moddedRawOres is on by default");
        c.ok(ModConfig.deepslate.moddedRawOreDrops, "deepslate.moddedRawOreDrops is on by default");
        c.eq(ModConfig.RawOreYield.REDUCED, ModConfig.deepslate.rawOreMachineYield, "rawOreMachineYield is REDUCED by default");

        // Registration: every built-in metal, the same in every game.
        for (String n : new String[] {"tin", "silver", "lead", "aluminum", "uranium", "osmium", "cold_iron"}) {
            Item raw = ForgeRegistries.ITEMS.getValue(new ResourceLocation(CavesAndCliffsBackport.MOD_ID, "raw_" + n));
            Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(CavesAndCliffsBackport.MOD_ID, "raw_" + n + "_block"));
            c.ok(raw != null && raw != net.minecraft.init.Items.AIR, "raw_" + n + " is registered");
            c.ok(block != null && block != Blocks.AIR, "raw_" + n + "_block is registered");
        }
        ModdedRawOres.Metal tin = ModdedRawOres.metal("Tin");
        ModdedRawOres.Metal lead = ModdedRawOres.metal("Lead");
        ModdedRawOres.Metal iron = ModdedRawOres.metal("Iron");
        ModdedRawOres.Metal copper = ModdedRawOres.metal("Copper");
        if (tin == null || lead == null || iron == null || copper == null) {
            c.fail("missing metals: tin " + tin + ", lead " + lead + ", iron " + iron + ", copper " + copper);
            return;
        }
        c.ok(ModdedRawOres.metal("Aluminium") == ModdedRawOres.metal("Aluminum"), "aluminium is aluminum");
        c.ok(tin.active(), "tin is active: the stand-in tin ore is oreTin and smelts");
        c.ok(!lead.active(), "lead is not: no lead ore in this game");
        c.ok(iron.own() && iron.raw() == DeepslateContent.rawIron && iron.active(), "iron uses this mod's raw iron");
        c.ok(copper.own() == CopperContent.enabled() && (!CopperContent.enabled() || copper.raw() == CopperContent.rawCopper),
                "copper uses this mod's raw copper");
        c.eq(1, tin.raw().getCreativeTabs().length, "raw tin is in a creative tab");
        c.eq(0, lead.raw().getCreativeTabs().length, "raw lead is in none (so JEI leaves it out)");
        c.eq(0, Item.getItemFromBlock(lead.block()).getCreativeTabs().length, "the raw lead block is in none");
        c.ok(tin.mods().contains(StandInOres.NS), "tin's ores are the stand-in mod's: " + tin.mods());

        // Ore dictionary.
        ItemStack rawTin = new ItemStack(tin.raw());
        c.ok(has("rawTin", rawTin), "raw tin is rawTin");
        c.ok(has("blockRawTin", new ItemStack(tin.block())), "its block is blockRawTin");
        c.ok(RawOreNames.allowed(), "ore* names are on (no listed mod is installed)");
        c.ok(has("oreTin", rawTin), "raw tin is oreTin too, so machines take it");
        c.ok(has("oreIron", new ItemStack(DeepslateContent.rawIron)), "raw iron is oreIron too (the raw iron fix)");
        c.ok(has("rawAluminium", new ItemStack(ModdedRawOres.metal("Aluminum").raw())), "raw aluminum is rawAluminium too");
        List<ItemStack> oreTin = OreDictionary.getOres("oreTin", false);
        c.ok(!oreTin.isEmpty() && oreTin.get(0).getItem() != tin.raw(), "oreTin's first entry is an ore, not the raw ore: " + oreTin);
        c.ok(!has("oreTin", new ItemStack(lead.raw())), "an inactive raw ore has no ore name");

        // Smelting and crafting.
        FurnaceRecipes f = FurnaceRecipes.instance();
        ItemStack ingot = f.getSmeltingResult(rawTin);
        c.ok(ingot.getItem() == StandInOres.tinIngot && ingot.getCount() == 1, "raw tin smelts into one tin ingot: " + ingot);
        c.eq(0.6F, f.getSmeltingExperience(ingot), "with the ore's experience");
        ItemStack r = rawTin.copy();
        Crafting.expect(c, Crafting.grid(3, 3, r, r, r, r, r, r, r, r, r), new ItemStack(tin.block()), "9 raw tin");
        Crafting.expect(c, Crafting.grid(1, 1, new ItemStack(tin.block())), new ItemStack(tin.raw(), 9), "a raw tin block");
        c.eq(2, tin.block().getHarvestLevel(tin.block().getDefaultState()), "the raw tin block's harvest level is the ore's");

        // Drops: the stone ore and its form.
        IBlockState ore = StandInOres.tinOre.getDefaultState();
        Item oreItem = Item.getItemFromBlock(StandInOres.tinOre);
        List<ItemStack> d = harvest(c, ore, oreItem, 0, 0, false);
        c.ok(count(d, tin.raw()) == 1 && count(d, oreItem) == 0, "tin ore drops one raw tin: " + d);
        d = harvest(c, ore, oreItem, 0, 0, true);
        c.ok(count(d, oreItem) == 1 && count(d, tin.raw()) == 0, "with Silk Touch, the ore: " + d);
        int total = 0, most = 0;
        for (long seed = 1; seed <= 400; seed++) {
            c.world.rand.setSeed(seed);
            int n = count(harvest(c, ore, oreItem, 0, 3, false), tin.raw());
            total += n;
            most = Math.max(most, n);
        }
        // 1.17's ore Fortune III: 1, 1, 2, 3, 4 with weights 2,1,1,1 over 5 -> 2.2 on average.
        c.ok(Math.abs(total / 400.0 - 2.2) < 0.25 && most == 4, "Fortune III: about 2.2 raw tin on average, at most 4: " + total / 400.0 + ", " + most);
        ModdedOres.Form form = null;
        for (ModdedOres.Form fm : ModdedOres.forms()) {
            if (fm.original.getBlock() == StandInOres.tinOre) {
                form = fm;
            }
        }
        if (c.ok(form != null && form.confirmed(), "the tin ore has a deepslate form")) {
            d = harvest(c, form.block().getDefaultState(), form.item(), 0, 0, false);
            c.ok(count(d, tin.raw()) == 1, "the deepslate form drops raw tin too: " + d);
        }
        // A pack's own deepslate ores, which drop themselves (Dregora's, made with ContentTweaker).
        IBlockState packTin = StandInOres.deepslateOre.getDefaultState();
        Item packTinItem = Item.getItemFromBlock(StandInOres.deepslateOre);
        c.ok(form != null && ModdedOres.deepslateForm(ore).getBlock() == StandInOres.deepslateOre, "deepslate gets the pack's deepslate tin ore");
        d = harvest(c, packTin, packTinItem, 0, 0, false);
        c.ok(count(d, tin.raw()) == 1 && count(d, packTinItem) == 0, "which drops raw tin: " + d);
        d = harvest(c, packTin, packTinItem, 0, 0, true);
        c.ok(count(d, packTinItem) == 1 && count(d, tin.raw()) == 0, "with Silk Touch, itself: " + d);
        d = harvest(c, packTin, tin.raw(), 0, 0, false);
        c.ok(d.size() == 1 && count(d, tin.raw()) == 1, "one with a drop of its own keeps just that: " + d);
        IBlockState packDiamond = StandInOres.deepslateDiamond.getDefaultState();
        Item packDiamondItem = Item.getItemFromBlock(StandInOres.deepslateDiamond);
        d = harvest(c, packDiamond, packDiamondItem, 0, 0, false);
        c.ok(count(d, net.minecraft.init.Items.DIAMOND) == 1 && count(d, packDiamondItem) == 0, "the pack's deepslate diamond ore drops a diamond: " + d);
        IBlockState cu = StandInOres.copperOre.getDefaultState();
        d = harvest(c, cu, Item.getItemFromBlock(StandInOres.copperOre), 0, 0, false);
        c.ok(count(d, copper.raw()) == 1, "another mod's copper ore drops raw copper: " + d);
        boolean was = ModConfig.deepslate.moddedRawOreDrops;
        ModConfig.deepslate.moddedRawOreDrops = false;
        try {
            d = harvest(c, ore, oreItem, 0, 0, false);
            c.ok(count(d, oreItem) == 1, "moddedRawOreDrops off: the ore drops itself: " + d);
        } finally {
            ModConfig.deepslate.moddedRawOreDrops = was;
        }
        d = harvest(c, StandInOres.gemOre.getDefaultState(), net.minecraft.init.Items.QUARTZ, 0, 0, false);
        c.ok(count(d, net.minecraft.init.Items.QUARTZ) == 1, "a gem ore keeps its drop: " + d);

        // Names.
        c.eq("Raw Tin", rawTin.getDisplayName(), "raw tin's name");
        c.eq("Block of Raw Tin", new ItemStack(tin.block()).getDisplayName(), "its block's name");

        // Machine yield arithmetic (REDUCED): two thirds, in current Mekanism's batches.
        c.ok(ModdedRawOres.report().toString().contains("Tin"), "the report lists tin: " + ModdedRawOres.report());
        c.eq(3, RawOreMachines.batch(2), "an ore's 2 dust: a batch of 3 raw ores");
        c.eq(4, RawOreMachines.scaled(2, 3), "which makes 4 (Mekanism: 3 raw -> 4 dust)");
        c.eq(1, RawOreMachines.batch(3), "an ore's 3 clumps: one raw ore");
        c.eq(2, RawOreMachines.scaled(3, 1), "makes 2 (Mekanism: 1 raw -> 2 clumps)");
        c.eq(3, RawOreMachines.batch(4), "an ore's 4 shards: 3 raw ores");
        c.eq(8, RawOreMachines.scaled(4, 3), "make 8 (Mekanism: 3 raw -> 8 shards)");
        c.eq(3, RawOreMachines.batch(1000), "an ore's 1000 mB of slurry: 3 raw ores");
        c.eq(2000, RawOreMachines.scaled(1000, 3), "make 2000 mB (Mekanism: 3 raw -> 2000 mB)");
        c.eq(1, RawOreMachines.batch(360), "NuclearCraft's 360 mB: one raw ore");
        c.eq(240, RawOreMachines.scaled(360, 1), "makes 240 mB");
    }

    private static boolean has(String name, ItemStack stack) {
        for (ItemStack s : OreDictionary.getOres(name, false)) {
            if (s.getItem() == stack.getItem() && (s.getMetadata() == stack.getMetadata() || s.getMetadata() == OreDictionary.WILDCARD_VALUE)) {
                return true;
            }
        }
        return false;
    }
}
