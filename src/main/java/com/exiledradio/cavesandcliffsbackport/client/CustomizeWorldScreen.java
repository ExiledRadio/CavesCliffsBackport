package com.exiledradio.cavesandcliffsbackport.client;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.NewWorldPacks;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.client.NewWorldPacksClient;
import com.exiledradio.backportcore.settings.BackportSettings;
import com.exiledradio.backportcore.settings.BiomeWeightsPage;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.settings.client.SettingsScreen;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.terrain.ModdedBiomes;
import com.exiledradio.cavesandcliffsbackport.terrain.WorldOptions;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Presets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Create World's Customize screen for the Caves &amp; Cliffs world type, in the family's settings look (Backport Core's
 * settings screen): the vanilla preset (Normal, Large Biomes, Amplified), the modded biomes' share, region size and
 * mods when a mod with overworld biomes is installed, the data packs with biomes (their on/off is the one of Core's Data
 * Packs screen), and a way to Core's Biome Weights page. What it sets goes into the
 * world's generator options ({@link WorldOptions}), so each world keeps its own. There is deliberately no temperature,
 * rainfall or land size slider: any of those would change what a seed makes, and seeds match vanilla's.
 */
public final class CustomizeWorldScreen extends GuiScreen {

    // Backport Core's settings palette (SettingsStyle).
    private static final int PANEL = 0xC8110E17;
    private static final int ROW = 0x40231E2F;
    private static final int ROW_HOVER = 0x902D2740;
    private static final int SELECTED = 0xB02D2740;
    private static final int LINE = 0xFF3A3350;
    private static final int TEXT = 0xECE8F6;
    private static final int MUTED = 0x9A92B0;
    private static final int DIM = 0x5E5870;
    private static final int CHANGED = 0xFFD34D;

    private static final int ID_DONE = 1;
    private static final int ID_CANCEL = 2;
    private static final int ID_RESET = 3;
    private static final int ID_WEIGHTS = 4;
    private static final int ID_PACKS = 5;
    private static final int ID_PRESET = 10;
    private static final int ID_MOD = 100;

    private final GuiCreateWorld parent;
    private WorldOptions options;
    /** Mod id to biome count, of the mods whose biomes can take part; empty hides the Modded Biomes section. */
    private final Map<String, Integer> mods;
    private final List<String> modIds = new ArrayList<String>();
    private final int color;
    /** The new world's data packs, or null where Core offers none. */
    private final NewWorldPacks packs;
    /** Packs switched here and not yet kept: Done keeps them, Cancel does not. */
    private final Map<String, Boolean> switched = new java.util.HashMap<String, Boolean>();
    /** Packs whose files were still being read when the rows were made. */
    private boolean reading;

    private int panelX;
    private int panelW;
    private int top;
    private int bottom;
    private int listTop;
    private int listBottom;
    private int scroll;
    private int contentHeight;
    private final List<Row> rows = new ArrayList<Row>();
    private String info = "";
    private Slider share;
    private Slider regionSize;
    private Slider dragging;

    public CustomizeWorldScreen(GuiCreateWorld parent) {
        this.parent = parent;
        this.options = WorldOptions.parse(parent.chunkProviderSettingsJson, null);
        Map<String, Integer> found;
        try {
            found = ModdedBiomes.participants();
        } catch (RuntimeException | LinkageError e) {
            CavesAndCliffsBackport.LOGGER.warn("Could not list the mods with overworld biomes.", e);
            found = new java.util.TreeMap<String, Integer>();
        }
        this.mods = found;
        this.modIds.addAll(found.keySet());
        Family.Member m = Family.get(CavesAndCliffsBackport.MOD_ID);
        this.color = m != null ? m.color : 0xA678F0;
        this.packs = NewWorldPacksClient.available() && CoreConfig.dataPacks.worldGeneration ? NewWorldPacksClient.packs(parent) : null;
    }

    /** WorldType.onCustomizeButton. */
    public static void open(Minecraft mc, GuiCreateWorld parent) {
        mc.displayGuiScreen(new CustomizeWorldScreen(parent));
    }

    // --- layout ------------------------------------------------------------------------------------------------

