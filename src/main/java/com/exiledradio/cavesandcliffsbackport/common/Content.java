package com.exiledradio.cavesandcliffsbackport.common;

import com.exiledradio.backportcore.compat.Composting;
import com.exiledradio.backportcore.creative.CreativePlacement;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The one way every stream names and registers its blocks and items.
 *
 * <p>Going through here means a block always gets its translation key, vanilla creative tab and harvest tool
 * the same way, and the client always gets a model request for every item: {@code client.ClientSetup}
 * registers every entry in {@link #itemModels()} and nothing else, so an item can never end up
 * without a model because a stream forgot its client class. It holds names only, never client types,
 * so the server loads it safely.
 *
 * <p>A stream keeps the blocks it registers in its own fields; this class only records what the client
 * and the self-test need.
 */
public final class Content {

    /**
     * Items this mod makes compostable, for Village &amp; Pillage's composter: asked for while items register, handed
     * over from init (Backport Core's {@code compat.Composting}, Core 1.6.0).
     */
    public static final Composting COMPOST =
            new Composting(CavesAndCliffsBackport.LOGGER);

    /** item -> (metadata -> model name under this mod's {@code models/item/}), in registration order */
    private static final Map<Item, Map<Integer, String>> ITEM_MODELS = new LinkedHashMap<Item, Map<Integer, String>>();

    /** Every block registered through here, for the blockstate check. */
    private static final List<Block> BLOCKS = new ArrayList<Block>();

    private Content() {
    }

    public static ResourceLocation id(String name) {
        return new ResourceLocation(CavesAndCliffsBackport.MOD_ID, name);
    }

    /**
     * Names and registers a block. Its item, if it has one, is registered separately with
     * {@link #registerBlockItem} in the item event.
     *
     * @param tool the harvest tool ("axe", "pickaxe", "shovel"), or null for none
     */
    public static <B extends Block> B block(IForgeRegistry<Block> registry, String name, B block, @Nullable String tool) {
        block.setRegistryName(id(name));
        block.setTranslationKey(CavesAndCliffsBackport.MOD_ID + "." + name);
        if (tool != null) {
            block.setHarvestLevel(tool, 0);
        }
        registry.register(block);
        BLOCKS.add(block);
        return block;
    }

    /** Registers a plain {@link ItemBlock} for a block, with its model at metadata 0. */
    public static ItemBlock registerBlockItem(IForgeRegistry<Item> registry, Block block) {
        ItemBlock item = new ItemBlock(block);
        return blockItem(registry, block, item);
    }

    /** Registers a given item for a block, under the block's name, with its model at metadata 0. */
    public static <I extends Item> I blockItem(IForgeRegistry<Item> registry, Block block, I item) {
        item.setRegistryName(block.getRegistryName());
        // In vanilla's tab, next to the vanilla block of the same name (Backport Core's creative placement).
        // Only a block with an item is placed: one without has no place in the creative menu. An ItemBlock
        // shows its block's tab; another item (a door's) has its own.
        if (item instanceof ItemBlock) {
            CreativePlacement.place(block);
        } else {
            CreativePlacement.place(item);
        }
        registry.register(item);
        model(item, 0, block.getRegistryName().getPath());
        return item;
    }

    /** Names and registers an item, with its model at metadata 0. */
    public static <I extends Item> I item(IForgeRegistry<Item> registry, String name, I item) {
        item.setRegistryName(id(name));
        item.setTranslationKey(CavesAndCliffsBackport.MOD_ID + "." + name);
        CreativePlacement.place(item);
        registry.register(item);
        model(item, 0, name);
        return item;
    }

    /** Asks the client for one more model: {@code models/item/<model>.json} for this metadata. */
    public static void model(Item item, int meta, String model) {
        Map<Integer, String> metas = ITEM_MODELS.get(item);
        if (metas == null) {
            metas = new LinkedHashMap<Integer, String>();
            ITEM_MODELS.put(item, metas);
        }
        metas.put(meta, model);
    }

    /** @return every item model request, for the client and the self-test */
    public static Map<Item, Map<Integer, String>> itemModels() {
        return Collections.unmodifiableMap(ITEM_MODELS);
    }

    /** @return every block registered through here */
    public static List<Block> blocks() {
        return Collections.unmodifiableList(BLOCKS);
    }

    /** Blocks drawn from a multipart-only blockstate: every state maps to the one model name "multipart". */
    private static final List<Block> MULTIPART = new ArrayList<Block>();

    /**
     * Declares that a block's blockstate file is multipart-only.
     *
     * <p>The client then maps every state to one model name instead of one per state - the parts are
     * picked from the state when drawn, so nothing is lost, and a block whose states multiply (water's
     * LEVEL alone is 16) never asks the model loader for thousands of identical models.
     * Blocks whose states multiply must use this.
     */
    public static void multipart(Block block) {
        MULTIPART.add(block);
    }

    public static List<Block> multipartBlocks() {
        return Collections.unmodifiableList(MULTIPART);
    }
}
