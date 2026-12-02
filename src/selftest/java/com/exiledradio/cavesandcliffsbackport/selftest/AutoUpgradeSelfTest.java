package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.ModConfig;
import com.exiledradio.cavesandcliffsbackport.height.HeightHooks;
import com.exiledradio.cavesandcliffsbackport.upgrade.AutoUpgrade;
import com.exiledradio.cavesandcliffsbackport.upgrade.LoadChanges;
import com.exiledradio.cavesandcliffsbackport.upgrade.UpgradeCommand;
import com.exiledradio.cavesandcliffsbackport.upgrade.WorldUpgrade;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldType;
import net.minecraft.world.storage.WorldInfo;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;

/**
 * {@code height.upgradeOldWorlds}: an old 0-255 world folder (regions, level.dat, no upgrade state) is backed up and
 * marked for the switch as it opens, exactly as {@code /cavesandcliffs upgradeworld confirm} marks it; with the setting
 * off nothing is written. New worlds, worlds upgraded or extended already and other world types are left alone.
 * Runs {@link AutoUpgrade#run} on fixture folders in a temporary directory, never the game's world.
 */
public final class AutoUpgradeSelfTest implements SelfTest {

    @Override
    public String name() {
        return "autoupgrade";
    }

    @Override
    public void run(Check check) throws Exception {
        check.ok(new ModConfig.Height().upgradeOldWorlds, "height.upgradeOldWorlds is on by default");

        boolean was = ModConfig.height.upgradeOldWorlds;
        File root = Files.createTempDirectory("ccb-autoupgrade").toFile();
        try {
            WorldInfo info = new WorldInfo(check.world.getWorldInfo().cloneNBTCompound(null));
            info.setTerrainType(WorldType.DEFAULT);

            // Switch on: an old Default world is backed up and marked.
            ModConfig.height.upgradeOldWorlds = true;
            File old = oldWorld(root, "old", 0);
            check.eq(AutoUpgrade.Result.UPGRADING, AutoUpgrade.run(old, info), "an old Default world is upgraded");
            File backup = new File(old, UpgradeCommand.BACKUP);
            check.ok(backup.isFile() && backup.length() == new File(old, "level.dat").length(),
                    "level.dat is backed up as " + UpgradeCommand.BACKUP);
            NBTTagCompound state = read(new File(new File(old, "data"), WorldUpgrade.FILE));
            check.ok(state != null && "pending".equalsIgnoreCase(state.getString("State")),
                    "the world is marked pending, as the command marks it: " + state);
            check.eq(backup.getAbsolutePath(), AutoUpgrade.pendingNotice(), "the chat notice names the backup");
            check.eq(AutoUpgrade.Result.ALREADY, AutoUpgrade.run(old, info), "a marked world is not marked twice");

            // Switch off: nothing written.
            ModConfig.height.upgradeOldWorlds = false;
            File off = oldWorld(root, "off", 0);
            check.eq(AutoUpgrade.Result.OFF, AutoUpgrade.run(off, info), "with the switch off the world is left alone");
            check.ok(!new File(off, UpgradeCommand.BACKUP).exists(), "with the switch off no backup is taken");
            check.ok(!new File(new File(off, "data"), WorldUpgrade.FILE).exists(),
                    "with the switch off no upgrade state is written");
            ModConfig.height.upgradeOldWorlds = true;

            // Left alone with the switch on.
            File fresh = new File(root, "fresh");
            fresh.mkdirs();
            check.eq(AutoUpgrade.Result.NEW_WORLD, AutoUpgrade.run(fresh, info), "a world with no chunks is left alone");
            check.eq(AutoUpgrade.Result.ALREADY, AutoUpgrade.run(oldWorld(root, "extended", -64), info),
                    "a world already at y -64..319 is left alone");
            WorldInfo flat = new WorldInfo(info.cloneNBTCompound(null));
            flat.setTerrainType(WorldType.FLAT);
            File flatDir = oldWorld(root, "flat", 0);
            check.eq(AutoUpgrade.Result.TYPE, AutoUpgrade.run(flatDir, flat), "a Superflat world is left alone");
            check.ok(!new File(flatDir, UpgradeCommand.BACKUP).exists(), "a Superflat world gets no backup");
            File noLevel = oldWorld(root, "nolevel", 0);
            new File(noLevel, "level.dat").delete();
            check.eq(AutoUpgrade.Result.FAILED, AutoUpgrade.run(noLevel, info), "no backup, no upgrade");
            check.ok(!new File(new File(noLevel, "data"), WorldUpgrade.FILE).exists(),
                    "a failed backup leaves the world unmarked");
            // The load warning's query and the whole-world zip (LoadChanges), as a server opens an old world.
            File zipme = oldWorld(root, "zipme", 0);
            check.ok(LoadChanges.describe(zipme, info).contains(LoadChanges.UPGRADE), "an old world says it is upgraded");
            check.ok(LoadChanges.describe(oldWorld(root, "extended2", -64), info).isEmpty(),
                    "an extended world says nothing changes");
            check.ok(!new File(new File(zipme, "data"), WorldUpgrade.FILE).exists(), "the query writes nothing");
            LoadChanges.atLoad(zipme, info);
            File[] zips = new File(root, "backups").listFiles();
            check.ok(zips != null && zips.length == 1 && zips[0].getName().endsWith("_zipme.zip"),
                    "the whole world is zipped into backups beside it first");
            if (zips != null && zips.length == 1) {
                try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(zips[0])) {
                    check.ok(z.getEntry("zipme/level.dat") != null && z.getEntry("zipme/region/r.0.0.mca") != null,
                            "the zip holds level.dat and the regions under the folder's name");
                }
                check.eq(zips[0].getAbsolutePath(), LoadChanges.backup(zipme), "the world remembers its backup");
            }
            check.ok(!LoadChanges.backupFailed(zipme), "the backup did not fail");
            LoadChanges.atLoad(zipme, info);
            zips = new File(root, "backups").listFiles();
            check.ok(zips != null && zips.length == 1, "a second load makes no second zip");
            check.ok(!LoadChanges.dontShow(zipme), "\"don't show this again\" is off until ticked");
            LoadChanges.setDontShow(zipme);
            check.ok(LoadChanges.dontShow(zipme), "\"don't show this again\" is kept in the world");

            if (WorldUpgrade.hybridType(WorldType.byName("BIOMESOP"))) {
                WorldInfo bop = new WorldInfo(info.cloneNBTCompound(null));
                bop.setTerrainType(WorldType.byName("BIOMESOP"));
                check.eq(AutoUpgrade.Result.UPGRADING, AutoUpgrade.run(oldWorld(root, "bop", 0), bop),
                        "an old BIOMESOP world is upgraded");
            }
        } finally {
            ModConfig.height.upgradeOldWorlds = was;
            delete(root);
        }
    }

    /** A world folder from before: a region file, level.dat and, as every world C&C has opened, a height file. */
    private static File oldWorld(File root, String name, int minY) throws IOException {
        File dir = new File(root, name);
        new File(dir, "region").mkdirs();
        new File(dir, "data").mkdirs();
        Files.write(new File(new File(dir, "region"), "r.0.0.mca").toPath(), new byte[8192]);
        NBTTagCompound level = new NBTTagCompound();
        level.setTag("Data", new NBTTagCompound());
        write(new File(dir, "level.dat"), level);
        NBTTagCompound height = new NBTTagCompound();
        height.setInteger("MinY", minY);
        height.setInteger("MaxY", minY == 0 ? 256 : 320);
        write(new File(new File(dir, "data"), HeightHooks.DATA_FILE), height);
        return dir;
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

    private static void delete(File f) {
        File[] kids = f.listFiles();
        if (kids != null) {
            for (File k : kids) {
                delete(k);
            }
        }
        f.delete();
    }
}
