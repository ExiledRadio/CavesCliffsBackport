package com.exiledradio.cavesandcliffsbackport.height.compat;

import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.height.HeightWorld;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;

/**
 * Recurrent Complex 1.4.8.x and IvToolkit 1.3.x in an extended world (patch in
 * {@code height.asm.ModCompatPatches.RecurrentComplex*}). Recurrent Complex measures from y 0: its "bedrock" height is
 * a fixed 0, its move ray and placement range stop at 0, a structure must start at y 1 or above, and each chunk's
 * write box starts at y 1. So a structure meant to sit just above bedrock (RLCraft's underground towns and dungeons)
 * was built at y 4 to 12 in a world whose bedrock is at -64, in the cave layer instead of the deepslate. The patched
 * sites use the world's bottom instead; in a world of 0-255 every answer is the shipped one.
 */
public final class RecurrentComplexHooks {

    private static final boolean WORLD_PATCHED = HeightWorld.class.isAssignableFrom(World.class);

    private RecurrentComplexHooks() {
    }

    /**
     * {@code Structures.chunkBoundingBox}: vanilla's 2D box runs from y 1. With extended height on, it starts at the
     * lowest bottom an extended world has; blocks below a world's own bottom are refused by the world as before.
     */
    public static StructureBoundingBox chunkBox(StructureBoundingBox box) {
        if (WORLD_PATCHED && box.minY > HeightLayout.EXTENDED_MIN_Y) {
            box.minY = HeightLayout.EXTENDED_MIN_Y;
        }
        return box;
    }

    /**
     * {@code StructureGenerator.boundingBox}: whether the placer found a height. Placers answer -1 for none, and the shipped
     * test is {@code y >= 0}; heights below 0 count too, so only -1 (and {@link Integer#MIN_VALUE}) is "none". A
     * structure whose chosen height is exactly -1 is therefore still skipped, as it was.
     */
    public static boolean placed(int y) {
        return y >= 0 || (y != -1 && y != Integer.MIN_VALUE);
    }
}
