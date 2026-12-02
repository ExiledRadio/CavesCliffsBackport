package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.height.HeightContent;
import com.exiledradio.cavesandcliffsbackport.height.HeightHooks;
import com.exiledradio.cavesandcliffsbackport.upgrade.LoadChanges;
import com.exiledradio.cavesandcliffsbackport.upgrade.UpgradeCommand;
import com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade;
import com.exiledradio.cavesandcliffsbackport.upgrade.client.LoadWarningClient;
import com.exiledradio.cavesandcliffsbackport.upgrade.client.LoadWarningScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiListWorldSelection;
import net.minecraft.client.gui.GuiListWorldSelectionEntry;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiWorldSelection;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code runClient -Pclienttest=loadwarning}: the world list's warning ({@link LoadWarningScreen}) in a real client.
 * Fixture worlds in {@code saves}: an old 0-255 Default world, a Caves &amp; Cliffs world, an upgraded world and an old
 * world with "don't show this again". Only the old world asks; Back leaves it byte for byte as it was; Continue with the
 * box ticked opens it upgraded, zipped into {@code backups} first, and it would not ask again. Saves
 * {@code screenshots/loadwarning.png}, then quits. Log line {@code LOADWARNING DONE pass= fail=}.
 */
public final class ClientLoadWarningTest {

    private static final String OLD = "lw-old";
    private static final String CC = "lw-cc";
    private static final String UPGRADED = "lw-upgraded";
    private static final String DONT = "lw-dontshow";

