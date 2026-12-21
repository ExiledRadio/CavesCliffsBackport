package com.exiledradio.cavesandcliffsbackport.height.compat;

import com.exiledradio.cavesandcliffsbackport.height.Heights;
import net.minecraft.world.World;

/**
 * Bedrock Ores 1.2.x (Sangar's, {@code li.cil.bedrockores}) in an overworld from y -64 (patch in
 * {@code height.asm.ModCompatPatches.BedrockOresVeinPatch}). Its world generator looks for bedrock from
 * {@code veinBaseY} (5) down to y 0 and turns the top layers it finds into bedrock ores: vanilla's bottom. In a
 * Caves &amp; Cliffs or hybrid (OTG, RTG, Biomes O' Plenty) overworld the bottom bedrock is at y -64 to -60, and y 0 to
 * 5 is deepslate, so it found none and no vein generated. The patched scan runs from {@code veinBaseY - 64} down to
 * -64 there, over the real bedrock floor: 1.18's uneven one, or the single layer of {@code height.flatBedrock}.
 * Other dimensions (an extended Nether keeps its bedrock at y 0 to 4) and worlds of 0-255 scan as shipped.
 */
public final class BedrockOresHooks {

    private BedrockOresHooks() {
    }

    /** How far below the shipped heights the scan runs: the bottom of an extended overworld, else 0. */
    public static int bottom(World world) {
        if (world == null || world.provider == null || world.provider.getDimension() != 0) {
            return 0;
        }
        int min = Heights.minY(world);
        return min < 0 ? min : 0;
    }
}
