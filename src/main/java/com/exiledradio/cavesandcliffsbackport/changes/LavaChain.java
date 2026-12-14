package com.exiledradio.cavesandcliffsbackport.changes;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDynamicLiquid;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayDeque;

/**
 * Lava under water, hardening without overflowing the stack.
 *
 * <p>Lava that touches water turns to obsidian or cobblestone when a neighbor changes ({@code BlockLiquid.checkForMixing}),
 * and the new block updates its neighbors, inside the same call. A lava lake under water, which 1.18's caves make,
 * turns in one chain as deep as the lake is large: from some hundred blocks on, a StackOverflowError that stops the
 * server. {@code height.asm.ChangesTransformer} puts {@link #step} at the head of {@code checkForMixing}: past
 * {@link #DEPTH} blocks the next ones wait, and the first call of the chain works them off before it returns. The same
 * blocks turn in the same tick, with the same events and sounds.
 */
public final class LavaChain {

    /** Blocks one call may go down before the next ones wait (about ten stack frames each). */
    public static final int DEPTH = 32;

    /** {@link #DEPTH}; the self-test changes it. */
    public static int limit = DEPTH;

    private static final ThreadLocal<LavaChain> CHAIN = ThreadLocal.withInitial(LavaChain::new);

    private final ArrayDeque<BlockPos> waiting = new ArrayDeque<BlockPos>();
    private int depth;
    /** Set for the one call of checkForMixing that is to run vanilla's body. */
    private boolean body;

    private LavaChain() {
    }

    /** @return -1 to run {@code checkForMixing}'s own body, else its answer: 0 for false, 1 for true */
    public static int step(BlockLiquid liquid, World world, BlockPos pos, IBlockState state) {
        if (world.isRemote || state.getMaterial() != Material.LAVA) {
            return -1;
        }
        LavaChain c = CHAIN.get();
        if (c.body) {
            c.body = false;
            return -1;
        }
        if (c.depth >= limit) {
            c.waiting.add(pos.toImmutable());
            return 1;
        }
        c.depth++;
        try {
            c.body = true;
            boolean mixed = liquid.checkForMixing(world, pos, state);
            c.body = false;
            if (c.depth == 1) {
                c.workOff(world);
            }
            return mixed ? 1 : 0;
        } finally {
            c.body = false;
            if (--c.depth == 0) {
                c.waiting.clear();
            }
        }
    }

    private void workOff(World world) {
        for (BlockPos pos = this.waiting.poll(); pos != null; pos = this.waiting.poll()) {
            IBlockState state = world.getBlockState(pos);
            Block block = state.getBlock();
            if (!(block instanceof BlockLiquid) || state.getMaterial() != Material.LAVA) {
                continue;
            }
            world.neighborChanged(pos, block, pos);
            // Flowing lava asks from onBlockAdded too, which schedules its tick when nothing mixes.
            if (block instanceof BlockDynamicLiquid && world.getBlockState(pos).getBlock() == block) {
                world.scheduleUpdate(pos, block, block.tickRate(world));
            }
        }
    }
}
