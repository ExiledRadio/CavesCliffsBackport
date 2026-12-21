package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.deepslate.DeepslateContent;
import com.exiledradio.cavesandcliffsbackport.lush.LushContent;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What a player of an RLCraft (OTG) world below y 0 sees, on a real client that leaves the mouse alone ({@link HandsOff}):
 * <ul>
 *   <li>under water in a lit pool at y 70, 20, -10, -40 and -60: a screenshot each, the screen's mean brightness and
 *   the fog color Update Aquatic gives (black below 0 was the report);</li>
 *   <li>bone meal used from the client on moss on a deepslate floor, and on moss one block above a deepslate floor, at
 *   y 70 and -40: the moss counted and shot from above;</li>
 *   <li>other mods' ores (NuclearCraft's, in {@code eclipse/mods}) in the chunks around the player: counted below 0 and
 *   at 0-63, then the rock of a 32 x 32 area cut away below y 8 and shot (an x-ray).</li>
 * </ul>
 * {@code ./gradlew runClient -Pclienttest=deep -Pclienttestworld=OTG}; logs {@code DEEP ...} lines and
 * {@code CLIENT SELFTEST DONE}, shots in {@code eclipse/screenshots/deep-*.png}, then quits.
 */
public final class ClientDeepTest {

    private static final String WORLD = "deeptest" + System.currentTimeMillis() % 100000;

    private final List<Runnable> steps = new ArrayList<Runnable>();
    private int step = -1;
    private int wait;
    private String shot;
    private float fogR = -1, fogG, fogB;
    private BlockPos base;

    public static void start() {
        HandsOff.start();
        MinecraftForge.EVENT_BUS.register(new ClientDeepTest());
        CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST deep requested, world {}", WORLD);
    }

    private static void log(String s, Object... a) {
        CavesAndCliffsBackport.LOGGER.info("DEEP " + s, a);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void fog(EntityViewRenderEvent.FogColors e) {
        this.fogR = e.getRed();
        this.fogG = e.getGreen();
        this.fogB = e.getBlue();
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END && this.shot != null) {
            Minecraft mc = Minecraft.getMinecraft();
            ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            log("shot {} at {} {} {}, fog color {} {} {}", this.shot, Math.round(mc.player.posX), Math.round(mc.player.posY),
                    Math.round(mc.player.posZ), this.fogR, this.fogG, this.fogB);
            this.shot = null;
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot != null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        try {
            if (this.step < 0) {
                if (mc.currentScreen instanceof GuiMainMenu) {
                    mc.gameSettings.pauseOnLostFocus = false;
                    String type = System.getProperty(CavesAndCliffsBackport.MOD_ID + ".clienttest.world", "cavesandcliffs");
                    if (type.startsWith("save:")) { // a world another program made (an OTG world from a dedicated server)
                        log("opening the save {}", type.substring(5));
                        mc.launchIntegratedServer(type.substring(5), type.substring(5), null);
                        this.step = 0;
                        this.wait = 0;
                        plan();
                        return;
                    }
                    WorldType t = WorldType.byName(type);
                    log("making a world of type {} ({})", type, t == null ? "none" : t.getName());
                    mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(1144L, GameType.CREATIVE, true, false,
                            t == null ? WorldType.DEFAULT : t).enableCommands());
                    this.step = 0;
                    this.wait = 0;
                    plan();
                }
                return;
            }
            if (mc.player == null || mc.getIntegratedServer() == null || mc.getIntegratedServer().getPlayerList().getPlayers().isEmpty()) {
                return;
            }
            if (mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu) { // the window is not in front: no pause
                mc.displayGuiScreen(null);
            }
            if (this.wait > 0) {
                this.wait--;
                return;
            }
            if (this.step >= this.steps.size()) {
                log("CLIENT SELFTEST DONE");
                CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST DONE pass=1 fail=0");
                mc.shutdown();
                this.step = Integer.MIN_VALUE / 2;
                return;
            }
            this.steps.get(this.step++).run();
        } catch (Throwable t) {
            CavesAndCliffsBackport.LOGGER.error("DEEP failed at step " + this.step, t);
            CavesAndCliffsBackport.LOGGER.info("CLIENT SELFTEST DONE pass=0 fail=1");
            mc.shutdown();
            this.step = Integer.MIN_VALUE / 2;
        }
    }

    private static MinecraftServer server() {
        return Minecraft.getMinecraft().getIntegratedServer();
    }

    private static EntityPlayerMP player() {
        return server().getPlayerList().getPlayers().get(0);
    }

    private static WorldServer world() {
        return server().getWorld(0);
    }

