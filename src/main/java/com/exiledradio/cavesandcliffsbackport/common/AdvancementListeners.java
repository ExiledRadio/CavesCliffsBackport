package com.exiledradio.cavesandcliffsbackport.common;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.CriterionProgress;
import net.minecraft.advancements.ICriterionInstance;
import net.minecraft.advancements.ICriterionTrigger;
import net.minecraft.advancements.PlayerAdvancements;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerList;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Players' progress and listeners after this mod changed a loaded vanilla advancement.
 *
 * <p>Not {@code PlayerList.reloadResources}: from a server tick that reloads every player's advancements, and each
 * reload walks the whole advancement list while registering every trigger's listeners.
 * In a large pack a trigger that changed that list while it registered crashed the server with a
 * ConcurrentModificationException. Here only the changed criteria are touched, on the players the server holds
 * advancements for (as reloadResources, fake players included); players who join later read the changed advancement as they load. A player who loaded before the change (an integrated
 * server's first tick, {@code /reload}) dropped the saved progress for criteria the advancement did not have yet, so
 * that progress is read again from the player's file.
 */
public final class AdvancementListeners {

    private static final Field PLAYERS = ReflectionHelper.findField(PlayerList.class, "advancements", "field_192055_p");
    private static final Field PROGRESS_FILE = ReflectionHelper.findField(PlayerAdvancements.class, "progressFile", "field_192757_e");

    private AdvancementListeners() {
    }

    /** The criteria as they are, to pass to {@link #changed} after changing them. */
    public static Map<String, Criterion> criteria(Advancement advancement) {
        return new HashMap<String, Criterion>(advancement.getCriteria());
    }

    /**
     * After criteria were added or replaced (and requirements changed): progress takes the new criteria, listeners on
     * replaced criteria go, and unmet new ones are listened for.
     */
    public static void changed(MinecraftServer server, Advancement advancement, Map<String, Criterion> before) {
        List<String> names = new ArrayList<String>();
        for (Map.Entry<String, Criterion> e : advancement.getCriteria().entrySet()) {
            if (before.get(e.getKey()) != e.getValue()) {
                names.add(e.getKey());
            }
        }
        for (PlayerAdvancements advancements : players(server)) {
            AdvancementProgress progress = advancements.getProgress(advancement);
            boolean wasDone = progress.isDone();
            progress.update(advancement.getCriteria(), advancement.getRequirements());
            Set<String> saved = saved(advancements, advancement);
            for (String name : names) {
                CriterionProgress met = progress.getCriterionProgress(name);
                if (met != null && !met.isObtained() && saved.contains(name)) {
                    met.obtain();
                }
            }
            for (String name : names) {
                Criterion old = before.get(name);
                if (old != null) {
                    unlisten(advancements, advancement, name, old.getCriterionInstance());
                }
            }
            if (progress.isDone()) {
                if (!wasDone) {
                    for (Map.Entry<String, Criterion> e : advancement.getCriteria().entrySet()) {
                        unlisten(advancements, advancement, e.getKey(), e.getValue().getCriterionInstance());
                    }
                }
                continue;
            }
            // A done advancement had no listeners: one no longer done needs all its unmet criteria listened for.
            for (String name : wasDone ? new ArrayList<String>(advancement.getCriteria().keySet()) : names) {
                CriterionProgress met = progress.getCriterionProgress(name);
                if (met != null && !met.isObtained()) {
                    listen(advancements, advancement, name, advancement.getCriteria().get(name).getCriterionInstance());
                }
            }
        }
    }

    /** Before an advancement and its children leave the list: players stop listening for them. */
    public static void removed(MinecraftServer server, Advancement advancement) {
        for (Advancement child : advancement.getChildren()) {
            removed(server, child);
        }
        for (PlayerAdvancements advancements : players(server)) {
            for (Map.Entry<String, Criterion> e : advancement.getCriteria().entrySet()) {
                unlisten(advancements, advancement, e.getKey(), e.getValue().getCriterionInstance());
            }
        }
    }

    /** Every player's advancements the server holds: online players, and fake players other mods made. */
    @SuppressWarnings("unchecked")
    private static List<PlayerAdvancements> players(MinecraftServer server) {
        try {
            return new ArrayList<PlayerAdvancements>(((Map<UUID, PlayerAdvancements>) PLAYERS.get(server.getPlayerList())).values());
        } catch (Exception e) {
            List<PlayerAdvancements> out = new ArrayList<PlayerAdvancements>();
            for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
                out.add(player.getAdvancements());
            }
            return out;
        }
    }

    /** The criteria the player's file has met for this advancement; empty if there is no file or it cannot be read. */
    private static Set<String> saved(PlayerAdvancements advancements, Advancement advancement) {
        try {
            File file = (File) PROGRESS_FILE.get(advancements);
            if (file == null || !file.isFile()) {
                return Collections.emptySet();
            }
            JsonElement root;
            try (Reader in = new InputStreamReader(Files.newInputStream(file.toPath()), StandardCharsets.UTF_8)) {
                root = new JsonParser().parse(in);
            }
            JsonElement entry = root.isJsonObject() ? root.getAsJsonObject().get(advancement.getId().toString()) : null;
            JsonElement criteria = entry != null && entry.isJsonObject() ? entry.getAsJsonObject().get("criteria") : null;
            if (criteria == null || !criteria.isJsonObject()) {
                return Collections.emptySet();
            }
            Set<String> out = new HashSet<String>();
            for (Map.Entry<String, JsonElement> e : ((JsonObject) criteria).entrySet()) {
                out.add(e.getKey());
            }
            return out;
        } catch (Exception e) {
            return Collections.emptySet();
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends ICriterionInstance> void listen(PlayerAdvancements advancements, Advancement advancement, String name, T instance) {
        ICriterionTrigger<T> trigger = (ICriterionTrigger<T>) CriteriaTriggers.get(instance.getId());
        if (trigger != null) {
            trigger.addListener(advancements, new ICriterionTrigger.Listener<T>(instance, advancement, name));
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends ICriterionInstance> void unlisten(PlayerAdvancements advancements, Advancement advancement, String name, T instance) {
        ICriterionTrigger<T> trigger = (ICriterionTrigger<T>) CriteriaTriggers.get(instance.getId());
        if (trigger != null) {
            trigger.removeListener(advancements, new ICriterionTrigger.Listener<T>(instance, advancement, name));
        }
    }
}
