package com.exiledradio.cavesandcliffsbackport;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.common.Loader;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Changed defaults carried into installed {@code config/cavesandcliffsbackport.cfg} files, from the mod constructor:
 * before Forge's first {@code ConfigManager.sync} reads the file into {@link ModConfig}. Forge writes a default only
 * for a key the file does not have, so without this a changed default never reaches an installed game.
 *
 * <p>Each step runs once per game folder, and only where the value is still the old default: a value someone set
 * is theirs. Which steps ran is kept in {@code config/cavesandcliffsbackport-migrations.txt}, so a name taken out
 * again later stays out.
 *
 * <ul>
 *   <li>1.3.0: {@code height.otherWorldTypes} gains {@code BIOMESOP} (Biomes O' Plenty's world type) where it is still
 *       {@code RTG, OTG}.</li>
 *   <li>1.5.2: it gains {@code LOSTCITIES} and {@code LOSTCITIES_BOP} (The Lost Cities' world types) where it is still
 *       {@code RTG, OTG, BIOMESOP}.</li>
 * </ul>
 */
public final class ConfigMigration {

    static final String BOP_WORLD_TYPE = "1.3.0 height.otherWorldTypes BIOMESOP";
    static final String LOST_CITIES_WORLD_TYPES = "1.5.2 height.otherWorldTypes LOSTCITIES";

    private ConfigMigration() {
    }

    static void run() {
        File dir = Loader.instance().getConfigDir();
        run(new File(dir, CavesAndCliffsBackport.MOD_ID + ".cfg"),
                new File(dir, CavesAndCliffsBackport.MOD_ID + "-migrations.txt"));
    }

    /** @return the steps that changed the config file this time */
    public static List<String> run(File config, File done) {
        List<String> changed = new ArrayList<>();
        Set<String> ran = readDone(done);
        // In order: each step's old default is the list the one before it leaves.
        step(config, ran, changed, BOP_WORLD_TYPE, Arrays.asList("RTG", "OTG"), Arrays.asList("BIOMESOP"),
                "Biomes O' Plenty's world type, the 1.3.0 default. Take it out to keep new Biomes O' Plenty worlds at "
                        + "y 0 to 255.");
        step(config, ran, changed, LOST_CITIES_WORLD_TYPES, Arrays.asList("RTG", "OTG", "BIOMESOP"),
                Arrays.asList("LOSTCITIES", "LOSTCITIES_BOP"),
                "The Lost Cities' world types, the 1.5.2 default. Take them out to keep new Lost Cities worlds at "
                        + "y 0 to 255.");
        writeDone(done, ran);
        return changed;
    }

    private static void step(File config, Set<String> ran, List<String> changed, String step, List<String> oldDefault,
            List<String> added, String what) {
        if (ran.contains(step)) {
            return;
        }
        if (config.isFile()) {
            try {
                if (addWorldTypes(config, oldDefault, added, what)) {
                    changed.add(step);
                }
            } catch (RuntimeException e) {
                CavesAndCliffsBackport.LOGGER.warn("Settings: could not add {} to height.otherWorldTypes", added, e);
                return;
            }
        }
        // A new game folder gets the new default from Forge; marking it here keeps a later removal.
        ran.add(step);
    }

    private static boolean addWorldTypes(File file, List<String> oldDefault, List<String> added, String what) {
        Configuration cfg = new Configuration(file);
        String category = "general.height";
        if (!cfg.hasCategory(category)) {
            return false;
        }
        ConfigCategory height = cfg.getCategory(category);
        Property types = height.get("otherWorldTypes");
        if (types == null || !types.isList()) {
            return false;
        }
        Set<String> names = new LinkedHashSet<>();
        for (String name : types.getStringList()) {
            if (name != null && !name.trim().isEmpty()) {
                names.add(name.trim().toUpperCase(Locale.ROOT));
            }
        }
        if (!names.equals(new LinkedHashSet<>(oldDefault))) {
            return false;
        }
        List<String> values = new ArrayList<>(Arrays.asList(types.getStringList()));
        values.addAll(added);
        types.set(values.toArray(new String[0]));
        cfg.save();
        CavesAndCliffsBackport.LOGGER.info("Settings: height.otherWorldTypes now lists {}: {}", String.join(", ", added), what);
        return true;
    }

    private static Set<String> readDone(File done) {
        Set<String> ran = new LinkedHashSet<>();
        if (done.isFile()) {
            try {
                for (String line : Files.readAllLines(done.toPath(), StandardCharsets.UTF_8)) {
                    if (!line.trim().isEmpty() && !line.startsWith("#")) {
                        ran.add(line.trim());
                    }
                }
            } catch (IOException e) {
                CavesAndCliffsBackport.LOGGER.warn("Settings: could not read {}", done, e);
            }
        }
        return ran;
    }

    private static void writeDone(File done, Set<String> ran) {
        List<String> lines = new ArrayList<>();
        lines.add("# Caves & Cliffs Backport: changed defaults already carried into " + CavesAndCliffsBackport.MOD_ID
                + ".cfg. Each runs once.");
        lines.addAll(ran);
        try {
            File parent = done.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                throw new IOException("could not make " + parent);
            }
            Files.write(done.toPath(), lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            CavesAndCliffsBackport.LOGGER.warn("Settings: could not write {}", done, e);
        }
    }
}
