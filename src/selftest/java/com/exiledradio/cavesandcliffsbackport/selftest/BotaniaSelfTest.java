package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.height.Heights;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.lang.reflect.Field;
import java.util.Set;
import java.util.TreeSet;

/**
 * Botania r1.10-364.4 in a Caves &amp; Cliffs world (tools/height/selftest.sh botania, Botania and Baubles in
 * eclipse/mods): mystical flowers and glimmering mushrooms generate; the Orechid turns deepslate into deepslate ores and
 * stone into stone ores; a flower below y 0 keeps its pool after a reload; the Eye of the Flügel teleports below y 0;
 * glimmering mushrooms stay at y -30 and y 280. Everything about Botania goes through reflection.
 */
public final class BotaniaSelfTest implements SelfTest, SelfTest.ByNameOnly {

    @Override
    public String name() {
        return "botania";
    }

    @Override
    public void run(Check check) throws Exception {
        if (!check.ok(Loader.isModLoaded("botania"), "Botania is not installed (eclipse/mods)")) {
            return;
        }
        WorldServer world = check.world;
        boolean extended = Heights.isExtended(world);
        check.ok(extended, "the overworld has no extended height (run tools/height/selftest.sh botania)");
        generation(check, world);
        orechid(check, world);
        if (extended) {
            binding(check, world);
            flugelEye(check, world);
            mushrooms(check, world);
        }
    }

