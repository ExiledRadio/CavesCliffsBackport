package com.exiledradio.cavesandcliffsbackport.height.compat;

import com.exiledradio.cavesandcliffsbackport.height.Heights;

import net.minecraft.world.World;

/**
 * Lycanites Mobs 2.0.x and Bloodmoon 1.5.x in a world with 1.18's height (patches in {@code height.asm.ModCompatPatches}).
 * Lycanites' spawners search for a spawn height from y 0 up and use -1 for "no height found"; its creatures treat
 * y 0 as the ground under anything lower. Bloodmoon's spawner is a copy of vanilla's that draws a height from 0. Every
 * value here is the mod's own in a world of 0-255.
 */
public final class LycanitesHooks {

    private LycanitesHooks() {
    }

    /** A floor Lycanites wrote as 0: the world's bottom. */
    public static int floor(World world) {
        return Heights.minY(world);
    }

    /** Lycanites' "no height found" (-1): one below the world's bottom, so every real height counts as found. */
    public static int none(World world) {
        return Heights.minY(world) - 1;
    }

    /** {@code BloodmoonSpawner.getRandomChunkPosition}: the same draw as the patched vanilla spawner's. */
    public static int spawnY(java.util.Random random, int bound, World world) {
        return Heights.spawnY(random, bound, world);
    }
}
