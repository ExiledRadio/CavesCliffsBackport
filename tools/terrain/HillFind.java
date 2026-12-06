import com.exiledradio.cavesandcliffsbackport.terrain.core.ColumnCache;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;

/** HillFind seed: spots on a 256-block grid with their preliminary surface (mean, min, max over 160 x 160 blocks). */
public final class HillFind {
    public static void main(String[] a) {
        long seed = Long.parseLong(a[0]);
        OverworldNoise noise = new OverworldNoise(seed);
        ColumnCache c = new ColumnCache(noise);
        for (int x = -2048; x <= 2048; x += 256) {
            for (int z = -2048; z <= 2048; z += 256) {
                int sum = 0, n = 0, min = 999, max = -999;
                for (int dx = -80; dx < 80; dx += 8) {
                    for (int dz = -80; dz < 80; dz += 8) {
                        int s = c.preliminarySurfaceLevel(x + dx, z + dz);
                        sum += s;
                        n++;
                        min = Math.min(min, s);
                        max = Math.max(max, s);
                    }
                }
                System.out.println(x + " " + z + " mean " + sum / n + " min " + min + " max " + max);
            }
        }
    }
}
