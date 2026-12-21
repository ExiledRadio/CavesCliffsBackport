package com.exiledradio.cavesandcliffsbackport.compat.lostcities;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.terrain.ChunkOverlay;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;

import mcjty.lostcities.api.IChunkPrimerFactory;
import mcjty.lostcities.config.LostCityProfile;
import mcjty.lostcities.dimensions.world.LostCityChunkGenerator;
import mcjty.lostcities.dimensions.world.lost.BuildingInfo;
import mcjty.lostcities.varia.ChunkCoord;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.BitSet;
import java.util.Map;
import java.util.Random;
import java.util.function.LongPredicate;

import javax.annotation.Nullable;

/**
 * Lost Cities' builder over the finished 1.18 chunks of an {@code lc_cavescliffs} world.
 *
 * <p>Each chunk is made by the 1.18 generator first, whole (y -64 to 319, its biomes, caves, features and structures).
 * Lost Cities then builds over y 0 to 255 of it, as over any of its adapted world types: a city chunk is rebuilt from
 * Lost Cities' own fresh primer (its streets, buildings, cellars and subways, solid down to y 0), and around the
 * cities it flattens borders and lays highways, bridges and railways into the 1.18 blocks. Only the columns it
 * changed are written back, with 1.12's surface over them (the biome's top blocks on the stone it laid, as Lost
 * Cities does). What 1.18 put below y 0 stays (deepslate and caves under the cities); Lost Cities' bedrock at y 0..4
 * becomes the 1.18 block that was there. Over a column Lost Cities cleared to the sky, 1.18's blocks above y 255
 * go too, so no mountain top floats over a city.
 *
 * <p>Lost Cities chooses its cities' levels from the height of the terrain under them ({@link #getHeight}: the bare
 * 1.18 noise terrain's top, which the 1.18 generator knows before it makes a chunk), and reads its neighbours'
 * heights from {@link #fillChunk}'s rough chunks: both depend only on the seed, so a chunk comes out the same in any
 * generation order.
 *
 * <p>Population: 1.18's structures stay out of city chunks (Lost Cities keeps its own villages out of them too), then
 * Lost Cities' saplings, vines, loot and spawners, through its own (private) methods.
 */
public final class LostCitiesOverlay implements ChunkOverlay, IChunkPrimerFactory {

    private static final int LOW = HeightLayout.EXTENDED_MIN_Y;
    private static final int HIGH = HeightLayout.EXTENDED_MAX_Y;
    private static final int SPAN = HIGH - LOW;

    /**
     * Self-tests only: when set, the key ({@code (long) x << 32 | z & 0xFFFFFFFFL}) of each chunk built over goes in.
     */
    @Nullable
    public static volatile java.util.Set<Long> recordBuilt;

    private final World world;
    private final ModernGenerator modern;
    private LostCityChunkGenerator cities;
    @Nullable
    private Map<ChunkCoord, ChunkPrimer> cachedPrimers;
    @Nullable
    private Method trees;
    @Nullable
    private Method vines;
    @Nullable
    private Method loot;

    LostCitiesOverlay(World world, ModernGenerator modern) {
        this.world = world;
        this.modern = modern;
    }

    @SuppressWarnings("unchecked")
    void cities(LostCityChunkGenerator cities) {
        this.cities = cities;
        try {
            Field f = LostCityChunkGenerator.class.getDeclaredField("cachedPrimers");
            f.setAccessible(true);
            this.cachedPrimers = (Map<ChunkCoord, ChunkPrimer>) f.get(cities);
        } catch (ReflectiveOperationException | RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.warn("Lost Cities: its primer cache is not where 2.0.22 had it; rough chunks stay "
                    + "cached.", e);
        }
        this.trees = method("generateTrees");
        this.vines = method("generateVines");
        this.loot = method("generateLootSpawners");
    }

    /** Whether every part of Lost Cities this builder uses was found (2.0.22's private fields and methods). */
    public boolean complete() {
        return this.cachedPrimers != null && this.trees != null && this.vines != null && this.loot != null;
    }

    /** Lost Cities' generator this builder plans with (its BuildingInfo). */
    public LostCityChunkGenerator cities() {
        return this.cities;
    }

