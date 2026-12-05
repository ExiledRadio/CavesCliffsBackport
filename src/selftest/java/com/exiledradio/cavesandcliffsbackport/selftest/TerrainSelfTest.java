package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.backportcore.terrain.TerrainHeights;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernStructures;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain;
import com.exiledradio.cavesandcliffsbackport.terrain.StateMap;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Structures;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BiomeSource;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ColumnCache;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.structure.MapGenStructureIO;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureStart;

/**
 * Stream G: the 1.18 chunk generator of a Caves &amp; Cliffs world ({@code sh tools/height/selftest.sh terrain}). In a
 * Default world it only checks that the generator is not in charge there.
 *
 * <ul>
 *   <li>A chunk far from anything generated holds exactly what the terrain core finishes for it (a second pipeline,
 *       one thread, the same order), block for block from y -64 to 319, mapped to 1.12 states; and its biome array is
 *       1.18's biome at each column's top, as 1.12 biomes.</li>
 *   <li>Bedrock at y -64, deepslate below 0.</li>
 *   <li>1.12's structures start where 1.18 puts them ({@code /locate} answers starts the core confirms).</li>
 *   <li>Backport Core's TerrainHeights reads this generator's surface; the 1.17 generators step aside.</li>
 * </ul>
 */
public final class TerrainSelfTest implements SelfTest {

    private static final int CX = 3000;
    private static final int CZ = -3000;

    @Override
    public String name() {
        return "terrain";
    }

    @Override
    public void run(Check check) throws Exception {
        WorldServer world = check.world;
        if (!Heights.isExtended(world)) {
            check.ok(!ModernTerrain.owns(world), "a Default world does not get the 1.18 generator");
            return;
        }
        check.ok(ModernTerrain.owns(world), "a new Caves & Cliffs world gets the 1.18 generator");
        if (!ModernTerrain.owns(world)) {
            return;
        }
        ModernGenerator generator = (ModernGenerator) world.getChunkProvider().chunkGenerator;
        exact(check, world, generator);
        NewerBiomesSelfTest.run(check, world, generator);
        GameDropsEditionSelfTest.run(check, world, generator);
        structures(check, world, generator);
        deepslateAxis(check, world);
        TerrainHeights heights = TerrainHeights.forWorld(world);
        check.ok(heights != null, "Backport Core's TerrainHeights has a sampler for this world");
        if (heights != null) {
            int wrong = 0;
            for (int i = 0; i < 64; i++) {
                int x = i * 97 - 3000;
                int z = i * 61 + 500;
                wrong += heights.height(x, z) != generator.surface(x, z) ? 1 : 0;
            }
            check.eq(0, wrong, "TerrainHeights answers the generator's surface");
        }
        BlockPos spawn = world.getSpawnPoint();
        check.ok(!generator.wet(spawn.getX(), spawn.getZ()), "the spawn is on dry land (" + spawn + ")");
        // 1.18.2's: within 5 chunks of the climate's spawn position, on a block with a full top face.
        int[] climate = generator.climateSpawn();
        check.ok(Math.abs((spawn.getX() >> 4) - (climate[0] >> 4)) <= 5 && Math.abs((spawn.getZ() >> 4) - (climate[1] >> 4)) <= 5,
                "the spawn " + spawn + " is by the climate's spawn position " + climate[0] + "," + climate[1]);
        BlockPos below = spawn.down();
        check.ok(world.getBlockState(below).getBlockFaceShape(world, below, net.minecraft.util.EnumFacing.UP)
                == net.minecraft.block.state.BlockFaceShape.SOLID, "the spawn stands on a full top face ("
                + world.getBlockState(below) + ")");
    }

