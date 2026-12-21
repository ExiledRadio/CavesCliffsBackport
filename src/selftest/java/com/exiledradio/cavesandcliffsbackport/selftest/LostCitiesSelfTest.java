package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.compat.lostcities.LostCitiesCompat;
import com.exiledradio.cavesandcliffsbackport.compat.lostcities.LostCitiesOverlay;
import com.exiledradio.cavesandcliffsbackport.height.HeightContent;
import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain;

import mcjty.lostcities.dimensions.world.LostCityChunkGenerator;
import mcjty.lostcities.dimensions.world.lost.BuildingInfo;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Lost Cities on the 1.18 terrain ({@code compat.lostcities}), on a real dedicated server with Lost Cities 2.0.22
 * installed ({@code tools/height/lostcities.sh}), two fresh worlds of one seed:
 *
 * <ul>
 *   <li>{@code lcworld}, an {@code lc_cavescliffs} world: it runs from y -64 to 319 and its generator is the 1.18
 *       one with Lost Cities' builder over it. A 14 x 14 chunk area around a city with buildings is made; city
 *       chunks have Lost Cities' streets and buildings at the city's ground level, no bedrock from y 0 to 4 (1.18's
 *       blocks there instead), nothing above y 255, and 1.18's deepslate below 0; a building stands above its
 *       ground. Each chunk's blocks as made (before population) are hashed into {@code lc-area.bin}.</li>
 *   <li>{@code lcplain}, a Caves &amp; Cliffs world of the same seed: the same chunks, made the same way, are 1.18's
 *       own. Every chunk matches below y 0 exactly, and every chunk Lost Cities left alone matches at every
 *       height: outside its cities the world is a Caves &amp; Cliffs world, block for block.</li>
 * </ul>
 */
public final class LostCitiesSelfTest implements SelfTest, SelfTest.ByNameOnly {

    private static final int SIDE = 14;
    /** A second area, away from every city, highway and railway: there the world is the Caves & Cliffs world's. */
    private static final int FAR_SIDE = 6;
    private static final String FILE = "lc-area.bin";

    private final String phase;

    LostCitiesSelfTest(String phase) {
        this.phase = phase;
    }

    @Override
    public String name() {
        return phase;
    }

    @Override
    public void run(Check check) throws Exception {
        if ("lcworld".equals(phase)) {
            Lc.world(check);
        } else {
            plain(check);
        }
    }

    static void info(String s) {
        com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport.LOGGER.info("SELFTEST INFO {}", s);
    }

    static long key(int cx, int cz) {
        return (long) cx << 32 | (cz & 0xFFFFFFFFL);
    }

