# Cave weights (1.3.0)

Tester request (2026-12-02): "could there be a config option where there are weighted chances for a cave to generate
per chunk / Y level?"

Answer: yes, as settings in the `caves` category. Every default is vanilla's number, so a world made with the
defaults is the same block for block as before. Branch `claude/cc-cave-weights`.

## 1. What C&C generates now

### Caves & Cliffs world type (1.18 terrain), and below y 0 in hybrid and upgraded worlds

**Carvers** (`terrain/core/Carvers.java`, 1.18.2's `Carvers`). Each one rolls once per start chunk, with
`setLargeFeatureSeed(seed + index, x, z)`, and its tunnels reach up to 8 chunks away.

| Carver | Chance per chunk | Start y | Notes |
|---|---|---|---|
| `cave` | 0.15 | uniform -56..180 (`aboveBottom(8)`..`absolute(180)`) | 1-14 tunnel starts (`nextInt(nextInt(nextInt(15)+1)+1)`), 1 in 4 a room |
| `cave_extra_underground` | 0.07 | uniform -56..47 | the same shape |
| `canyon` | 0.01 | uniform 10..67 | one ravine |

Lava fills carved blocks at y -56 and below. Carving stops at y 312 (y -1 in an old chunk being upgraded).

**Noise caves** (`terrain/core/OverworldNoise.java`, `NoiseRouterData.overworld`). They are part of the terrain's
density, so they have no chance per chunk: a cave is wherever the noise is below zero. How much they open is set by
vanilla's constants.

| Kind | Where | What it is in the code |
|---|---|---|
| Cheese | under the surface (sloped cheese at least 1.5625), any y | `cave_layer` + `cave_cheese` (`d6` in `mainDensity`) |
| Spaghetti | under the surface, any y | `spaghetti_2d` + roughness, and the `spaghetti_3d` half of `entrances` |
| Entrances | any y, mostly where caves reach the surface (stronger below y 30) | the `cave_entrance` half of `entrances` |
| Noodle | y -60..320 (`noodle` toggle range) | `noodleToggle/Thickness/RidgeA/B`, `noodleDensity` |
| Pillars | inside cheese caves | `pillars` (left alone: they only add stone) |

**Cave biomes** (`terrain/core/Climate.java`). Lush caves, dripstone caves and the deep dark are 1.18+ climate
biomes (humidity 0.7+, continentalness 0.8+, erosion and depth for the deep dark). Chunkbase shows them, so any weight
on them breaks seed parity. Not built (see 4).

### Default and other 1.12 world types (0-255)

**Carvers.** C&C leaves 1.12's own carvers alone. These are `MapGenCaves`: 1 in 7 per start chunk, start y
`nextInt(nextInt(120)+8)` (0..126, mostly low), and `MapGenRavine`: 1 in 50, start y `nextInt(nextInt(40)+8)+20`
(20..66). Both reach 8 chunks away.

**Cave biomes.** Lush and dripstone regions (`common/CaveRegions.java`): two tails of one 3D noise, each 9% of the
underground at weight 1. Their weights are already on Core 1.6.0's Biome Weights page (`biomes.weights`), and
`caves.lushRegions` / `caves.dripstoneRegions` turn them off. They have no Y range beyond "at least 4 blocks under
the height map". C&C has no deep dark (Wild Update's).

## 2. Settings

All of them go in C&C's existing `caves` category: `@Setting.NewChunks` and server side. They are not in a weights file
like Core's `biomes.weights`. That file exists because several mods register entries into one shared list. These
are a fixed set of C&C's own numbers, and sliders on its own page suit them. A Y range is enough, with no Y weight
curve: vanilla's 1.18 start y is uniform, and 1.12's skew is kept and stretched (see 3).

| Setting | Default | Range | What it does |
|---|---|---|---|
| `caveChance` | 1 | 0..20 | x 0.15, the 1.18 `cave` carver's chance per chunk |
| `caveMinY` / `caveMaxY` | -56 / 180 | -64..320 | its start y |
| `extraCaveChance` | 1 | 0..20 | x 0.07, `cave_extra_underground` |
| `extraCaveMinY` / `extraCaveMaxY` | -56 / 47 | -64..320 | |
| `canyonChance` | 1 | 0..20 | x 0.01, `canyon` |
| `canyonMinY` / `canyonMaxY` | 10 / 67 | -64..320 | |
| `cheeseCaves` | true | | 1.18 cheese caves |
| `cheeseMinY` / `cheeseMaxY` | -64 / 320 | -64..320 | where they may be |
| `spaghettiCaves`, `spaghettiMinY` / `MaxY` | true, -64 / 320 | | spaghetti caves |
| `entranceCaves`, `entranceMinY` / `MaxY` | true, -64 / 320 | | cave entrances |
| `noodleCaves`, `noodleMinY` / `MaxY` | true, -64 / 320 | | noodle caves |
| `oldCaveChance` | 1 | 0..20 | x 1/7, 1.12's `MapGenCaves` in 1.12 world types |
| `oldCaveMinY` / `oldCaveMaxY` | 0 / 126 | 0..255 | its start y |
| `oldRavineChance` | 1 | 0..20 | x 1/50, 1.12's `MapGenRavine` |
| `oldRavineMinY` / `oldRavineMaxY` | 20 / 66 | 0..255 | |

A chance is a multiplier on vanilla's: 1 is vanilla, 0 is none, 2 is twice as many start chunks (capped at every
chunk). This matches how biome weights work in Core.

