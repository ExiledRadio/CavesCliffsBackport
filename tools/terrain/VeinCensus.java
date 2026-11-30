import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ChunkFiller;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ModdedVeins;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;

import java.util.Locale;

/**
 * Counts vanilla's vein blocks (the fill's copper and iron veins) against the modded veins (ModdedVeins) over
 * side x side chunks of the noise fill: blocks per kind, per metal and the y range of each.
 * Arguments: seed side metals [frequency]. Metals alternate upper, lower (metal 0 upper, 1 lower, ...).
 */
public final class VeinCensus {
    public static void main(String[] args) {
        long seed = Long.parseLong(args[0]);
        int side = Integer.parseInt(args[1]);
        int metals = Integer.parseInt(args[2]);
        double frequency = args.length > 3 ? Double.parseDouble(args[3]) : 1.0D;
        OverworldNoise noise = new OverworldNoise(seed);
        ChunkFiller filler = new ChunkFiller(noise);
        int[] up = new int[(metals + 1) / 2];
        int[] low = new int[metals / 2];
        for (int m = 0; m < metals; m++) {
            if (m % 2 == 0) {
                up[m / 2] = m;
            } else {
                low[m / 2] = m;
            }
        }
        ModdedVeins veins = new ModdedVeins(noise, up, low, frequency);
        char[] out = new char[16 * 16 * 384];
        long[] vanilla = new long[10];
        int[] vMin = new int[10];
        int[] vMax = new int[10];
        java.util.Arrays.fill(vMin, 999);
        java.util.Arrays.fill(vMax, -999);
        long[][] modded = new long[metals][4];
        int[] mMin = new int[metals];
        int[] mMax = new int[metals];
        java.util.Arrays.fill(mMin, 999);
        java.util.Arrays.fill(mMax, -999);
        long stone = 0L;
        long replaced = 0L;
        for (int i = 0; i < side * side; i++) {
            int cx = i / side - side / 2;
            int cz = i % side - side / 2;
            filler.fill(cx, cz, out);
            for (int k = 0; k < out.length; k++) {
                int c = out[k];
                int y = k % 384 - 64;
                if (c >= 4 && c <= 9) {
                    vanilla[c]++;
                    vMin[c] = Math.min(vMin[c], y);
                    vMax[c] = Math.max(vMax[c], y);
                } else if (c == BlockCodes.STONE) {
                    stone++;
                }
            }
            int n = veins.find(cx, cz, out, Integer.MAX_VALUE);
            for (int k = 0; k < n; k++) {
                int p = veins.at(k);
                int at = ModdedVeins.index(p);
                if (out[at] != BlockCodes.STONE) {
                    throw new IllegalStateException("vein over a non-stone block");
                }
                replaced++;
                int m = ModdedVeins.metal(p);
                int y = at % 384 - 64;
                modded[m][ModdedVeins.kind(p)]++;
                mMin[m] = Math.min(mMin[m], y);
                mMax[m] = Math.max(mMax[m], y);
            }
        }
        String[] names = {"", "", "", "", "copper ore", "raw copper block", "granite", "deepslate iron ore",
            "raw iron block", "tuff"};
        long vanillaAll = 0L;
        for (int c = 4; c <= 9; c++) {
            vanillaAll += vanilla[c];
            System.out.println(String.format(Locale.ROOT, "vanilla %-18s %9d  y %d..%d", names[c], vanilla[c], vMin[c], vMax[c]));
        }
        System.out.println(String.format(Locale.ROOT, "vanilla vein blocks %d; modded vein blocks %d (%.3fx), threshold %.4f, stone %d",
            vanillaAll, replaced, replaced / (double) vanillaAll, veins.threshold(), stone));
        for (int m = 0; m < metals; m++) {
            long[] k = modded[m];
            System.out.println(String.format(Locale.ROOT, "metal %d (%s): ore %d raw %d filler %d  y %d..%d  raw/ore %.4f",
                m, m % 2 == 0 ? "upper" : "lower", k[0], k[1], k[2] + k[3], mMin[m], mMax[m],
                k[1] / (double) Math.max(1L, k[0] + k[1])));
        }
    }
}
