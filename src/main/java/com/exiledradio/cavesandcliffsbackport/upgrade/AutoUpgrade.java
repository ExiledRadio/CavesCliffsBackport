package com.exiledradio.cavesandcliffsbackport.upgrade;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.height.HeightHooks;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldType;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * {@code height.upgradeOldWorlds}: a 0-255 overworld that can be upgraded is upgraded as it opens, as 1.18 upgraded
 * old worlds, without {@code /cavesandcliffs upgradeworld}. It takes the command's backup of level.dat first and then
 * marks the world exactly as the command's confirm does; {@link WorldUpgrade#worldConstructed} switches it in the same
 * call, from the overworld's constructor, before any chunk is loaded or ticked. Server side only, so the same on a
 * dedicated server and in single player.
 *
 * <p>Left alone, each with a log line saying why: a world upgraded or extended already, a new world (no chunks yet),
 * a world type that is neither Default nor in {@code height.otherWorldTypes}, extended height off or refused, and a
 * backup that fails.
 */
@Mod.EventBusSubscriber(modid = CavesAndCliffsBackport.MOD_ID)
public final class AutoUpgrade {

    /** The backup's full path, for the one chat notice after the upgrade (single player). */
    @Nullable
    private static volatile String notice;

    private AutoUpgrade() {
    }

    /** What {@link #run} did. */
    public enum Result {
        /** Marked: the world switches now. */
        UPGRADING,
        /** The setting is off. */
        OFF,
        /** No chunks saved yet: nothing old to upgrade. */
        NEW_WORLD,
        /** Already upgraded, marked or extended. */
        ALREADY,
        /** Its world type can't be upgraded. */
        TYPE,
        /** Extended height is off or refused in this game. */
        REFUSED,
        /** The backup (or the mark) could not be written. */
        FAILED
    }

    /**
     * From {@link WorldUpgrade#worldConstructed} for an overworld with no upgrade state: marks it for the switch when
     * {@code height.upgradeOldWorlds} is on and it can be upgraded.
     */
    public static Result run(File dir, WorldInfo info) {
        Result r = decide(dir, info, true);
        if (r != Result.UPGRADING) {
            return r;
        }
        if (LoadChanges.backupFailed(dir)) {
            CavesAndCliffsBackport.LOGGER.error("Auto upgrade (height.upgradeOldWorlds): skipped, the world's backup "
                    + "could not be made. Nothing was changed; the world keeps y 0-255.");
            return Result.FAILED;
        }
        WorldType type = info.getTerrainType();
        File level = new File(dir, "level.dat");
        File backup = new File(dir, UpgradeCommand.BACKUP);
        try {
            if (!level.isFile()) {
                throw new IOException("no level.dat");
            }
            Files.copy(level.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            CavesAndCliffsBackport.LOGGER.error("Auto upgrade (height.upgradeOldWorlds): skipped, could not back up {} "
                    + "({}). Nothing was changed; the world keeps y 0-255.", level.getAbsolutePath(), e.toString());
            return Result.FAILED;
        }
        if (!WorldUpgrade.markPending(dir)) {
            CavesAndCliffsBackport.LOGGER.error("Auto upgrade (height.upgradeOldWorlds): skipped, could not write the "
                    + "upgrade state in {}. Nothing was changed; the world keeps y 0-255.", new File(dir, "data"));
            return Result.FAILED;
        }
        String path = backup.getAbsolutePath();
        CavesAndCliffsBackport.LOGGER.info("Auto upgrade (height.upgradeOldWorlds): upgrading this {} world to y -64..319 "
                + "as it opens, as 1.18 did. level.dat was backed up as {}. Set height.upgradeOldWorlds=false before "
                + "opening a world to keep it at y 0-255.", type.getName(), path);
        notice = path;
        return Result.UPGRADING;
    }

    /**
     * What {@link #run} would do, with nothing written: {@link Result#UPGRADING} when the world would be upgraded as it
     * opens. For the world list's warning ({@link LoadChanges}). Extended height being off counts as refused here.
     */
    public static Result check(File dir, WorldInfo info) {
        return decide(dir, info, false);
    }

    private static Result decide(File dir, WorldInfo info, boolean log) {
        if (!ModConfig.height.upgradeOldWorlds) {
            return Result.OFF;
        }
        if (!HeightHooks.hasRegions(dir)) {
            return Result.NEW_WORLD;
        }
        if (WorldUpgrade.read(new File(new File(dir, "data"), WorldUpgrade.FILE)) != null) {
            if (log) {
                CavesAndCliffsBackport.LOGGER.info("Auto upgrade (height.upgradeOldWorlds): skipped, this world has an "
                        + "upgrade already.");
            }
            return Result.ALREADY;
        }
        NBTTagCompound saved = WorldUpgrade.read(new File(new File(dir, "data"), HeightHooks.DATA_FILE));
        if (saved != null && saved.getInteger("MinY") != 0) {
            if (log) {
                CavesAndCliffsBackport.LOGGER.info("Auto upgrade (height.upgradeOldWorlds): skipped, this world runs from "
                        + "y -64 to 319 already.");
            }
            return Result.ALREADY;
        }
        WorldType type = info.getTerrainType();
        if (type != WorldType.DEFAULT && !WorldUpgrade.hybridType(type)) {
            if (log) {
                CavesAndCliffsBackport.LOGGER.info("Auto upgrade (height.upgradeOldWorlds): skipped, the world type is {}. "
                        + "Only Default worlds and the types in height.otherWorldTypes are upgraded; the world keeps y 0-255.",
                        type.getName());
            }
            return Result.TYPE;
        }
        String why = WorldUpgrade.refusal();
        if (why != null) {
            if (log) {
                CavesAndCliffsBackport.LOGGER.warn("Auto upgrade (height.upgradeOldWorlds): skipped, {}. The world keeps "
                        + "y 0-255.", why);
            }
            return Result.REFUSED;
        }
        return Result.UPGRADING;
    }

    /** Extended height is off or refused in this game: an old world the setting would upgrade says why it is not. */
    public static void heightOff(@Nullable File dir) {
        if (dir == null || !ModConfig.height.upgradeOldWorlds || !HeightHooks.hasRegions(dir)
                || WorldUpgrade.read(new File(new File(dir, "data"), WorldUpgrade.FILE)) != null) {
            return;
        }
        CavesAndCliffsBackport.LOGGER.warn("Auto upgrade (height.upgradeOldWorlds): skipped, {}. The world keeps y 0-255.",
                WorldUpgrade.refusal());
    }

    /** Single player: the first player in after an upgrade at load is told once, with the backup's path. */
    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        String path = notice;
        if (path == null || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        MinecraftServer server = event.player.getServer();
        if (server == null || !server.isSinglePlayer()) {
            notice = null;
            return;
        }
        notice = null;
        TextComponentString line = new TextComponentString("Caves & Cliffs Backport upgraded this world to y -64 to 319 "
                + "as it opened, as 1.18 did (setting height.upgradeOldWorlds). Explored chunks keep everything from y 0 "
                + "up and get deepslate and caves below as they load. level.dat was backed up as " + path + ".");
        line.getStyle().setColor(TextFormatting.GOLD);
        event.player.sendMessage(line);
    }

    /** For the self-test. */
    @Nullable
    public static String pendingNotice() {
        return notice;
    }
}
