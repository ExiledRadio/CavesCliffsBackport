package com.exiledradio.cavesandcliffsbackport.deepslate.client;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Dev tool: runs {@link OreBackground} (the game's own code) on ore textures and writes a sheet of before / after pairs.
 * <pre>OreBackgroundTool &lt;sheet.png&gt; &lt;stone looks, comma list&gt; &lt;stone now&gt; &lt;deepslate look&gt; &lt;deepslate now&gt; &lt;mod jar or folder of pngs&gt;...</pre>
 */
public final class OreBackgroundTool {

    public static void main(String[] a) throws Exception {
        List<OreBackground.Rock> rocks = new ArrayList<OreBackground.Rock>();
        BufferedImage stone = png(a[2]), deep = png(a[4]);
        for (String s : a[1].split(",")) {
            rocks.add(new OreBackground.Rock(png(s), stone));
        }
        rocks.add(new OreBackground.Rock(stone, stone));
        rocks.add(new OreBackground.Rock(png(a[3]), deep));
        rocks.add(new OreBackground.Rock(deep, deep));
        Map<String, BufferedImage> in = new TreeMap<String, BufferedImage>();
        for (int i = 5; i < a.length; i++) {
            File f = new File(a[i]);
            if (f.isDirectory()) {
                for (File p : f.listFiles()) {
                    if (p.getName().endsWith(".png") && p.getName().contains("ore")) {
                        in.put(f.getName() + "/" + p.getName(), OrePainter.argb(ImageIO.read(p)));
                    }
                }
                continue;
            }
            try (ZipFile z = new ZipFile(f)) {
                for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                    ZipEntry n = e.nextElement();
                    if (n.getName().matches("assets/[^/]+/textures/blocks?/(.*/)?([^/]*_)?ore(_[^/]*)?\\.png|assets/[^/]+/textures/blocks?/ores?/[^/]*\\.png")) {
                        BufferedImage img = ImageIO.read(z.getInputStream(n));
                        if (img != null) {
                            in.put(n.getName().substring(7), OrePainter.argb(img));
                        }
                    }
                }
            }
        }
        List<BufferedImage[]> pairs = new ArrayList<BufferedImage[]>();
        int kept = 0;
        for (Map.Entry<String, BufferedImage> e : in.entrySet()) {
            BufferedImage out = OreBackground.swap(e.getValue(), rocks);
            System.out.println((out == null ? "kept    " : "swapped ") + e.getKey());
            if (out == null) {
                kept++;
            } else {
                pairs.add(new BufferedImage[] {e.getValue(), out});
            }
        }
        System.out.println("swapped " + pairs.size() + ", kept " + kept);
        int cell = 64, gap = 6, cols = 8;
        BufferedImage sheet = new BufferedImage(cols * (2 * cell + 2 * gap) + gap, ((pairs.size() + cols - 1) / cols) * (cell + gap) + gap, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(20, 20, 60));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        for (int i = 0; i < pairs.size(); i++) {
            for (int j = 0; j < 2; j++) {
                BufferedImage p = pairs.get(i)[j];
                int f = OrePainter.frame(p);
                g.drawImage(p.getSubimage(0, 0, p.getWidth(), f), gap + i % cols * (2 * cell + 2 * gap) + j * (cell + 2), gap + i / cols * (cell + gap), cell, cell, null);
            }
        }
        ImageIO.write(sheet, "png", new File(a[0]));
    }

    private static BufferedImage png(String f) throws Exception {
        return OrePainter.argb(ImageIO.read(new File(f)));
    }
}
