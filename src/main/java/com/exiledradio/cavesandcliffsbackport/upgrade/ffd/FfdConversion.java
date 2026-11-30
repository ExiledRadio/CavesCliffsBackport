package com.exiledradio.cavesandcliffsbackport.upgrade.ffd;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.height.HeightHooks;
import com.exiledradio.cavesandcliffsbackport.terrain.BiomeMap;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes;
import com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.storage.RegionFile;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts a world made with Farmer's Future Delight (FFD) to this mod and the other backports, the first time it
 * is opened without FFD: its own 1.18 world ({@code ffd_cac}, y -64..319) becomes a Caves &amp; Cliffs world. Runs
 * once, from the overworld's constructor ({@code HeightHooks.worldConstructed}), before any chunk is read.
 *
 * <p>What FFD saves differently, and what is done about it (docs/FFD_WORLDS.md):
 * <ul>
 *   <li>Sections below 0 and above 255 sit in vanilla's {@code Sections} with Y -4..-1 and 16..19, which neither
 *       vanilla nor this mod reads there; they move to {@code cavesandcliffsbackport:Sections} unchanged.</li>
 *   <li>Its blocks and biomes are saved by number. Every chunk's numbers are rewritten from the old save's table
 *       ({@code level.dat}, backed up first as {@value #BACKUP}) to the backports' blocks at the matching state
 *       ({@link FfdTable}); a block no installed backport has becomes air and is counted in the log. Its waterlogging
 *       (a {@code waterlogged} property, or a carrier block) is dropped: the block stays, dry.</li>
 *   <li>A tile entity at a converted block takes the new block's own tile entity name, with its saved data (chests,
 *       barrels and the like keep their items); one whose new block has none is removed.</li>
 *   <li>Items, mobs, enchantments and potions are renamed wherever chunks and player files hold them; the
 *       registries keep FFD's names as aliases for the rest ({@link FfdMissing}).</li>
 *   <li>Chunks FFD made but never populated (never sent to a player) are dropped and made again by this mod's
 *       terrain; the rest become old chunks of an upgraded world, already full height, so new chunks blend toward
 *       them and no new structure reaches into them.</li>
 * </ul>
 * Each region file is written whole to a temporary file and moved over the old one; each converted chunk carries
 * {@value #MARK}, so a crash part way leaves files either side of the line and a restart finishes the rest.
 */
public final class FfdConversion {

    public static final String BACKUP = "level.dat.before-ffd-conversion";
    static final String STATE_FILE = CavesAndCliffsBackport.MOD_ID + "_ffd.dat";
    static final String MARK = CavesAndCliffsBackport.MOD_ID + ":FromFFD";
    static final String FFD_WORLD_TYPE = "ffd_cac";
    private static final Pattern REGION = Pattern.compile("^r\\.(-?[0-9]+)\\.(-?[0-9]+)\\.mca$");
    private static final Pattern DIM = Pattern.compile("^DIM-?[0-9]+$");

    private static volatile boolean sawFfdWorld;

    private final World world;
    private final File dir;
    private final boolean extended;
    /** Old state (id << 4 | meta) to new, or -1 to keep. */
    private final int[] blocks = new int[4096 << 4];
    /** Old states that are FFD's waterlogged form of another mod's block (vanilla's mostly), dried. */
    private final boolean[] dried = new boolean[4096 << 4];
    private long driedBlocks;
    /** Old FFD block id to its name, for the tile entity and block-name passes. */
    private final Map<Integer, String> ffdIds = new HashMap<>();
    private final int[] biomes = new int[256];
    private final Map<IBlockState, String> tileKeys = new HashMap<>();
    private final FfdTable table = FfdTable.get();

    // Counts, for the log and the state file.
    private int chunks;
    private int dropped;
    private int movedSections;
    private int lostSections;
    private long converted;
    private final Map<String, Long> lostBlocks = new TreeMap<>();
    private int tilesRenamed;
    private int tilesRemoved;
    private int entitiesRenamed;
    private int entitiesRemoved;
    private int itemsRenamed;
    private final Map<String, Integer> lostItems = new TreeMap<>();
    private int players;

    private FfdConversion(World world, File dir, boolean extended) {
        this.world = world;
        this.dir = dir;
        this.extended = extended;
        java.util.Arrays.fill(blocks, -1);
        java.util.Arrays.fill(biomes, -1);
    }

    /** Whether this game can convert an FFD world: FFD is not installed, and this mod's extended height is on. */
    public static boolean possible() {
        return !Loader.isModLoaded(FfdTable.MOD_ID) && WorldUpgrade.refusal() == null;
    }

    static void sawFfdWorld() {
        sawFfdWorld = true;
    }

    /**
     * From {@code HeightHooks.worldConstructed}, the overworld on the server, before its height is read: converts
     * an FFD world that has not been converted yet.
     */
    public static void worldConstructed(World world, File dir, WorldInfo info) {
        if (world.isRemote || world.provider == null || world.provider.getDimension() != 0
                || Loader.isModLoaded(FfdTable.MOD_ID)) {
            return;
        }
        File state = new File(new File(dir, "data"), STATE_FILE);
        if (state.isFile()) {
            return;
        }
        File backup = new File(dir, BACKUP);
        NBTTagCompound old = read(backup.isFile() ? backup : new File(dir, "level.dat"));
        if (old == null || !hasFfdBlocks(old)) {
            return;
        }
        String why = WorldUpgrade.refusal();
        if (why != null) {
            CavesAndCliffsBackport.LOGGER.error("This world was made with Farmer's Future Delight. It can only be converted "
                    + "with extended height on, which it is not: {}. Nothing was changed; put Farmer's Future Delight back "
                    + "to play it, or fix the above and open it again.", why);
            return;
        }
        boolean extended = FFD_WORLD_TYPE.equals(old.getCompoundTag("Data").getString("generatorName"));
        try {
            if (!backup.isFile()) {
                Files.copy(new File(dir, "level.dat").toPath(), backup.toPath());
            }
        } catch (IOException e) {
            CavesAndCliffsBackport.LOGGER.error("Farmer's Future Delight world: could not back up level.dat; not converted.", e);
            return;
        }
        long t = System.currentTimeMillis();
        CavesAndCliffsBackport.LOGGER.info("Converting a Farmer's Future Delight world ({}) to Caves & Cliffs Backport and the "
                + "installed backports. level.dat was backed up as {}. This runs once and can take a while for a big world.",
                extended ? "its 1.18 world, y -64 to 319" : "y 0 to 255", BACKUP);
        FfdConversion c = new FfdConversion(world, dir, extended);
        c.tables(old.getCompoundTag("FML").getCompoundTag("Registries"));
        c.dimensions();
        c.players(info);
        if (extended) {
            WorldUpgrade.convertedFullHeight(dir);
        }
        c.writeState(state, System.currentTimeMillis() - t);
        c.report(System.currentTimeMillis() - t);
    }

    private static boolean hasFfdBlocks(NBTTagCompound level) {
        NBTTagList ids = level.getCompoundTag("FML").getCompoundTag("Registries").getCompoundTag("minecraft:blocks")
                .getTagList("ids", 10);
        for (int i = 0; i < ids.tagCount(); i++) {
            if (FfdTable.isFfd(ids.getCompoundTagAt(i).getString("K"))) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // The number tables

    @SuppressWarnings("deprecation")
    private void tables(NBTTagCompound registries) {
        NBTTagList ids = registries.getCompoundTag("minecraft:blocks").getTagList("ids", 10);
        for (int i = 0; i < ids.tagCount(); i++) {
            NBTTagCompound e = ids.getCompoundTagAt(i);
            String name = e.getString("K");
            int id = e.getInteger("V");
            if (id < 0 || id >= 4096) {
                continue;
            }
            if (!FfdTable.isFfd(name)) {
                wetVanilla(name, id);
                continue;
            }
            ffdIds.put(id, name);
            for (int meta = 0; meta < 16; meta++) {
                IBlockState s = table.block(name, meta);
                blocks[id << 4 | meta] = s == null ? 0 : Block.getIdFromBlock(s.getBlock()) << 4 | s.getBlock().getMetaFromState(s);
            }
        }
        NBTTagList bio = registries.getCompoundTag("minecraft:biomes").getTagList("ids", 10);
        BiomeMap map = null;
        for (int i = 0; i < bio.tagCount(); i++) {
            NBTTagCompound e = bio.getCompoundTagAt(i);
            String name = e.getString("K");
            int id = e.getInteger("V");
            if (!FfdTable.isFfd(name) || id < 0 || id > 255) {
                continue;
            }
            if (map == null) {
                map = new BiomeMap();
            }
            int modern = Biomes.byName(new ResourceLocation(name).getPath());
            Biome b = modern >= 0 ? map.biome(modern) : net.minecraft.init.Biomes.PLAINS;
            biomes[id] = Biome.getIdForBiome(b) & 255;
        }
    }

    /**
     * FFD keeps a waterlogged vanilla (or other mod's) block in a meta the block does not use: the wet form of its
     * i-th dry state (by meta) at its i-th unused meta ({@code WaterloggedBlockApi}: stairs, fences, walls, panes,
     * trapdoors, ladders, signs, chests, leaves, rails, slabs). 1.12 reads an unused meta as air, so a shipwreck's
     * stairs and chests would vanish: they become the dry block. Any other unused meta becomes the block's own reading
     * of it.
     */
    @SuppressWarnings("deprecation")
    private void wetVanilla(String name, int oldId) {
        Block b = FfdTable.present(net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS, name);
        if (b == null) {
            return;
        }
        int id = Block.getIdFromBlock(b);
        List<Integer> dry = new ArrayList<>();
        boolean[] used = new boolean[16];
        for (int m = 0; m < 16; m++) {
            int canon;
            try {
                canon = b.getMetaFromState(b.getStateFromMeta(m)) & 15;
            } catch (RuntimeException e) {
                continue;
            }
            if (!dry.contains(canon)) {
                dry.add(canon);
            }
            used[canon] = true;
        }
        List<Integer> free = new ArrayList<>();
        for (int m = 0; m < 16; m++) {
            if (!used[m]) {
                free.add(m);
            }
        }
        for (int m = 0; m < 16; m++) {
            if (id == oldId && Block.BLOCK_STATE_IDS.getByValue(id << 4 | m) != null) {
                continue;
            }
            int i = free.indexOf(m);
            int to;
            if (i >= 0 && i < dry.size() && free.size() >= dry.size()) {
                to = dry.get(i);
            } else {
                try {
                    to = b.getMetaFromState(b.getStateFromMeta(m)) & 15;
                } catch (RuntimeException e) {
                    to = 0;
                }
            }
            blocks[oldId << 4 | m] = id << 4 | to;
            dried[oldId << 4 | m] = true;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Region files

    private void dimensions() {
        convertRegions(new File(dir, "region"), true);
        File[] subs = dir.listFiles();
        if (subs != null) {
            for (File sub : subs) {
                if (sub.isDirectory() && DIM.matcher(sub.getName()).matches()) {
                    convertRegions(new File(sub, "region"), false);
                }
            }
        }
    }

    private void convertRegions(File regions, boolean overworld) {
        String[] names = regions.list();
        if (names == null) {
            return;
        }
        java.util.Arrays.sort(names);
        for (String name : names) {
            Matcher m = REGION.matcher(name);
            if (!m.matches()) {
                continue;
            }
            File f = new File(regions, name);
            if (f.length() < 8192) {
                continue;
            }
            try {
                convertRegion(f, overworld);
            } catch (IOException e) {
                CavesAndCliffsBackport.LOGGER.error("Farmer's Future Delight world: could not convert {}; it is left as it was.", f, e);
            }
        }
    }

    private void convertRegion(File f, boolean overworld) throws IOException {
        File tmp = new File(f.getParentFile(), f.getName() + ".ffdtmp");
        if (tmp.exists() && !tmp.delete()) {
            throw new IOException("cannot delete " + tmp);
        }
        RegionFile in = new RegionFile(f);
        RegionFile out = new RegionFile(tmp);
        try {
            for (int x = 0; x < 32; x++) {
                for (int z = 0; z < 32; z++) {
                    if (!in.isChunkSaved(x, z)) {
                        continue;
                    }
                    NBTTagCompound root;
                    try (DataInputStream s = in.getChunkDataInputStream(x, z)) {
                        if (s == null) {
                            continue;
                        }
                        root = CompressedStreamTools.read(s);
                    }
                    if (!convertChunk(root, overworld)) {
                        dropped++;
                        continue;
                    }
                    try (DataOutputStream s = out.getChunkDataOutputStream(x, z)) {
                        CompressedStreamTools.write(root, s);
                    }
                }
            }
        } finally {
            in.close();
            out.close();
        }
        Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** @return false for a chunk to drop (FFD made it but never populated it) */
    private boolean convertChunk(NBTTagCompound root, boolean overworld) {
        NBTTagCompound level = root.getCompoundTag("Level");
        if (level.getBoolean(MARK)) {
            return true;
        }
        boolean full = overworld && extended;
        if (full && !level.getBoolean("TerrainPopulated")) {
            return false;
        }
        chunks++;
        NBTTagList sections = level.getTagList("Sections", 10);
        // Tile entities first: they are decided by the block that was there.
        tiles(level, sections);
        NBTTagList keep = new NBTTagList();
        NBTTagList ours = level.hasKey(HeightHooks.SECTIONS, 9) ? level.getTagList(HeightHooks.SECTIONS, 10) : new NBTTagList();
        for (int i = 0; i < sections.tagCount(); i++) {
            NBTTagCompound sec = sections.getCompoundTagAt(i);
            translate(sec);
            int y = sec.getByte("Y");
            if (y >= 0 && y < 16) {
                keep.appendTag(sec);
            } else if (full && y >= -4 && y < 20) {
                ours.appendTag(sec);
                movedSections++;
            } else {
                lostSections++;
            }
        }
        level.setTag("Sections", keep);
        if (full) {
            // Even an empty list says "saved by the extended world": the chunk is never given a part below 0 again.
            level.setTag(HeightHooks.SECTIONS, ours);
        }
        biomes(level);
        entities(level);
        ticks(level);
        level.setBoolean(MARK, true);
        return true;
    }

    private void translate(NBTTagCompound sec) {
        if (sec.hasKey("Palette", 11)) {
            // Roughly Enough IDs / Just Enough IDs: the section holds palette indices; the palette holds states.
            int[] palette = sec.getIntArray("Palette");
            for (int i = 0; i < palette.length; i++) {
                int to = map(palette[i]);
                if (to >= 0) {
                    palette[i] = to;
                }
            }
            sec.setIntArray("Palette", palette);
            return;
        }
        byte[] ids = sec.getByteArray("Blocks");
        byte[] data = sec.getByteArray("Data");
        byte[] add = sec.hasKey("Add", 7) ? sec.getByteArray("Add") : null;
        if (ids.length != 4096 || data.length != 2048) {
            return;
        }
        boolean changed = false;
        for (int i = 0; i < 4096; i++) {
            int id = ids[i] & 255 | (add == null ? 0 : nibble(add, i) << 8);
            int state = id << 4 | nibble(data, i);
            int to = map(state);
            if (to < 0) {
                continue;
            }
            int nid = to >> 4;
            ids[i] = (byte) nid;
            setNibble(data, i, to & 15);
            if (nid > 255 || add != null) {
                if (add == null) {
                    add = new byte[2048];
                }
                setNibble(add, i, nid >> 8);
            }
            changed = true;
        }
        if (changed) {
            sec.setByteArray("Blocks", ids);
            sec.setByteArray("Data", data);
            if (add != null) {
                sec.setByteArray("Add", add);
            }
        }
    }

    /** The new state of an old one, or -1 to keep it; counts what is converted and lost. */
    private int map(int state) {
        if (state < 0 || state >= blocks.length) {
            return -1;
        }
        int to = blocks[state];
        if (to < 0) {
            return -1;
        }
        if (dried[state]) {
            driedBlocks++;
        } else if (to == 0) {
            lostBlocks.merge(ffdIds.get(state >> 4), 1L, Long::sum);
        } else {
            converted++;
        }
        return to;
    }

    private static int nibble(byte[] a, int i) {
        return (a[i >> 1] >> ((i & 1) << 2)) & 15;
    }

    private static void setNibble(byte[] a, int i, int v) {
        int shift = (i & 1) << 2;
        a[i >> 1] = (byte) (a[i >> 1] & ~(15 << shift) | (v & 15) << shift);
    }

    /** The old state at a block position, from the chunk's (not yet converted) sections, or -1. */
    private static int oldState(NBTTagList sections, int x, int y, int z) {
        int sy = y >> 4;
        for (int i = 0; i < sections.tagCount(); i++) {
            NBTTagCompound sec = sections.getCompoundTagAt(i);
            if (sec.getByte("Y") != sy || sec.hasKey("Palette", 11)) {
                continue;
            }
            byte[] ids = sec.getByteArray("Blocks");
            byte[] data = sec.getByteArray("Data");
            if (ids.length != 4096 || data.length != 2048) {
                return -1;
            }
            int idx = (y & 15) << 8 | (z & 15) << 4 | (x & 15);
            byte[] add = sec.hasKey("Add", 7) ? sec.getByteArray("Add") : null;
            int id = ids[idx] & 255 | (add == null ? 0 : nibble(add, idx) << 8);
            return id << 4 | nibble(data, idx);
        }
        return -1;
    }

    // ---------------------------------------------------------------------------------------------
    // Tile entities, entities, items

    @SuppressWarnings("deprecation")
    private void tiles(NBTTagCompound level, NBTTagList sections) {
        NBTTagList list = level.getTagList("TileEntities", 10);
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound te = list.getCompoundTagAt(i);
            int old = oldState(sections, te.getInteger("x"), te.getInteger("y"), te.getInteger("z"));
            boolean ffdBlock = old >= 0 && ffdIds.containsKey(old >> 4);
            if (ffdBlock || FfdTable.isFfd(te.getString("id"))) {
                int to = ffdBlock ? blocks[old] : -1;
                String key = null;
                if (to > 0) {
                    Block b = Block.getBlockById(to >> 4);
                    key = tileKey(b.getStateFromMeta(to & 15));
                }
                if (key == null) {
                    tilesRemoved++;
                    continue;
                }
                if (!key.equals(te.getString("id"))) {
                    te.setString("id", key);
                    tilesRenamed++;
                }
            }
            walk(te);
            out.appendTag(te);
        }
        level.setTag("TileEntities", out);
    }

    /** The name of the tile entity a block makes in this state, or null when it makes none. */
    @Nullable
    private String tileKey(IBlockState state) {
        if (tileKeys.containsKey(state)) {
            return tileKeys.get(state);
        }
        String key = null;
        try {
            if (state.getBlock().hasTileEntity(state)) {
                TileEntity te = state.getBlock().createTileEntity(world, state);
                ResourceLocation rl = te == null ? null : TileEntity.getKey(te.getClass());
                key = rl == null ? null : rl.toString();
            }
        } catch (RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.debug("No tile entity for {}: {}", state, e.toString());
        }
        tileKeys.put(state, key);
        return key;
    }

    private void entities(NBTTagCompound level) {
        NBTTagList list = level.getTagList("Entities", 10);
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound e = list.getCompoundTagAt(i);
            String id = e.getString("id");
            if (FfdTable.isFfd(id) && table.entity(id) == null) {
                entitiesRemoved++;
                continue;
            }
            walk(e);
            out.appendTag(e);
        }
        level.setTag("Entities", out);
    }

    /** Every item, mob and block name inside a tag, renamed (items with no counterpart become empty). */
    private void walk(NBTTagCompound c) {
        if (c.hasKey("id", 8)) {
            String id = c.getString("id");
            if (FfdTable.isFfd(id)) {
                if (c.hasKey("Count")) {
                    item(c, id);
                } else {
                    String e = table.entity(id);
                    if (e != null) {
                        c.setString("id", e);
                        entitiesRenamed++;
                    }
                }
            }
        }
        if (c.hasKey("Potion", 8) && FfdTable.isFfd(c.getString("Potion"))) {
            String p = table.other("POTION_TYPES", c.getString("Potion"));
            c.setString("Potion", p == null ? "minecraft:water" : p);
        }
        blockName(c, "Block", "Data");
        blockName(c, "carried", "carriedData");
        blockName(c, "DisplayTile", "DisplayData");
        // A flower pot's plant.
        if (c.hasKey("Item", 8) && FfdTable.isFfd(c.getString("Item"))) {
            Object[] t = table.item(c.getString("Item"));
            c.setString("Item", t == null ? "minecraft:air" : (String) t[0]);
        }
        for (String key : new ArrayList<>(c.getKeySet())) {
            NBTBase tag = c.getTag(key);
            if (tag instanceof NBTTagCompound) {
                walk((NBTTagCompound) tag);
            } else if (tag instanceof NBTTagList && ((NBTTagList) tag).getTagType() == 10) {
                NBTTagList l = (NBTTagList) tag;
                for (int i = 0; i < l.tagCount(); i++) {
                    walk(l.getCompoundTagAt(i));
                }
            }
        }
    }

    private void item(NBTTagCompound c, String id) {
        Object[] t = table.item(id);
        if (t == null) {
            lostItems.merge(id, 1, Integer::sum);
            c.setString("id", "minecraft:air");
            c.setByte("Count", (byte) 0);
            return;
        }
        c.setString("id", (String) t[0]);
        int meta = (Integer) t[1];
        if (meta >= 0) {
            c.setShort("Damage", (short) meta);
        }
        itemsRenamed++;
    }

    /** A block saved by name (falling blocks, endermen, minecarts), with its meta beside it. */
    @SuppressWarnings("deprecation")
    private void blockName(NBTTagCompound c, String nameKey, String metaKey) {
        if (!c.hasKey(nameKey, 8) || !FfdTable.isFfd(c.getString(nameKey))) {
            return;
        }
        IBlockState s = table.block(c.getString(nameKey), c.getInteger(metaKey));
        if (s == null) {
            s = Blocks.AIR.getDefaultState();
        }
        ResourceLocation rl = s.getBlock().getRegistryName();
        c.setString(nameKey, rl == null ? "minecraft:air" : rl.toString());
        c.setInteger(metaKey, s.getBlock().getMetaFromState(s));
    }

    private void biomes(NBTTagCompound level) {
        if (level.hasKey("Biomes", 7)) {
            byte[] b = level.getByteArray("Biomes");
            for (int i = 0; i < b.length; i++) {
                int to = biomes[b[i] & 255];
                if (to >= 0) {
                    b[i] = (byte) to;
                }
            }
            level.setByteArray("Biomes", b);
        } else if (level.hasKey("Biomes", 11)) {
            int[] b = level.getIntArray("Biomes");
            for (int i = 0; i < b.length; i++) {
                if (b[i] >= 0 && b[i] < 256 && biomes[b[i]] >= 0) {
                    b[i] = biomes[b[i]];
                }
            }
            level.setIntArray("Biomes", b);
        }
    }

    /** Scheduled block updates name their block. */
    private void ticks(NBTTagCompound level) {
        if (!level.hasKey("TileTicks", 9)) {
            return;
        }
        NBTTagList list = level.getTagList("TileTicks", 10);
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            String name = t.getString("i");
            if (FfdTable.isFfd(name)) {
                IBlockState s = table.block(name, 0);
                if (s == null || s.getBlock().getRegistryName() == null) {
                    continue;
                }
                t.setString("i", s.getBlock().getRegistryName().toString());
            }
            out.appendTag(t);
        }
        level.setTag("TileTicks", out);
    }

    // ---------------------------------------------------------------------------------------------
    // Players

    private void players(WorldInfo info) {
        NBTTagCompound single = info.getPlayerNBTTagCompound();
        if (single != null) {
            walk(single);
            players++;
        }
        File[] files = new File(dir, "playerdata").listFiles((d, n) -> n.endsWith(".dat"));
        if (files == null) {
            return;
        }
        for (File f : files) {
            NBTTagCompound tag = read(f);
            if (tag == null) {
                continue;
            }
            walk(tag);
            if (write(f, tag)) {
                players++;
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // State and report

    private void writeState(File file, long ms) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("State", "converted");
        tag.setLong("Converted", System.currentTimeMillis());
        tag.setBoolean("Extended", extended);
        tag.setInteger("Chunks", chunks);
        tag.setInteger("Dropped", dropped);
        tag.setLong("Blocks", converted);
        tag.setInteger("MovedSections", movedSections);
        tag.setInteger("LostSections", lostSections);
        NBTTagCompound lost = new NBTTagCompound();
        for (Map.Entry<String, Long> e : lostBlocks.entrySet()) {
            lost.setLong(e.getKey(), e.getValue());
        }
        tag.setTag("LostBlocks", lost);
        NBTTagCompound items = new NBTTagCompound();
        for (Map.Entry<String, Integer> e : lostItems.entrySet()) {
            items.setInteger(e.getKey(), e.getValue());
        }
        tag.setTag("LostItems", items);
        tag.setLong("Millis", ms);
        file.getParentFile().mkdirs();
        write(file, tag);
    }

    private void report(long ms) {
        CavesAndCliffsBackport.LOGGER.info("Farmer's Future Delight world converted in {} s: {} chunks ({} never populated "
                + "dropped, made again by this mod's terrain), {} blocks now the backports', {} sections below 0 and above "
                + "255 kept{}; {} waterlogged blocks of other mods kept, dry; {} tile entities renamed, {} removed; {} mobs "
                + "renamed, {} removed; {} item stacks renamed; {} player files.", ms / 1000, chunks, dropped, converted,
                movedSections, lostSections > 0 ? " (" + lostSections + " outside the world's height dropped)" : "",
                driedBlocks, tilesRenamed,
                tilesRemoved, entitiesRenamed, entitiesRemoved, itemsRenamed, players);
        if (!lostBlocks.isEmpty()) {
            CavesAndCliffsBackport.LOGGER.warn("Farmer's Future Delight blocks no installed backport has, now air: {}", lostBlocks);
        }
        if (!lostItems.isEmpty()) {
            CavesAndCliffsBackport.LOGGER.warn("Farmer's Future Delight items no installed backport has, removed: {}", lostItems);
        }
        List<String> notes = new ArrayList<>();
        if (extended) {
            notes.add("the world is a Caves & Cliffs world now (y -64 to 319)");
        }
        notes.add("level.dat from before is " + BACKUP);
        CavesAndCliffsBackport.LOGGER.info("Farmer's Future Delight conversion done: {}.", String.join("; ", notes));
    }

    @Nullable
    private static NBTTagCompound read(File f) {
        if (!f.isFile()) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(f)) {
            return CompressedStreamTools.readCompressed(in);
        } catch (IOException e) {
            CavesAndCliffsBackport.LOGGER.error("Farmer's Future Delight world: could not read {}.", f, e);
            return null;
        }
    }

    private static boolean write(File f, NBTTagCompound tag) {
        File tmp = new File(f.getParentFile(), f.getName() + ".ffdtmp");
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                CompressedStreamTools.writeCompressed(tag, out);
            }
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            CavesAndCliffsBackport.LOGGER.error("Farmer's Future Delight world: could not write {}.", f, e);
            return false;
        }
    }
}
