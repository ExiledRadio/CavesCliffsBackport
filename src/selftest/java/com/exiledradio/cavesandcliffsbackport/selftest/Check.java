package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;

import com.mojang.authlib.GameProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Assertions and a scratch area for the self-tests. */
public final class Check {

    public final WorldServer world;

    private final List<String> failures = new ArrayList<String>();
    private int passed;
    private String section = "";

    /** Each test area is a fresh 32x32 column, east of the last, high above the terrain. */
    private int nextArea;

    Check(WorldServer world) {
        this.world = world;
    }

    void section(String name) {
        this.section = name;
        CavesAndCliffsBackport.LOGGER.info("SELFTEST --- {} ---", name);
    }

    public boolean ok(boolean condition, String what) {
        if (condition) {
            this.passed++;
        } else {
            fail(what);
        }
        return condition;
    }

    public boolean eq(Object expected, Object actual, String what) {
        return ok(Objects.equals(expected, actual), what + ": expected " + expected + ", got " + actual);
    }

    public void fail(String what) {
        String line = "[" + this.section + "] " + what;
        this.failures.add(line);
        CavesAndCliffsBackport.LOGGER.error("SELFTEST FAIL {}", line);
    }

    int passed() {
        return this.passed;
    }

    int failed() {
        return this.failures.size();
    }

    List<String> failures() {
        return this.failures;
    }

    /** Logs SELFTEST DONE and writes the report ({@code selftest-report.txt}: pass and fail counts, then each failure). */
    void report(java.io.File file) {
        CavesAndCliffsBackport.LOGGER.info("SELFTEST DONE pass={} fail={}", passed(), failed());
        try (java.io.PrintWriter out = new java.io.PrintWriter(file, "UTF-8")) {
            out.println("pass=" + passed() + " fail=" + failed());
            for (String line : this.failures) {
                out.println(line);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * @return the corner of a new empty 32x32 area at y=100, cleared (with 8 blocks around it, blocks and entities) from y=60
     * to y=160 with a stone floor at y=99 and its chunks loaded
     */
    public BlockPos area() {
        int x = 20000 + 48 * this.nextArea++;
        int z = 20000;
        BlockPos corner = new BlockPos(x, 100, z);
        // A chunk is decorated once its neighbors exist: load one more each way first, or trees and farms grow back into
        // the cleared area.
        for (int cx = (x - 8 >> 4) - 1; cx <= (x + 39 >> 4) + 1; cx++) {
            for (int cz = (z - 8 >> 4) - 1; cz <= (z + 39 >> 4) + 1; cz++) {
                this.world.getChunkProvider().provideChunk(cx, cz);
            }
        }
        // Clears the whole 48-block cell around it, so a test that strays a few blocks outside its 32x32 area
        // cannot leave blocks behind for a later run's neighboring test.
        for (int dx = -8; dx < 40; dx++) {
            for (int dz = -8; dz < 40; dz++) {
                for (int y = 60; y < 160; y++) {
                    BlockPos p = new BlockPos(x + dx, y, z + dz);
                    IBlockState want = y == 99 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState();
                    if (this.world.getBlockState(p) != want) {
                        this.world.setBlockState(p, want, 2 | 16);
                    }
                }
            }
        }
        // ... and the animals its chunks generated with: standing on the terrain just cleared, they drop onto the floor.
        for (net.minecraft.entity.Entity e : this.world.getEntitiesWithinAABB(net.minecraft.entity.Entity.class,
                new net.minecraft.util.math.AxisAlignedBB(x - 8, 60, z - 8, x + 40, 160, z + 40))) {
            if (!(e instanceof net.minecraft.entity.player.EntityPlayer)) {
                this.world.removeEntityDangerously(e);
            }
        }
        return corner;
    }

    /** Fills a box (inclusive) with a state, without neighbor updates. */
    public void fill(BlockPos from, BlockPos to, IBlockState state) {
        for (BlockPos p : BlockPos.getAllInBox(from, to)) {
            this.world.setBlockState(p, state, 2 | 16);
        }
    }

    /** A fake player for this test, standing at a position, survival mode. */
    public FakePlayer player(String name, BlockPos at) {
        FakePlayer player = FakePlayerFactory.get(this.world,
                new GameProfile(UUID.nameUUIDFromBytes(("selftest:" + name).getBytes()), "[selftest " + name + "]"));
        player.setPosition(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.inventory.clear();
        return player;
    }

    public static boolean isFake(EntityPlayerMP player) {
        return player instanceof FakePlayer;
    }
}