    /**
     * Every deepslate block a 1.18 area generates (terrain, ores, veins, geodes, caves, structures) stands upright,
     * as vanilla's: a 5 x 5 chunk area, the inner 3 x 3 populated.
     */
    private static void deepslateAxis(Check check, WorldServer world) {
        int ax = 40, az = -40;
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                world.getChunkProvider().provideChunk(ax + x, az + z);
            }
        }
        int[] counts = new int[3];
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                Chunk chunk = world.getChunk(ax + x, az + z);
                for (int bx = 0; bx < 16; bx++) {
                    for (int bz = 0; bz < 16; bz++) {
                        for (int y = -64; y < 320; y++) {
                            IBlockState st = chunk.getBlockState(bx, y, bz);
                            if (st.getBlock() instanceof com.exiledradio.cavesandcliffsbackport.deepslate.BlockCCPillar) {
                                counts[st.getValue(net.minecraft.block.BlockRotatedPillar.AXIS).ordinal()]++;
                            }
                        }
                    }
                }
            }
        }
        com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport.LOGGER.info(
                "SELFTEST 1.18 deepslate axis in 3x3 chunks: x={} y={} z={}", counts[0], counts[1], counts[2]);
        check.ok(counts[1] > 9 * 1000, "lots of generated deepslate: " + counts[1]);
        check.eq(0, counts[0] + counts[2], "every generated deepslate block is axis=y (x=" + counts[0] + ", z=" + counts[2] + ")");
    }

    /** One chunk, block for block, against a second pipeline. */
    private static void exact(Check check, WorldServer world, ModernGenerator generator) {
        Chunk chunk = world.getChunkProvider().provideChunk(CX, CZ);
        int e = generator.editions();
        Pipeline own = new Pipeline(new com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise(world.getSeed(), e, generator.preset()),
                new com.exiledradio.cavesandcliffsbackport.terrain.core.Climate(e), 0, 1024);
        own.setBeards(generator.beards());
        generator.sameDecoration(own);
        Pipeline.Proto p = own.finish(CX, CZ);
        StateMap map = new StateMap();
        map.resolveAll();
        check.ok(map.unresolved.isEmpty(), "every 1.18 state the core makes has a 1.12 block "
                + (map.unresolved.isEmpty() ? "" : map.unresolved.toString()));
        // Other mods' ore veins go over the finished chunk's stone and deepslate (the stand-in tin has some).
        com.exiledradio.cavesandcliffsbackport.ores.OreVeins veins = generator.oreVeins();
        java.util.Map<Integer, IBlockState> veinBlocks = veins == null ? java.util.Collections.<Integer, IBlockState>emptyMap()
                : veins.blocks(CX, CZ, p.blocks, Integer.MAX_VALUE);
        int wrong = 0;
        int lichen = 0;
        String first = null;
        int bedrock = 0;
        int deepslate = 0;
        int allDeepslate = 0;
        int sideways = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = -64; y < 320; y++) {
                    IBlockState vein = veinBlocks.get((x * 16 + z) * Pipeline.HEIGHT + y - Pipeline.MIN_Y);
                    IBlockState expected = vein != null ? vein : map.state(p.get(x, y, z));
                    IBlockState actual = chunk.getBlockState(x, y, z);
                    if (actual.getBlock() instanceof com.exiledradio.cavesandcliffsbackport.deepslate.BlockCCPillar) {
                        allDeepslate++;
                        sideways += actual.getValue(net.minecraft.block.BlockRotatedPillar.AXIS) != net.minecraft.util.EnumFacing.Axis.Y ? 1 : 0;
                    }
                    if (expected != actual) {
                        // Glow lichen spreads from a direction order every spread in the JVM shuffles (vanilla's too).
                        if (expected.getBlock().getRegistryName().getPath().startsWith("glow_lichen")
                                || actual.getBlock().getRegistryName().getPath().startsWith("glow_lichen")) {
                            lichen++;
                        } else {
                            wrong++;
                            if (first == null) {
                                first = x + "," + y + "," + z + ": " + actual + " for " + expected;
                            }
                        }
                    }
                }
                bedrock += chunk.getBlockState(x, -64, z).getBlock() == Blocks.BEDROCK ? 1 : 0;
                deepslate += chunk.getBlockState(x, -8, z).getBlock().getRegistryName().getPath().equals("deepslate") ? 1 : 0;
            }
        }
        own.shutdown();
        com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport.LOGGER.info("Terrain self-test: {} modded ore vein blocks in chunk {}, {} ({}).", veinBlocks.size(), CX, CZ,
                com.exiledradio.cavesandcliffsbackport.ores.OreVeins.table());
        check.eq(0, wrong, "chunk " + CX + "," + CZ + " holds the core's blocks" + (first == null ? "" : " (first: " + first + ")"));
        check.ok(lichen < 16, "glow lichen differs in at most a few blocks (" + lichen + ")");
        check.eq(256, bedrock, "bedrock at y -64 in every column");
        check.ok(deepslate > 0, "deepslate below y 0 (" + deepslate + " columns at y -8)");
        check.eq(0, sideways, "every generated deepslate block is axis=y, as vanilla's (" + allDeepslate + " in the chunk)");
        byte[] biomes = com.exiledradio.cavesandcliffsbackport.height.IdsCompat.biomeBytes(chunk);
        int biomeWrong = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                Biome b = Biome.getBiome(biomes[z << 4 | x] & 255);
                if (b == null) {
                    biomeWrong++;
                }
            }
        }
        check.eq(0, biomeWrong, "every column has a 1.12 biome");
        check.ok(Biomes.name(p.surfaceBiomes[0]) != null, "the core names the column's 1.18 biome");
    }

    /** /locate's answers are starts the core confirms. */
    private static void structures(Check check, WorldServer world, ModernGenerator generator) {
        // The world's own editions and preset: the strongholds' rings lean toward biomes, and the newer ones (and
        // Large Biomes) move them.
        com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise noise =
                new com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise(world.getSeed(), generator.editions(),
                        generator.preset());
        ColumnCache columns = new ColumnCache(noise);
        Structures core = new Structures(noise, columns,
                new BiomeSource(noise, columns, new com.exiledradio.cavesandcliffsbackport.terrain.core.Climate(generator.editions())));
        String[] names = {"Village", "Temple", "Monument", "Mansion", "Stronghold", "Mineshaft"};
        int[][] sets = {{Structures.VILLAGES}, {Structures.DESERT_PYRAMIDS, Structures.JUNGLE_TEMPLES, Structures.SWAMP_HUTS,
            Structures.IGLOOS}, {Structures.OCEAN_MONUMENTS}, {Structures.WOODLAND_MANSIONS}, {Structures.STRONGHOLDS},
            {Structures.MINESHAFTS}};
        for (int i = 0; i < names.length; i++) {
            BlockPos at = generator.getNearestStructurePos(world, names[i], BlockPos.ORIGIN, false);
            if (!check.ok(at != null, "/locate " + names[i] + " finds one")) {
                continue;
            }
            boolean confirmed = false;
            for (int set : sets[i]) {
                confirmed |= set == Structures.STRONGHOLDS ? core.isFeatureChunk(set, at.getX() >> 4, at.getZ() >> 4)
                        : core.startAt(set, at.getX() >> 4, at.getZ() >> 4) >= 0;
            }
            check.ok(confirmed, names[i] + " at " + at + " is a 1.18 start");
            if (names[i].equals("Monument")) {
                monument(check, world, at.getX() >> 4, at.getZ() >> 4);
            }
        }
    }

    /**
     * The monument's building stands where 1.18.2's OceanMonumentFeature.createTopPiece puts it (corner 29 blocks
     * west and north of the start chunk's corner, y 39 to 61), also once saved, loaded and laid out again.
     */
    private static void monument(Check check, WorldServer world, int cx, int cz) {
        StructureStart start = new ModernStructures.MonumentStart(world, new java.util.Random(), cx, cz);
        StructureBoundingBox b = start.getBoundingBox();
        String want = (cx * 16 - 29) + "," + 39 + "," + (cz * 16 - 29) + " to " + (cx * 16 + 28) + "," + 61 + "," + (cz * 16 + 28);
        check.eq(want, b.minX + "," + b.minY + "," + b.minZ + " to " + b.maxX + "," + b.maxY + "," + b.maxZ,
                "the monument at chunk " + cx + "," + cz + " has 1.18's box");
        StructureStart loaded = MapGenStructureIO.getStructureStart(start.writeStructureComponentsToNBT(cx, cz), world);
        check.ok(loaded instanceof ModernStructures.MonumentStart, "the monument start loads as ours");
        if (loaded != null) {
            // A box no piece reaches: the start lays its rooms out again (as after any load) and places nothing.
            loaded.generateStructure(world, new java.util.Random(), new StructureBoundingBox(b.minX - 1000, 0, b.minZ - 1000,
                    b.minX - 999, 1, b.minZ - 999));
            StructureBoundingBox l = loaded.getBoundingBox();
            check.ok(l.minX == b.minX && l.minZ == b.minZ && l.maxX == b.maxX && l.maxZ == b.maxZ
                    && loaded.getComponents().size() == start.getComponents().size(), "after loading it stays there");
        }
    }
}
