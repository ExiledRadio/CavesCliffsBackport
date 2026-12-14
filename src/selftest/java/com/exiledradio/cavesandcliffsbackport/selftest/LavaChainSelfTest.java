package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.changes.LavaChain;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** A lava lake under water hardens whole when one block beside it changes, however large it is ({@code LavaChain}). */
public final class LavaChainSelfTest implements SelfTest {

    @Override
    public String name() {
        return "lavachain";
    }

    @Override
    public void run(Check c) {
        int saved = LavaChain.limit;
        try {
            // The same small lake, with 1.12.2's one call and with a limit of 3: the same blocks and the same events.
            LavaChain.limit = Integer.MAX_VALUE;
            BlockPos a = lake(c, 12);
            int eventsA = change(c, a, 12);
            LavaChain.limit = 3;
            BlockPos b = lake(c, 12);
            int eventsB = change(c, b, 12);
            int differ = 0;
            for (BlockPos p : BlockPos.getAllInBox(BlockPos.ORIGIN, new BlockPos(13, 3, 13))) {
                if (c.world.getBlockState(a.add(p)) != c.world.getBlockState(b.add(p))) {
                    differ++;
                }
            }
            c.eq(0, differ, "a small lake ends the same with and without the limit");
            c.eq(eventsA, eventsB, "with as many fluid events");
            c.ok(eventsA >= 140, "one for each block: " + eventsA);

            // A lake of 1,936 blocks: overflows without the limit (the stack's size decides, so only noted).
            LavaChain.limit = Integer.MAX_VALUE;
            BlockPos big = lake(c, 44);
            String without = "no error";
            try {
                change(c, big, 44);
            } catch (Throwable t) {
                Throwable cause = t;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                without = cause.getClass().getSimpleName();
            }
            CavesAndCliffsBackport.LOGGER.info("SELFTEST lavachain: a lake of 44 by 44 without the limit: {}", without);
            LavaChain.limit = saved;
            big = lake(c, 44);
            int events = change(c, big, 44);
            int lava = 0, hard = 0, water = 0;
            for (BlockPos p : BlockPos.getAllInBox(big.add(1, 1, 1), big.add(44, 2, 44))) {
                Block block = c.world.getBlockState(p).getBlock();
                if (p.getY() == big.getY() + 2) {
                    water += block == Blocks.WATER || block == Blocks.FLOWING_WATER ? 1 : 0;
                } else if (block == Blocks.LAVA || block == Blocks.FLOWING_LAVA) {
                    lava++;
                } else if (block == Blocks.OBSIDIAN || block == Blocks.COBBLESTONE) {
                    hard++;
                }
            }
            c.eq(0, lava, "a lake of 44 by 44 hardens whole");
            c.eq(44 * 44 - 1, hard, "every block but the changed one");
            c.eq(44 * 44, water, "under its water");
            c.eq(44 * 44 - 1, events, "one fluid event each");
        } finally {
            LavaChain.limit = saved;
        }
    }

    /** A stone basin with a layer of lava (every seventh block flowing lava of level 3) under a layer of still water. */
    private static BlockPos lake(Check c, int size) {
        BlockPos o = c.area().add(size > 30 ? -7 : 0, 0, size > 30 ? -7 : 0);
        IBlockState stone = Blocks.STONE.getDefaultState();
        for (int y = 0; y <= 2; y++) {
            for (int x = 0; x <= size + 1; x++) {
                for (int z = 0; z <= size + 1; z++) {
                    boolean wall = y == 0 || x == 0 || z == 0 || x == size + 1 || z == size + 1;
                    IBlockState in = y == 2 ? Blocks.WATER.getDefaultState() : (x * 5 + z) % 7 == 0 && size < 30
                            ? Blocks.FLOWING_LAVA.getDefaultState().withProperty(BlockLiquid.LEVEL, 3) : Blocks.LAVA.getDefaultState();
                    c.world.setBlockState(o.add(x, y, z), wall ? stone : in, 2 | 16);
                }
            }
        }
        return o;
    }

    /** Puts a stone in the middle of the lava. @return the fluid events */
    private static int change(Check c, BlockPos o, int size) {
        Count count = new Count();
        MinecraftForge.EVENT_BUS.register(count);
        try {
            c.world.setBlockState(o.add(size / 2, 1, size / 2), Blocks.STONE.getDefaultState(), 3);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(count);
        }
        return count.n;
    }

    public static final class Count {
        int n;

        @SubscribeEvent
        public void place(BlockEvent.FluidPlaceBlockEvent event) {
            this.n++;
        }
    }
}
