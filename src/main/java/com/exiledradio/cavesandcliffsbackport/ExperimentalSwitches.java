package com.exiledradio.cavesandcliffsbackport;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;

/**
 * Experimental switches: on when the JVM property is true, or when config/backport-experimental.properties (in the
 * game folder) sets the same key to true. Plain Java only: the coremod reads it before Minecraft's classes load.
 */
public final class ExperimentalSwitches {

    private static final Properties FILE = load();

    private ExperimentalSwitches() {
    }

    public static boolean on(String key) {
        return Boolean.getBoolean(key) || Boolean.parseBoolean(FILE.getProperty(key, "false").trim());
    }

    private static Properties load() {
        Properties properties = new Properties();
        File file = new File("config", "backport-experimental.properties");
        if (file.isFile()) {
            try (InputStream in = new FileInputStream(file)) {
                properties.load(in);
            } catch (Exception ignored) {
                // unreadable: everything stays off
            }
        }
        return properties;
    }
}
