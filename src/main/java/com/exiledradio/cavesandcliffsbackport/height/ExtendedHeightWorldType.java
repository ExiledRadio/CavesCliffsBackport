package com.exiledradio.cavesandcliffsbackport.height;

/**
 * For other mods: a {@code WorldType} that implements this gets the Caves & Cliffs height, y -64 to 319, in the
 * overworld, exactly as the Caves & Cliffs world type does: decided once when the world is constructed, saved with
 * the world, and sent to clients through the world type in the join and respawn packets.
 *
 * <p>The world type's own generator fills the extra sections: slot {@link HeightLayout#slot}, base
 * {@link HeightLayout#slotBase}, 24 sections when {@link Heights#isExtended} answers true. When extended height is
 * off this session (config, or a conflicting mod), the world type works as an ordinary 0-255 one.
 */
public interface ExtendedHeightWorldType {
}
