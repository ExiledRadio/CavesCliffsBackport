package com.exiledradio.cavesandcliffsbackport.caves;

import com.exiledradio.cavesandcliffsbackport.ExperimentalSwitches;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.StateMap;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.CaveSettings;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkPrimer;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernBiomeProvider;
import net.minecraft.world.biome.BiomeProvider;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.annotation.Nullable;
import net.minecraft.world.gen.MapGenBase;
import net.minecraft.world.gen.MapGenCaves;
import net.minecraft.world.gen.MapGenRavine;
import net.minecraft.world.gen.structure.MapGenMineshaft;
import net.minecraftforge.event.terraingen.InitMapGenEvent;
import net.minecraftforge.event.terraingen.TerrainGen;
import net.minecraftforge.fml.common.Loader;

/**
 * YUNG's Better Caves and Better Mineshafts in Caves &amp; Cliffs worlds (the user's choice, 2026-12-05). Our 1.18
 * generator asks no mod for its carvers or mineshafts, so both did nothing there. With them installed:
 * <ul>
 * <li>Better Caves carves y 0 to 255 of each new chunk (its caves, caverns, water regions and ravines), on the
 * blocks our terrain laid, after 1.18's carvers and before the features; 1.18's noise caves and carvers stay below y 0 ({@link #clip});</li>
 * <li>Better Mineshafts' generator replaces 1.18's mineshafts.</li>
 * </ul>
 * Better Caves' flattened bedrock layer is left out: the bottom is at y -64. Its dimension whitelist decides where
 * it carves, as in 1.12 worlds.
 */
public final class YungCaves {

    public static final String BETTER_CAVES = "bettercaves";
    public static final String BETTER_MINESHAFTS = "bettermineshafts";
    private static final int MIN_Y = Pipeline.MIN_Y;
    private static final int HEIGHT = Pipeline.HEIGHT;
    /** Noise caves close over 8 blocks past their range: closed from y 0 up. */
    private static final int NOISE_TOP = -8;

    private static Boolean caves;

    private YungCaves() {
    }

    /** Better Caves installed and carving the overworld: our caves then stop below y 0. */
    public static boolean caves() {
        if (caves == null) {
            caves = Loader.isModLoaded(BETTER_CAVES) && whitelisted(0);
        }
        return caves;
    }

    /** Whether Better Caves' config has it carve in the dimension (its own rule: a list, or all but the End). */
    static boolean whitelisted(int dim) {
        try {
            Class<?> c = Class.forName("com.yungnickyoung.minecraft.bettercaves.config.Configuration");
            if (c.getField("enableGlobalWhitelist").getBoolean(null)) {
                return dim != 1;
            }
            for (int id : (int[]) c.getField("whitelistedDimensionIDs").get(null)) {
                if (id == dim) {
                    return true;
                }
            }
            return false;
        } catch (Throwable t) {
            return dim == 0;
        }
    }

    /** 1.18's cave settings kept below y 0: noise caves closed from y 0 up, carvers starting below it, no canyons. */
    static CaveSettings clip(CaveSettings s) {
        double[] chance = new double[3];
        int[] min = new int[3];
        int[] max = new int[3];
        for (int i = 0; i < 3; i++) {
            chance[i] = s.chance(i);
            min[i] = Math.min(s.minY(i), NOISE_TOP);
            max[i] = Math.min(s.maxY(i), NOISE_TOP);
        }
        chance[CaveSettings.CANYON] = 0.0D;
        boolean[] on = new boolean[4];
        int[] nmin = new int[4];
        int[] nmax = new int[4];
        for (int k = 0; k < 4; k++) {
            on[k] = s.on(k);
            nmin[k] = Math.min(s.noiseMinY(k), NOISE_TOP);
            nmax[k] = Math.min(s.noiseMaxY(k), NOISE_TOP);
        }
        return new CaveSettings(chance, min, max, on, nmin, nmax);
    }

