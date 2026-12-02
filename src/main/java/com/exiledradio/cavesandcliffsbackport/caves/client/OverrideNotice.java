package com.exiledradio.cavesandcliffsbackport.caves.client;

import com.exiledradio.cavesandcliffsbackport.caves.CaveOverride;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.resources.I18n;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;

/**
 * A short notice on the Create New World screen (both pages) when the 1.12.2 overrides (docs/CAVE_OVERRIDE.md) will
 * change a world of the selected type: 1.18 caves in place of 1.12's, or a Default world made with 1.18 terrain. Not
 * for the Caves &amp; Cliffs type itself, and not when every override is off. It sits in the free band between the
 * last button above and the Create / Cancel row, whatever buttons the screen (or another mod) has there; where that
 * band is too small, one line goes above the title.
 */
@SideOnly(Side.CLIENT)
public final class OverrideNotice {

    /** For the client self-test: the lines drawn last, and where. */
    public static volatile List<String> lastLines = new ArrayList<String>();
    public static volatile int lastTop = -1;

    private static final int WARN = 0xFFE080;
    private static final int HINT = 0xA0A0A0;

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.getGui() instanceof GuiCreateWorld)) {
            return;
        }
        GuiCreateWorld gui = (GuiCreateWorld) event.getGui();
        WorldType type = selected(gui);
        String what = type == null ? null : CaveOverride.createNoticeKey(type);
        if (what == null) {
            lastLines = new ArrayList<String>();
            lastTop = -1;
            return;
        }
        FontRenderer font = gui.mc.fontRenderer;
        int wrap = Math.min(gui.width - 16, 460);
        List<String> warn = font.listFormattedStringToWidth(I18n.format(what), wrap);
        List<String> hint = font.listFormattedStringToWidth(I18n.format("cavesandcliffsbackport.createworld.change"), wrap);

        // The free band: under every button that is not in the bottom row, over the bottom row.
        int bottomRow = gui.height;
        int above = 0;
        List<GuiButton> buttons = ReflectionHelper.getPrivateValue(net.minecraft.client.gui.GuiScreen.class, gui,
                "buttonList", "field_146292_n");
        for (GuiButton b : buttons) {
            if (!b.visible) {
                continue;
            }
            if (b.y >= gui.height - 52) {
                bottomRow = Math.min(bottomRow, b.y);
            } else {
                above = Math.max(above, b.y + b.height);
            }
        }
        // A description line vanilla draws under a button (Allow Cheats, Generate Structures) takes 12 more; where
        // the band is tight, the notice may use that space too, then drops the hint, then goes above the title.
        int bottom = bottomRow - 3;
        List<String> both = new ArrayList<String>(warn);
        both.addAll(hint);
        List<String> lines = null;
        int y = 0;
        for (List<String> l : java.util.Arrays.asList(both, warn)) {
            for (int gap : new int[] {12, 2}) {
                int top = above + gap;
                if (lines == null && l.size() * 10 <= bottom - top) {
                    lines = l;
                    y = top + (bottom - top - l.size() * 10) / 2;
                }
            }
        }
        if (lines == null) {
            lines = new ArrayList<String>();
            lines.add(font.trimStringToWidth(I18n.format(what), gui.width - 8));
            y = 4;
        }
        for (int i = 0; i < lines.size(); i++) {
            boolean isHint = i >= warn.size();
            gui.drawCenteredString(font, lines.get(i), gui.width / 2, y + i * 10, isHint ? HINT : WARN);
        }
        lastLines = lines;
        lastTop = y;
    }

    private static WorldType selected(GuiCreateWorld gui) {
        try {
            int index = ReflectionHelper.getPrivateValue(GuiCreateWorld.class, gui, "selectedIndex", "field_146331_K");
            return index >= 0 && index < WorldType.WORLD_TYPES.length ? WorldType.WORLD_TYPES[index] : null;
        } catch (Exception e) {
            return null;
        }
    }
}
