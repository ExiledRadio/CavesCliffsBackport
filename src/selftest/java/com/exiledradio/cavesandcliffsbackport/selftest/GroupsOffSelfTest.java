package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.amethyst.AmethystContent;
import com.exiledradio.cavesandcliffsbackport.blocks.BlocksContent;
import com.exiledradio.cavesandcliffsbackport.candle.CandleContent;
import com.exiledradio.cavesandcliffsbackport.copper.CopperContent;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.dripstone.DripstoneContent;
import com.exiledradio.cavesandcliffsbackport.lush.LushContent;
import com.exiledradio.cavesandcliffsbackport.ores.OreVeins;
import com.exiledradio.cavesandcliffsbackport.powdersnow.PowderSnowContent;
import com.exiledradio.cavesandcliffsbackport.terrain.StateMap;
import com.exiledradio.cavesandcliffsbackport.terrain.core.BlockCodes;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Pipeline;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The 1.18 generator's block mapping with each content group turned off (a tester's report: all lush content off
 * crashed creating a Caves &amp; Cliffs world in {@code StateMap}, on glow lichen). A group's blocks cannot be
 * unregistered in a running game, so {@link StateMap#hideForTest} has the mapping treat them as missing. For each group
 * (and all of them at once) the generator's own construction steps run: every block code resolved
 * ({@code resolveAll}) and the ore veins built; then real 1.18 columns are generated and every block they hold is
 * mapped. Nothing may throw, and no hidden block may come out.
 */
public final class GroupsOffSelfTest implements SelfTest {

    private static final int[][] CHUNKS = {{0, 0}, {37, -12}, {-81, 54}, {120, 120}};

    @Override
    public String name() {
        return "groupsoff";
    }

    @Override
    public void run(Check check) {
        Map<String, String[]> groups = new LinkedHashMap<String, String[]>();
        groups.put("lush", LushContent.BLOCK_NAMES);
        groups.put("amethyst", AmethystContent.BLOCK_NAMES);
        groups.put("dripstone", DripstoneContent.BLOCK_NAMES);
        groups.put("deepslate", DeepslateContent.blockNames());
        groups.put("deepslate ores", DeepslateContent.oreNames());
        groups.put("copper", CopperContent.blockNames());
        groups.put("candles", CandleContent.BLOCK_NAMES);
        groups.put("light", BlocksContent.BLOCK_NAMES);
        groups.put("powder snow", PowderSnowContent.BLOCK_NAMES);
        Set<Block> all = new HashSet<Block>();
        Map<String, Set<Block>> hidden = new LinkedHashMap<String, Set<Block>>();
        for (Map.Entry<String, String[]> g : groups.entrySet()) {
            Set<Block> blocks = ours(g.getValue());
            hidden.put(g.getKey(), blocks);
            all.addAll(blocks);
        }
        hidden.put("everything", all);
        check.ok(!hidden.get("lush").isEmpty() && !hidden.get("deepslate").isEmpty(),
                "the lush and deepslate groups are registered here, so hiding them tests something");

        long seed = check.world.getSeed();
        Pipeline pipeline = new Pipeline(seed, 0, 1024);
        Pipeline.Proto[] columns = new Pipeline.Proto[CHUNKS.length];
        try {
            for (int i = 0; i < CHUNKS.length; i++) {
                columns[i] = pipeline.finish(CHUNKS[i][0], CHUNKS[i][1]);
            }
        } finally {
            pipeline.shutdown();
        }
        OverworldNoise noise = new OverworldNoise(seed);
        try {
            for (Map.Entry<String, Set<Block>> g : hidden.entrySet()) {
                group(check, g.getKey(), g.getValue(), columns, noise);
            }
        } finally {
            StateMap.hideForTest(Collections.<Block>emptySet());
        }
        // And back: with nothing hidden, the mapping is this game's again.
        StateMap map = new StateMap();
        map.resolveAll();
        check.ok(map.state(BlockCodes.DEEPSLATE).getBlock() == DeepslateContent.deepslate || !DeepslateContent.enabled(),
                "with nothing hidden, deepslate maps to ours again");
    }

    private static void group(Check check, String name, Set<Block> hide, Pipeline.Proto[] columns, OverworldNoise noise) {
        StateMap.hideForTest(hide);
        String what = "with " + name + " off";
        StateMap map = new StateMap();
        try {
            map.resolveAll();
            OreVeins.of(noise, map.state(BlockCodes.GRANITE), map.state(BlockCodes.TUFF));
        } catch (RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.error("SELFTEST groupsoff: building the generator " + what, e);
            check.ok(false, "the generator builds " + what + " (" + e + ")");
            return;
        }
        check.ok(true, "the generator builds " + what);
        int leaked = 0;
        String first = null;
        int mapped = 0;
        for (Pipeline.Proto p : columns) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = Pipeline.MIN_Y; y < Pipeline.MIN_Y + Pipeline.HEIGHT; y++) {
                        IBlockState s;
                        try {
                            s = map.state(p.get(x, y, z));
                        } catch (RuntimeException e) {
                            CavesAndCliffsBackport.LOGGER.error("SELFTEST groupsoff: mapping a block " + what, e);
                            check.ok(false, "every generated block maps " + what + " (" + e + ")");
                            return;
                        }
                        mapped++;
                        if (s == null || hide.contains(s.getBlock())) {
                            leaked++;
                            if (first == null) {
                                first = (p.cx * 16 + x) + "," + y + "," + (p.cz * 16 + z) + ": " + s;
                            }
                        }
                    }
                }
            }
        }
        // Codes the columns' features registered after the first resolveAll, too.
        map.resolveAll();
        for (int c = 0; c < BlockCodes.count(); c++) {
            IBlockState s = map.state(c);
            if (s == null || hide.contains(s.getBlock())) {
                leaked++;
                if (first == null) {
                    first = BlockCodes.state(c) + " -> " + s;
                }
            }
        }
        check.ok(map.unresolved.isEmpty(), "every 1.18 state has a 1.12 stand-in " + what
                + (map.unresolved.isEmpty() ? "" : " " + map.unresolved));
        check.eq(0, leaked, "no turned-off block in " + mapped + " generated blocks or any code " + what
                + (first == null ? "" : " (first: " + first + ")"));
    }

    private static Set<Block> ours(String[] names) {
        Set<Block> s = new HashSet<Block>();
        for (String n : names) {
            ResourceLocation id = new ResourceLocation(CavesAndCliffsBackport.MOD_ID, n);
            if (ForgeRegistries.BLOCKS.containsKey(id)) {
                s.add(ForgeRegistries.BLOCKS.getValue(id));
            }
        }
        return s;
    }
}
