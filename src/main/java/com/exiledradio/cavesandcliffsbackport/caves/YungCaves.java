package com.exiledradio.cavesandcliffsbackport.caves;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.terrain.core.CaveSettings;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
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
 * blocks our terrain laid; 1.18's noise caves and carvers stay below y 0 ({@link #clip});</li>
 * <li>Better Mineshafts' generator replaces 1.18's mineshafts.</li>
 * </ul>
 * Better Caves' flattened bedrock layer is left out: the bottom is at y -64. Its dimension whitelist decides where
 * it carves, as in 1.12 worlds.
 */
public final class YungCaves {

    public static final String BETTER_CAVES = "bettercaves";
    public static final String BETTER_MINESHAFTS = "bettermineshafts";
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
        Carvers c = new Carvers(TerrainGen.getModdedMapGen(new MapGenCaves(), InitMapGenEvent.EventType.CAVE),
                TerrainGen.getModdedMapGen(new MapGenRavine(), InitMapGenEvent.EventType.RAVINE));
        CavesAndCliffsBackport.LOGGER.info("Better Caves carves this world from y 0 up; 1.18's caves stay below y 0");
        return c;
    }

    public static final class Carvers {
        private final MapGenBase caves;
        private final MapGenBase ravines;

        Carvers(MapGenBase caves, MapGenBase ravines) {
            this.caves = caves;
            this.ravines = ravines;
        }

        /** Runs the carvers on a finished chunk's y 0 to 255; changed blocks go back into its sections. */
        public void carve(World world, Chunk chunk, boolean sky) {
            ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
            Primer primer = new Primer();
            for (int s = 0; s < 16; s++) {
                ExtendedBlockStorage es = sections[HeightLayout.slot(s << 4)];
                if (es == null || es.isEmpty()) {
                    continue;
                }
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = 0; y < 16; y++) {
                            primer.load(x, (s << 4) | y, z, es.get(x, y, z));
                        }
                    }
                }
            }
            char[] before = primer.copy();
            primer.loading = false;
            this.caves.generate(world, chunk.x, chunk.z, primer);
            this.ravines.generate(world, chunk.x, chunk.z, primer);
            char[] after = primer.data();
            for (int i = 0; i < after.length; i++) {
                if (after[i] == before[i]) {
                    continue;
                }
                int x = i >> 12 & 15;
                int z = i >> 8 & 15;
                int y = i & 255;
                int slot = HeightLayout.slot(y);
                ExtendedBlockStorage es = sections[slot];
                if (es == null) {
                    es = new ExtendedBlockStorage(y & ~15, sky);
                    sections[slot] = es;
                }
                es.set(x, y & 15, z, primer.getBlockState(x, y, z));
            }
        }
    }

    /** A 1.12 primer that keeps no bedrock Better Caves lays: in our worlds y 0 is deepslate, not the floor. */
    static final class Primer extends ChunkPrimer {
        boolean loading = true;
        private char[] data;

        void load(int x, int y, int z, IBlockState state) {
            super.setBlockState(x, y, z, state);
        }

        @Override
        public void setBlockState(int x, int y, int z, IBlockState state) {
            if (!loading && state.getBlock() == Blocks.BEDROCK) {
                return;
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