    @Override
    public void initGui() {
        this.panelW = Math.min(420, this.width - 12);
        this.panelX = (this.width - this.panelW) / 2;
        this.top = 26;
        this.bottom = this.height - 30;
        this.listTop = this.top + 2;
        this.listBottom = this.bottom - 26;
        this.buttonList.clear();
        int bw = Math.min(100, (this.panelW - 8) / 3);
        int by = this.height - 25;
        int right = this.panelX + this.panelW;
        this.buttonList.add(new GuiButton(ID_DONE, right - bw, by, bw, 20, I18n.format("gui.done")));
        this.buttonList.add(new GuiButton(ID_CANCEL, right - 2 * bw - 4, by, bw, 20, I18n.format("gui.cancel")));
        this.buttonList.add(new GuiButton(ID_RESET, right - 3 * bw - 8, by, bw, 20, I18n.format("cavesandcliffsbackport.customize.reset")));
        rebuild();
    }

    private void rebuild() {
        this.rows.clear();
        int y = 0;
        y = add(new Header("cavesandcliffsbackport.customize.preset", "cavesandcliffsbackport.customize.preset.sub"), y);
        y = add(new PresetRow(), y);
        if (!this.mods.isEmpty()) {
            y = add(new Header("cavesandcliffsbackport.customize.modded", "cavesandcliffsbackport.customize.modded.sub"), y);
            this.share = new Slider(0, 100, 5) {
                @Override
                int value() {
                    return options.moddedShare >= 0 ? options.moddedShare : defaultShare();
                }

                @Override
                int mark() {
                    return defaultShare();
                }

                @Override
                void set(int v) {
                    options = options.withModdedShare(v == defaultShare() ? -1 : v);
                }

                @Override
                String label(int v) {
                    return I18n.format("cavesandcliffsbackport.customize.share.value", v);
                }
            };
            y = add(new SliderRow("cavesandcliffsbackport.customize.share", this.share, () -> this.options.moddedShare >= 0,
                    () -> this.options = this.options.withModdedShare(-1)), y);
            this.regionSize = new Slider(2, 6, 1) {
                @Override
                int value() {
                    return options.regionSize > 0 ? options.regionSize : ModConfig.height.terraBlenderRegionSize;
                }

                @Override
                int mark() {
                    return ModConfig.height.terraBlenderRegionSize;
                }

                @Override
                void set(int v) {
                    options = options.withRegionSize(v == ModConfig.height.terraBlenderRegionSize ? -1 : v);
                }

                @Override
                String label(int v) {
                    return I18n.format("cavesandcliffsbackport.customize.regionSize.value", v);
                }
            };
            y = add(new SliderRow("cavesandcliffsbackport.customize.regionSize", this.regionSize, () -> this.options.regionSize > 0,
                    () -> this.options = this.options.withRegionSize(-1)), y);
            for (int i = 0; i < this.modIds.size(); i++) {
                y = add(new ModRow(this.modIds.get(i), ID_MOD + i), y);
            }
        }
        this.reading = false;
        if (this.packs != null) {
            y = add(new Header("cavesandcliffsbackport.customize.packs", "cavesandcliffsbackport.customize.packs.sub"), y);
            List<PackRepository.Pack> all = new ArrayList<PackRepository.Pack>(this.packs.selected());
            all.addAll(this.packs.available());
            all.sort((a, b) -> NewWorldPacks.name(a).compareToIgnoreCase(NewWorldPacks.name(b)));
            for (PackRepository.Pack p : all) {
                NewWorldPacks.Biomes biomes = this.packs.biomes(p);
                if (biomes == null) {
                    this.reading = true;
                } else if (!biomes.isEmpty()) {
                    y = add(new PackRow(p, biomes), y);
                }
            }
            y = add(new PacksRow(), y);
        }
        if (BackportSettings.page(BiomeWeightsPage.ID) != null) {
            y = add(new Header("cavesandcliffsbackport.customize.weights", "cavesandcliffsbackport.customize.weights.sub"), y);
            y = add(new WeightsRow(), y);
        }
        this.contentHeight = y;
        this.scroll = MathHelper.clamp(this.scroll, 0, Math.max(0, this.contentHeight - (this.listBottom - this.listTop)));
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (this.reading) {
            rebuild();
        }
    }

    /** Keeps what was switched here in the new world's choice of packs. */
    private void keepPacks() {
        for (Map.Entry<String, Boolean> e : this.switched.entrySet()) {
            PackRepository.Pack p = this.packs.find(e.getKey());
            if (p != null && e.getValue()) {
                this.packs.select(p);
            } else if (p != null) {
                this.packs.unselect(p);
            }
        }
        this.switched.clear();
    }

