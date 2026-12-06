package com.exiledradio.cavesandcliffsbackport.caves;

import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.terrain.core.CaveSettings;

import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.MapGenCaves;
import net.minecraft.world.gen.MapGenRavine;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.InitMapGenEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * The {@code caves} category's carver and noise cave settings (docs/CAVE_WEIGHTS.md). For the 1.18 terrain it is the
 * {@link CaveSettings.Source}: a snapshot, rebuilt only when a setting changed. In 1.12 world types it wraps vanilla's
 * {@link MapGenCaves} and {@link MapGenRavine}; with the defaults both call vanilla's code unchanged.
 */
public final class CaveWeights implements CaveSettings.Source {

    private static final CaveWeights INSTANCE = new CaveWeights();
    private volatile CaveSettings last = CaveSettings.VANILLA;

    private CaveWeights() {
    }

    public static void init() {
        CaveSettings.setSource(INSTANCE);
        MinecraftForge.TERRAIN_GEN_BUS.register(CaveWeights.class);
        // The cave override's check across chunk sides, at population.
        MinecraftForge.EVENT_BUS.register(CaveOverride.class);
        // The cave override changes old worlds: name it on the load confirmation.
        com.exiledradio.cavesandcliffsbackport.upgrade.LoadChanges.register(CaveOverride::loadChange);
    }

    private volatile CaveSettings clipped;
    private volatile CaveSettings clippedFrom;

    @Override
    public CaveSettings get() {
        CaveSettings raw = configured();
        if (!YungCaves.caves()) {
            return raw;
        }
        // Better Caves carves from y 0 up (YungCaves): ours below y 0 only.
        if (clippedFrom != raw) {
            clipped = YungCaves.clip(raw);
            clippedFrom = raw;
        }
        return clipped;
    }

    private CaveSettings configured() {
        CaveSettings s = last;
        ModConfig.Caves c = ModConfig.caves;
        if (s.chance(CaveSettings.CAVE) == c.caveChance && s.minY(CaveSettings.CAVE) == lo(c.caveMinY, c.caveMaxY)
                && s.maxY(CaveSettings.CAVE) == hi(c.caveMinY, c.caveMaxY)
                && s.chance(CaveSettings.CAVE_EXTRA_UNDERGROUND) == c.extraCaveChance
                && s.minY(CaveSettings.CAVE_EXTRA_UNDERGROUND) == lo(c.extraCaveMinY, c.extraCaveMaxY)
                && s.maxY(CaveSettings.CAVE_EXTRA_UNDERGROUND) == hi(c.extraCaveMinY, c.extraCaveMaxY)
                && s.chance(CaveSettings.CANYON) == c.canyonChance
                && s.minY(CaveSettings.CANYON) == lo(c.canyonMinY, c.canyonMaxY)
                && s.maxY(CaveSettings.CANYON) == hi(c.canyonMinY, c.canyonMaxY)
                && same(s, CaveSettings.CHEESE, c.cheeseCaves, c.cheeseMinY, c.cheeseMaxY)
                && same(s, CaveSettings.SPAGHETTI, c.spaghettiCaves, c.spaghettiMinY, c.spaghettiMaxY)
                && same(s, CaveSettings.ENTRANCES, c.entranceCaves, c.entranceMinY, c.entranceMaxY)
                && same(s, CaveSettings.NOODLE, c.noodleCaves, c.noodleMinY, c.noodleMaxY)) {
            return s;
        }
        CaveSettings n = new CaveSettings(
            new double[] {c.caveChance, c.extraCaveChance, c.canyonChance},
            new int[] {c.caveMinY, c.extraCaveMinY, c.canyonMinY},
            new int[] {c.caveMaxY, c.extraCaveMaxY, c.canyonMaxY},
            new boolean[] {c.cheeseCaves, c.spaghettiCaves, c.entranceCaves, c.noodleCaves},
            new int[] {c.cheeseMinY, c.spaghettiMinY, c.entranceMinY, c.noodleMinY},
            new int[] {c.cheeseMaxY, c.spaghettiMaxY, c.entranceMaxY, c.noodleMaxY});
        // Vanilla's own instance when nothing differs, so the terrain's vanilla fast paths hold.
        n = n.equals(CaveSettings.VANILLA) ? CaveSettings.VANILLA : n;
        last = n;
        return n;
    }

    private static boolean same(CaveSettings s, int kind, boolean on, int min, int max) {
        return s.on(kind) == on && s.noiseMinY(kind) == lo(min, max) && s.noiseMaxY(kind) == hi(min, max);
    }

    private static int lo(int a, int b) {
        return Math.min(a, b);
    }

    private static int hi(int a, int b) {
        return Math.max(a, b);
    }

    // ---- 1.12 world types ----

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void initMapGen(InitMapGenEvent event) {
        if (event.getNewGen() == null) {
            return;
        }
        // Only vanilla's own classes: another mod's cave generator is that mod's.
        if (event.getType() == InitMapGenEvent.EventType.CAVE && event.getNewGen().getClass() == MapGenCaves.class) {
            event.setNewGen(new OldCaves());
        } else if (event.getType() == InitMapGenEvent.EventType.RAVINE
                && event.getNewGen().getClass() == MapGenRavine.class) {
            event.setNewGen(new OldRavines());
        }
    }