    private static Block block(String id) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
    }

    /** New chunks far from spawn: mystical flowers on the surface, glimmering mushrooms anywhere. */
    private static void generation(Check check, WorldServer world) {
        Block flower = block("botania:flower");
        Block mushroom = block("botania:mushroom");
        int cx0 = 3000;
        int cz0 = 3000;
        int size = 14;
        for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
                world.getChunkProvider().provideChunk(cx0 + dx, cz0 + dz);
            }
        }
        int flowers = 0;
        int mushrooms = 0;
        int lowest = Integer.MAX_VALUE;
        int populated = 0;
        int minY = Heights.minY(world);
        int maxY = Heights.maxY(world);
        for (int dx = 1; dx < size - 1; dx++) {
            for (int dz = 1; dz < size - 1; dz++) {
                Chunk c = world.getChunk(cx0 + dx, cz0 + dz);
                if (c.isTerrainPopulated()) {
                    populated++;
                }
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = minY; y < maxY; y++) {
                            Block b = c.getBlockState(x, y, z).getBlock();
                            if (b == flower) {
                                flowers++;
                            } else if (b == mushroom) {
                                mushrooms++;
                                lowest = Math.min(lowest, y);
                            }
                        }
                    }
                }
            }
        }
        CavesAndCliffsBackport.LOGGER.info("SELFTEST botania: {} populated chunks, {} mystical flowers, {} glimmering"
                + " mushrooms (lowest y {}).", populated, flowers, mushrooms, lowest);
        check.ok(populated > 100, "only " + populated + " of 144 chunks populated");
        check.ok(flowers > 0, "no mystical flowers in " + populated + " new chunks");
        check.ok(mushrooms > 0, "no glimmering mushrooms in " + populated + " new chunks");
    }

    private static TileEntity specialFlower(WorldServer world, BlockPos pos, String subTile) throws Exception {
        world.setBlockState(pos, block("botania:specialflower").getDefaultState(), 2 | 16);
        TileEntity te = world.getTileEntity(pos);
        te.getClass().getMethod("setSubTile", String.class).invoke(te, subTile);
        return te;
    }

    private static Object subTile(TileEntity te) throws Exception {
        return te.getClass().getMethod("getSubTile").invoke(te);
    }

    /**
     * An Orechid over a floor of deepslate (west half) and stone (east half), three layers deep, ticked with mana
     * enough for every conversion: deepslate becomes deepslate ores only, stone becomes stone ores only.
     */
    private static void orechid(Check check, WorldServer world) throws Exception {
        BlockPos c = check.area();
        IBlockState deepslate = DeepslateContent.hostState();
        if (!check.ok(deepslate != null, "no deepslate block")) {
            return;
        }
        BlockPos flowerPos = c.add(10, 100 - c.getY(), 10);
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int y = 97; y <= 99; y++) {
                    BlockPos p = new BlockPos(flowerPos.getX() + dx, y, flowerPos.getZ() + dz);
                    world.setBlockState(p, dx < 0 ? deepslate : Blocks.STONE.getDefaultState(), 2 | 16);
                }
            }
        }
        TileEntity te = specialFlower(world, flowerPos, "orechid");
        Object sub = subTile(te);
        check.eq("vazkii.botania.common.block.subtile.functional.SubTileOrechid", sub.getClass().getName(), "subtile");
        Field mana = field(sub.getClass(), "mana");
        for (int t = 0; t < 100 * 80; t++) {
            mana.setInt(sub, 100000);
            ((ITickable) te).update();
        }
        int deepOres = 0;
        int stoneOres = 0;
        int wrongInDeep = 0;
        int wrongInStone = 0;
        Set<String> deepKinds = new TreeSet<String>();
        Set<String> stoneKinds = new TreeSet<String>();
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int y = 97; y <= 99; y++) {
                    BlockPos p = new BlockPos(flowerPos.getX() + dx, y, flowerPos.getZ() + dz);
                    IBlockState s = world.getBlockState(p);
                    if (s.getBlock() == deepslate.getBlock() || s.getBlock() == Blocks.STONE) {
                        continue;
                    }
                    String id = String.valueOf(s.getBlock().getRegistryName());
                    boolean deepOre = id.contains("deepslate_") && id.endsWith("_ore");
                    if (dx < 0) {
                        deepOres++;
                        deepKinds.add(id);
                        if (!deepOre) {
                            wrongInDeep++;
                        }
                    } else {
                        stoneOres++;
                        stoneKinds.add(id + "@" + s.getBlock().getMetaFromState(s));
                        if (deepOre) {
                            wrongInStone++;
                        }
                    }
                }
            }
        }
        CavesAndCliffsBackport.LOGGER.info("SELFTEST botania: Orechid made {} ores in deepslate {} and {} in stone {}.",
                deepOres, deepKinds, stoneOres, stoneKinds);
        check.ok(deepOres > 0, "the Orechid converted no deepslate");
        check.ok(stoneOres > 0, "the Orechid converted no stone");
        check.eq(0, wrongInDeep, "non-deepslate ores the Orechid put in deepslate " + deepKinds);
        check.eq(0, wrongInStone, "deepslate ores the Orechid put in stone " + stoneKinds);
        check.ok(deepKinds.size() >= 3, "only " + deepKinds.size() + " kinds of deepslate ore: " + deepKinds);
    }

    /** A flower at y -30 bound to a pool at y -30 keeps the binding when its data is read back (a reload). */
    private static void binding(Check check, WorldServer world) throws Exception {
        BlockPos c = check.area();
        BlockPos flowerPos = new BlockPos(c.getX() + 10, -30, c.getZ() + 10);
        BlockPos poolPos = flowerPos.add(4, 0, 0);
        BlockPos nearer = flowerPos.add(-1, 0, 0);
        check.fill(flowerPos.add(-6, -1, -6), flowerPos.add(6, 3, 6), Blocks.AIR.getDefaultState());
        check.fill(flowerPos.add(-6, -1, -6), flowerPos.add(6, -1, 6), Blocks.STONE.getDefaultState());
        world.setBlockState(poolPos, block("botania:pool").getDefaultState(), 2 | 16);
        world.setBlockState(nearer, block("botania:pool").getDefaultState(), 2 | 16);
        TileEntity te = specialFlower(world, flowerPos, "orechid");
        Object sub = subTile(te);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("mana", 0);
        tag.setInteger("poolX", poolPos.getX());
        tag.setInteger("poolY", poolPos.getY());
        tag.setInteger("poolZ", poolPos.getZ());
        sub.getClass().getMethod("readFromPacketNBT", NBTTagCompound.class).invoke(sub, tag);
        Field cached = field(sub.getClass(), "cachedPoolCoordinates");
        check.eq(poolPos, cached.get(sub), "a flower's saved pool at y -30 after a reload");
        sub.getClass().getMethod("linkPool").invoke(sub);
        Object linked = field(sub.getClass(), "linkedPool").get(sub);
        check.eq(poolPos, linked == null ? null : ((TileEntity) linked).getPos(),
                "the pool a flower at y -30 links to after a reload (the nearer one is 1 block away)");
    }

    /** The Eye of the Flügel bound to y -30 teleports a player there. */
    private static void flugelEye(Check check, WorldServer world) throws Exception {
        BlockPos c = check.area();
        BlockPos target = new BlockPos(c.getX() + 20, -30, c.getZ() + 20);
        check.fill(target.add(-1, -1, -1), target.add(1, 2, 1), Blocks.AIR.getDefaultState());
        Item eye = ForgeRegistries.ITEMS.getValue(new ResourceLocation("botania:flugeleye"));
        if (!check.ok(eye != null, "no botania:flugeleye")) {
            return;
        }
        ItemStack stack = new ItemStack(eye);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("x", target.getX());
        tag.setInteger("y", target.getY());
        tag.setInteger("z", target.getZ());
        tag.setInteger("dim", world.provider.getDimension());
        stack.setTagCompound(tag);
        EntityPlayerMP player = Players.real(world, "flugel");
        // The eye pays 10 mana a block from the player's mana items (creative gives none): a full mana tablet.
        ItemStack tablet = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("botania:manatablet")));
        NBTTagCompound mana = new NBTTagCompound();
        mana.setInteger("mana", 500000);
        tablet.setTagCompound(mana);
        player.inventory.addItemStackToInventory(tablet);
        player.setPosition(c.getX() + 0.5, 100, c.getZ() + 0.5);
        eye.onItemUseFinish(stack, world, player);
        check.ok(Math.abs(player.posY - (target.getY() + 1.6)) < 0.01 && Math.abs(player.posX - (target.getX() + 0.5)) < 0.01,
                "the Eye of the Flügel bound to y -30 left the player at " + player.posX + ", " + player.posY + ", "
                        + player.posZ);
    }

    /** Glimmering mushrooms on mycelium stay at y -30 and y 280. */
    private static void mushrooms(Check check, WorldServer world) {
        Block mushroom = block("botania:mushroom");
        BlockPos c = check.area();
        for (int y : new int[] {-30, 280}) {
            BlockPos p = new BlockPos(c.getX() + 5, y, c.getZ() + 5);
            check.fill(p.add(-1, -1, -1), p.add(1, 2, 1), Blocks.AIR.getDefaultState());
            world.setBlockState(p.down(), Blocks.MYCELIUM.getDefaultState(), 2 | 16);
            IBlockState s = mushroom.getDefaultState();
            world.setBlockState(p, s, 2 | 16);
            check.ok(((BlockBush) mushroom).canBlockStay(world, p, s), "a glimmering mushroom cannot stay at y " + y);
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> t = type; t != null; t = t.getSuperclass()) {
            try {
                Field f = t.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }
}