    @Nullable
    private static Method method(String name) {
        try {
            Method m = LostCityChunkGenerator.class.getDeclaredMethod(name, Random.class, int.class, int.class, World.class,
                    LostCityChunkGenerator.class);
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException | RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.warn("Lost Cities: no {} as in 2.0.22; its cities go without it.", name, e);
            return null;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // The terrain Lost Cities plans on (IChunkPrimerFactory)

    /** The top block of the bare 1.18 noise terrain (water included), 0 to 255. */
    @Override
    public int getHeight(int chunkX, int chunkZ, int x, int z) {
        int top = this.modern.surface((chunkX << 4) + x, (chunkZ << 4) + z) - 1;
        return Math.max(0, Math.min(255, top));
    }

    /**
     * A rough chunk for Lost Cities' height map of a chunk: one block at each column's top ({@link #getHeight}) on
     * bedrock. Lost Cities reads nothing else of it; the real blocks are the 1.18 chunk's, in {@link #chunkMade}.
     */
    @Override
    public void fillChunk(int chunkX, int chunkZ, ChunkPrimer primer) {
        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState bedrock = Blocks.BEDROCK.getDefaultState();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                primer.setBlockState(x, 0, z, bedrock);
                int top = getHeight(chunkX, chunkZ, x, z);
                if (top > 0) {
                    primer.setBlockState(x, top, z, stone);
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Building

    private boolean city(int x, int z) {
        return BuildingInfo.isCity(x, z, this.cities);
    }

    @Override
    public boolean blocksSurfaceStructures(int x, int z) {
        return city(x, z);
    }

    @Nullable
    @Override
    public LongPredicate chunkMade(Chunk chunk) {
        int cx = chunk.x;
        int cz = chunk.z;
        ChunkPrimer before = primer(chunk);
        ChunkPrimer built;
        boolean fresh;
        try {
            LostCityProfile profile = BuildingInfo.getProfile(cx, cz, this.cities);
            this.cities.terrainGenerator.setupChars(profile);
            fresh = city(cx, cz) && this.cities.getProfile().isDefault();
            built = fresh ? new ChunkPrimer() : copy(before);
            this.cities.terrainGenerator.generate(cx, cz, built);
        } catch (RuntimeException e) {
            // Lost Cities' own generator logs and rethrows; here the 1.18 chunk stands as it is.
            CavesAndCliffsBackport.LOGGER.error("Lost Cities: building over chunk {}, {} failed; it keeps the 1.18 terrain.",
                    cx, cz, e);
            return null;
        } finally {
            if (this.cachedPrimers != null) {
                this.cachedPrimers.remove(new ChunkCoord(this.world.provider.getDimension(), cx, cz));
            }
        }
        boolean[] columns = new boolean[256];
        boolean any = false;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                boolean c = fresh;
                for (int y = 0; y < 256 && !c; y++) {
                    c = built.getBlockState(x, y, z) != before.getBlockState(x, y, z);
                }
                columns[x * 16 + z] = c;
                any |= c;
            }
        }
        if (!any) {
            return null;
        }
        java.util.Set<Long> record = recordBuilt;
        if (record != null) {
            record.add((long) cx << 32 | (cz & 0xFFFFFFFFL));
        }
        // 1.12's surface over what Lost Cities laid (its stone fill and flattened borders), as its own generator does;
        // only the columns it changed take it, so 1.18's surface (stony peaks, its sands and snow) stays elsewhere.
        Biome[] biomes = this.world.getBiomeProvider().getBiomes(null, cx << 4, cz << 4, 16, 16);
        this.cities.terrainGenerator.replaceBlocksForBiome(cx, cz, built, biomes);

        BitSet changed = new BitSet(256 * SPAN);
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        boolean sky = this.world.provider.hasSkyLight();
        IBlockState air = Blocks.AIR.getDefaultState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (!columns[x * 16 + z]) {
                    continue;
                }
                for (int y = 0; y < 256; y++) {
                    IBlockState was = before.getBlockState(x, y, z);
                    IBlockState now = built.getBlockState(x, y, z);
                    if (y <= 4 && now.getBlock() == Blocks.BEDROCK
                            || y < 8 && now == Blocks.STONE.getDefaultState() && was.getBlock() != Blocks.AIR) {
                        // Lost Cities' bedrock floor (and 1.12's surface's) and its stone down to it: what 1.18 has
                        // there, deepslate, its ores or a cave, so the ground runs on below y 0.
                        now = was;
                    }
                    if (now != was) {
                        set(chunk, sections, sky, x, y, z, now, changed, pos);
                    }
                }
                if (built.getBlockState(x, 255, z).getBlock() == Blocks.AIR) {
                    // Cleared to the sky: so is 1.18's part above y 255.
                    for (int y = 256; y < HIGH; y++) {
                        if (get(sections, x, y, z) != air) {
                            set(chunk, sections, sky, x, y, z, air, changed, pos);
                        }
                    }
                }
            }
        }
        for (ExtendedBlockStorage s : sections) {
            if (s != null && s != Chunk.NULL_BLOCK_STORAGE) {
                s.recalculateRefCounts();
            }
        }
        return p -> {
            BlockPos b = BlockPos.fromLong(p);
            int px = b.getX();
            int py = b.getY();
            int pz = b.getZ();
            return px >> 4 == cx && pz >> 4 == cz && py >= LOW && py < HIGH
                    && changed.get(index(px & 15, py, pz & 15));
        };
    }

