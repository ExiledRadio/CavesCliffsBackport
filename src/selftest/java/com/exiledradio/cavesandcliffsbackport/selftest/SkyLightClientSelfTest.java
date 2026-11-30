package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.height.HeightContent;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Chunk-sized sky light patches (a bright square of sea floor at night, ice nearly invisible in whole chunks): the
 * client's sky light must match the integrated server's in every chunk the client holds. Creates a Caves &amp; Cliffs
 * world, flies over oceans (frozen first), and compares every client chunk's sky light and height map with the
 * server's chunk once the server has settled.
 *
 * <pre>    ./gradlew runClient -Pclienttest=skylight</pre>
 * {@code -Dcavesandcliffsbackport.clienttest.world=default}: a Default world, for comparison.
 */
public final class SkyLightClientSelfTest {

    private static final String WORLD = "cc_skylight_selftest";
    /** A chunk counts as a patch when this many of its cells differ from the server by 2 or more. */
    private static final int PATCH = 64;

    private final List<String> failures = new ArrayList<String>();
    private int passed;
    private int state;
    private int wait;
    private final boolean defaultWorld = "default".equals(System.getProperty(CavesAndCliffsBackport.MOD_ID + ".clienttest.world"))
            || new java.io.File("selftest-client-world-default").isFile();
    private final List<BlockPos> stops = new ArrayList<BlockPos>();
    private int stop;
    private String stopName = "";
    private double flightX;
    private BlockPos flightEnd;

