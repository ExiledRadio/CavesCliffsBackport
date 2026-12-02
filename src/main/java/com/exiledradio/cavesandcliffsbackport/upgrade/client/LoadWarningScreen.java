package com.exiledradio.cavesandcliffsbackport.upgrade.client;

import com.exiledradio.cavesandcliffsbackport.upgrade.LoadChanges;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.client.config.GuiCheckBox;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Before an existing world opens from the world list and this mod would change it (an upgrade to y -64..319, other
 * parts' changes; {@link LoadChanges}): what changes, that the whole world is backed up first and where, and Back or
 * Continue, as vanilla asks before opening a world from another version. "Don't show this again" is kept in the
 * world. Back changes nothing; Continue opens the world, and the server zips it before anything changes.
 */
@SideOnly(Side.CLIENT)
public final class LoadWarningScreen extends GuiScreen {

    private static final int BACK = 0;
    private static final int CONTINUE = 1;
    private static final int DONT_SHOW = 2;

    private final GuiScreen parent;
    private final String worldName;
    private final File dir;
    private final List<String> keys;
    private final Runnable proceed;
    private final List<String> lines = new ArrayList<String>();
    private GuiCheckBox dontShow;
    private boolean checked;

    public LoadWarningScreen(GuiScreen parent, String worldName, File dir, List<String> keys, Runnable proceed) {
        this.parent = parent;
        this.worldName = worldName;
        this.dir = dir;
        this.keys = keys;
        this.proceed = proceed;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        this.lines.clear();
        int wrap = Math.min(this.width - 50, 360);
        for (String key : this.keys) {
            this.lines.addAll(this.fontRenderer.listFormattedStringToWidth(I18n.format(key), wrap));
            this.lines.add("");
        }
        String done = LoadChanges.backup(this.dir);
        String backup = done != null && new File(done).isFile()
                ? I18n.format("gui.cavesandcliffsbackport.loadwarning.backupdone", done)
                : I18n.format("gui.cavesandcliffsbackport.loadwarning.backup", LoadChanges.backupDir(this.dir).getAbsolutePath());
        this.lines.addAll(this.fontRenderer.listFormattedStringToWidth(TextFormatting.GRAY + backup, wrap));

        int bottom = this.height - 28;
        String label = I18n.format("gui.cavesandcliffsbackport.loadwarning.dontshow");
        int boxWidth = 13 + this.fontRenderer.getStringWidth(label);
        this.dontShow = new GuiCheckBox(DONT_SHOW, this.width / 2 - boxWidth / 2, bottom - 20, label, this.checked);
        this.buttonList.add(this.dontShow);
        this.buttonList.add(new GuiButton(BACK, this.width / 2 - 155, bottom, 150, 20, I18n.format("gui.back")));
        this.buttonList.add(new GuiButton(CONTINUE, this.width / 2 + 5, bottom, 150, 20,
                I18n.format("gui.cavesandcliffsbackport.loadwarning.continue")));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == BACK) {
            back();
        } else if (button.id == CONTINUE) {
            proceed();
        } else if (button.id == DONT_SHOW) {
            this.checked = this.dontShow.isChecked();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1) {
            back();
        }
    }

    /** Back to the world list; nothing in the world is touched. */
    public void back() {
        this.mc.displayGuiScreen(this.parent);
    }

    /** Opens the world (the server backs it up first); keeps "don't show this again" in the world when ticked. */
    public void proceed() {
        if (this.checked) {
            LoadChanges.setDontShow(this.dir);
        }
        this.proceed.run();
    }

    /** For the client test: ticks the box as a click would. */
    public void setDontShow(boolean on) {
        this.checked = on;
        if (this.dontShow != null) {
            this.dontShow.setIsChecked(on);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int y = Math.max(20, (this.height - 28 - 24 - (this.lines.size() * 10) - 34) / 2);
        drawCenteredString(this.fontRenderer, TextFormatting.BOLD + I18n.format("gui.cavesandcliffsbackport.loadwarning.title"),
                this.width / 2, y, 0xFFFF55);
        drawCenteredString(this.fontRenderer, this.worldName, this.width / 2, y + 14, 0xA0A0A0);
        y += 34;
        for (String line : this.lines) {
            drawCenteredString(this.fontRenderer, line, this.width / 2, y, 0xFFFFFF);
            y += 10;
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
