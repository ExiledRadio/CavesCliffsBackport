package com.exiledradio.cavesandcliffsbackport.height.compat;

import com.exiledradio.cavesandcliffsbackport.height.HeightHooks;
import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * What the patched map mods call ({@code height.asm.XaeroPatches}, {@code JourneyMapPatches}, {@code VoxelMapPatches},
 * {@code MapWriterPatches}).
 * In a world of y 0-255 every method answers what the mod's own code computed there. No client class is named here
 * (the client's world is {@code height.client.MapClientHooks}'s), so the encodings can be checked on a server.
 */
public final class MapHooks {

    private MapHooks() {
    }

    // ---------------------------------------------------------------------------------------------
    // Chunks by height
    // ---------------------------------------------------------------------------------------------

    /** A chunk's sections from the lowest up: the array itself in an ordinary world, a copy in height order in a tall one. */
    public static ExtendedBlockStorage[] sectionsUp(Chunk chunk) {
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        if (sections.length != HeightLayout.EXTENDED_SECTIONS) {
            return sections;
        }
        ExtendedBlockStorage[] up = new ExtendedBlockStorage[sections.length];
        for (int i = 0; i < up.length; i++) {
            up[i] = sections[HeightLayout.byHeight(i, sections.length)];
        }
        return up;
    }

    /** The index in {@link #sectionsUp} of the section holding block y ({@code y >> 4}). */
    public static int sectionIndex(int y, Chunk chunk) {
        return (y >> 4) - lowestSection(chunk);
    }

    /** The lowest block y of the section at an index of {@link #sectionsUp} ({@code i << 4}). */
    public static int sectionBase(int index, Chunk chunk) {
        return (index + lowestSection(chunk)) << 4;
    }

    private static int lowestSection(Chunk chunk) {
        return chunk.getBlockStorageArray().length == HeightLayout.EXTENDED_SECTIONS ? HeightLayout.EXTENDED_MIN_Y >> 4 : 0;
    }

    /** {@code (int) y}: below 0 in a tall world it must round down, not toward 0. */
    public static int floorY(double y, World world) {
        return Heights.isTall(world) ? MathHelper.floor(y) : (int) y;
    }

    // ---------------------------------------------------------------------------------------------
    // Saved chunks
    // ---------------------------------------------------------------------------------------------

    /**
     * A saved chunk's sections from the lowest up: its {@code Sections}, with those below y 0 in front and those above
     * y 255 behind when the save has any.
     */
    public static NBTTagList savedSections(NBTTagCompound level, String key, int type) {
        NBTTagList sections = level.getTagList(key, type);
        if (!level.hasKey(HeightHooks.SECTIONS, 9)) {
            return sections;
        }
        NBTTagList extra = level.getTagList(HeightHooks.SECTIONS, 10);
        NBTTagCompound[] byHeight = new NBTTagCompound[HeightLayout.EXTENDED_SECTIONS];
        place(byHeight, sections);
        place(byHeight, extra);
        NBTTagList all = new NBTTagList();
        for (NBTTagCompound section : byHeight) {
            if (section != null) {
                all.appendTag(section);
            }
        }
        return all;
    }

    private static void place(NBTTagCompound[] byHeight, NBTTagList sections) {
        for (int i = 0; i < sections.tagCount(); i++) {
            NBTTagCompound section = sections.getCompoundTagAt(i);
            int at = section.getByte("Y") - (HeightLayout.EXTENDED_MIN_Y >> 4);
            if (at >= 0 && at < byHeight.length) {
                byHeight[at] = section;
            }
        }
    }

    /** The lowest block y of {@link #savedSections}' list, or 0 when nothing in it is below 0. */
    public static int savedBottom(NBTTagList sections) {
        return sections.tagCount() == 0 ? 0 : Math.min(0, sections.getCompoundTagAt(0).getByte("Y") * 16);
    }

    /** The highest block y of {@link #savedSections}' list, or 255 when nothing in it is above that. */
    public static int savedTop(NBTTagList sections) {
        return sections.tagCount() == 0 ? 255
                : Math.max(255, sections.getCompoundTagAt(sections.tagCount() - 1).getByte("Y") * 16 + 15);
    }

    // ---------------------------------------------------------------------------------------------
    // Xaero's World Map: a map block's stored height
    // ---------------------------------------------------------------------------------------------

    /**
     * A block's height in its saved parameters. Xaero keeps the low 8 bits at bits 12-19; the next 4 (the height is a
     * signed 12-bit number) go to bits 25-28, which Xaero leaves 0 and ignores, so y 0-255 saves exactly as before.
     */
    public static int packHeight(int height) {
        return (height & 0xFF) << 12 | (height >> 8 & 0xF) << 25;
    }

    /** {@link #packHeight} undone. */
    public static int unpackHeight(int parameters) {
        return signed12(parameters >> 12 & 0xFF | (parameters >> 25 & 0xF) << 8);
    }

