import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;

import java.util.Map;
import java.util.TreeMap;

/**
 * Ores that remember their stone (Pipeline.hostedOres, for Ore Stone Variants) must change nothing but their codes: side x side
 * chunks around 0,0 of one seed, without and with them, are the same once the host is taken off. Arguments: seed side [threads].
 * Prints what differs, the hosted ores it found and "HOSTED ORES OK", or "HOSTED ORES FAILED" and exit status 1.
 */
public final class HostedOresCheck {
    public static void main(String[] args) {
        long seed = Long.parseLong(args[0]);
        int side = Integer.parseInt(args[1]);
        int threads = args.length > 2 ? Integer.parseInt(args[2]) : 0;
        // Glow lichen's spread order carries over from one generator to the next, so both start from the same one.
        int[] order = Pipeline.lichenOrder().clone();
        char[][] plain = run(seed, side, threads, false);
        Pipeline.setLichenOrder(order);
        char[][] hosted = run(seed, side, threads, true);
        Map<String, Integer> differences = new TreeMap<>();
        Map<String, Integer> ores = new TreeMap<>();
        for (int i = 0; i < plain.length; i++) {
            for (int b = 0; b < plain[i].length; b++) {
                String was = BlockCodes.state(plain[i][b]);
                String now = BlockCodes.state(hosted[i][b]);
                if (now.contains("host=")) {
                    ores.merge(now, 1, Integer::sum);
                }
                String bare = now.replaceAll("host=[a-z]+,?", "").replace("[]", "");
                if (!was.equals(bare)) {
                    differences.merge(was + " -> " + now, 1, Integer::sum);
                }
            }
        }
        System.out.println("hosted ores: " + ores);
        System.out.println("differences: " + differences);
        boolean ok = differences.isEmpty() && !ores.isEmpty();
        System.out.println(ok ? "HOSTED ORES OK" : "HOSTED ORES FAILED");
        if (!ok) {
            System.exit(1);
        }
    }

    private static char[][] run(long seed, int side, int threads, boolean hosted) {
        Pipeline p = new Pipeline(seed, threads, 4096);
        p.hostedOres(hosted);
        char[][] chunks = new char[side * side][];
        for (int x = 0; x < side; x++) {
            for (int z = 0; z < side; z++) {
                chunks[x * side + z] = p.finish(x - side / 2, z - side / 2).blocks.clone();
            }
        }
        p.shutdown();
        return chunks;
    }
}
