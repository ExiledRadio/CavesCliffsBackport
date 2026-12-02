package com.exiledradio.cavesandcliffsbackport.terrain;

import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BiomeSource;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ColumnCache;

import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * {@code /locate biome} in the 1.18 terrain, through Backport Core's biome search: every biome as 26.x's
 * {@code findClosestBiome3d} finds it, the noise biome ({@code getNoiseBiome}) at each quart the search asks, so the
 * meadow, the grove, the slopes and peaks, the cave biomes and the newer editions' biomes are found where the 1.18
 * terrain has them; where another mod's biome takes a 1.18 biome's place ({@link ModdedBiomes}), that biome.
 *
 * <p>The ids come from one table, {@link Biomes}: the ones registered with Core are {@link Biomes#name} of every
 * overworld biome, and the sampler answers {@link Biomes#name} of the noise biome, so the two cannot drift apart. The
 * saved world cannot be asked instead: it holds 1.12 biomes ({@link BiomeMap}: a meadow is saved as plains, a grove
 * as a cold taiga). Each search gets its own {@link BiomeSource}, so it shares no cache with the world's generator
 * threads.</p>
 */
public final class ModernLocate {

    private ModernLocate() {
    }

    public static void register() {
        for (String id : ids()) {
            BiomeLocate.id(id);
        }
        BiomeLocate.source(new BiomeLocate.SamplerFactory() {
            @Nullable
            @Override
            public BiomeLocate.Sampler forWorld(WorldServer world) {
                return sampler(world);
            }
        });
    }

    /** @return the id of every overworld biome the 1.18 terrain can make, with any edition, from {@link Biomes} */
    public static Set<String> ids() {
        Set<String> out = new HashSet<>();
        for (int b = 0; b < Biomes.COUNT; b++) {
            if (Biomes.overworld(b)) {
                out.add(id(b));
            }
        }
        return out;
    }

    /** @return {@code /locate biome}'s id of 1.18 biome {@code b} */
    public static String id(int b) {
        return "minecraft:" + Biomes.name(b);
    }

    /** @return the sampler of a world with 1.18 terrain, or null for another world */
    @Nullable
    public static BiomeLocate.Sampler sampler(WorldServer world) {
        Object generator = world.getChunkProvider().chunkGenerator;
        if (!(generator instanceof ModernGenerator)) {
            return null;
        }
        ModernTerrain terrain = ((ModernGenerator) generator).terrain();
        BiomeSource source = new BiomeSource(terrain.noise, new ColumnCache(terrain.noise), terrain.climate);
        ModdedBiomes modded = terrain.map.modded();
        Set<String> possible = new HashSet<>();
        for (int i = 0; i < terrain.climate.leafCount(); i++) {
            possible.add(id(terrain.climate.leafBiome(i)));
        }
        if (modded != null) {
            for (Biome biome : modded.biomes()) {
                possible.add(BiomeLocate.id(biome));
            }
        }
        final Set<String> possibleIds = Collections.unmodifiableSet(possible);
        return new BiomeLocate.Sampler() {
            @Override
            public String biome(int x, int y, int z) {
                int b = source.biome(x >> 2, y >> 2, z >> 2);
                ModdedBiomes.Entry e = modded == null ? null : modded.at(x, z, b);
                return e != null ? BiomeLocate.id(e.biome) : id(b);
            }

            @Override
            public Set<String> possible() {
                return possibleIds;
            }
        };
    }

    /** @return whether 1.18's noise biome is one under the ground, which the surface map never shows */
    public static boolean cave(int biome) {
        return biome == Biomes.DRIPSTONE_CAVES || biome == Biomes.LUSH_CAVES || biome == Biomes.DEEP_DARK
                || biome == Biomes.SULFUR_CAVES || biome == Biomes.ICE_CAVES;
    }
}
