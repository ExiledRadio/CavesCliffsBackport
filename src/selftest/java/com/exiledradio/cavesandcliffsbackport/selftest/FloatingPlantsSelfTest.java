package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.lush.BlockCaveVines;
import com.exiledradio.cavesandcliffsbackport.lush.BlockCeilingPlant;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockCocoa;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.Loader;

import java.util.Map;
import java.util.TreeMap;

/**
 * Plants left hanging over caves in the 1.18 terrain ({@code -Pselftest=floatingplants}, a new world of level type
 * {@code cavesandcliffs}; meant with Better Caves installed, which carves from y 0 up). Generates and populates a
 * square of chunks and counts, in the populated inner part, plants that could not stay where they are (a bush whose
 * canBlockStay fails, or any plant with air under it): grass, flowers and pink petals over a cave opening, which pop
 * off on random ticks. Better Caves used to carve the finished chunk after the 1.18 features had placed them; with it
 * carving before the features there should be none. Never part of {@code all}.
 */
public final class FloatingPlantsSelfTest implements SelfTest, SelfTest.ByNameOnly {

    private static final int SIZE = 24;

    @Override
    public String name() {
        return "floatingplants";
    }

    @Override
    public void run(Check check) {
        WorldServer world = check.world;
        if (!check.ok(world.getChunkProvider().chunkGenerator instanceof ModernGenerator,
                "the world has 1.18 terrain (level-type cavesandcliffs)")) {
            return;
        }
        boolean betterCaves = Loader.isModLoaded("bettercaves");
        info("seed " + world.getSeed() + ", Better Caves " + (betterCaves ? "installed" : "not installed"));
        int c0 = -SIZE / 2;
        long t0 = System.nanoTime();
        for (int dx = -1; dx <= SIZE; dx++) {
            for (int dz = -1; dz <= SIZE; dz++) {
                world.getChunkProvider().provideChunk(c0 + dx, c0 + dz);
            }
        }
        info(String.format(java.util.Locale.ROOT, "%d chunks generated in %.1f s", (SIZE + 2) * (SIZE + 2),
                (System.nanoTime() - t0) / 1e9));
        int plants = 0;
        int floating = 0;
        int overAir = 0;
        int populated = 0;
        Map<String, Integer> kinds = new TreeMap<>();
        StringBuilder where = new StringBuilder();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int cx = c0; cx < c0 + SIZE; cx++) {
            for (int cz = c0; cz < c0 + SIZE; cz++) {
                Chunk chunk = world.getChunkProvider().provideChunk(cx, cz);
                if (!chunk.isTerrainPopulated()) {
                    continue;
                }
                populated++;
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = 1; y < 256; y++) {
                            IBlockState state = chunk.getBlockState(x, y, z);
                            Material m = state.getMaterial();
                            if (m != Material.PLANTS && m != Material.VINE) {
                                continue;
                            }
                            Block block = state.getBlock();
                            if (block instanceof BlockCaveVines || block instanceof BlockCeilingPlant
                                    || block instanceof BlockCocoa) {
                                // Hangs from a ceiling or sits on a log's side: air under it is where it belongs.
                                continue;
                            }
                            pos.setPos((cx << 4) + x, y, (cz << 4) + z);
                            plants++;
                            boolean air = chunk.getBlockState(x, y - 1, z).getMaterial() == Material.AIR;
                            boolean cannot = block instanceof BlockBush && !((BlockBush) block).canBlockStay(world, pos, state);
                            if (air && m == Material.PLANTS) {
                                overAir++;
                            }
                            if (cannot || air && m == Material.PLANTS) {
                                floating++;
                                kinds.merge(String.valueOf(block.getRegistryName()), 1, Integer::sum);
                                if (where.length() < 400) {
                                    where.append(' ').append(pos.getX()).append(',').append(y).append(',').append(pos.getZ());
                                }
                            }
                        }
                    }
                }
            }
        }
        info("FLOATING " + floating + " of " + plants + " plants in " + populated + " populated chunks (" + overAir
                + " over air) " + kinds + (where.length() > 0 ? " at" + where : ""));
        check.ok(populated > SIZE * SIZE / 2, "most of the square is populated");
        check.ok(floating == 0, "no plant hangs over a cave (" + floating + " do)");
    }

    private static void info(String s) {
        CavesAndCliffsBackport.LOGGER.info("[floatingplants] " + s);
    }
}
