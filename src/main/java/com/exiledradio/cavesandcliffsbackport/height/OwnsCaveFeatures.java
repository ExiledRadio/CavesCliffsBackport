package com.exiledradio.cavesandcliffsbackport.height;

/**
 * For other mods: a chunk generator that implements this places its own caves, ores and stone layers, so this mod's
 * world generators (lush and dripstone caves, geodes, copper ore, powder snow, the deepslate layer) stay out of its
 * world, exactly as they do for the Caves &amp; Cliffs 1.18 terrain. See {@code terrain.ModernTerrain.owns}.
 */
public interface OwnsCaveFeatures {
}
