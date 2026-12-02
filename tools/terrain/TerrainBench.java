import com.exiledradio.cavesandcliffsbackport.terrain.core.ChunkFiller;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ModdedVeins;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;

import java.util.Arrays;

/**
 * Times the noise fill (terrain, caves, aquifers, ore veins) on one thread.
 * Arguments: [seed] [side] [rounds] [centerChunkX] [centerChunkZ]. Each round fills side x side chunks, row by
 * row; the first round is warm-up. Prints the median and best round and a checksum of the blocks.
 * -Dveins=N also runs the modded ore vein pass (ModdedVeins) on each filled chunk, with N metals split between
 * the bands (-DveinFrequency=1 by default); the checksum then includes what it found.
 */
public final class TerrainBench {
    public static void main(String[] args) {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 42L;
        int side = args.length > 1 ? Integer.parseInt(args[1]) : 16;
        int rounds = args.length > 2 ? Integer.parseInt(args[2]) : 6;
        int centerX = args.length > 3 ? Integer.parseInt(args[3]) : 0;
        int centerZ = args.length > 4 ? Integer.parseInt(args[4]) : 0;
        char[] out = new char[16 * 16 * 384];
        int veinMetals = Integer.getInteger("veins", 0);
        double veinFrequency = Double.parseDouble(System.getProperty("veinFrequency", "1"));
        long veinBlocks = 0L;
        double[] ms = new double[rounds];
        long checksum = 0L;
        for (int round = 0; round <= rounds; round++) {
            OverworldNoise noise = new OverworldNoise(seed, 0, ToolPreset.PRESET);
            ChunkFiller filler = new ChunkFiller(noise);
            ModdedVeins veins = null;
            if (veinMetals > 0) {
                int[] up = new int[(veinMetals + 1) / 2];
                int[] low = new int[veinMetals / 2];
                for (int m = 0; m < veinMetals; m++) {
                    if (m % 2 == 0) {
                        up[m / 2] = m;
                    } else {
                        low[m / 2] = m;
                    }
                }
                veins = new ModdedVeins(noise, up, low, veinFrequency);
            }
            long found = 0L;
            long sum = 0L;
            long start = System.nanoTime();
            for (int i = 0; i < side * side; i++) {
                filler.fill(centerX - side / 2 + i / side, centerZ - side / 2 + i % side, out);
                sum = sum * 31L + Arrays.hashCode(out);
                if (veins != null) {
                    int n = veins.find(centerX - side / 2 + i / side, centerZ - side / 2 + i % side, out, Integer.MAX_VALUE);
                    for (int k = 0; k < n; k++) {
                        sum = sum * 31L + veins.at(k);
                    }
                    found += n;
                }
            }
            long took = System.nanoTime() - start;
            checksum = sum;
            veinBlocks = found;
            if (round > 0) {
                ms[round - 1] = took / 1.0E6D / (side * side);
            }
        }
        Arrays.sort(ms);
        double median = ms[rounds / 2];
        System.out.println(String.format(java.util.Locale.ROOT,
            "seed %d, %dx%d chunks at %d,%d, java %s: median %.3f ms/chunk (%.1f chunks/s), best %.3f ms/chunk, checksum %016x",
            seed, side, side, centerX, centerZ, System.getProperty("java.version"), median, 1000.0D / median, ms[0],
            checksum) + (veinMetals > 0 ? String.format(java.util.Locale.ROOT, ", modded vein blocks %d", veinBlocks) : ""));
    }
}
