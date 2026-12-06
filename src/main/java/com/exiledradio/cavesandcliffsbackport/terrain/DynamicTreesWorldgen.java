package com.exiledradio.cavesandcliffsbackport.terrain;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Random;

/**
 * Whether Dynamic Trees' world generator grows trees in a biome, read from its biome database by reflection (Backport
 * Core's link answers only whether it cancels 1.12's trees there). Dynamic Trees' generator does not look at
 * {@code cancelvanilla}: it grows a tree wherever the biome's species selector picks a valid species and the density
 * is above zero, so those are what this asks.
 */
final class DynamicTreesWorldgen {

    private static boolean failed;

    private DynamicTreesWorldgen() {
    }

    /** False without Dynamic Trees, where its world generation is off or the dimension blacklisted, or on any error. */
    static boolean growsTrees(World world, Biome biome) {
        if (failed || world == null || world.isRemote || biome == null) {
            return false;
        }
        try {
            Class<?> configs = Class.forName("com.ferreusveritas.dynamictrees.ModConfigs");
            if (!configs.getField("worldGen").getBoolean(null)) {
                return false;
            }
            int dim = world.provider.getDimension();
            if (((Collection<?>) configs.getField("dimensionBlacklist").get(null)).contains(dim)) {
                return false;
            }
            Class<?> generatorClass = Class.forName("com.ferreusveritas.dynamictrees.worldgen.TreeGenerator");
            Object generator = generatorClass.getMethod("getTreeGenerator").invoke(null);
            Object db = generatorClass.getMethod("getBiomeDataBase", int.class).invoke(generator, dim);
            Field blacklisted = generatorClass.getField("DIMENSIONBLACKLISTED");
            if (db == null || db == blacklisted.get(null)) {
                return false;
            }
            Object entry = db.getClass().getMethod("getEntry", Biome.class).invoke(db, biome);
            Object species = entry.getClass().getMethod("getSpeciesSelector").invoke(entry);
            Object density = entry.getClass().getMethod("getDensitySelector").invoke(entry);
            String selectors = "com.ferreusveritas.dynamictrees.api.worldgen.BiomePropertySelectors$";
            Method pick = Class.forName(selectors + "ISpeciesSelector")
                    .getMethod("getSpecies", BlockPos.class, IBlockState.class, Random.class);
            Method dense = Class.forName(selectors + "IDensitySelector").getMethod("getDensity", Random.class, double.class);
            Class<?> selection = Class.forName(selectors + "SpeciesSelection");
            Method handled = selection.getMethod("isHandled"), picked = selection.getMethod("getSpecies");
            Method valid = Class.forName("com.ferreusveritas.dynamictrees.trees.Species").getMethod("isValid");
            Random random = new Random(Biome.getIdForBiome(biome));
            IBlockState grass = Blocks.GRASS.getDefaultState();
            boolean picks = false;
            for (int i = 0; i < 32 && !picks; i++) {
                Object chosen = pick.invoke(species, BlockPos.ORIGIN, grass, random);
                if (chosen == null || !(Boolean) handled.invoke(chosen)) {
                    continue;
                }
                Object s = picked.invoke(chosen);
                picks = s != null && (Boolean) valid.invoke(s);
            }
            if (!picks) {
                return false;
            }
            for (int i = 0; i < 32; i++) {
                if (((Number) dense.invoke(density, random, random.nextDouble() * 2 - 1)).doubleValue() > 0) {
                    return true;
                }
            }
            return false;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            failed = true;
            CavesAndCliffsBackport.LOGGER.warn("Could not read Dynamic Trees' biome database; the 1.18 trees follow only "
                    + "its cancelvanilla rules.", e);
            return false;
        }
    }
}
