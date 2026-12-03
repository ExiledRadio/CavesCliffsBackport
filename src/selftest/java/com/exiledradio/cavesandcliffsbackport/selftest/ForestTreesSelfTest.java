package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;

import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLog;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Biomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;

import java.util.Collections;
import java.util.Random;

/**
 * Forests in a Caves &amp; Cliffs world grow trees ({@code -Pselftest=foresttrees}, a new world of level type
 * {@code cavesandcliffs}; with Tricky Trials installed this is the regression for the 1.21.11 table name
 * {@code trees_birch_and_oak_leaf_litter} leaving the forest bare). Never part of {@code all}.
 */
public final class ForestTreesSelfTest implements SelfTest, SelfTest.ByNameOnly {

    /** A 3x3 of chunks in a forest should hold more than this many log blocks. */
    private static final int MIN_FOREST_LOGS = 100;

    @Override
    public String name() {
        return "foresttrees";
    }

    @Override
    public void run(Check check) {
        WorldServer world = check.world;
        if (!check.ok(world.getChunkProvider().chunkGenerator instanceof ModernGenerator,
                "the world has 1.18 terrain (level-type cavesandcliffs)")) {
            return;
        }
        info("generator " + world.getChunkProvider().chunkGenerator.getClass().getName()
                + " type " + world.getWorldType().getName());
        boolean foundForest = false;
        for (Biome b : new Biome[] {Biomes.PLAINS, Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.ROOFED_FOREST, Biomes.TAIGA}) {
            BlockPos at = world.getBiomeProvider().findBiomePosition(0, 0, 4000, Collections.singletonList(b), new Random(5));
            if (at == null) {
                info(String.valueOf(b.getRegistryName()) + ": none found");
                if (b == Biomes.FOREST) {
                    check.ok(false, "a forest within 4000 blocks");
                }
                continue;
            }
            int cx = at.getX() >> 4, cz = at.getZ() >> 4;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    world.getChunkProvider().provideChunk(cx + dx, cz + dz);
                }
            }
            int logs = 0, leaves = 0, biomeCols = 0;
            for (int x = (cx - 1) * 16; x < (cx + 2) * 16; x++) {
                for (int z = (cz - 1) * 16; z < (cz + 2) * 16; z++) {
                    if (world.getBiome(new BlockPos(x, 64, z)) == b) {
                        biomeCols++;
                    }
                    for (int y = 40; y < 140; y++) {
                        IBlockState s = world.getBlockState(new BlockPos(x, y, z));
                        if (s.getBlock() instanceof BlockLog) {
                            logs++;
                        } else if (s.getBlock() instanceof BlockLeaves) {
                            leaves++;
                        }
                    }
                }
            }
            info(String.valueOf(b.getRegistryName()) + " at " + at + ": biome columns " + biomeCols
                    + "/2304, logs " + logs + ", leaves " + leaves
                    + ", decorator treesPerChunk " + b.decorator.treesPerChunk);
            if (b == Biomes.FOREST) {
                foundForest = true;
                check.ok(logs > MIN_FOREST_LOGS, "forest: trees generated (" + logs + " logs)");
            }
        }
        if (!foundForest) {
            // already failed above if the search returned null; this covers an empty loop
            check.ok(false, "a forest within 4000 blocks");
        }
    }

    private static void info(String s) {
        CavesAndCliffsBackport.LOGGER.info("FORESTTEST {}", s);
    }
}
