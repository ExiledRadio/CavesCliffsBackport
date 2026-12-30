package com.exiledradio.cavesandcliffsbackport.terrain;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Liquid lying on y 0 in a hybrid world (another mod's terrain from y 0 up). In a world of 0-255 y 0 is the bottom, so
 * a preset may lay a liquid there with nothing under it (RLCraft Dregora's parasite biomes have Scape and Run:
 * Parasites' dead blood in place of bedrock). Over 1.18's caves that liquid runs down all the way, a lake at a time. It
 * gets deepslate under it where the terrain below would let it through ({@code height.sealOldFloor}).
 */
final class OldFloor {

    /** In a saved chunk: its floor was looked at, so a hole dug in it later stays open. */
    private static final String TAG = CavesAndCliffsBackport.MOD_ID + ":OldFloor";
    /** The block right under the old floor: y -1. */
    private static final int UNDER_Y = 15;

    private OldFloor() {
    }

    static boolean on() {
        return ModConfig.height.sealOldFloor;
    }

    static boolean looked(net.minecraft.nbt.NBTTagCompound level) {
        return !on() || level.getBoolean(TAG);
    }

    static void markLooked(net.minecraft.nbt.NBTTagCompound level) {
        if (on()) {
            level.setBoolean(TAG, true);
        }
    }

    /** Whether the column's block at y 0 is a liquid that the given block at y -1 would let through. */
    static boolean leaks(ExtendedBlockStorage floor, int x, int z, IBlockState under) {
        return floor != Chunk.NULL_BLOCK_STORAGE && floor.get(x, 0, z).getMaterial().isLiquid()
                && !under.getMaterial().isSolid();
    }

    /** Whether the chunk holds nothing below y 0 but air and what ran down into it. */
    static boolean nothingBelow(ExtendedBlockStorage[] sections) {
        for (int slot = HeightLayout.FIRST_LOW_SLOT; slot < sections.length; slot++) {
            ExtendedBlockStorage s = sections[slot];
            if (s == Chunk.NULL_BLOCK_STORAGE) {
                continue;
            }
            for (int i = 0; i < 4096; i++) {
                Material m = s.get(i & 15, i >> 8, i >> 4 & 15).getMaterial();
                if (m != Material.AIR && !m.isLiquid()) {
                    return false;
                }
            }
        }
        return true;
    }

    /** A chunk saved before its floor was looked at: closes it, and has what ran down already run dry. */
    static void seal(World world, Chunk chunk, IBlockState deepslate) {
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        ExtendedBlockStorage under = sections[HeightLayout.slot(-1)];
        if (under == Chunk.NULL_BLOCK_STORAGE) {
            return;
        }
        boolean changed = false;
        for (int c = 0; c < 256; c++) {
            int x = c >> 4;
            int z = c & 15;
            if (!leaks(sections[0], x, z, under.get(x, UNDER_Y, z))) {
                continue;
            }
            under.set(x, UNDER_Y, z, deepslate);
            changed = true;
            IBlockState next = under.get(x, UNDER_Y - 1, z);
            if (next.getMaterial().isLiquid()) {
                world.scheduleBlockUpdate(new net.minecraft.util.math.BlockPos((chunk.x << 4) + x, -2, (chunk.z << 4) + z),
                        next.getBlock(), next.getBlock().tickRate(world), 0);
            }
        }
        if (changed) {
            chunk.markDirty();
        }
    }
}