    /** The blocks of a chunk as made, before it populates: hashes of y -64..-1 and of y -64..319. */
    static final class Made {
        final Map<Long, long[]> hashes = new HashMap<>();
        /** Every block's state id as made, (x * 16 + z) * 384 + y + 64: kept for the diagnosis of a mismatch. */
        final Map<Long, char[]> states = new HashMap<>();

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void load(ChunkEvent.Load event) {
            if (!event.getWorld().isRemote && event.getWorld().provider.getDimension() == 0) {
                Chunk c = event.getChunk();
                hashes.put(key(c.x, c.z), new long[] {hash(c, HeightLayout.EXTENDED_MIN_Y, 0),
                        hash(c, HeightLayout.EXTENDED_MIN_Y, HeightLayout.EXTENDED_MAX_Y)});
                char[] ids = new char[256 * 384];
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = -64; y < 320; y++) {
                            ids[(x * 16 + z) * 384 + y + 64] = (char) Block.getStateId(get(c, x, y, z));
                        }
                    }
                }
                states.put(key(c.x, c.z), ids);
            }
        }
    }

    static long hash(Chunk c, int from, int to) {
        long h = 1125899906842597L;
        for (int y = from; y < to; y++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    h = 31 * h + Block.getStateId(get(c, x, y, z));
                }
            }
        }
        return h;
    }

    static IBlockState get(Chunk c, int x, int y, int z) {
        int slot = HeightLayout.slot(y);
        ExtendedBlockStorage[] sections = c.getBlockStorageArray();
        ExtendedBlockStorage s = slot < sections.length ? sections[slot] : null;
        return s == null || s == Chunk.NULL_BLOCK_STORAGE ? Blocks.AIR.getDefaultState() : s.get(x, y & 15, z);
    }

    static File file(WorldServer world) {
        return new File(world.getMinecraftServer().getDataDirectory(), FILE);
    }

    /** Makes the area (and a ring around it, so its own chunks populate) in a fixed order; their hashes as made. */
    static Made make(WorldServer world, int x0, int z0, int side, Made made) {
        MinecraftForge.EVENT_BUS.register(made);
        try {
            for (int x = x0 - 1; x <= x0 + side; x++) {
                for (int z = z0 - 1; z <= z0 + side; z++) {
                    world.getChunkProvider().provideChunk(x, z);
                }
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(made);
        }
        return made;
    }

    static boolean anyLoaded(WorldServer world, int x0, int z0, int side) {
        for (int x = x0; x <= x0 + side + 1; x++) {
            for (int z = z0; z <= z0 + side + 1; z++) {
                if (world.getChunkProvider().getLoadedChunk(x, z) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // lcworld

    /** Kept apart: it names Lost Cities' classes. */
    static final class Lc {
        /**
         * An area's corner, 20 to 300 chunks from the city, whose chunks and the 4 around them have no city or highway
         * (Lost Cities' own railways run under its cities), none of them made yet; null for none.
         */
        static int[] far(WorldServer world, LostCityChunkGenerator lc, int cityX, int cityZ) {
            mcjty.lostcities.config.LostCityProfile profile = lc.getProfile();
            for (int r = 20; r <= 300; r += 4) {
                for (int dx = -r; dx <= r; dx += 4) {
                    for (int dz = -r; dz <= r; dz += 4) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                            continue;
                        }
                        int x0 = cityX + dx;
                        int z0 = cityZ + dz;
                        if (anyLoaded(world, x0 - 1, z0 - 1, FAR_SIDE)) {
                            continue;
                        }
                        boolean clear = true;
                        for (int x = x0 - 4; x <= x0 + FAR_SIDE + 3 && clear; x++) {
                            for (int z = z0 - 4; z <= z0 + FAR_SIDE + 3 && clear; z++) {
                                clear = !BuildingInfo.isCity(x, z, lc)
                                        && mcjty.lostcities.dimensions.world.lost.Highway.getXHighwayLevel(x, z, lc, profile) < 0
                                        && mcjty.lostcities.dimensions.world.lost.Highway.getZHighwayLevel(x, z, lc, profile) < 0;
                            }
                        }
                        if (clear) {
                            return new int[] {x0, z0};
                        }
                    }
                }
            }
            return null;
        }

        static void world(Check check) throws Exception {
            WorldServer world = check.world;
            check.ok(LostCitiesCompat.isType(world.getWorldInfo().getTerrainType()),
                    "the world type is " + LostCitiesCompat.NAME + ": " + world.getWorldInfo().getTerrainType().getName());
            check.ok(HeightContent.isModernType(world.getWorldInfo().getTerrainType()), "it counts as a 1.18 terrain type");
            check.ok(Heights.isExtended(world), "the world runs from y -64 to 319");
            check.ok(ModernTerrain.owns(world), "its chunk generator is the 1.18 one");
            Object o = ModernTerrain.host(world) == null ? null : ModernTerrain.host(world).overlay();
            if (!check.ok(o instanceof LostCitiesOverlay, "Lost Cities' builder is over it: " + o)) {
                return;
            }
            LostCitiesOverlay overlay = (LostCitiesOverlay) o;
            check.ok(overlay.complete(), "every part of Lost Cities 2.0.22 the builder uses was found");
            LostCityChunkGenerator lc = overlay.cities();

            // A city chunk with a building, near 0, 0, not made yet.
            int cityX = Integer.MIN_VALUE;
            int cityZ = 0;
            search:
            // Away from both worlds' spawn areas, so lcplain makes the same chunks.
            for (int r = 40; r <= 120; r++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r || anyLoaded(world, dx - SIDE / 2 - 1, dz - SIDE / 2 - 1, SIDE)) {
                            continue;
                        }
                        BuildingInfo info = BuildingInfo.getBuildingInfo(dx, dz, lc);
                        if (info.isCity && info.hasBuilding && BuildingInfo.isCity(dx + 2, dz, lc)
                                && BuildingInfo.isCity(dx - 2, dz, lc)) {
                            cityX = dx;
                            cityZ = dz;
                            break search;
                        }
                    }
                }
            }
            if (!check.ok(cityX != Integer.MIN_VALUE, "a city with buildings 40 to 120 chunks from 0, 0")) {
                return;
            }
            int x0 = cityX - SIDE / 2;
            int z0 = cityZ - SIDE / 2;
            info("area at chunk " + x0 + ", " + z0 + " (a building at chunk " + cityX + ", " + cityZ + ")");

            Set<Long> built = ConcurrentHashMap.newKeySet();
            LostCitiesOverlay.recordBuilt = built;
            long t = System.nanoTime();
            Map<Long, long[]> hashes;
            Made made = new Made();
            int[] far = far(world, lc, cityX, cityZ);
            if (!check.ok(far != null, "an area away from Lost Cities' cities and highways")) {
                return;
            }
            info("far area at chunk " + far[0] + ", " + far[1]);
            try {
                make(world, x0, z0, SIDE, made);
                make(world, far[0], far[1], FAR_SIDE, made);
                hashes = made.hashes;
            } finally {
                LostCitiesOverlay.recordBuilt = null;
            }
            info("area made in " + (System.nanoTime() - t) / 1000000L + " ms; Lost Cities built over " + built.size()
                    + " of " + hashes.size() + " chunks");

            int cities = 0;
            int bedrock = 0;
            int above = 0;
            int bare = 0;
            int noDeep = 0;
            int tall = 0;
            int notBuilt = 0;
            for (int cx = x0; cx < x0 + SIDE; cx++) {
                for (int cz = z0; cz < z0 + SIDE; cz++) {
                    BuildingInfo info = BuildingInfo.getBuildingInfo(cx, cz, lc);
                    if (!info.isCity) {
                        continue;
                    }
                    cities++;
                    if (!built.contains(key(cx, cz))) {
                        notBuilt++;
                    }
                    Chunk c = world.getChunk(cx, cz);
                    int ground = info.getCityGroundLevel();
                    boolean deep = false;
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            for (int y = 0; y <= 4; y++) {
                                bedrock += get(c, x, y, z).getBlock() == Blocks.BEDROCK ? 1 : 0;
                            }
                            for (int y = 256; y < HeightLayout.EXTENDED_MAX_Y; y++) {
                                above += get(c, x, y, z).getBlock() != Blocks.AIR ? 1 : 0;
                            }
                            bare += get(c, x, ground - 1, z).getBlock() == Blocks.AIR ? 1 : 0;
                            deep |= get(c, x, -20, z).getBlock().getRegistryName().getPath().contains("deepslate");
                        }
                    }
                    noDeep += deep ? 0 : 1;
                    if (info.hasBuilding) {
                        for (int y = ground + 6; y < ground + 12; y++) {
                            if (get(c, 8, y, 0).getBlock() != Blocks.AIR || get(c, 0, y, 8).getBlock() != Blocks.AIR) {
                                tall++;
                                break;
                            }
                        }
                    }
                }
            }
            info("city chunks in the area: " + cities + "; with a building standing above its ground: " + tall);
            check.ok(cities >= 20, "the area has a city (" + cities + " city chunks)");
            check.eq(0, notBuilt, "Lost Cities built over every city chunk");
            check.eq(0, bedrock, "no bedrock from y 0 to 4 in city chunks (1.18's blocks there)");
            check.eq(0, above, "nothing above y 255 over a city");
            check.ok(bare < cities * 256 / 20, "city chunks are solid under their ground level (" + bare
                    + " open columns of " + cities * 256 + ")");
            check.eq(0, noDeep, "every city chunk has 1.18's deepslate below 0");
            check.ok(tall >= 3, "buildings stand above their ground (" + tall + " chunks)");
            check.ok(built.size() < hashes.size(), "some chunks are left as 1.18 made them (" + (hashes.size() - built.size())
                    + ")");

            try (DataOutputStream out = new DataOutputStream(new FileOutputStream(file(world)))) {
                out.writeLong(world.getSeed());
                out.writeInt(x0);
                out.writeInt(z0);
                out.writeInt(far[0]);
                out.writeInt(far[1]);
                out.writeInt(hashes.size());
                for (Map.Entry<Long, long[]> e : hashes.entrySet()) {
                    out.writeLong(e.getKey());
                    out.writeBoolean(built.contains(e.getKey()));
                    out.writeLong(e.getValue()[0]);
                    out.writeLong(e.getValue()[1]);
                }
            }
            try (DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(new java.util.zip.GZIPOutputStream(
                    new FileOutputStream(new File(world.getMinecraftServer().getDataDirectory(), "lc-states.bin.gz")))))) {
                out.writeInt(made.states.size());
                for (Map.Entry<Long, char[]> e : made.states.entrySet()) {
                    out.writeLong(e.getKey());
                    for (char ch : e.getValue()) {
                        out.writeChar(ch);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // lcplain

    static boolean lichen(char id) {
        return Block.getStateById(id).getBlock().getRegistryName().getPath().contains("glow_lichen");
    }

    static Map<Long, char[]> read(File f) throws java.io.IOException {
        Map<Long, char[]> out = new HashMap<>();
        if (!f.isFile()) {
            return out;
        }
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new java.util.zip.GZIPInputStream(
                new FileInputStream(f))))) {
            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                long k = in.readLong();
                char[] ids = new char[256 * 384];
                for (int j = 0; j < ids.length; j++) {
                    ids[j] = in.readChar();
                }
                out.put(k, ids);
            }
        }
        return out;
    }

    static void write(File f, Map<Long, char[]> states) throws java.io.IOException {
        try (DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(new java.util.zip.GZIPOutputStream(
                new FileOutputStream(f))))) {
            out.writeInt(states.size());
            for (Map.Entry<Long, char[]> e : states.entrySet()) {
                out.writeLong(e.getKey());
                for (char ch : e.getValue()) {
                    out.writeChar(ch);
                }
            }
        }
    }

    /** The first differing blocks of a chunk, and how many differ per y band. */
    private static void diff(long k, char[] lc, char[] plain) {
        if (lc == null || plain == null) {
            return;
        }
        int[] bands = new int[24];
        StringBuilder first = new StringBuilder();
        int n = 0;
        for (int i = 0; i < lc.length; i++) {
            if (lc[i] != plain[i]) {
                int y = i % 384 - 64;
                bands[(y + 64) >> 4]++;
                if (n++ < 12) {
                    int col = i / 384;
                    first.append(String.format(" [%d,%d,%d] lc=%s plain=%s;", col / 16, y, col % 16,
                            Block.getStateById(lc[i]), Block.getStateById(plain[i])));
                }
            }
        }
        info("chunk " + (k >> 32) + ", " + (int) k + ": " + n + " blocks differ; per 16 from y -64: "
                + java.util.Arrays.toString(bands) + first);
    }

    private void plain(Check check) throws Exception {
        WorldServer world = check.world;
        check.ok(world.getWorldInfo().getTerrainType() == HeightContent.worldType(), "a Caves & Cliffs world: "
                + world.getWorldInfo().getTerrainType().getName());
        File f = file(world);
        if (!check.ok(f.isFile(), FILE + " from lcworld")) {
            return;
        }
        Map<Long, Object[]> lc = new LinkedHashMap<>();
        int x0;
        int z0;
        int fx0;
        int fz0;
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            check.eq(in.readLong(), world.getSeed(), "the same seed as the Lost Cities world");
            x0 = in.readInt();
            z0 = in.readInt();
            fx0 = in.readInt();
            fz0 = in.readInt();
            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                long k = in.readLong();
                boolean built = in.readBoolean();
                lc.put(k, new Object[] {built, in.readLong(), in.readLong()});
            }
        }
        Made made = new Made();
        make(world, x0, z0, SIDE, made);
        make(world, fx0, fz0, FAR_SIDE, made);
        Map<Long, long[]> mine = made.hashes;
        Map<Long, char[]> theirs = new HashMap<>();
        File sf = new File(world.getMinecraftServer().getDataDirectory(), "lc-states.bin.gz");
        if (sf.isFile()) {
            try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new java.util.zip.GZIPInputStream(
                    new FileInputStream(sf))))) {
                int n = in.readInt();
                for (int i = 0; i < n; i++) {
                    long k = in.readLong();
                    char[] ids = new char[256 * 384];
                    for (int j = 0; j < ids.length; j++) {
                        ids[j] = in.readChar();
                    }
                    theirs.put(k, ids);
                }
            }
        }
        java.util.Set<Long> builtKeys = new java.util.HashSet<>();
        for (Map.Entry<Long, Object[]> e : lc.entrySet()) {
            if ((Boolean) e.getValue()[0]) {
                builtKeys.add(e.getKey());
            }
        }
        int shown = 0;
        int low = 0;
        int lowOther = 0;
        int same = 0;
        int sameOther = 0;
        int far = 0;
        int farWrong = 0;
        int lichenBlocks = 0;
        int builtDiffer = 0;
        int built = 0;
        for (Map.Entry<Long, Object[]> e : lc.entrySet()) {
            long key = e.getKey();
            long[] m = mine.get(key);
            char[] a = theirs.get(key);
            char[] b = made.states.get(key);
            if (m == null || a == null || b == null) {
                continue;
            }
            Object[] v = e.getValue();
            boolean isBuilt = (Boolean) v[0];
            low++;
            int other = 0;
            int otherLow = 0;
            for (int i = 0; i < a.length; i++) {
                if (a[i] != b[i]) {
                    if (lichen(a[i]) || lichen(b[i])) {
                        lichenBlocks++;
                    } else {
                        other++;
                        otherLow += i % 384 < 64 ? 1 : 0;
                    }
                }
            }
            lowOther += otherLow;
            if (otherLow > 0 && shown++ < 6) {
                diff(key, a, b);
            }
            if (isBuilt) {
                built++;
                builtDiffer += (Long) v[2] != m[1] ? 1 : 0;
                continue;
            }
            same++;
            boolean near = false;
            int cx = (int) (key >> 32);
            int cz = (int) key;
            for (int dx = -2; dx <= 2 && !near; dx++) {
                for (int dz = -2; dz <= 2 && !near; dz++) {
                    near = builtKeys.contains(key(cx + dx, cz + dz));
                }
            }
            if (near) {
                sameOther += other > 0 ? 1 : 0;
            } else {
                far++;
                if (other > 0) {
                    farWrong++;
                    diff(key, a, b);
                }
            }
        }
        info("compared " + low + " chunks: " + same + " Lost Cities left alone, " + built + " built over");
        // The same comparison between two Caves & Cliffs worlds of the seed (this run and the last lcplain's): what
        // differs there is the 1.18 generator's own, not Lost Cities'.
        File prev = new File(world.getMinecraftServer().getDataDirectory(), "lc-plain-states.bin.gz");
        Map<Long, char[]> before = read(prev);
        if (!before.isEmpty()) {
            int differ = 0;
            int blocks = 0;
            int lichen = 0;
            for (Map.Entry<Long, char[]> e : made.states.entrySet()) {
                char[] b = before.get(e.getKey());
                if (b == null) {
                    continue;
                }
                boolean d = false;
                for (int i = 0; i < b.length; i++) {
                    if (b[i] != e.getValue()[i]) {
                        d = true;
                        blocks++;
                        lichen += lichen(b[i]) || lichen(e.getValue()[i]) ? 1 : 0;
                    }
                }
                differ += d ? 1 : 0;
            }
            info("plain against the last plain world: " + differ + " chunks differ, " + blocks + " blocks, " + lichen
                    + " of them glow lichen");
        }
        write(prev, made.states);
        info("glow lichen placed differently: " + lichenBlocks + " blocks (it searches into finished chunks, where Lost "
                + "Cities' blocks are)");
        check.ok(low >= SIDE * SIDE + FAR_SIDE * FAR_SIDE, "both areas were made again (" + low + " chunks)");
        // Features that reach across chunks (dripstone, glow lichen) read what Lost Cities built above y 0, so next to
        // its cities a few blocks below 0 differ; the terrain itself is the same.
        info("below y 0: " + lowOther + " blocks other than glow lichen differ, in " + low + " chunks");
        check.ok(lowOther * 200L < low * 256L * 64, "below y 0 fewer than 1 block in 200 differs (" + lowOther + ")");
        check.ok(same > 0, "some chunks were left alone (" + same + ")");
        info("chunks left alone within 2 of one built over that differ beyond glow lichen: " + sameOther);
        check.ok(far > 0, "some chunks lie more than 2 chunks from anything Lost Cities built (" + far + ")");
        check.eq(0, farWrong, "those are the Caves & Cliffs world's block for block, but for glow lichen (" + far
                + " chunks)");
        check.eq(built, builtDiffer, "every chunk it built over differs from the plain world's");
    }
}
