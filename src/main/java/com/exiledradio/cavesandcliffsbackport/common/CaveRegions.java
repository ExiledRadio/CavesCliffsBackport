package com.exiledradio.cavesandcliffsbackport.common;

import com.exiledradio.backportcore.worldgen.BiomeWeights;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import com.exiledradio.cavesandcliffsbackport.ModConfig;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.state.pattern.BlockMatcher;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;

/**
 * Where the cave regions are: 1.18's lush caves and dripstone caves, which 1.12.2 cannot make biomes because its
 * biomes are whole columns. Streams Dr and L decorate inside them, Ax spawns axolotls in lush ones and Mu plays
 * their music.
 *
 * <h2>The noise</h2>
 * One 3D value noise, stateless and cheap (two octaves, 16 hashes a sample): lattice cells 256 blocks wide and 48
 * tall, with a quarter-weight octave of 96 by 24 for ragged edges. Its value is in -1..1 and centered on 0.
 * <b>Dripstone</b> regions are where it is above {@link #THRESHOLD}, <b>lush</b> regions where it is below
 * {@code -THRESHOLD}: the two tails of one noise, so the two kinds never overlap and never touch. Each tail is
 * 9% of the underground (measured), in blobs two hundred to several hundred blocks across and a few tens tall.
 *
 * <h2>Weights</h2>
 * {@code biomes.weights} scales each tail's share: weight w moves that tail's threshold to where the noise is past it
 * w times as often as past {@link #THRESHOLD} ({@link #threshold}). The noise is not uniform, so the threshold comes
 * from its distribution, measured once on a fixed grid under fixed keys (no world involved, the same in every game).
 * Weight 1 is exactly {@link #THRESHOLD}, so default worlds are unchanged to the block; 0 is no region. No threshold
 * goes under {@link #MIN_THRESHOLD}, so the tails still never touch. Clients get the server's thresholds in
 * {@link PacketCaveRegions}.
 *
 * <h2>The key</h2>
 * The noise is keyed by the first eight bytes of the SHA-256 of the world seed, not by the seed: clients need the
 * regions (music) and get the key in {@link PacketCaveRegions}, and the seed itself never leaves the server, as in
 * vanilla since 1.15. Methods taking a {@code seed} take the world seed and hash it (one cached entry).
 *
 * <h2>Underground</h2>
 * A position is underground when at least {@link #COVER} blocks of natural ground ({@link #ground}) lie over it, itself
 * counted ({@link #coverTop}). The height map alone is not enough: it is the top of a tree or a roof, so the grass
 * under one passed for a cave, and lush caves grew there.
 */
public final class CaveRegions {

    public enum Region {
        NONE, LUSH, DRIPSTONE
    }

    public static final double THRESHOLD = 0.40;
    /**
     * The lowest threshold a weight can give: the two tails then stay at least 0.1 of noise apart, which is at
     * least {@code 0.1 / SLOPE_XZ}, 6 blocks.
     */
    public static final double MIN_THRESHOLD = 0.05;
    public static final int COVER = 4;

    /**
     * Lattice spacing. Until 2026-11-13 the cells were 128 and 48 wide: lush areas then came out about 2.3 times
     * narrower than 1.18.2's lush caves biome (by moss-bearing chunks, chunk-weighted median 145 against 792), so
     * they read as small pockets. Twice as wide puts them at 360-870 on three seeds with the same 9% share.
     */
    private static final double XZ = 1 / 256.0, Y = 1 / 48.0, XZ2 = 1 / 96.0, Y2 = 1 / 24.0;

    /**
     * The most the noise changes per block along x or z, and along y. Each octave is a trilinear blend of lattice
     * values in -1..1 through smoothstep (slope at most 1.5), so per cell it changes by at most 2 * 1.5 = 3.
     */
    public static final double SLOPE_XZ = 0.75 * 3 * XZ + 0.25 * 3 * XZ2, SLOPE_Y = 0.75 * 3 * Y + 0.25 * 3 * Y2;

    /** The last seed hashed and its key, as one object so threads never see a half-written pair. */
    private static final class Keyed {
        final long seed, key;

        Keyed(long seed, long key) {
            this.seed = seed;
            this.key = key;
        }
    }

    private static volatile Keyed last = new Keyed(0, hash(0));

