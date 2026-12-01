package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntitySpider;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.MobSpawnerBaseLogic;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.util.List;

/**
 * Mob spawner blocks ({@code TileEntityMobSpawner}) below 0 work as above it: for a zombie, a skeleton, a spider and a
 * pig, a spawner in a closed room at y -40, -10, 5 and 100 (dark stone rooms for the monsters; a grass floor under a
 * glowstone ceiling for the pig) with a fake player in range. Each spawner is run {@value #ATTEMPTS} times with its delay
 * at 0 (four tries each, as vanilla's), and what it spawns is counted and taken away. Every level's count is compared
 * with y 100's. Also checked on the way: the world ticks the tile entity there (World.updateEntities' gate), the spawn
 * positions' light, and that the spawned mobs are in the right chunk section's entity list.
 */
final class SpawnerHeightChecks {

    static final int[] LEVELS = {-40, -10, 5, 100};
    private static final int ATTEMPTS = 60;

    private SpawnerHeightChecks() {
    }

    static void run(Check check, WorldServer world, int bx, int bz) {
        EnumDifficulty difficulty = world.getDifficulty();
        world.getWorldInfo().setDifficulty(EnumDifficulty.NORMAL);
        FakePlayer player = check.player("spawners", new BlockPos(bx, 100, bz));
        world.playerEntities.add(player);
        try {
            for (GameType mode : new GameType[] {GameType.SURVIVAL, GameType.CREATIVE}) {
                mode(check, world, player, mode, bx, bz);
            }
            // Spectators never wake a spawner (EntitySelectors.NOT_SPECTATING): the test can see a spawner do nothing.
            setMode(player, GameType.SPECTATOR);
            int none = level(check, world, player, new BlockPos(bx, LEVELS[0], bz), "zombie", EntityZombie.class, true);
            check.eq(0, none, "a zombie spawner at y " + LEVELS[0] + " with only a spectator in range spawns nothing");
        } finally {
            setMode(player, GameType.SURVIVAL);
            world.playerEntities.remove(player);
            world.getWorldInfo().setDifficulty(difficulty);
        }
    }

    /**
     * The game type of a fake player, set on its PlayerInteractionManager directly: setGameType would send the
     * client a packet, and a fake player has no connection.
     */
    private static void setMode(FakePlayer player, GameType mode) {
        ObfuscationReflectionHelper.setPrivateValue(PlayerInteractionManager.class, player.interactionManager, mode,
                "gameType", "field_73091_c");
        mode.configurePlayerCapabilities(player.capabilities);
    }

    private static void mode(Check check, WorldServer world, FakePlayer player, GameType mode, int bx, int bz) {
        setMode(player, mode);
        check.ok(player.isCreative() == (mode == GameType.CREATIVE) && !player.isSpectator(), "the fake player is in " + mode);
        String who = mode.getName() + " player";
        {
            Object[][] mobs = {{"zombie", EntityZombie.class, true}, {"skeleton", EntitySkeleton.class, true},
                    {"spider", EntitySpider.class, true}, {"pig", EntityPig.class, false}};
            for (int m = 0; m < mobs.length; m++) {
                String id = (String) mobs[m][0];
                @SuppressWarnings("unchecked")
                Class<? extends EntityLiving> type = (Class<? extends EntityLiving>) mobs[m][1];
                boolean dark = (Boolean) mobs[m][2];
                int x = bx + 16 * m;
                int[] counts = new int[LEVELS.length];
                for (int l = 0; l < LEVELS.length; l++) {
                    BlockPos spawner = new BlockPos(x, LEVELS[l], bz);
                    counts[l] = level(check, world, player, spawner, id, type, dark);
                }
                int top = counts[LEVELS.length - 1];
                CavesAndCliffsBackport.LOGGER.info("SELFTEST spawners, {}, {}: y {} -> {} mobs in {} runs", who, id,
                        java.util.Arrays.toString(LEVELS), java.util.Arrays.toString(counts), ATTEMPTS);
                check.ok(top >= ATTEMPTS / 2, "a " + id + " spawner at y 100 spawns for a " + who + " (" + top + " in " + ATTEMPTS + " runs)");
                for (int l = 0; l < LEVELS.length - 1; l++) {
                    // Four tries a run, each one passing or not on the same rules: well within half to double of y 100's.
                    check.ok(counts[l] * 2 >= top && counts[l] <= top * 2, "a " + id + " spawner at y " + LEVELS[l]
                            + " spawns as at y 100 for a " + who + " (" + counts[l] + " vs " + top + " in " + ATTEMPTS + " runs)");
                }
            }
        }
    }

