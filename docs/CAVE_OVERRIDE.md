# The 1.12.2 overrides: 1.18 caves and 1.18 terrain in Default worlds (1.3.0)

Request (the user, relayed 2026-12-02): "I'm going to add several config tweaks to exactly what you want out of it.
tweaks will involve override 1.12.2 caves and stuff like that, with on or off states. override on by default so even
default worlds get 1.12.2 caves, just not the surface terrain"

Confirmed by the user (relayed 2026-12-02): "override 1.12.2 caves" means 1.18's caves **replace** 1.12.2's, on by
default. A Default world keeps 1.12.2's surface (hills, biomes, rivers, oceans) and gets 1.18's caves underground. The
user added: "yes, same with surface terrain, add a switch for it too", off by default (section 6).

The decisions left open in the plan were taken as recommended: the caves override is decided when a world is made
(existing worlds keep 1.12 caves), 1.18's lava sheet moves to 1.12's y 10 in 0-255 worlds, and caves may open at the
surface by default. This is the alternative that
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
| `overrideExistingWorlds` | false | Worlds made before the override (or with it off) get 1.18 caves in their new chunks too. |
| `override112Surface` | false | A new Default world is made as a Caves & Cliffs world (section 6). |

**Cave biomes: no switch (recommended).** In 1.12 worlds the 1.17 cave regions (`common/CaveRegions`, weights on Core's
page) already put lush and dripstone decoration in whatever caves exist, so they fill the new caves on their own. 1.18's
climate cave biomes need 3D biomes, which a 0-255 world does not store. Adding them would be its own task.

**Which worlds.** Any world whose generator gets its cave carver from `InitMapGenEvent` as vanilla's exact class:
Default, Large Biomes, Amplified, Customized (when its caves are on) and Biomes O' Plenty (checked in BOP 7.0.1.2445:
`ChunkGeneratorOverworldBOP` builds `new MapGenCaves()` through `TerrainGen.getModdedMapGen`). RTG is not checked. A world type with its
own cave code (OTG) or another cave mod's carver is left alone, like the 1.12 wrappers in `CAVE_WEIGHTS.md`. The
Caves & Cliffs world type already has 1.18's caves, and an upgraded Default world becomes that type, so neither is
affected.

**Existing worlds.** The choice is saved per world in `data/cavesandcliffsbackport_overrides.dat` when the overworld
is made (or at the first carve when the height patches are off). A world with no region files is new and takes the
switch; an existing one keeps 1.12 caves unless `overrideExistingWorlds` is on. The master off turns the caves
override off in every world.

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

**Hook.** `caves/CaveWeights` already wraps vanilla's exact `MapGenCaves` / `MapGenRavine` at `InitMapGenEvent`
(`OldCaves` / `OldRavines`). Their `generate(world, cx, cz, primer)` now asks `caves/CaveOverride.active(world)`: when
it is on, `OldCaves` carves 1.18's caves instead and `OldRavines` does nothing (1.18's `canyon` runs with the caves).
`ChunkGeneratorOverworld.generateChunk` calls them after the 1.12 terrain and surface are in the `ChunkPrimer` and
before structures record their starts, so nothing else in the 1.12 order changes.

**Per chunk** (`terrain/core/LegacyCaves`, pure Java; `CaveOverride.carve` moves the primer in and out as block codes):
1. Each column's 1.12 height: its top block that is not air, water, lava or ice.
2. **Noise caves.** 1.18 decides between "near the surface" (only entrances cut there) and "underground" (cheese,
   spaghetti, noodles, pillars) from the sloped cheese, the terrain's own density. 1.12 terrain has none, so each
   block's comes from its column's height `h`: `initialDensity(y, offset, 4)` with the offset that puts depth 0 at
   `h + 1`, the first air (in 1.18 the top block is the last one with density above 0). The cave terms
   (`OverworldNoise.caveTerms`: cheese, min(entrances, spaghetti), pillars, entrances x 5, and the four noodle inputs)
   are sampled at the 4x8x4 cell corners up to the chunk's highest column and interpolated; `caveDensity` then adds
   the per-block sloped cheese with mainDensity's own branches, and `finalDensity` the noodles. A block whose density
   is not above 0 is carved, if 1.18's carvers may carve its block (stone, dirt, grass, sand, gravel, sandstone,
   terracotta, mycelium).
