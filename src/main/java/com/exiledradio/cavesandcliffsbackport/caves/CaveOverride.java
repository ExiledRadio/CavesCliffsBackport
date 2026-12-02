package com.exiledradio.cavesandcliffsbackport.caves;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.height.HeightContent;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.LegacyCaves;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.storage.WorldInfo;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The 1.12.2 overrides (docs/CAVE_OVERRIDE.md). Caves: 1.18's caves in place of 1.12's in worlds with 1.12 terrain,
 * carved into the 1.12 chunk by {@link LegacyCaves} where vanilla's MapGenCaves would run (see
 * {@link CaveWeights.OldCaves}). Surface: a new Default world is made as a Caves &amp; Cliffs world.
 *
 * <p>Both are decided when the overworld is made and saved in {@code data/cavesandcliffsbackport_overrides.dat}, so
 * a world keeps what it was made with: an existing world keeps 1.12 caves unless {@code overrideExistingWorlds} is
 * on, and the master switch off turns the caves override off everywhere.
 */
public final class CaveOverride {

    private static final String FILE = CavesAndCliffsBackport.MOD_ID + "_overrides.dat";

    /** Per world folder: whether the world was made with the caves override. */
    private static final Map<String, Boolean> MADE_WITH_CAVES = new java.util.concurrent.ConcurrentHashMap<>();
    /** Self-tests: the choice in place of the saved one, or null. */
    private static volatile Boolean forced;

    private CaveOverride() {
    }

    /**
     * Server overworld being constructed (height.HeightHooks.worldConstructed), before its world type is read for its
     * height, biome provider and generator. Reads or makes the world's choice; a new Default world with the surface
     * override becomes a Caves &amp; Cliffs world here.
     */
    public static void worldConstructed(World world, File dir, WorldInfo info) {
        NBTTagCompound tag = choice(dir, info);
        WorldType ours = HeightContent.worldType();
        if (tag.getBoolean("Surface") && ours != null && info.getTerrainType() == WorldType.DEFAULT) {
            // level.dat is written at the game's next save; until then it may still say default.
            info.setTerrainType(ours);
        }
    }

    /** True when 1.18 caves replace 1.12's in this world's new chunks. */
    public static boolean active(World world) {
        if (world == null || world.isRemote) {
            return false;
        }
        ModConfig.Caves c = ModConfig.caves;
        if (!c.override112Caves) {
            return false;
        }
        Boolean made = forced;
        if (made == null) {
            File dir = world.getSaveHandler().getWorldDirectory();
            if (dir == null) {
                return false;
            }
            made = MADE_WITH_CAVES.get(dir.getAbsolutePath());
            if (made == null) {
                made = choice(dir, world.getWorldInfo()).getBoolean("Caves");
            }
        }
        return made || c.overrideExistingWorlds;
    }

    /**
     * The Create New World notice for a new world of this type (caves.client.OverrideNotice): the lang key of what the
     * overrides will change, or null when they change nothing (the Caves &amp; Cliffs type, Superflat, Debug, or every
     * override off). Surface wins: a Default world made as a Caves &amp; Cliffs world has 1.18 caves anyway.
     */
    public static String createNoticeKey(WorldType type) {
        WorldType ours = HeightContent.worldType();
        if (type == null || type == ours || type == WorldType.FLAT || type == WorldType.DEBUG_ALL_BLOCK_STATES) {
            return null;
        }
        ModConfig.Caves c = ModConfig.caves;
        if (type == WorldType.DEFAULT && c.override112Surface && ours != null && HeightContent.allowed()) {
            return CavesAndCliffsBackport.MOD_ID + ".createworld.surface";
        }
        if (c.override112Caves && (c.overrideNoiseCaves || c.overrideCarvers)) {
            return CavesAndCliffsBackport.MOD_ID + ".createworld.caves";
        }
        return null;
    }