    private int add(Row r, int y) {
        r.y = y;
        this.rows.add(r);
        return y + r.h;
    }

    int defaultShare() {
        return ModdedBiomes.defaultShare(this.options.excludedMods);
    }

    // --- drawing -----------------------------------------------------------------------------------------------

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        this.info = "";
        Family.Member m = Family.get(CavesAndCliffsBackport.MOD_ID);
        if (m != null) {
            icon(m, this.panelX, 5, 16);
        }
        this.fontRenderer.drawStringWithShadow(I18n.format("cavesandcliffsbackport.customize.title"), this.panelX + 20, 9, this.color);
        Gui.drawRect(this.panelX, this.top, this.panelX + this.panelW, this.bottom, PANEL);
        Gui.drawRect(this.panelX, this.top, this.panelX + this.panelW, this.top + 1, 0xFF000000 | this.color);

        int x = this.panelX + 4;
        int w = this.panelW - 12;
        ScaledResolution sr = new ScaledResolution(this.mc);
        int f = sr.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(this.panelX * f, this.mc.displayHeight - this.listBottom * f, this.panelW * f, (this.listBottom - this.listTop) * f);
        boolean inList = mouseY >= this.listTop && mouseY < this.listBottom;
        for (Row r : this.rows) {
            int ry = this.listTop + r.y - this.scroll;
            if (ry + r.h < this.listTop || ry > this.listBottom) {
                continue;
            }
            boolean hover = inList && mouseX >= x && mouseX < x + w && mouseY >= ry && mouseY < ry + r.h;
            r.draw(x, ry, w, mouseX, mouseY, hover, partialTicks);
            if (hover && r.info() != null) {
                this.info = r.info();
            }
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        int view = this.listBottom - this.listTop;
        if (this.contentHeight > view) {
            int barH = Math.max(12, view * view / this.contentHeight);
            int barY = this.listTop + (view - barH) * this.scroll / Math.max(1, this.contentHeight - view);
            Gui.drawRect(this.panelX + this.panelW - 5, barY, this.panelX + this.panelW - 2, barY + barH, LINE);
        }

        // The info line: what the row under the mouse does.
        Gui.drawRect(this.panelX, this.listBottom + 1, this.panelX + this.panelW, this.listBottom + 2, LINE);
        List<String> lines = this.fontRenderer.listFormattedStringToWidth(this.info, this.panelW - 12);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            this.fontRenderer.drawString(lines.get(i), this.panelX + 6, this.listBottom + 4 + i * 10, MUTED);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void icon(Family.Member m, int x, int y, int size) {
        this.mc.getTextureManager().bindTexture(new ResourceLocation("backportcore", "textures/gui/family/" + m.icon + ".png"));
        GlStateManager.enableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, size, size, size, size);
    }

    private String trim(String text, int width) {
        if (this.fontRenderer.getStringWidth(text) <= width) {
            return text;
        }
        return this.fontRenderer.trimStringToWidth(text, Math.max(0, width - this.fontRenderer.getStringWidth("..."))) + "...";
    }