    /** Runs on the server thread and waits for it. */
    private static void onServer(Runnable r) {
        try {
            server().addScheduledTask(r).get();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void then(int ticks, Runnable r) {
        this.steps.add(() -> {
            r.run();
            this.wait = ticks;
        });
    }

    private void plan() {
        Minecraft mc = Minecraft.getMinecraft();
        then(300, () -> {
            mc.gameSettings.hideGUI = true;
            mc.gameSettings.renderDistanceChunks = 8;
            onServer(() -> {
                EntityPlayerMP p = player();
                this.base = new BlockPos(Math.floor(p.posX) + 200, 0, Math.floor(p.posZ));
                p.capabilities.isFlying = true;
                p.sendPlayerAbilities();
                p.setPositionAndUpdate(this.base.getX() + 0.5, 80, this.base.getZ() + 0.5);
                log("world bottom {}, base {}", world().getHeight(), this.base);
            });
        });
        // Under water at five heights.
        for (int y : new int[] {70, 20, -10, -40, -60}) {
            final int fy = y;
            then(60, () -> onServer(() -> pool(fy)));
            this.steps.add(() -> {
                this.shot = "deep-water-y" + fy;
                this.wait = 5;
            });
        }
        // Moss, bone meal from the client, on a flat deepslate floor and from one block above it.
        for (int y : new int[] {70, -40}) {
            for (boolean step : new boolean[] {false, true}) {
                final int fy = y;
                final boolean fs = step;
                final BlockPos[] moss = new BlockPos[1];
                then(40, () -> onServer(() -> moss[0] = mossFloor(fy, fs)));
                for (int i = 0; i < 6; i++) {
                    then(6, () -> log("bone meal on {}: {}", moss[0], mc.playerController.processRightClickBlock(mc.player, mc.world,
                            moss[0], EnumFacing.UP, new Vec3d(moss[0]).add(0.5, 1, 0.5), EnumHand.MAIN_HAND)));
                }
                then(20, () -> onServer(() -> {
                    int n = 0;
                    for (int dx = -5; dx <= 5; dx++) {
                        for (int dz = -5; dz <= 5; dz++) {
                            for (int dy = -2; dy <= 1; dy++) {
                                if (world().getBlockState(moss[0].add(dx, dy, dz)).getBlock() == LushContent.moss) {
                                    n++;
                                }
                            }
                        }
                    }
                    log("moss at y {} {}: {} moss blocks after 6 bone meal", fy, fs ? "(floor one lower)" : "(flat floor)", n);
                }));
                this.steps.add(() -> {
                    this.shot = "deep-moss-y" + fy + (fs ? "-step" : "-flat");
                    this.wait = 5;
                });
            }
        }
        // Other mods' ores in the chunks the player has made.
        then(10, () -> onServer(() -> {
            player().setPositionAndUpdate(this.base.getX() + 0.5, 90, this.base.getZ() - 300 + 0.5);
        }));
        then(400, () -> {
        });
        then(10, () -> onServer(this::ores));
        then(80, () -> onServer(() -> {
            EntityPlayerMP p = player();
            p.addPotionEffect(new PotionEffect(MobEffects.NIGHT_VISION, 20 * 600, 0, false, false));
            BlockPos c = new BlockPos(this.base.getX(), 0, this.base.getZ() - 300);
            p.connection.setPlayerLocation(c.getX() - 13.5, -20, c.getZ() + 0.5, -90, 20);
        }));
        this.steps.add(() -> {
            this.shot = "deep-ores-xray";
            this.wait = 5;
        });
        then(10, () -> onServer(() -> {
            BlockPos c = new BlockPos(this.base.getX(), 0, this.base.getZ() - 300);
            player().connection.setPlayerLocation(c.getX() + 0.5, 30, c.getZ() + 0.5, 0, 90);
        }));
        then(60, () -> {
        });
        this.steps.add(() -> {
            this.shot = "deep-ores-xray-above";
            this.wait = 5;
        });
    }

    /** A 9 wide, 52 long stone-walled pool, its floor sea lanterns, at y, the player in its middle looking across. */
    private void pool(int y) {
        WorldServer w = world();
        BlockPos o = this.base.add(0, y, 0);
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 48; dz++) {
                for (int dy = -1; dy <= 7; dy++) {
                    boolean shell = Math.abs(dx) == 5 || dz == -5 || dz == 48 || dy == -1 || dy == 7;
                    IBlockState s = dy == -1 ? Blocks.SEA_LANTERN.getDefaultState() : shell ? Blocks.STONE.getDefaultState()
                            : Blocks.WATER.getDefaultState();
                    w.setBlockState(o.add(dx, dy, dz), s, 2);
                }
            }
        }
        player().connection.setPlayerLocation(o.getX() + 0.5, y + 2, o.getZ() - 2.5, 0, 15);
        log("pool at y {}: eye in {}", y, w.getBlockState(o.add(0, 3, -3)).getBlock().getRegistryName());
    }

