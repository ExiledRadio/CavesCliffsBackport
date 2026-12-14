package com.exiledradio.cavesandcliffsbackport.terrain;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Climate;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ClimateWeights;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Editions;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.io.File;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Which worlds get 1.18 terrain, and what their biome provider and chunk generator share.
 *
 * <p>A Caves &amp; Cliffs overworld (extended height) created with this generator gets it for good: the choice is
 * saved in the world ({@code data/cavesandcliffsbackport_terrain.dat}). One created before it existed (its chunks
 * are 1.12 terrain with stone below 0) keeps that terrain, so no seam runs through it.
 */
@Mod.EventBusSubscriber(modid = CavesAndCliffsBackport.MOD_ID)
public final class ModernTerrain {

    final OverworldNoise noise;
    final Climate climate;
    final BiomeMap map;

    private static final Map<World, ModernTerrain> WORLDS = new WeakHashMap<>();

    /** The newer versions' additions this world has ({@link Editions}), decided when it was made. */
    final int editions;
    /** The world's own settings (its generator options: the Customize screen's preset and modded biomes). */
    final WorldOptions options;

    private ModernTerrain(long seed, int editions, WorldOptions options, boolean floatTerrain) {
        this.editions = editions;
        this.options = options;
        this.noise = new OverworldNoise(seed, editions, options.preset, floatTerrain);
        this.climate = weightedClimate(this.noise, editions);
        this.map = new BiomeMap();
        this.map.modded(ModdedBiomes.create(seed, this.noise, this.climate, options));
    }

    /**
     * The climate under Backport Core's biome weights ({@code biomes.weights}) for the biomes the 1.18 terrain places
     * ({@link ClimateWeights}): every installed backport's registered overworld biome by its 1.18 name. All at 1: the
     * plain climate, so the world is exactly as before. Read when the world loads.
     */
    private static Climate weightedClimate(OverworldNoise noise, int editions) {
        double[] w = new double[Biomes.COUNT];
        java.util.Arrays.fill(w, 1.0D);
        for (com.exiledradio.backportcore.worldgen.BiomeWeights.Registered r
                : com.exiledradio.backportcore.worldgen.BiomeWeights.registered()) {
            int id = ClimateWeights.biome(r.biome);
            if (id >= 0 && Biomes.overworld(id) && net.minecraftforge.fml.common.Loader.isModLoaded(r.modid)) {
                w[id] = com.exiledradio.backportcore.worldgen.BiomeWeights.weight(r.modid, r.biome);
            }
        }
        StringBuilder log = new StringBuilder();
        Climate c = ClimateWeights.create(noise, editions, w, log);
        if (log.length() > 0) {
            CavesAndCliffsBackport.LOGGER.info("Biome weights in the 1.18 terrain: {}", log);
        }
        return c;
    }

    /**
     * A world's own terrain settings: a Caves &amp; Cliffs world's generator options ({@link WorldOptions}); Normal and
     * the config's for any other world (a hybrid world's options are its own generator's).
     */
    static WorldOptions options(World world) {
        if (!(world.getWorldType() instanceof com.exiledradio.cavesandcliffsbackport.height.WorldTypeCavesAndCliffs)) {
            return WorldOptions.DEFAULT;
        }
        String raw = world.getWorldInfo().getGeneratorOptions();
        StringBuilder problem = new StringBuilder();
        WorldOptions o = WorldOptions.parse(raw, problem);
        if (problem.length() > 0) {
            CavesAndCliffsBackport.LOGGER.warn("This world's generator settings '{}' are {}: it gets Normal terrain.", raw, problem);
        }
        if (!o.equals(WorldOptions.DEFAULT)) {
            CavesAndCliffsBackport.LOGGER.info("1.18 terrain settings: {}", o);
        }
        return o;
    }

    /** The world's terrain preset ({@link com.exiledradio.cavesandcliffsbackport.terrain.core.Presets}). */
    public int preset() {
        return noise.preset;
    }

