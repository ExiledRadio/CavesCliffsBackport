package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.Map;
import java.util.TreeMap;

/**
 * Bedrock Ores 1.2.x ({@code height.compat.BedrockOresHooks}): with the mod installed, in an overworld with 1.18
 * terrain (a Caves &amp; Cliffs world, or a hybrid OTG, RTG or BOP world), new chunks get its veins in the bottom bedrock:
 * every bedrock ore is at y -64 to -60 (with {@code height.flatBedrock} on, at y -64 only), none is left near y 0, and
 * each holds an ore and an amount. Without the mod, or in a world without 1.18 terrain, it only says so.
 */
final class BedrockOresSelfTest implements SelfTest {

    /** Each area: SIDE x SIDE chunks, with a ring of one around so they populate. */
    private static final int SIDE = 8;

    @Override
    public String name() {
        return "bedrockores";
    }

    @Override
    public void run(Check c) throws Exception {
        if (!Loader.isModLoaded("bedrockores")) {
            info("bedrockores: Bedrock Ores is not installed; nothing to check");
            return;
        }
        WorldServer world = c.world;
        ModernGenerator host = ModernTerrain.host(world);
        if (host == null) {
            info("bedrockores: the overworld has no 1.18 terrain; nothing to check");
            return;
        }
        Block ore = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("bedrockores", "bedrock_ore"));
        if (!c.ok(ore != null, "bedrockores: bedrockores:bedrock_ore is registered")) {
            return;
        }
        String kind = host.isHybrid() ? "hybrid " + world.getWorldType().getName() : "Caves & Cliffs";
        boolean saved = ModConfig.height.flatBedrock;
        try {
            ModConfig.height.flatBedrock = false;
            area(c, world, ore, kind, false, 1200, -1200);
            ModConfig.height.flatBedrock = true;
            area(c, world, ore, kind, true, -1200, -1200);
        } finally {
            ModConfig.height.flatBedrock = saved;
        }
    }

    private static void info(String s) {
        com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport.LOGGER.info("SELFTEST INFO {}", s);
    }

    private static void area(Check c, WorldServer world, Block ore, String kind, boolean flat, int x0, int z0)
            throws Exception {
        String what = "bedrockores " + kind + (flat ? " flat" : " uneven") + ": ";
        int made = 0;
        for (int cx = x0 - 1; cx <= x0 + SIDE; cx++) {
            for (int cz = z0 - 1; cz <= z0 + SIDE; cz++) {
                if (world.getChunkProvider().isChunkGeneratedAt(cx, cz)) {
                    made++;
                }
            }
        }
        c.eq(0, made, what + "chunks already made in its area");
        for (int cx = x0 - 1; cx <= x0 + SIDE; cx++) {
            for (int cz = z0 - 1; cz <= z0 + SIDE; cz++) {
                world.getChunk(cx, cz);
            }
        }
        Map<Integer, Integer> byY = new TreeMap<Integer, Integer>();
        int total = 0;
        int bottom = 0;
        int stranded = 0;
        int empty = 0;
        for (int cx = x0 - 1; cx <= x0 + SIDE; cx++) {
            for (int cz = z0 - 1; cz <= z0 + SIDE; cz++) {
                Chunk chunk = world.getChunk(cx, cz);
                for (int lx = 0; lx < 16; lx++) {
                    for (int lz = 0; lz < 16; lz++) {
                        for (int y = -64; y < 256; y++) {
                            if (chunk.getBlockState(lx, y, lz).getBlock() != ore) {
                                continue;
                            }
                            total++;
                            byY.merge(y, 1, Integer::sum);
                            if (flat ? y == -64 : y <= -60) {
                                bottom++;
                            } else {
                                stranded++;
                            }
                            TileEntity te = world.getTileEntity(new net.minecraft.util.math.BlockPos((cx << 4) + lx, y,
                                    (cz << 4) + lz));
                            if (!holdsOre(te)) {
                                empty++;
                            }
                        }
                    }
                }
            }
        }
        info(what + total + " bedrock ores by y " + byY);
        c.ok(total > 0, what + "bedrock ores in " + (SIDE + 2) * (SIDE + 2) + " new chunks (" + total + ")");
        c.eq(total, bottom, what + (flat ? "bedrock ores at y -64" : "bedrock ores at y -64 to -60"));
        c.eq(0, stranded, what + "bedrock ores anywhere else (near y 0 or above the bedrock floor)");
        c.eq(0, empty, what + "bedrock ores holding no ore or no amount");
    }

    /** Its tile entity names an ore block and an amount above 0. */
    private static boolean holdsOre(TileEntity te) throws Exception {
        if (te == null || !te.getClass().getName().equals("li.cil.bedrockores.common.tileentity.TileEntityBedrockOre")) {
            return false;
        }
        IBlockState state = (IBlockState) te.getClass().getMethod("getOreBlockState").invoke(te);
        int amount = (Integer) te.getClass().getMethod("getAmount").invoke(te);
        return state != null && state.getBlock() != net.minecraft.init.Blocks.AIR && amount > 0;
    }
}