    /** One spawner at {@code pos} in its room: the mobs it spawns over {@link #ATTEMPTS} runs. */
    private static int level(Check check, WorldServer world, FakePlayer player, BlockPos pos, String id,
            Class<? extends EntityLiving> type, boolean dark) {
        String at = id + " spawner at y " + pos.getY();
        room(world, pos, dark);
        world.setBlockState(pos, Blocks.MOB_SPAWNER.getDefaultState(), 2);
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityMobSpawner)) {
            check.fail("a tile entity for the " + at + " (" + te + ")");
            return 0;
        }
        MobSpawnerBaseLogic logic = ((TileEntityMobSpawner) te).getSpawnerBaseLogic();
        logic.setEntityId(new ResourceLocation(id));

        // World.updateEntities ticks a tile entity only when it is in the tick list, loaded and inside the border.
        check.ok(world.tickableTileEntities.contains(te) && !te.isInvalid() && te.hasWorld()
                && world.isBlockLoaded(pos, false) && world.getWorldBorder().contains(pos), "the world ticks the " + at);
        // Spawn positions: the floor's row, pos.y - 1.
        BlockPos floorRow = pos.add(2, -1, 2);
        if (dark) {
            check.ok(world.getLightFor(EnumSkyBlock.SKY, floorRow) == 0 && world.getLightFor(EnumSkyBlock.BLOCK, floorRow) == 0
                    && world.getLightFromNeighbors(floorRow) == 0, "darkness in the " + at + "'s room (sky "
                    + world.getLightFor(EnumSkyBlock.SKY, floorRow) + ", block " + world.getLightFor(EnumSkyBlock.BLOCK, floorRow)
                    + ", from neighbors " + world.getLightFromNeighbors(floorRow) + ")");
        } else {
            check.ok(world.getLight(floorRow) > 8, "light over the grass in the " + at + "'s room ("
                    + world.getLight(floorRow) + ")");
        }

        player.setPosition(pos.getX() + 0.5D, pos.getY() + 6, pos.getZ() + 0.5D);
        check.eq(!player.isSpectator(), world.isAnyPlayerWithinRangeAt(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                16.0D), "a non-spectator player is in the " + at + "'s range");
        AxisAlignedBB box = new AxisAlignedBB(pos).grow(6.0D, 4.0D, 6.0D);
        clear(world, box, type);
        int total = 0;
        boolean listed = true;
        for (int i = 0; i < ATTEMPTS; i++) {
            NBTTagCompound tag = logic.writeToNBT(new NBTTagCompound());
            tag.setShort("Delay", (short) 0);
            logic.readFromNBT(tag);
            ((TileEntityMobSpawner) te).update();
            List<? extends EntityLiving> spawned = world.getEntitiesWithinAABB(type, box);
            total += spawned.size();
            for (EntityLiving e : spawned) {
                listed &= inSectionList(world, e);
                world.removeEntityDangerously(e);
            }
        }
        check.ok(listed, "mobs from the " + at + " sit in their chunk section's entity list");
        world.setBlockState(pos, Blocks.STONE.getDefaultState(), 2);
        return total;
    }

    private static boolean inSectionList(WorldServer world, Entity e) {
        if (!e.addedToChunk) {
            return false;
        }
        net.minecraft.world.chunk.Chunk chunk = world.getChunk(e.chunkCoordX, e.chunkCoordZ);
        int index = e.chunkCoordY - com.exiledradio.cavesandcliffsbackport.height.Heights.minSection(world);
        return index >= 0 && index < chunk.getEntityLists().length && chunk.getEntityLists()[index].contains(e)
                && e.chunkCoordY == ((int) Math.floor(e.posY)) >> 4;
    }

    private static void clear(WorldServer world, AxisAlignedBB box, Class<? extends EntityLiving> type) {
        for (EntityLiving e : world.getEntitiesWithinAABB(type, box)) {
            world.removeEntityDangerously(e);
        }
    }

    /**
     * A closed room around a spawner at {@code s}: inside 11x11 (spawn range 4, plus the half block), from s.y - 1 to
     * s.y + 2, a floor at s.y - 2 and a ceiling at s.y + 3. Stone all round and dark, or a grass floor under a
     * glowstone ceiling.
     */
    static void room(WorldServer world, BlockPos s, boolean dark) {
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                for (int dy = -2; dy <= 3; dy++) {
                    world.setBlockState(s.add(dx, dy, dz), Blocks.STONE.getDefaultState(), 2);
                }
            }
        }
        for (int dy = -1; dy <= 2; dy++) {
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    world.setBlockState(s.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                }
            }
        }
        if (!dark) {
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    world.setBlockState(s.add(dx, -2, dz), Blocks.GRASS.getDefaultState(), 2);
                    world.setBlockState(s.add(dx, 3, dz), Blocks.GLOWSTONE.getDefaultState(), 2);
                }
            }
        }
    }
}
