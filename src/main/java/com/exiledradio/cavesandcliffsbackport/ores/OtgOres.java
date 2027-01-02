package com.exiledradio.cavesandcliffsbackport.ores;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Random;

/**
 * Other mods' ores that Open Terrain Generator places itself, from a preset's biome files ({@code Ore(nuclearcraft:ore:2,
 * ...)}; RLCraft Dregora places its lead, silver, sapphires and gems this way). They are no {@code IWorldGenerator}, so
 * {@link OreHeights} never saw them and they stayed at y 0 to 63 of a world from y -64. The patch on OTG's {@code
 * OreGen.spawn} ({@code height.asm.ModCompatPatches.OtgOrePatch}) gives them the same rules: an ore set at y 0 to 63 is
 * set at {@code 2y - 64}, in its deepslate form where it replaces deepslate or tuff, and every vein is made a second time
 * with a random of its own, since the band is twice as tall. OTG's own random is not touched, so the rest of the
 * preset's world stays the same.
 *
 * <p>Not moved: vanilla's ores (1.18's own are below y 0 already), blocks that are no ore, and ores a preset puts into
 * something else than stone (Defiled Lands' ores in defiled stone), which is not found below y 0.
 */
public final class OtgOres {

    /** Vanilla's ores and Caves & Cliffs' copper: 1.18's own are below y 0 already. */
    private static final java.util.List<String> STAY = java.util.Arrays.asList("minecraft", CavesAndCliffsBackport.MOD_ID);

    private static final long SALT = 0x5DEECE66DL * 0x9E3779B97F4A7C15L;
    /** This thread is in a vein's second run. */
    private static final ThreadLocal<Boolean> SECOND = new ThreadLocal<Boolean>();

    /** This thread's vein: the ore, OTG's world and {@link #decide}'s answer, until the vein is done. */
    private static final ThreadLocal<Object[]> VEIN = new ThreadLocal<Object[]>();

    private static volatile boolean looked;
    private static Method getMaterial, setBlock, getWorld, internalBlock, contains, spawn;
    private static Field material, sourceBlocks;
    /** OTG's material for plain stone. */
    private static Object stone;

    /** For the self-test and the census. */
    public static long moved;

    private OtgOres() {
    }

    /** Finds OTG's members. Before anything else here: the first ore of a game may be one that does not move. */
    private static void look(ClassLoader loader) {
        if (!looked) {
            find(loader);
        }
    }

    private static synchronized void find(ClassLoader loader) {
        if (looked) {
            return;
        }
        try {
            Class<?> localWorld = Class.forName("com.pg85.otg.common.LocalWorld", false, loader);
            Class<?> localMaterial = Class.forName("com.pg85.otg.common.LocalMaterialData", false, loader);
            Class<?> forgeMaterial = Class.forName("com.pg85.otg.forge.materials.ForgeMaterialData", true, loader);
            Class<?> chunk = Class.forName("com.pg85.otg.util.ChunkCoordinate", false, loader);
            Class<?> tag = Class.forName("com.pg85.otg.util.bo3.NamedBinaryTag", false, loader);
            Class<?> set = Class.forName("com.pg85.otg.util.materials.MaterialSet", false, loader);
            Class<?> ore = Class.forName("com.pg85.otg.generator.resource.OreGen", false, loader);
            getMaterial = localWorld.getMethod("getMaterial", int.class, int.class, int.class, chunk);
            setBlock = localWorld.getMethod("setBlock", int.class, int.class, int.class, localMaterial, tag, chunk, boolean.class);
            getWorld = Class.forName("com.pg85.otg.forge.world.ForgeWorld", false, loader).getMethod("getWorld");
            internalBlock = forgeMaterial.getMethod("internalBlock");
            contains = set.getMethod("contains", localMaterial);
            spawn = ore.getMethod("spawn", localWorld, Random.class, boolean.class, int.class, int.class, chunk);
            material = ore.getSuperclass().getDeclaredField("material");
            material.setAccessible(true);
            sourceBlocks = ore.getDeclaredField("sourceBlocks");
            sourceBlocks.setAccessible(true);
            stone = forgeMaterial.getMethod("ofMinecraftBlockState", IBlockState.class).invoke(null, Blocks.STONE.getDefaultState());
        } catch (ReflectiveOperationException | LinkageError e) {
            stone = null;
            CavesAndCliffsBackport.LOGGER.error("OTG's ores of other mods stay at y 0 and up: OTG's classes are not as expected", e);
        }
        looked = true;
    }

