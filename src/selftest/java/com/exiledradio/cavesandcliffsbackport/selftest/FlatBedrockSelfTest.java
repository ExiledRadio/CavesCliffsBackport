package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BiomeSource;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Carvers;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ChunkFiller;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Climate;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ColumnCache;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import com.exiledradio.cavesandcliffsbackport.terrain.core.SurfaceBuilder;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Xoroshiro;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import java.util.Arrays;

/**
 * {@code height.flatBedrock}: off (the default), the bedrock floor is 1.18's, bedrock at y -64 and less and less of it
 * up to -60, block for block (SurfaceRuleData's verticalGradient("bedrock_floor") recomputed here from the seed); on,
 * every column has bedrock at y -64 and none above it, and nothing else changes.
 *
 * <ul>
 *   <li>The 1.18 pipeline alone (noise, surface, carvers) on a fixed seed: off gives exactly the blocks of no setting
 *       at all; on differs from off only where off had bedrock from y -63 to -60.</li>
 *   <li>The server's overworld, when it has 1.18 terrain (a Caves &amp; Cliffs world, or a hybrid OTG, RTG or BOP world
 *       below y 0): new chunks made with it on, then other new chunks with it off, read back from the world after
 *       population. In a hybrid world the other generator's bedrock at y 0..4 is gone either way.</li>
 * </ul>
 */
final class FlatBedrockSelfTest implements SelfTest {

    private static final long SEED = 12345L;
    /** Chunks per pipeline run: a 5 x 5 block. */
    private static final int R = 2;
    /** Each world area: SIDE x SIDE chunks, checked inside a ring of one chunk the pipeline may have made ahead. */
    private static final int SIDE = 4;

    @Override
    public String name() {
        return "flatbedrock";
    }

    @Override
    public void run(Check c) throws Exception {
        boolean saved = ModConfig.height.flatBedrock;
        try {
            pipeline(c);
            world(c);
        } finally {
            ModConfig.height.flatBedrock = saved;
            SurfaceBuilder.setFlatBedrock(() -> ModConfig.height.flatBedrock);
        }
    }

    // ---- 1.18's bedrock_floor gradient, from the seed ----

    private static Xoroshiro.Positional floorRandom(long seed) {
        return Xoroshiro.ofSeed(seed).forkPositional().fromHashOf("minecraft:bedrock_floor").forkPositional();
    }

    /** SurfaceRules.VerticalGradientConditionSource at y -64..-59: true at -64, false from -59, a random share between. */
    private static boolean vanillaBedrock(Xoroshiro.Positional floor, int x, int y, int z) {
        if (y <= -64) {
            return true;
        }
        if (y >= -59) {
            return false;
        }
        double d = 1.0D + ((double) y - -64.0D) / (-59.0D - -64.0D) * (0.0D - 1.0D);
        return (double) floor.at(x, y, z).nextFloat() < d;
    }

    // ---- the pipeline ----

    private static char[][] build(Boolean flat) {
        if (flat == null) {
            SurfaceBuilder.setFlatBedrock(null);
        } else {
            boolean v = flat;
            SurfaceBuilder.setFlatBedrock(() -> v);
        }
        OverworldNoise noise = new OverworldNoise(SEED);
        ColumnCache columns = new ColumnCache(noise);
        BiomeSource biomes = new BiomeSource(noise, columns, new Climate());
        ChunkFiller filler = new ChunkFiller(noise, columns);
        SurfaceBuilder surface = new SurfaceBuilder(noise, columns, biomes);
        Carvers carvers = new Carvers(noise, columns, surface);
        char[][] out = new char[(2 * R + 1) * (2 * R + 1)][];
        int i = 0;
        for (int cx = -R; cx <= R; cx++) {
            for (int cz = -R; cz <= R; cz++) {
                char[] b = new char[16 * 16 * Pipeline.HEIGHT];
                filler.fill(cx, cz, b);
                surface.build(cx, cz, b);
                carvers.carve(cx, cz, b);
                out[i++] = b;
            }
        }
        return out;
    }