    /** The shared terrain objects of a server world that gets 1.18 terrain, or null. */
    @Nullable
    public static synchronized ModernTerrain of(World world) {
        if (world.isRemote || world.provider.getDimension() != 0
                || !(Heights.isTall(world) || com.exiledradio.cavesandcliffsbackport.cubic.CubicSupport.willBeCubic(world))) {
            return null;
        }
        ModernTerrain t = WORLDS.get(world);
        if (t == null) {
            int editions = decide(world);
            if (editions < 0) {
                return null;
            }
            t = new ModernTerrain(world.getSeed(), editions, options(world), floatTerrain(world.getSaveHandler().getWorldDirectory()));
            WORLDS.put(world, t);
        }
        return t;
    }

    private static final Map<World, ModernGenerator> GENERATORS = new WeakHashMap<>();

    /**
     * The 1.18 chunk generator for a world type's getChunkGenerator, or null for 1.12's. One per world: a Cubic Chunks
     * world asks for it twice (its cube generator, and the chunk provider it puts in place of the world's), and both
     * must be the same pipeline.
     */
    @Nullable
    public static synchronized ModernGenerator generator(World world) {
        ModernGenerator g = GENERATORS.get(world);
        if (g != null) {
            return g;
        }
        ModernTerrain t = of(world);
        if (t == null) {
            return null;
        }
        g = new ModernGenerator(world, t);
        GENERATORS.put(world, g);
        return g;
    }

    /**
     * The 1.18 pipeline of a server world: its chunk generator in a Caves &amp; Cliffs world, or in a hybrid world (another
     * mod's generator from y 0 up, {@code upgrade.WorldUpgrade#hybrid}) the one that gives each chunk its part below
     * y 0, made on first use; null for any other world.
     */
    @Nullable
    public static ModernGenerator host(World world) {
        if (!(world instanceof WorldServer)) {
            return null;
        }
        ChunkProviderServer provider = ((WorldServer) world).getChunkProvider();
        IChunkGenerator generator = provider == null ? null : provider.chunkGenerator;
        if (generator instanceof ModernGenerator) {
            return (ModernGenerator) generator;
        }
        com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade up =
                com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade.of(world);
        if (up == null || !up.hybrid() || provider == null) {
            return null;
        }
        synchronized (ModernTerrain.class) {
            ModernGenerator g = GENERATORS.get(world);
            if (g == null) {
                ModernTerrain t = of(world);
                if (t == null) {
                    return null;
                }
                g = new ModernGenerator(world, t, true);
                GENERATORS.put(world, g);
            }
            return g;
        }
    }

    /** The 1.18 biome provider for a world type's getBiomeProvider, or null for 1.12's. */
    @Nullable
    public static net.minecraft.world.biome.BiomeProvider biomeProvider(World world) {
        ModernTerrain t = of(world);
        return t == null ? null : new ModernBiomeProvider(t.noise, t.climate, t.map);
    }

    /** True when this world's chunks come from the 1.18 generator: this mod's 1.17 world generators step aside there. */
    public static boolean owns(World world) {
        if (!(world instanceof WorldServer)) {
            return false;
        }
        ChunkProviderServer provider = ((WorldServer) world).getChunkProvider();
        IChunkGenerator generator = provider == null ? null : provider.chunkGenerator;
        return generator instanceof ModernGenerator;
    }

    /** Worker threads: the config, or cores less two (one for the server thread, one for the rest), 1 to 6. */
    static int threads() {
        int configured = ModConfig.height.terrainThreads;
        if (configured > 0) {
            return configured;
        }
        return Math.max(1, Math.min(6, Runtime.getRuntime().availableProcessors() - 2));
    }

    /** Chunks held ahead at most: about 200 KB each, a sixteenth of the heap, 256 to 2048. */
    static int cap() {
        long bytes = Runtime.getRuntime().maxMemory() / 16;
        return (int) Math.max(256, Math.min(2048, bytes / (210L * 1024L)));
    }

    // ---------------------------------------------------------------------------------------------
    // The choice, saved

    /**
     * The saved key for the terrain's arithmetic: "26.3" for its floats ({@link OverworldNoise}); no key in a world made
     * before them, which keeps 1.18.2's doubles, so its new chunks still join its old ones block for block.
     */
    private static final String NOISE = "Noise";
    private static final String NOISE_263 = "26.3";

