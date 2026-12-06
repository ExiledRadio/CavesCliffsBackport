package com.exiledradio.cavesandcliffsbackport.common;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateLayer;
import com.exiledradio.cavesandcliffsbackport.height.Heights;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.GameRegistry;

/**
 * YUNG's Law 1.0.4 (modid {@code yungslaw}) in our worlds. Its own pass works from y 0 to its Max Altitude and knows
 * only the ores in its whitelist, so in a Caves &amp; Cliffs world everything below y 0 could be strip mined, and in
 * Ore Deletion Mode our deepslate ores were left in place. This pass applies its rules, read from its own config for
 * the dimension, to what its pass does not reach:
 * <ul>
 * <li>below y 0, everything: the Hard Block where no Safe Block is within the Generation Distance, or in Ore Deletion
 * Mode the ores deleted (deepslate ores become deepslate);</li>
 * <li>from y 0 up, in Ore Deletion Mode only: the deepslate forms of whitelisted ores (and copper ore, when
 * {@code cavesandcliffsbackport:copper_ore} is whitelisted).</li>
 * </ul>
 * It runs after every other generator, deepslate layer included (moved to the end of Forge's sorted list).
 * Reflection only: no YUNG's Law class is linked.
 */
public final class YungsLawCompat implements IWorldGenerator {

    private static final String MODID = "yungslaw";
    private static YungsLawCompat instance;

    private Method loadConfig;
    private Field configMap;
    private Field globalWhitelist;
    private Field whitelistedDims;
    private boolean broken;

    private YungsLawCompat() {
    }

    /** At init: registers the pass when YUNG's Law is installed. */
    public static void init() {
        if (Loader.isModLoaded(MODID)) {
            instance = new YungsLawCompat();
            GameRegistry.registerWorldGenerator(instance, Integer.MAX_VALUE);
        }
    }

    /**
     * At server start: our pass last in Forge's generator list. Generators of equal weight run in hash order, so
     * without this the deepslate layer could make deepslate ores after we looked.
     */
    @SuppressWarnings("unchecked")
    public static void serverStarting() {
        if (instance == null) {
            return;
        }
        try {
            Field f = GameRegistry.class.getDeclaredField("sortedGeneratorList");
            f.setAccessible(true);
            List<IWorldGenerator> list = (List<IWorldGenerator>) f.get(null);
            if (list != null && list.remove(instance)) {
                list.add(instance);
            }
        } catch (Throwable t) {
            CavesAndCliffsBackport.LOGGER.warn("YUNG's Law: could not move our pass last; deepslate ores may survive Ore Deletion Mode at y 0 to 8", t);
        }
    }

    @Override
    public void generate(Random random, int chunkX, int chunkZ, World world, IChunkGenerator generator, IChunkProvider provider) {
        if (broken || !(world instanceof WorldServer)) {
            return;
        }
        try {
            Object cfg = config(world);
            if (cfg != null) {
                apply(world, chunkX, chunkZ, cfg);
            }
        } catch (Throwable t) {
            broken = true;
            CavesAndCliffsBackport.LOGGER.warn("YUNG's Law: our pass below y 0 is off for this session; its version is not 1.0.4's", t);
        }
    }

    /** The dimension's YUNG's Law config, or null when the dimension does not use it. */
    private Object config(World world) throws Exception {
        if (loadConfig == null) {
            Class<?> conf = Class.forName("com.yungnickyoung.minecraft.yungslaw.config.Configuration");
            globalWhitelist = conf.getField("enableGlobalWhitelist");
            whitelistedDims = conf.getField("whitelistedDimensionIDs");
            configMap = Class.forName("com.yungnickyoung.minecraft.yungslaw.YungsLaw").getField("configMap");
            loadConfig = Class.forName("com.yungnickyoung.minecraft.yungslaw.config.io.ConfigLoader")
                    .getMethod("loadConfigFromFileForDimension", int.class);
        }
        int dim = world.provider.getDimension();
        boolean listed = globalWhitelist.getBoolean(null);
        if (!listed) {
            for (int id : (int[]) whitelistedDims.get(null)) {
                listed |= id == dim;
            }
        }
        if (!listed) {
            return null;
        }
        @SuppressWarnings("unchecked")
        Map<Integer, Object> map = (Map<Integer, Object>) configMap.get(null);
        Object cfg = map.get(dim);
        if (cfg == null) {
            cfg = loadConfig.invoke(null, dim);
            map.put(dim, cfg);
        }
        return cfg;
    }

    private static Object option(Object cfg, String name) throws Exception {
        Object opt = cfg.getClass().getField(name).get(cfg);
        return opt.getClass().getMethod("get").invoke(opt);
    }