### Seed parity

Chunkbase shows biomes and structure positions, not caves. Changing any of these settings makes a world's caves
differ from vanilla's for that seed.

| Settings | Chunkbase biomes | Chunkbase structures |
|---|---|---|
| 1.18 carvers | same | same. Structures are placed from the noise alone (`baseColumn`), before carvers |
| Noise caves | same | **can differ, rarely**. Spaghetti and entrances that reach the surface change the noise height a structure starts at, and 1.19+ editions check the biome at that height |
| 1.12 carvers | 1.12 worlds have no Chunkbase parity to keep | |

The settings screen marks the noise-cave settings with "can break seed parity" in their tooltips. One small effect is
common to all carvers: the one-per-column 1.12 biome is read at the top block, so a canyon that cuts the top can change
that column's biome. Vanilla carvers do the same.

## 3. How it is built

* **1.18 carvers.** `Carvers.carveChunk` takes one `CaveSettings` snapshot (`CaveSettings.current()`, fed from the
  config by `caves/CaveWeights`) per carve call, for its probability and start-y bounds:
  `r.nextFloat() <= p * chance`, `r.between(minY, maxY)`. Each start chunk reseeds its random, so a changed draw never
  moves another chunk's caves. With the defaults, the numbers are vanilla's constants. The cache of recorded paths is
  cleared when the snapshot changes, so a settings change does not replay stale paths.
* **Noise caves.** `CaveSettings` holds, per kind, a "closed" amount for every y from -64 to 320. It is 0
  inside the kind's range and rises to 1 over 8 blocks outside it, or is 1 everywhere when the kind is off. In
  `mainDensity`, cheese, spaghetti and entrances get `+2 x closed` added to their density term (any value past +1 is
  stone). Outside a range they close off with a rounded end, with no flat cut. Noodles use vanilla's own range
  mechanism: the toggle is -1 where closed. `ChunkFiller`'s shortcuts depend only on the sloped cheese (terrain
  without caves), and caves only remove stone, so the shortcuts stay right. All defaults give 0 everywhere, so
  nothing is added.
* **1.12 carvers.** `InitMapGenEvent` CAVE / RAVINE: when the new generator is exactly vanilla's `MapGenCaves` /
  `MapGenRavine`, it is wrapped in `OldCaves` / `OldRavines` subclasses. A mod that already replaced the carver (other
  cave mods) is left alone. With default settings, they call `super.recursiveGenerate`, so the result is vanilla to the
  block. Otherwise they run the same code with `nextFloat() < chance/7` (or `/50`) in place of the `nextInt` roll. The
  vanilla start y is mapped linearly from 0..126 (20..66) onto min..max, which keeps 1.12's low skew.

## 4. Not built

* **Climate cave biomes** (lush, dripstone, deep dark in the C&C world type). A weight would have to move climate
  points and would always break Chunkbase parity. Ask the user before building it.
* **Y ranges for 1.12 lush and dripstone regions.** Their weights exist on Core's page. A Y range would be a threshold
  per y in `CaveRegions` plus a packet change. Small, but not asked for.
* **A Y weight curve.** The min/max range covers the request. A curve (for example `y=weight` lines) could later replace
  the uniform start-y draw.
* Cave size (tunnel count, thickness) stays vanilla.

## 5. Tests

* `CaveWeightsSelfTest` (group `caveweights`, 30 checks, all pass). It measures open blocks per y over 7x7 chunks
  around 0,0 (seed 12345), after fill, surface and carving but before features. The defaults are the vanilla
  instance. Everything off leaves nothing open at y -60..-40. Carvers held to y -40..-30 leave under 1% of their air
  above y 20. Cheese held to -40..0 and noodles held to 0..30 change nothing more than the 8-block fade outside their
  ranges. Higher chances carve more. The 1.12 wrappers at defaults give the same primer as vanilla's `MapGenCaves` /
  `MapGenRavine` on 64 chunks; chance 0 carves nothing, a higher chance carves more, and a 70..80 range stays high.
* Full `-Pselftest=all`: 5688 pass, 0 fail (5658 before plus the 30 new). The waterlog spring failures did not
  appear.
* Screenshots (Complementary Reimagined, seed 12345, a cutaway at x 60..315, z -40..140 seen from 187.5 45 139):
  defaults; `caveChance` 6, `extraCaveChance` 6, `canyonChance` 20; and those plus carvers held under y -20, canyons
  at -50..-30 and every noise cave held under y 0. Kept at `G:\VBPTest\caveweights\shots\cave-weights-before-after.png`.