3. **Carvers.** 1.18's `Carvers` (a hook constructor: same paths, the hook decides each block) with the
   `CAVE_WEIGHTS.md` chances and ranges, up to y 255. Under a new opening, dirt below the column's grass becomes the
   1.12 biome's top block, as both versions do.
4. **Fluids.** With `overrideAquifers` on, every carved block asks 1.18's `ChunkFiller.Aquifer`, given the 1.12
   heights as its preliminary surface (the nearest column of the chunk for samples outside it) and a global lava
   level of 10 in place of -54. That gives water pockets at their own levels, stone barriers between pockets, and
   lava under y 10. With it off: air, lava under y 10 (1.12's `MapGenCaves`).
5. **The guard.** Original water, lava and ice never change, and nothing next to one of them is carved, whatever the
   aquifer would put there (1.12's `MapGenCaves` skips a tunnel segment beside water): oceans, rivers and lakes never
   drain into caves. Even a block the aquifer fills with water stays stone there, or the lake would carry on through
   that water into the cave's air beyond it. Bedrock and other mods' blocks are never carved. With
   `overrideSurfaceOpenings` off, nothing within 8 blocks of the column's height changes.
6. **Chunk sides.** The guard also reads the neighbor chunks that are already there (`CaveOverride.readSides`): their
   water, lava and ice beside this chunk's sides count as original. A neighbor made later, or made while this chunk is
   still being made, is caught when the chunk populates (`CaveOverride.populate`, `PopulateChunkEvent.Pre`): it and
   its +x and +z neighbors all exist then, and along those two sides a block a carve changed (each chunk keeps a record
   of its outer ring, the last 8192 chunks per world) that lies beside water or lava the other carve did not make goes
   back to what it was. Where both carves opened the two blocks and only one is filled (each chunk's aquifer reads its
   own 1.12 surface, which differs across the side), the filled one goes back.

The noise is `OverworldNoise(seed)`, the 1.18 terrain's own, so the caves are the ones the Caves & Cliffs world type
would have under that seed, cut to the 1.12 ground.

**Extended height and hybrid worlds.** A 1.12 `ChunkPrimer` holds only y 0-255, so the override carves 0-255. In a
hybrid world (`height.otherWorldTypes`), the part below 0 is 1.18's already (`UpgradeTerrain.hybrid`,
`EXTENDED_HEIGHT.md` section 10), from the same seed and noise, so cheese and spaghetti caves continue across y 0.
There is one seam, not built: the hybrid part skips carving within 4 blocks of the old 0..255 box
(`Blending.CarveMask`, 1.18's rule for upgraded chunks), and bedrock at y 0..4 stays (it becomes deepslate there).
Closing it means the hybrid part carving through y 0..4 when the world was made with the override; that is in
`terrain/UpgradeTerrain` and `terrain/core/Blending`, which the BOP hybrid session (local_48a3dfac) is changing, so it
waits for that branch. A 0-255 Default world has nothing below 0.

**Known limits.** Water and lava the aquifer places are still blocks, as 1.12's carvers place them: 1.18 schedules a
fluid tick where a pocket meets air, which a 1.12 primer cannot hold, so a pocket edge stays put until a block next to
it changes. Caves near the chunk's edge read the chunk's own heights for the aquifer (step 6 closes what that leaves
hanging across the side). A chunk that waits for population past the ring record (unloaded at the edge of the
explored area, or a restart) keeps its sides as carved. Other mods' surface blocks (BOP's grass and dirt) are not carved, so
openings are rarer in their biomes.

## 3. Cost per chunk

`caveoverride` self-test, dev server (14900K), seed of the dev world: `ChunkGeneratorOverworld.generateChunk` (terrain,
surface, carvers, structure starts; no population) on fresh chunks, the same 64 chunks both ways, the order swapped every round, best of four
rounds after two warm-up rounds: **3.09 ms/chunk with 1.12's caves, 4.12 with 1.18's, +1.03 ms**. Against a whole 1.12
chunk (10-12 ms with population on this machine, `EXTENDED_HEIGHT.md` section 4) that is about +9%. The first build
sampled the noise up to the chunk's highest column and read the primer twice: +1.9 ms; sampling each corner only up to
the columns around it, and keeping the primer's codes, brought it to +1.03 with the same blocks.

Pure carving on a synthetic 1.12 chunk (`LegacyBench`, scratchpad, 20 x 20 chunks, warm, first build): 0.83 ms/chunk
with everything on, 0.69 noise caves alone, 0.18 carvers alone.

## 4. Tests

`CaveOverrideSelfTest` (group `caveoverride`) on 64 synthetic 1.12 chunks (bedrock, stone, dirt, grass, sand and
water to y 63) and a real `ChunkGeneratorOverworld`:
* master off, and a world made without the override: 1.12's caves and ravines are vanilla's, block for block;
* on: the caves differ from 1.12's, there are caves under y 40 and some surface openings, no original water, lava or
  ice changes, no new opening touches a different original fluid, and 1.12's ravines carve nothing;
* openings off: nothing within 8 blocks of the surface changes; noise caves off or carvers off each carve less than
  both, both off carve nothing; aquifers off: no lava at y 10 and up;
* the real generator gives the same biomes with the override on and off (structure positions come from the seed and
  the biomes);
* the saved choice: a new world folder is made with the override, one with region files keeps 1.12 caves;
* the surface override: a new Default world becomes Caves & Cliffs, is saved so, switches again when level.dat lags,
  and an existing Default world is left alone.
`CaveWeightsSelfTest` turns the override off for its 1.12 wrapper checks. Results (2026-12-02): `caveoverride` 24/0; `-Pselftest=all` 5704/0 on a fresh world (5658 before
both branches, +30 `caveweights`, +24 `caveoverride`; `powdersnow`'s real-terrain counts moved a little, as the Default
test world now has 1.18 caves). One run hung in log4j's terminal setup (jline exec), not in a test; rerun with stdin
closed. A run on a world a previous run had left fails `oreheights` ("the fixed chunk is new"), as before.

Shots (Complementary Reimagined, Default world, seed 12345, a cutaway at x 288..543, z -60..120, y 1..255 seen
from 415.5 35 119 facing north): `G:\VBPTest\caveweights\shots\cave-override-before-after.png` (override off, then
on: the same 1.12 surface, 1.18's caves and lava under y 10 below it).

## 5. Not built

* The hybrid seam at y 0..4 (section 2), after the BOP hybrid session's branch.
* Fluid ticks at aquifer pocket edges in 1.12 chunks.
* RTG not checked; OTG and other cave mods keep their own caves.

## 6. The surface override (`override112Surface`, off)

On, a **new** world of the Default type is made as a Caves & Cliffs world: 1.18's terrain, biomes, caves and aquifers,
y -64 to 319, exactly as if Caves & Cliffs had been picked. `CaveOverride.worldConstructed` (from
`HeightHooks.worldConstructed`, before the world's height, biome provider and generator are read) sets the world type
and saves `Surface` with the world, so a level.dat that still says `default` (it is written at the next save) is put
right on the next load. It needs extended height (`HeightContent.allowed()`); without it the world stays Default.

* **Existing worlds** keep their terrain: the switch is decided when a world is made. There is no blending of its own.
  An existing Default world gets 1.18 terrain the existing way, `/cavesandcliffs upgradeworld` (or the auto-upgrade
  switch the BOP hybrid session is adding), which blends new chunks toward old ones within 7 chunks as 1.18's
  `Blender` does and keeps old chunks byte for byte from y 0 up (`EXTENDED_HEIGHT.md` section 9).
* **Chunkbase.** A world made this way is a Caves & Cliffs world, so its biomes and structures match Chunkbase's 1.18
  map for the seed, not 1.12's. 1.18 terrain cannot keep 1.12's biomes: its shape comes from 1.18's climate noise.
* **The Caves & Cliffs world type** is what this makes; `height.defaultWorldType` (the Create World screen starting on
  Caves & Cliffs) is unchanged. With the surface override on, picking Default gives the same world as picking Caves &
  Cliffs.
* **`otherWorldTypes` hybrids** (RTG, OTG, BOP, Large Biomes and the rest) keep their own surface; the surface override
  is for Default only. The caves override applies to them where they use vanilla's cave carver.

## 7. Create New World notice and the load-change query

`caves/client/OverrideNotice` draws a short notice on both pages of the Create New World screen when the selected type will be changed by an override. It updates as the World Type button cycles.

- **Caves:** Default, Large Biomes, Amplified, Customized and other mods' types with `override112Caves` and noise caves or carvers on: "This world will get 1.18 caves under its 1.12 terrain (1.12.2 cave override)."
- **Surface:** Default with `override112Surface` on: "This Default world will be made with 1.18 terrain and caves (1.12.2 surface override)."
- **None:** for the Caves & Cliffs type, Superflat and Debug, or when every override is off.
- **How to change it:** a second, gray line names Mods > Caves & Cliffs Backport > Config > Caves (Backport Core's settings screen) and `config/cavesandcliffsbackport.cfg`.
- **Placement:** the notice goes in the band between the lowest button above and the Create / Cancel row, worked out from the screen's real button list, so another mod's buttons (BOP's customize button, for example) push it down rather than overlap it. Where the band is tight it uses the space under that button's description line, then drops the gray line, and only then puts one trimmed line above the title.
- **Lang:** `cavesandcliffsbackport.createworld.caves|surface|change`, all 18 languages.
- **Shots:** at GUI scale 2 and on auto (1920x1080, scale 4), both pages, for Default, Amplified, Superflat and the C&C type: `G:\VBPTest\caveweights\shots\create-world-notice.png`. The notice fits at both scales, overlaps nothing, and is absent on the C&C type and Superflat.

`CaveOverride.loadChange(File worldDir, WorldInfo info)` returns `cavesandcliffsbackport.loadchange.caves` ("New chunks get 1.18's caves below the 1.12 terrain.") or null, for the BOP session's `upgrade.LoadChanges` confirm screen.

- It returns the key only with `overrideExistingWorlds` on, for a world that was not made with the override and is not the C&C type, Superflat or Debug.
- It only reads: the saved choice, or region files when there is none.
- Register it with `LoadChanges.register(CaveOverride::loadChange)` once both branches are in.

## 8. Water spilling into caves at chunk sides (1.3.0 fix)

Play-test report: in a BIOMESOP world, lakes and rivers poured down into caves and canyons as hanging walls of water.
Cause: the guard (section 2, step 5) only saw the chunk's own primer, so a cave cut at a chunk's side next to the
neighbor's lake was left open (1.12's carvers have the same per-chunk check, but their tunnels rarely reach the
surface water); and a block the aquifer filled with water beside a lake counted as "same fluid", which let the lake
run on through it into the air beyond. Fixed by the strict rule (step 5) and the side checks (step 6). Default worlds
with the override had the same bug; the Caves & Cliffs world type does not use this path and is unchanged.

`-Pselftest=waterspill` (by name; `waterspill.txt` = `x,z,side` in chunks) counts still water sources with air below
or beside them in populated chunks. Seed 12345, 64 x 64 chunks around 0,0, BoP 7.0.1.2445, Backport Core and Wild
Update installed, fresh worlds:

| world | sea-level spills | of them across a chunk side | all spills y >= 50 | all spills |
|---|---|---|---|---|
| BIOMESOP before | 1410 | 1075 | 1898 | 3798 |
| BIOMESOP after | 69 | 0 | 47 | 435 |
| BIOMESOP, 1.12's own caves (override off) | 66 | 8 | 17 | 1771 |
| Default before | 134 | 123 | 687 | 1378 |
| Default after | 10 | 0 | 46 | 389 |
| Caves & Cliffs type (both) | 38 | 5 | 159 | 657 |

Sea-level water: water from it up to sea level (1.12 oceans, rivers, lakes). The rest of "all spills" is aquifer
water deep down, which 1.18 also leaves to flow. The test fails on any sea-level or y >= 50 spill across a chunk side
in a 1.12-terrain world. Ancient cities in hybrid worlds still meet aquifer water at a few blocks (5 to 7 sources near
the BIOMESOP city at -176, 224; 66 near cities in the Default area, 2 in the Caves & Cliffs world): the hybrid part
below y 0 has no beard_box for them. Not changed here (giving the hybrid pipeline the city's beard_box made it worse,
105, as the box's open space fills from the aquifer).
