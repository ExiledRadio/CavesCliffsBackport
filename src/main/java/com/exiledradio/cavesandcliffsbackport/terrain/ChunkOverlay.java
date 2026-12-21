package com.exiledradio.cavesandcliffsbackport.terrain;

import net.minecraft.world.chunk.Chunk;

import java.util.function.LongPredicate;

import javax.annotation.Nullable;

/**
 * Another mod's builder over the 1.18 terrain ({@link ModernGenerator#overlay}): Lost Cities' cities, highways and
 * railways in a {@code lc_cavescliffs} world ({@code compat.lostcities}). The 1.18 generator makes every chunk as
 * in a Caves &amp; Cliffs world; the overlay then changes what it builds over. Server thread.
 */
public interface ChunkOverlay {

    /**
     * A finished chunk, before its light: the overlay changes its blocks.
     *
     * @return the positions it changed ({@code BlockPos.toLong}), or null for none
     */
    @Nullable
    LongPredicate chunkMade(Chunk chunk);

    /** Whether the chunk is built over (a city): 1.18's villages, temples, monuments and mansions stay out of it. */
    boolean blocksSurfaceStructures(int x, int z);

    /** The chunk was populated (1.18's structures and the animals): the overlay's own population (loot, spawners). */
    void populated(int x, int z);
}