    /** The thresholds for one {@code biomes.weights} array (compared by identity: a config sync makes a new one). */
    private static final class Cached {
        final String[] from;
        final double lush, dripstone;

        Cached(String[] from, double lush, double dripstone) {
            this.from = from;
            this.lush = lush;
            this.dripstone = dripstone;
        }
    }

    private static volatile Cached cached = new Cached(null, THRESHOLD, THRESHOLD);

    /** Distribution bins of |noise| over 0..1. */
    private static final int BINS = 4096;
    /** {@code tail[i]}: the samples with |noise| in bin i or above; measured on first use. */
    private static volatile long[] tail;

    /** What the server told this client: whether it has spoken, its key, its two region switches and thresholds. */
    private static volatile boolean clientKnown;
    private static volatile long clientKey;
    private static volatile boolean clientLush, clientDripstone;
    private static volatile double clientLushThreshold = THRESHOLD, clientDripstoneThreshold = THRESHOLD;

    private CaveRegions() {
    }

    // ---------------------------------------------------------------------------------------------
    // By the noise alone

    /** @return the region key of a world seed */
    public static long key(long seed) {
        Keyed k = last;
        if (k.seed != seed) {
            k = new Keyed(seed, hash(seed));
            last = k;
        }
        return k.key;
    }

    /** @return the region noise at a block of a world with this seed, -1..1 */
    public static double noise(long seed, int x, int y, int z) {
        return noiseKeyed(key(seed), x, y, z);
    }

    /** @return the region a block is in by the noise alone (no config, dimension or depth check) */
    public static Region at(long seed, int x, int y, int z) {
        return atKeyed(key(seed), x, y, z);
    }

    public static double noiseKeyed(long key, int x, int y, int z) {
        return 0.75 * value(key, x * XZ, y * Y, z * XZ) + 0.25 * value(key + 1, x * XZ2, y * Y2, z * XZ2);
    }

    /** By this server's {@code biomes.weights}. */
    public static Region atKeyed(long key, int x, int y, int z) {
        Cached t = thresholds();
        return atKeyed(key, x, y, z, t.lush, t.dripstone);
    }

    /** With explicit thresholds: lush below {@code -lush}, dripstone above {@code dripstone}. */
    public static Region atKeyed(long key, int x, int y, int z, double lush, double dripstone) {
        double n = noiseKeyed(key, x, y, z);
        return n > dripstone ? Region.DRIPSTONE : n < -lush ? Region.LUSH : Region.NONE;
    }

    /** @return this server's lush threshold, from {@code biomes.weights} (infinite: no lush regions) */
    public static double lushThreshold() {
        return thresholds().lush;
    }

    /** @return this server's dripstone threshold, from {@code biomes.weights} (infinite: no dripstone regions) */
    public static double dripstoneThreshold() {
        return thresholds().dripstone;
    }

    private static Cached thresholds() {
        Cached c = cached;
        String[] now = BiomeWeights.lines();
        if (c.from != now) {
            c = new Cached(now, threshold(CavesAndCliffsBackport.BIOME_WEIGHTS.get("lush_caves")),
                    threshold(CavesAndCliffsBackport.BIOME_WEIGHTS.get("dripstone_caves")));
            cached = c;
        }
        return c;
    }

    /**
     * @return the threshold at which a tail of the noise is {@code weight} times its share at {@link #THRESHOLD}:
     *         exactly {@link #THRESHOLD} for 1, infinite (no region) for 0, never under {@link #MIN_THRESHOLD}
     */
    public static double threshold(double weight) {
        if (weight == 1.0D) {
            return THRESHOLD;
        }
        if (!(weight > 0.0D)) {
            return Double.POSITIVE_INFINITY;
        }
        long[] t = distribution();
        double target = weight * tailAt(t, THRESHOLD);
        if (target >= t[0]) {
            return MIN_THRESHOLD;
        }
        int i = 0;
        while (i < BINS && t[i + 1] >= target) {
            i++;
        }
        // t[i] >= target > t[i + 1]: inside bin i, linearly
        double width = t[i] - t[i + 1];
        double at = (i + (width > 0 ? (t[i] - target) / width : 0.0D)) / BINS;
        return Math.max(MIN_THRESHOLD, at);
    }

