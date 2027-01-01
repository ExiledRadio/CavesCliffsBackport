package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.common.Owners;
import com.exiledradio.cavesandcliffsbackport.compat.orestonevariants.OreStoneVariants;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateLayer;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernGenerator;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStone;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.common.Loader;

import java.util.Map;
import java.util.TreeMap;

/**
 * Ore Stone Variants 5.x ({@code compat.orestonevariants}): with the mod installed, new chunks have its ores in granite,
 * diorite and andesite only, none in deepslate, and none from the mod's own generator beside the terrain's. In a Default
 * world its ores are all there, and the deepslate layer turns them into deepslate ores. Without the mod it says so.
 */
final class OreStoneVariantsSelfTest implements SelfTest {

    private static final int X = 900, Z = -900, SIDE = 9;

    @Override
    public String name() {
        return "orestonevariants";
    }

    @Override
    public void run(Check c) {
        if (!Loader.isModLoaded("osv")) {
            CavesAndCliffsBackport.LOGGER.info("SELFTEST INFO orestonevariants: Ore Stone Variants is not installed; nothing to check");
            return;
        }
        if (!c.ok(OreStoneVariants.isActive(), "orestonevariants: the mod's blocks were read")) {
            return;
        }
        IBlockState granite = Blocks.STONE.getDefaultState().withProperty(BlockStone.VARIANT, BlockStone.EnumType.GRANITE);
        IBlockState ironInGranite = OreStoneVariants.in(Blocks.IRON_ORE.getDefaultState(), granite, false);
        if (!c.ok(ironInGranite != null, "orestonevariants: iron in granite has a block")) {
            return;
        }
        c.eq(Blocks.IRON_ORE.getDefaultState(), OreStoneVariants.ore(ironInGranite), "orestonevariants: and it is iron ore");
        c.eq(DeepslateContent.BLOCKS.get("deepslate_iron_ore").getDefaultState(), DeepslateLayer.oreTwins().get(ironInGranite),
                "orestonevariants: iron in granite becomes deepslate iron ore in the deepslate layer");
        drops(c, ironInGranite);
        ModernGenerator host = ModernTerrain.host(c.world);
        area(c, c.world, host != null && !host.isHybrid(), host != null ? -64 : 0);
    }

    private static void drops(Check c, IBlockState ironInGranite) {
        BlockPos at = new BlockPos(0, 100, 0);
        NonNullList<ItemStack> drops = NonNullList.create();
        ironInGranite.getBlock().getDrops(drops, c.world, at, ironInGranite, 0);
        ForgeEventFactory.fireBlockHarvesting(drops, c.world, at, ironInGranite, 0, 1, false, null);
        c.ok(drops.size() == 1 && drops.get(0).getItem() == DeepslateContent.rawIron && drops.get(0).getCount() == 1,
                "orestonevariants: iron in granite drops one raw iron: " + drops);
    }

    private static void area(Check c, WorldServer world, boolean modern, int floor) {
        for (int x = X - 1; x <= X + SIDE; x++) {
            for (int z = Z - 1; z <= Z + SIDE; z++) {
                world.getChunk(x, z);
            }
        }
        Block deepslate = Owners.ourBlock("deepslate");
        IBlockState stone = Blocks.STONE.getDefaultState();
        Map<String, Integer> counts = new TreeMap<>();
        int inDeepslate = 0, inPlainStone = 0, hosted = 0, lowestInStone = 999;
        for (int cx = X; cx < X + SIDE; cx++) {
            for (int cz = Z; cz < Z + SIDE; cz++) {
                Chunk chunk = world.getChunk(cx, cz);
                for (BlockPos p : BlockPos.getAllInBoxMutable(cx << 4, floor, cz << 4, (cx << 4) + 15, 255, (cz << 4) + 15)) {
                    IBlockState state = chunk.getBlockState(p);
                    IBlockState ore = OreStoneVariants.ore(state);
                    String block = state.getBlock().getRegistryName().getPath();
                    if (ore != null || block.endsWith("_ore")) {
                        counts.merge(state.getBlock().getRegistryName() + "", 1, Integer::sum);
                    }
                    if (ore == null) {
                        continue;
                    }
                    hosted++;
                    if (OreStoneVariants.in(ore, stone, false) == state) {
                        inPlainStone++;
                        lowestInStone = Math.min(lowestInStone, p.getY());
                    }
                    // From layerFull to layerTop a Default world's stone and deepslate mix, so an ore there can keep its stone.
                    if (surroundedBy(world, p, deepslate) && (modern || p.getY() < ModConfig.deepslate.layerFull)) {
                        inDeepslate++;
                    }
                }
            }
        }
        CavesAndCliffsBackport.LOGGER.info("SELFTEST INFO orestonevariants: {} from y {}, lowest in plain stone y {}, ores {}",
                world.getWorldType().getName(), floor, lowestInStone, counts);
        c.ok(hosted > 0, "orestonevariants: the mod's ores are in the world (" + hosted + ")");
        c.eq(0, inDeepslate, "orestonevariants: its ores with deepslate on every side");
        if (modern) {
            // The 1.18 terrain sets the plain ore there, so any of these came from the mod's own generator, on top.
            c.eq(0, inPlainStone, "orestonevariants: the mod's own ores, placed beside the 1.18 terrain's");
        } else {
            // Another mod's terrain over 1.18's (RTG, OTG) too: the mod's ores there are above the deepslate layer only.
            c.ok(lowestInStone >= ModConfig.deepslate.layerFull, "orestonevariants: none in the deepslate (lowest at y " + lowestInStone + ")");
            c.eq(0, counts.getOrDefault("minecraft:iron_ore", 0), "orestonevariants: plain iron ore: the mod's ores stay as it placed them");
            c.ok(counts.getOrDefault("cavesandcliffsbackport:deepslate_iron_ore", 0) > 0, "orestonevariants: deepslate iron ore in the layer");
            c.ok(inPlainStone > 0, "orestonevariants: outside 1.18 terrain the mod places its own ores (" + inPlainStone + ")");
        }
    }

    private static boolean surroundedBy(WorldServer world, BlockPos p, Block block) {
        for (EnumFacing side : EnumFacing.VALUES) {
            if (world.getBlockState(p.offset(side)).getBlock() != block) {
                return false;
            }
        }
        return true;
    }
}
