package com.exiledradio.cavesandcliffsbackport.height.compat;

import com.exiledradio.cavesandcliffsbackport.height.HeightLayout;
import com.exiledradio.cavesandcliffsbackport.height.Heights;
import com.exiledradio.cavesandcliffsbackport.height.asm.HeightCorePlugin;
import net.minecraft.world.World;

import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pulsar Lighting Engine (0.7.x, Cleanroom) in a Caves &amp; Cliffs world (patches in {@code
 * height.asm.ModCompatPatches.PulsarHeightPatch} and {@code PulsarChunkPatch}).
 *
 * <p>Pulsar replaces the light engine and keeps its own light per section. It asks {@code
 * com.sumirelabs.pulsar.util.WorldUtil.getHeightContext(World)} which sections a world has and where each sits in a
 * chunk's {@code storageArrays}; it knows Cave Biomes' and Depths Update's heights and answers vanilla's 0-15 for any
 * other world. In an extended world (24 storage slots) the vanilla answer left the sections below y 0 unlit, and the
 * vanilla-style reads in its {@code Chunk.getLightFor} indexed {@code storageArrays[y >> 4]} with a negative index
 * (a cockroach of Alex's Mobs checking its spawn light at y -20: "Index -2 out of bounds for length 24").
 *
 * <p>{@link #heightContext} answers Caves &amp; Cliffs' layout instead ({@link HeightLayout}: sections -4..19, slots
 * 20-23 for y -64..-1, 0-19 for y 0..319), built with Pulsar's own {@code WorldHeightContext.mapped}. Any other world
 * keeps Pulsar's answer.
 */
public final class PulsarHooks {

    private static final String CONTEXT = "com.sumirelabs.pulsar.util.WorldHeightContext";
    /** Pulsar's contexts by (min section, max section), built once each. */
    private static final ConcurrentHashMap<Long, Object> CONTEXTS = new ConcurrentHashMap<Long, Object>();
    private static volatile Method mapped;
    private static volatile boolean failed;

    private PulsarHooks() {
    }

    /**
     * {@code WorldUtil.getHeightContext(World)}, at each return: Pulsar's answer {@code pulsars}, or Caves &amp; Cliffs'
     * layout in an extended world.
     */
    public static Object heightContext(Object pulsars, World world) {
        if (failed || !Heights.isExtended(world)) {
            return pulsars;
        }
        final int min = Heights.minSection(world);
        final int max = Heights.maxSection(world) - 1;
        long key = ((long) min << 32) | (max & 0xFFFFFFFFL);
        Object context = CONTEXTS.get(key);
        if (context != null) {
            return context;
        }
        try {
            Method m = mapped;
            if (m == null) {
                Class<?> c = pulsars != null ? pulsars.getClass()
                        : Class.forName(CONTEXT, true, PulsarHooks.class.getClassLoader());
                m = c.getMethod("mapped", int.class, int.class, int[].class);
                mapped = m;
            }
            int[] slots = new int[max - min + 1];
            for (int i = 0; i < slots.length; i++) {
                slots[i] = HeightLayout.sectionSlot(min + i);
            }
            context = m.invoke(null, min, max, slots);
            Object raced = CONTEXTS.putIfAbsent(key, context);
            if (raced == null) {
                HeightCorePlugin.LOG.info("Extended height: Pulsar lights sections {}..{} (y {} to {}).", min, max,
                        min << 4, (max << 4) + 15);
            }
            return raced != null ? raced : context;
        } catch (Throwable t) {
            failed = true;
            HeightCorePlugin.LOG.error("Extended height: could not give Pulsar the world's height; Pulsar keeps its own"
                    + " (sections below y 0 are not lit by it).", t);
            return pulsars;
        }
    }
}