    public static void start(String mode) {
        MinecraftForge.EVENT_BUS.register(new SkyLightClientSelfTest());
        CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST {} requested", mode);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (this.pending != null && !this.pending.get()) {
            if (++this.pendingTicks > 6000) {
                fail("a task on the integrated server did not run within 5 minutes");
                this.pending = null;
                finish(mc);
            }
            return;
        }
        this.pending = null;
        if (this.state >= 1 && this.state < 99 && mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu) {
            mc.displayGuiScreen(null);
        }
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        try {
            step(mc);
        } catch (Throwable t) {
            CavesAndCliffsBackport.LOGGER.error("CLIENT SELFTEST threw", t);
            fail("threw " + t);
            finish(mc);
        }
    }

    private void step(Minecraft mc) throws Exception {
        switch (this.state) {
            case 0: {
                if (!(mc.currentScreen instanceof GuiMainMenu)) {
                    return;
                }
                mc.gameSettings.pauseOnLostFocus = false;
                if (!this.defaultWorld && !ok(HeightContent.allowed(), "extended height is on")) {
                    finish(mc);
                    return;
                }
                mc.getSaveLoader().deleteWorldDirectory(WORLD);
                net.minecraft.world.WorldType type = this.defaultWorld ? net.minecraft.world.WorldType.DEFAULT : HeightContent.worldType();
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(Long.getLong(CavesAndCliffsBackport.MOD_ID
                        + ".clienttest.seed", 1718L), GameType.CREATIVE, true, false, type));
                this.state = 1;
                return;
            }
            case 1:
                if (mc.world == null || mc.player == null || mc.getIntegratedServer() == null) {
                    return;
                }
                mc.gameSettings.pauseOnLostFocus = false;
                if (!this.defaultWorld) {
                    ok(Heights.isExtended(mc.world), "the client world is extended");
                }
                server(mc, world -> {
                    world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
                    world.setWorldTime(18000);
                    world.getWorldInfo().setCleanWeatherTime(1000000);
                    world.getWorldInfo().setRaining(false);
                    // Oceans, frozen ones first, then any ocean, sampled every 64 blocks out to 2048.
                    BlockPos spawn = world.getSpawnPoint();
                    BlockPos frozen = null;
                    BlockPos ocean = null;
                    BlockPos warm = null;
                    for (int r = 0; r <= 3072 && (frozen == null || ocean == null || warm == null); r += 64) {
                        for (int dx = -r; dx <= r; dx += 64) {
                            for (int dz = -r; dz <= r; dz += 64) {
                                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                                    continue;
                                }
                                BlockPos p = spawn.add(dx, 0, dz);
                                Biome b = world.getBiomeProvider().getBiome(p);
                                String name = String.valueOf(b.getRegistryName());
                                if (frozen == null && name.contains("frozen_ocean")) {
                                    frozen = p;
                                }
                                if (ocean == null && name.contains("ocean") && !name.contains("frozen")) {
                                    ocean = p;
                                }
                                if (warm == null && name.endsWith(":warm_ocean")) {
                                    warm = p;
                                }
                            }
                        }
                    }
                    CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST skylight: spawn {}, frozen ocean {}, ocean {}, warm ocean {}",
                            spawn, frozen, ocean, warm);
                    for (BlockPos p : new BlockPos[] {warm, frozen, ocean}) {
                        if (p != null) {
                            // Fly in as a player does: from 640 blocks west, at sprint-flying speed (state 6).
                            this.stops.add(new BlockPos(p.getX() - 640, 75, p.getZ()));
                            this.stops.add(new BlockPos(p.getX(), 75, p.getZ()));
                        }
                    }
                    if (this.stops.isEmpty()) {
                        this.stops.add(new BlockPos(spawn.getX(), 110, spawn.getZ()));
                    }
                });
                this.wait = 100;
                this.state = 2;
                return;
            case 2: {
                if (this.stop >= this.stops.size()) {
                    this.state = 4;
                    this.wait = 400;
                    return;
                }
                final BlockPos p = this.stops.get(this.stop);
                this.flightEnd = this.stops.get(this.stop + 1);
                this.stop += 2;
                this.stopName = "flight to " + this.flightEnd;
                this.flightX = p.getX() + 0.5;
                server(mc, world -> teleport(world, p.getX() + 0.5, p.getY(), p.getZ() + 0.5));
                this.wait = 200;
                this.state = 6;
                return;
            }
            case 6: {
                // One block a tick (20 blocks a second, creative sprint flight), the chunk edge streaming in.
                this.flightX += 1.0;
                final double x = this.flightX;
                final BlockPos end = this.flightEnd;
                server(mc, world -> {
                    for (EntityPlayerMP pl : world.getMinecraftServer().getPlayerList().getPlayers()) {
                        pl.connection.setPlayerLocation(x, end.getY(), end.getZ() + 0.5, -90F, 30F);
                    }
                });
                if (x >= end.getX()) {
                    this.wait = 300;
                    this.state = 3;
                }
                return;
            }
            case 3:
                compare(mc, this.stopName);
                screenshot(mc, "cc-skylight-" + this.stop);
                // F3+A: every render chunk rebuilt from the world as it is now.
                mc.renderGlobal.loadRenderers();
                this.wait = 200;
                this.state = 5;
                return;
            case 5:
                screenshot(mc, "cc-skylight-" + this.stop + "-reloaded");
                this.state = 2;
                return;
            case 4:
                // Everything again after a long settle.
                compare(mc, "final");
                finish(mc);
                return;
            default:
        }
    }

    /** Sky light and height map of every chunk the client holds, against the server's chunk. */
    private void compare(Minecraft mc, final String what) {
        ChunkProviderClient provider = mc.world.getChunkProvider();
        Map<Long, Chunk> client = new HashMap<Long, Chunk>();
        it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> loaded = ObfuscationReflectionHelper.getPrivateValue(
                ChunkProviderClient.class, provider, "loadedChunks", "field_73236_b");
        for (Chunk c : loaded.values()) {
            if (!c.isEmpty()) {
                client.put(net.minecraft.util.math.ChunkPos.asLong(c.x, c.z), c);
            }
        }
        // The server's copies, taken on its own thread.
        final Map<Long, byte[][]> sky = new HashMap<Long, byte[][]>();
        final Map<Long, int[]> heights = new HashMap<Long, int[]>();
        final List<Long> keys = new ArrayList<Long>(client.keySet());
        runOnServer(mc, world -> {
            for (long k : keys) {
                Chunk s = world.getChunkProvider().getLoadedChunk((int) k, (int) (k >> 32));
                if (s == null || !s.isPopulated()) {
                    continue;
                }
                ExtendedBlockStorage[] st = s.getBlockStorageArray();
                byte[][] copy = new byte[st.length][];
                for (int i = 0; i < st.length; i++) {
                    if (st[i] != Chunk.NULL_BLOCK_STORAGE && !st[i].isEmpty()) {
                        copy[i] = st[i].getSkyLight().getData().clone();
                    }
                }
                sky.put(k, copy);
                heights.put(k, s.getHeightMap().clone());
            }
        });
        int compared = 0;
        int patches = 0;
        int heightDiffs = 0;
        StringBuilder list = new StringBuilder();
        for (Map.Entry<Long, byte[][]> e : sky.entrySet()) {
            Chunk c = client.get(e.getKey());
            ExtendedBlockStorage[] st = c.getBlockStorageArray();
            byte[][] srv = e.getValue();
            int brighter = 0;
            int darker = 0;
            String where = "";
            for (int i = 0; i < Math.min(st.length, srv.length); i++) {
                if (srv[i] == null || st[i] == Chunk.NULL_BLOCK_STORAGE) {
                    continue;
                }
                byte[] cl = st[i].getSkyLight().getData();
                for (int b = 0; b < 2048; b++) {
                    if (cl[b] == srv[i][b]) {
                        continue;
                    }
                    for (int half = 0; half < 2; half++) {
                        int a = (cl[b] >> (half * 4)) & 15;
                        int s = (srv[i][b] >> (half * 4)) & 15;
                        if (a - s >= 2) {
                            brighter++;
                        } else if (s - a >= 2) {
                            darker++;
                        }
                        if (Math.abs(a - s) >= 2 && where.isEmpty()) {
                            int idx = b * 2 + half;
                            where = " first at " + ((c.x << 4) + (idx & 15)) + " " + (st[i].getYLocation() + (idx >> 8))
                                    + " " + ((c.z << 4) + ((idx >> 4) & 15)) + " client " + a + " server " + s;
                        }
                    }
                }
            }
            int[] hc = c.getHeightMap();
            int[] hs = heights.get(e.getKey());
            int hd = 0;
            String hwhere = "";
            for (int i = 0; i < 256; i++) {
                if (hc[i] != hs[i]) {
                    hd++;
                    if (hwhere.isEmpty()) {
                        hwhere = " height at " + ((c.x << 4) + (i & 15)) + " " + ((c.z << 4) + (i >> 4)) + " client " + hc[i] + " server " + hs[i];
                    }
                }
            }
            compared++;
            if (hd > 0) {
                heightDiffs++;
            }
            if (brighter + darker >= PATCH) {
                patches++;
                if (patches <= 40) {
                    list.append("\n  chunk ").append(c.x).append(' ').append(c.z).append(": ").append(brighter)
                            .append(" cells brighter, ").append(darker).append(" darker;").append(where)
                            .append(hd > 0 ? "; " + hd + " height map columns differ;" + hwhere : "");
                }
            }
        }
        CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST skylight {}: {} chunks compared, {} sky light patches, {} with height map differences{}",
                what, compared, patches, heightDiffs, list);
        ok(compared > 100, what + ": compared " + compared + " chunks");
        eq(0, patches, what + ": chunks whose client sky light differs from the server's in " + PATCH + "+ cells" + list);
    }

    private void screenshot(Minecraft mc, String name) {
        server(mc, world -> {
            for (EntityPlayerMP p : world.getMinecraftServer().getPlayerList().getPlayers()) {
                p.connection.setPlayerLocation(p.posX, p.posY, p.posZ, 0F, 60F);
            }
        });
        net.minecraft.util.ScreenShotHelper.saveScreenshot(mc.gameDir, name + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private interface ServerTask {
        void run(WorldServer world);
    }

    private AtomicBoolean pending;
    private int pendingTicks;

    private void server(Minecraft mc, final ServerTask task) {
        final IntegratedServer server = mc.getIntegratedServer();
        final AtomicBoolean done = new AtomicBoolean();
        this.pending = done;
        this.pendingTicks = 0;
        server.addScheduledTask(() -> {
            try {
                task.run(server.getWorld(0));
            } finally {
                done.set(true);
            }
        });
    }

    /** A server task the client thread waits for right here. */
    private static void runOnServer(Minecraft mc, final ServerTask task) {
        final IntegratedServer server = mc.getIntegratedServer();
        try {
            server.addScheduledTask(() -> task.run(server.getWorld(0))).get();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void teleport(WorldServer world, double x, double y, double z) {
        for (EntityPlayerMP p : world.getMinecraftServer().getPlayerList().getPlayers()) {
            p.capabilities.isFlying = true;
            p.sendPlayerAbilities();
            p.connection.setPlayerLocation(x, y, z, 0F, 60F);
        }
    }

    private boolean ok(boolean condition, String what) {
        if (condition) {
            this.passed++;
        } else {
            fail(what);
        }
        return condition;
    }

    private void eq(Object expected, Object actual, String what) {
        ok(expected == null ? actual == null : expected.equals(actual), what + ": expected " + expected + ", got " + actual);
    }

    private void fail(String what) {
        this.failures.add(what);
        CavesAndCliffsBackport.LOGGER.error("CLIENT SELFTEST FAIL {}", what);
    }

    private void finish(Minecraft mc) {
        this.state = 99;
        CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST DONE pass={} fail={}", this.passed, this.failures.size());
        try {
            PrintWriter out = new PrintWriter(new java.io.File(mc.gameDir, "selftest-client-report.txt"), "UTF-8");
            out.println("pass=" + this.passed + " fail=" + this.failures.size());
            for (String f : this.failures) {
                out.println(f);
            }
            out.close();
        } catch (Exception ignored) {
        }
        mc.shutdown();
    }
}
