# Large ore veins for other mods' metals

1.18 added large ore veins: long noise-driven ribbons of copper ore in granite (y 0 to 50) and deepslate iron ore in
tuff (y -60 to -8), with raw ore blocks in them. C&C's 1.18 terrain makes those exactly as vanilla does, in the noise
fill (`terrain/core/ChunkFiller.vein`). This gives other mods' metals veins of their own in the same style
(`height.moddedOreVeins`, 1.2.1). Code: `terrain/core/ModdedVeins` (positions, pure Java), `ores/OreVeins` (metals,
blocks), called from `terrain/ModernGenerator`.

## How they are made

`ModdedVeins` is vanilla's OreVeinifier with noises of its own:

- a toggle noise (as `ore_veininess`: first octave -8, sampled at 1.5x), whose sign picks the band: positive is the
  upper band (y 0 to 50, granite filler), negative the lower (y -60 to -8, tuff filler); 0 outside y -60 to 50, as
  vanilla's;
- two ribbon noises (as `ore_vein_a`/`_b`: octave -7 at 4x), a gap noise (as `ore_gap`), and a positional random;
- per block, vanilla's steps: the edge fade over 20 blocks, the ribbon (`max(|a|, |b|) - 0.08 < 0`), 70% of the ribbon
  solid, richness 0.1 to 0.3 by strength, the gap noise; an ore block, 2% of them the metal's raw ore block, else filler.

All of them are keyed by `cavesandcliffsbackport:modded_ore_*` names off the world's positional random, so they share
nothing with vanilla's noises. Which of a band's metals a vein is comes from a slow 2D selector noise (octave -9), cut
into equal shares from a fixed sample, so each metal has regions of its own and a ribbon changes metal only where it
crosses a region border.

They are placed **after** the chunk is finished (noise, surface, carvers and every 1.18 feature), and only where the
finished chunk has plain stone or deepslate. So nothing vanilla moves: vanilla's veins, ore blobs, caves, aquifers and
features are the same block for block, with or without tech mods, and the noise fill the oracle checks is untouched.
A vein ore is the metal's stone ore, or its deepslate form (O1) where it replaces deepslate.

Shortcuts (same output, measured by checksum): the toggle, which changes over ~170 blocks, is sampled at the chunk's
four corners per 8-block layer and interpolated; a 4x8x4 cell is skipped when its corners' toggle can't reach the
threshold, or when either ribbon noise is 0.08 or more from 0 on one side at all eight corners; the random is drawn
only inside the ribbon.

## Which metals

A metal gets veins when it is listed in `height.moddedOreVeinMetals`, has a raw ore (`deepslate.moddedRawOres`, see
MODDED_RAW_ORES.md) and an ore of it is in the game. Copper, iron and gold are left out: vanilla's veins cover copper and
iron. Gems and Nether and End ores have no raw ore, so no veins.

Default list (only common metals; rare ones like platinum, iridium and mithril would be far too plentiful as veins):

| Band | Metals |
| --- | --- |
| upper: y 0 to 50, granite (like copper) | Tin, Aluminum, Zinc, Nickel |
| lower: y -60 to -8, tuff (like iron) | Lead, Silver, Osmium, Uranium, Thorium, Yellorium |

The ore is the metal's first confirmed stone ore (registration order); `Tin=upper=thermalfoundation:ore:1` picks one.

## Settings (`height`, new chunks)

| Setting | Default | Meaning |
| --- | --- | --- |
| `moddedOreVeins` | true | on/off |
| `moddedOreVeinMetals` | the table above | `Name=upper` or `Name=lower`, optionally `=modid:name[:meta]` for the ore |
| `moddedOreVeinFrequency` | 1.0 (0 to 4) | rock taken as a share of vanilla's veins; other values move the toggle threshold to the matching quantile of a fixed sample |

## Where

