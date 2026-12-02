package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.caves.CaveOverride;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import java.io.File;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.Locale;

/**
 * Water that 1.18's caves left hanging over carved space in a 1.12 world (BoP's BIOMESOP, Default): a still water
 * source with air directly below it or beside it, in populated chunks, as generated (no fluid has ticked yet). Runs
 * only when named ({@code waterspill}); the square's center and side, in chunks, come from {@code waterspill.txt} in
 * the run directory, {@code x,z,side} (default 0,0,24). Spots go to {@code waterspill-spots.txt}.
 *
 * <p>Counted apart: spills across a chunk side (the water and the air in different chunks), spills at y 50 and up,
 * sea-level water (water from it up to sea level: 1.12 oceans, rivers and lakes), water next to an ancient city, and
 * ice with air below it. Across chunk sides, sea-level spills and spills at y 50 and up must be 0. Inside a chunk a
 * few stay, as with 1.12's own caves (their tunnel check is per chunk too): on seed 12345, 64 x 64 chunks of BIOMESOP
 * give 69 sea-level spills with the 1.18 caves and 66 with 1.12's (override off).
 */
final class WaterSpillSelfTest implements SelfTest, SelfTest.ByNameOnly {

    private static final int[][] SIDES = {{0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};

    @Override
    public String name() {
        return "waterspill";
    }

    @Override
    public void run(Check check) throws Exception {
        WorldServer world = check.world;
        File f = world.getMinecraftServer().getFile("waterspill.txt");
        String spec = f.exists() ? new String(Files.readAllBytes(f.toPath()), "UTF-8").trim() : "0,0,24";
        if (spec.startsWith("locate")) {
            // waterspill.txt "locate <structure>": logs where the nearest one is, for the next run's square.
            world.getMinecraftServer().getCommandManager().executeCommand(world.getMinecraftServer(), spec);
            check.ok(true, "located");
            return;
        }
        String[] a = spec.split(",");
        int cx = Integer.parseInt(a[0].trim());
        int cz = Integer.parseInt(a[1].trim());
        int side = Integer.parseInt(a[2].trim());
        int x0 = cx - side / 2;
        int z0 = cz - side / 2;
        long t0 = System.nanoTime();
        // One ring more than the scan, so every scanned chunk is populated.
        for (int x = x0 - 1; x <= x0 + side; x++) {
            for (int z = z0 - 1; z <= z0 + side; z++) {
                world.getChunkProvider().provideChunk(x, z);
            }
        }
        long[] n = new long[9];
        PrintWriter spots = new PrintWriter(world.getMinecraftServer().getFile("waterspill-spots.txt"), "UTF-8");
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        int chunks = 0;
        int minY = com.exiledradio.cavesandcliffsbackport.height.Heights.minY(world);
        PrintWriter citySpots = new PrintWriter(world.getMinecraftServer().getFile("waterspill-city.txt"), "UTF-8");
        for (int x = x0; x < x0 + side; x++) {
            for (int z = z0; z < z0 + side; z++) {
                Chunk c = world.getChunkProvider().provideChunk(x, z);
                if (!c.isTerrainPopulated()) {
                    continue;
                }
                chunks++;
                for (int lx = 0; lx < 16; lx++) {
                    for (int lz = 0; lz < 16; lz++) {
                        int bx = (x << 4) + lx;
                        int bz = (z << 4) + lz;
                        for (int y = minY + 1; y < 256; y++) {
                            p.setPos(bx, y, bz);
                            IBlockState s = c.getBlockState(p);
                            Material m = s.getMaterial();
                            if (m == Material.ICE || m == Material.PACKED_ICE) {
                                if (world.isAirBlock(q.setPos(bx, y - 1, bz))) {
                                    n[4]++;
                                }
                                continue;
                            }
                            if (m != Material.WATER || !(s.getBlock() instanceof BlockLiquid)
                                    || s.getValue(BlockLiquid.LEVEL) != 0) {
                                continue;
                            }
                            for (int[] d : SIDES) {
                                q.setPos(bx + d[0], y + d[1], bz + d[2]);
                                if (!world.isAirBlock(q)) {
                                    continue;
                                }
                                boolean border = (q.getX() >> 4) != x || (q.getZ() >> 4) != z;
                                n[0]++;
                                if (border) {
                                    n[1]++;
                                }
                                if (y >= 50) {
                                    n[2]++;
                                    if (border) {
                                        n[3]++;
                                    }
                                    if (n[2] <= 400) {
                                        spots.println(bx + " " + y + " " + bz + (border ? " border" : "")
                                            + (world.getBlockState(p.up()).getMaterial() == Material.ICE ? " under-ice" : ""));
                                    }
                                }
                                if (sea(world, bx, y, bz)) {
                                    n[7]++;
                                    if (border) {
                                        n[8]++;
                                    }
                                }
                                if (nearCity(world, q)) {
                                    n[6]++;
                                    if (n[6] <= 400) {
                                        citySpots.println(bx + " " + y + " " + bz + (border ? " border" : ""));
                                    }
                                }
                                if (world.getBlockState(q.setPos(bx, y + 1, bz)).getMaterial() == Material.ICE) {
                                    n[5]++;
                                }
                                break;
                            }
                        }
                    }
                }
            }
        }
        spots.close();
        citySpots.close();
        boolean override = CaveOverride.active(world);
        String line = String.format(Locale.ROOT,
            "WATERSPILL type=%s override=%s chunks=%d spills=%d border=%d high=%d highBorder=%d iceOverAir=%d underIce=%d city=%d sea=%d seaBorder=%d (%.1f s)",
            world.getWorldInfo().getTerrainType().getName(), override, chunks, n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7], n[8],
            (System.nanoTime() - t0) / 1e9);
        CavesAndCliffsBackport.LOGGER.info(line);
        check.ok(chunks > 0, "populated chunks scanned: " + chunks);
        if (world.getWorldInfo().getTerrainType() == com.exiledradio.cavesandcliffsbackport.height.HeightContent.worldType()) {
            // 1.18's own terrain: its aquifers decide water and air on both sides alike; nothing of 1.12's to drain.
            return;
        }
        check.ok(n[8] == 0, "no sea, lake or river water over air across a chunk side: " + line);
        check.ok(n[3] == 0, "no water at y 50 and up over air across a chunk side: " + line);
    }

    /**
     * True when the water is the 1.12 terrain's sea-level water (oceans, rivers, lakes): water or ice from it up to
     * sea level, open above.
     */
    private static boolean sea(WorldServer world, int x, int y, int z) {
        int top = world.getSeaLevel() - 1;
        if (y > top) {
            return false;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int yy = y; yy <= top; yy++) {
            Material m = world.getBlockState(p.setPos(x, yy, z)).getMaterial();
            if (m != Material.WATER && m != Material.ICE) {
                return false;
            }
        }
        return world.getBlockState(p.setPos(x, top + 1, z)).getMaterial() != Material.WATER;
    }

    /** True when an ancient city block (deepslate bricks or tiles, polished deepslate, reinforced deepslate) is within 2 blocks. */
    private static boolean nearCity(WorldServer world, BlockPos at) {
        for (BlockPos b : BlockPos.getAllInBoxMutable(at.add(-2, -2, -2), at.add(2, 2, 2))) {
            net.minecraft.util.ResourceLocation id = world.getBlockState(b).getBlock().getRegistryName();
            String path = id == null ? "" : id.getPath();
            if (path.contains("deepslate_brick") || path.contains("deepslate_tile") || path.contains("polished_deepslate")
                    || path.contains("reinforced_deepslate")) {
                return true;
            }
        }
        return false;
    }
}
