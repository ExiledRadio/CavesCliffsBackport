package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.height.HeightHooks;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import com.exiledradio.cavesandcliffsbackport.height.compat.MapHooks;

import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * What the patched map mods call ({@code height.compat.MapHooks}): every height from -64 to 319 comes back from Xaero's
 * and VoxelMap's saved forms, 0-255 is saved as those mods save it, and a chunk's sections come in height order. The
 * mods themselves run on a client only.
 */
public final class MapModsSelfTest implements SelfTest {

    private static final int X = 53000;
    private static final int Z = 53000;

    @Override
    public String name() {
        return "mapmods";
    }

    @Override
    public void run(Check check) throws Exception {
        WorldServer over = check.world;
        WorldServer nether = over.getMinecraftServer().getWorld(-1);
        encodings(check);
        savedSections(check);
        shading(check, nether);
        chunk(check, nether);
        if (Heights.isExtended(over)) {
            chunk(check, over);
            float deep = MapHooks.slope(-40, -41, over);
            check.ok(deep > 1.0F && deep < 1.1F, "a step up at y -40 shades lighter, gently: " + deep);
            check.ok(MapHooks.slope(-41, -40, over) < 1.0F, "a step down at y -40 shades darker");
            check.ok(MapHooks.slope(90, 89, over) == 90.0F / 89.0F, "slopes above y 16 shade as before");
            check.ok(MapHooks.floorY(-30.5D, over) == -31, "y -30.5 is in block -31");
            check.ok(MapHooks.bottomOr(0, over) == -64 && MapHooks.topOr(256, over) == 320, "JourneyMap 6's remembered height");
        }
    }

    private static void encodings(Check check) {
        int wrong = 0;
        int changed = 0;
        for (int y = -64; y <= 320; y++) {
            int packed = MapHooks.packHeight(y);
            if (MapHooks.unpackHeight(packed) != y || (packed & ~(0xFF << 12 | 0xF << 25)) != 0) {
                wrong++;
            }
            if (y >= 0 && y <= 255 && packed != y << 12) {
                changed++;
            }
            for (int top = y; top <= 320; top++) {
                int params = MapHooks.packTopHeight(packed, y, top);
                if (MapHooks.unpackHeight(params) != y || MapHooks.unpackTopHeight(top & 255, params) != top) {
                    wrong++;
                }
                if (y >= 0 && top <= 255 && params != packed) {
                    changed++;
                }
            }
            // One-byte heights: within one block of the height, however far (under 127) the known one is.
            int b = MapHooks.packByte(y, true);
            if (b != 255 && Math.abs((byte) (y - b)) > 1 || b == 0 && y != 0 || b == 255 && y != -1) {
                wrong++;
            }
        }
        check.ok(wrong == 0, "every height -64 to 320 comes back from its saved form (" + wrong + " do not)");
        check.ok(changed == 0, "heights 0-255 are saved as Xaero's World Map saves them (" + changed + " are not)");
    }

    private static void savedSections(Check check) {
        NBTTagCompound level = new NBTTagCompound();
        level.setTag("Sections", list(0, 1, 5));
        check.ok(MapHooks.savedSections(level, "Sections", 10).equals(list(0, 1, 5)), "an ordinary chunk's saved sections stay as they are");
        check.ok(MapHooks.savedBottom(list(0, 1, 5)) == 0 && MapHooks.savedTop(list(0, 1, 5)) == 255, "an ordinary saved chunk is 0-255");
        level.setTag(HeightHooks.SECTIONS, list(16, 17, -4, -1));
        NBTTagList all = MapHooks.savedSections(level, "Sections", 10);
        check.ok(all.equals(list(-4, -1, 0, 1, 5, 16, 17)), "a tall chunk's saved sections come from the lowest up");
        check.ok(MapHooks.savedBottom(all) == -64 && MapHooks.savedTop(all) == 287, "and say how high they go");
    }

    private static NBTTagList list(int... ys) {
        NBTTagList list = new NBTTagList();
        for (int y : ys) {
            NBTTagCompound section = new NBTTagCompound();
            section.setByte("Y", (byte) y);
            list.appendTag(section);
        }
        return list;
    }

    private static void shading(Check check, World ordinary) {
        int changed = 0;
        for (int y = 1; y < 256; y++) {
            if (MapHooks.slope(y, 5, ordinary) != y / 5.0F || MapHooks.floor(0, y - 100, ordinary) != Math.max(0, y - 100)) {
                changed++;
            }
        }
        check.ok(changed == 0 && MapHooks.bottomOr(0, ordinary) == 0 && MapHooks.topOr(256, ordinary) == 256,
                "a world of 0-255 is shaded and bounded as the mods do it");
    }

    private static void chunk(Check check, World world) {
        boolean extended = Heights.isExtended(world);
        String name = extended ? "extended" : "0-255";
        int low = Heights.minY(world) + 20;
        int high = Heights.topY(world) - 20;
        BlockPos at = new BlockPos(X, 0, Z);
        Chunk chunk = world.getChunk(at);
        world.setBlockState(at.up(low), Blocks.GOLD_BLOCK.getDefaultState(), 2);
        world.setBlockState(at.up(high), Blocks.DIAMOND_BLOCK.getDefaultState(), 2);
        ExtendedBlockStorage[] own = chunk.getBlockStorageArray();
        ExtendedBlockStorage[] up = MapHooks.sectionsUp(chunk);
        check.ok(up.length == own.length && (extended || up == own), name + ": the sections in height order");
        int wrong = 0;
        for (int i = 0; i < up.length; i++) {
            if (up[i] != null && up[i].getYLocation() != MapHooks.sectionBase(i, chunk)) {
                wrong++;
            }
        }
        for (int y : new int[] {low, high}) {
            ExtendedBlockStorage section = up[MapHooks.sectionIndex(y, chunk)];
            ExtendedBlockStorage copied = own[MapHooks.copySlot(y, own)];
            net.minecraft.block.Block want = y == low ? Blocks.GOLD_BLOCK : Blocks.DIAMOND_BLOCK;
            if (section == null || section != copied || section.get(X & 15, y & 15, Z & 15).getBlock() != want) {
                wrong++;
            }
        }
        check.ok(wrong == 0, name + ": blocks at y " + low + " and y " + high + " are found in them");
        check.ok(MapHooks.copyTop(high | 15, own) >= high, name + ": the copy reaches y " + high);
        world.setBlockToAir(at.up(low));
        world.setBlockToAir(at.up(high));
    }
}