    /** @return the measured share of the noise past {@code threshold} in one tail (0..0.5) */
    public static double share(double threshold) {
        long[] t = distribution();
        return 0.5 * tailAt(t, threshold) / t[0];
    }

    private static double tailAt(long[] t, double threshold) {
        if (threshold <= 0) {
            return t[0];
        }
        if (threshold >= 1) {
            return 0;
        }
        double f = threshold * BINS;
        int i = (int) f;
        return t[i] - (f - i) * (t[i] - t[i + 1]);
    }

    /**
     * The noise's distribution: |noise| under 16 fixed keys, each on a 64 x 16 x 64 grid 97 blocks across and 17 up
     * (steps that line up with no lattice), about 24 x 6 x 24 cells of the coarse octave a key. The noise is the
     * same field in every world, shifted by the key, so this stands for every world. About a million samples, once,
     * and only when a weight is not 1.
     */
    private static long[] distribution() {
        long[] t = tail;
        if (t != null) {
            return t;
        }
        long[] hist = new long[BINS + 1];
        for (int k = 0; k < 16; k++) {
            long key = hash(0x43617665L + k);
            for (int x = 0; x < 64; x++) {
                for (int z = 0; z < 64; z++) {
                    for (int y = 0; y < 16; y++) {
                        double n = Math.abs(noiseKeyed(key, x * 97, y * 17, z * 97));
                        hist[Math.min(BINS, (int) (n * BINS))]++;
                    }
                }
            }
        }
        t = new long[BINS + 2];
        for (int i = BINS; i >= 0; i--) {
            t[i] = t[i + 1] + hist[i];
        }
        tail = t;
        return t;
    }

