package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernBiomeProvider;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernLocate;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BiomeSource;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Climate;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ColumnCache;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.util.Set;
import java.util.TreeSet;

/**
 * {@code /locate biome} for every 1.18 biome in a Caves &amp; Cliffs world ({@code -Pselftest=locatebiomes}, a new
 * world of level type {@code cavesandcliffs}; tools/terrain/locate-biomes.sh makes one on seed 650): every id the
 * terrain can make is known to Core, every one this world can make is found from the spawn, and the biome at what was
 * found, read from a biome source of the test's own (not the one the search used), is that biome. On seed 650 also:
 * the nearest meadow is no farther than the real one at -440, -150 that 1.2.1's search never found.
 */
public final class LocateBiomesSelfTest implements SelfTest {

    @Override
    public String name() {
        return "locatebiomes";
    }

    @Override
    public void run(Check check) {
        WorldServer world = check.world;
        Object generator = world.getChunkProvider().chunkGenerator;
        if (!check.ok(generator instanceof ModernGenerator, "the world has 1.18 terrain (level-type cavesandcliffs, a new world)")) {
            return;
        }
        int editions = ((ModernGenerator) generator).editions();
        OverworldNoise noise = new OverworldNoise(world.getSeed(), editions);
        BiomeSource own = new BiomeSource(noise, new ColumnCache(noise), new Climate(editions));

        Set<String> ids = ModernLocate.ids();
        Set<String> unknown = new TreeSet<>();
        for (String id : ids) {
            if (!BiomeLocate.known(id)) {
                unknown.add(id);
            }
        }
        check.ok(unknown.isEmpty(), "every 1.18 biome id is known to /locate biome (unknown: " + unknown + ")");
        for (String id : new String[]{"minecraft:meadow", "minecraft:grove", "minecraft:snowy_slopes",
                "minecraft:jagged_peaks", "minecraft:frozen_peaks", "minecraft:stony_peaks", "minecraft:lush_caves",
                "minecraft:dripstone_caves"}) {
            check.ok(ids.contains(id), id + " is one of C&C's ids");
        }
        Set<String> notToday = new TreeSet<>();
        for (String id : ids) {
            if (!BiomeLocate.TODAY.contains(id.substring("minecraft:".length()))) {
                notToday.add(id);
            }
        }
        check.ok(notToday.isEmpty(), "C&C's ids are all today's vanilla ids (not: " + notToday + ")");

        BiomeLocate.Sampler sampler = BiomeLocate.sampler(world);
        if (!check.ok(sampler != null && sampler.possible() != null, "C&C's sampler answers this world, with its possible biomes")) {
            return;
        }
        BlockPos spawn = world.getSpawnPoint();
        BlockPos from = new BlockPos(spawn.getX(), 64, spawn.getZ());
        int found = 0;
        for (int b = 0; b < Biomes.COUNT; b++) {
            if (!Biomes.overworld(b)) {
                continue;
            }
            String id = ModernLocate.id(b);
            boolean possible = sampler.possible().contains(id);
            long t0 = System.nanoTime();
            BiomeLocate.Found f = BiomeLocate.nearest(world, from, id);
            long ms = (System.nanoTime() - t0) / 1000000L;
            if (!possible) {
                check.ok(f == null, id + " is not in this world's biomes and is not found (" + ms + " ms)");
                continue;
            }
            if (!check.ok(f != null, id + " is found within 6400 blocks of " + from + " (" + ms + " ms)")) {
                continue;
            }
            found++;
            int at = own.biome(f.pos.getX() >> 2, f.pos.getY() >> 2, f.pos.getZ() >> 2);
            String where = f.pos.getX() + " " + f.pos.getY() + " " + f.pos.getZ();
            CavesAndCliffsBackport.LOGGER.info("SELFTEST locatebiomes {} at {} ({} blocks, {} ms)", id, where,
                    (int) Math.sqrt(sq(f.pos.getX() - from.getX()) + sq(f.pos.getZ() - from.getZ())), ms);
            check.ok(b == at, id + " found at " + where + ", and the 1.18 biome source says " + Biomes.name(at) + " there");
        }
        check.ok(found >= 30, "at least 30 of the 1.18 biomes are found (" + found + ")");

        if (world.getSeed() == 650L) {
            int x = -440;
            int z = -150;
            // The 1.18 biome source down the column, every quart from y -64 to 319 (the search reads 3D biomes).
            int surface = ((ModernBiomeProvider) world.getBiomeProvider()).modernBiome(x, z);
            StringBuilder column = new StringBuilder();
            boolean meadow = false;
            int last = -1;
            for (int y = -64; y < 320; y += 4) {
                int at = own.biome(x >> 2, y >> 2, z >> 2);
                meadow |= at == Biomes.MEADOW;
                if (at != last) {
                    column.append(' ').append(y).append('=').append(Biomes.name(at));
                    last = at;
                }
            }
            CavesAndCliffsBackport.LOGGER.info("SELFTEST locatebiomes column -440 -150: surface {} ({}),{}", Biomes.name(surface),
                    world.getHeight(x, z), column);
            check.ok(meadow, "seed 650: the column at -440, -150 has meadow in it (" + column.toString().trim() + ")");
            BiomeLocate.Found m = BiomeLocate.nearest(world, from, "minecraft:meadow");
            if (m != null) {
                // The search walks square rings 32 blocks apart, so "nearer" is the ring: max(|dx|, |dz|).
                int ringFound = Math.max(Math.abs(m.pos.getX() - from.getX()), Math.abs(m.pos.getZ() - from.getZ()));
                int ringReal = Math.max(Math.abs(x - from.getX()), Math.abs(z - from.getZ()));
                check.ok(ringFound <= ringReal + BiomeLocate.HORIZONTAL, "seed 650: the meadow found at " + m.pos.getX()
                        + ", " + m.pos.getZ() + " is no farther out than the one at -440, -150");
            }
        }
    }

    private static long sq(long v) {
        return v * v;
    }
}