    /** Better Mineshafts' generator from Forge's event, or ours when it is not installed. */
    public static MapGenMineshaft mineshafts(MapGenMineshaft ours) {
        if (!Loader.isModLoaded(BETTER_MINESHAFTS)) {
            return ours;
        }
        MapGenBase gen = TerrainGen.getModdedMapGen(new MapGenMineshaft(), InitMapGenEvent.EventType.MINESHAFT);
        if (gen instanceof MapGenMineshaft && gen.getClass().getName().startsWith("com.yungnickyoung.minecraft.bettermineshafts")) {
            CavesAndCliffsBackport.LOGGER.info("Better Mineshafts builds this world's mineshafts");
            return (MapGenMineshaft) gen;
        }
        return ours;
    }

    /** Better Caves' carvers for one world, from Forge's event as a 1.12 generator would get them; null without it. */
    public static Carvers carvers(World world) {
        if (!Loader.isModLoaded(BETTER_CAVES) || !whitelisted(world.provider.getDimension())) {
            return null;
        }
        Carvers c = fresh();
        CavesAndCliffsBackport.LOGGER.info("Better Caves carves this world from y 0 up; 1.18's caves stay below y 0");
        return c;
    }

    /** A new set of the carvers, as Forge's event hands them out (every mod's wrappers around Better Caves' own). */
    private static Carvers fresh() {
        return new Carvers(TerrainGen.getModdedMapGen(new MapGenCaves(), InitMapGenEvent.EventType.CAVE),
                TerrainGen.getModdedMapGen(new MapGenRavine(), InitMapGenEvent.EventType.RAVINE));
    }

    /**
     * Multi-Core P4, experimental (-Dcavesandcliffs.workerCarvers=true): one more set of the carvers per terrain
     * worker, made here on the server thread (1.12's MapGenBase keeps its world and random in fields, so a set is
     * one thread's), and the states the carver reads resolved now so the workers only read them. Null when off, or
     * where the world's biomes do not come from the 1.18 terrain's provider (its look-ups are per thread).
     */
    @Nullable
    public static Pipeline.WorkerCarvers workerCarvers(World world, int workers, StateMap states) {
        if (!CarveBiomes.ENABLED || workers <= 0) {
            return null;
        }
        final BiomeProvider provider = world.getBiomeProvider();
        if (!(provider instanceof ModernBiomeProvider)) {
            CavesAndCliffsBackport.LOGGER.warn("Worker carving (experimental) is off: this world's biomes come from {}, "
                    + "not the 1.18 terrain.", provider.getClass().getName());
            return null;
        }
        for (int c = 0; c < BlockCodes.count(); c++) {
            states.state(c);
            states.flags(c);
        }
        final ConcurrentLinkedQueue<Pipeline.LateCarver> sets = new ConcurrentLinkedQueue<Pipeline.LateCarver>();
        for (int i = 0; i < workers; i++) {
            final Carvers c = fresh();
            c.code(net.minecraft.init.Blocks.AIR.getDefaultState(), states);
            sets.add((cx, cz, blocks) -> {
                CarveBiomes.enter(provider);
                try {
                    return c.carve(world, cx, cz, blocks, states);
                } finally {
                    CarveBiomes.exit();
                }
            });
        }
        boolean verify = ExperimentalSwitches.on("cavesandcliffs.verifyWorkerCarvers");
        CavesAndCliffsBackport.LOGGER.info("Worker carving (experimental) is on: Better Caves carves on {} terrain workers{}.",
                workers, verify ? ", every chunk checked against the server thread's carve" : "");
        return sets::poll;
    }

    public static final class Carvers {
        private final MapGenBase caves;
        private final MapGenBase ravines;

        Carvers(MapGenBase caves, MapGenBase ravines) {
            this.caves = caves;
            this.ravines = ravines;
        }

