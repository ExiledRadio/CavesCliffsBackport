package com.exiledradio.cavesandcliffsbackport.compat.lostcities;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain;

import mcjty.lostcities.dimensions.world.LostCityChunkGenerator;
import mcjty.lostcities.dimensions.world.LostWorldType;

import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeProvider;
import net.minecraft.world.gen.IChunkGenerator;

/**
 * {@code lc_cavescliffs}: a Lost Cities world type (its profiles, its Customize screen, its spawn rules) whose chunk
 * generator is the 1.18 one, with Lost Cities' builder over it ({@link LostCitiesOverlay}). Height: the world runs
 * from y -64 to 319 as a Caves &amp; Cliffs world ({@code height.HeightContent#isModernType}).
 */
final class LostCitiesWorldType extends LostWorldType {

    LostCitiesWorldType(String name) {
        super(name);
    }

    @Override
    public IChunkGenerator getChunkGenerator(World world, String generatorOptions) {
        ModernGenerator modern = ModernTerrain.generator(world);
        if (modern == null) {
            // Not a world with the 1.18 terrain (another dimension of this type, or one made before it): Lost Cities'
            // own generator, as its lostcities type.
            if (world.provider.getDimension() == 0) {
                CavesAndCliffsBackport.LOGGER.warn("Lost Cities: this {} world has no 1.18 terrain; Lost Cities makes its own.",
                        LostCitiesCompat.NAME);
            }
            return super.getChunkGenerator(world, generatorOptions);
        }
        if (!(modern.overlay() instanceof LostCitiesOverlay)) {
            LostCitiesOverlay overlay = new LostCitiesOverlay(world, modern);
            overlay.cities(new LostCityChunkGenerator(world, overlay));
            modern.overlay(overlay);
        }
        return modern;
    }

    @Override
    protected BiomeProvider getInternalBiomeProvider(World world) {
        BiomeProvider modern = ModernTerrain.biomeProvider(world);
        return modern != null ? modern : super.getInternalBiomeProvider(world);
    }
}
