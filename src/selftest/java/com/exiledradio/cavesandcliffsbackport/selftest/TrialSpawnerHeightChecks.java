package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityLlama;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Tricky Trials Backport's trial spawner below 0, when that mod is in the run (by reflection: it is not a compile
 * dependency): set by a spawn egg's mob (a llama, and a zombie in the dark), with a survival fake player in the room, at
 * y -40 and y 100. The spawner wakes, every mob of the wave spawns (each killed as it comes), and the reward ejects.
 */
final class TrialSpawnerHeightChecks {

    private static final int[] LEVELS = {-40, 100};
    private static final int TICKS = 2000;

    private TrialSpawnerHeightChecks() {
    }

    static void run(Check check, WorldServer world, int bx, int bz) {
        if (!Loader.isModLoaded("trickytrialsbackport")) {
            return;
        }
        Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("trickytrialsbackport", "trial_spawner"));
        if (!check.ok(block != null && block != Blocks.AIR, "Tricky Trials' trial spawner block")) {
            return;
        }
        EnumDifficulty difficulty = world.getDifficulty();
        world.getWorldInfo().setDifficulty(EnumDifficulty.NORMAL);
        long time = world.getTotalWorldTime();
        FakePlayer player = check.player("trialspawners", new BlockPos(bx, 100, bz));
        world.playerEntities.add(player);
        try {
            Object[][] mobs = {{"minecraft:llama", EntityLlama.class, false}, {"minecraft:zombie", EntityZombie.class, true}};
            for (int m = 0; m < mobs.length; m++) {
                for (int level : LEVELS) {
                    @SuppressWarnings("unchecked")
                    Class<? extends EntityLiving> type = (Class<? extends EntityLiving>) mobs[m][1];
                    one(check, world, player, block, new BlockPos(bx + 16 * m, level, bz), (String) mobs[m][0], type,
                            (Boolean) mobs[m][2]);
                }
            }
        } catch (ReflectiveOperationException e) {
            check.fail("Tricky Trials' trial spawner by reflection: " + e);
        } finally {
            world.playerEntities.remove(player);
            world.getWorldInfo().setWorldTotalTime(time);
            world.getWorldInfo().setDifficulty(difficulty);
        }
    }

    private static void one(Check check, WorldServer world, FakePlayer player, Block block, BlockPos pos, String mob,
            Class<? extends EntityLiving> type, boolean dark) throws ReflectiveOperationException {
        String at = "trial spawner of " + mob + " at y " + pos.getY();
        SpawnerHeightChecks.room(world, pos, dark);
        world.setBlockState(pos, block.getDefaultState(), 2);
        TileEntity te = world.getTileEntity(pos);
        if (!check.ok(te instanceof ITickable, "a ticking tile entity for the " + at)) {
            return;
        }
        check.ok(world.tickableTileEntities.contains(te) && world.isBlockLoaded(pos, false), "the world ticks the " + at);
        te.getClass().getMethod("overrideEntityToSpawn", String.class).invoke(te, mob);
        // In the room, in sight of the spawner.
        player.setPosition(pos.getX() + 3.5D, pos.getY() - 1, pos.getZ() + 0.5D);
        AxisAlignedBB box = new AxisAlignedBB(pos).grow(7.0D, 5.0D, 7.0D);
        for (Entity e : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (!(e instanceof net.minecraft.entity.player.EntityPlayer)) {
                world.removeEntityDangerously(e);
            }
        }
        Set<String> phases = new LinkedHashSet<String>();
        int spawned = 0;
        int items = 0;
        for (int t = 0; t < TICKS && items == 0; t++) {
            ((ITickable) te).update();
            phases.add(String.valueOf(te.getClass().getMethod("getPhase").invoke(te)));
            List<? extends EntityLiving> mobs = world.getEntitiesWithinAABB(type, box);
            for (EntityLiving e : mobs) {
                spawned++;
                world.removeEntityDangerously(e);
            }
            for (EntityItem item : world.getEntitiesWithinAABB(EntityItem.class, box)) {
                items++;
                world.removeEntityDangerously(item);
            }
            world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime() + 1);
        }
        CavesAndCliffsBackport.LOGGER.info("SELFTEST trial spawner, {}: {} mobs, {} reward items, phases {}", at, spawned, items, phases);
        check.ok(phases.contains("ACTIVE"), "the " + at + " wakes for a survival player (phases " + phases + ")");
        check.eq(6, spawned, "mobs from the " + at + "'s wave");
        check.ok(phases.contains("EJECTING_REWARD") && items > 0, "the " + at + " ejects its reward (" + items
                + " items, phases " + phases + ")");
        world.setBlockState(pos, Blocks.STONE.getDefaultState(), 2);
    }
}
