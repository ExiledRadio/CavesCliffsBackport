package com.exiledradio.cavesandcliffsbackport.terrain;

import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Blending;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Upgrade;
import com.exiledradio.cavesandcliffsbackport.upgrade.OldChunks;
import com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An upgraded world's chunks for the 1.18 pipeline ({@link Pipeline.Upgrades}): which are old and still to upgrade,
 * the blending data of the old ones near each chunk, and the old blocks the 1.18 features read from y 0 up.
 * Server thread only.
 */
final class UpgradeTerrain implements Pipeline.Upgrades {

    final WorldUpgrade upgrade;
    final OldChunks chunks;
    private final StateMap states;
    /** BlendingData per old chunk, calculated once (its sides never change: which chunks are old is fixed). */
    private final LinkedHashMap<Long, Blending.Data> data = new LinkedHashMap<Long, Blending.Data>(1024, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Blending.Data> eldest) {
            return size() > 8192;
        }
    };
    /** Old chunks with no data (not on disk): kept apart so they are not read again. */
    private static final Blending.Data NONE = null;
    /** Block code per state id (OldChunks.stateId), 0xFFFF until asked; grows for block ids over 4095. */
    private char[] codes = new char[65536];
    @Nullable
    private Map<IBlockState, Integer> byState;

    UpgradeTerrain(WorldServer world, WorldUpgrade upgrade, StateMap states) {
        this.upgrade = upgrade;
        this.chunks = new OldChunks(world);
        this.states = states;
        Arrays.fill(codes, (char) 0xFFFF);
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | (cz & 0xFFFFFFFFL);
    }

    /**
     * Whether the pipeline must fill and decorate the chunk although the world holds it: an old chunk that is still
     * to get its part below y 0 and gets one (it has a floor at y 0, {@link WorldUpgrade#eligible}). An old
     * chunk that never will is marked done.
     */
    boolean upgrades(int cx, int cz) {
        if (!upgrade.pending(cx, cz)) {
            return false;
        }
        OldChunks.OldChunk c = chunks.get(cx, cz);
        if (c == null && upgrade.hybrid()) {
            // A hybrid world's chunk its generator has not made yet: it gets its part below 0 once it is made.
            return true;
        }
        if (c == null || !upgrade.eligible(c)) {
            upgrade.markDone(cx, cz);
            return false;
        }
        return true;
    }

    @Nullable
    @Override
    public Upgrade forChunk(int cx, int cz, boolean blocks) {
        if (upgrade.hybrid()) {
            return hybrid(cx, cz, blocks);
        }
        boolean old = upgrade.isOld(cx, cz);
        boolean upgrading = old && upgrades(cx, cz);
        int r = Blending.HEIGHT_RANGE_CHUNKS;
        int side = 2 * r + 1;
        Blending.Data[] near = null;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!upgrade.isOld(cx + dx, cz + dz)) {
                    continue;
                }
                Blending.Data d = data(cx + dx, cz + dz);
                if (d != null) {
                    if (near == null) {
                        near = new Blending.Data[side * side];
                    }
                    near[(dx + r) * side + dz + r] = d;
                }
            }
        }
        if (near == null && !old) {
            return null;
        }
        Blending.Blender blender = near == null ? null : new Blending.Blender(cx, cz, near);
        OldChunks.OldChunk c = old ? chunks.get(cx, cz) : null;
        // Only a chunk the carvers run in has the filter: a new one, or an old one being upgraded.
        Blending.CarveMask mask = old && !upgrading ? null : Blending.CarveMask.of(upgrading, oldSides(cx, cz));
        char[] oldCodes = blocks && c != null ? codes(c) : null;
        boolean[] holes = upgrading ? c.holes() : null;
        byte[] biomes = c != null ? biomes(c) : null;
        return new Upgrade(upgrading, upgrading && !c.populated, blender, mask, oldCodes, holes, biomes);
    }

    /**
     * A hybrid world's chunk ({@link WorldUpgrade#hybrid}): every chunk is old, so nothing blends (1.18's Blender
     * inside old land changes nothing but the biomes), and 1.12's population, not 1.18's features, decorates from y 0
     * up. A chunk not made yet upgrades once it is; until then its blocks from y 0 up are unknown (the features read
     * the noise's there, and write only below 0).
     */
    private Upgrade hybrid(int cx, int cz, boolean blocks) {
        boolean upgrading = upgrades(cx, cz);
        OldChunks.OldChunk c = chunks.get(cx, cz);
        Blending.CarveMask mask = upgrading ? Blending.CarveMask.of(true, 0xFF) : null;
        char[] oldCodes = blocks && c != null ? codes(c) : null;
        boolean[] holes = upgrading && c != null ? c.holes() : null;
        byte[] biomes = c != null ? biomesOf(c) : null;
        return new Upgrade(upgrading, false, null, mask, oldCodes, holes, biomes);
    }

    /** The Direction8 bits around cx, cz whose chunk is old. */
    private int oldSides(int cx, int cz) {
        int sides = 0;
        for (int d = 0; d < 8; d++) {
            if (upgrade.isOld(cx + Blending.STEPS[d][0], cz + Blending.STEPS[d][1])) {
                sides |= 1 << d;
            }
        }
        return sides;
    }

    @Nullable
    private Blending.Data data(int cx, int cz) {
        long k = key(cx, cz);
        if (data.containsKey(k)) {
            return data.get(k);
        }
        OldChunks.OldChunk c = chunks.get(cx, cz);
        Blending.Data d = NONE;
        if (c != null) {
            int newSides = ~oldSides(cx, cz) & 0xFF;
            d = new Blending.Data(OldChunks.blocks(c), newSides);
        }
        data.put(k, d);
        return d;
    }

    /** The old chunk's biomes per column (x * 16 + z), 1.18 ids. */
    private static byte[] biomes(OldChunks.OldChunk c) {
        byte[] out = new byte[256];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                out[x * 16 + z] = (byte) BiomeMap.upgraded(c.biome(x, z));
            }
        }
        return out;
    }

    /**
     * {@link #biomes}, but in a hybrid world a biome 1.18 has no counterpart of (OTG's own, another mod's) is plains
     * rather than the noise's: the noise there belongs to 1.18's terrain, not this generator's.
     */
    byte[] biomesOf(OldChunks.OldChunk c) {
        byte[] out = biomes(c);
        if (upgrade.hybrid()) {
            for (int i = 0; i < out.length; i++) {
                if (out[i] < 0) {
                    out[i] = (byte) com.exiledradio.cavesandcliffsbackport.terrain.core.Biomes.PLAINS;
                }
            }
        }
        return out;
    }

    /** The old chunk's blocks as block codes, (x * 16 + z) * 256 + y. */
    char[] codes(OldChunks.OldChunk c) {
        int[] ids = c.ids();
        char[] out = new char[ids.length];
        int last = -1;
        char lastCode = 0;
        for (int i = 0; i < ids.length; i++) {
            int id = ids[i];
            if (id != last) {
                last = id;
                lastCode = code(id);
            }
            out[i] = lastCode;
        }
        return out;
    }

    /** The 1.18 terrain's own code of a 1.12 state, or null. */
    @Nullable
    private Integer own(IBlockState state) {
        if (byState == null) {
            byState = new HashMap<>();
            for (int code = BlockCodes.count() - 1; code >= 0; code--) {
                IBlockState s = states.state(code);
                if (s != null) {
                    byState.put(s, code);
                }
            }
        }
        return byState.get(state);
    }

    /**
     * Whether the terrain took this block for stone, having no code for it (other mods' blocks mostly): a feature that
     * replaces stone must not replace it.
     */
    boolean standIn(IBlockState state) {
        Material m = state.getMaterial();
        return m != Material.AIR && m != Material.WATER && m != Material.LAVA && state.getBlock() != Blocks.BEDROCK
                && own(state) == null;
    }

    /** The block code of a 1.12 state: its own where the 1.18 terrain has it, else air, water, lava or stone. */
    char code(int id) {
        if (id >= codes.length) {
            int asked = codes.length;
            codes = Arrays.copyOf(codes, Integer.highestOneBit(id) << 1);
            Arrays.fill(codes, asked, codes.length, (char) 0xFFFF);
        }
        char c = codes[id];
        if (c != 0xFFFF) {
            return c;
        }
        IBlockState state = OldChunks.state(id);
        int code;
        Integer own = state == null ? null : own(state);
        if (own != null) {
            code = own;
        } else if (state == null || state.getMaterial() == Material.AIR) {
            code = BlockCodes.AIR;
        } else if (state.getMaterial() == Material.WATER) {
            code = BlockCodes.WATER;
        } else if (state.getMaterial() == Material.LAVA) {
            code = BlockCodes.LAVA;
        } else if (state.getBlock() == Blocks.BEDROCK) {
            code = BlockCodes.BEDROCK;
        } else {
            code = BlockCodes.STONE;
        }
        codes[id] = (char) code;
        return (char) code;
    }
}
