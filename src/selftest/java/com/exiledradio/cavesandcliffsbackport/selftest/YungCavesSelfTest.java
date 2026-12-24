package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.caves.YungCaves;
import com.exiledradio.cavesandcliffsbackport.terrain.StateMap;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * YUNG's Better Caves in the 1.18 terrain ({@link YungCaves}): carves chunks of vanilla stone with layers of this
 * mod's tuff, and wants caves in both. Roughly Enough IDs and Backport Core 2 keep a primer's blocks in other places
 * than vanilla does. The log's count and hash must be the same with and without them, whatever the block ids are
 * (tools/height/manyblocks.sh, PHASES=yungcaves TYPE=cavesandcliffs, with Better Caves' jar). Skipped without it.
 */
public final class YungCavesSelfTest implements SelfTest {

    private static final int TOP = 64;

    @Override
    public String name() {
        return "yungcaves";
    }

    @Override
    public void run(Check check) {
        YungCaves.Carvers carvers = YungCaves.carvers(check.world);
        if (carvers == null) {
            check.ok(true, "Better Caves is not installed: skipped");
            return;
        }
        StateMap states = new StateMap();
        Block tuffBlock = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("cavesandcliffsbackport:tuff"));
        int stone = -1;
        int tuff = -1;
        for (int c = 0; c < BlockCodes.count(); c++) {
            if (stone < 0 && states.state(c) == Blocks.STONE.getDefaultState()) {
                stone = c;
            } else if (tuff < 0 && states.state(c).getBlock() == tuffBlock) {
                tuff = c;
            }
        }
        if (!check.ok(stone >= 0 && tuff >= 0, "the terrain has stone and tuff")) {
            return;
        }
        int[] carved = new int[2];
        int changedChunks = 0;
        long hash = 1125899906842597L;
        for (int cx = 100; cx < 106; cx++) {
            for (int cz = 100; cz < 106; cz++) {
                char[] blocks = new char[256 * Pipeline.HEIGHT];
                java.util.Arrays.fill(blocks, (char) BlockCodes.AIR);
                for (int c = 0; c < 256; c++) {
                    for (int y = Pipeline.MIN_Y; y < TOP; y++) {
                        blocks[c * Pipeline.HEIGHT + y - Pipeline.MIN_Y] = (char) ((y >> 2 & 1) == 0 ? stone : tuff);
                    }
                }
                char[] before = blocks.clone();
                if (carvers.carve(check.world, cx, cz, blocks, states)) {
                    changedChunks++;
                }
                for (int i = 0; i < blocks.length; i++) {
                    if (blocks[i] != before[i]) {
                        carved[before[i] == stone ? 0 : 1]++;
                    }
                    hash = hash * 31 + states.state(blocks[i]).toString().hashCode();
                }
            }
        }
        CavesAndCliffsBackport.LOGGER.info("MANYBLOCKS yungcaves: {} chunks of 36 changed, stone {}, tuff {}, hash {}; tuff's id is {}",
                changedChunks, carved[0], carved[1], Long.toHexString(hash), Block.getIdFromBlock(tuffBlock));
        check.ok(carved[0] > 0, "Better Caves carves stone (" + carved[0] + " blocks)");
        // The layers alternate, so about as much of each: with ids mixed up some of the tuff stayed (two thirds were carved).
        check.ok(carved[1] > carved[0] * 0.9, "Better Caves carves tuff as it does stone (" + carved[1] + " blocks)");
    }
}
