package com.exiledradio.cavesandcliffsbackport.compat.orestonevariants;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.common.Owners;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Which block of Ore Stone Variants 5.x is which ore in which stone.
 *
 * <p>That mod turns vanilla's ores off through Forge's ore events and generates its own: one block per ore and stone
 * (coal in stone, in granite, ...), at 1.12's heights. Without this, a world with 1.18 terrain had every ore twice. The
 * 1.18 terrain asks no ore event, so its ores stayed, and the mod's own came on top. {@code ores.OreHeights} then moved
 * half of those below y 0 as another mod's ores, where they showed stone or granite in the deepslate.
 *
 * <p>The mod registers its blocks after every other mod ({@code after:*}, lowest priority), so they never become
 * candidates for deepslate forms of their own. They need none: a variant's deepslate form is its ore's.
 *
 * <p>With {@code height.oreStoneVariants} on:
 * <ul>
 *   <li>the 1.18 terrain's ores and stones are the only ones, in its amounts and at its heights ({@link #replacesTerrain});</li>
 *   <li>an ore in granite, diorite, andesite, or any other stone the mod has a variant for, is that variant
 *       ({@link #in});</li>
 *   <li>in deepslate a variant is its ore's deepslate form, in Default worlds' deepslate layer too ({@link #ore});</li>
 *   <li>a variant that drops the ore block drops raw ore, as that ore does.</li>
 * </ul>
 */
public final class OreStoneVariants {

    private static final String VARIANT_CLASS = "com.personthecat.orestonevariants.blocks.BaseOreVariant";
    private static final String GENERATOR_CLASS = "com.personthecat.orestonevariants.world.OreGen";

    /** One of the mod's block states. */
    private static final class Variant {
        final IBlockState ore;
        final IBlockState stone;
        final boolean dense;

        Variant(IBlockState ore, IBlockState stone, boolean dense) {
            this.ore = ore;
            this.stone = stone;
            this.dense = dense;
        }
    }

    /** Every variant, and the plain and dense variant of each ore by its stone. Never changed once built. */
    private static final class Table {
        final Map<IBlockState, Variant> variants = new HashMap<>();
        final Map<IBlockState, Map<IBlockState, IBlockState>> plain = new HashMap<>();
        final Map<IBlockState, Map<IBlockState, IBlockState>> dense = new HashMap<>();
        /** The ores the 1.18 terrain places itself. */
        final Set<Block> terrainOres = new HashSet<>();
    }

    @Nullable
    private static volatile Table table;

    private OreStoneVariants() {
    }

    /** Whether the mod is installed, the setting is on and its blocks could be read. */
    public static boolean isActive() {
        return !table().variants.isEmpty();
    }

    /** The ore a variant stands for (coal ore for coal in granite), or null for any other block. */
    @Nullable
    public static IBlockState ore(IBlockState state) {
        Variant variant = table().variants.get(state);
        return variant == null ? null : variant.ore;
    }

    /** Whether the state is a dense variant, which gives more than its ore. */
    public static boolean isDense(IBlockState state) {
        Variant variant = table().variants.get(state);
        return variant != null && variant.dense;
    }

    /** The variant of an ore in a stone, or null where the mod has none. */
    @Nullable
    public static IBlockState in(IBlockState ore, IBlockState stone, boolean dense) {
        Table t = table();
        Map<IBlockState, IBlockState> byStone = (dense ? t.dense : t.plain).get(ore);
        return byStone == null ? null : byStone.get(stone);
    }

    /** Each variant in one of these stones and its ore, the dense ones left out. */
    public static Map<IBlockState, IBlockState> plainVariantsIn(Set<IBlockState> stones) {
        Map<IBlockState, IBlockState> found = new HashMap<>();
        for (Map.Entry<IBlockState, Variant> e : table().variants.entrySet()) {
            if (!e.getValue().dense && stones.contains(e.getValue().stone)) {
                found.put(e.getKey(), e.getValue().ore);
            }
        }
        return found;
    }

    /** Whether this is the mod's world generator. */
    public static boolean isGenerator(IWorldGenerator generator) {
        return GENERATOR_CLASS.equals(generator.getClass().getName());
    }

    /** Whether the mod's generator places something here that the 1.18 terrain has placed in its own amounts already. */
    public static boolean replacesTerrain(IBlockState state) {
        return isTerrainOre(state) || state.getBlock() == Blocks.STONE || state.getBlock() == Blocks.GRAVEL
                || state == Blocks.DIRT.getDefaultState();
    }

    /** Whether the state is a variant of an ore the 1.18 terrain places. */
    public static boolean isTerrainOre(IBlockState state) {
        Variant variant = table().variants.get(state);
        return variant != null && table().terrainOres.contains(variant.ore.getBlock());
    }

    private static Table table() {
        Table t = table;
        if (t == null) {
            synchronized (OreStoneVariants.class) {
                t = table;
                if (t == null) {
                    t = read();
                    table = t;
                }
            }
        }
        return t;
    }

    /** First asked for when a world generates or a block is mined, long after every block is registered. */
    private static Table read() {
        Table t = new Table();
        if (!Loader.isModLoaded("osv") || !ModConfig.height.oreStoneVariants) {
            return t;
        }
        try {
            Class<?> variantClass = Class.forName(VARIANT_CLASS);
            Field stoneField = variantClass.getField("bgBlock");
            Field propertiesField = variantClass.getField("properties");
            Field oreField = propertiesField.getType().getField("ore");
            Method lazyGet = oreField.getType().getMethod("get");
            Block deepslate = Owners.ourBlock("deepslate");
            for (Block block : ForgeRegistries.BLOCKS.getValuesCollection()) {
                if (!variantClass.isInstance(block)) {
                    continue;
                }
                IBlockState stone = (IBlockState) stoneField.get(block);
                IBlockState ore = (IBlockState) lazyGet.invoke(oreField.get(propertiesField.get(block)));
                if (stone.getBlock() == deepslate) {
                    // A player can add deepslate to the mod's list. Deepslate has this mod's ores.
                    continue;
                }
                add(t, block, ore, stone);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.warn("Ore Stone Variants: its blocks could not be read, so its ores generate beside "
                    + "the 1.18 terrain's. Turn off enableOSVOres and enableOSVStone in osv.cfg.", e);
            return new Table();
        }
        Collections.addAll(t.terrainOres, Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.GOLD_ORE, Blocks.REDSTONE_ORE, Blocks.LIT_REDSTONE_ORE,
                Blocks.DIAMOND_ORE, Blocks.LAPIS_ORE, Blocks.EMERALD_ORE);
        Block copper = Owners.ourBlock("copper_ore");
        if (copper != null) {
            t.terrainOres.add(copper);
        }
        CavesAndCliffsBackport.LOGGER.info("Ore Stone Variants: {} variants of {} ores stand in for the ores in their stones.",
                t.variants.size(), t.plain.size());
        return t;
    }

    private static void add(Table t, Block block, IBlockState ore, IBlockState stone) {
        // Metadata: for redstone bit 0 is lit and bit 1 dense, for the others bit 0 is dense. The property says which.
        for (IBlockState state : block.getBlockState().getValidStates()) {
            boolean dense = is(state, "dense");
            t.variants.put(state, new Variant(ore, stone, dense));
            if (!is(state, "lit")) {
                (dense ? t.dense : t.plain).computeIfAbsent(ore, o -> new HashMap<>()).put(stone, state);
            }
        }
    }

    private static boolean is(IBlockState state, String property) {
        return state.getProperties().entrySet().stream()
                .anyMatch(e -> e.getKey().getName().equals(property) && Boolean.TRUE.equals(e.getValue()));
    }
}
