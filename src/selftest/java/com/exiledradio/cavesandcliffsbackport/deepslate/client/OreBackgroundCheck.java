package com.exiledradio.cavesandcliffsbackport.deepslate.client;

import com.exiledradio.cavesandcliffsbackport.selftest.Check;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;

/** The image work of {@link OreBackground} on this mod's own deepslate ores: only the rock changes. */
public final class OreBackgroundCheck {

    private OreBackgroundCheck() {
    }

    private static BufferedImage texture(String name) throws IOException {
        return OrePainter.argb(ImageIO.read(OreBackgroundCheck.class.getResource("/assets/cavesandcliffsbackport/textures/block/" + name + ".png")));
    }

    public static void run(Check c) {
        try {
            BufferedImage deepslate = texture("deepslate");
            BufferedImage pack = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
            for (int i = 0; i < 1024; i++) {
                pack.setRGB(i % 32, i / 32, 0xFF6000A0 | i % 7 << 8);
            }
            for (String ore : new String[] {"coal", "iron", "gold", "copper", "redstone", "lapis", "emerald", "diamond"}) {
                BufferedImage was = texture("deepslate_" + ore + "_ore");
                BufferedImage now = OreBackground.swap(was, Arrays.asList(new OreBackground.Rock(deepslate, pack), new OreBackground.Rock(pack, pack)));
                c.ok(now != null && now.getWidth() == 32, "ore backgrounds: deepslate " + ore + " ore gets a 32x pack's deepslate at its own size");
                if (now == null) {
                    continue;
                }
                int rock = 0, wrong = 0;
                for (int i = 0; i < 1024; i++) {
                    int x = i % 32, y = i / 32, p = now.getRGB(x, y);
                    if (p == pack.getRGB(x, y)) {
                        rock++;
                    } else if (p != was.getRGB(x / 2, y / 2)) {
                        wrong++;
                    }
                }
                c.eq(0, wrong, "ore backgrounds: every pixel of " + ore + " is the pack's rock or the ore's own");
                c.ok(rock > 256 && rock < 1000, "ore backgrounds: both rock and " + ore + " are left");
                c.ok(OreBackground.swap(was, Arrays.asList(new OreBackground.Rock(deepslate, deepslate), new OreBackground.Rock(pack, deepslate))) == null,
                        "ore backgrounds: " + ore + " stays as it is on the deepslate in use");
            }
            c.ok(OreBackground.swap(texture("tuff"), Arrays.asList(new OreBackground.Rock(deepslate, pack))) == null, "ore backgrounds: tuff is not drawn on deepslate");
        } catch (IOException | RuntimeException e) {
            c.ok(false, "ore backgrounds: " + e);
        }
    }
}
