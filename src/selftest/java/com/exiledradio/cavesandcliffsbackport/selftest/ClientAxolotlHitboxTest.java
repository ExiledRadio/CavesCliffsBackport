package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.axolotl.AxolotlVariant;
import com.exiledradio.cavesandcliffsbackport.axolotl.EntityAxolotl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code runClient -Pclienttest=axhitbox}: the axolotl's F3+B box against its model. A flat creative world with a row of
 * axolotls on land (adult and baby, looking around, lying still, playing dead) and a row in a pool. Each looking axolotl
 * (goals cleared, so it stays put) has its look helper aimed at a point circling it, as a watching or hunting axolotl turns its head, so the 1.12 body
 * helper is exercised as in play. Logs the largest head-body yaw gap each one reached, on both sides (1.17's axolotl,
 * {@code getMaxHeadYRot() = 1}, keeps it small; 1.12's body helper allowed 75 degrees, which the model turns its body by) and saves {@code screenshots/axhitbox-top-N.png} and {@code axhitbox-side-N.png}.
 */
public final class ClientAxolotlHitboxTest {

    private static final String WORLD = "axhitbox";

    private int ticks;
    private int stage;
    private int shots;
    private int pass;
    private int fail;
    private static volatile int bx;
    private static volatile int bz;
    private static volatile double by;
    private static final List<Specimen> SPECIMENS = new ArrayList<Specimen>();
    private static final Field PLAY_DEAD_TICKS;
    /**
     * 1.17's {@code BodyRotationControl} with {@code getMaxHeadYRot() = 1}: the body catches up to within a degree once
     * the head has moved 15 degrees from where it last settled, so a head turning 10 degrees a tick is at most 15 + 10 + 1
     * ahead. 1.12's body helper let it get 75 ahead (the bug).
     */
    private static final float MAX_GAP = 26.0F;
    private final Map<Integer, Float> clientGap = new HashMap<Integer, Float>();

    static {
        try {
            PLAY_DEAD_TICKS = EntityAxolotl.class.getDeclaredField("playDeadTicks");
            PLAY_DEAD_TICKS.setAccessible(true);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    /** One axolotl of the scene, on the server. */
    static final class Specimen {
        final String name;
        final EntityAxolotl entity;
        final boolean looking;
        final boolean dead;
        float maxGap;

        Specimen(String name, EntityAxolotl entity, boolean looking, boolean dead) {
            this.name = name;
            this.entity = entity;
            this.looking = looking;
            this.dead = dead;
        }
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientAxolotlHitboxTest());
        CavesAndCliffsBackport.LOGGER.info("AXHITBOX registered");
    }

    private void ok(boolean condition, String what) {
        if (condition) {
            pass++;
        } else {
            fail++;
            CavesAndCliffsBackport.LOGGER.error("AXHITBOX FAIL {}", what);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        synchronized (SPECIMENS) {
            for (Specimen s : SPECIMENS) {
                EntityAxolotl a = s.entity;
                if (a.isDead) {
                    continue;
                }
                a.setAir(6000);
                if (s.dead) {
                    try {
                        PLAY_DEAD_TICKS.setInt(a, 200);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }
                if (s.looking) {
                    // A point three blocks out, going round once every 100 ticks: the head follows it at 10 degrees a tick.
                    double angle = (a.ticksExisted + a.getEntityId() * 17) * (Math.PI * 2.0D / 100.0D);
                    a.getLookHelper().setLookPosition(a.posX + Math.cos(angle) * 3.0D, a.posY + 0.3D, a.posZ + Math.sin(angle) * 3.0D,
                            10.0F, (float) a.getVerticalFaceSpeed());
                }
                if (a.ticksExisted > 40) {
                    float gap = Math.abs(MathHelper.wrapDegrees(a.rotationYawHead - a.renderYawOffset));
                    s.maxGap = Math.max(s.maxGap, gap);
                }
            }
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        try {
            step(mc);
        } catch (Throwable t) {
            CavesAndCliffsBackport.LOGGER.error("AXHITBOX threw", t);
            fail++;
            finish(mc);
        }
    }

    private void step(Minecraft mc) throws Exception {
        ticks++;
        switch (stage) {
            case 0:
                if (mc.currentScreen instanceof GuiMainMenu && ticks > 100) {
                    mc.gameSettings.pauseOnLostFocus = false;
                    FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                    WorldSettings settings = new WorldSettings(1L, GameType.CREATIVE, false, false, WorldType.FLAT);
                    mc.launchIntegratedServer(WORLD, WORLD, settings);
                    next();
                }
                break;
            case 1:
                if (mc.player != null && mc.world != null && mc.getIntegratedServer() != null && ticks > 60) {
                    spawn(mc.getIntegratedServer());
                    next();
                }
                break;
            case 2:
                if (ticks > 80) {
                    mc.gameSettings.hideGUI = true;
                    mc.getRenderManager().setDebugBoundingBox(true);
                    next();
                }
                break;
            case 3:
                for (Object o : mc.world.loadedEntityList) {
                    if (o instanceof EntityAxolotl) {
                        EntityAxolotl a = (EntityAxolotl) o;
                        float gap = Math.abs(MathHelper.wrapDegrees(a.rotationYawHead - a.renderYawOffset));
                        Float was = clientGap.get(a.getEntityId());
                        clientGap.put(a.getEntityId(), was == null ? gap : Math.max(was, gap));
                    }
                }
                // Top view, then a low view from the south, three times each at different points of the look circle.
                camera(mc, shots % 2 == 0);
                if (ticks > 12) {
                    shot(mc, "axhitbox-" + (shots % 2 == 0 ? "top-" : "side-") + (shots / 2) + ".png");
                    shots++;
                    ticks = 0;
                    if (shots == 6) {
                        next();
                    }
                }
                break;
            case 4:
                synchronized (SPECIMENS) {
                    for (Specimen s : SPECIMENS) {
                        CavesAndCliffsBackport.LOGGER.info("AXHITBOX {} largest head-body yaw gap {} deg", s.name, s.maxGap);
                        if (s.looking) {
                            ok(s.maxGap <= MAX_GAP, s.name + " keeps its body near its head, as 1.17 (got " + s.maxGap + ")");
                        }
                    }
                    for (Map.Entry<Integer, Float> e : clientGap.entrySet()) {
                        CavesAndCliffsBackport.LOGGER.info("AXHITBOX client axolotl {} largest head-body yaw gap {} deg", e.getKey(), e.getValue());
                        ok(e.getValue() <= MAX_GAP, "client axolotl " + e.getKey() + " keeps its body near its head (got " + e.getValue() + ")");
                    }
                    ok(clientGap.size() == 9, "nine axolotls on the client: " + clientGap.size());
                    ok(SPECIMENS.size() == 9, "nine axolotls in the scene: " + SPECIMENS.size());
                }
                finish(mc);
                break;
            default:
                break;
        }
    }

    /** Puts the client player at the camera spot each tick (both sides, so the server does not pull it back). */
    private static void camera(Minecraft mc, boolean top) {
        EntityPlayerSP p = mc.player;
        double x = bx + 0.5D;
        double y = top ? by + 7.5D : by + 1.4D;
        double z = top ? bz + 4.5D : bz - 2.5D;
        float pitch = top ? 90.0F : 22.0F;
        p.capabilities.isFlying = true;
        p.setLocationAndAngles(x, y, z, 0.0F, pitch);
        p.prevRotationYaw = p.rotationYaw;
        p.prevRotationPitch = p.rotationPitch;
        p.motionX = p.motionY = p.motionZ = 0.0D;
        final IntegratedServer server = mc.getIntegratedServer();
        final double fx = x;
        final double fy = y;
        final double fz = z;
        final float fp = pitch;
        server.addScheduledTask(new Runnable() {
            @Override
            public void run() {
                EntityPlayerMP sp = server.getPlayerList().getPlayers().get(0);
                sp.capabilities.isFlying = true;
                sp.setPositionAndRotation(fx, fy, fz, 0.0F, fp);
            }
        });
    }

    private void next() {
        stage++;
        ticks = 0;
    }

    private void shot(Minecraft mc, String name) {
        ScreenShotHelper.saveScreenshot(mc.gameDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        CavesAndCliffsBackport.LOGGER.info("AXHITBOX shot {}", name);
        for (Object o : mc.world.loadedEntityList) {
            if (o instanceof EntityAxolotl) {
                EntityAxolotl a = (EntityAxolotl) o;
                CavesAndCliffsBackport.LOGGER.info("AXHITBOX   client {} {} x={} z={} yaw={} body={} head={} pitch={} model body={},{},{} inWater={} onGround={}",
                        a.getVariant().name, a.isChild() ? "baby" : "adult", a.posX - bx, a.posZ - bz, a.rotationYaw, a.renderYawOffset,
                        a.rotationYawHead, a.rotationPitch, a.modelRotations[0], a.modelRotations[1], a.modelRotations[2], a.isInWater(), a.onGround);
            }
        }
        ok(new File(mc.gameDir, "screenshots/" + name).isFile(), "saved " + name);
    }

    private void finish(Minecraft mc) {
        stage = 99;
        CavesAndCliffsBackport.LOGGER.info("AXHITBOX DONE pass={} fail={}", pass, fail);
        mc.shutdown();
    }

    /** On the server thread: the pool and the nine axolotls, all facing west (-x). */
    private static void spawn(final IntegratedServer server) {
        server.addScheduledTask(new Runnable() {
            @Override
            public void run() {
                WorldServer w = server.getWorld(0);
                EntityPlayerMP player = server.getPlayerList().getPlayers().get(0);
                bx = MathHelper.floor(player.posX);
                bz = MathHelper.floor(player.posZ);
                by = player.posY;
                int ground = MathHelper.floor(by) - 1;
                player.capabilities.isFlying = true;
                w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
                w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
                w.setWorldTime(6000L);
                // A pool three deep, x -5..5, z 5..7, its surface level with the ground.
                for (int x = -5; x <= 5; x++) {
                    for (int z = 5; z <= 7; z++) {
                        for (int y = ground - 2; y <= ground; y++) {
                            w.setBlockState(new BlockPos(bx + x, y, bz + z), Blocks.WATER.getDefaultState(), 2);
                        }
                    }
                }
                synchronized (SPECIMENS) {
                    SPECIMENS.clear();
                    add(w, "land adult still", false, false, false, -4, by, 2);
                    add(w, "land adult looking", false, true, false, -2, by, 2);
                    add(w, "land baby looking", true, true, false, 0, by, 2);
                    add(w, "land adult playing dead", false, false, true, 2, by, 2);
                    add(w, "land baby playing dead", true, false, true, 4, by, 2);
                    add(w, "water adult still", false, false, false, -3, ground - 1.5D, 6);
                    add(w, "water adult looking", false, true, false, 0, ground - 1.5D, 6);
                    add(w, "water baby looking", true, true, false, 3, ground - 1.5D, 6);
                    add(w, "land adult looking 2", false, true, false, -4, by, 4);
                }
            }
        });
    }

    private static void add(WorldServer w, String name, boolean baby, boolean looking, boolean dead, int x, double y, int z) {
        EntityAxolotl a = new EntityAxolotl(w);
        a.setVariant(AxolotlVariant.values()[SPECIMENS.size() % AxolotlVariant.values().length]);
        if (baby) {
            a.setGrowingAge(-24000);
        }
        // No goals, so it stays where it is put; still a real mob (it falls, lands, and its client copy learns onGround).
        a.tasks.taskEntries.clear();
        a.targetTasks.taskEntries.clear();
        a.setLocationAndAngles(bx + x + 0.5D, y, bz + z + 0.5D, 90.0F, 0.0F);
        a.rotationYawHead = 90.0F;
        a.renderYawOffset = 90.0F;
        a.enablePersistence();
        a.setPlayingDead(dead);
        w.spawnEntity(a);
        SPECIMENS.add(new Specimen(name, a, looking, dead));
    }
}
