package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.backportcore.datapack.NewWorldPacks;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.client.DataPackScreen;
import com.exiledradio.backportcore.datapack.client.NewWorldPacksClient;
import com.exiledradio.backportcore.worldgen.pack.host.PackDimension;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.client.CustomizeWorldScreen;
import com.exiledradio.cavesandcliffsbackport.height.HeightContent;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * {@code runClient -Pclienttest=customize} with Terralith and other packs in {@code eclipse/customize-packs/}: the Data Pack Biomes
 * section of the Customize screen, through its own clicks. Cancel keeps nothing, Done and the Data Packs button keep the
 * switches, and the world made has Terralith's biomes and the preset. Log line {@code CUSTOMIZE DONE pass= fail=}.
 */
public final class ClientCustomizeTest {

    /** {@code -Pclienttestworld=}: terralith (its own Overworld), or geophilic (only changes biomes: the preset counts). */
    private static final String PACK = System.getProperty(CavesAndCliffsBackport.MOD_ID + ".clienttest.world", "terralith");

    private int ticks;
    private int stage;
    private int pass;
    private int fail;
    private GuiCreateWorld create;
    private NewWorldPacks packs;
    private String first;
    private String shot;

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientCustomizeTest());
    }

    private void ok(boolean condition, String what) {
        if (condition) {
            pass++;
            CavesAndCliffsBackport.LOGGER.info("CUSTOMIZE ok {}", what);
        } else {
            fail++;
            CavesAndCliffsBackport.LOGGER.error("CUSTOMIZE FAIL {}", what);
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END && shot != null) {
            Minecraft mc = Minecraft.getMinecraft();
            ScreenShotHelper.saveScreenshot(mc.gameDir, shot, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            shot = null;
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || stage == 99) {
            return;
        }
        ticks++;
        try {
            step(Minecraft.getMinecraft());
        } catch (Throwable t) {
            CavesAndCliffsBackport.LOGGER.error("CUSTOMIZE threw", t);
            fail++;
            finish();
        }
    }

    private void to(int next) {
        stage = next;
        ticks = 0;
    }

    private void step(Minecraft mc) throws Exception {
        if (ticks > 6000) {
            ok(false, "stage " + stage + " ended");
            finish();
            return;
        }
        if (stage == 0 && mc.currentScreen instanceof GuiMainMenu && ticks > 60) {
            mc.gameSettings.pauseOnLostFocus = false;
            create = new GuiCreateWorld(new GuiMainMenu());
            ReflectionHelper.setPrivateValue(GuiCreateWorld.class, create, "12345", "worldSeed", "field_146329_I");
            ReflectionHelper.setPrivateValue(GuiCreateWorld.class, create, HeightContent.worldType().getId(), "selectedIndex", "field_146331_K");
            mc.displayGuiScreen(create);
            mc.displayGuiScreen(new CustomizeWorldScreen(create));
            ok(rows("PackRow").isEmpty() && rows("PacksRow").size() == 1, "no packs: only the Data Packs button");
            packs = NewWorldPacksClient.choice(create);
            for (File f : new File(mc.gameDir, "customize-packs").listFiles()) {
                packs.add(f);
            }
            packs.rescan();
            mc.displayGuiScreen(new CustomizeWorldScreen(create));
            to(1);
        } else if (stage == 1 && ticks > 40 && !(Boolean) get(mc.currentScreen, "reading")) {
            for (Object row : rows("PackRow")) {
                NewWorldPacks.Biomes b = (NewWorldPacks.Biomes) get(row, "biomes");
                PackRepository.Pack p = (PackRepository.Pack) get(row, "pack");
                CavesAndCliffsBackport.LOGGER.info("CUSTOMIZE {}: {} new, {} changed", NewWorldPacks.name(p), b.added.size(), b.changed.size());
            }
            ok(!rows("PackRow").isEmpty(), rows("PackRow").size() + " of " + packs.available().size() + " packs have biomes");
            first = ((PackRepository.Pack) get(row(), "pack")).id;
            show(row());
            to(2);
        } else if (stage == 2 && ticks > 3) {
            shot = "customize-off.png";
            to(3);
        } else if (stage == 3 && ticks > 3) {
            press(row(), "toggle");
            to(4);
        } else if (stage == 4 && ticks > 3) {
            ok(((GuiButton) get(row(), "toggle")).displayString.equalsIgnoreCase("on"), "the switch says on");
            shot = "customize-on.png";
            to(5);
        } else if (stage == 5 && ticks > 3) {
            button(2);
            ok(mc.currentScreen == create && packs.selected().isEmpty(), "Cancel keeps nothing");
            mc.displayGuiScreen(new CustomizeWorldScreen(create));
            show(row());
            to(6);
        } else if (stage == 6 && ticks > 5) {
            press(row(), "toggle");
            show(rows("PacksRow").get(0));
            to(7);
        } else if (stage == 7 && ticks > 3) {
            press(rows("PacksRow").get(0), "open");
            ok(mc.currentScreen instanceof DataPackScreen && on(first), "Data Packs opens with the pack on");
            to(8);
        } else if (stage == 8 && ticks > 5) {
            shot = "customize-datapacks.png";
            to(9);
        } else if (stage == 9 && ticks > 3) {
            for (GuiButton b : buttons(mc.currentScreen)) {
                if (b.displayString.equals(net.minecraft.client.resources.I18n.format("gui.done"))) {
                    click(mc.currentScreen, b);
                    break;
                }
            }
            ok(mc.currentScreen instanceof CustomizeWorldScreen, "its Done comes back here");
            show(rows("PresetRow").get(0));
            to(10);
        } else if (stage == 10 && ticks > 3) {
            GuiButton[] presets = (GuiButton[]) get(rows("PresetRow").get(0), "buttons");
            click(mc.currentScreen, presets[2]);
            button(1);
            ok(mc.currentScreen == create && on(first), "Done keeps the pack: " + create.chunkProviderSettingsJson);
            ReflectionHelper.setPrivateValue(GuiCreateWorld.class, create, "customize_test", "worldName", "field_146330_J");
            ReflectionHelper.setPrivateValue(GuiCreateWorld.class, create, "customize_test", "saveDirName", "field_146336_i");
            button(0);
            to(11);
        } else if (stage == 11 && mc.world != null && mc.player != null && ticks > 200) {
            PackDimension d = PackWorlds.dimension("minecraft:overworld");
            ok(d != null, "the pack makes the Overworld");
            String generator = d == null ? "" : String.valueOf(get(d, "generator"));
            ok(generator.contains("minecraft:amplified") != PACK.equals("terralith"), "Amplified, unless the pack says otherwise: " + generator.substring(Math.max(0, generator.lastIndexOf("\"settings\""))));
            Set<String> seen = new TreeSet<String>();
            for (int x = -6000; x <= 6000; x += 400) {
                for (int z = -6000; z <= 6000; z += 400) {
                    seen.add(String.valueOf(mc.getIntegratedServer().getWorld(0).getBiomeProvider()
                            .getBiome(new net.minecraft.util.math.BlockPos(x, 64, z)).getRegistryName()));
                }
            }
            CavesAndCliffsBackport.LOGGER.info("CUSTOMIZE biomes {}", seen);
            ok(!PACK.equals("terralith") || seen.toString().contains("terralith:"), "the pack's biomes generate");
            shot = "customize-world.png";
            to(12);
        } else if (stage == 12 && ticks > 10) {
            finish();
        }
    }

    /** Terralith's: a pack that makes the Overworld. */
    private static Object row() throws Exception {
        for (Object r : rows("PackRow")) {
            if (NewWorldPacks.name((PackRepository.Pack) get(r, "pack")).startsWith(PACK)) {
                return r;
            }
        }
        throw new IllegalStateException("no " + PACK + " in eclipse/customize-packs");
    }

    private boolean on(String id) {
        return packs.selected().size() == 1 && packs.selected().get(0).id.equals(id);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> rows(String type) throws Exception {
        List<Object> out = new java.util.ArrayList<Object>();
        for (Object r : (List<Object>) get(Minecraft.getMinecraft().currentScreen, "rows")) {
            if (r.getClass().getSimpleName().equals(type)) {
                out.add(r);
            }
        }
        return out;
    }

    private static Object get(Object of, String name) throws Exception {
        for (Class<?> c = of.getClass(); c != null; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getName().equals(name)) {
                    f.setAccessible(true);
                    return f.get(of);
                }
            }
        }
        throw new NoSuchFieldException(name);
    }

    /** Scrolls the row to the top of the list, as far as the wheel goes. */
    private static void show(Object row) throws Exception {
        GuiScreen gui = Minecraft.getMinecraft().currentScreen;
        int max = Math.max(0, (Integer) get(gui, "contentHeight") - ((Integer) get(gui, "listBottom") - (Integer) get(gui, "listTop")));
        Field f = CustomizeWorldScreen.class.getDeclaredField("scroll");
        f.setAccessible(true);
        f.set(gui, Math.min(max, Math.max(0, (Integer) get(row, "y") - 26)));
    }

    private static void press(Object row, String name) throws Exception {
        click(Minecraft.getMinecraft().currentScreen, (GuiButton) get(row, name));
    }

    private static void button(int id) throws Exception {
        GuiScreen gui = Minecraft.getMinecraft().currentScreen;
        for (GuiButton b : buttons(gui)) {
            if (b.id == id) {
                click(gui, b);
                return;
            }
        }
        throw new IllegalStateException("no button " + id);
    }

    private static void click(GuiScreen gui, GuiButton b) throws Exception {
        Method m = ReflectionHelper.findMethod(GuiScreen.class, "mouseClicked", "func_73864_a", int.class, int.class, int.class);
        Method own = null;
        for (Class<?> c = gui.getClass(); own == null && c != GuiScreen.class; c = c.getSuperclass()) {
            try {
                own = c.getDeclaredMethod(m.getName(), int.class, int.class, int.class);
            } catch (NoSuchMethodException e) {
                // The next one up has it.
            }
        }
        (own == null ? m : own).setAccessible(true);
        (own == null ? m : own).invoke(gui, b.x + b.width / 2, b.y + b.height / 2, 0);
    }

    @SuppressWarnings("unchecked")
    private static List<GuiButton> buttons(GuiScreen gui) {
        return (List<GuiButton>) ReflectionHelper.getPrivateValue(GuiScreen.class, gui, "buttonList", "field_146292_n");
    }

    private void finish() {
        stage = 99;
        CavesAndCliffsBackport.LOGGER.info("CUSTOMIZE DONE pass={} fail={}", pass, fail);
        Minecraft.getMinecraft().shutdown();
    }
}