        /**
         * Runs the carvers on y 0 to 255 of a chunk's 1.18 blocks (Pipeline's layout, codes), right after the 1.18
         * carvers and before any feature, as a 1.12 generator runs them: plants and trees then grow around the caves
         * instead of hanging over openings cut after them (they popped off on random ticks). On the server thread
         * (Pipeline.LateCarver). Changed blocks go back as codes; a state with no code keeps the block it replaced.
         *
         * @return whether any block changed
         */
        public boolean carve(World world, int cx, int cz, char[] blocks, StateMap states) {
            Primer primer = new Primer();
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int base = (x * 16 + z) * HEIGHT - MIN_Y;
                    for (int y = 0; y < 256; y++) {
                        int code = blocks[base + y];
                        IBlockState state = code != BlockCodes.AIR ? states.state(code) : null;
                        if (state != null) {
                            primer.load(x, y, z, state);
                        }
                    }
                }
            }
            char[] before = primer.copy();
            primer.loading = false;
            this.caves.generate(world, cx, cz, primer);
            this.ravines.generate(world, cx, cz, primer);
            char[] after = primer.data();
            boolean changed = false;
            for (int i = 0; i < after.length; i++) {
                // The array alone does not say it: Roughly Enough IDs keeps every block elsewhere, and Backport Core 2
                // those with ids over 4095.
                if (after[i] == before[i] && !primer.written.get(i)) {
                    continue;
                }
                int x = i >> 12 & 15;
                int z = i >> 8 & 15;
                int y = i & 255;
                int at = (x * 16 + z) * HEIGHT + y - MIN_Y;
                IBlockState state = primer.getBlockState(x, y, z);
                if (state == (blocks[at] == BlockCodes.AIR ? AIR : states.state(blocks[at]))) {
                    continue;
                }
                int code = codeOf(state, states);
                if (code >= 0) {
                    blocks[at] = (char) code;
                    changed = true;
                }
            }
            return changed;
        }

        private static final IBlockState AIR = Blocks.AIR.getDefaultState();
        /** code()'s answers. */
        private final java.util.Map<IBlockState, Integer> byState = new java.util.IdentityHashMap<>();

        private int codeOf(IBlockState state, StateMap states) {
            Integer c = byState.get(state);
            if (c == null) {
                c = code(state, states);
                byState.put(state, c);
            }
            return c;
        }

        private java.util.Map<IBlockState, Integer> codes;
        private final java.util.Set<IBlockState> unknown = new java.util.HashSet<>();

        /** The code for a state Better Caves wrote (air, water, lava, a biome's top block), or -1 for none. */
        private int code(IBlockState state, StateMap states) {
            if (codes == null) {
                codes = new java.util.HashMap<>();
                for (int c = 0; c < BlockCodes.count(); c++) {
                    if (states.flags(c) == 0) {
                        codes.putIfAbsent(states.state(c), c);
                    }
                }
            }
            Integer c = codes.get(state);
            if (c != null) {
                return c;
            }
            Block block = state.getBlock();
            if (state.getMaterial() == Material.AIR) {
                return BlockCodes.AIR;
            }
            if (block == Blocks.WATER || block == Blocks.FLOWING_WATER) {
                return BlockCodes.WATER;
            }
            if (block == Blocks.LAVA || block == Blocks.FLOWING_LAVA) {
                return BlockCodes.LAVA;
            }
            c = codes.get(block.getDefaultState());
            if (c != null) {
                return c;
            }
            if (unknown.add(state)) {
                CavesAndCliffsBackport.LOGGER.warn("Better Caves placed {}, which the 1.18 terrain has no code for: kept the block there", state);
            }
            return -1;
        }
    }

    /** A 1.12 primer that keeps no bedrock Better Caves lays: in our worlds y 0 is deepslate, not the floor. */
    static final class Primer extends ChunkPrimer {
        boolean loading = true;
        /** What the carvers set, by the index vanilla's array has. */
        final java.util.BitSet written = new java.util.BitSet(65536);
        private char[] data;

        void load(int x, int y, int z, IBlockState state) {
            super.setBlockState(x, y, z, state);
        }

        @Override
        public void setBlockState(int x, int y, int z, IBlockState state) {
            if (!loading && state.getBlock() == Blocks.BEDROCK) {
                return;
            }
            if (!loading) {
                written.set(x << 12 | z << 8 | y);
            }
            super.setBlockState(x, y, z, state);
        }

        char[] data() {
            if (data == null) {
                try {
                    java.lang.reflect.Field f = ChunkPrimer.class.getDeclaredFields()[findData()];
                    f.setAccessible(true);
                    data = (char[]) f.get(this);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
            return data;
        }

        char[] copy() {
            return data().clone();
        }

        private static int findData() {
            java.lang.reflect.Field[] fs = ChunkPrimer.class.getDeclaredFields();
            for (int i = 0; i < fs.length; i++) {
                if (fs[i].getType() == char[].class) {
                    return i;
                }
            }
            throw new IllegalStateException("ChunkPrimer has no char[]");
        }
    }
}