    /**
     * A cheap test for a 16x16 area from {@code minX, minZ} between two heights: samples every 8 blocks across and
     * 4 up, so no block is more than 4 + 4 across and 2 up from a sample, and the noise there differs from it by
     * at most {@code 8 * SLOPE_XZ + 2 * SLOPE_Y}.
     *
     * @return false only if no block of it can be in a region of that kind
     */
    public static boolean mayContain(long seed, Region kind, int minX, int minZ, int minY, int maxY) {
        long key = key(seed);
        double threshold = kind == Region.LUSH ? lushThreshold() : dripstoneThreshold();
        if (Double.isInfinite(threshold)) {
            return false;
        }
        double margin = 8 * SLOPE_XZ + 2 * SLOPE_Y;
        for (int x = minX; x <= minX + 16; x += 8) {
            for (int z = minZ; z <= minZ + 16; z += 8) {
                for (int y = minY; y <= maxY + 3; y += 4) {
                    double n = noiseKeyed(key, x, y, z);
                    if (kind == Region.LUSH ? n < -threshold + margin : n > threshold - margin) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // In a world: config, dimension and world type included; on a client, the server's answer

    /** @return whether a block is in a lush region (config on, the overworld, not a flat world), by the noise */
    public static boolean lush(World world, int x, int y, int z) {
        return in(world, Region.LUSH, x, y, z);
    }

    /** @return whether a block is in a dripstone region (config on, the overworld, not a flat world), by the noise */
    public static boolean dripstone(World world, int x, int y, int z) {
        return in(world, Region.DRIPSTONE, x, y, z);
    }

    /** @return whether a block is under the ground, not only under a tree or a roof; the chunk must be loaded */
    public static boolean underground(World world, BlockPos pos) {
        return pos.getY() <= world.getHeight(pos.getX(), pos.getZ()) - COVER
                && pos.getY() <= coverTop(world, pos.getX(), pos.getZ());
    }

    /**
     * @return the highest y in a column that counts as underground: that of its {@link #COVER}th block of natural ground
     * from the top, whatever stands on or between them. Far below any world where a column has no such ground.
     */
    public static int coverTop(World world, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int bottom = com.exiledradio.backportcore.terrain.WorldHeights.minY(world);
        int left = COVER;
        for (int y = world.getHeight(x, z) - 1; y >= bottom; y--) {
            if (ground(world, m.setPos(x, y, z)) && --left == 0) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Ground a world is made of, of vanilla or a mod: no leaves, logs or water, nor what buildings are made of. */
    private static boolean ground(World world, BlockPos pos) {
        IBlockState s = world.getBlockState(pos);
        Block b = s.getBlock();
        Material mat = s.getMaterial();
        if (mat != Material.ROCK && mat != Material.GROUND && mat != Material.GRASS && mat != Material.SAND
                && mat != Material.CLAY || !s.isOpaqueCube()) {
            return false;
        }
        if (b == Blocks.STONE || b == Blocks.DIRT || b == Blocks.GRASS || b == Blocks.SAND || b == Blocks.GRAVEL
                || b == Blocks.HARDENED_CLAY || b == Blocks.STAINED_HARDENED_CLAY || b == Blocks.MYCELIUM || b == Blocks.CLAY) {
            return true;
        }
        if (b.getRegistryName() != null && "minecraft".equals(b.getRegistryName().getNamespace())) {
            return false;
        }
        // A mod's: soil by its material, stone if ores may generate in it.
        return mat != Material.ROCK || b.isReplaceableOreGen(s, world, pos, STONE::test);
    }

    /** 1.12.2's own test for ores: natural stone of vanilla, which modded stones answer for too. */
    private static final BlockMatcher STONE = BlockMatcher.forBlock(Blocks.STONE);

    private static boolean in(World world, Region kind, int x, int y, int z) {
        if (world.provider.getDimension() != 0 || world.getWorldType() == WorldType.FLAT) {
            return false;
        }
        if (!world.isRemote) {
            // A world with 1.18 terrain: its own lush and dripstone caves, 1.18's biomes in three dimensions.
            int biome = com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain.biomeAt(world, x, y, z);
            if (biome >= 0) {
                return biome == (kind == Region.LUSH ? com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes.LUSH_CAVES
                        : com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes.DRIPSTONE_CAVES);
            }
        }
        if (world.isRemote) {
            if (!clientKnown || !(kind == Region.LUSH ? clientLush : clientDripstone)) {
                return false;
            }
            return atKeyed(clientKey, x, y, z, clientLushThreshold, clientDripstoneThreshold) == kind;
        }
        if (!(kind == Region.LUSH ? ModConfig.caves.lushRegions : ModConfig.caves.dripstoneRegions)) {
            return false;
        }
        return atKeyed(key(world.getSeed()), x, y, z) == kind;
    }

    /** From {@link PacketCaveRegions}, on a client: the server's key, switches and thresholds. */
    static void receive(long key, boolean lush, boolean dripstone, double lushThreshold, double dripstoneThreshold) {
        clientKey = key;
        clientLush = lush;
        clientDripstone = dripstone;
        clientLushThreshold = lushThreshold;
        clientDripstoneThreshold = dripstoneThreshold;
        clientKnown = true;
    }

    /** On leaving a server: a server without this mod says nothing, so nothing is known. */
    static void forget() {
        clientKnown = false;
    }

    // ---------------------------------------------------------------------------------------------

    private static long hash(long seed) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(ByteBuffer.allocate(8).putLong(seed).array());
            return ByteBuffer.wrap(digest).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java has SHA-256", e);
        }
    }

    private static double value(long seed, double x, double y, double z) {
        int x0 = MathHelper.floor(x), y0 = MathHelper.floor(y), z0 = MathHelper.floor(z);
        double fx = smooth(x - x0), fy = smooth(y - y0), fz = smooth(z - z0);
        double c00 = lerp(fx, lattice(seed, x0, y0, z0), lattice(seed, x0 + 1, y0, z0));
        double c10 = lerp(fx, lattice(seed, x0, y0 + 1, z0), lattice(seed, x0 + 1, y0 + 1, z0));
        double c01 = lerp(fx, lattice(seed, x0, y0, z0 + 1), lattice(seed, x0 + 1, y0, z0 + 1));
        double c11 = lerp(fx, lattice(seed, x0, y0 + 1, z0 + 1), lattice(seed, x0 + 1, y0 + 1, z0 + 1));
        return lerp(fz, lerp(fy, c00, c10), lerp(fy, c01, c11));
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    /** A lattice point's value, -1..1: a 64-bit mix of the key and the three coordinates. */
    private static double lattice(long seed, int x, int y, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL) ^ (z * 0x165667B19E3779F9L);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) * (2.0 / (1L << 53)) - 1.0;
    }
}