    /**
     * The top height's own high bits: Xaero writes its low 8 bits as a byte after the parameters. Bits 29-30 say how
     * many times 256 its high part is above the height's (0, 1 or, for a top at 256-319 over a bottom below 0, 2).
     */
    public static int packTopHeight(int parameters, int height, int topHeight) {
        return parameters | ((topHeight >> 8) - (height >> 8) & 3) << 29;
    }

    /** The top height from the byte read and the parameters. */
    public static int unpackTopHeight(int low, int parameters) {
        return ((unpackHeight(parameters) >> 8) + (parameters >> 29 & 3) << 8) + (low & 0xFF);
    }

    private static int signed12(int value) {
        return value << 20 >> 20;
    }

    /**
     * A height in the map texture's 9-bit store, where 0 is "nothing here" and Xaero keeps y 0-255 as 256 and up. The
     * values it never uses, 1 to 255, hold y 256-383 (1-128) and y -127 to -1 (129-255).
     */
    public static int encodeHeight(int height) {
        if (height >= 0 && height <= 255) {
            return 256 | height;
        }
        return height > 0 ? Math.min(height, 383) - 255 : 256 + Math.max(height, -127);
    }

    /** {@link #encodeHeight} undone, given as {@link #known}. */
    public static int decodeHeight(int value) {
        return value >= 256 ? value & 255 : value <= 128 ? value + 255 : known(value - 256);
    }

    /**
     * Xaero's "no height" is -1 all over the map, so a block at y -1 answers 0 wherever that is asked: only its slope
     * shading and the height shown under the pointer are off by the one block.
     */
    public static int known(int height) {
        return height == -1 ? 0 : height;
    }

    // ---------------------------------------------------------------------------------------------
    // Xaero's Minimap
    // ---------------------------------------------------------------------------------------------

    /**
     * Where the cave view starts. -1 is the minimap's "not in a cave", so a start of exactly that is one lower.
     */
    public static int caveStart(int start) {
        return start == -1 ? -2 : start;
    }

    /**
     * The height in a pixel's comparison code ({@code (long) y << 21}): the low 8 bits where the minimap has them, the
     * next two in bits 18-19, which it leaves 0 (a negative number would cover the block state above).
     */
    public static long codeHeight(long y) {
        return (y & 0xFF) << 21 | (y >> 8 & 3) << 18;
    }

    // ---------------------------------------------------------------------------------------------
    // JourneyMap 5
    // ---------------------------------------------------------------------------------------------

    /** {@code Math.max(0, y)} for a block y: not below the world's bottom. */
    public static int floor(int zero, int y, World world) {
        return Math.max(zero + Heights.minY(world), y);
    }

    /**
     * {@code y / neighbor}, which shades a slope: the nearer to y 0 the stronger. Below y 16 of a tall world both
     * heights move up together so that neither is under 16, which shades a deep slope as one just above y 16.
     */
    public static float slope(float y, float neighbor, World world) {
        if (Heights.isTall(world)) {
            float up = Math.max(0.0F, 16.0F - Math.min(y, neighbor));
            return (y + up) / (neighbor + up);
        }
        return y / neighbor;
    }

    // ---------------------------------------------------------------------------------------------
    // JourneyMap 6: it finds the world's bottom itself but keeps it from before the client knew the world's height
    // ---------------------------------------------------------------------------------------------

    public static int bottomOr(int probed, World world) {
        return Heights.isTall(world) ? Heights.minY(world) : probed;
    }

    public static int topOr(int probed, World world) {
        return Heights.isTall(world) ? Heights.maxY(world) : probed;
    }

    // ---------------------------------------------------------------------------------------------
    // One-byte heights, and MapWriter's copy of a chunk (an array of sections: 16, or 24 with those above y 255 and
    // below y 0 in the world's own slots)
    // ---------------------------------------------------------------------------------------------

    /** {@code y & 255} with the bytes that have a meaning of their own moved one over: 0, and 255 when asked. */
    public static int packByte(int y, boolean solid) {
        int packed = y & 255;
        if (packed == 0 && y != 0) {
            return 1;
        }
        // -1 stays 255: it is how "solid" is stored.
        return solid && packed == 255 && y != -1 ? 254 : packed;
    }

    /** The slot of a section by its number, -4 to 19. */
    public static int copySlot(int sectionY) {
        return HeightLayout.sectionSlot(sectionY);
    }

    /** {@code y >> 4 & 15}: the slot of the section holding block y. */
    public static int copySlot(int y, ExtendedBlockStorage[] sections) {
        if (sections.length != HeightLayout.EXTENDED_SECTIONS) {
            return y >> 4 & 15;
        }
        return HeightLayout.sectionSlot(MathHelper.clamp(y >> 4, HeightLayout.EXTENDED_MIN_Y >> 4, (HeightLayout.EXTENDED_MAX_Y >> 4) - 1));
    }

    /** The highest block y of the copy, from the one MapWriter found in slots 0-15. */
    public static int copyTop(int top, ExtendedBlockStorage[] sections) {
        for (int i = 16; i < sections.length; i++) {
            if (sections[i] != null) {
                top = Math.max(top, sections[i].getYLocation() + 15);
            }
        }
        return top;
    }
}