    /** True when 1.12's caves are vanilla's: chance 1 and start y 0..126. */
    static boolean oldCavesVanilla() {
        ModConfig.Caves c = ModConfig.caves;
        return c.oldCaveChance == 1.0D && lo(c.oldCaveMinY, c.oldCaveMaxY) == 0 && hi(c.oldCaveMinY, c.oldCaveMaxY) == 126;
    }

    static boolean oldRavinesVanilla() {
        ModConfig.Caves c = ModConfig.caves;
        return c.oldRavineChance == 1.0D && lo(c.oldRavineMinY, c.oldRavineMaxY) == 20
            && hi(c.oldRavineMinY, c.oldRavineMaxY) == 66;
    }

    /**
     * Maps vanilla's start y (from..to) linearly onto the configured range, keeping vanilla's skew toward the
     * bottom of its range.
     */
    public static double mapY(double y, int from, int to, int min, int max) {
        int lo = lo(min, max);
        int hi = hi(min, max);
        return lo + (y - from) * (hi - lo) / (double) (to - from);
    }

    /** True with the chance multiplier times vanilla's 1 in n, drawn with one call like vanilla's nextInt(n). */
    static boolean roll(java.util.Random rand, double multiplier, int n) {
        return multiplier > 0.0D && rand.nextFloat() < multiplier / n;
    }

    /** 1.12.2's MapGenCaves, with the caves settings' chance and start y. */
    public static final class OldCaves extends MapGenCaves {
        @Override
        public void generate(World worldIn, int x, int z, ChunkPrimer primer) {
            if (CaveOverride.active(worldIn)) {
                // 1.18's caves in place of these (docs/CAVE_OVERRIDE.md).
                CaveOverride.carve(worldIn, x, z, primer);
                return;
            }
            super.generate(worldIn, x, z, primer);
        }

        @Override
        protected void recursiveGenerate(World worldIn, int chunkX, int chunkZ, int originalX, int originalZ,
                                         ChunkPrimer chunkPrimerIn) {
            if (oldCavesVanilla()) {
                super.recursiveGenerate(worldIn, chunkX, chunkZ, originalX, originalZ, chunkPrimerIn);
                return;
            }
            ModConfig.Caves c = ModConfig.caves;
            int i = this.rand.nextInt(this.rand.nextInt(this.rand.nextInt(15) + 1) + 1);
            if (!roll(this.rand, c.oldCaveChance, 7)) {
                i = 0;
            }
            for (int j = 0; j < i; ++j) {
                double d0 = (double) (chunkX * 16 + this.rand.nextInt(16));
                double d1 = mapY((double) this.rand.nextInt(this.rand.nextInt(120) + 8), 0, 126, c.oldCaveMinY,
                    c.oldCaveMaxY);
                double d2 = (double) (chunkZ * 16 + this.rand.nextInt(16));
                int k = 1;
                if (this.rand.nextInt(4) == 0) {
                    this.addRoom(this.rand.nextLong(), originalX, originalZ, chunkPrimerIn, d0, d1, d2);
                    k += this.rand.nextInt(4);
                }
                for (int l = 0; l < k; ++l) {
                    float f = this.rand.nextFloat() * ((float) Math.PI * 2F);
                    float f1 = (this.rand.nextFloat() - 0.5F) * 2.0F / 8.0F;
                    float f2 = this.rand.nextFloat() * 2.0F + this.rand.nextFloat();
                    if (this.rand.nextInt(10) == 0) {
                        f2 *= this.rand.nextFloat() * this.rand.nextFloat() * 3.0F + 1.0F;
                    }
                    this.addTunnel(this.rand.nextLong(), originalX, originalZ, chunkPrimerIn, d0, d1, d2, f2, f, f1, 0,
                        0, 1.0D);
                }
            }
        }
    }

    /** 1.12.2's MapGenRavine, with the caves settings' chance and start y. */
    public static final class OldRavines extends MapGenRavine {
        @Override
        public void generate(World worldIn, int x, int z, ChunkPrimer primer) {
            if (CaveOverride.active(worldIn)) {
                // 1.18's canyon carver runs with its caves instead.
                return;
            }
            super.generate(worldIn, x, z, primer);
        }

        @Override
        protected void recursiveGenerate(World worldIn, int chunkX, int chunkZ, int originalX, int originalZ,
                                         ChunkPrimer chunkPrimerIn) {
            if (oldRavinesVanilla()) {
                super.recursiveGenerate(worldIn, chunkX, chunkZ, originalX, originalZ, chunkPrimerIn);
                return;
            }
            ModConfig.Caves c = ModConfig.caves;
            if (roll(this.rand, c.oldRavineChance, 50)) {
                double d0 = (double) (chunkX * 16 + this.rand.nextInt(16));
                double d1 = mapY((double) (this.rand.nextInt(this.rand.nextInt(40) + 8) + 20), 20, 66, c.oldRavineMinY,
                    c.oldRavineMaxY);
                double d2 = (double) (chunkZ * 16 + this.rand.nextInt(16));
                float f = this.rand.nextFloat() * ((float) Math.PI * 2F);
                float f1 = (this.rand.nextFloat() - 0.5F) * 2.0F / 8.0F;
                float f2 = (this.rand.nextFloat() * 2.0F + this.rand.nextFloat()) * 2.0F;
                this.addTunnel(this.rand.nextLong(), originalX, originalZ, chunkPrimerIn, d0, d1, d2, f2, f, f1, 0, 0,
                    3.0D);
            }
        }
    }
}
