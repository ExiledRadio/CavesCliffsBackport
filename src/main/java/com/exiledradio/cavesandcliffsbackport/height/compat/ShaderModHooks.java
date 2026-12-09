package com.exiledradio.cavesandcliffsbackport.height.compat;

import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.height.Heights;

import net.minecraft.world.World;

/**
 * The OptiFine-free shader mods in a world with 1.18's height (patches in {@code height.asm.ModCompatPatches}).
 * <ul>
 * <li>Actinium (its own Celeritas fork) reads every section bound and storage index through
 * {@code DepthsUpdateCompat}, written for the Depths Update mod, whose sections below y 0 run the other way from ours
 * (its y -1 is slot 20, ours is 23). Each of those methods answers ours instead.</li>
 * <li>AUSM marks a loaded chunk's render chunks for rebuild by storage slot, treating the slot as the section's y and
 * as the render chunk's index in the frustum. In an extended world slot 20-23 is y -64..-1, and the frustum counts from
 * the world's bottom, so each slot becomes its section y (or frustum index) first.</li>
 * </ul>
 * Every answer is the mod's own in a world of 0-255.
 */
public final class ShaderModHooks {

    private ShaderModHooks() {
    }

    /** Actinium {@code DepthsUpdateCompat.getSectionCount}. */
    public static int sectionCount(World world) {
        return Heights.maxSection(world) - Heights.minSection(world);
    }

    /** Actinium {@code DepthsUpdateCompat.toStorageIndex}: our slot of section y, or -1 outside the world. */
    public static int storageIndex(World world, int sectionY) {
        if (sectionY < Heights.minSection(world) || sectionY >= Heights.maxSection(world)) {
            return -1;
        }
        return HeightLayout.sectionSlot(sectionY);
    }

    /** AUSM: the section y held in storage slot {@code slot}. */
    public static int slotSectionY(int slot) {
        return HeightLayout.slotBase(slot) >> 4;
    }

    /** AUSM: the frustum's y index (from the world's bottom) of the render chunk for storage slot {@code slot}. */
    public static int frustumIndex(World world, int slot) {
        return slotSectionY(slot) - Heights.minSection(world);
    }
}
