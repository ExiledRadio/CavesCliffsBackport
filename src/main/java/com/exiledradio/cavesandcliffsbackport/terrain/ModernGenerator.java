package com.exiledradio.cavesandcliffsbackport.terrain;

import com.exiledradio.cavesandcliffsbackport.ExperimentalSwitches;
import com.exiledradio.backportcore.structure.FreezeTopLayer;
import com.exiledradio.backportcore.structure.ScatteredPlacement;
import com.exiledradio.backportcore.structure.StartRule;
import com.exiledradio.backportcore.structure.StructureGenerators;
import com.exiledradio.backportcore.structure.StructureSource;
import com.exiledradio.backportcore.terrain.ColumnTerrain;
import com.exiledradio.backportcore.terrain.ModernGeneration;
import com.exiledradio.backportcore.terrain.DecorationSource;
import com.exiledradio.backportcore.terrain.TerrainSource;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.backportcore.worldgen.FeatureSource;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.compat.orestonevariants.OreStoneVariants;
import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BiomeSource;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ChunkFiller;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ColumnCache;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import com.exiledradio.cavesandcliffsbackport.terrain.core.SpawnSearch;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Structures;
import net.minecraft.block.BlockFalling;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldEntitySpawner;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraftforge.common.DungeonHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.event.terraingen.TerrainGen;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The chunk generator of a Caves &amp; Cliffs world: 1.18.2's overworld from y -64 to 319, from the terrain core.
 *
 * <ul>
 *   <li>{@link #generateChunk}: the {@link Pipeline} finishes the chunk (noise fill, biomes, surface and carvers on
 *       worker threads ahead of need; then the placed features of every chunk around it, in 1.18's step order), and
 *       its blocks go straight into the chunk's 24 sections ({@code height.HeightLayout} slots). The column biomes
 *       are 1.18's at each column's top block, as 1.12 biomes ({@link BiomeMap}). 1.12's structures get their
 *       starts from 1.18's structure sets ({@link ModernStructures}).</li>
 *   <li>{@link #populate}: what 1.12 still does after the terrain: the structures' pieces, and the animals of
 *       world generation. No 1.12 lakes, dungeons, ores, trees or snow: the 1.18 features did all that. Other
 *       mods' world generators run after it as in any world; this mod's own 1.17 ones step aside
 *       ({@link ModernTerrain#owns}).</li>
 * </ul>
 */
public final class ModernGenerator implements IChunkGenerator, TerrainSource, StructureSource, FeatureSource, ModernGeneration, DecorationSource,
        FreezeTopLayer.Climate {

    /** How far around each asked-for chunk the workers fill ahead, in chunks. */
    static final int PREFETCH = 4;

    private final World world;
    private final ModernTerrain terrain;
    private final Pipeline pipeline;
    private final StateMap states = new StateMap();
    private final SectionWriter sections = new SectionWriter(this.states);
    private final boolean features;
    private final boolean sky;
    private final Random rand = new Random();
    private final ModernStructures structures;
    /** 1.12's villages where 1.18 starts villages, or null where a backport builds them instead ({@link #villages}). */
    @Nullable
    private final ModernStructures.Village village;
    /**
     * The village generator in use: {@link #village}, or the one a backport put in its place through Backport Core's
     * {@code StructureGenerators} (Village &amp; Pillage's 1.14 villages, which ask {@link #startRule} where they start).
     */
    private final MapGenStructure villages;
    private final ModernStructures.Temple temple;
    private final ModernStructures.Monument monument;
    private final net.minecraft.world.gen.structure.MapGenMineshaft mineshaft;
    /** Better Caves' carvers from y 0 up, or null (caves.YungCaves). */
    private final com.exiledradio.cavesandcliffsbackport.caves.YungCaves.Carvers yungCaves;
    private final ModernStructures.Stronghold stronghold;
    private final ModernStructures.Mansion mansion;
    /** Heights before any chunk exists (structures, villages, the spawn), on the server thread. */
    private final ChunkFiller heights;
    private final char[] column = new char[OverworldNoise.HEIGHT];
    /** Waterlogged positions of generated chunks, placed once the chunk is in the world ({@link #placeWater}). */
    private final Map<Long, long[]> water = new HashMap<>();
    /** Another mod's builder over the finished chunks (Lost Cities' cities, {@code compat.lostcities}), or null. */
    private volatile ChunkOverlay overlay;

    /** Sets the builder over this generator's finished chunks (one per world; set before the first chunk). */
    public void overlay(@Nullable ChunkOverlay overlay) {
        this.overlay = overlay;
    }

    /** The builder over this generator's finished chunks, or null. */
    @Nullable
    public ChunkOverlay overlay() {
        return this.overlay;
    }
    /** The aquifer's fluid-update flag, for the openings 1.12's population makes ({@link FluidUpdates}). */
    public com.exiledradio.cavesandcliffsbackport.terrain.core.FluidMarks fluidMarks() {
        return pipeline.fluidMarks();
    }

    /** The structure pieces' terrain adaptation for the fills (null without structures). */
    private final StructureBeards beards;
    /** Held chunks across restarts (null for a world without a save directory). */
    private final HeldStore store;
    /** An upgraded world's old chunks ({@code upgrade.WorldUpgrade}), or null. */
    @Nullable
    private final UpgradeTerrain upgrade;
    /** 1.18's biomes in three dimensions for loaded chunks: mob spawning, the axolotls' lush caves. */
    final ChunkBiomes biomes3d;
    /** Other backports' newer placed features (Tricky Trials' spring plants), or null for none. */
    @Nullable
    private final ModernFeatures modern;
    /**
     * Other mods' metals' large ore veins ({@code height.moddedOreVeins}), placed over each finished chunk's plain
     * stone and deepslate, or null for none.
     */
    @Nullable
    private final com.exiledradio.cavesandcliffsbackport.ores.OreVeins oreVeins;
    /**
     * Whether Tricky Trials' own spring patches run here (a VEGETATION request per chunk): only where the world's
     * feature lists are older than 1.21.11's. With 1.21.11's or 26.3's lists the core places them in-step.
     */
    private final boolean modernVegetation;

    /** Data packs' structures, built as each chunk is decorated; null where they are built after. */
    @Nullable
    private StructureBlocks packBlocks;

    /** For a Cubic Chunks world, whose structures are built cube by cube. */
    public void structuresAfterDecoration() {
        this.pipeline.structures(null);
    }

    /** Time spent writing finished chunks into 1.12 chunks, for the benchmark. */
    public long writeNanos;
    public long chunks;
    /** Whose code 1.18.2's own features run (terrain.core.Rules). */
    private final int rules;
    /**
     * Not the world's chunk generator: another mod's (RTG, OTG) makes the chunks from y 0 up, and this one gives each
     * its part below y 0 as it is made or first loads ({@link #hybridChunkMade}, {@link #upgradeChunk}). It touches
     * none of the world's structure generators.
     */
    final boolean hybrid;

    /** The terrain this generator makes ({@link ModernLocate}). */
    ModernTerrain terrain() {
        return terrain;
    }

    ModernGenerator(World world, ModernTerrain terrain) {
        this(world, terrain, false);
    }

    ModernGenerator(World world, ModernTerrain terrain, boolean hybrid) {
        this.hybrid = hybrid;
        this.world = world;
        this.terrain = terrain;
        this.features = world.getWorldInfo().isMapFeaturesEnabled();
        this.sky = world.provider.hasSkyLight();
        this.pipeline = new Pipeline(terrain.noise, terrain.climate, ModernTerrain.threads(), ModernTerrain.cap());
        this.rules = ModernTerrain.installedRules();
        this.pipeline.rules(this.rules);
        this.pipeline.hostedOres(OreStoneVariants.isActive());
        if (this.rules != com.exiledradio.cavesandcliffsbackport.terrain.core.Rules.V118) {
            CavesAndCliffsBackport.LOGGER.info("1.18 terrain: 1.18.2's features run {}'s code (the newest backport installed).",
                    com.exiledradio.cavesandcliffsbackport.terrain.core.Rules.name(this.rules));
        }
        this.states.resolveAll();
        this.oreVeins = world.provider.getDimension() == 0
                ? com.exiledradio.cavesandcliffsbackport.ores.OreVeins.of(terrain.noise, this.states.state(BlockCodes.GRANITE),
                        this.states.state(BlockCodes.TUFF))
                : null;
        // Dynamic Trees grows its own trees where it cancels vanilla's; the 1.18 trees step aside there. Asked on the
        // server thread, which finishes chunks.
        com.exiledradio.cavesandcliffsbackport.terrain.core.Decorator.TreeGate trees = DynamicTreesGate.of(world, terrain.map);
        this.dynamicTrees = trees instanceof DynamicTreesGate ? (DynamicTreesGate) trees : null;
        com.exiledradio.cavesandcliffsbackport.terrain.core.Decorator.TreeGate gate = ModDecoration.gate(trees, ModDecoration.quarkStones());
        // Tricky Trials' 1.21.5 spring plants. The core places the newer tree selectors (fallen trees, leaf litter),
        // the flowered cactus and, with 1.21.11's or 26.3's lists, the new patches; Tricky Trials' own patches run
        // only for older lists (see ModernFeatures). Game Drops' dappled forest is the core's too.
        this.modern = ModernFeatures.of(trees);
        this.modernVegetation = this.modern != null
                && (terrain.editions & (com.exiledradio.cavesandcliffsbackport.terrain.core.Editions.SPRING
                        | com.exiledradio.cavesandcliffsbackport.terrain.core.Editions.GAME_DROPS)) == 0;
        if (this.modern != null) {
            CavesAndCliffsBackport.LOGGER.info("Tricky Trials is installed: 1.21.5's spring plants grow in the 1.18 terrain"
                    + "{}.", this.modernVegetation ? " (its own patches, for this world's older lists)" : "");
        }
        // Other mods' biomes: the 1.18 trees and plants step aside where one decorates the chunk instead.
        ModdedBiomes moddedBiomes = terrain.map.modded();
        if (moddedBiomes != null) {
            gate = ModDecoration.gate(gate, moddedBiomes.gate(new ModernBiomeProvider(terrain.noise, terrain.climate, terrain.map)));
        }
        this.pipeline.treeGate(gate);
        ColumnCache columns = new ColumnCache(terrain.noise);
        this.heights = new ChunkFiller(terrain.noise, columns);
        this.structures = new ModernStructures(new Structures(terrain.noise, columns,
                new BiomeSource(terrain.noise, columns, terrain.climate)));
        ModernStructures.Village own = structures.new Village(this);
        this.villages = hybrid ? own
                : StructureGenerators.replace(world, com.exiledradio.backportcore.structure.Structures.VILLAGE, own);
        this.village = this.villages == own && !hybrid ? own : null;
        this.temple = structures.new Temple(this);
        this.monument = structures.new Monument();
        this.mineshaft = hybrid ? structures.new Mineshaft()
                : com.exiledradio.cavesandcliffsbackport.caves.YungCaves.mineshafts(structures.new Mineshaft());
        this.yungCaves = hybrid ? null : com.exiledradio.cavesandcliffsbackport.caves.YungCaves.carvers(world);
        if (this.yungCaves != null) {
            // Before any feature, so nothing grows over a hole cut later (and before the store replays held chunks).
            final com.exiledradio.cavesandcliffsbackport.caves.YungCaves.Carvers yung = this.yungCaves;
            final StateMap codes = this.states;
            this.pipeline.setLateCarver((cx, cz, blocks) -> yung.carve(world, cx, cz, blocks, codes));
            Pipeline.WorkerCarvers workers = com.exiledradio.cavesandcliffsbackport.caves.YungCaves.workerCarvers(world,
                    this.pipeline.workerThreads(), codes);
            if (workers != null) {
                Pipeline.carveReport = CavesAndCliffsBackport.LOGGER::info;
                this.pipeline.setWorkerCarvers(workers, ExperimentalSwitches.on("cavesandcliffs.verifyWorkerCarvers"));
            }
        }
        this.stronghold = structures.new Stronghold();
        this.mansion = structures.new Mansion(this);
        this.biomes3d = new ChunkBiomes(world, terrain);
        if (this.features && !hybrid) {
            this.beards = new StructureBeards(world, this.village, this.stronghold);
            this.pipeline.setBeards(this.beards);
        } else {
            this.beards = null;
        }
        com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade upgrade =
                com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade.of(world);
        if (upgrade != null && world instanceof net.minecraft.world.WorldServer) {
            // An old world upgraded to y -64..319: its old chunks get their part below 0, new ones blend toward them.
            this.upgrade = new UpgradeTerrain((net.minecraft.world.WorldServer) world, upgrade, this.states);
            this.pipeline.setUpgrades(this.upgrade);
            if (upgrade.hybrid()) {
                CavesAndCliffsBackport.LOGGER.info("{} world from y -64 to 319: {}'s terrain from y 0 up, 1.18's below "
                        + "({} chunks done so far).", world.getWorldInfo().getTerrainType().getName(),
                        world.getWorldInfo().getTerrainType().getName(), upgrade.doneCount());
            } else {
                CavesAndCliffsBackport.LOGGER.info("Upgraded world: {} old chunks, {} of them upgraded below y 0 so far.",
                        upgrade.oldCount(), upgrade.doneCount());
            }
        } else {
            this.upgrade = null;
        }
        java.io.File dir = world.getSaveHandler().getWorldDirectory();
        if (dir != null && world instanceof net.minecraft.world.WorldServer) {
            this.store = new HeldStore((net.minecraft.world.WorldServer) world, dir);
            if (this.upgrade != null) {
                final UpgradeTerrain u = this.upgrade;
                this.store.upgrading = u::upgrades;
            }
            if (this.features && !hybrid) {
                // Before the store's chunks and journal are read: they hold these codes.
                this.packBlocks = StructureBlocks.open((net.minecraft.world.WorldServer) world, this.states,
                        new java.io.File(dir, CavesAndCliffsBackport.MOD_ID + "_terrain"));
                this.pipeline.structures(this.packBlocks);
            }
            this.store.loadState();
            this.pipeline.setStore(this.store);
            this.store.open(this.pipeline);
        } else {
            this.store = null;
        }
        CavesAndCliffsBackport.LOGGER.info("1.18 terrain for {}: {} worker threads, up to {} chunks held ahead.",
                world.getWorldInfo().getWorldName(), ModernTerrain.threads(), ModernTerrain.cap());
    }

    public Pipeline pipeline() {
        return pipeline;
    }

    /** Other mods' metals' ore veins in this world, or null for none. */
    @Nullable
    public com.exiledradio.cavesandcliffsbackport.ores.OreVeins oreVeins() {
        return oreVeins;
    }

    /** Other backports' newer placed features, or null for none. */
    @Nullable
    ModernFeatures modern() {
        return modern;
    }

    /** Whether other backports' newer placed features (Tricky Trials' spring plants) grow in this world. */
    public boolean hasModernFeatures() {
        return modern != null;
    }

    /**
     * Gives a second pipeline (the self-test's) this world's decoration in the core: the feature rules.
     */
    public void sameDecoration(Pipeline other) {
        other.rules(rules);
        other.hostedOres(OreStoneVariants.isActive());
    }

    /** Whose code 1.18.2's features run ({@code terrain.core.Rules}): the newest installed backport's. */
    public int rules() {
        return rules;
    }

    /** The newer versions' biomes this world has ({@code terrain.core.Editions} flags). */
    public int editions() {
        return terrain.editions;
    }

    /** The world's vanilla preset ({@code terrain.core.Presets}), from its generator options. */
    public int preset() {
        return terrain.noise.preset;
    }

    /** The structure pieces' terrain adaptation, for the self-test's second pipeline (null without structures). */
    public Pipeline.BeardSource beards() {
        return beards;
    }

    /** Once per world tick, on the server thread: packs the held chunks once generation goes quiet. */
    public void tick() {
        pipeline.tick();
    }

    /** Saves the held chunks decoration wrote into and the decoration state, for a restart (when the world saves). */
    public void saveHeld() {
        if (store != null) {
            store.recover(pipeline);
            int n = pipeline.saveHeld();
            store.saveState(pipeline.lsn());
            store.checkpoint();
            if (n > 0) {
                CavesAndCliffsBackport.LOGGER.debug("Saved {} held chunks of {}.", n, world.getWorldInfo().getWorldName());
            }
        }
    }

    /** The game is about to write a chunk of this world (ChunkDataEvent.Save): the decoration journal goes first. */
    void beforeChunkSave() {
        if (store != null) {
            store.beforeChunkSave();
        }
    }

    /** Waits for every held chunk handed to the store to be written (the self-test). */
    public void flushHeld() {
        if (store != null) {
            store.flush();
        }
    }

    void shutdown() {
        saveHeld();
        if (store != null) {
            store.close();
        }
        pipeline.shutdown();
        if (packBlocks != null) {
            packBlocks.close();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Generation

    /** Dynamic Trees' gate, which grows the add-on's trees the 1.18 terrain hands it ({@link DynamicTreesGate#growHanded}). */
    @javax.annotation.Nullable
    private DynamicTreesGate dynamicTrees;

    @Override
    public Chunk generateChunk(int x, int z) {
        if (store != null) {
            store.recover(pipeline);
        }
        Pipeline.Proto p = pipeline.finish(x, z);
        long t = System.nanoTime();
        final Chunk chunk = new Chunk(this.world, x, z);
        writeSections(chunk, p);
        if (this.oreVeins != null) {
            this.oreVeins.apply(chunk, p.blocks, Integer.MAX_VALUE);
        }
        final long[][] wet = {null};
        final int[] wetCount = {0};
        column(chunk, p, new Specials() {
            @Override
            public void tile(BlockPos pos, net.minecraft.tileentity.TileEntity te) {
                chunk.addTileEntity(pos, te);
            }

            @Override
            public void water(long pos) {
                if (wet[0] == null) {
                    wet[0] = new long[16];
                } else if (wetCount[0] == wet[0].length) {
                    wet[0] = java.util.Arrays.copyOf(wet[0], wetCount[0] * 2);
                }
                wet[0][wetCount[0]++] = pos;
            }
        });
        if (wet[0] != null) {
            synchronized (this.water) {
                this.water.put(ChunkPos.asLong(chunk.x, chunk.z), java.util.Arrays.copyOf(wet[0], wetCount[0]));
            }
        }
        moddedSurface(chunk, p);
        ChunkOverlay o = this.overlay;
        if (o != null) {
            java.util.function.LongPredicate changed = o.chunkMade(chunk);
            if (changed != null) {
                synchronized (this.water) {
                    long key = ChunkPos.asLong(chunk.x, chunk.z);
                    long[] w = this.water.get(key);
                    if (w != null) {
                        // Water kept in a block the overlay replaced would land in its block.
                        long[] kept = java.util.Arrays.stream(w).filter(pos -> !changed.test(pos)).toArray();
                        if (kept.length == 0) {
                            this.water.remove(key);
                        } else {
                            this.water.put(key, kept);
                        }
                    }
                }
            }
        }
        chunk.generateSkylightMap();
        writeNanos += System.nanoTime() - t;
        chunks++;
        pipeline.prefetch(x, z, PREFETCH);
        return chunk;
    }

    /**
     * Where a finished chunk's blocks that need more than their state go: a tile entity (a chest's loot, a spawner's
     * mob, a nest's bees) and water kept in a block. A Cubic Chunks world hands them to the cube that holds them.
     */
    public interface Specials {
        void tile(BlockPos pos, net.minecraft.tileentity.TileEntity te);

        void water(long pos);
    }

    /**
     * A column of a Cubic Chunks world ({@code cubic.CubicGenerator}): everything {@link #generateChunk} does but
     * writing the blocks, which the cubes take from the returned chunk's codes ({@link Pipeline.Proto#blocks}, final
     * once finished).
     */
    public Pipeline.Proto generateColumn(Chunk column, Specials specials) {
        int x = column.x;
        int z = column.z;
        Pipeline.Proto p = pipeline.finish(x, z);
        long t = System.nanoTime();
        column(column, p, specials);
        writeNanos += System.nanoTime() - t;
        chunks++;
        pipeline.prefetch(x, z, PREFETCH);
        return p;
    }

    /** The 1.12 state of every block code ({@link StateMap}), for the cubes. */
    public net.minecraft.block.state.IBlockState[] states() {
        net.minecraft.block.state.IBlockState[] out = new net.minecraft.block.state.IBlockState[BlockCodes.count()];
        for (int c = 0; c < out.length; c++) {
            out[c] = this.states.state(c);
        }
        return out;
    }

    /** The steps of a finished chunk after its blocks: the 3D biomes, its specials, updates, column biomes, starts. */
    private void column(Chunk chunk, Pipeline.Proto p, Specials specials) {
        int x = chunk.x;
        int z = chunk.z;
        biomes3d.put(x, z, p.quarts.clone());
        java.util.function.BiConsumer<Long, char[]> hook = onFinished;
        if (hook != null) {
            hook.accept(ChunkPos.asLong(x, z), p.blocks);
        }
        this.rand.setSeed((long) x * 341873128712L + (long) z * 132897987541L);
        specials(x, z, p.blocks, specials);
        // 1.18's fluid ticks and post-processing, run once the chunk's neighbors are in the world.
        FluidUpdates.put(chunk, !this.modernVegetation ? p.updates : ModernFeatures.withVegetation(p.updates));
        byte[] biomes = chunk.getBiomeArray();
        int[] ids = new int[256];
        BiomeMap map = terrain.map;
        for (int c = 0; c < 256; c++) {
            // Pipeline columns are x * 16 + z; 1.12's biome array is z << 4 | x.
            int i = (c & 15) << 4 | c >> 4;
            ids[i] = map.id(p.surfaceBiomes[c], (x << 4) + (c >> 4), (z << 4) + (c & 15));
            biomes[i] = (byte) ids[i];
        }
        // Roughly Enough IDs / Just Enough IDs: getBiomeArray() was a throwaway copy; the full ids (above 255 too) go
        // to their int array.
        com.exiledradio.cavesandcliffsbackport.height.IdsCompat.generated(chunk, ids);
        if (this.features) {
            this.mineshaft.generate(this.world, x, z, null);
            this.villages.generate(this.world, x, z, null);
            this.stronghold.generate(this.world, x, z, null);
            this.temple.generate(this.world, x, z, null);
            this.monument.generate(this.world, x, z, null);
            this.mansion.generate(this.world, x, z, null);
        }
    }

    /**
     * Other mods' biomes ({@link ModdedBiomes}): in a column whose 1.18 biome a modded one replaces, the soil the 1.18
     * surface rule laid (grass, dirt, sand, snow and what lies under them, down to the stone) becomes the modded
     * biome's top and filler blocks, as its 1.12 surface would be; under water only a sea floor the biome names
     * (Biomes O' Plenty's) replaces it. Rock, ice and terracotta stay 1.18's. Not in a Cubic Chunks world (its cubes
     * take the block codes).
     */
    private void moddedSurface(Chunk chunk, Pipeline.Proto p) {
        ModdedBiomes modded = terrain.map.modded();
        if (modded == null) {
            return;
        }
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        char[] blocks = p.blocks;
        int x0 = chunk.x << 4;
        int z0 = chunk.z << 4;
        for (int c = 0; c < 256; c++) {
            int host = p.surfaceBiomes[c];
            if (!modded.hosts(host)) {
                continue;
            }
            ModdedBiomes.Entry e = modded.at(x0 + (c >> 4), z0 + (c & 15), host);
            if (e == null) {
                continue;
            }
            int base = c * Pipeline.HEIGHT;
            boolean wet = false;
            int i = Pipeline.HEIGHT - 1;
            for (; i >= 0; i--) {
                int code = blocks[base + i];
                if (code == BlockCodes.AIR) {
                    continue;
                }
                if (code == BlockCodes.WATER || code == BlockCodes.ICE) {
                    wet = true;
                    continue;
                }
                net.minecraft.block.material.Material m = this.states.state(code).getMaterial();
                if (m == net.minecraft.block.material.Material.WATER) {
                    wet = true;
                    continue;
                }
                if (!m.isSolid() || m == net.minecraft.block.material.Material.LEAVES || m == net.minecraft.block.material.Material.WOOD
                        || m == net.minecraft.block.material.Material.GOURD || m == net.minecraft.block.material.Material.CACTUS
                        || m == net.minecraft.block.material.Material.PLANTS) {
                    continue;
                }
                break;
            }
            if (i < 0 || !topSoil(blocks[base + i])) {
                continue;
            }
            net.minecraft.block.state.IBlockState top = wet ? e.seaFloor : e.top;
            net.minecraft.block.state.IBlockState under = wet ? e.seaFloor : e.filler;
            int depth = wet ? 2 : 8;
            for (int k = 0; k < depth && i - k >= 0; k++) {
                int code = blocks[base + i - k];
                if (k == 0 ? !topSoil(code) : !fillerSoil(code)) {
                    break;
                }
                net.minecraft.block.state.IBlockState state = k == 0 ? top : under;
                if (state == null) {
                    continue;
                }
                int y = Pipeline.MIN_Y + i - k;
                ExtendedBlockStorage section = sections[HeightLayout.slot(y)];
                if (section != null) {
                    section.set(c >> 4, y & 15, c & 15, state);
                }
            }
        }
    }

    private static boolean topSoil(int code) {
        switch (code) {
            case BlockCodes.GRASS_BLOCK:
            case BlockCodes.DIRT:
            case BlockCodes.PODZOL:
            case BlockCodes.COARSE_DIRT:
            case BlockCodes.MYCELIUM:
            case BlockCodes.SAND:
            case BlockCodes.RED_SAND:
            case BlockCodes.GRAVEL:
            case BlockCodes.SNOW_BLOCK:
                return true;
            default:
                return false;
        }
    }

    private static boolean fillerSoil(int code) {
        switch (code) {
            case BlockCodes.GRASS_BLOCK:
            case BlockCodes.DIRT:
            case BlockCodes.PODZOL:
            case BlockCodes.COARSE_DIRT:
            case BlockCodes.SAND:
            case BlockCodes.RED_SAND:
            case BlockCodes.SANDSTONE:
            case BlockCodes.RED_SANDSTONE:
            case BlockCodes.GRAVEL:
            case BlockCodes.SNOW_BLOCK:
                return true;
            default:
                return false;
        }
    }

    /** The finished blocks into the chunk's sections. */
    private void writeSections(Chunk chunk, Pipeline.Proto p) {
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        char[] blocks = p.blocks;
        for (int slot = 0; slot < sections.length; slot++) {
            int base = HeightLayout.slotBase(slot);
            int at = base - Pipeline.MIN_Y;
            if (at >= 0 && at + 16 <= Pipeline.HEIGHT) {
                sections[slot] = this.sections.write(blocks, base, this.sky);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Upgraded worlds (upgrade.WorldUpgrade)

    /** The 3D biomes of an upgraded world's chunk that are not the noise's, in its save. */
    private static final String BIOMES_3D = CavesAndCliffsBackport.MOD_ID + ":Biomes3D";

    /** Whether this pipeline gives another mod's chunks (RTG, OTG) their part below y 0 ({@link #hybrid}). */
    public boolean isHybrid() {
        return this.hybrid;
    }

    /** Whether this world is an old one upgraded to y -64..319. */
    public boolean upgraded() {
        return this.upgrade != null;
    }

    /**
     * ChunkDataEvent.Load in an upgraded world: a chunk the 0-255 world saved (no section list of the extended world
     * in its save) gets its part below y 0 now, before it joins the world; a chunk saved since gets its 3D biomes back.
     */
    void chunkLoaded(Chunk chunk, net.minecraft.nbt.NBTTagCompound nbt) {
        if (this.upgrade == null) {
            return;
        }
        net.minecraft.nbt.NBTTagCompound level = nbt.getCompoundTag("Level");
        if (level.hasKey(com.exiledradio.cavesandcliffsbackport.height.HeightHooks.SECTIONS)) {
            byte[] q = level.getByteArray(BIOMES_3D);
            if (q.length == Pipeline.QUARTS) {
                this.biomes3d.put(chunk.x, chunk.z, q);
            }
            if (this.hybrid) {
                // Saved by the extended world: it has its part below 0 (a lost state file must not give it twice).
                this.upgrade.upgrade.markDone(chunk.x, chunk.z);
                if (!OldFloor.looked(level)) {
                    repairFloor(chunk);
                }
            }
            return;
        }
        if (this.upgrade.upgrade.isOld(chunk.x, chunk.z)) {
            upgradeChunk(chunk);
        }
    }

    /**
     * A hybrid world's chunk saved before {@link OldFloor}: one that got nothing below y 0, having no bedrock, gets its
     * part now; any other has the liquid on y 0 held up.
     */
    private void repairFloor(Chunk chunk) {
        if (!OldFloor.nothingBelow(chunk.getBlockStorageArray())) {
            OldFloor.seal(this.world, chunk, this.states.state(BlockCodes.DEEPSLATE));
            return;
        }
        this.upgrade.upgrade.markPending(chunk.x, chunk.z);
        if (upgradeChunk(chunk)) {
            chunk.generateSkylightMap();
        }
    }

    /** ChunkDataEvent.Save in an upgraded world: the 3D biomes of a chunk near old ones (blended or retrogen). */
    void chunkSaving(Chunk chunk, net.minecraft.nbt.NBTTagCompound nbt) {
        if (this.upgrade == null || !this.upgrade.upgrade.oldWithin(chunk.x, chunk.z,
                com.exiledradio.cavesandcliffsbackport.terrain.core.Blending.HEIGHT_RANGE_CHUNKS)) {
            return;
        }
        if (this.hybrid) {
            OldFloor.markLooked(nbt.getCompoundTag("Level"));
        }
        byte[] q = this.biomes3d.kept(chunk.x, chunk.z);
        if (q != null) {
            nbt.getCompoundTag("Level").setByteArray(BIOMES_3D, q);
        }
    }

    /**
     * ChunkEvent.Load in a hybrid world (another mod's generator, {@link #hybrid}): a chunk that generator just made,
     * before it populates, gets its part below y 0 as an old chunk would. A chunk from disk had its turn at
     * ChunkDataEvent.Load. Server thread.
     */
    void hybridChunkMade(Chunk chunk) {
        if (this.hybrid && this.upgrade.upgrade.pending(chunk.x, chunk.z) && upgradeChunk(chunk)) {
            // Its generator lit it before it had sections below 0 (a column open at y 0 lights down to -64).
            chunk.generateSkylightMap();
        }
    }

    /** Old chunks upgraded below y 0 this session (for the self-test). */
    public volatile int upgradedChunks;

    /**
     * 1.18's below-zero retrogen of an old chunk, as it loads: the 1.18 pipeline makes the chunk with its blocks from
     * y 0 up as they are (BelowZeroRetrogen: noise, surface, carvers and features below 0 only), and its four sections
     * below 0 go in; its bedrock at y 0..4 becomes deepslate. A chunk 1.12 never populated also gets 1.18's features
     * above 0 (its status was before features), which leave blocks the terrain does not know. A chunk with
     * no floor at y 0 ({@code WorldUpgrade.eligible}) is left as it is. Server thread.
     */
    public boolean upgradeChunk(final Chunk chunk) {
        final UpgradeTerrain u = this.upgrade;
        if (u == null) {
            return false;
        }
        int x = chunk.x;
        int z = chunk.z;
        com.exiledradio.cavesandcliffsbackport.upgrade.OldChunks.OldChunk old = u.chunks.refresh(chunk);
        if (!u.upgrade.eligible(old)) {
            u.upgrade.markDone(x, z);
            return false;
        }
        if (store != null) {
            // Old chunks load before any is generated (the spawn area): the held chunks a crash left come back first.
            store.recover(pipeline);
        }
        long t = System.nanoTime();
        Pipeline.Proto p = pipeline.finish(x, z);
        final boolean all = p.upgrade != null && p.upgrade.decorateAll;
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        if (this.hybrid && OldFloor.on()) {
            for (int c = 0; c < 256; c++) {
                int under = c * Pipeline.HEIGHT - Pipeline.MIN_Y - 1;
                if (OldFloor.leaks(sections[0], c >> 4, c & 15, this.states.state(p.blocks[under]))) {
                    p.blocks[under] = BlockCodes.DEEPSLATE;
                }
            }
        }
        for (int slot = HeightLayout.FIRST_LOW_SLOT; slot < sections.length; slot++) {
            sections[slot] = this.sections.write(p.blocks, HeightLayout.slotBase(slot), this.sky);
        }
        net.minecraft.block.state.IBlockState deepslate = this.states.state(BlockCodes.DEEPSLATE);
        final java.util.BitSet changed = all ? new java.util.BitSet(65536) : null;
        boolean[] touched = new boolean[16];
        for (int c = 0; c < 256; c++) {
            int lx = c >> 4;
            int lz = c & 15;
            int at = c * Pipeline.HEIGHT - Pipeline.MIN_Y;
            int top = all ? 256 : 5;
            for (int y = 0; y < top; y++) {
                ExtendedBlockStorage s = sections[y >> 4];
                net.minecraft.block.state.IBlockState real = s == Chunk.NULL_BLOCK_STORAGE
                        ? net.minecraft.init.Blocks.AIR.getDefaultState() : s.get(lx, y & 15, lz);
                net.minecraft.block.state.IBlockState now = null;
                if (y <= 4 && real.getBlock() == net.minecraft.init.Blocks.BEDROCK) {
                    now = deepslate;
                } else if (all) {
                    int code = p.blocks[at + y];
                    if (code != u.code(com.exiledradio.cavesandcliffsbackport.upgrade.OldChunks.stateId(real))
                            && !u.standIn(real)) {
                        now = this.states.state(code);
                        changed.set(c * 256 + y);
                    }
                }
                if (now == null || now == real) {
                    continue;
                }
                if (s == Chunk.NULL_BLOCK_STORAGE) {
                    s = new ExtendedBlockStorage(y >> 4 << 4, this.sky);
                    sections[y >> 4] = s;
                }
                s.set(lx, y & 15, lz, now);
                touched[y >> 4] = true;
            }
        }
        if (this.oreVeins != null) {
            // Below y 0 only: from 0 up the chunk keeps its old blocks (or another mod's terrain).
            this.oreVeins.apply(chunk, p.blocks, 0);
        }
        for (int i = 0; i < 16; i++) {
            if (touched[i] && sections[i] != Chunk.NULL_BLOCK_STORAGE) {
                sections[i].recalculateRefCounts();
            }
        }
        final long[][] wet = {null};
        final int[] wetCount = {0};
        this.rand.setSeed((long) x * 341873128712L + (long) z * 132897987541L);
        specials(x, z, p.blocks, new Specials() {
            private boolean kept(BlockPos pos) {
                int y = pos.getY();
                return y < 0 || changed != null && y < 256
                        && changed.get(((pos.getX() & 15) * 16 + (pos.getZ() & 15)) * 256 + y);
            }

            @Override
            public void tile(BlockPos pos, net.minecraft.tileentity.TileEntity te) {
                if (kept(pos)) {
                    chunk.addTileEntity(pos, te);
                }
            }

            @Override
            public void water(long pos) {
                if (!kept(BlockPos.fromLong(pos))) {
                    return;
                }
                if (wet[0] == null) {
                    wet[0] = new long[16];
                } else if (wetCount[0] == wet[0].length) {
                    wet[0] = java.util.Arrays.copyOf(wet[0], wetCount[0] * 2);
                }
                wet[0][wetCount[0]++] = pos;
            }
        });
        if (wet[0] != null) {
            synchronized (this.water) {
                this.water.put(ChunkPos.asLong(x, z), java.util.Arrays.copyOf(wet[0], wetCount[0]));
            }
        }
        int[] updates = !this.modernVegetation || !all ? p.updates : ModernFeatures.withVegetation(p.updates);
        int n = 0;
        int[] kept = new int[updates.length];
        for (int e : updates) {
            if (all || com.exiledradio.cavesandcliffsbackport.terrain.core.Marks.y(e) < 0
                    && com.exiledradio.cavesandcliffsbackport.terrain.core.Marks.kind(e)
                    < com.exiledradio.cavesandcliffsbackport.terrain.core.Marks.REQUEST) {
                kept[n++] = e;
            }
        }
        FluidUpdates.put(chunk, java.util.Arrays.copyOf(kept, n));
        byte[] quarts = p.quarts.clone();
        if (this.hybrid) {
            // The fill may have run before the chunk existed (as a neighbor): its biomes from y 0 up are the chunk's own.
            com.exiledradio.cavesandcliffsbackport.terrain.core.Upgrade.retrogenBiomes(quarts, this.upgrade.biomesOf(old));
        }
        this.biomes3d.put(x, z, quarts);
        if (all) {
            chunk.generateSkylightMap();
        }
        // Lava, lichen and the rest below 0 give light: 1.12 checks the chunk's light again once its neighbors load.
        chunk.setLightPopulated(false);
        chunk.markDirty();
        u.upgrade.markDone(x, z);
        writeNanos += System.nanoTime() - t;
        upgradedChunks++;
        return true;
    }

    /** Blocks that need more than their state: water kept in them, a chest's loot, a spawner's mob, a nest's bees. */
    private void specials(int cx, int cz, char[] blocks, Specials out) {
        StateMap map = this.states;
        int last = -1;
        int lastFlags = 0;
        for (int i = 0; i < blocks.length; i++) {
            int code = blocks[i];
            if (code == BlockCodes.AIR) {
                continue;
            }
            if (code != last) {
                last = code;
                lastFlags = map.flags(code);
            }
            if (lastFlags == 0 || lastFlags == StateMap.TILE) {
                continue;
            }
            int c = i / Pipeline.HEIGHT;
            BlockPos pos = new BlockPos((cx << 4) + (c >> 4), Pipeline.MIN_Y + i % Pipeline.HEIGHT, (cz << 4) + (c & 15));
            if ((lastFlags & StateMap.WATER) != 0) {
                out.water(pos.toLong());
            }
            if ((lastFlags & StateMap.CHEST) != 0) {
                // The block's own tile, not a new vanilla one: mods such as Apotheosis register their own class under
                // a vanilla id, and a vanilla tile they replaced can't be saved ("missing a mapping").
                net.minecraft.tileentity.TileEntity tile = blockTile(map.state(code));
                TileEntityChest chest = tile instanceof TileEntityChest ? (TileEntityChest) tile : new TileEntityChest();
                chest.setLootTable(LootTableList.CHESTS_SIMPLE_DUNGEON, this.rand.nextLong());
                out.tile(pos, chest);
            } else if ((lastFlags & StateMap.SPAWNER) != 0) {
                net.minecraft.tileentity.TileEntity tile = blockTile(map.state(code));
                TileEntityMobSpawner spawner = tile instanceof TileEntityMobSpawner ? (TileEntityMobSpawner) tile
                        : new TileEntityMobSpawner();
                spawner.getSpawnerBaseLogic().setEntityId(DungeonHooks.getRandomDungeonMob(this.rand));
                out.tile(pos, spawner);
            } else if ((lastFlags & StateMap.NEST) != 0) {
                net.minecraft.tileentity.TileEntity nest = Nests.create(this.world, pos, map.state(code));
                if (nest != null) {
                    out.tile(pos, nest);
                }
            } else if ((lastFlags & StateMap.SUSPICIOUS) != 0) {
                net.minecraft.tileentity.TileEntity sand = suspicious(map.state(code), pos);
                if (sand != null) {
                    out.tile(pos, sand);
                }
            } else if ((lastFlags & StateMap.PACK) != 0) {
                net.minecraft.tileentity.TileEntity tile = this.packBlocks == null ? null : this.packBlocks.tile(code, pos);
                if (tile != null) {
                    out.tile(pos, tile);
                }
            } else if ((lastFlags & StateMap.HEART) != 0) {
                net.minecraft.tileentity.TileEntity heart = naturalHeart(map.state(code));
                if (heart != null) {
                    out.tile(pos, heart);
                }
            }
        }
    }

    /** The tile entity the block itself makes for this state (another mod's class when it replaced vanilla's), or null. */
    @javax.annotation.Nullable
    private net.minecraft.tileentity.TileEntity blockTile(net.minecraft.block.state.IBlockState state) {
        try {
            return state.getBlock().hasTileEntity(state) ? state.getBlock().createTileEntity(this.world, state) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 1.20.1's DesertWellFeature.placeSusSand: the tile of Trails &amp; Tales' suspicious sand (by name) with the desert
     * well table, and the position's 1.20 BlockPos.asLong as its seed.
     */
    @javax.annotation.Nullable
    private net.minecraft.tileentity.TileEntity suspicious(net.minecraft.block.state.IBlockState state, BlockPos pos) {
        net.minecraft.tileentity.TileEntity tile = state.getBlock().createTileEntity(this.world, state);
        if (tile == null) {
            return null;
        }
        net.minecraft.nbt.NBTTagCompound tag = tile.writeToNBT(new net.minecraft.nbt.NBTTagCompound());
        tag.setString("LootTable", "trailsandtalesbackport:archaeology/desert_well");
        long seed = ((long) pos.getX() & 0x3FFFFFFL) << 38 | ((long) pos.getY() & 0xFFFL) | ((long) pos.getZ() & 0x3FFFFFFL) << 12;
        tag.setLong("LootTableSeed", seed);
        tile.readFromNBT(tag);
        return tile;
    }

    /**
     * A creaking heart a pale oak grew: its tile (Tricky Trials Backport's TileCreakingHeart, by name) marked
     * natural, as 1.21.4's CreakingHeartDecorator places it, so breaking it gives experience.
     */
    @javax.annotation.Nullable
    private net.minecraft.tileentity.TileEntity naturalHeart(net.minecraft.block.state.IBlockState state) {
        net.minecraft.tileentity.TileEntity tile = state.getBlock().createTileEntity(this.world, state);
        if (tile == null) {
            return null;
        }
        try {
            tile.getClass().getMethod("setNatural", boolean.class).invoke(tile, true);
        } catch (ReflectiveOperationException e) {
            // Another mod's heart without the method: an ordinary one.
        }
        return tile;
    }

    /**
     * Gives the waterlogged blocks of a chunk just generated their water (Backport Core's waterlogging; without
     * Fluidlogged API, nothing). Called when the chunk is loaded into the world, right after {@link #generateChunk}.
     */
    void placeWater(Chunk chunk) {
        long[] wet;
        synchronized (this.water) {
            wet = this.water.remove(ChunkPos.asLong(chunk.x, chunk.z));
        }
        if (wet == null || !Waterlogging.isAvailable()) {
            return;
        }
        // 2 | 16: no neighbor or observer updates. An observer update reads the six neighbors, and one on the chunk's
        // edge loads (and so generates) the next chunk, whose load lands back here: with Fluidlogged API installed
        // that chain ran until the stack overflowed while the spawn area was generated.
        for (long l : wet) {
            Waterlogging.setWater(this.world, BlockPos.fromLong(l), true, 2 | 16);
        }
    }

    @Override
    public void populate(int x, int z) {
        BlockFalling.fallInstantly = true;
        int i = x * 16;
        int j = z * 16;
        BlockPos blockpos = new BlockPos(i, 0, j);
        Biome biome = this.world.getBiome(blockpos.add(16, 0, 16));
        this.rand.setSeed(this.world.getSeed());
        long k = this.rand.nextLong() / 2L * 2L + 1L;
        long l = this.rand.nextLong() / 2L * 2L + 1L;
        this.rand.setSeed((long) x * k + (long) z * l ^ this.world.getSeed());
        boolean village = false;
        ChunkPos chunkpos = new ChunkPos(x, z);
        ForgeEventFactory.onChunkPopulate(true, this, this.world, this.rand, x, z, false);
        if (this.dynamicTrees != null) {
            // Dynamic Trees - Backport's cherries, mangroves and pale oaks where the 1.18 terrain put its own.
            this.dynamicTrees.growHanded(x, z, this.rand);
        }
        ChunkOverlay o = this.overlay;
        if (this.features) {
            // A chunk the overlay built over (a Lost Cities city): no surface structure lands in it.
            boolean open = o == null || !o.blocksSurfaceStructures(x, z);
            this.mineshaft.generateStructure(this.world, this.rand, chunkpos);
            village = open && this.villages.generateStructure(this.world, this.rand, chunkpos);
            boolean stronghold = this.stronghold.generateStructure(this.world, this.rand, chunkpos);
            boolean temple = open && this.temple.generateStructure(this.world, this.rand, chunkpos);
            boolean monument = open && this.monument.generateStructure(this.world, this.rand, chunkpos);
            boolean mansion = open && this.mansion.generateStructure(this.world, this.rand, chunkpos);
            // 1.18's freeze_top_layer runs after the structures; the pipeline ran it with the chunk's features, before
            // these were built, so it snows again over the columns they cover (igloos, villages, mansions).
            if (village) {
                FreezeTopLayer.afterBuilding(this.world, this.villages, x, z);
            }
            if (stronghold) {
                FreezeTopLayer.afterBuilding(this.world, this.stronghold, x, z);
            }
            if (temple) {
                FreezeTopLayer.afterBuilding(this.world, this.temple, x, z);
            }
            if (monument) {
                FreezeTopLayer.afterBuilding(this.world, this.monument, x, z);
            }
            if (mansion) {
                FreezeTopLayer.afterBuilding(this.world, this.mansion, x, z);
            }
        }
        // Other mods' generation in 1.12's dungeon and ore events (Quark's stones and underground biomes).
        ModDecoration.populate(this, this.world, x, z, village, this.modern, terrain.map.modded());
        if (TerrainGen.populate(this, this.world, this.rand, x, z, village, PopulateChunkEvent.Populate.EventType.ANIMALS)) {
            WorldEntitySpawner.performWorldGenSpawning(this.world, biome, i + 8, j + 8, 16, 16, this.rand);
        }
        if (o != null) {
            o.populated(x, z);
        }
        ForgeEventFactory.onChunkPopulate(false, this, this.world, this.rand, x, z, village);
        BlockFalling.fallInstantly = false;
    }

    @Override
    public boolean generateStructures(Chunk chunkIn, int x, int z) {
        boolean flag = false;
        if (this.features && chunkIn.getInhabitedTime() < 3600L) {
            flag |= this.monument.generateStructure(this.world, this.rand, new ChunkPos(x, z));
        }
        return flag;
    }

    /**
     * The spawn list at a position: 1.18's biome there in three dimensions ({@link ChunkBiomes}), so lush caves and
     * dripstone caves under other biomes spawn what 1.18's do; swamp huts and monuments as 1.12's.
     */
    @Override
    public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType creatureType, BlockPos pos) {
        if (this.features && creatureType == EnumCreatureType.MONSTER) {
            if (this.temple.isSwampHut(pos)) {
                return this.temple.getMonsters();
            }
            if (this.monument.isPositionInStructure(this.world, pos)) {
                return this.monument.getMonsters();
            }
        }
        return biomes3d.spawns(creatureType, pos.getX(), pos.getY(), pos.getZ());
    }

    /** A loaded chunk's stored 1.18 biomes (4 x 4 quart columns of 96, not to be written), or null. Server thread. */
    byte[] quarts(int cx, int cz) {
        return biomes3d.quarts(cx, cz);
    }

    /** The world's zoom seed: the seed's SHA-256, which a client may know (never the seed). */
    long zoomSeed() {
        return com.exiledradio.cavesandcliffsbackport.terrain.core.BiomeZoom.zoomSeed(terrain.noise.seed);
    }

    /** 1.18's biome id at a block (three dimensions: the cave biomes under the surface ones). Server thread. */
    public int biome3d(int x, int y, int z) {
        return biomes3d.biome(x, y, z);
    }

    /**
     * Backport Core's {@link FreezeTopLayer.Climate}: snow over the family's structures, built after the pipeline's
     * freeze_top_layer, by 1.18's temperatures (Biome.coldEnoughToSnow at the zoomed 3D biome), as that feature.
     */
    @Override
    public boolean coldEnoughToSnow(World world, BlockPos pos) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        return com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes.coldEnoughToSnow(biome3d(x, y, z), x, y, z);
    }

    // ---------------------------------------------------------------------------------------------
    // Backport Core's ModernGeneration: other backports' own generators of 1.18's features step aside here, and
    // their biome rules (Update Aquatic's ocean temperatures, fish, drowned) read 1.18's 3D biome.

    @Override
    public String generationVersion() {
        return "1.18.2";
    }

    @Override
    public String biomeId(int x, int y, int z) {
        return BIOME_IDS[biome3d(x, y, z)];
    }

    /** "minecraft:" + each biome's name, built once (callers ask per block; one string each, its hash kept). */
    private static final String[] BIOME_IDS = biomeIds();

    private static String[] biomeIds() {
        String[] ids = new String[com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes.count()];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = "minecraft:" + com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes.name(i);
        }
        return ids;
    }

    // ---------------------------------------------------------------------------------------------
    // Where the family's structures start (Backport Core's StructureSource)

    /**
     * 1.18.2's structure sets for the structures other backports build (Update Aquatic's shipwrecks, ocean ruins and
     * buried treasure, the Nether backport's ruined portals, Village &amp; Pillage's outposts): the terrain core's
     * placement, biome checks at the start's height and weighted choice, as for this generator's own structures.
     */
    @Nullable
    @Override
    public StartRule startRule(World world, String kind) {
        if (world != this.world || !this.features) {
            return null;
        }
        final int set;
        switch (kind) {
            case com.exiledradio.backportcore.structure.Structures.SHIPWRECK:
                set = Structures.SHIPWRECKS;
                break;
            case com.exiledradio.backportcore.structure.Structures.OCEAN_RUIN:
                set = Structures.OCEAN_RUINS;
                break;
            case com.exiledradio.backportcore.structure.Structures.BURIED_TREASURE:
                set = Structures.BURIED_TREASURES;
                break;
            case com.exiledradio.backportcore.structure.Structures.RUINED_PORTAL:
                set = Structures.RUINED_PORTALS;
                break;
            case com.exiledradio.backportcore.structure.Structures.PILLAGER_OUTPOST:
                set = Structures.PILLAGER_OUTPOSTS;
                break;
            case com.exiledradio.backportcore.structure.Structures.VILLAGE:
                // For a backport's villages in place of 1.12's (Village & Pillage's): village_plains, _desert, ...
                set = Structures.VILLAGES;
                break;
            default:
                return null;
        }
        final ScatteredPlacement grid = new ScatteredPlacement(Structures.spacing(set), Structures.separation(set),
                Structures.salt(set), Structures.triangular(set));
        return new StartRule() {
            @Override
            public ScatteredPlacement grid() {
                return grid;
            }

            @Nullable
            @Override
            public String startAt(int chunkX, int chunkZ) {
                int i = structures.startAt(set, chunkX, chunkZ);
                return i < 0 ? null : Structures.STRUCTURE_NAMES[set][i];
            }
        };
    }

    /**
     * Every 1.18.2 placed feature is the terrain core's ({@code Decorator}), with the family's blocks where their
     * backports are installed ({@link StateMap}): a backport's own generators for features 1.18 has step aside.
     */
    @Nullable
    @Override
    public String featureVersion(World world) {
        return world == this.world ? "1.18.2" : null;
    }

    @Override
    public boolean isInsideStructure(World worldIn, String structureName, BlockPos pos) {
        if (!this.features) {
            return false;
        }
        switch (structureName) {
            case "Stronghold":
                return this.stronghold.isInsideStructure(pos);
            case "Mansion":
                return this.mansion.isInsideStructure(pos);
            case "Monument":
                return this.monument.isInsideStructure(pos);
            case "Village":
                return this.villages.isInsideStructure(pos);
            case "Mineshaft":
                return this.mineshaft.isInsideStructure(pos);
            case "Temple":
                return this.temple.isInsideStructure(pos);
            default:
                return false;
        }
    }

    @Nullable
    @Override
    public BlockPos getNearestStructurePos(World worldIn, String structureName, BlockPos position, boolean findUnexplored) {
        if (!this.features) {
            return null;
        }
        switch (structureName) {
            case "Stronghold":
                return this.stronghold.getNearestStructurePos(worldIn, position, findUnexplored);
            case "Mansion":
                return this.mansion.getNearestStructurePos(worldIn, position, findUnexplored);
            case "Monument":
                return this.monument.getNearestStructurePos(worldIn, position, findUnexplored);
            case "Village":
                return this.villages.getNearestStructurePos(worldIn, position, findUnexplored);
            case "Mineshaft":
                return this.mineshaft.getNearestStructurePos(worldIn, position, findUnexplored);
            case "Temple":
                return this.temple.getNearestStructurePos(worldIn, position, findUnexplored);
            default:
                return null;
        }
    }

    @Override
    public void recreateStructures(Chunk chunkIn, int x, int z) {
        if (this.features) {
            this.mineshaft.generate(this.world, x, z, null);
            this.villages.generate(this.world, x, z, null);
            this.stronghold.generate(this.world, x, z, null);
            this.temple.generate(this.world, x, z, null);
            this.monument.generate(this.world, x, z, null);
            this.mansion.generate(this.world, x, z, null);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Heights before generation

    /**
     * 1.18's WORLD_SURFACE_WG of the bare noise terrain at block x, z (one above the top block, water included), as
     * 1.18's structures read it. Server thread.
     */
    public int surface(int x, int z) {
        synchronized (this.heights) {
            return this.heights.baseHeight(x, z, false);
        }
    }

    /** OCEAN_FLOOR_WG: one above the top block that is not water or air. */
    public int floor(int x, int z) {
        synchronized (this.heights) {
            return this.heights.baseHeight(x, z, true);
        }
    }

    /** Whether the top of the bare terrain at x, z is water. */
    public boolean wet(int x, int z) {
        synchronized (this.heights) {
            int h = this.heights.baseHeight(x, z, false);
            if (h <= OverworldNoise.MIN_Y) {
                return false;
            }
            this.heights.baseColumn(x, z, this.column);
            return BlockCodes.liquid(this.column[h - 1 - OverworldNoise.MIN_Y]);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // What this generator decorates itself (Backport Core's DecorationSource)

    private java.util.Set<String> placed;

    /**
     * Every placed feature the world's biomes list (1.18.2's, and the newer ones it has), and every block the core's
     * features put down: 1.12 hooks the
     * family's backports use to add them (bee nests on trees, say) step aside in these worlds.
     */
    @Override
    public boolean placesFeature(World world, String feature) {
        if (world != this.world) {
            return false;
        }
        java.util.Set<String> names = placed;
        if (names == null) {
            names = com.exiledradio.cavesandcliffsbackport.terrain.core.Decorator.placedFeatureNames(terrain.editions);
            for (int c = 0; c < BlockCodes.count(); c++) {
                names.add(BlockCodes.name(c));
            }
            placed = names;
        }
        return names.contains(feature);
    }

    @Nullable
    @Override
    public ColumnTerrain columnTerrain(World world) {
        return new ColumnTerrain() {
            @Override
            public int height(int x, int z) {
                return surface(x, z);
            }

            @Override
            public boolean wet(int x, int z) {
                return ModernGenerator.this.wet(x, z);
            }

            @Override
            public int floor(int x, int z) {
                return ModernGenerator.this.floor(x, z);
            }
        };
    }

    /**
     * 1.18.2's world spawn ({@code MinecraftServer.setInitialSpawn}): the chunk holding the climate's spawn position
     * ({@link SpawnSearch}), at y 64 in its middle, then the first spawnable block of that chunk or of the chunks
     * spiralling out from it, 11 by 11 ({@code PlayerRespawnLogic.getSpawnPosInChunk}). Generates the chunks it
     * looks at, as vanilla does.
     */
    BlockPos findSpawn() {
        int[] climate = climateSpawn();
        int ccx = climate[0] >> 4;
        int ccz = climate[1] >> 4;
        BlockPos spawn = new BlockPos((ccx << 4) + 8, 64, (ccz << 4) + 8);
        int x = 0;
        int z = 0;
        int dx = 0;
        int dz = -1;
        for (int i = 0; i < 121; i++) {
            if (x >= -5 && x <= 5 && z >= -5 && z <= 5) {
                BlockPos pos = spawnInChunk(ccx + x, ccz + z);
                if (pos != null) {
                    return pos;
                }
            }
            if (x == z || x < 0 && x == -z || x > 0 && x == 1 - z) {
                int t = dx;
                dx = -dz;
                dz = t;
            }
            x += dx;
            z += dz;
        }
        return spawn;
    }

    /** The climate's spawn position, {x, z} ({@link SpawnSearch}); the self-test checks the spawn against it. */
    public int[] climateSpawn() {
        return new SpawnSearch(terrain.noise, new ColumnCache(terrain.noise)).find();
    }

    /** getSpawnPosInChunk: the first column, x outer and z inner, with a spawnable block. */
    @Nullable
    private BlockPos spawnInChunk(int cx, int cz) {
        Chunk chunk = this.world.getChunk(cx, cz);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                BlockPos pos = spawnInColumn(chunk, (cx << 4) + x, (cz << 4) + z);
                if (pos != null) {
                    return pos;
                }
            }
        }
        return null;
    }

    /**
     * getOverworldRespawnPos: none where the top block is a fluid; else the block above the highest one with a full
     * top face, searching down from two above the MOTION_BLOCKING height and stopping at a fluid.
     */
    @Nullable
    private BlockPos spawnInColumn(Chunk chunk, int x, int z) {
        int min = com.exiledradio.cavesandcliffsbackport.height.Heights.minY(this.world);
        int top = com.exiledradio.cavesandcliffsbackport.height.Heights.topY(this.world);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // MOTION_BLOCKING: the highest block that blocks motion or holds a fluid. The highest non-air block
        // (WORLD_SURFACE) is at or above it; when it is that block and the block does not block motion, it is a fluid.
        int motion = min - 1;
        boolean first = true;
        for (int y = top; y >= min; y--) {
            pos.setPos(x, y, z);
            net.minecraft.block.state.IBlockState state = chunk.getBlockState(pos);
            if (state.getMaterial() == net.minecraft.block.material.Material.AIR) {
                continue;
            }
            boolean blocks = state.getMaterial().blocksMovement();
            boolean fluid = fluid(state, pos);
            if (blocks || fluid) {
                if (first && !blocks) {
                    return null;
                }
                motion = y;
                break;
            }
            first = false;
        }
        if (motion < min) {
            return null;
        }
        for (int y = Math.min(motion + 2, top); y >= min; y--) {
            pos.setPos(x, y, z);
            net.minecraft.block.state.IBlockState state = chunk.getBlockState(pos);
            if (fluid(state, pos)) {
                return null;
            }
            if (state.getBlockFaceShape(this.world, pos, net.minecraft.util.EnumFacing.UP)
                    == net.minecraft.block.state.BlockFaceShape.SOLID
                    && state.getCollisionBoundingBox(this.world, pos) != null) {
                return new BlockPos(x, y + 1, z);
            }
        }
        return null;
    }

    private boolean fluid(net.minecraft.block.state.IBlockState state, BlockPos pos) {
        return state.getMaterial().isLiquid() || Waterlogging.hasWater(this.world, pos);
    }

    /** Counters for the benchmark: where the server thread's time per chunk went. */
    public String stats() {
        Pipeline p = this.pipeline;
        long n = Math.max(1, this.chunks);
        return String.format(java.util.Locale.ROOT,
                "chunks=%d fill_ms=%.3f(x%d, workers) decorate_ms=%.3f(x%d) wait_ms=%.3f write_ms=%.3f beard_ms=%.3f"
                        + " stolen=%d held=%d packed=%d unpacked=%d pack_ms=%.3f stored=%d restored=%d threads=%d",
                this.chunks, p.fillNanos.get() / 1e6 / Math.max(1, p.filled.get()), p.filled.get(),
                p.decorateNanos / 1e6 / Math.max(1, p.decorated), p.decorated, p.waitNanos / 1e6 / n,
                this.writeNanos / 1e6 / n, p.beardNanos / 1e6 / n, p.stolen, p.held(), p.packs, p.unpacks, p.packNanos / 1e6 / n, p.stored,
                p.restored,
                ModernTerrain.threads());
    }

    /** For the self-test: whether the villages are 1.12's (false: a backport builds them in their place). */
    public boolean ownVillages() {
        return village != null;
    }

    /** For the self-test: the village generator in use (1.12's, or a backport's in its place). */
    public MapGenStructure villageGenerator() {
        return villages;
    }

    /**
     * For the self-test: the laid-out villages (or strongholds) whose 1.18 adapt_noise box reaches the chunk; no
     * villages where a backport builds them.
     */
    public List<net.minecraft.world.gen.structure.StructureStart> adaptingStartsNear(int cx, int cz, boolean strongholds) {
        List<net.minecraft.world.gen.structure.StructureStart> out = new java.util.ArrayList<>();
        if (strongholds) {
            stronghold.startsNear(world, cx, cz, out::add);
        } else if (village != null) {
            village.startsNear(world, cx, cz, out::add);
        }
        return out;
    }

    /** For the restart self-test: told each chunk's finished 1.18 blocks as the generator makes it. */
    public static volatile java.util.function.BiConsumer<Long, char[]> onFinished;

    /** For the self-test: how many chunks' 3D biomes are kept. */
    public int biomeChunks() {
        return biomes3d.size();
    }

    /** For the self-test: the pipeline's held chunk count. */
    public int held() {
        return pipeline.held();
    }
}
