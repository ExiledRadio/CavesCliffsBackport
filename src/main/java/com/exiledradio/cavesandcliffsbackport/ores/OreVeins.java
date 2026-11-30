package com.exiledradio.cavesandcliffsbackport.ores;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.deepslate.ModdedRawOres;
import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ModdedVeins;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Large ore veins of other mods' metals in a Caves &amp; Cliffs world's 1.18 terrain ({@code height.moddedOreVeins}):
 * {@link ModdedVeins} finds the positions in a finished chunk, this places the blocks into the 1.12 chunk. A vein block
 * is the metal's first stone ore (its deepslate form where it replaces deepslate), its raw ore block, or granite (upper
 * band) or tuff (lower band). Metals come from {@code height.moddedOreVeinMetals}; a metal gets veins only with raw ores
 * on and an ore of it in the game ({@link ModdedRawOres}). One per chunk generator; server thread.
 */
public final class OreVeins {

    private static volatile List<String> lastTable = new ArrayList<String>();

    /** Vein blocks placed in this world this session, per metal number * 4 + kind (logged when the world unloads). */
    private final long[] placed;
    /** The lowest and highest y of a placed ore or raw block, per metal number. */
    private final int[] lowY;
    private final int[] highY;
    private long chunks;

    private final ModdedVeins veins;
    private final IBlockState[] ore;
    private final IBlockState[] deepOre;
    private final IBlockState[] raw;
    private final IBlockState granite;
    private final IBlockState tuff;
    private final String[] names;

    private OreVeins(ModdedVeins veins, IBlockState[] ore, IBlockState[] deepOre, IBlockState[] raw, String[] names,
                     IBlockState granite, IBlockState tuff) {
        this.veins = veins;
        this.ore = ore;
        this.deepOre = deepOre;
        this.raw = raw;
        this.names = names;
        this.granite = granite;
        this.tuff = tuff;
        this.placed = new long[names.length * 4];
        this.lowY = new int[names.length];
        this.highY = new int[names.length];
        java.util.Arrays.fill(this.lowY, Integer.MAX_VALUE);
        java.util.Arrays.fill(this.highY, Integer.MIN_VALUE);
    }

    /** The metal names, by metal number. */
    public String name(int metal) {
        return metal < names.length ? names[metal] : "?";
    }

    /** The metals of the last world set up (for the census and the report). */
    public static List<String> table() {
        return lastTable;
    }

    /**
     * The veins of a world with this noise, or null when the setting is off or no listed metal has an ore here.
     *
     * @param granite the fill's granite and tuff as 1.12 states
     */
    @Nullable
    public static OreVeins of(OverworldNoise noise, IBlockState granite, IBlockState tuff) {
        if (!ModConfig.height.moddedOreVeins || !ModdedRawOres.enabled() || ModConfig.height.moddedOreVeinFrequency <= 0.0D) {
            return null;
        }
        List<IBlockState> ores = new ArrayList<IBlockState>();
        List<IBlockState> deep = new ArrayList<IBlockState>();
        List<IBlockState> raws = new ArrayList<IBlockState>();
        List<String> names = new ArrayList<String>();
        List<Integer> upper = new ArrayList<Integer>();
        List<Integer> lower = new ArrayList<Integer>();
        List<String> table = new ArrayList<String>();
        List<String> skipped = new ArrayList<String>();
        for (String entry : ModConfig.height.moddedOreVeinMetals) {
            String e = entry == null ? "" : entry.trim();
            if (e.isEmpty()) {
                continue;
            }
            String[] parts = e.split("=", 3);
            String name = parts[0].trim();
            String band = parts.length < 2 ? "" : parts[1].trim().toLowerCase(Locale.ROOT);
            String which = parts.length < 3 ? "" : parts[2].trim();
            boolean up;
            if ("upper".equals(band)) {
                up = true;
            } else if ("lower".equals(band)) {
                up = false;
            } else {
                CavesAndCliffsBackport.LOGGER.warn("height.moddedOreVeinMetals: \"{}\" is not Name=upper or Name=lower "
                        + "(optionally =modid:name:meta); ignored.", entry);
                continue;
            }
            ModdedRawOres.Metal m = ModdedRawOres.metal(name);
            if (m == null || m.own() || !m.active() || m.block() == null) {
                skipped.add(name);
                continue;
            }
            if (names.contains(m.name)) {
                continue;
            }
            List<IBlockState> stones = m.stoneOres();
            if (stones.isEmpty()) {
                skipped.add(name);
                continue;
            }
            IBlockState stone = which.isEmpty() ? stones.get(0) : chosen(stones, which);
            if (stone == null) {
                CavesAndCliffsBackport.LOGGER.warn("height.moddedOreVeinMetals: {} is not one of {}'s ores here ({}); its first is used.",
                        which, m.name, stones);
                stone = stones.get(0);
            }
            IBlockState form = com.exiledradio.cavesandcliffsbackport.deepslate.ModdedOres.deepslateForm(stone);
            int index = names.size();
            if (index >= 256) {
                break;
            }
            names.add(m.name);
            ores.add(stone);
            deep.add(form != null ? form : stone);
            raws.add(m.block().getDefaultState());
            (up ? upper : lower).add(index);
            table.add(m.name + " (" + (up ? "upper" : "lower") + "): " + stone + (form != null ? ", " + form : "")
                    + ", " + m.block().getRegistryName());
        }
        lastTable = table;
        if (names.isEmpty()) {
            if (!skipped.isEmpty()) {
                CavesAndCliffsBackport.LOGGER.info("Modded ore veins: none of {} has an ore with a raw ore in this game.", skipped);
            }
            return null;
        }
        ModdedVeins v = new ModdedVeins(noise, ints(upper), ints(lower), ModConfig.height.moddedOreVeinFrequency);
        if (!v.active()) {
            return null;
        }
        CavesAndCliffsBackport.LOGGER.info("Modded ore veins (threshold {}): {}{}", String.format(Locale.ROOT, "%.3f", v.threshold()),
                table, skipped.isEmpty() ? "" : "; no ore with a raw ore here: " + skipped);
        return new OreVeins(v, ores.toArray(new IBlockState[0]), deep.toArray(new IBlockState[0]),
                raws.toArray(new IBlockState[0]), names.toArray(new String[0]), granite, tuff);
    }