    /** Whether the world saved in dir computes its terrain in 26.3's floats; after {@link #decide} made its choice. */
    public static boolean floatTerrain(@Nullable File dir) {
        if (dir == null) {
            return true;
        }
        File file = new File(new File(dir, "data"), DATA_FILE);
        if (!file.isFile()) {
            return true;
        }
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            return NOISE_263.equals(CompressedStreamTools.readCompressed(in).getString(NOISE));
        } catch (java.io.IOException e) {
            CavesAndCliffsBackport.LOGGER.error("Could not read {}; this world's terrain is computed as 1.18.2's.", file, e);
            return false;
        }
    }

    private static final String DATA_FILE = CavesAndCliffsBackport.MOD_ID + "_terrain.dat";

    /**
     * An old world upgraded to y -64..319 (upgrade.WorldUpgrade): its new chunks get the 1.18 terrain, with the newer
     * biomes the installed backports have blocks for, as a new world would. Written before the world's generator exists.
     */
    public static void chooseModern(File dir) {
        File file = new File(new File(dir, "data"), DATA_FILE);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Terrain", "1.18");
        tag.setString("Biomes", Editions.name(installedEditions()));
        tag.setString(NOISE, NOISE_263);
        file.getParentFile().mkdirs();
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
            CompressedStreamTools.writeCompressed(tag, out);
        } catch (java.io.IOException e) {
            CavesAndCliffsBackport.LOGGER.error("Could not write {}.", file, e);
        }
    }

    /**
     * The newer versions' additions the installed backports have the blocks for: 1.19's mangrove swamp and deep dark
     * with a mod registering mud and the mangrove wood (Wild Update Backport), 1.20's cherry grove with one registering
     * the cherry wood and pink petals (Trails &amp; Tales Backport), 1.21.4's pale garden with Tricky Trials Backport
     * and its pale garden biome registered (its paleGarden.generateBiome), 26.2's sulfur caves and 26.3's dappled
     * forest with Game Drops Backport and both its biomes registered, 26.4's ice caves with those and its ice caves
     * registered (Game Drops 1.1.0). Read when a world is made.
     */
    static int installedEditions() {
        int e = Editions.NONE;
        if (ModConfig.height.newerBiomes) {
            if (blocks("mud", "mangrove_log", "mangrove_leaves", "mangrove_roots", "muddy_mangrove_roots", "mangrove_propagule")) {
                e |= Editions.WILD;
            }
            if (blocks("cherry_log", "cherry_leaves", "pink_petals")) {
                e |= Editions.CHERRY;
            }
            if (net.minecraftforge.fml.common.Loader.isModLoaded("trickytrialsbackport")
                    && net.minecraftforge.fml.common.registry.ForgeRegistries.BIOMES.containsKey(
                    new net.minecraft.util.ResourceLocation("trickytrialsbackport", "pale_garden"))) {
                // 1.21.5's placement (Tricky Trials covers up to 1.21.11), or 1.21.4's when the setting asks.
                e |= ModConfig.height.paleGarden1214 ? Editions.PALE : Editions.PALE | Editions.SPRING;
            }
            if (net.minecraftforge.fml.common.Loader.isModLoaded("gamedropsbackport")
                    && biome("gamedropsbackport", "sulfur_caves") && biome("gamedropsbackport", "dappled_forest")) {
                // 26.2's sulfur caves and 26.3's dappled forest.
                e |= Editions.GAME_DROPS;
                if (biome("gamedropsbackport", "ice_caves")) {
                    // 26.4's ice caves (Game Drops 1.1.0).
                    e |= Editions.DEEP_FREEZE;
                }
            }
        }
        return e;
    }

    /**
     * Whose code 1.18.2's own features run (terrain.core.Rules): the newest installed family backport's version, as
     * the family's rule has it (Game Drops 26.3, Tricky Trials 1.21.11, Trails &amp; Tales 1.20.1, Wild Update 1.19.2),
     * else 1.18.2's. Read when the generator is made, not saved: the features and their order stay the world's
     * biomes', and a change between two runs moves no terrain.
     */
    static int installedRules() {
        if (net.minecraftforge.fml.common.Loader.isModLoaded("gamedropsbackport")) {
            return com.exiledradio.cavesandcliffsbackport.terrain.core.Rules.V263;
        }
        if (net.minecraftforge.fml.common.Loader.isModLoaded("trickytrialsbackport")) {
            return com.exiledradio.cavesandcliffsbackport.terrain.core.Rules.V121;
        }
        if (net.minecraftforge.fml.common.Loader.isModLoaded("trailsandtalesbackport")) {
            return com.exiledradio.cavesandcliffsbackport.terrain.core.Rules.V120;
        }
        if (net.minecraftforge.fml.common.Loader.isModLoaded("wildupdatebackport")) {
            return com.exiledradio.cavesandcliffsbackport.terrain.core.Rules.V119;
        }
        return com.exiledradio.cavesandcliffsbackport.terrain.core.Rules.V118;
    }

    private static boolean biome(String namespace, String path) {
        return net.minecraftforge.fml.common.registry.ForgeRegistries.BIOMES.containsKey(
            new net.minecraft.util.ResourceLocation(namespace, path));
    }

    private static boolean blocks(String... names) {
        java.util.Set<String> want = new java.util.HashSet<>(java.util.Arrays.asList(names));
        for (net.minecraft.util.ResourceLocation id : net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS.getKeys()) {
            want.remove(id.getPath());
        }
        return want.isEmpty();
    }

    /**
     * Reads the world's saved choice, or makes it (1.18 for a world with no chunks yet, with the newer biomes the
     * installed backports have blocks for) and saves it: the editions (1.18 terrain), or -1 for 1.12's. Runs in the
     * world's constructor, before its per-world storage can save, so the file is read and written directly. A world
     * keeps its biomes when a backport is added or removed later, so no seam runs through it.
     */
    private static int decide(World world) {
        File dir = world.getSaveHandler().getWorldDirectory();
        if (dir == null) {
            return installedEditions();
        }
        File file = new File(new File(dir, "data"), DATA_FILE);
        try {
            if (file.isFile()) {
                try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
                    NBTTagCompound tag = CompressedStreamTools.readCompressed(in);
                    if (!"1.18".equals(tag.getString("Terrain"))) {
                        return -1;
                    }
                    // Worlds made before the newer biomes have no Biomes entry: 1.18.2's.
                    int e = tag.hasKey("Biomes") ? Editions.byName(tag.getString("Biomes")) : Editions.NONE;
                    if (e < 0) {
                        CavesAndCliffsBackport.LOGGER.warn("This world's 1.18 terrain has biomes from a newer version of "
                                + "this mod ({}); it gets 1.18.2's.", tag.getString("Biomes"));
                        e = Editions.NONE;
                    }
                    return e;
                }
            }
            String[] files = new File(dir, "region").list();
            boolean old = false;
            if (files != null) {
                for (String f : files) {
                    old |= f.endsWith(".mca");
                }
            }
            if (old) {
                CavesAndCliffsBackport.LOGGER.info("This Caves & Cliffs world was made before the 1.18 terrain: it keeps "
                        + "1.12's terrain (with stone below y 0), so no seam runs through it.");
            }
            int editions = old ? -1 : installedEditions();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Terrain", old ? "1.12" : "1.18");
            if (!old) {
                tag.setString("Biomes", Editions.name(editions));
                tag.setString(NOISE, NOISE_263);
                if (editions != Editions.NONE) {
                    CavesAndCliffsBackport.LOGGER.info("1.18 terrain with {}'s biomes (the installed backports have their "
                            + "blocks).", Editions.name(editions));
                }
            }
            file.getParentFile().mkdirs();
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
                CompressedStreamTools.writeCompressed(tag, out);
            }
            return editions;
        } catch (java.io.IOException e) {
            CavesAndCliffsBackport.LOGGER.error("Could not read or save {}; this world gets the 1.18 terrain.", file, e);
            return installedEditions();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Events

    /**
     * 1.18's biome id at a block of a world with 1.18 terrain (three dimensions), or -1 for any other world. In a hybrid
     * world only below y 0: from y 0 up its own generator's biomes stand, and this mod's 1.17 cave regions with them.
     */
    public static int biomeAt(World world, int x, int y, int z) {
        if (world.isRemote) {
            return -1;
        }
        ModernGenerator g = host(world);
        if (g == null || g.hybrid && y >= 0) {
            return -1;
        }
        return g.biome3d(x, y, z);
    }

    /** Packs the held chunks once a Caves &amp; Cliffs world stops generating (Pipeline.tick). */
    @SubscribeEvent
    public static void onWorldTick(net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent event) {
        if (event.phase == net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END && !event.world.isRemote) {
            ModernGenerator g = host(event.world);
            if (g != null) {
                g.tick();
            }
        }
    }

    /** The held chunks go to disk with the world, so a restart decorates the chunks beyond the explored area alike. */
    @SubscribeEvent
    public static void onWorldSave(WorldEvent.Save event) {
        World world = event.getWorld();
        ModernGenerator g = world.isRemote ? null : host(world);
        if (g != null) {
            g.saveHeld();
        }
        com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade upgrade =
                com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade.of(world);
        if (upgrade != null) {
            upgrade.save();
        }
    }

    /**
     * An upgraded world's chunk as it loads from disk, before it joins the world: an old one gets its part below
     * y 0 (ModernGenerator.chunkLoaded). Forge posts this on the server thread.
     */
    @SubscribeEvent
    public static void onChunkDataLoad(ChunkDataEvent.Load event) {
        World world = event.getWorld();
        ModernGenerator g = world == null || world.isRemote ? null : host(world);
        if (g != null) {
            g.chunkLoaded(event.getChunk(), event.getData());
        }
    }

    /**
     * The game writes a chunk only after the decoration journal has every record so far: a crash never leaves a chunk
     * on disk whose neighbors' share of its features exists only in memory.
     */
    @SubscribeEvent
    public static void onChunkSave(ChunkDataEvent.Save event) {
        World world = event.getWorld();
        ModernGenerator g = world.isRemote ? null : host(world);
        if (g != null) {
            g.beforeChunkSave();
            g.chunkSaving(event.getChunk(), event.getData());
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        World world = event.getWorld();
        ModernGenerator g = world.isRemote ? null : host(world);
        if (g != null) {
            g.biomes3d.remove(event.getChunk().x, event.getChunk().z);
        }
    }

    /**
     * A chunk the generator just made is now in the world: its waterlogged blocks get their water. In a hybrid world a
     * chunk its own generator just made gets its part below y 0 first, before it populates.
     */
    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        World world = event.getWorld();
        ModernGenerator g = world.isRemote ? null : host(world);
        if (g != null) {
            g.hybridChunkMade(event.getChunk());
            g.placeWater(event.getChunk());
        }
    }

    /** The spawn point: 1.18.2's for the seed (ModernGenerator.findSpawn). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onCreateSpawn(WorldEvent.CreateSpawnPosition event) {
        World world = event.getWorld();
        if (world.isRemote || event.isCanceled() || !owns(world)) {
            return;
        }
        BlockPos spawn = ((ModernGenerator) ((WorldServer) world).getChunkProvider().chunkGenerator).findSpawn();
        world.getWorldInfo().setSpawn(spawn);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade upgrade =
                com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade.of(world);
        if (upgrade != null) {
            upgrade.save();
        }
        ModernGenerator g = null;
        if (!world.isRemote) {
            synchronized (ModernTerrain.class) {
                g = owns(world) ? (ModernGenerator) ((WorldServer) world).getChunkProvider().chunkGenerator
                        : GENERATORS.get(world);
                if (g != null && !owns(world) && !g.hybrid) {
                    g = null;
                }
            }
        }
        if (g != null) {
            if (g.oreVeins() != null) {
                g.oreVeins().logPlaced();
            }
            g.shutdown();
        }
        synchronized (ModernTerrain.class) {
            WORLDS.remove(world);
            GENERATORS.remove(world);
        }
    }
}
