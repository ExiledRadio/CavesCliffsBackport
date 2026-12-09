package com.exiledradio.cavesandcliffsbackport.height.compat;

import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.terrain.StateMap;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Botania r1.10-364's Orechid in deepslate, as Botania does from 1.18: deepslate becomes deepslate ores, with Botania's
 * own deepslate weights (iron 250, gold 125, lapis 175, redstone 150, diamond 100, copper 75, coal 75, emerald 50).
 * Called from the patched {@code SubTileOrechid} ({@code height.asm.ModCompatPatches.BotaniaOrechidPatch}). The Orechid
 * Ignem (a subclass) is left as it is: the hooks only act for the Orechid itself.
 */
public final class BotaniaHooks {

    private static final String ORECHID = "vazkii.botania.common.block.subtile.functional.SubTileOrechid";
    private static final String[] ORES = {"iron", "gold", "lapis", "redstone", "diamond", "copper", "coal", "emerald"};
    private static final int[] WEIGHTS = {250, 125, 175, 150, 100, 75, 75, 50};

    private static List<Block> blocks;
    private static List<Integer> weights;
    private static int total;

    private BotaniaHooks() {
    }

    private static synchronized void pool() {
        if (blocks != null) {
            return;
        }
        List<Block> b = new ArrayList<Block>();
        List<Integer> w = new ArrayList<Integer>();
        int sum = 0;
        if (DeepslateContent.host() != null) {
            for (int i = 0; i < ORES.length; i++) {
                Block ore = StateMap.modernBlock("deepslate_" + ORES[i] + "_ore");
                if (ore != null && Item.getItemFromBlock(ore) != net.minecraft.init.Items.AIR) {
                    b.add(ore);
                    w.add(WEIGHTS[i]);
                    sum += WEIGHTS[i];
                }
            }
        }
        weights = w;
        total = sum;
        blocks = b;
    }

    private static boolean isOrechid(Object subTile) {
        return subTile != null && ORECHID.equals(subTile.getClass().getName());
    }

    private static boolean isDeepslate(IBlockState state) {
        Block host = DeepslateContent.host();
        return host != null && state.getBlock() == host;
    }

    /** {@code getCoordsToPut}: the Orechid also takes deepslate, while there are deepslate ores to make. */
    public static boolean orechidMatch(boolean matched, Object subTile, IBlockState state) {
        if (matched || !isOrechid(subTile) || !isDeepslate(state)) {
            return matched;
        }
        pool();
        return total > 0;
    }

    /** {@code onUpdate}: the ore to put at {@code pos}: a deepslate ore where the block there is deepslate. */
    public static ItemStack orechidOre(ItemStack chosen, Object subTile, World world, BlockPos pos) {
        if (!isOrechid(subTile) || world == null || !isDeepslate(world.getBlockState(pos))) {
            return chosen;
        }
        pool();
        if (total <= 0) {
            return chosen;
        }
        Random rand = world.rand;
        int roll = rand.nextInt(total);
        for (int i = 0; i < blocks.size(); i++) {
            roll -= weights.get(i);
            if (roll < 0) {
                return new ItemStack(blocks.get(i));
            }
        }
        return chosen;
    }
}
