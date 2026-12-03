package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;

import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLog;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.Collections;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * Biomes O' Plenty's forests grow their trees ({@code -Pselftest=boptrees}, with Biomes O' Plenty in eclipse/mods, a
 * new world of level type {@code cavesandcliffs} or {@code BIOMESOP}). The regression for the snowy coniferous forest
 * coming out bare. Never part of {@code all}.
 */
public final class BopTreesSelfTest implements SelfTest, SelfTest.ByNameOnly {

    /** A 3x3 of chunks of snowy coniferous forest (8 trees a chunk) should hold more than this many log blocks. */
    private static final int MIN_LOGS = 100;

    private static final String[] BIOMES = {"snowy_coniferous_forest", "coniferous_forest", "snowy_forest",
            "maple_woods", "tundra"};

    @Override
    public String name() {
        return "boptrees";
    }

    @Override
    public void run(Check check) {
        WorldServer world = check.world;
        if (!check.ok(Loader.isModLoaded("biomesoplenty"), "Biomes O' Plenty is installed")) {
            return;
        }
        info("generator " + world.getChunkProvider().chunkGenerator.getClass().getName()
                + " type " + world.getWorldType().getName() + " minY " + world.getHeight());
        for (String name : BIOMES) {
            Biome b = ForgeRegistries.BIOMES.getValue(new ResourceLocation("biomesoplenty", name));
            if (b == null) {
                info(name + ": not registered");
                continue;
            }
            BlockPos at = world.getBiomeProvider().findBiomePosition(0, 0, 6000, Collections.singletonList(b), new Random(7));
            if (at == null) {
                info(name + ": none found");
                if (name.equals("snowy_coniferous_forest")) {
                    check.ok(false, "a snowy coniferous forest within 6000 blocks");
                }
                continue;
            }
            int cx = at.getX() >> 4, cz = at.getZ() >> 4;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    world.getChunkProvider().provideChunk(cx + dx, cz + dz);
                }
            }
            int logs = 0, leaves = 0, biomeCols = 0, snowTops = 0, minTop = 999, maxTop = -999;
            Map<String, Integer> tops = new TreeMap<>();
            Map<String, Integer> logKinds = new TreeMap<>();
            for (int x = (cx - 1) * 16; x < (cx + 2) * 16; x++) {
                for (int z = (cz - 1) * 16; z < (cz + 2) * 16; z++) {
                    BlockPos col = new BlockPos(x, 64, z);
                    if (world.getBiome(col) == b) {
                        biomeCols++;
                    }
                    int top = world.getHeight(x, z);
                    minTop = Math.min(minTop, top);
                    if (world.getBlockState(new BlockPos(x, top, z)).getBlock() == net.minecraft.init.Blocks.SNOW_LAYER) {
                        snowTops++;
                    }
                    maxTop = Math.max(maxTop, top);
                    if ((x & 7) == 0 && (z & 7) == 0) {
                        String k = world.getBlockState(new BlockPos(x, top - 1, z)).toString() + " / "
                                + world.getBlockState(new BlockPos(x, top - 2, z)).toString();
                        tops.merge(k, 1, Integer::sum);
                    }
                    for (int y = Math.max(0, top - 40); y < Math.min(256, top + 1); y++) {
                        IBlockState s = world.getBlockState(new BlockPos(x, y, z));
                        if (s.getBlock() instanceof BlockLog) {
                            logs++;
                            logKinds.merge(String.valueOf(s.getBlock().getRegistryName()), 1, Integer::sum);
                        } else if (s.getBlock() instanceof BlockLeaves) {
                            leaves++;
                        }
                    }
                }
            }
            info(name + " at " + at + ": biome columns " + biomeCols + "/2304, logs " + logs + " " + logKinds
                    + ", leaves " + leaves + ", snow-topped columns " + snowTops + ", top y " + minTop + ".." + maxTop + ", decorator "
                    + (b.decorator == null ? null : b.decorator.getClass().getName()) + " biome " + b.getClass().getName());
            info(name + " tops " + tops);
            if (name.equals("snowy_coniferous_forest")) {
                check.ok(logs > MIN_LOGS, "snowy coniferous forest: trees generated (" + logs + " logs)");
                // the snow is laid again after the trees (1.12 and 1.18 both snow last)
                check.ok(snowTops > 2304 / 4, "snowy coniferous forest: snow on top (" + snowTops + " columns)");
            }
        }
    }

    private static void info(String s) {
        CavesAndCliffsBackport.LOGGER.info("BOPTREES {}", s);
    }
}