- Caves & Cliffs worlds (1.18 terrain): both bands.
- RTG and OTG worlds (C&C's terrain below y 0) and upgraded old worlds: the lower band only, below y 0 (`upgradeChunk`);
  from y 0 up the chunk is the other generator's or the old world's.
- Default and other world types, Cubic Chunks worlds: none. Without 1.18 terrain there is no granite/tuff vein layer
  to match, and Cubic Chunks takes its blocks from the finished codes (as `height.moddedOreHeights` skips it too).
- A world with no listed metal (no tech mods): the pass never runs.

## Volume

`VeinCensus` (tools/terrain) over the noise fill, 6 metals, frequency 1: the modded veins take 0.7x to 1.5x the
blocks of vanilla's veins, by seed (128x128 and 160x160 chunk squares: 42 1.51x, 12345 1.20x, 1 1.15x, 2 1.13x,
3 1.06x, -7346534567 1.35x, 8675309 0.68x). Raw ore blocks are 2.0% of a vein's ore, as vanilla's.

    sh tools/terrain/run.sh VeinCensus <seed> <side> <metals> [frequency]
    python -I tools/packs/veincensus.py <world> [radius]
    python -I tools/packs/veincensus.py --compare <world a> <world b> [radius]

## Tested

- TerrainCheck: ALL IDENTICAL on the four seeds (the fill is untouched).
- Dev self-test `terrain` (stand-in tin): pass 126, fail 0; the compared chunk holds 205 tin vein blocks, exactly
  where `OreVeins.blocks` says.
- Dedicated server `G:/VBPTest/cc-veins` (`run.sh <tag> <radius> <jar> tech|none`; Forge 2847, seed 2026, a 48x48 chunk
  pregen) with Thermal Foundation 2.6.7, Mekanism 9.8.3, Immersive Engineering 0.12-98, Tech Reborn 2.27.3 and
  NuclearCraft 2.19a. Metals found: Tin (NuclearCraft's ore), Aluminum (Tech Reborn's bauxite), Nickel (Thermal),
  Lead (NuclearCraft), Silver (Tech Reborn), Osmium (Mekanism), Uranium and Thorium (NuclearCraft); no ore for Zinc
  and Yellorium. Placed in 2,575 chunks (the server's own count, logged when the world unloads):

  | Metal | Band | Ore | Raw blocks | Filler | y of ore and raw |
  | --- | --- | --- | --- | --- | --- |
  | Tin | upper | 1,442 | 30 | 7,458 | 0 to 48 |
  | Aluminum | upper | 2,486 | 50 | 7,968 | 0 to 49 |
  | Nickel | upper | 3,166 | 66 | 15,063 | 0 to 48 |
  | Lead | lower | 5,305 | 104 | 21,928 | -58 to -8 |
  | Silver | lower | 1,056 | 20 | 4,413 | -57 to -8 |
  | Osmium | lower | 379 | 12 | 1,724 | -57 to -23 |
  | Uranium | lower | 1,543 | 28 | 5,837 | -57 to -18 |
  | Thorium | lower | 19 | 0 | 370 | -48 to -27 |

  15,396 ore and 310 raw ore blocks (2.0%), against vanilla's 198 raw copper and 185 raw iron blocks in the same area
  (about 19,000 vanilla vein ores at the same 2%). The same seed with `moddedOreVeins=false` has no raw tin, lead,
  nickel... blocks at all. `tools/packs/veinmap.py` draws them (G:/VBPTest/cc-veins/veinmap-.png): each metal's
  ribbons in regions of its own.
- No tech mods: the log says no listed metal has an ore, and the pass never runs. The world against one from the
  release-1128 jar before this change differs only as two runs of the old jar differ from each other (glow lichen,
  whose spread order the JVM shuffles, and the features after it: 13,601 blocks in 91 chunks vs 15,357 in 135).
- Not run in game: RTG, OTG and upgraded worlds (same `upgradeChunk` path, below y 0 only).