    /**
     * What the overrides would change in the new chunks of this existing world, as one lang key, or null for nothing:
     * for the load confirmation (upgrade.LoadChanges). Only the caves override with overrideExistingWorlds can change
     * an existing world; Surface never does. Reads the saved choice and writes nothing.
     */
    public static String loadChange(File worldDir, WorldInfo info) {
        ModConfig.Caves c = ModConfig.caves;
        if (worldDir == null || !c.override112Caves || !c.overrideExistingWorlds
                || !(c.overrideNoiseCaves || c.overrideCarvers)) {
            return null;
        }
        WorldType type = info == null ? null : info.getTerrainType();
        if (type == null || type == HeightContent.worldType() || type == WorldType.FLAT
                || type == WorldType.DEBUG_ALL_BLOCK_STATES) {
            return null;
        }
        NBTTagCompound tag = read(new File(new File(worldDir, "data"), FILE));
        boolean made = tag != null ? tag.getBoolean("Caves") : !hasRegions(worldDir);
        return made ? null : CavesAndCliffsBackport.MOD_ID + ".loadchange.caves";
    }

    /** Self-tests: the caves choice in place of the world's saved one (null: the saved one again). */
    public static void forceForTest(Boolean caves) {
        forced = caves;
    }

    /**
     * The world's saved choice, made now when it has none: a world without region files is new and takes the
     * switches; an existing one keeps 1.12 caves and its surface. Usually made from the overworld's construction;
     * from the first carve when the height patches are off.
     */
    private static synchronized NBTTagCompound choice(File dir, WorldInfo info) {
        File file = new File(new File(dir, "data"), FILE);
        NBTTagCompound tag = read(file);
        if (tag == null) {
            boolean fresh = !hasRegions(dir);
            ModConfig.Caves c = ModConfig.caves;
            tag = new NBTTagCompound();
            tag.setBoolean("Caves", fresh && c.override112Caves);
            boolean surface = fresh && c.override112Surface && info != null && info.getTerrainType() == WorldType.DEFAULT
                    && HeightContent.allowed() && HeightContent.worldType() != null;
            tag.setBoolean("Surface", surface);
            write(file, tag);
            if (surface) {
                CavesAndCliffsBackport.LOGGER.info("New Default world made with 1.18 terrain (caves.override112Surface): "
                        + "it is a Caves & Cliffs world.");
            }
        }
        MADE_WITH_CAVES.put(dir.getAbsolutePath(), tag.getBoolean("Caves"));
        return tag;
    }

    // ---- carving ----

    private static final class Work {
        long seed;
        LegacyCaves caves;
        final char[] blocks = new char[Pipeline.VOLUME];
        /** The primer's codes at y 0..255, index (x * 16 + z) * 256 + y. */
        final char[] before = new char[16 * 16 * 256];
        final Map<IBlockState, Character> codes = new IdentityHashMap<>();
    }

    private static final ThreadLocal<Work> WORK = ThreadLocal.withInitial(Work::new);

    private static final int MIN_Y = -64;
    private static final int HEIGHT = 384;

