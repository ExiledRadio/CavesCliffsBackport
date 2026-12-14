package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.ScatteredStructure;
import com.exiledradio.backportcore.structure.StructureSteps;
import com.exiledradio.backportcore.structure.TreePaths;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.FluidUpdates;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Data packs' structures in the 1.18 terrain are built in their decoration step, as 26.4 builds them ({@code sh
 * tools/terrain/structure_order.sh}). Huts of the test's own pack: hollow, no wood in them. {@code structorder1}: an area
 * with the order, and one built after the trees as before (it must have trees inside, or the check proves nothing), and
 * half of an area; {@code structorder2}, after a restart: the other half, whose huts across the border must be whole.
 */
public final class StructureOrderSelfTest implements SelfTest, SelfTest.ByNameOnly {

    private static final String HUT = "ccst_order:hut";
    private final String phase;

    StructureOrderSelfTest(String phase) {
        this.phase = phase;
    }

    @Override
    public String name() {
        return phase;
    }

    private static void area(WorldServer world, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                world.getChunk(x, z);
            }
        }
    }

    @Override
    public void run(Check check) {
        WorldServer world = check.world;
        ScatteredStructure s = ScatteredStructure.of(world, HUT);
        if (!check.ok(ModernTerrain.owns(world) && s instanceof DataStructures.Generator, phase + " needs tools/terrain/structure_order.sh")) {
            return;
        }
        DataStructures.Generator huts = (DataStructures.Generator) s;
        if (phase.equals("structorder1")) {
            area(world, 200, 200, 225, 225);
            int[] now = survey(check, world, huts, 200, 200, 225, 225, true);
            // Squares of path among a jungle's bushes, whose leaves lie on the ground.
            BlockPos jungle = world.getBiomeProvider().findBiomePosition(0, 0, 6000, Collections.singletonList(Biomes.JUNGLE), new Random(1));
            if (!check.ok(jungle != null, "a jungle within 6,000 blocks")) {
                return;
            }
            int jx = jungle.getX() >> 4;
            int jz = jungle.getZ() >> 4;
            area(world, jx - 8, jz - 8, jx + 8, jz + 8);
            // What the trees marked is done once a chunk and those around it are populated.
            FluidUpdates.run(world);
            int[] paths = walks(world, jx - 8, jz - 8, jx + 8, jz + 8);
            CavesAndCliffsBackport.LOGGER.info("STRUCTORDER right under a tree's leaves or logs: {} paths, {} dirt; {} other paths",
                    paths[0], paths[1], paths[2]);
            // A path under a crown that hung in from a chunk done before it stays a path, as in 26.4.
            check.ok(paths[1] > 40 && paths[0] * 2 < paths[1] && paths[2] > 100,
                    "a tree makes the path under it dirt (" + paths[1] + " did, " + paths[0] + " not, " + paths[2] + " in the open)");
            StructureSteps.setEarly(false);
            int[] old;
            try {
                area(world, 200, 260, 225, 285);
                old = survey(check, world, huts, 200, 260, 225, 285, false);
            } finally {
                StructureSteps.setEarly(true);
            }
            CavesAndCliffsBackport.LOGGER.info("STRUCTORDER wood and leaves where the hut has none: {} in {} of {} huts; built after the "
                    + "trees {} in {} of {}", now[1], now[2], now[0], old[1], old[2], old[0]);
            check.ok(now[0] > 20, "huts to look at (" + now[0] + ")");
            // A chunk beside may still have grown a tree in here first, or hang a crown in later, as in 26.4.
            check.ok(old[1] > 100 && now[1] * 4 < old[1], "few leaves and logs in huts (" + now[1] + ", built after the trees " + old[1] + ")");
            check.ok(now[3] * 10 <= old[3], "trunks in huts (" + now[3] + ", built after the trees " + old[3] + ")");
            check.eq(0, now[4], "roof columns that should have snow and have none");
            if (Waterlogging.isAvailable()) {
                // A city's waterlogged stairs where the aquifer marked its water: the tick took the stairs away.
                BlockPos at = new BlockPos(3300, 200, 3300);
                world.setBlockState(at.down(), Blocks.STONE.getDefaultState(), 2);
                Waterlogging.placeWithWater(world, at, Blocks.STONE_STAIRS.getDefaultState(), 2 | 16);
                FluidUpdates.tickKept(world, at);
                check.ok(world.getBlockState(at).getBlock() == Blocks.STONE_STAIRS && Waterlogging.hasWaterSource(world, at),
                        "waterlogged stairs keep their block when their water flows (" + world.getBlockState(at) + ")");
                int out = 0;
                for (net.minecraft.util.EnumFacing side : net.minecraft.util.EnumFacing.HORIZONTALS) {
                    out += world.getBlockState(at.offset(side)).getMaterial() == Material.WATER ? 1 : 0;
                }
                check.ok(out > 0, "and it flows out (" + out + " sides)");
            }
            area(world, 300, 300, 312, 325);
        } else {
            // From 311: the first run's last chunks are populated now, with the ones beside them.
            area(world, 311, 300, 325, 325);
            int[] now = survey(check, world, huts, 300, 300, 325, 325, true);
            check.ok(now[5] > 0, "huts across the two runs' border (" + now[5] + ")");
        }
    }

    /** @return in the squares of path: paths right under a tree, dirt right under one, other paths */
    private static int[] walks(WorldServer world, int x0, int z0, int x1, int z1) {
        int[] out = new int[3];
        DataStructures.Generator walks = (DataStructures.Generator) ScatteredStructure.of(world, "ccst_order:a_walk");
        for (int cx = x0 + 2; cx <= x1 - 2; cx++) {
            for (int cz = z0 + 2; cz <= z1 - 2; cz++) {
                DataStructures.Start start = walks.startAt(world, cx, cz);
                if (start == null || start.pieces().isEmpty()) {
                    continue;
                }
                StructureBoundingBox b = start.pieces().get(0).getBoundingBox();
                for (int x = b.minX; x <= b.maxX; x++) {
                    for (int z = b.minZ; z <= b.maxZ; z++) {
                        for (int y = world.getHeight(x, z); y > 40; y--) {
                            BlockPos at = new BlockPos(x, y, z);
                            IBlockState st = world.getBlockState(at);
                            boolean under = TreePaths.tree(world.getBlockState(at.up()));
                            if (st.getBlock() == Blocks.GRASS_PATH) {
                                out[under ? 0 : 2]++;
                                break;
                            }
                            if (st.getBlock() == Blocks.DIRT) {
                                out[1] += under && world.getBlockState(at.up()).getMaterial() == Material.LEAVES ? 1 : 0;
                                break;
                            }
                            if (st.getMaterial().blocksMovement() && !TreePaths.tree(st)) {
                                break;
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    /** @return huts, wood and leaves in them, huts with any, trunks, uncovered columns, huts across x chunk 313 */
    private static int[] survey(Check check, WorldServer world, DataStructures.Generator huts, int x0, int z0, int x1, int z1, boolean whole) {
        int[] out = new int[6];
        int bricks = 0;
        int loot = 0;
        int frames = 0;
        int water = 0;
        List<String> bad = new ArrayList<String>();
        for (int cx = x0 + 2; cx <= x1 - 2; cx++) {
            for (int cz = z0 + 2; cz <= z1 - 2; cz++) {
                DataStructures.Start start = huts.startAt(world, cx, cz);
                if (start == null || start.pieces().isEmpty()) {
                    continue;
                }
                StructureBoundingBox b = start.pieces().get(0).getBoundingBox();
                out[0]++;
                if (b.minX >> 4 < 313 && b.maxX >> 4 >= 313) {
                    out[5]++;
                }
                int wood = 0;
                int shell = 0;
                for (BlockPos p : BlockPos.getAllInBox(new BlockPos(b.minX, b.minY, b.minZ), new BlockPos(b.maxX, b.maxY, b.maxZ))) {
                    IBlockState st = world.getBlockState(p);
                    if (st.getBlock() == Blocks.BRICK_BLOCK) {
                        shell++;
                    } else if (st.getMaterial() == Material.LEAVES) {
                        wood++;
                    } else if (st.getBlock().isWood(world, p)) {
                        wood++;
                        out[3]++;
                    }
                    TileEntity te = world.getTileEntity(p);
                    if (te instanceof TileEntityChest) {
                        NBTTagCompound tag = te.writeToNBT(new NBTTagCompound());
                        if ("minecraft:chests/simple_dungeon".equals(tag.getString("LootTable")) && tag.getLong("LootTableSeed") != 0L) {
                            loot++;
                        }
                    }
                    if (st.getBlock() == Blocks.WOODEN_SLAB && Waterlogging.hasWater(world, p)) {
                        water++;
                    }
                }
                // Snow the biome gives lies on the roof.
                for (int x = b.minX; x <= b.maxX; x++) {
                    for (int z = b.minZ; z <= b.maxZ; z++) {
                        BlockPos top = world.getPrecipitationHeight(new BlockPos(x, 0, z));
                        if (top.getY() == b.maxY + 1 && world.canSnowAt(top, true)
                                && world.getBlockState(top).getMaterial() == Material.AIR) {
                            out[4]++;
                        }
                    }
                }
                int hung = world.getEntitiesWithinAABB(EntityItemFrame.class, new AxisAlignedBB(b.minX, b.minY, b.minZ, b.maxX + 1,
                        b.maxY + 1, b.maxZ + 1)).size();
                frames += hung;
                bricks += shell;
                out[1] += wood;
                out[2] += wood > 0 ? 1 : 0;
                if (shell != 9 * 9 * 7 - 7 * 7 * 5 || hung != 1) {
                    bad.add(b + ": " + shell + " bricks, " + hung + " frames");
                }
            }
        }
        if (whole) {
            int all = (9 * 9 * 7 - 7 * 7 * 5) * out[0];
            check.ok(bricks == all && bad.isEmpty(), "every hut is whole (" + bricks + " of " + all + " bricks; " + bad + ")");
            check.eq(out[0], loot, "every chest has its loot table and its place's seed");
            check.eq(out[0], frames, "every hut has its one item frame");
            if (Waterlogging.isAvailable()) {
                check.eq(out[0], water, "every slab has its water");
            }
        }
        return out;
    }
}