    private int ticks;
    private int stage;
    private int pass;
    private int fail;
    private Map<String, String> before;

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientLoadWarningTest());
        CavesAndCliffsBackport.LOGGER.info("LOADWARNING registered");
    }

    private void ok(boolean condition, String what) {
        if (condition) {
            pass++;
        } else {
            fail++;
            CavesAndCliffsBackport.LOGGER.error("LOADWARNING FAIL {}", what);
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || stage == 99) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        try {
            step(mc);
        } catch (Throwable t) {
            CavesAndCliffsBackport.LOGGER.error("LOADWARNING threw", t);
            fail++;
            finish(mc);
        }
    }

    private void step(Minecraft mc) throws Exception {
        ticks++;
        File saves = new File(mc.gameDir, "saves");
        switch (stage) {
            case 0:
                if (mc.currentScreen instanceof GuiMainMenu && ticks > 100) {
                    mc.gameSettings.pauseOnLostFocus = false;
                    ok(ModConfig.height.upgradeOldWorlds, "height.upgradeOldWorlds is on (the default)");
                    for (File f : backups(mc)) {
                        f.delete();
                    }
                    world(saves, OLD, WorldType.DEFAULT, 0, false);
                    world(saves, CC, HeightContent.worldType(), -64, false);
                    world(saves, UPGRADED, WorldType.DEFAULT, 0, true);
                    world(saves, DONT, WorldType.DEFAULT, 0, false);
                    LoadChanges.setDontShow(new File(saves, DONT));
                    mc.displayGuiScreen(new GuiWorldSelection(mc.currentScreen));
                    next();
                }
                break;
            case 1:
                if (ticks > 10) {
                    LoadWarningClient.Entry old = entry(mc, OLD);
                    ok(old != null && entry(mc, CC) != null && entry(mc, UPGRADED) != null && entry(mc, DONT) != null,
                            "the world list's entries are the asking kind: swapped " + LoadWarningClient.swapped
                            + ", screen " + mc.currentScreen + ", entries " + describeEntries(mc));
                    if (old == null) {
                        finish(mc);
                        return;
                    }
                    ok(old.asks(), "an old Default world asks: " + old.changes());
                    ok(old.changes().contains(LoadChanges.UPGRADE), "and says it is upgraded");
                    ok(!entry(mc, CC).asks(), "a Caves & Cliffs world does not ask: " + entry(mc, CC).changes());
                    ok(!entry(mc, UPGRADED).asks(), "an upgraded world does not ask: " + entry(mc, UPGRADED).changes());
                    ok(!entry(mc, DONT).changes().isEmpty() && !entry(mc, DONT).asks(),
                            "an old world with \"don't show this again\" would change but does not ask");
                    before = snapshot(new File(saves, OLD));
                    old.joinWorld();
                    ok(mc.currentScreen instanceof LoadWarningScreen, "joining the old world shows the warning: " + mc.currentScreen);
                    next();
                }
                break;
            case 2:
                if (ticks > 20) {
                    shot(mc, "loadwarning.png");
                    ok(mc.currentScreen instanceof LoadWarningScreen, "the warning stays up");
                    ((LoadWarningScreen) mc.currentScreen).back();
                    ok(mc.currentScreen instanceof GuiWorldSelection, "Back returns to the world list: " + mc.currentScreen);
                    ok(mc.world == null && mc.getIntegratedServer() == null, "Back opens nothing");
                    ok(before.equals(snapshot(new File(saves, OLD))), "Back leaves the world's files as they were");
                    ok(backups(mc).isEmpty(), "Back makes no backup");
                    next();
                }
                break;
            case 3:
                if (ticks > 10) {
                    LoadWarningClient.Entry old = entry(mc, OLD);
                    old.joinWorld();
                    ok(mc.currentScreen instanceof LoadWarningScreen, "the warning asks again after Back");
                    LoadWarningScreen screen = (LoadWarningScreen) mc.currentScreen;
                    screen.setDontShow(true);
                    screen.proceed();
                    next();
                }
                break;
            case 4:
                if (mc.player != null && mc.world != null && mc.getIntegratedServer() != null && ticks > 60) {
                    File dir = new File(saves, OLD);
                    NBTTagCompound state = read(new File(new File(dir, "data"), WorldUpgrade.FILE));
                    ok(state != null && "upgraded".equals(state.getString("State")), "Continue upgraded the world: " + state);
                    NBTTagCompound height = read(new File(new File(dir, "data"), HeightHooks.DATA_FILE));
                    ok(height != null && height.getInteger("MinY") == -64, "it runs from y -64 now: " + height);
                    ok(mc.world.getHeight() >= 384 || height != null && height.getInteger("MinY") == -64,
                            "the client world is extended");
                    List<File> zips = backups(mc);
                    ok(zips.size() == 1, "the whole world was zipped into backups first: " + zips);
                    ok(LoadChanges.backup(dir) != null && new File(LoadChanges.backup(dir)).isFile(),
                            "the world remembers its backup: " + LoadChanges.backup(dir));
                    ok(new File(dir, UpgradeCommand.BACKUP).isFile(), "level.dat was backed up too");
                    ok(LoadChanges.dontShow(dir), "\"don't show this again\" is kept in the world");
                    WorldInfo now = mc.getSaveLoader().getWorldInfo(OLD);
                    ok(now != null && LoadChanges.describe(dir, now).isEmpty(),
                            "the upgraded world would not ask again: " + (now == null ? null : LoadChanges.describe(dir, now)));
                    finish(mc);
                }
                break;
            default:
                break;
        }
    }

    private void next() {
        stage++;
        ticks = 0;
    }

    private static LoadWarningClient.Entry entry(Minecraft mc, String name) {
        if (!(mc.currentScreen instanceof GuiWorldSelection)) {
            return null;
        }
        GuiListWorldSelection list = ReflectionHelper.getPrivateValue(GuiWorldSelection.class,
                (GuiWorldSelection) mc.currentScreen, "selectionList", "field_184866_u");
        List<GuiListWorldSelectionEntry> entries = ReflectionHelper.getPrivateValue(GuiListWorldSelection.class, list,
                "entries", "field_186799_w");
        for (GuiListWorldSelectionEntry e : entries) {
            if (e instanceof LoadWarningClient.Entry && name.equals(((LoadWarningClient.Entry) e).fileName())) {
                return (LoadWarningClient.Entry) e;
            }
        }
        return null;
    }

    private static String describeEntries(Minecraft mc) {
        if (!(mc.currentScreen instanceof GuiWorldSelection)) {
            return "-";
        }
        GuiListWorldSelection list = ReflectionHelper.getPrivateValue(GuiWorldSelection.class,
                (GuiWorldSelection) mc.currentScreen, "selectionList", "field_184866_u");
        List<GuiListWorldSelectionEntry> entries = ReflectionHelper.getPrivateValue(GuiListWorldSelection.class, list,
                "entries", "field_186799_w");
        StringBuilder b = new StringBuilder();
        for (GuiListWorldSelectionEntry e : entries) {
            b.append(e.getClass().getSimpleName()).append(e instanceof LoadWarningClient.Entry
                    ? ":" + ((LoadWarningClient.Entry) e).fileName() : "").append(' ');
        }
        return b.toString();
    }

    /** A world folder from before: level.dat, an (empty) region file and the height file every world C&C opened has. */
    private static void world(File saves, String name, WorldType type, int minY, boolean upgraded) throws IOException {
        File dir = new File(saves, name);
        FileUtils.deleteDirectory(dir);
        new File(dir, "region").mkdirs();
        new File(dir, "data").mkdirs();
        Files.write(new File(new File(dir, "region"), "r.0.0.mca").toPath(), new byte[8192]);
        WorldInfo info = new WorldInfo(new WorldSettings(name.hashCode(), GameType.CREATIVE, true, false, type), name);
        info.setSaveVersion(19133); // Anvil: the world list skips other versions
        NBTTagCompound level = new NBTTagCompound();
        level.setTag("Data", info.cloneNBTCompound(null));
        write(new File(dir, "level.dat"), level);
        NBTTagCompound height = new NBTTagCompound();
        height.setInteger("MinY", minY);
        height.setInteger("MaxY", minY == 0 ? 256 : 320);
        write(new File(new File(dir, "data"), HeightHooks.DATA_FILE), height);
        if (upgraded) {
            NBTTagCompound state = new NBTTagCompound();
            state.setString("State", "upgraded");
            write(new File(new File(dir, "data"), WorldUpgrade.FILE), state);
        }
    }

    private static Map<String, String> snapshot(File dir) throws IOException {
        Map<String, String> m = new TreeMap<String, String>();
        for (File f : FileUtils.listFiles(dir, null, true)) {
            m.put(dir.toPath().relativize(f.toPath()).toString(), f.length() + "/" + f.lastModified() + "/"
                    + java.util.Arrays.hashCode(Files.readAllBytes(f.toPath())));
        }
        return m;
    }

    private static List<File> backups(Minecraft mc) {
        List<File> out = new java.util.ArrayList<File>();
        File[] files = new File(mc.gameDir, "backups").listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.getName().endsWith("_" + OLD + ".zip")) {
                    out.add(f);
                }
            }
        }
        return out;
    }

    private static void write(File f, NBTTagCompound tag) throws IOException {
        try (FileOutputStream out = new FileOutputStream(f)) {
            CompressedStreamTools.writeCompressed(tag, out);
        }
    }

    private static NBTTagCompound read(File f) throws IOException {
        if (!f.isFile()) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(f)) {
            return CompressedStreamTools.readCompressed(in);
        }
    }

    private void shot(Minecraft mc, String name) {
        ScreenShotHelper.saveScreenshot(mc.gameDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        ok(new File(mc.gameDir, "screenshots/" + name).isFile(), "saved " + name);
    }

    private void finish(Minecraft mc) {
        stage = 99;
        CavesAndCliffsBackport.LOGGER.info("LOADWARNING DONE pass={} fail={}", pass, fail);
        mc.shutdown();
    }
}
