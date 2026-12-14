package com.exiledradio.cavesandcliffsbackport.height.client;

import com.exiledradio.cavesandcliffsbackport.height.Heights;
import com.exiledradio.cavesandcliffsbackport.height.compat.MapHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;

/** The world the player is in, for patched map screens that have no world at hand (see {@code compat.MapHooks}). */
public final class MapClientHooks {

    private MapClientHooks() {
    }

    /** The lowest block y of the player's world. */
    public static int bottom() {
        return Heights.minY(Minecraft.getMinecraft().world);
    }

    /** The highest block y of the player's world. */
    public static int top() {
        return Heights.topY(Minecraft.getMinecraft().world);
    }

    /** The lowest cave layer (16 blocks high) of the player's world: 0 in an ordinary one. */
    public static int bottomLayer() {
        return bottom() >> 4;
    }

    /** The highest cave layer: 15 in an ordinary world. */
    public static int topLayer() {
        return top() >> 4;
    }

    private static boolean tall() {
        return Heights.isTall(Minecraft.getMinecraft().world);
    }

    // ---------------------------------------------------------------------------------------------
    // Heights kept in one byte (VoxelMap 1.9, MapWriter). A byte holds 256 of a tall world's 384 heights, so it keeps
    // y & 255 and is read back as the height with that byte nearest to a known one.
    // ---------------------------------------------------------------------------------------------

    /** {@code y & 255}, kept off the byte that says "nothing here": 0. */
    public static int packY(int y) {
        return tall() ? MapHooks.packByte(y, false) : y & 255;
    }

    /** The same for VoxelMap 1.9, where 255 is taken too ("solid"). */
    public static int packSolidY(int y) {
        return tall() ? MapHooks.packByte(y, true) : y;
    }

    /** {@code a - b} of two heights of which either may be a byte. */
    public static int difference(int a, int b) {
        return tall() ? (byte) (a - b) : a - b;
    }

    /** The height of a byte, nearest to y. */
    public static int near(int packed, int y) {
        return tall() ? y - (byte) (y - packed) : packed;
    }

    /** A saved surface height as a real one, when the column is loaded to tell. */
    public static int surfaceAt(int packed, int x, int z) {
        World world = Minecraft.getMinecraft().world;
        if (Heights.isTall(world)) {
            int y = world.getHeight(x, z);
            if (Math.abs((byte) (y - packed)) <= 1) {
                return y;
            }
        }
        return packed;
    }

    // ---------------------------------------------------------------------------------------------
    // VoxelMap
    // ---------------------------------------------------------------------------------------------

    /** For {@code height > 0} where 0 and -1 mean "none": in a tall world every other height counts. */
    public static int seen(int height) {
        return tall() ? height == 0 || height == -1 ? 0 : 1 : height;
    }

    /** VoxelMap 1.17 draws a surface at y 255 as "solid"; in a tall world that is an ordinary height. */
    public static int solidHeight() {
        return tall() ? Integer.MIN_VALUE : 255;
    }
}
