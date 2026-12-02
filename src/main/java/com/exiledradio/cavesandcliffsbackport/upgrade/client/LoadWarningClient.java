package com.exiledradio.cavesandcliffsbackport.upgrade.client;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.upgrade.LoadChanges;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiListWorldSelection;
import net.minecraft.client.gui.GuiListWorldSelectionEntry;
import net.minecraft.client.gui.GuiWorldSelection;
import net.minecraft.world.storage.ISaveFormat;
import net.minecraft.world.storage.WorldInfo;
import net.minecraft.world.storage.WorldSummary;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.io.File;
import java.util.Collections;
import java.util.List;

/**
 * The world list's entries ask first ({@link LoadWarningScreen}) when this mod would change their world as it opens.
 * Each entry of a new world list is swapped for one that checks {@link LoadChanges} before vanilla's own join (its
 * version question included), on a double-click, the Play Selected World button or the entry's arrow alike.
 */
@SideOnly(Side.CLIENT)
public final class LoadWarningClient {

    /** For the client test: entries swapped so far. */
    public static volatile int swapped;

    @SubscribeEvent
    public void onInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.getGui() instanceof GuiWorldSelection)) {
            return;
        }
        try {
            GuiListWorldSelection list = ReflectionHelper.getPrivateValue(GuiWorldSelection.class,
                    (GuiWorldSelection) event.getGui(), "selectionList", "field_184866_u");
            if (list == null) {
                return;
            }
            List<GuiListWorldSelectionEntry> entries = ReflectionHelper.getPrivateValue(GuiListWorldSelection.class, list,
                    "entries", "field_186799_w");
            ISaveFormat format = Minecraft.getMinecraft().getSaveLoader();
            for (int i = 0; i < entries.size(); i++) {
                GuiListWorldSelectionEntry e = entries.get(i);
                if (e.getClass() == GuiListWorldSelectionEntry.class) {
                    WorldSummary summary = ReflectionHelper.getPrivateValue(GuiListWorldSelectionEntry.class, e,
                            "worldSummary", "field_186786_g");
                    entries.set(i, new Entry(list, summary, format));
                    swapped++;
                }
            }
        } catch (RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.warn("World list: could not add the load warning ({}).", e.toString());
        }
    }

    /** A world list entry that asks first when this mod would change its world. */
    public static final class Entry extends GuiListWorldSelectionEntry {

        private final GuiListWorldSelection list;
        private final WorldSummary summary;
        private final ISaveFormat format;

        Entry(GuiListWorldSelection list, WorldSummary summary, ISaveFormat format) {
            super(list, summary, format);
            this.list = list;
            this.summary = summary;
            this.format = format;
        }

        public String fileName() {
            return this.summary.getFileName();
        }

        @Nullable
        public File dir() {
            File level = this.format.getFile(this.summary.getFileName(), "level.dat");
            return level == null ? null : level.getParentFile();
        }

        /** What would change in this world as it opens (translation keys), and whether the screen comes up. */
        public List<String> changes() {
            File dir = dir();
            WorldInfo info = this.format.getWorldInfo(this.summary.getFileName());
            if (dir == null || info == null) {
                return Collections.emptyList();
            }
            return LoadChanges.describe(dir, info);
        }

        public boolean asks() {
            File dir = dir();
            return dir != null && !LoadChanges.dontShow(dir) && !changes().isEmpty();
        }

        @Override
        public void joinWorld() {
            File dir = dir();
            List<String> keys;
            try {
                keys = dir == null || LoadChanges.dontShow(dir) ? Collections.<String>emptyList() : changes();
            } catch (RuntimeException e) {
                CavesAndCliffsBackport.LOGGER.warn("World list: could not check {} ({}).", this.summary.getFileName(), e.toString());
                keys = Collections.emptyList();
            }
            if (keys.isEmpty()) {
                super.joinWorld();
                return;
            }
            Minecraft.getMinecraft().displayGuiScreen(new LoadWarningScreen(this.list.getGuiWorldSelection(),
                    this.summary.getDisplayName(), dir, keys, new Runnable() {
                        @Override
                        public void run() {
                            Entry.super.joinWorld();
                        }
                    }));
        }
    }
}