    private static Set<IBlockState> states(String[] names) {
        Set<IBlockState> out = new HashSet<IBlockState>();
        for (String name : names) {
            try {
                int at = name.indexOf('@');
                Block b = Block.getBlockFromName(at < 0 ? name : name.substring(0, at));
                if (b != null) {
                    out.add(at < 0 ? b.getDefaultState() : b.getStateFromMeta(Integer.parseInt(name.substring(at + 1))));
                }
            } catch (RuntimeException ignored) {
                // YUNG's Law logs its own bad names
            }
        }
        return out;
    }

    // value codes, as YUNG's Law's: 0 safe, 1 near a safe block, 2 replace, 3 ore, -1 untouchable
    private static void apply(World world, int chunkX, int chunkZ, Object cfg) throws Exception {
        boolean oreMode = (Boolean) option(cfg, "enableOreDeletion");
        int minY = Heights.minY(world);
        int maxAltitude = (Integer) option(cfg, "maxAltitude");
        // Below y 0 only, unless Ore Deletion Mode has deepslate ores to find from y 0 up.
        int top = oreMode ? maxAltitude : Math.min(maxAltitude, 0);
        if (minY >= 0 && !oreMode || top <= minY) {
            return;
        }
        int radius = (Integer) option(cfg, "genDistance");
        boolean liquidsSafe = (Boolean) option(cfg, "enableLiquidSafety");
        Set<IBlockState> safe = states((String[]) option(cfg, "safeBlocks"));
        Set<IBlockState> untouchable = states((String[]) option(cfg, "untouchableBlocks"));
        Set<IBlockState> whitelist = states((String[]) option(cfg, "oreWhitelist"));
        // Deepslate forms of whitelisted ores: deleted at any height; their stone forms below y 0 too.
        Set<IBlockState> twins = new HashSet<IBlockState>();
        for (Map.Entry<IBlockState, IBlockState> e : DeepslateLayer.oreTwins().entrySet()) {
            if (whitelist.contains(e.getKey()) || whitelist.contains(e.getKey().getBlock().getDefaultState())) {
                twins.add(e.getValue());
            }
        }
        IBlockState hard = null;
        if (!oreMode) {
            String name = (String) option(cfg, "hardBlock");
            Block b = Block.getBlockFromName(name);
            hard = b != null ? b.getDefaultState() : Blocks.OBSIDIAN.getDefaultState();
        }
        Block host = DeepslateContent.host();
        IBlockState deep = host == null ? null : host.getDefaultState();
        if (deep != null && deep.getPropertyKeys().contains(BlockRotatedPillar.AXIS)) {
            deep = deep.withProperty(BlockRotatedPillar.AXIS, EnumFacing.Axis.Y);
        }

        int x0 = chunkX * 16 + 8 - radius;
        int z0 = chunkZ * 16 + 8 - radius;
        int w = 16 + 2 * radius;
        int scanTop = Math.min(top + radius, Heights.maxY(world));
        int h = scanTop - minY;
        byte[] v = new byte[w * h * w];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < w; z++) {
                for (int y = 0; y < h; y++) {
                    IBlockState st = world.getBlockState(pos.setPos(x0 + x, minY + y, z0 + z));
                    byte c;
                    if (safe.contains(st) || liquidsSafe && st.getMaterial().isLiquid()) {
                        c = 0;
                    } else if (untouchable.contains(st)) {
                        c = -1;
                    } else if (twins.contains(st) || minY + y < 0 && whitelist.contains(st)) {
                        c = 3;
                    } else {
                        c = 2;
                    }
                    v[(x * h + y) * w + z] = c;
                }
            }
        }
        // Blocks within the distance of a safe block are kept, as YUNG's Law does (a cube around each).
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < w; z++) {
                for (int y = 0; y < h; y++) {
                    if (v[(x * h + y) * w + z] != 0) {
                        continue;
                    }
                    for (int ox = Math.max(radius, x - radius); ox <= Math.min(15 + radius, x + radius); ox++) {
                        for (int oz = Math.max(radius, z - radius); oz <= Math.min(15 + radius, z + radius); oz++) {
                            for (int oy = Math.max(0, y - radius); oy <= Math.min(h - 1, y + radius); oy++) {
                                int i = (ox * h + oy) * w + oz;
                                if (v[i] > 1) {
                                    v[i] = 1;
                                }
                            }
                        }
                    }
                }
            }
        }
        int actTop = top - minY;
        for (int x = radius; x < 16 + radius; x++) {
            for (int z = radius; z < 16 + radius; z++) {
                for (int y = 0; y < actTop; y++) {
                    byte c = v[(x * h + y) * w + z];
                    boolean below = minY + y < 0;
                    pos.setPos(x0 + x, minY + y, z0 + z);
                    if (oreMode && c == 3) {
                        IBlockState st = world.getBlockState(pos);
                        IBlockState fill = twins.contains(st) && deep != null ? deep
                                : below && deep != null ? deep : world.getBiome(pos).fillerBlock;
                        world.setBlockState(pos, fill, 2);
                    } else if (!oreMode && below && c >= 2) {
                        world.setBlockState(pos, hard, 2);
                    }
                }
            }
        }
    }
}
