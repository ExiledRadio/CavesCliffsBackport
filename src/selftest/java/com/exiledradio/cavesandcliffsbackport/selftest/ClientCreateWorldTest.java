package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.settings.client.CreateWorldBiomeWeights;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.height.HeightContent;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code runClient -Pclienttest=createworld}: Backport Core's Biome Weights button on Create New World, in a 1280 x 720
 * window at GUI scale 2 and 3, for Default and Caves &amp; Cliffs worlds, in 1.12.2's layout (More World Options) and
 * the tabbed one (More tab). Each shows the button, overlapping no other button and inside the screen, and saves
 * {@code screenshots/createworld-<layout>-<type>-gui<scale>.png}; pressing it opens Core's settings screen. Log line
 * {@code CREATEWORLD DONE pass= fail=}.
 */
public final class ClientCreateWorldTest {

    private static final int[] SCALES = {2, 3};
    private static final boolean[] TABBED = {false, true};

    private int ticks;
    private int index;
    private int stage;
    private int pass;
    private int fail;
    private GuiCreateWorld screen;
    private String shot;
    private boolean newerLook;
    private String lookVersion;
    private int scale;

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientCreateWorldTest());
        CavesAndCliffsBackport.LOGGER.info("CREATEWORLD registered");
    }

    private void ok(boolean condition, String what) {
        if (condition) {
            pass++;
            CavesAndCliffsBackport.LOGGER.info("CREATEWORLD ok {}", what);
        } else {
            fail++;
            CavesAndCliffsBackport.LOGGER.error("CREATEWORLD FAIL {}", what);
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END && shot != null) {
            Minecraft mc = Minecraft.getMinecraft();
            ScreenShotHelper.saveScreenshot(mc.gameDir, shot, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            CavesAndCliffsBackport.LOGGER.info("CREATEWORLD screenshot {}", shot);
            shot = null;
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || stage == 99) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ticks++;
        try {
            step(mc);
        } catch (Throwable t) {
            CavesAndCliffsBackport.LOGGER.error("CREATEWORLD threw", t);
            fail++;
            finish(mc);
        }
    }

    private void step(Minecraft mc) throws Exception {
        if (stage == 0) {
            if (!(mc.currentScreen instanceof GuiMainMenu) || ticks < 60) {
                return;
            }
            mc.gameSettings.pauseOnLostFocus = false;
            newerLook = CoreConfig.lookAndFeel.newerLook;
            lookVersion = CoreConfig.presentation.lookVersion;
            scale = mc.gameSettings.guiScale;
            Display.setDisplayMode(new DisplayMode(1280, 720));
            Method resize = ReflectionHelper.findMethod(Minecraft.class, "resize", "func_71370_a", int.class, int.class);
            resize.invoke(mc, 1280, 720);
            ok(CreateWorldBiomeWeights.available(), "Caves & Cliffs registered biomes, so the button is offered");
            stage = 1;
            ticks = 0;
            return;
        }
        int cases = SCALES.length * 2 * TABBED.length;
        if (index >= cases) {
            finish(mc);
            return;
        }
        int s = SCALES[index % SCALES.length];
        boolean cc = (index / SCALES.length) % 2 == 1;
        boolean tabbed = TABBED[index / (SCALES.length * 2)];
        String name = (tabbed ? "tabbed" : "classic") + "-" + (cc ? "cavesandcliffs" : "default") + "-gui" + s;
        if (stage == 1) {
            // The tabbed screen is 1.19.4's: ask for 26.3's look (this dev run's newest backport is 1.18).
            CoreConfig.lookAndFeel.newerLook = tabbed;
            CoreConfig.presentation.lookVersion = tabbed ? "26.3" : lookVersion;
            mc.gameSettings.guiScale = s;
            screen = new GuiCreateWorld(new GuiMainMenu());
            WorldType type = cc ? HeightContent.worldType() : WorldType.DEFAULT;
            // A seed, so CreateWorldDefault leaves a Default world Default (it picks Caves & Cliffs for an empty one).
            ReflectionHelper.setPrivateValue(GuiCreateWorld.class, screen, "12345", "worldSeed", "field_146329_I");
            ReflectionHelper.setPrivateValue(GuiCreateWorld.class, screen, type.getId(), "selectedIndex", "field_146331_K");
            ReflectionHelper.setPrivateValue(GuiCreateWorld.class, screen, true, "inMoreWorldOptionsDisplay", "field_146344_y");
            mc.displayGuiScreen(screen);
            stage = 2;
            ticks = 0;
            return;
        }
        if (stage == 2 && ticks >= 5) {
            WorldType shown = WorldType.WORLD_TYPES[ReflectionHelper.<Integer, GuiCreateWorld>getPrivateValue(GuiCreateWorld.class, screen,
                    "selectedIndex", "field_146331_K")];
            ok(shown == (cc ? HeightContent.worldType() : WorldType.DEFAULT), name + ": world type " + shown.getName());
            ok(com.exiledradio.backportcore.presentation.client.CreateWorldTabs.applies(screen) == tabbed, name + ": the "
                    + (tabbed ? "tabbed" : "1.12.2") + " screen");
            if (tabbed) {
                // The More tab: the third tab button along the top.
                GuiButton more = null;
                for (GuiButton b : buttons(screen)) {
                    if (b.getClass().getSimpleName().equals("TabButton") && b.x > (more == null ? -1 : more.x)) {
                        more = b;
                    }
                }
                ok(more != null, name + ": the More tab");
                if (more != null) {
                    click(screen, more);
                }
            }
            stage = 3;
            ticks = 0;
            return;
        }
        if (stage == 3 && ticks >= 10) {
            GuiButton button = null;
            for (GuiButton b : buttons(screen)) {
                if (b instanceof CreateWorldBiomeWeights.BiomeWeightsButton) {
                    button = b;
                }
            }
            ok(button != null && button.visible, name + ": the Biome Weights button shows"
                    + (button == null ? "" : " at " + button.x + "," + button.y + " " + button.width + " wide, screen "
                    + screen.width + "x" + screen.height));
            if (button != null) {
                ok(button.x >= 0 && button.y >= 0 && button.x + button.width <= screen.width && button.y + button.height <= screen.height,
                        name + ": inside the screen");
                StringBuilder hits = new StringBuilder();
                for (GuiButton b : buttons(screen)) {
                    if (b != button && b.visible && b.width > 0 && b.x < button.x + button.width && button.x < b.x + b.width
                            && b.y < button.y + button.height && button.y < b.y + b.height) {
                        hits.append(" [").append(b.displayString).append(" at ").append(b.x).append(',').append(b.y).append(']');
                    }
                }
                ok(hits.length() == 0, name + ": overlaps no other button" + hits);
            }
            shot = "createworld-" + name + ".png";
            stage = 4;
            ticks = 0;
            return;
        }
        if (stage == 4 && ticks >= 3) {
            if (index % SCALES.length == 0 && !cc) {
                // Once per layout: the button opens Core's settings screen, and its Done comes back here.
                for (GuiButton b : buttons(screen)) {
                    if (b instanceof CreateWorldBiomeWeights.BiomeWeightsButton) {
                        click(screen, b);
                    }
                }
                GuiScreen opened = mc.currentScreen;
                ok(opened != null && opened.getClass().getName().equals("com.exiledradio.backportcore.settings.client.SettingsScreen"),
                        name + ": the button opens Core's settings screen (" + (opened == null ? "none" : opened.getClass().getSimpleName()) + ")");
                shot = "createworld-" + name + "-opened.png";
                stage = 5;
                ticks = 0;
                return;
            }
            next();
            return;
        }
        if (stage == 5 && ticks >= 10) {
            next();
        }
    }

    private void next() {
        index++;
        stage = 1;
        ticks = 0;
    }

    private static void click(GuiScreen gui, GuiButton b) throws Exception {
        Method m = ReflectionHelper.findMethod(GuiScreen.class, "mouseClicked", "func_73864_a", int.class, int.class, int.class);
        m.invoke(gui, b.x + b.width / 2, b.y + b.height / 2, 0);
    }

    @SuppressWarnings("unchecked")
    private static List<GuiButton> buttons(GuiScreen gui) {
        return (List<GuiButton>) ReflectionHelper.getPrivateValue(GuiScreen.class, gui, "buttonList", "field_146292_n");
    }

    private void finish(Minecraft mc) {
        stage = 99;
        CoreConfig.lookAndFeel.newerLook = newerLook;
        CoreConfig.presentation.lookVersion = lookVersion;
        mc.gameSettings.guiScale = scale;
        CavesAndCliffsBackport.LOGGER.info("CREATEWORLD DONE pass={} fail={}", pass, fail);
        mc.shutdown();
    }
}
