package com.exiledradio.cavesandcliffsbackport.upgrade;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.storage.WorldInfo;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Whether this mod will change an existing world as it opens, and how: one query for the world list's warning
 * (single player, {@code upgrade.client.LoadWarningScreen}) and the server's log. {@link AutoUpgrade}
 * ({@code height.upgradeOldWorlds}) is built in; other parts of the mod that change old worlds at load register a
 * {@link Source}.
 *
 * <p>A world that would change is copied whole into a zip first, once, at load ({@link #atLoad}), as modern vanilla's
 * "Backup and load" does: {@code backups/<date>_<folder>.zip} next to {@code saves} in single player, next to the
 * world folder on a server. Its path, and the player's "don't show this again", are kept in the world's own
 * {@code data/cavesandcliffsbackport_loadwarning.dat}, so each world asks once.
 */
public final class LoadChanges {

    /** One part of the mod that changes old worlds as they open. */
    public interface Source {
        /**
         * A translation key for one plain line saying what changes in this world as it opens, or null when nothing
         * does. Must write nothing and be cheap: it runs from the world list (no server, no World) and at load.
         */
        @Nullable
        String change(File worldDir, WorldInfo info);
    }

    public static final String FILE = CavesAndCliffsBackport.MOD_ID + "_loadwarning.dat";
    public static final String UPGRADE = "gui.cavesandcliffsbackport.loadwarning.upgrade";

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<Source>();
    private static final Set<String> FAILED = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private LoadChanges() {
    }

    public static void register(Source source) {
        SOURCES.add(source);
    }

    /** The translation keys of what changes in this world as it opens; empty when nothing does. Writes nothing. */
    public static List<String> describe(File dir, WorldInfo info) {
        List<String> keys = new ArrayList<String>();
        if (AutoUpgrade.check(dir, info) == AutoUpgrade.Result.UPGRADING) {
            keys.add(UPGRADE);
        }
        for (Source s : SOURCES) {
            try {
                String key = s.change(dir, info);
                if (key != null && !keys.contains(key)) {
                    keys.add(key);
                }
            } catch (RuntimeException e) {
                CavesAndCliffsBackport.LOGGER.error("Load changes: {} failed for {}", s, dir, e);
            }
        }
        return keys;
    }

    /** Whether the player ticked "Don't show this again" for this world. */
    public static boolean dontShow(File dir) {
        NBTTagCompound tag = read(dir);
        return tag != null && tag.getBoolean("DontShow");
    }

    public static boolean setDontShow(File dir) {
        NBTTagCompound tag = read(dir);
        if (tag == null) {
            tag = new NBTTagCompound();
        }
        tag.setBoolean("DontShow", true);
        return WorldUpgrade.writeAtomic(file(dir), tag);
    }

    /** The backup made for this world's changes, or null when none was made yet. */
    @Nullable
    public static String backup(File dir) {
        NBTTagCompound tag = read(dir);
        return tag == null || !tag.hasKey("Backup") ? null : tag.getString("Backup");
    }

    /** Where this world's backup goes: {@code backups} beside {@code saves}, or beside a server's world folder. */
    public static File backupDir(File dir) {
        File root = dir.getAbsoluteFile().toPath().normalize().toFile().getParentFile();
        if (root != null && "saves".equals(root.getName()) && root.getParentFile() != null) {
            root = root.getParentFile();
        }
        return new File(root, "backups");
    }

    /** Whether this world's backup failed at this load: nothing may change it then. */
    public static boolean backupFailed(File dir) {
        return FAILED.contains(dir.getAbsolutePath());
    }

    /**
     * The overworld at load (server thread, before anything changes it): says what changes and, the first time, zips the
     * whole world. On a dedicated server this log is the warning; in single player the world list showed it.
     */
    public static void atLoad(File dir, WorldInfo info) {
        FAILED.remove(dir.getAbsolutePath());
        List<String> keys = describe(dir, info);
        if (keys.isEmpty()) {
            return;
        }
        String done = backup(dir);
        for (String key : keys) {
            CavesAndCliffsBackport.LOGGER.warn("This world changes as it opens: {}", english(key));
        }
        if (done != null && new File(done).isFile()) {
            CavesAndCliffsBackport.LOGGER.info("The world's backup from before these changes is {}.", done);
            return;
        }
        File zip;
        long start = System.currentTimeMillis();
        try {
            zip = zip(dir, backupDir(dir));
        } catch (IOException | RuntimeException e) {
            FAILED.add(dir.getAbsolutePath());
            CavesAndCliffsBackport.LOGGER.error("Could not back up the world to {} ({}). It is left as it is: nothing "
                    + "above is done at this load.", backupDir(dir).getAbsolutePath(), e.toString());
            return;
        }
        NBTTagCompound tag = read(dir);
        if (tag == null) {
            tag = new NBTTagCompound();
        }
        tag.setString("Backup", zip.getAbsolutePath());
        tag.setLong("BackupTime", System.currentTimeMillis());
        WorldUpgrade.writeAtomic(file(dir), tag);
        CavesAndCliffsBackport.LOGGER.warn("The whole world was backed up first, to {} ({} MB, {} s).",
                zip.getAbsolutePath(), zip.length() / (1024 * 1024), (System.currentTimeMillis() - start) / 1000);
    }

    /** Zips the world folder (all but session.lock) as {@code <date>_<folder>.zip}, entries under the folder's name. */
    static File zip(File dir, File into) throws IOException {
        final Path base = dir.getAbsoluteFile().toPath();
        final String name = base.getFileName().toString();
        if (!into.isDirectory() && !into.mkdirs()) {
            throw new IOException("could not make " + into);
        }
        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
        File zip = new File(into, stamp + "_" + name + ".zip");
        for (int i = 1; zip.exists(); i++) {
            zip = new File(into, stamp + "_" + name + "_" + i + ".zip");
        }
        File tmp = new File(into, zip.getName() + ".part");
        try (OutputStream out = Files.newOutputStream(tmp.toPath());
             final ZipOutputStream z = new ZipOutputStream(out)) {
            Files.walkFileTree(base, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (!"session.lock".equals(file.getFileName().toString())) {
                        String rel = base.relativize(file).toString().replace(File.separatorChar, '/');
                        z.putNextEntry(new ZipEntry(name + "/" + rel));
                        Files.copy(file, z);
                        z.closeEntry();
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException | RuntimeException e) {
            tmp.delete();
            throw e;
        }
        Files.move(tmp.toPath(), zip.toPath());
        return zip;
    }

    @SuppressWarnings("deprecation")
    private static String english(String key) {
        String s = net.minecraft.util.text.translation.I18n.translateToLocal(key);
        return s == null || s.equals(key) ? key : s;
    }

    private static File file(File dir) {
        return new File(new File(dir, "data"), FILE);
    }

    @Nullable
    private static NBTTagCompound read(File dir) {
        return WorldUpgrade.read(file(dir));
    }
}