    /** The world, when this ore of OTG's moves in it, else null. */
    private static World moves(Object ore, Object otgWorld) throws ReflectiveOperationException {
        Object[] known = VEIN.get();
        if (known != null && known[0] == ore && known[1] == otgWorld) {
            return (World) known[2];
        }
        World world = decide(ore, otgWorld);
        VEIN.set(new Object[] {ore, otgWorld, world});
        return world;
    }

    private static World decide(Object ore, Object otgWorld) throws ReflectiveOperationException {
        if (stone == null || !getWorld.getDeclaringClass().isInstance(otgWorld)) {
            return null;
        }
        Object made = material.get(ore);
        if (made == null || !internalBlock.getDeclaringClass().isInstance(made)) {
            return null;
        }
        IBlockState state = (IBlockState) internalBlock.invoke(made);
        if (state == null || state.getBlock().getRegistryName() == null || STAY.contains(state.getBlock().getRegistryName().getNamespace())
                || !ModdedOres.isOre(state) || !(Boolean) contains.invoke(sourceBlocks.get(ore), stone)) {
            return null;
        }
        World world = (World) getWorld.invoke(otgWorld);
        return world != null && OreHeights.applies(world, null) ? world : null;
    }

    private static RuntimeException thrown(ReflectiveOperationException e) {
        Throwable cause = e.getCause();
        if (cause instanceof RuntimeException) {
            return (RuntimeException) cause;
        }
        if (cause instanceof Error) {
            throw (Error) cause;
        }
        return new IllegalStateException(e);
    }

    /** In place of {@code world.getMaterial(x, y, z, chunk)}: what the ore would replace, at the height it goes to. */
    public static Object material(Object otgWorld, int x, int y, int z, Object chunk, Object ore) {
        try {
            look(ore.getClass().getClassLoader());
            World world = y >= 0 && y < OreHeights.SEAM ? moves(ore, otgWorld) : null;
            if (world == null) {
                return getMaterial.invoke(otgWorld, x, y, z, chunk);
            }
            BlockPos to = new BlockPos(x, OreHeights.targetY(y), z);
            if (to.getY() >= 0) {
                return getMaterial.invoke(otgWorld, x, to.getY(), z, chunk);
            }
            // Below 0 OTG answers null; a deep stone counts as the stone the preset asks for.
            return OreHeights.deepStone(world.getBlockState(to)) ? stone : null;
        } catch (ReflectiveOperationException e) {
            throw thrown(e);
        }
    }

    /** In place of {@code world.setBlock(x, y, z, material, tag, chunk, replace)}, after {@link #material} agreed. */
    public static void set(Object otgWorld, int x, int y, int z, Object made, Object tag, Object chunk, boolean replace, Object ore) {
        try {
            look(ore.getClass().getClassLoader());
            World world = y >= 0 && y < OreHeights.SEAM ? moves(ore, otgWorld) : null;
            if (world == null) {
                setBlock.invoke(otgWorld, x, y, z, made, tag, chunk, replace);
                return;
            }
            BlockPos to = new BlockPos(x, OreHeights.targetY(y), z);
            IBlockState state = (IBlockState) internalBlock.invoke(made);
            // OTG's own flags: to the clients, no block updates.
            world.setBlockState(to, OreHeights.placed(state, world.getBlockState(to)), 18);
            moved++;
        } catch (ReflectiveOperationException e) {
            throw thrown(e);
        }
    }

    /** At the end of {@code OreGen.spawn}: the vein's second run. */
    public static void again(Object ore, Object otgWorld, boolean village, int x, int z, Object chunk) {
        if (SECOND.get() != null) {
            return;
        }
        try {
            look(ore.getClass().getClassLoader());
            World world = moves(ore, otgWorld);
            if (world == null) {
                return;
            }
            SECOND.set(Boolean.TRUE);
            try {
                // The preset's line for this ore: OTG's own hashCode can differ from one start of the game to the next.
                long seed = world.getSeed() ^ (x * 341873128712L + z * 132897987541L) ^ (long) ore.toString().hashCode() * SALT;
                spawn.invoke(ore, otgWorld, new Random(seed), village, x, z, chunk);
            } finally {
                SECOND.remove();
            }
        } catch (ReflectiveOperationException e) {
            throw thrown(e);
        } finally {
            VEIN.remove();
        }
    }
}
