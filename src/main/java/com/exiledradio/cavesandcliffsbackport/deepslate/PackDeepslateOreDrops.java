package com.exiledradio.cavesandcliffsbackport.deepslate;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A pack's own deepslate ores (RLCraft Dregora's {@code contenttweaker:deepslate_iron_ore}), which
 * {@code deepslate.moddedOresUseExisting} places in deepslate: made with ContentTweaker they drop themselves. They drop
 * what the Caves & Cliffs ore of that name does: the raw ore, or vanilla's coal, redstone, lapis, emerald or diamond with
 * its Fortune and experience. Only a block that drops itself is changed; Silk Touch keeps the block. Setting: {@code
 * deepslate.moddedRawOreDrops} (and {@code rawOreDrops} for iron and gold).
 */
@Mod.EventBusSubscriber(modid = CavesAndCliffsBackport.MOD_ID)
public final class PackDeepslateOreDrops {

    /** Each block and its metal or gem in snake case. Set once, at load-complete. */
    private static volatile Map<Block, String> ores = new IdentityHashMap<Block, String>();

    private PackDeepslateOreDrops() {
    }

    /** deepslate_lead_ore, lead_deepslate_ore or deepslate_ore_lead: lead, else null. */
    static String oreOf(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        String[][] shapes = {{"deepslate_ore_", ""}, {"deepslate_", "_ore"}, {"", "_deepslate_ore"}};
        for (String[] s : shapes) {
            if (p.startsWith(s[0]) && p.endsWith(s[1]) && p.length() > s[0].length() + s[1].length()) {
                return p.substring(s[0].length(), p.length() - s[1].length());
            }
        }
        return null;
    }

    static void find() {
        Map<Block, String> found = new IdentityHashMap<Block, String>();
        List<String> names = new ArrayList<String>();
        for (Block b : ForgeRegistries.BLOCKS.getValuesCollection()) {
            ResourceLocation n = b.getRegistryName();
            if (n == null || ModdedOres.familyNamespace(n.getNamespace()) || b instanceof BlockModdedDeepslateOre) {
                continue;
            }
            String ore = oreOf(n.getPath());
            if (ore != null && (gem(ore) != null || metal(ore) != null)) {
                found.put(b, ore);
                names.add(n.toString());
            }
        }
        ores = found;
        if (!names.isEmpty()) {
            MinecraftForge.EVENT_BUS.register(new AfterOthers());
            CavesAndCliffsBackport.LOGGER.info("Other mods' and the pack's own deepslate ores that drop as ours do: {}", names);
        }
    }

    private static Block gem(String ore) {
        switch (ore) {
            case "coal": return Blocks.COAL_ORE;
            case "redstone": return Blocks.REDSTONE_ORE;
            case "lapis": return Blocks.LAPIS_ORE;
            case "emerald": return Blocks.EMERALD_ORE;
            case "diamond": return Blocks.DIAMOND_ORE;
            default: return null;
        }
    }

    /** The raw metal of lead or cold_iron, when an ore of it drops one in this game. */
    private static ModdedRawOres.Metal metal(String ore) {
        StringBuilder camel = new StringBuilder();
        for (String word : ore.split("_")) {
            if (!word.isEmpty()) {
                camel.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        ModdedRawOres.Metal m = ModdedRawOres.metal(camel.toString());
        return m != null && m.active() && m.raw() != null ? m : null;
    }

    private static boolean on(String ore) {
        return ore != null && ModConfig.deepslate.moddedRawOreDrops
                && (ModConfig.deepslate.rawOreDrops || !"iron".equals(ore) && !"gold".equals(ore));
    }

    /** Early, so mods that smelt or multiply drops get the raw ore. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void harvest(BlockEvent.HarvestDropsEvent event) {
        dropAsOurs(event);
    }

    /**
     * Again at the very end: EagleMixins clears the drops of Dregora's own ores at the lowest priority and puts the
     * block back. Forge calls listeners of one priority in the order they registered, so this one registers last.
     */
    public static final class AfterOthers {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void harvest(BlockEvent.HarvestDropsEvent event) {
            dropAsOurs(event);
        }
    }

    private static void dropAsOurs(BlockEvent.HarvestDropsEvent event) {
        Block block = event.getState().getBlock();
        String ore = ores.get(block);
        if (!on(ore) || event.isSilkTouching()) {
            return;
        }
        Item self = Item.getItemFromBlock(block);
        // Only the block itself is replaced, so other drops stay, and a block with drops of its own is left alone.
        if (self == Items.AIR || !event.getDrops().removeIf(s -> s.getItem() == self)) {
            return;
        }
        Block gem = gem(ore);
        if (gem != null) {
            NonNullList<ItemStack> drops = NonNullList.create();
            gem.getDrops(drops, event.getWorld(), event.getPos(), gem.getDefaultState(), event.getFortuneLevel());
            event.getDrops().addAll(drops);
            return;
        }
        ModdedRawOres.Metal m = metal(ore);
        event.getDrops().add(m == null ? new ItemStack(self) : new ItemStack(m.raw(), ModdedRawOres.fortune(event.getWorld().rand, event.getFortuneLevel())));
    }

    /** The gems' experience, which a block that drops itself has none of. */
    @SubscribeEvent
    public static void experience(BlockEvent.BreakEvent event) {
        IBlockState state = event.getState();
        String ore = ores.get(state.getBlock());
        Block gem = on(ore) ? gem(ore) : null;
        EntityPlayer player = event.getPlayer();
        if (gem == null || event.getExpToDrop() != 0 || player == null
                || !ForgeHooks.canHarvestBlock(state.getBlock(), player, event.getWorld(), event.getPos())
                || EnchantmentHelper.getEnchantmentLevel(Enchantments.SILK_TOUCH, player.getHeldItemMainhand()) > 0) {
            return;
        }
        int fortune = EnchantmentHelper.getEnchantmentLevel(Enchantments.FORTUNE, player.getHeldItemMainhand());
        event.setExpToDrop(gem.getExpDrop(gem.getDefaultState(), event.getWorld(), event.getPos(), fortune));
    }
}
