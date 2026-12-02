# 1.18 caves in 1.12 terrain (plan, not built)

Request (the user, relayed 2026-12-02): "I'm going to add several config tweaks to exactly what you want out of it.
tweaks will involve override 1.12.2 caves and stuff like that, with on or off states. override on by default so even
default worlds get 1.12.2 caves, just not the surface terrain"

Reading (to confirm with the user): "override 1.12.2 caves" means 1.18's caves **replace** 1.12.2's. A Default world
keeps 1.12.2's surface (hills, biomes, rivers, oceans) and gets 1.18's caves underground. This is the alternative that
`EXTENDED_HEIGHT.md` section 10 names and did not build ("1.18's caves and aquifers from their surface down").
It builds on `docs/CAVE_WEIGHTS.md` (branch `claude/cc-cave-weights`): all the chances and Y ranges there apply.

## 1. Switches

All in the `caves` category, `@Setting.NewChunks`, server side.

| Setting | Default | What it changes |
|---|---|---|
| `override112Caves` | true | Master switch. On: in 1.12-terrain worlds, 1.12's `MapGenCaves` and `MapGenRavine` are replaced by the parts below. Off: 1.12's caves and ravines, with the `oldCave*` / `oldRavine*` settings. |
| `overrideNoiseCaves` | true | Cheese, spaghetti, noodle and entrance caves are carved into the 1.12 terrain. The per-kind switches and Y ranges from `CAVE_WEIGHTS.md` apply. |
| `overrideCarvers` | true | 1.18's `cave`, `cave_extra_underground` and `canyon` carvers in place of 1.12's caves and ravines. `caveChance` and the other carver settings apply. Off, with the master on: no carvers at all, only noise caves. |
| `overrideAquifers` | true | Carved space below sea level gets 1.18's aquifers: water pockets at their own levels, lava pockets deep down, and stone barriers between them. Off: 1.12's rule, air with lava at y 10 and below. |
| `overrideSurfaceOpenings` | true | Caves may open at the surface on land as in 1.18 (entrances and carvers). Off: nothing is carved within 8 blocks of the 1.12 surface, so the surface stays exactly 1.12's. |

**Cave biomes: no switch (recommended).** In 1.12 worlds the 1.17 cave regions (`common/CaveRegions`, weights on Core's
page) already put lush and dripstone decoration in whatever caves exist, so they fill the new caves on their own. 1.18's
climate cave biomes need 3D biomes, which a 0-255 world does not store. Adding them would be its own task.

**Which worlds.** Any world whose generator gets its cave carver from `InitMapGenEvent` as vanilla's exact class:
Default, Large Biomes, Amplified, and Customized (when its caves are on). Biomes O' Plenty and RTG are believed to
build vanilla's carver the same way, which needs checking in their jars before building. A world type with its
own cave code (OTG) or another cave mod's carver is left alone, like the 1.12 wrappers in `CAVE_WEIGHTS.md`. The
Caves & Cliffs world type already has 1.18's caves, and an upgraded Default world becomes that type, so neither is
affected.

**Existing worlds (decision needed).** With the master on by default, an existing Default world would get 1.18 caves
in every chunk it generates after the update. Tunnels would stop at the edge of the explored area, and the world would
mix two kinds of caves. Recommended: the override applies only to worlds created with it on. The choice is saved per
world in `data/`, the same way the height and terrain choices are, and an existing world keeps 1.12 caves unless an
operator turns it on. The other option is to let the switch decide for every world at every start.

### Seed parity (Chunkbase 1.12)

| | With the override on |
|---|---|
| Biomes | Same. Nothing reads caves. |
| Structure positions (villages, temples, strongholds, mineshafts, monuments, mansions) | Same. 1.12 places them from the seed and the biomes. |
| Surface heights | Same, except where an entrance or carver opens the surface. 1.12's ravines do this too. `overrideSurfaceOpenings` off keeps the surface exact. |
| Dungeons, lakes, ores, and other population | Move. They are placed after carving and read where air is, as they already do with 1.12's caves. Any 1.12 dungeon spots Chunkbase shows would be off. |
| Caves | 1.18's, not 1.12's. This is the point of the change. |

This breaks the family rule that defaults keep vanilla's world for a seed. It happens only underground, and it is what
the user asked for with "on by default". The master switch off restores 1.12 block for block.

### Old chunks

Chunks already generated never change: the override runs only while a chunk is generated. Where new chunks meet old
ones, 1.18 tunnels stop at the border, as any cave mod's do when added to a world. A carver that starts in an old chunk
can still reach into a new chunk.

## 2. How 1.18 caves are carved into 1.12 terrain

**Hook.** `InitMapGenEvent` CAVE: the vanilla `MapGenCaves` is replaced by a `ModernCaves` carver (a `MapGenBase`).
RAVINE: with `overrideCarvers` on, the ravine generator is replaced by an empty one, because `canyon` is among the 1.18
carvers. `ChunkGeneratorOverworld.generateChunk` calls the carver after the 1.12 terrain and surface blocks are in the
`ChunkPrimer` and before structures record their starts, so nothing else in the 1.12 order changes.

