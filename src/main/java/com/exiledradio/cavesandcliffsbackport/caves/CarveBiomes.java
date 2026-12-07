package com.exiledradio.cavesandcliffsbackport.caves;

import com.exiledradio.cavesandcliffsbackport.ExperimentalSwitches;
import net.minecraft.init.Biomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProvider;

import javax.annotation.Nullable;

/**
 * {@code World.getBiome} for another mod's carver running on a terrain worker ({@link YungCaves#workerCarvers}).
 * {@code World.getBiome} looks for a loaded chunk first, in the chunk provider's map, which only the server thread may
 * read; a carver asks about the chunk it carves, which is not loaded yet wherever it is carved, so the answer is the
 * biome provider's ({@code WorldProvider.getBiomeForCoords}: {@code getBiome(pos, PLAINS)}). The 1.18 terrain's
 * provider keeps its working state per thread. The check mode (cavesandcliffs.verifyWorkerCarvers) carves every such
 * chunk again on the server thread through the real {@code getBiome} and compares the blocks.
 *
 * <p>The call into {@link #biome} is put at the head of {@code World.getBiome} only when the JVM is started with
 * {@code -Dcavesandcliffs.workerCarvers=true} (WorldPatch); otherwise nothing of this runs.
 */
public final class CarveBiomes {

    public static final boolean ENABLED = ExperimentalSwitches.on("cavesandcliffs.workerCarvers");

    /** Workers carving right now; the server thread reads only this while it is 0. */
    private static volatile int active;
    private static final ThreadLocal<BiomeProvider> CURRENT = new ThreadLocal<BiomeProvider>();

    private CarveBiomes() {
    }

    /** From the head of {@code World.getBiome}: the provider's biome on a carving worker, otherwise null (go on as usual). */
    @Nullable
    public static Biome biome(World world, BlockPos pos) {
        if (active == 0) {
            return null;
        }
        BiomeProvider provider = CURRENT.get();
        return provider == null ? null : provider.getBiome(pos, Biomes.PLAINS);
    }

    static void enter(BiomeProvider provider) {
        CURRENT.set(provider);
        synchronized (CarveBiomes.class) {
            active++;
        }
    }

    static void exit() {
        synchronized (CarveBiomes.class) {
            active--;
        }
        CURRENT.remove();
    }
}