    /** A deepslate floor (flat, or one lower than the moss) in an 11 x 11 room at y; returns the moss block. */
    private BlockPos mossFloor(int y, boolean step) {
        WorldServer w = world();
        Block deep = DeepslateContent.host();
        BlockPos o = this.base.add(40, y, 0);
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                for (int dy = -2; dy <= 8; dy++) {
                    boolean wall = Math.abs(dx) == 7 || Math.abs(dz) == 7 || dy == 8;
                    IBlockState s;
                    if (dy == 8 && dx == 0 && dz == 0) {
                        s = Blocks.SEA_LANTERN.getDefaultState();
                    } else if (wall || dy == -2) {
                        s = Blocks.STONE.getDefaultState();
                    } else if (dy == -1) {
                        s = deep.getDefaultState();
                    } else if (dy == 0 && dx == 0 && dz == 0) {
                        s = step ? deep.getDefaultState() : LushContent.moss.getDefaultState();
                    } else if (dy == 1 && dx == 0 && dz == 0 && step) {
                        s = LushContent.moss.getDefaultState();
                    } else {
                        s = Blocks.AIR.getDefaultState();
                    }
                    w.setBlockState(o.add(dx, dy, dz), s, 2);
                }
            }
        }
        EntityPlayerMP p = player();
        p.addPotionEffect(new PotionEffect(MobEffects.NIGHT_VISION, 20 * 600, 0, false, false));
        p.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.DYE, 64, 15));
        p.inventoryContainer.detectAndSendChanges();
        p.connection.setPlayerLocation(o.getX() + 0.5, y + 5, o.getZ() - 3.5, 0, 55);
        BlockPos moss = o.add(0, step ? 1 : 0, 0);
        log("moss room at y {} {}: {} on {}", y, step ? "step" : "flat", w.getBlockState(moss).getBlock().getRegistryName(),
                w.getBlockState(moss.down()).getBlock().getRegistryName());
        return moss;
    }

    /** Counts other mods' ores below 0 and at 0-63 around the player, then cuts the rock away to show them. */
    private void ores() {
        WorldServer w = world();
        BlockPos c = new BlockPos(this.base.getX(), 0, this.base.getZ() - 300);
        Map<String, int[]> seen = new TreeMap<String, int[]>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = c.getX() - 64; x < c.getX() + 64; x++) {
            for (int z = c.getZ() - 64; z < c.getZ() + 64; z++) {
                if (!w.isBlockLoaded(m.setPos(x, 0, z))) {
                    continue;
                }
                for (int y = -64; y < 64; y++) {
                    IBlockState s = w.getBlockState(m.setPos(x, y, z));
                    String n = String.valueOf(s.getBlock().getRegistryName());
                    if (n.startsWith("minecraft:") || !(n.contains("ore") || n.contains("deepslate_"))) {
                        continue;
                    }
                    String k = n + "/" + s.getBlock().getMetaFromState(s);
                    int[] a = seen.computeIfAbsent(k, q -> new int[2]);
                    a[y < 0 ? 0 : 1]++;
                }
            }
        }
        int low = 0, high = 0;
        for (Map.Entry<String, int[]> e : seen.entrySet()) {
            log("ore {}: {} below 0, {} at 0-63", e.getKey(), e.getValue()[0], e.getValue()[1]);
            low += e.getValue()[0];
            high += e.getValue()[1];
        }
        log("ores of other mods (and their deepslate forms) in 128 x 128 around {}: {} below 0, {} at 0-63", c, low, high);
        // The x-ray: everything but ore cut away in 32 x 32 from y -64 to 8.
        int kept = 0;
        for (int x = c.getX() - 16; x < c.getX() + 16; x++) {
            for (int z = c.getZ() - 16; z < c.getZ() + 16; z++) {
                for (int y = -63; y <= 8; y++) {
                    IBlockState s = w.getBlockState(m.setPos(x, y, z));
                    String n = String.valueOf(s.getBlock().getRegistryName());
                    if (n.contains("ore") || s.getBlock() == Blocks.BEDROCK) {
                        kept++;
                        continue;
                    }
                    w.setBlockState(m, Blocks.AIR.getDefaultState(), 2);
                }
            }
        }
        log("x-ray area around {}: {} ore blocks kept", c, kept);
    }
}
