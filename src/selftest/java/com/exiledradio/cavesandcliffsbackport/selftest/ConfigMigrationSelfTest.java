package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.ConfigMigration;
import com.exiledradio.cavesandcliffsbackport.ModConfig;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

/**
 * 1.3.0's changed default for {@code height.otherWorldTypes} (BIOMESOP added) reaches an installed config that still
 * has the old default, once, and nothing else: a list someone edited keeps its names, and a name taken out after the
 * step ran stays out. Runs on copies in a temporary folder, never the game's own config.
 */
public final class ConfigMigrationSelfTest implements SelfTest {

    @Override
    public String name() {
        return "configmigration";
    }

    @Override
    public void run(Check check) throws Exception {
        String[] defaults = new ModConfig.Height().otherWorldTypes;
        check.ok(Arrays.asList(defaults).containsAll(Arrays.asList("BIOMESOP", "LOSTCITIES", "LOSTCITIES_BOP")),
                "the default height.otherWorldTypes lists BIOMESOP and The Lost Cities' types: " + Arrays.toString(defaults));

        File dir = Files.createTempDirectory("ccb-configmigration").toFile();
        try {
            File cfg = new File(dir, "cavesandcliffsbackport.cfg");
            File done = new File(dir, "cavesandcliffsbackport-migrations.txt");

            // An installed 1.2.x config: still the old default.
            write(cfg, "RTG", "OTG");
            List<String> changed = ConfigMigration.run(cfg, done);
            check.eq(2, changed.size(), "the old default RTG, OTG is migrated, both steps: " + changed);
            check.eq(Arrays.asList("RTG", "OTG", "BIOMESOP", "LOSTCITIES", "LOSTCITIES_BOP"), types(cfg),
                    "it now lists BIOMESOP, then The Lost Cities' types, after RTG and OTG");
            check.ok(done.isFile(), "the step is recorded in " + done.getName());

            // Taken out again by the player: the step ran already, so it stays out.
            write(cfg, "RTG", "OTG");
            check.eq(0, ConfigMigration.run(cfg, done).size(), "a second start changes nothing");
            check.eq(Arrays.asList("RTG", "OTG"), types(cfg), "BIOMESOP taken out by hand stays out");

            // An edited list is the player's.
            done.delete();
            write(cfg, "RTG");
            check.eq(0, ConfigMigration.run(cfg, done).size(), "an edited list (RTG alone) is left alone");
            check.eq(Arrays.asList("RTG"), types(cfg), "RTG alone stays RTG alone");
            done.delete();
            write(cfg, "RTG", "OTG", "amplified");
            ConfigMigration.run(cfg, done);
            check.eq(Arrays.asList("RTG", "OTG", "amplified"), types(cfg), "RTG, OTG, amplified stays as it is");

            // Case and spacing as Forge might read a hand-edited file.
            done.delete();
            write(cfg, " rtg ", "OTG");
            check.eq(2, ConfigMigration.run(cfg, done).size(), "rtg in another case still counts as the old default");

            // A 1.3.0 to 1.5.1 config: BIOMESOP's step ran, the list is still that default.
            done.delete();
            Files.write(done.toPath(), Arrays.asList("1.3.0 height.otherWorldTypes BIOMESOP"), StandardCharsets.UTF_8);
            write(cfg, "RTG", "OTG", "BIOMESOP");
            check.eq(Arrays.asList("1.5.2 height.otherWorldTypes LOSTCITIES"), ConfigMigration.run(cfg, done),
                    "RTG, OTG, BIOMESOP gets the 1.5.2 step only");
            check.eq(Arrays.asList("RTG", "OTG", "BIOMESOP", "LOSTCITIES", "LOSTCITIES_BOP"), types(cfg),
                    "it now lists The Lost Cities' types");
            done.delete();
            Files.write(done.toPath(), Arrays.asList("1.3.0 height.otherWorldTypes BIOMESOP"), StandardCharsets.UTF_8);
            write(cfg, "RTG", "OTG");
            check.eq(0, ConfigMigration.run(cfg, done).size(), "BIOMESOP taken out by hand: the 1.5.2 step leaves it too");
            check.eq(Arrays.asList("RTG", "OTG"), types(cfg), "RTG, OTG stays as it is");

            // A new game folder: no config yet. Forge writes the new default; the step is marked so a later removal
            // stays.
            done.delete();
            cfg.delete();
            check.eq(0, ConfigMigration.run(cfg, done).size(), "no config file: nothing to change");
            check.ok(!cfg.exists(), "no config file is made by the migration");
            check.ok(done.isFile() && new String(Files.readAllBytes(done.toPath()), StandardCharsets.UTF_8)
                    .contains("BIOMESOP") && new String(Files.readAllBytes(done.toPath()), StandardCharsets.UTF_8)
                    .contains("LOSTCITIES"), "a new game folder has both steps marked as run");
        } finally {
            for (File f : dir.listFiles()) {
                f.delete();
            }
            dir.delete();
        }
    }

    private static void write(File cfg, String... types) throws IOException {
        StringBuilder s = new StringBuilder("# Configuration file\n\ngeneral {\n\n    height {\n        S:otherWorldTypes <\n");
        for (String t : types) {
            s.append("            ").append(t).append('\n');
        }
        s.append("         >\n    }\n\n}\n\n");
        Files.write(cfg.toPath(), s.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static List<String> types(File cfg) {
        net.minecraftforge.common.config.Configuration c = new net.minecraftforge.common.config.Configuration(cfg);
        return Arrays.asList(c.getCategory("general.height").get("otherWorldTypes").getStringList());
    }
}