    /** The ore among a metal's that {@code modid:name} or {@code modid:name:meta} names, or null. */
    @Nullable
    private static IBlockState chosen(List<IBlockState> stones, String which) {
        String[] p = which.split(":");
        if (p.length < 2) {
            return null;
        }
        String id = p[0] + ":" + p[1];
        int meta = -1;
        if (p.length > 2) {
            try {
                meta = Integer.parseInt(p[2]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        for (IBlockState st : stones) {
            Block b = st.getBlock();
            if (b.getRegistryName() != null && id.equals(b.getRegistryName().toString())
                    && (meta < 0 || b.getMetaFromState(st) == meta)) {
                return st;
            }
        }
        return null;
    }

    private static int[] ints(List<Integer> l) {
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = l.get(i);
        }
        return a;
    }

    /**
     * Places the veins of a finished chunk (its codes in {@code blocks}) into the 1.12 chunk's sections, below
     * {@code maxY}, where the finished chunk has plain stone or deepslate. Returns how many blocks were placed.
     */
    public int apply(Chunk chunk, char[] blocks, int maxY) {
        int n = veins.find(chunk.x, chunk.z, blocks, maxY);
        chunks++;
        if (n == 0) {
            return 0;
        }
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        boolean sky = chunk.getWorld().provider.hasSkyLight();
        for (int i = 0; i < n; i++) {
            int p = veins.at(i);
            int at = ModdedVeins.index(p);
            int kind = ModdedVeins.kind(p);
            int metal = ModdedVeins.metal(p);
            int c = at / Pipeline.HEIGHT;
            int y = at % Pipeline.HEIGHT + Pipeline.MIN_Y;
            IBlockState state = state(p, blocks);
            int slot = HeightLayout.slot(y);
            ExtendedBlockStorage s = sections[slot];
            if (s == Chunk.NULL_BLOCK_STORAGE) {
                s = new ExtendedBlockStorage(HeightLayout.slotBase(slot), sky);
                sections[slot] = s;
            }
            s.set(c >> 4, y & 15, c & 15, state);
            placed[metal * 4 + kind]++;
            if (kind <= ModdedVeins.KIND_RAW) {
                lowY[metal] = Math.min(lowY[metal], y);
                highY[metal] = Math.max(highY[metal], y);
            }
        }
        return n;
    }

    /** The block of a found position over the finished chunk's code there. */
    private IBlockState state(int p, char[] blocks) {
        int metal = ModdedVeins.metal(p);
        switch (ModdedVeins.kind(p)) {
            case ModdedVeins.KIND_ORE:
                return blocks[ModdedVeins.index(p)] == BlockCodes.DEEPSLATE ? deepOre[metal] : ore[metal];
            case ModdedVeins.KIND_RAW:
                return raw[metal];
            case ModdedVeins.KIND_GRANITE:
                return granite;
            default:
                return tuff;
        }
    }

    /**
     * What {@link #apply} would place for a finished chunk, without placing it: Pipeline index ((x * 16 + z) * 384 +
     * y + 64) to state.
     */
    public java.util.Map<Integer, IBlockState> blocks(int cx, int cz, char[] blocks, int maxY) {
        java.util.Map<Integer, IBlockState> out = new java.util.HashMap<Integer, IBlockState>();
        int n = veins.find(cx, cz, blocks, maxY);
        for (int i = 0; i < n; i++) {
            int p = veins.at(i);
            out.put(ModdedVeins.index(p), state(p, blocks));
        }
        return out;
    }

    /** One log line: what the veins placed in this world this session, per metal (when the world unloads). */
    public void logPlaced() {
        if (chunks == 0) {
            return;
        }
        StringBuilder b = new StringBuilder();
        for (int m = 0; m < names.length; m++) {
            long ore = placed[m * 4 + ModdedVeins.KIND_ORE];
            long rawBlocks = placed[m * 4 + ModdedVeins.KIND_RAW];
            long filler = placed[m * 4 + ModdedVeins.KIND_GRANITE] + placed[m * 4 + ModdedVeins.KIND_TUFF];
            b.append(m == 0 ? "" : "; ").append(names[m]).append(' ').append(ore).append(" ore, ").append(rawBlocks)
                    .append(" raw blocks, ").append(filler).append(" filler");
            if (ore + rawBlocks > 0) {
                b.append(", y ").append(lowY[m]).append(" to ").append(highY[m]);
            }
        }
        CavesAndCliffsBackport.LOGGER.info("Modded ore veins placed in {} chunks this session: {}", chunks, b);
    }

    /** Whether a block is one of the veins' ores or raw blocks (for tests). */
    public boolean isVeinBlock(Block b) {
        for (int i = 0; i < ore.length; i++) {
            if (ore[i].getBlock() == b || deepOre[i].getBlock() == b || raw[i].getBlock() == b) {
                return true;
            }
        }
        return false;
    }
}
