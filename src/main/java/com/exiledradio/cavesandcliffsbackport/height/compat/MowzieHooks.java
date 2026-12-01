package com.exiledradio.cavesandcliffsbackport.height.compat;

import com.exiledradio.cavesandcliffsbackport.height.Heights;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.ChunkProviderServer;

/**
 * Mowzie's Mobs 1.5.x in a world with 1.18's terrain (patch in {@code height.asm.ModCompatPatches.MowziePatch}).
 *
 * <p>The Frostmaw and the Barakoa villages (with Barako) are placed by {@code MowzieWorldGenerator.findGenHeight}: it
 * walks a column down from the config's top (y 100) to its bottom (y 50) and takes the first full block, but only if
 * that block is the biome's top block, its filler or plain stone; anything else fails the attempt. That fits 1.12's
 * terrain, where nothing has grown yet when it runs (it is called from {@code PopulateChunkEvent.Pre}). In 1.18's
 * terrain the chunk already has its trees then, so a search in a snowy taiga or a grove stopped at spruce leaves;
 * the ground of the snowy mountains is snow block, ice or stone of other kinds; and where the ground is above y 100
 * the walk started inside the mountain and placed the Frostmaw, or a whole Barakoa village, in solid rock (seed 1234,
 * 300 x 300 chunks: 5 Frostmaws, 3 of them at y 101 in rock, against 12 in a 1.12 world).
 *
 * <p>In a world with 1.18's terrain {@link #findGenHeight} finds the column's ground from the world's top instead,
 * looking past leaves, and takes the blocks 1.18's surface rules put there (snow block, ice, packed ice, coarse dirt,
 * podzol, gravel, sand, terracotta, and stone of any kind) as ground. Everywhere else it is Mowzie's own method, line
 * for line.
 *
 * <p>Mowzie's shipped ceiling, y 100, is 1.12's surface: its snowy biomes and savannas lie at y 63 to about 100. 1.18
 * lifts both: a grove or a snowy taiga beside the mountains sits at y 120 to 170, a savanna plateau at 105 to 160. With
 * the ceiling kept, those attempts failed (seed 1234, 300 x 300 chunks: 3 of the 14 Frostmaw spots, 5 of the 22
 * Barakoa village spots). In a world with 1.18's terrain the shipped ceiling is therefore the world's top; a ceiling
 * set to anything else in Mowzie's config is kept, and ground above it fails the attempt instead of burying the boss.
 * The floor (y 50) is kept as set.
 */
public final class MowzieHooks {

    /** The Frostmaw's and the Barakoa village's {@code height_max} as Mowzie's Mobs 1.5.x ships it. */
    private static final int SHIPPED_HEIGHT_MAX = 100;

    private MowzieHooks() {
    }

    /** {@code MowzieWorldGenerator.findGenHeight}: the ground's height relative to {@code pos}, or -1. */
    public static int findGenHeight(World world, BlockPos pos, int heightMax, int heightMin) {
        if (!modern(world)) {
            return legacy(world, pos, heightMax, heightMin);
        }
        if (heightMax == SHIPPED_HEIGHT_MAX) {
            heightMax = Heights.maxY(world) - 1;
        }
        Biome biome = world.getBiome(pos);
        IBlockState top = biome.topBlock;
        IBlockState filler = biome.fillerBlock;
        int x = pos.getX();
        int z = pos.getZ();
        // A few attempts per 20 x 20 chunks: the whole column is cheap, and needs no height map.
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = Heights.maxY(world) - 1; y > heightMin; y--) {
            IBlockState state = world.getBlockState(at.setPos(x, y, z));
            // 1.18's trees are already there when Mowzie's pre-populate placement runs (1.12's grow later, in the
            // decoration): its search would stop at their leaves. A trunk still fails, as any other block.
            if (!state.isFullBlock() || state.getMaterial() == Material.LEAVES) {
                continue;
            }
            if (y > heightMax) {
                return -1;
            }
            if (state != top && state != filler && !ground(state)) {
                return -1;
            }
            return y - pos.getY();
        }
        return -1;
    }

    /** Mowzie's own findGenHeight (1.5.8). */
    private static int legacy(World world, BlockPos pos, int heightMax, int heightMin) {
        IBlockState topBlock = world.getBiome(pos).topBlock;
        IBlockState fillerBlock = world.getBiome(pos).fillerBlock;
        IBlockState stone = Blocks.STONE.getDefaultState();
        for (int y = heightMax - pos.getY(); y > heightMin - pos.getY(); --y) {
            if (!world.getBlockState(pos.add(0, y, 0)).isFullBlock()) {
                continue;
            }
            IBlockState firstFullBlock = world.getBlockState(pos.add(0, y, 0));
            if (firstFullBlock != topBlock && firstFullBlock != fillerBlock && firstFullBlock != stone) {
                break;
            }
            return y;
        }
        return -1;
    }

    /** A block 1.18's surface rules lay as a column's floor, or the rock under it. */
    private static boolean ground(IBlockState state) {
        Block b = state.getBlock();
        return b == Blocks.GRASS || b == Blocks.DIRT || b == Blocks.STONE || b == Blocks.SNOW || b == Blocks.PACKED_ICE
                || b == Blocks.ICE || b == Blocks.GRAVEL || b == Blocks.SAND || b == Blocks.MYCELIUM
                || b == Blocks.HARDENED_CLAY || b == Blocks.STAINED_HARDENED_CLAY || b == Blocks.CLAY;
    }

    /** A server world whose chunks come from 1.18's terrain (not a hybrid one, whose surface is its own mod's). */
    private static boolean modern(World world) {
        if (!(world instanceof WorldServer)) {
            return false;
        }
        ChunkProviderServer provider = ((WorldServer) world).getChunkProvider();
        return provider != null && provider.chunkGenerator instanceof ModernGenerator;
    }
}