    /** Carves chunk cx, cz of 1.12 terrain with 1.18's caves, as the switches say. */
    public static void carve(World world, int cx, int cz, ChunkPrimer primer) {
        ModConfig.Caves c = ModConfig.caves;
        if (!c.overrideNoiseCaves && !c.overrideCarvers) {
            return;
        }
        Work w = WORK.get();
        long seed = world.getSeed();
        if (w.caves == null || w.seed != seed) {
            w.caves = new LegacyCaves(seed);
            w.seed = seed;
        }
        char[] b = w.blocks;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int base = (lx * 16 + lz) * HEIGHT - MIN_Y;
                for (int y = MIN_Y; y < 0; y++) {
                    b[base + y] = (char) BlockCodes.BEDROCK;
                }
                int at = (lx * 16 + lz) * 256;
                for (int y = 0; y < 256; y++) {
                    char code = code(w, primer.getBlockState(lx, y, lz));
                    b[base + y] = code;
                    w.before[at + y] = code;
                }
                for (int y = 256; y < 320; y++) {
                    b[base + y] = (char) BlockCodes.AIR;
                }
            }
        }
        w.caves.carve(cx, cz, b, c.overrideNoiseCaves, c.overrideCarvers, c.overrideAquifers, c.overrideSurfaceOpenings);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int base = (lx * 16 + lz) * HEIGHT - MIN_Y;
                for (int y = 0; y < 256; y++) {
                    int now = b[base + y];
                    if (now == w.before[(lx * 16 + lz) * 256 + y]) {
                        continue;
                    }
                    IBlockState state;
                    if (now == BlockCodes.AIR) {
                        state = Blocks.AIR.getDefaultState();
                    } else if (now == BlockCodes.WATER) {
                        state = Blocks.WATER.getDefaultState();
                    } else if (now == BlockCodes.LAVA) {
                        state = Blocks.LAVA.getDefaultState();
                    } else if (now == BlockCodes.GRASS_BLOCK) {
                        // The dirt under a carver's new opening, under the column's grass: the biome's top block, as
                        // 1.12's MapGenCaves does.
                        Biome biome = world.getBiome(pos.setPos((cx << 4) + lx, 0, (cz << 4) + lz));
                        state = biome.topBlock;
                    } else {
                        continue;
                    }
                    primer.setBlockState(lx, y, lz, state);
                }
            }
        }
    }

    /**
     * The block code a 1.12 block carves as: the codes 1.18's carvers replace for the blocks 1.12's carvers replace,
     * fluids and ice as themselves, and BEDROCK (never carved) for anything else, other mods' blocks included.
     */
    private static char code(Work w, IBlockState state) {
        Character known = w.codes.get(state);
        if (known != null) {
            return known;
        }
        char c = (char) codeOf(state);
        w.codes.put(state, c);
        return c;
    }

    private static int codeOf(IBlockState state) {
        Material m = state.getMaterial();
        if (m == Material.AIR) {
            return BlockCodes.AIR;
        }
        if (m == Material.WATER) {
            return BlockCodes.WATER;
        }
        if (m == Material.LAVA) {
            return BlockCodes.LAVA;
        }
        if (m == Material.ICE || m == Material.PACKED_ICE) {
            return BlockCodes.ICE;
        }
        Block b = state.getBlock();
        if (b == Blocks.STONE) {
            return BlockCodes.STONE;
        }
        if (b == Blocks.DIRT) {
            return BlockCodes.DIRT;
        }
        if (b == Blocks.GRASS) {
            return BlockCodes.GRASS_BLOCK;
        }
        if (b == Blocks.MYCELIUM) {
            return BlockCodes.MYCELIUM;
        }
        if (b == Blocks.SAND) {
            return BlockCodes.SAND;
        }
        if (b == Blocks.GRAVEL) {
            return BlockCodes.GRAVEL;
        }
        if (b == Blocks.SANDSTONE || b == Blocks.RED_SANDSTONE) {
            return BlockCodes.SANDSTONE;
        }
        if (b == Blocks.HARDENED_CLAY || b == Blocks.STAINED_HARDENED_CLAY) {
            return BlockCodes.TERRACOTTA;
        }
        return BlockCodes.BEDROCK;
    }

    // ---- the saved choice ----

    private static boolean hasRegions(File dir) {
        String[] files = new File(dir, "region").list();
        if (files != null) {
            for (String f : files) {
                if (f.endsWith(".mca")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static NBTTagCompound read(File file) {
        if (!file.isFile()) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            return CompressedStreamTools.readCompressed(in);
        } catch (IOException e) {
            CavesAndCliffsBackport.LOGGER.warn("Could not read {} ({}); deciding the overrides again.", file, e.toString());
            return null;
        }
    }

    private static void write(File file, NBTTagCompound tag) {
        file.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            CompressedStreamTools.writeCompressed(tag, out);
        } catch (IOException e) {
            CavesAndCliffsBackport.LOGGER.error("Could not write {}.", file, e);
        }
    }
}
