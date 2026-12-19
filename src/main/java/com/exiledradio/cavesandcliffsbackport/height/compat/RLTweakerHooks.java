package com.exiledradio.cavesandcliffsbackport.height.compat;

import com.exiledradio.cavesandcliffsbackport.height.Heights;

import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/**
 * RLTweaker (0.5.x and 0.7.x) and AIReducer in a world with 1.18's height (patch in {@code height.asm.ModCompatPatches}). Its
 * {@code reducedSearchSize} and {@code lessCollisions} replace the world's entity searches for items and players with
 * {@code WorldRadiusUtil}, which walks a chunk's entity lists itself and picks a list by {@code y >> 4}: in a world from
 * y -64 its lists start at section -4, so it read the list 64 blocks below the one the entity is in. No player found an
 * item near it (sneak pickup, ItemPhysic's look-at name and right-click), nor anything looking for players near it.
 * Each list index and the search's height bounds now count from the world's bottom; unchanged in a world of 0-255.
 */
public final class RLTweakerHooks {

    private RLTweakerHooks() {
    }

    /** The world's lowest section y, which the mod's {@code y >> 4} is lowered by to give the list's index. */
    public static int minSection(Chunk chunk) {
        World world = chunk.getWorld();
        return world == null ? 0 : Heights.minSection(world);
    }

    /** The world's bottom y: the lists cover from here, not from 0. */
    public static double minY(Chunk chunk) {
        return minSection(chunk) << 4;
    }

    /** {@code HookWorld.getCollisionBoxes} ({@code patchFasterBlockCollision}): the lowest y it reads, not 0. */
    public static int minY(World world) {
        return Heights.minY(world);
    }

    /** The highest y it reads, not 255. */
    public static int topY(World world) {
        return Heights.topY(world);
    }

    /**
     * The slot in the chunk's section array of section y {@code sectionY}: sections 0-19 at their own index, those
     * below y 0 at the end ({@code HeightLayout}); the section y itself in a world of 0-255.
     */
    public static int slot(int sectionY, World world) {
        return Heights.isExtended(world) ? com.exiledradio.cavesandcliffsbackport.height.HeightLayout.sectionSlot(sectionY)
                : sectionY;
    }
}
