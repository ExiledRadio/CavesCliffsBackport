package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;

import net.minecraft.block.BlockLog;
import net.minecraft.init.Biomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.Loader;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Trees along the borders of Biomes O' Plenty's biomes in the 1.18 terrain ({@code -Pselftest=bopborders}, with
 * Biomes O' Plenty in eclipse/mods, a new world of level type {@code cavesandcliffs}). Finds a vanilla forest chunk
 * next to a Biomes O' Plenty biome, generates 12x12 chunks around it and reports per chunk its logs and how many
 * forest chunks have none (the 1.18 trees skipped where the modded decoration did not run), and how many of the
 * Biomes O' Plenty edges lie on the 4-block quart grid (the staircase borders). Never part of {@code all}.
 */
public final class BopBordersSelfTest implements SelfTest, SelfTest.ByNameOnly {

    private static final int SIZE = 12;

    private static final Set<Biome> TREE_HOSTS = new HashSet<>(Arrays.asList(Biomes.FOREST, Biomes.MUTATED_FOREST,
            Biomes.BIRCH_FOREST, Biomes.MUTATED_BIRCH_FOREST, Biomes.ROOFED_FOREST, Biomes.TAIGA, Biomes.COLD_TAIGA,
            Biomes.REDWOOD_TAIGA, Biomes.JUNGLE));

    @Override
    public String name() {
        return "bopborders";
    }

    private static boolean bop(Biome b) {
        return b != null && b.getRegistryName() != null && "biomesoplenty".equals(b.getRegistryName().getNamespace());
    }

    @Override
    public void run(Check check) {
        WorldServer world = check.world;
        if (!check.ok(Loader.isModLoaded("biomesoplenty"), "Biomes O' Plenty is installed")
                || !check.ok(world.getChunkProvider().chunkGenerator instanceof ModernGenerator,
                "the world has 1.18 terrain (level-type cavesandcliffs)")) {
            return;
        }
        info("seed " + world.getSeed());
        // A forest sample with a Biomes O' Plenty sample 64 blocks east or south, on a 64-block grid (coarse, so the
        // zoomed and unzoomed edges pick the same place).
        BlockPos found = null;
        for (int r = 0; r < 60 && found == null; r++) {
            for (int i = -r; i <= r && found == null; i++) {
                for (int[] d : new int[][] {{i, -r}, {i, r}, {-r, i}, {r, i}}) {
                    int x = d[0] * 64 + 8, z = d[1] * 64 + 8;
                    Biome here = world.getBiomeProvider().getBiome(new BlockPos(x, 64, z));
                    if (TREE_HOSTS.contains(here) && (bop(world.getBiomeProvider().getBiome(new BlockPos(x + 64, 64, z)))
                            || bop(world.getBiomeProvider().getBiome(new BlockPos(x, 64, z + 64))))) {
                        found = new BlockPos(x, 64, z);
                        break;
                    }
                }
            }
        }
        if (!check.ok(found != null, "a forest next to a Biomes O' Plenty biome within 3800 blocks")) {
            return;
        }
        int cx0 = (found.getX() >> 4) - SIZE / 2 + 2, cz0 = (found.getZ() >> 4) - SIZE / 2 + 2;
        info("border at " + found + " (" + world.getBiomeProvider().getBiome(found).getRegistryName()
                + "), chunks " + cx0 + "," + cz0 + " .. " + (cx0 + SIZE - 1) + "," + (cz0 + SIZE - 1));
        for (int dx = -1; dx <= SIZE; dx++) {
            for (int dz = -1; dz <= SIZE; dz++) {
                world.getChunkProvider().provideChunk(cx0 + dx, cz0 + dz);
            }
        }
        int n = SIZE * 16, x0 = cx0 << 4, z0 = cz0 << 4;
        int[][] logs = new int[n][n];
        int[][] bases = new int[n][n];
        boolean[][] land = new boolean[n][n];
        Biome[][] biome = new Biome[n][n];
        int edges = 0, gridEdges = 0;
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                int x = x0 + i, z = z0 + k;
                Biome b = world.getBiome(new BlockPos(x, 64, z));
                biome[i][k] = b;
                if (bop(b) != bop(world.getBiome(new BlockPos(x + 1, 64, z)))) {
                    edges++;
                    if (((x + 1) & 3) == 0) {
                        gridEdges++;
                    }
                }
                int top = world.getHeight(x, z);
                land[i][k] = !world.getBlockState(new BlockPos(x, top - 1, z)).getMaterial().isLiquid();
                for (int y = Math.max(0, top - 40); y <= Math.min(255, top); y++) {
                    if (world.getBlockState(new BlockPos(x, y, z)).getBlock() instanceof BlockLog) {
                        logs[i][k]++;
                        net.minecraft.block.material.Material under = world.getBlockState(new BlockPos(x, y - 1, z)).getMaterial();
                        if (under == net.minecraft.block.material.Material.GROUND
                                || under == net.minecraft.block.material.Material.GRASS) {
                            bases[i][k]++;
                        }
                    }
                }
            }
        }
        // Per chunk: F a land forest chunk, B Biomes O' Plenty, M both, W water, . other.
        int hostChunks = 0, bareHost = 0, hostLogs = 0, bopChunks = 0, bareBop = 0, bopLogs = 0;
        StringBuilder grid = new StringBuilder();
        for (int j = 0; j < SIZE; j++) {
            grid.setLength(0);
            for (int i = 0; i < SIZE; i++) {
                int sum = 0, hostCols = 0, bopCols = 0, landCols = 0;
                for (int a = i * 16; a < i * 16 + 16; a++) {
                    for (int c = j * 16; c < j * 16 + 16; c++) {
                        sum += logs[a][c];
                        hostCols += TREE_HOSTS.contains(biome[a][c]) ? 1 : 0;
                        bopCols += bop(biome[a][c]) ? 1 : 0;
                        landCols += land[a][c] ? 1 : 0;
                    }
                }
                char kind = landCols < 128 ? 'W' : hostCols >= 192 ? 'F' : bopCols >= 192 ? 'B'
                        : hostCols + bopCols >= 192 ? 'M' : '.';
                if (kind == 'F') {
                    hostChunks++;
                    hostLogs += sum;
                    if (sum == 0) {
                        bareHost++;
                        describe(world, cx0 + i, cz0 + j);
                    }
                } else if (kind == 'B') {
                    bopChunks++;
                    bopLogs += sum;
                    if (sum == 0) {
                        bareBop++;
                    }
                }
                grid.append(String.format(" %c%4d", kind, sum));
            }
            info("row " + (cz0 + j) + ":" + grid);
        }
        info("land forest chunks " + hostChunks + ", with zero logs " + bareHost + ", mean logs "
                + (hostChunks == 0 ? 0 : hostLogs / hostChunks));
        info("Biomes O' Plenty chunks " + bopChunks + ", with zero logs " + bareBop + ", mean logs "
                + (bopChunks == 0 ? 0 : bopLogs / bopChunks));
        // Per 8x8 cell of land forest or Biomes O' Plenty columns: whether its chunk's center (the old modded gate)
        // and its population's sample (the modded decoration) are Biomes O' Plenty. VV vanilla, MM modded,
        // MV center modded but vanilla population (bare before 1.4.4), VM the reverse (doubled before 1.4.4).
        String[] names = {"VV", "VM", "MV", "MM"};
        int[] cells = new int[4], bare = new int[4], cellLogs = new int[4], cellBases = new int[4], noBase = new int[4];
        for (int i = 0; i < n; i += 8) {
            for (int k = 0; k < n; k += 8) {
                int x = x0 + i, z = z0 + k;
                int sum = 0, ok = 0, base = 0;
                for (int a = i; a < i + 8; a++) {
                    for (int c = k; c < k + 8; c++) {
                        sum += logs[a][c];
                        base += bases[a][c];
                        ok += land[a][c] && (TREE_HOSTS.contains(biome[a][c]) || bop(biome[a][c])) ? 1 : 0;
                    }
                }
                if (ok < 48) {
                    continue;
                }
                boolean center = bop(world.getBiome(new BlockPos((x >> 4 << 4) + 8, 64, (z >> 4 << 4) + 8)));
                boolean sample = bop(world.getBiome(new BlockPos(((x - 8) >> 4 << 4) + 16, 64, ((z - 8) >> 4 << 4) + 16)));
                int g = (center ? 2 : 0) + (sample ? 1 : 0);
                cells[g]++;
                cellLogs[g] += sum;
                if (sum == 0) {
                    bare[g]++;
                }
                cellBases[g] += base;
                if (base == 0) {
                    noBase[g]++;
                }
            }
        }
        for (int g = 0; g < 4; g++) {
            info("8x8 cells " + names[g] + ": " + cells[g] + ", with zero logs " + bare[g] + ", mean logs "
                    + (cells[g] == 0 ? 0 : cellLogs[g] / cells[g]) + ", trunk bases " + cellBases[g] + " (per 100 cells "
                    + (cells[g] == 0 ? 0 : 100 * cellBases[g] / cells[g]) + "), with no trunk base " + noBase[g]);
        }
        info("Biomes O' Plenty edges (east-west) " + edges + ", on the quart grid " + gridEdges);
        check.ok(hostChunks > 0, "forest chunks in the block (" + hostChunks + ")");
        check.ok(bareHost == 0, "no land forest chunk without trees (" + bareHost + " of " + hostChunks + ")");
    }

    /** A bare forest chunk: its biomes, its surface blocks and whether it was populated. */
    private static void describe(WorldServer world, int cx, int cz) {
        java.util.Map<String, Integer> biomes = new java.util.TreeMap<>();
        java.util.Map<String, Integer> tops = new java.util.TreeMap<>();
        for (int x = cx << 4; x < (cx << 4) + 16; x++) {
            for (int z = cz << 4; z < (cz << 4) + 16; z++) {
                biomes.merge(String.valueOf(world.getBiome(new BlockPos(x, 64, z)).getRegistryName()), 1, Integer::sum);
                int top = world.getHeight(x, z);
                tops.merge(world.getBlockState(new BlockPos(x, top - 1, z)).getBlock().getRegistryName() + "@"
                        + (top / 16 * 16), 1, Integer::sum);
            }
        }
        info("bare forest chunk " + cx + "," + cz + " populated " + world.getChunk(cx, cz).isTerrainPopulated()
                + " biomes " + biomes + " tops " + tops);
    }

    private static void info(String s) {
        CavesAndCliffsBackport.LOGGER.info("BOPBORDERS {}", s);
    }
}