    private static int index(int x, int y, int z) {
        return (x * 16 + z) * SPAN + y - LOW;
    }

    private static IBlockState get(ExtendedBlockStorage[] sections, int x, int y, int z) {
        int slot = HeightLayout.slot(y);
        ExtendedBlockStorage s = slot < sections.length ? sections[slot] : null;
        return s == null || s == Chunk.NULL_BLOCK_STORAGE ? Blocks.AIR.getDefaultState() : s.get(x, y & 15, z);
    }

    /** Straight into the section (no block callbacks: the chunk is not in the world yet); its tile entity goes. */
    private static void set(Chunk chunk, ExtendedBlockStorage[] sections, boolean sky, int x, int y, int z,
            IBlockState state, BitSet changed, BlockPos.MutableBlockPos pos) {
        int slot = HeightLayout.slot(y);
        ExtendedBlockStorage s = sections[slot];
        if (s == null || s == Chunk.NULL_BLOCK_STORAGE) {
            if (state.getBlock() == Blocks.AIR) {
                return;
            }
            s = new ExtendedBlockStorage(HeightLayout.slotBase(slot), sky);
            sections[slot] = s;
        }
        s.set(x, y & 15, z, state);
        changed.set(index(x, y, z));
        pos.setPos((chunk.x << 4) + x, y, (chunk.z << 4) + z);
        chunk.getTileEntityMap().remove(pos);
    }

    /** The chunk's blocks from y 0 to 255. */
    private static ChunkPrimer primer(Chunk chunk) {
        ChunkPrimer p = new ChunkPrimer();
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        for (int i = 0; i < 16; i++) {
            ExtendedBlockStorage s = sections[i];
            if (s == null || s == Chunk.NULL_BLOCK_STORAGE) {
                continue;
            }
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        IBlockState st = s.get(x, y, z);
                        if (st.getBlock() != Blocks.AIR) {
                            p.setBlockState(x, (i << 4) + y, z, st);
                        }
                    }
                }
            }
        }
        return p;
    }

    private static ChunkPrimer copy(ChunkPrimer from) {
        ChunkPrimer p = new ChunkPrimer();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 256; y++) {
                    IBlockState st = from.getBlockState(x, y, z);
                    if (st.getBlock() != Blocks.AIR) {
                        p.setBlockState(x, y, z, st);
                    }
                }
            }
        }
        return p;
    }

    // ---------------------------------------------------------------------------------------------
    // Population

    @Override
    public void populated(int x, int z) {
        Random rand = new Random(this.world.getSeed() ^ ((long) x * 341873128712L + (long) z * 132897987541L));
        for (Method m : new Method[] {this.trees, this.vines, this.loot}) {
            if (m == null) {
                continue;
            }
            try {
                m.invoke(this.cities, rand, x, z, this.world, this.cities);
            } catch (ReflectiveOperationException | RuntimeException e) {
                CavesAndCliffsBackport.LOGGER.error("Lost Cities: {} failed in chunk {}, {}; its cities go on without it.",
                        m.getName(), x, z, e);
                if (m == this.trees) {
                    this.trees = null;
                } else if (m == this.vines) {
                    this.vines = null;
                } else {
                    this.loot = null;
                }
            }
        }
    }
}
