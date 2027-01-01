package com.exiledradio.cavesandcliffsbackport.height.compat;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateLayer;
import com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres;
import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Called from HBM's Nuclear Tech's patched explosions ({@code height.asm.HbmPatches}), from its worker threads too.
 * Only worlds with extended chunks see other heights: a cubic world's columns keep 16 slots.
 */
public final class HbmHooks {

    private static final int ROWS = HeightLayout.EXTENDED_SECTIONS * 16;
    private static final String URANIUM = "oreUranium";

    private static final Map<IBlockState, IBlockState> PLAIN = new ConcurrentHashMap<IBlockState, IBlockState>();

    private HbmHooks() {
    }

    // ---------------------------------------------------------------------------------------------
    // The world's range

    public static int bottom(World world) {
        return Heights.isExtended(world) ? Heights.minY(world) : 0;
    }

    /** One above the highest block. */
    public static int ceiling(World world) {
        return Heights.isExtended(world) ? Heights.maxY(world) : 256;
    }

    public static int top(World world) {
        return ceiling(world) - 1;
    }

    public static int aboveBottom(World world) {
        return bottom(world) + 1;
    }

    public static int bottom(Entity entity) {
        return bottom(entity.world);
    }

    public static int ceiling(Entity entity) {
        return ceiling(entity.world);
    }

    public static int top(Entity entity) {
        return top(entity.world);
    }

    public static int aboveBottom(Entity entity) {
        return aboveBottom(entity.world);
    }

    /** HBM's rules protect the blocks at y 0 as the world's floor. */
    public static int fromBottom(int y, Entity entity) {
        return y - bottom(entity);
    }

    public static int bottom(ExtendedBlockStorage[] storages) {
        return extended(storages) ? HeightLayout.EXTENDED_MIN_Y : 0;
    }

    public static int top(ExtendedBlockStorage[] storages) {
        return (extended(storages) ? HeightLayout.EXTENDED_MAX_Y : 256) - 1;
    }

    private static boolean extended(ExtendedBlockStorage[] storages) {
        return storages.length == HeightLayout.EXTENDED_SECTIONS;
    }

    // ---------------------------------------------------------------------------------------------
    // Rows (a column's blocks in the order of the storage slots) and the slots above and below each other

    public static int row(int y) {
        return y >= 0 ? y : y + ROWS;
    }

    public static int rowY(int row) {
        return row < HeightLayout.EXTENDED_MAX_Y ? row : row - ROWS;
    }

    public static boolean hasBelow(int slot, ExtendedBlockStorage[] storages) {
        return slot != (extended(storages) ? HeightLayout.FIRST_LOW_SLOT : 0);
    }

    public static int below(int slot) {
        return slot == 0 ? HeightLayout.EXTENDED_SECTIONS - 1 : slot - 1;
    }

    /** For a compare with the top section: under it when the slot has one above. */
    public static int underTop(int slot, ExtendedBlockStorage[] storages) {
        return slot == (extended(storages) ? HeightLayout.FIRST_LOW_SLOT : storages.length) - 1 ? Integer.MAX_VALUE : -1;
    }

    public static int above(int slot) {
        return slot == HeightLayout.EXTENDED_SECTIONS - 1 ? 0 : slot + 1;
    }

    // ---------------------------------------------------------------------------------------------
    // The blocks HBM's rules know

    /**
     * The ore a deepslate ore came from, so that fallout treats both the same. Any mod's uranium ore is HBM's here:
     * which mod's uranium a pack generates is not the player's choice.
     */
    public static IBlockState plainOre(IBlockState state) {
        IBlockState plain = PLAIN.get(state);
        if (plain == null) {
            plain = uranium(original(state));
            PLAIN.put(state, plain);
        }
        return plain;
    }

    /** As {@link #plainOre}, and stone for deepslate: the older editions list the rocks they change. */
    public static IBlockState plainBlock(IBlockState state) {
        return DeepslateContent.enabled() && state.getBlock() == DeepslateContent.deepslate ? Blocks.STONE.getDefaultState()
                : plainOre(state);
    }

    private static IBlockState original(IBlockState state) {
        ModdedOres.Form form = ModdedOres.form(state.getBlock());
        if (form != null) {
            return form.original;
        }
        IBlockState stone = StoneOres.BY_DEEPSLATE.get(state);
        return stone == null ? state : stone;
    }

    private static IBlockState uranium(IBlockState ore) {
        ResourceLocation name = ore.getBlock().getRegistryName();
        Block hbm = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hbm", "ore_uranium"));
        if (name == null || "hbm".equals(name.getNamespace()) || hbm == null || hbm == Blocks.AIR) {
            return ore;
        }
        ItemStack stack = new ItemStack(ore.getBlock(), 1, ore.getBlock().damageDropped(ore));
        if (stack.isEmpty()) {
            return ore;
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            if (URANIUM.equals(OreDictionary.getOreName(id))) {
                return hbm.getDefaultState();
            }
        }
        return ore;
    }

    /** Built on first use, by one thread: an explosion comes long after the ores are known. */
    private static final class StoneOres {
        static final Map<IBlockState, IBlockState> BY_DEEPSLATE = new HashMap<IBlockState, IBlockState>();

        static {
            for (Map.Entry<IBlockState, IBlockState> e : DeepslateLayer.oreTwins().entrySet()) {
                BY_DEEPSLATE.put(e.getValue(), e.getKey());
            }
        }
    }
}