    private static void pipeline(Check c) {
        char[][] none = build(null);
        char[][] off = build(false);
        char[][] on = build(true);
        Xoroshiro.Positional floor = floorRandom(SEED);
        boolean same = true;
        for (int i = 0; i < none.length; i++) {
            same &= Arrays.equals(none[i], off[i]);
        }
        c.ok(same, "flatbedrock pipeline: off gives exactly the blocks of 1.18's own bedrock floor (no setting)");
        int columns = 0;
        int offFloor = 0;
        int offAbove = 0;
        int offGradient = 0;
        int offMismatch = 0;
        int offHigh = 0;
        int onFloor = 0;
        int onAbove = 0;
        int onOther = 0;
        int i = 0;
        for (int cx = -R; cx <= R; cx++) {
            for (int cz = -R; cz <= R; cz++) {
                char[] a = off[i];
                char[] b = on[i];
                i++;
                for (int col = 0; col < 256; col++) {
                    int x = (cx << 4) + (col >> 4);
                    int z = (cz << 4) + (col & 15);
                    int at = col * Pipeline.HEIGHT - OverworldNoise.MIN_Y;
                    columns++;
                    if (a[at - 64] == BlockCodes.BEDROCK) {
                        offFloor++;
                    }
                    if (b[at - 64] == BlockCodes.BEDROCK) {
                        onFloor++;
                    }
                    for (int y = -63; y < 320; y++) {
                        boolean offBedrock = a[at + y] == BlockCodes.BEDROCK;
                        if (offBedrock) {
                            if (y <= -60) {
                                offAbove++;
                            } else {
                                offHigh++;
                            }
                        }
                        if (y <= -60) {
                            boolean predicted = vanillaBedrock(floor, x, y, z);
                            if (predicted) {
                                offGradient++;
                            }
                            // Where the gradient says bedrock the surface rule only turns stone: a cave or aquifer
                            // there stays open. Nothing else differs.
                            if (offBedrock != predicted && !(predicted && isOpen(a[at + y]))) {
                                offMismatch++;
                            }
                        }
                        if (b[at + y] == BlockCodes.BEDROCK) {
                            onAbove++;
                        }
                        if (a[at + y] != b[at + y] && !(offBedrock && y <= -60)) {
                            onOther++;
                        }
                    }
                }
            }
        }
        c.eq(columns, offFloor, "flatbedrock pipeline off: columns with bedrock at y -64");
        c.ok(offAbove > columns, "flatbedrock pipeline off: 1.18's uneven floor has bedrock from y -63 to -60 ("
                + offAbove + " blocks in " + columns + " columns)");
        c.eq(0, offMismatch, "flatbedrock pipeline off: blocks from y -63 to -60 where bedrock differs from 1.18's "
                + "bedrock_floor gradient (" + offGradient + " predicted)");
        c.eq(0, offHigh, "flatbedrock pipeline off: bedrock at y -59 or above");
        c.eq(columns, onFloor, "flatbedrock pipeline on: columns with bedrock at y -64");
        c.eq(0, onAbove, "flatbedrock pipeline on: bedrock above y -64");
        c.eq(0, onOther, "flatbedrock pipeline on: blocks that differ from off anywhere but off's bedrock at y -63..-60");
    }

    private static boolean isOpen(int code) {
        return code == BlockCodes.AIR || code == BlockCodes.CAVE_AIR || code == BlockCodes.WATER
                || code == BlockCodes.LAVA;
    }

    /** Bedrock, or a block Bedrock Ores put in its place (its bedrock ore). */
    private static boolean isFloor(net.minecraft.block.Block b) {
        return b == Blocks.BEDROCK || b.getRegistryName() != null
                && "bedrockores:bedrock_ore".equals(b.getRegistryName().toString());
    }

