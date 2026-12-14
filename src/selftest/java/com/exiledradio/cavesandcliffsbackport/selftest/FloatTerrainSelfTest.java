package com.exiledradio.cavesandcliffsbackport.selftest;

import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.terrain.ModernTerrain;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ChunkFiller;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Editions;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;
import com.exiledradio.cavesandcliffsbackport.terrain.core.Presets;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;

/**
 * 26.3's float terrain ({@code ground}, part of "all"): columns of vanilla 26.3's getBaseColumn where 1.18.2's double
 * arithmetic gives another block, the column under a plains village's jigsaw that showed it, and which worlds get it:
 * new ones, never one saved before it.
 */
final class FloatTerrainSelfTest implements SelfTest {

    /** Seed, x, z and 26.3's column from y 319 down: each run's kind (air, water, lava, stone) and its highest y. */
    private static final String[][] COLUMNS = {
        {"12345", "-1476", "-2629", "a319w62s47w32s30"},
        {"2026121103", "3258", "-15340", "a319s111a100s94a8s-6"},
        {"-7346534567", "-741", "19202", "a319s140a-34s-43"},
        {"-7346534567", "-12500", "7075", "a319w62s48w23s14"},
        {"-7346534567", "-2148", "201", "a319w62s58"},
        {"-7346534567", "-9539", "-6267", "a319s92a83s77"},
        {"-99", "-1665", "-15389", "a319w62s50w32s31w8s6a-40s-42"},
        {"-99", "-16452", "313", "a319s55a22w19s-5"},
        {"777777777777", "-5387", "-19184", "a319s69a-5s-35"},
        {"314159", "-10185", "-2576", "a319s64"},
        {"314159", "11286", "17051", "a319s101"},
        {"-271828", "8331", "-6915", "a319s89a53s45a28s20a-48s-50"},
        {"12345", "-13606", "-18328", "a319s127a17w13s12a-8s-9"},
        {"12345", "18502", "-19589", "a319s81l-22s-31"},
        {"2026121103", "13988", "15160", "a319w62s54w14s-2a-4s-6"},
        {"-7346534567", "12127", "-14478", "a319s123w14s12a10s9a-34s-36"},
        {"42", "-9206", "-11381", "a319s69w39s25w20s17w16s3a1s-15a-40l-55s-59"},
        {"1", "-10007", "-18593", "a319s109a-14s-31"},
        {"-99", "-975", "-1899", "a319s104a8s7w5s-2a-5s-37"},
        {"-99", "-16299", "-3162", "a319s86a63s62a60s58a53s51a-26l-55s-59"},
    };

    @Override
    public String name() {
        return "ground";
    }

    @Override
    public void run(Check check) throws Exception {
        int all = Editions.ALL & ~Editions.DEEP_FREEZE;
        int old = 0;
        char[] out = new char[384];
        for (String[] c : COLUMNS) {
            long seed = Long.parseLong(c[0]);
            int x = Integer.parseInt(c[1]);
            int z = Integer.parseInt(c[2]);
            ChunkFiller now = new ChunkFiller(new OverworldNoise(seed, all, Presets.NORMAL, true));
            now.baseColumn(x, z, out);
            check.eq(c[3], runs(out, 0), "seed " + seed + " column " + x + ", " + z + " is 26.3's");
            char[] chunk = new char[16 * 16 * 384];
            now.fill(x >> 4, z >> 4, chunk);
            check.eq(c[3], runs(chunk, ((x & 15) * 16 + (z & 15)) * 384), "and so is its chunk's");
            new ChunkFiller(new OverworldNoise(seed, all, Presets.NORMAL)).baseColumn(x, z, out);
            old += c[3].equals(runs(out, 0)) ? 1 : 0;
        }
        check.eq(0, old, "every column tells the two apart");
        check.eq(67, height(true), "seed 12345 at 1211, -346: the ground is 26.3's");
        check.eq(66, height(false), "and a world made before keeps its own there");

        File dir = Files.createTempDirectory("cc-ground").toFile();
        File file = new File(new File(dir, "data"), CavesAndCliffsBackport.MOD_ID + "_terrain.dat");
        try {
            check.ok(ModernTerrain.floatTerrain(dir), "a world with nothing saved yet gets 26.3's arithmetic");
            file.getParentFile().mkdirs();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Terrain", "1.18");
            tag.setString("Biomes", "26.3");
            try (FileOutputStream to = new FileOutputStream(file)) {
                CompressedStreamTools.writeCompressed(tag, to);
            }
            check.ok(!ModernTerrain.floatTerrain(dir), "a world saved before it keeps 1.18.2's");
            ModernTerrain.chooseModern(dir);
            check.ok(ModernTerrain.floatTerrain(dir), "a world whose 1.18 terrain starts now gets 26.3's");
        } finally {
            file.delete();
            file.getParentFile().delete();
            dir.delete();
        }
        if (ModernTerrain.owns(check.world)) {
            check.ok(ModernTerrain.floatTerrain(check.world.getSaveHandler().getWorldDirectory()),
                    "this new world saved its choice");
        }
    }

    private static int height(boolean floats) {
        return new ChunkFiller(new OverworldNoise(12345L, Editions.NONE, Presets.NORMAL, floats)).baseHeight(1211, -346, false);
    }

    private static String runs(char[] blocks, int at) {
        StringBuilder b = new StringBuilder();
        char before = 0;
        for (int y = 319; y >= -64; y--) {
            int code = blocks[at + y + 64];
            char kind = code == ChunkFiller.AIR ? 'a' : code == ChunkFiller.WATER ? 'w' : code == ChunkFiller.LAVA ? 'l' : 's';
            if (kind != before) {
                b.append(kind).append(y);
            }
            before = kind;
        }
        return b.toString();
    }
}