**Per chunk** (`ModernCaves.generate(world, cx, cz, primer)`):
1. Read each column's 1.12 surface from the primer: the top solid block, and whether a fluid lies over it.
2. **Noise caves.** 1.18 decides between "near the surface" (only entrances cut there) and "underground" (cheese,
   spaghetti and noodles) using the sloped cheese, which is the terrain's own density. The 1.12 terrain has none, so a
   stand-in is made from the column's 1.12 surface height `h`: 1.18's `initialDensity(y, offset, factor)` with the
   offset that puts depth 0 at `h`, and a fixed factor. Below the surface the caves are then 1.18's own noise,
   sampled at the 4x8x4 cell corners and interpolated, as `ChunkFiller` does. Corners more than 8 blocks above every
   column's surface are skipped (only air is there).
3. **Carvers.** 1.18's `Carvers`, with the `CAVE_WEIGHTS.md` chances and ranges, carving up to y 255 (the primer's
   top).
4. **Fluids.** With `overrideAquifers` on, each carved block asks a `ChunkFiller.Aquifer` whose preliminary surface
   comes from the 1.12 heights, not 1.18's noise. That gives water pockets below sea level and stone barriers between
   pockets. 1.18's lava sheet is at y -54 and below, which a 0-255 world doesn't have, so it moves to y 10 and below,
   1.12's lava level. Where the world extends below 0, it stays at -54. (This is a judgment call; the alternative is no
   lava sheet in 0-255 worlds.) With aquifers off, carved blocks are air, or lava at y 10 and below.
5. **Water and the surface.** A carved block next to a water, lava or ice block of the 1.12 terrain stays stone. This
   way oceans, rivers and lakes never drain into caves. It does per block what 1.12's `MapGenCaves` does per tunnel
   segment. Bedrock is never carved. Where a cave opens the top, the dirt below gets the biome's top block, as both
   versions do. With `overrideSurfaceOpenings` off, nothing within 8 blocks of the column's surface is carved.

**Extended height and hybrid worlds.** A 1.12 `ChunkPrimer` holds only y 0-255, so the override carves 0-255. In a
hybrid world (`height.otherWorldTypes`: RTG, BOP's, Large Biomes and so on), the part below 0 is 1.18's already
(`UpgradeTerrain.hybrid`, `EXTENDED_HEIGHT.md` section 10). Both use the same seed and the same noise, so cheese and
spaghetti line up across y 0. There is one seam: the hybrid part skips carving within 4 blocks of the old 0..255 box
(`Blending.CarveMask`, 1.18's rule for upgraded chunks), and bedrock at y 0..4 becomes deepslate there. With the
override on, a hybrid world's new chunks are not "old" underground, so the hybrid part should drop that mask and
carve through y 0..4. That change is in `terrain/UpgradeTerrain` and `terrain/core/Blending`, the hybrid flow that
the BOP hybrid session (local_48a3dfac) is working on. It waits for that branch, or is
agreed with it first. A 0-255 Default world has no part below 0 and needs none of this.

## 3. Cost per chunk

Measured 2026-12-02 on this branch with the 1.18 terrain core: seed 12345, 16x16 chunks at chunk 2000, the third (warmed)
round of three. Harness: scratchpad `cavebench/CaveBench.java`.

| Part | ms/chunk |
|---|---|
| Noise caves at every cell corner, y 0..256 (825 corners) | 0.92 |
| The same, skipping corners above the surface (about half, for a surface near y 70) | about 0.5 (estimate) |
| 1.18 carvers (all three) | 0.20 |
| Interpolation, aquifer and the water check | about 0.3 (estimate, from `ChunkFiller`'s share) |
| Minus 1.12's `MapGenCaves` and `MapGenRavine` | about -0.3 (estimate, not measured) |
| **Net** | **about +0.7 to +1.2 ms** |

A vanilla 1.12 chunk takes 10-12 ms to generate and populate on this machine (`EXTENDED_HEIGHT.md` section 4), so the
override adds about 6-10%. The full 1.18 terrain is 5-6 ms per chunk, and these caves are a fifth of that. To be
measured with `tools/terrain/genbench.py` (a Default world, override on and off) before merging.

## 4. Build order (after confirmation)

1. `caves/ModernCaves` (the `MapGenBase`), the per-world choice, and the switches with their lang in 18 languages.
2. The aquifer variant fed with 1.12 heights. In `terrain/core`, a new `Aquifer` constructor or a heights source, with
   no change for the C&C world type.
3. The hybrid seam (section 2), with the BOP hybrid session.
4. Self-tests: master off equals vanilla `MapGenCaves`/`MapGenRavine` byte for byte; no fluid block of the 1.12
   terrain changes and none is next to new air; surface blocks unchanged with openings off; biomes and structure
   starts the same as the master off on a fixed seed; noise caves present below y 40; a hybrid world's caves cross
   y 0.
5. A benchmark, then shots with shaders: one Default seed with the override off and on.

## 5. Questions for the user

1. Is the reading right: 1.18 caves replacing 1.12.2's, on by default?
2. Existing worlds: only worlds created with the override on (recommended), or every world from the next start?
3. Lava in 0-255 worlds: 1.18's lava sheet moved to 1.12's y 10 (recommended), or no lava sheet?
4. `overrideSurfaceOpenings` default: on (1.18's cave entrances), or off (the 1.12 surface exactly)?