    // --- input -------------------------------------------------------------------------------------------------

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == ID_DONE) {
            this.parent.chunkProviderSettingsJson = this.options.write();
            keepPacks();
            this.mc.displayGuiScreen(this.parent);
        } else if (button.id == ID_CANCEL) {
            this.mc.displayGuiScreen(this.parent);
        } else if (button.id == ID_RESET) {
            this.options = WorldOptions.DEFAULT;
            this.switched.clear();
            rebuild();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0 || mouseY < this.listTop || mouseY >= this.listBottom) {
            return;
        }
        int x = this.panelX + 4;
        int w = this.panelW - 12;
        for (Row r : this.rows) {
            int ry = this.listTop + r.y - this.scroll;
            if (mouseY >= ry && mouseY < ry + r.h && mouseX >= x && mouseX < x + w) {
                r.click(mouseX, mouseY);
                return;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (this.dragging != null) {
            this.dragging.setFrom(mouseX);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        this.dragging = null;
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int max = Math.max(0, this.contentHeight - (this.listBottom - this.listTop));
            this.scroll = MathHelper.clamp(this.scroll - Integer.signum(wheel) * 20, 0, max);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == 1) {
            this.mc.displayGuiScreen(this.parent);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    void playClick() {
        this.mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(
                net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    // --- rows --------------------------------------------------------------------------------------------------

    abstract class Row {
        int y;
        int h;

        abstract void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks);

        void click(int mouseX, int mouseY) {
        }

        String info() {
            return null;
        }
    }

    /** A section title, as the settings screen's group rows. */
    final class Header extends Row {
        final String name;
        final String sub;

        Header(String name, String sub) {
            this.name = name;
            this.sub = sub;
            this.h = 26;
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            Gui.drawRect(x, y + 2, x + w, y + this.h - 1, ROW);
            Gui.drawRect(x, y + 2, x + 2, y + this.h - 1, 0xFF000000 | color);
            fontRenderer.drawString(I18n.format(this.name), x + 8, y + 5, TEXT);
            fontRenderer.drawString(trim(I18n.format(this.sub), w - 12), x + 8, y + 15, MUTED);
        }

        @Override
        String info() {
            return I18n.format(this.sub);
        }
    }

    /** The three vanilla presets, one button each, the chosen one marked. */
    final class PresetRow extends Row {
        final GuiButton[] buttons = new GuiButton[Presets.COUNT];
        int hovered = -1;

        PresetRow() {
            this.h = 46;
            for (int p = 0; p < Presets.COUNT; p++) {
                this.buttons[p] = new GuiButton(ID_PRESET + p, 0, 0, 100, 20, I18n.format(presetKey(p)));
            }
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            int bw = (w - 16) / Presets.COUNT;
            this.hovered = -1;
            for (int p = 0; p < Presets.COUNT; p++) {
                GuiButton b = this.buttons[p];
                b.x = x + 6 + p * (bw + 2);
                b.y = y + 3;
                b.width = bw;
                boolean chosen = options.preset == p;
                b.displayString = (chosen ? "§l" : "") + I18n.format(presetKey(p));
                b.drawButton(mc, mouseX, mouseY, partialTicks);
                if (chosen) {
                    Gui.drawRect(b.x, b.y + 20, b.x + bw, b.y + 22, 0xFF000000 | color);
                }
                if (hover && mouseX >= b.x && mouseX < b.x + bw && mouseY >= b.y && mouseY < b.y + 20) {
                    this.hovered = p;
                }
            }
            fontRenderer.drawString(trim(I18n.format(presetKey(options.preset) + ".sub"), w - 12), x + 6, y + 30, MUTED);
        }

        @Override
        void click(int mouseX, int mouseY) {
            for (int p = 0; p < Presets.COUNT; p++) {
                GuiButton b = this.buttons[p];
                if (mouseX >= b.x && mouseX < b.x + b.width && mouseY >= b.y && mouseY < b.y + 20) {
                    playClick();
                    options = options.withPreset(p);
                    return;
                }
            }
        }

        @Override
        String info() {
            int p = this.hovered >= 0 ? this.hovered : options.preset;
            return I18n.format(presetKey(p) + ".info");
        }
    }

    static String presetKey(int preset) {
        return "cavesandcliffsbackport.customize.preset." + Presets.name(preset);
    }

    /** An integer slider drawn as the settings screen's: vanilla's button with a handle and a mark at the default. */
    abstract class Slider {
        final int min;
        final int max;
        final int step;
        final GuiButton button = new GuiButton(-1, 0, 0, 120, 20, "") {
            @Override
            protected int getHoverState(boolean mouseOver) {
                return 0;
            }

            @Override
            protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
                if (this.visible) {
                    mc.getTextureManager().bindTexture(BUTTON_TEXTURES);
                    GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                    int knob = this.x + (int) (fraction(value()) * (double) (this.width - 8));
                    drawTexturedModalRect(knob, this.y, 0, 66, 4, 20);
                    drawTexturedModalRect(knob + 4, this.y, 196, 66, 4, 20);
                }
            }
        };

        Slider(int min, int max, int step) {
            this.min = min;
            this.max = max;
            this.step = step;
        }

        abstract int value();

        abstract int mark();

        abstract void set(int v);

        abstract String label(int v);

        double fraction(int v) {
            return MathHelper.clamp((double) (v - this.min) / (double) (this.max - this.min), 0.0D, 1.0D);
        }

        void setFrom(int mouseX) {
            double f = MathHelper.clamp((double) (mouseX - (this.button.x + 4)) / (double) (this.button.width - 8), 0.0D, 1.0D);
            int v = this.min + (int) Math.round(f * (this.max - this.min) / this.step) * this.step;
            if (v != value()) {
                set(v);
            }
        }

        void draw(int x, int y, int w, int mouseX, int mouseY, float partialTicks) {
            this.button.x = x;
            this.button.y = y;
            this.button.width = w;
            this.button.displayString = label(value());
            this.button.drawButton(mc, mouseX, mouseY, partialTicks);
            int tx = x + 4 + (int) (fraction(mark()) * (w - 8));
            Gui.drawRect(tx - 1, y + 17, tx + 1, y + 20, 0xFF000000 | CHANGED);
        }

        boolean inside(int mouseX, int mouseY) {
            return mouseX >= this.button.x && mouseX < this.button.x + this.button.width && mouseY >= this.button.y
                    && mouseY < this.button.y + 20;
        }
    }

    /** A named setting with a slider and a reset to the config's value. */
    final class SliderRow extends Row {
        final String key;
        final Slider slider;
        final java.util.function.BooleanSupplier changed;
        final Runnable reset;
        final GuiButton resetButton = new GuiButton(-1, 0, 0, 20, 20, "↺");

        SliderRow(String key, Slider slider, java.util.function.BooleanSupplier changed, Runnable reset) {
            this.key = key;
            this.slider = slider;
            this.changed = changed;
            this.reset = reset;
            this.h = 24;
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            if (hover) {
                Gui.drawRect(x, y + 1, x + w, y + this.h - 1, ROW_HOVER);
            }
            int sw = Math.min(140, w / 2 - 10);
            int sx = x + w - sw - 26;
            this.slider.draw(sx, y + 2, sw, mouseX, mouseY, partialTicks);
            this.resetButton.x = x + w - 22;
            this.resetButton.y = y + 2;
            this.resetButton.enabled = this.changed.getAsBoolean();
            this.resetButton.drawButton(mc, mouseX, mouseY, partialTicks);
            String name = I18n.format(this.key);
            int nameW = sx - x - 14;
            fontRenderer.drawString(trim(name, nameW), x + 8, y + 3, TEXT);
            if (this.changed.getAsBoolean()) {
                fontRenderer.drawString("*", x + 9 + Math.min(nameW, fontRenderer.getStringWidth(name)), y + 3, CHANGED);
            }
            fontRenderer.drawString(trim(I18n.format(this.key + ".sub"), nameW), x + 8, y + 13, MUTED);
        }

        @Override
        void click(int mouseX, int mouseY) {
            if (this.slider.inside(mouseX, mouseY)) {
                dragging = this.slider;
                this.slider.setFrom(mouseX);
            } else if (this.resetButton.enabled && this.resetButton.mousePressed(mc, mouseX, mouseY)) {
                playClick();
                this.reset.run();
            }
        }

        @Override
        String info() {
            return I18n.format(this.key + ".info");
        }
    }

    /** One mod whose overworld biomes can take part, with its on/off. */
    final class ModRow extends Row {
        final String modid;
        final GuiButton toggle;

        ModRow(String modid, int id) {
            this.modid = modid;
            this.toggle = new GuiButton(id, 0, 0, 44, 20, "");
            this.h = 24;
        }

        boolean on() {
            return !options.excludedMods.contains(this.modid);
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            if (hover) {
                Gui.drawRect(x, y + 1, x + w, y + this.h - 1, ROW_HOVER);
            }
            Gui.drawRect(x + 8, y, x + 9, y + this.h, LINE);
            this.toggle.x = x + w - 70;
            this.toggle.y = y + 2;
            this.toggle.displayString = I18n.format(on() ? "options.on" : "options.off");
            this.toggle.drawButton(mc, mouseX, mouseY, partialTicks);
            ModContainer container = Loader.instance().getIndexedModList().get(this.modid);
            String name = container != null ? container.getName() : this.modid;
            int nameW = this.toggle.x - x - 20;
            fontRenderer.drawString(trim(name, nameW), x + 14, y + 3, on() ? TEXT : MUTED);
            fontRenderer.drawString(trim(I18n.format("cavesandcliffsbackport.customize.mod.biomes", mods.get(this.modid)), nameW),
                    x + 14, y + 13, DIM);
        }

        @Override
        void click(int mouseX, int mouseY) {
            if (this.toggle.mousePressed(mc, mouseX, mouseY)) {
                playClick();
                options = options.withExcluded(this.modid, on());
            }
        }

        @Override
        String info() {
            return I18n.format("cavesandcliffsbackport.customize.mod.info");
        }
    }

    /** One data pack with biomes, with the switch Core's Data Packs screen has for it. */
    final class PackRow extends Row {
        final PackRepository.Pack pack;
        final NewWorldPacks.Biomes biomes;
        final GuiButton toggle = new GuiButton(ID_PACKS, 0, 0, 44, 20, "");
        final String names;

        PackRow(PackRepository.Pack pack, NewWorldPacks.Biomes biomes) {
            this.pack = pack;
            this.biomes = biomes;
            this.h = 24;
            StringBuilder b = new StringBuilder();
            for (List<String> ids : java.util.Arrays.asList(biomes.added, biomes.changed)) {
                for (String id : ids) {
                    b.append(b.length() == 0 ? "" : ", ").append(id);
                }
            }
            this.names = b.toString();
        }

        boolean on() {
            Boolean now = switched.get(this.pack.id);
            return now != null ? now : packs.selected().contains(this.pack);
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            if (hover) {
                Gui.drawRect(x, y + 1, x + w, y + this.h - 1, ROW_HOVER);
            }
            Gui.drawRect(x + 8, y, x + 9, y + this.h, LINE);
            this.toggle.x = x + w - 70;
            this.toggle.y = y + 2;
            this.toggle.displayString = I18n.format(on() ? "options.on" : "options.off");
            this.toggle.drawButton(mc, mouseX, mouseY, partialTicks);
            int nameW = this.toggle.x - x - 20;
            fontRenderer.drawString(trim(NewWorldPacks.name(this.pack), nameW), x + 14, y + 3, on() ? TEXT : MUTED);
            String count = this.biomes.added.isEmpty() ? "" : I18n.format("cavesandcliffsbackport.customize.packs.new", this.biomes.added.size());
            if (!this.biomes.changed.isEmpty()) {
                count += (count.isEmpty() ? "" : ", ") + I18n.format("cavesandcliffsbackport.customize.packs.changed", this.biomes.changed.size());
            }
            fontRenderer.drawString(trim(count, nameW), x + 14, y + 13, DIM);
        }

        @Override
        void click(int mouseX, int mouseY) {
            if (this.toggle.mousePressed(mc, mouseX, mouseY)) {
                playClick();
                switched.put(this.pack.id, !on());
            }
        }

        @Override
        String info() {
            // On the switch what it does, elsewhere the pack's biomes by name.
            return this.toggle.isMouseOver() ? I18n.format("cavesandcliffsbackport.customize.packs.info")
                    : trim(this.names, 2 * (panelW - 12) - 60);
        }
    }

    /** Opens Core's Data Packs screen, where packs are added and ordered. */
    final class PacksRow extends Row {
        final GuiButton open = new GuiButton(ID_PACKS, 0, 0, 150, 20, "");

        PacksRow() {
            this.h = 26;
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            this.open.x = x + 6;
            this.open.y = y + 3;
            this.open.width = Math.min(180, w - 12);
            this.open.displayString = I18n.format("cavesandcliffsbackport.customize.packs.open");
            this.open.drawButton(mc, mouseX, mouseY, partialTicks);
        }

        @Override
        void click(int mouseX, int mouseY) {
            if (this.open.mousePressed(mc, mouseX, mouseY)) {
                playClick();
                keepPacks();
                NewWorldPacksClient.open(parent, CustomizeWorldScreen.this);
            }
        }

        @Override
        String info() {
            return I18n.format("cavesandcliffsbackport.customize.packs.open.info");
        }
    }

    /** Opens Backport Core's Biome Weights page (the family's one list; not per world). */
    final class WeightsRow extends Row {
        final GuiButton open = new GuiButton(ID_WEIGHTS, 0, 0, 150, 20, "");

        WeightsRow() {
            this.h = 26;
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            this.open.x = x + 6;
            this.open.y = y + 3;
            this.open.width = Math.min(180, w - 12);
            this.open.displayString = I18n.format("cavesandcliffsbackport.customize.weights.open");
            this.open.drawButton(mc, mouseX, mouseY, partialTicks);
        }

        @Override
        void click(int mouseX, int mouseY) {
            if (this.open.mousePressed(mc, mouseX, mouseY)) {
                playClick();
                mc.displayGuiScreen(new SettingsScreen(CustomizeWorldScreen.this, BiomeWeightsPage.ID));
            }
        }

        @Override
        String info() {
            return I18n.format("cavesandcliffsbackport.customize.weights.info");
        }
    }
}