    private static void info(String s) {
        com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport.LOGGER.info("SELFTEST INFO {}", s);
    }

    // ---- the server's world ----

    private static void world(Check c) {
        WorldServer world = c.world;
        ModernGenerator host = ModernTerrain.host(world);
        if (host == null) {
            info("flatbedrock: the overworld has no 1.18 terrain; only the pipeline was checked");
            return;
        }
        String kind = host.isHybrid() ? "hybrid " + world.getWorldType().getName() : "Caves & Cliffs";
        SurfaceBuilder.setFlatBedrock(() -> ModConfig.height.flatBedrock);
        ModConfig.height.flatBedrock = true;
        area(c, world, kind, true, 900, 900);
        ModConfig.height.flatBedrock = false;
        area(c, world, kind, false, -900, 900);
    }

    private static void area(Check c, WorldServer world, String kind, boolean flat, int x0, int z0) {
        // Out of reach of every earlier test and of the spawn: chunks nobody made yet.
        int made = 0;
        for (int cx = x0 - 1; cx < x0 + SIDE + 1; cx++) {
            for (int cz = z0 - 1; cz < z0 + SIDE + 1; cz++) {
                if (world.getChunkProvider().isChunkGeneratedAt(cx, cz)) {
                    made++;
                }
            }
        }
        c.eq(0, made, "flatbedrock " + kind + (flat ? " on" : " off") + ": chunks already made in its area");
        for (int cx = x0 - 1; cx < x0 + SIDE + 1; cx++) {
            for (int cz = z0 - 1; cz < z0 + SIDE + 1; cz++) {
                world.getChunk(cx, cz);
            }
        }
        Xoroshiro.Positional floor = floorRandom(world.getSeed());
        int columns = 0;
        int atFloor = 0;
        int low = 0;
        int high = 0;
        int mismatch = 0;
        for (int cx = x0; cx < x0 + SIDE; cx++) {
            for (int cz = z0; cz < z0 + SIDE; cz++) {
                Chunk chunk = world.getChunk(cx, cz);
                c.ok(chunk.isTerrainPopulated(), "flatbedrock " + kind + ": chunk " + cx + ", " + cz + " populated");
                for (int lx = 0; lx < 16; lx++) {
                    for (int lz = 0; lz < 16; lz++) {
                        int x = (cx << 4) + lx;
                        int z = (cz << 4) + lz;
                        columns++;
                        if (isFloor(chunk.getBlockState(lx, -64, lz).getBlock())) {
                            atFloor++;
                        }
                        for (int y = -63; y < 256; y++) {
                            IBlockState s = chunk.getBlockState(lx, y, lz);
                            boolean bedrock = isFloor(s.getBlock());
                            if (bedrock) {
                                if (y <= -60) {
                                    low++;
                                } else {
                                    high++;
                                }
                            }
                            if (!flat && y <= -60) {
                                boolean predicted = vanillaBedrock(floor, x, y, z);
                                Material m = s.getMaterial();
                                if (bedrock != predicted && !(predicted && (m == Material.AIR || m.isLiquid()))) {
                                    mismatch++;
                                }
                            }
                        }
                    }
                }
            }
        }
        String what = "flatbedrock " + kind + (flat ? " on" : " off") + ": ";
        c.eq(columns, atFloor, what + "columns with bedrock at y -64");
        c.eq(0, high, what + "bedrock at y -59 or above (y 0..4 included)");
        if (flat) {
            c.eq(0, low, what + "bedrock from y -63 to -60");
        } else {
            c.ok(low > columns, what + "1.18's uneven floor has bedrock from y -63 to -60 (" + low + " blocks in "
                    + columns + " columns)");
            c.eq(0, mismatch, what + "blocks from y -63 to -60 where bedrock differs from 1.18's bedrock_floor gradient");
        }
        info(what + columns + " columns, " + atFloor + " with bedrock at -64, " + low + " bedrock at -63..-60, "
                + high + " higher");
    }
}
