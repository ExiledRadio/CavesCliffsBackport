# Worlds from Farmer's Future Delight

Farmer's Future Delight (FFD, `farmers_future_delight`, CurseForge 1637097) is a 1.12.2 mod that backports
1.13-1.17 content and has its own 1.18 world type, `ffd_cac`, with y -64 to 319. Players asked to move such a world to
the backport family. Since 1.2.1, a world made with FFD and opened with this mod (and the other backports) instead is
converted once, as it loads. Code: `upgrade.ffd`. Read from FFD 1.6.1 (2026-11-18), decompiled.

## What FFD saves

* **Sections.** All 24 go in vanilla's `Level.Sections`, `Y` -4..19 (`FFDHeightTransformer.transformAnvilChunkLoader`
  only changes the read; vanilla's write already writes a signed byte). Neither vanilla nor this mod reads `Y` outside
  0..15 there. The section format is vanilla's.
* **World type.** `level.dat` `generatorName` `ffd_cac`; extended height follows from the type alone
  (`FFDHeightHooks.isExtended`). No other world data of its own matters to the terrain.
* **Blocks.** 502 block names. Waterlogging is a `waterlogged` property on most of its own blocks (it takes a meta
  bit), and for other blocks (`WaterloggedBlockApi`, "universal" waterlogging of stairs, fences, walls, panes,
  trapdoors, ladders, signs, chests, leaves, rails, slabs, also vanilla's): the wet form of the block's i-th dry state
  (in meta order) is kept at its i-th unused meta, or, when it has too few unused metas, in a carrier block
  `farmers_future_delight:waterlogged_state/<ns>/<block>` at meta i. Glow lichen is 8 blocks (`glow_lichen`,
  `glow_lichen_1`..`_7`: the number holds west, east and water) with down/up/north/south in the meta.
* **The rest.** 401 items, 27 entities, 16 biomes (40-55), 8 enchantments, 6 potions, 5 potion types, 1 villager
  profession, 686 sounds. Tile entities `farmers_future_delight:barrel`, `campfire`, `cooking_furnace` (smoker, blast
  furnace), `composter`, `stonecutter`, `grindstone`, `cartography_table`, `lectern`, `bell`, `beehive`, `cave_vines`,
  `nether_vines`, `conduit`, `jigsaw`; its signs use vanilla's.

## Without the conversion (1.2.0)

FML stops at its missing-entries prompt (1652 entries); a dedicated server waits for `/fml confirm`. After it, the
world opens as a 0-255 Default world: FFD's blocks are Forge's invisible placeholders, nothing below 0 or above 255 is
there (so the bottom is open at y 0), and FFD's items and mobs are gone.

## The conversion

`FfdConversion.worldConstructed`, from `HeightHooks.worldConstructed` (the overworld's constructor, server side), before
the world's height is read and before any chunk loads. It runs when `level.dat` lists FFD blocks, FFD is not installed,
and `data/cavesandcliffsbackport_ffd.dat` does not exist; and only if `WorldUpgrade.refusal()` is null (extended
height on). Otherwise nothing is changed and FML asks as before.

1. `level.dat` is copied to `level.dat.before-ffd-conversion`. The old id tables are read from that copy, so a
   restart after a crash reads the same ones.
2. **Registries** (`FfdMissing`, at FML's missing-mappings step, before that): FFD block and biome names are dropped
   (Forge keeps their ids reserved as dummy air blocks); items, entities, enchantments, potions and potion types are
   remapped to the backports' (Forge keeps the FFD name as an alias, so anything not rewritten still loads). An item
   target two FFD items share (FFD's four dyes are 1.12's one) cannot take two ids, so those are only rewritten.
3. **Every region file of every dimension**, chunk by chunk, into a temporary file moved over the old one:
   * blocks: old state (id, meta) to new through `ffd/mapping.txt` (`FfdTable`); `Palette` too, for RoughlyEnoughIDs and
     JustEnoughIDs; an FFD block with no installed counterpart becomes air and is counted;
   * other mods' blocks (vanilla's mostly) at an unused meta: FFD's wet form, now the dry block (1.12 reads an unused
     meta as air: shipwrecks lost their stairs and chests);
   * overworld of an `ffd_cac` world: sections with `Y` -4..-1 and 16..19 move to `cavesandcliffsbackport:Sections`
     unchanged, and every chunk gets that list (so it is never given a part below 0); chunks FFD made but never
     populated (never sent to a player) are dropped and made again by this mod's terrain;
   * biomes by their 1.18 names (`terrain.BiomeMap`), so they are the family's biomes where one is installed;
   * tile entities at a converted block take the name of the tile entity the new block makes, with their data
     (inventories survive); one whose new block makes none is removed;
   * entities, items (any compound with `id` and `Count`), potions (`Potion`), block names (`Block`, `carried`,
     `DisplayTile`), flower pot plants and scheduled ticks are renamed; an FFD mob with no counterpart is removed and
     an item with none becomes an empty stack;
   * the chunk gets `cavesandcliffsbackport:FromFFD`, and one that has it is copied as it is: a restart after a crash
     finishes the rest without converting anything twice.
4. Player files (`playerdata/`, and a single player's tag in `level.dat`) get the same item and mob renames.
5. **Height** (`ffd_cac` only): `WorldUpgrade.convertedFullHeight` makes it an upgraded world whose every chunk is
   old and done: the height file says -64..319, the terrain file 1.18, and the world type becomes Caves & Cliffs. New
   chunks blend toward the old ones and no new structure reaches into them, as after `/cavesandcliffs upgradeworld`,
   but no chunk is given a new part below 0 (they have FFD's).
6. The state file is written last, with the counts; the log says what was converted and lists what was lost.

A world FFD made with another type (0-255) gets steps 1-4 and stays 0-255.

## What is kept and what is not

Kept: every block from y -64 to 319 (as the backports' block at the same state), chests, barrels and other
inventories, signs, mobs (with their common data: health, name, position), items everywhere above, enchantments and
potion effects on items, biomes.

Not kept:

* waterlogging of blocks that are waterlogged in FFD (the block stays, dry);
* data that only FFD's own tile entities or mobs read (a campfire's cooking, a beehive's bees, a lectern's page, an
  axolotl's color may reset);
* item variants the backports keep differently: goat horn kind, ominous bottle level and light block level (their
  stacks take 0);
* FFD blocks and items no installed backport has. With the whole family (Core 1.5.0, C&C 1.2.1, Update Aquatic 1.3.0,
  Village & Pillage 2.8.0, Buzzy Bees 1.2.0, Nether Update 1.2.0, Wild Update 1.2.0, Trails & Tales 1.0.6, Tricky
  Trials 1.1.0, Game Drops 1.1.0) every one of the 502 blocks has a counterpart; the one item that does not is FFD's
  `powder_snow` item (1.17 has only the bucket). Each backport left out takes its blocks with it (the log lists them).
  FFD's 1.13 wood blocks become 1.12's six-sided logs, its potted bamboo and nether plants empty flower pots;
* FFD's own structure records (`data/FFD*.dat`): their buildings stay, their bounding boxes no longer stop new ones.

## The table

`src/main/resources/assets/cavesandcliffsbackport/ffd/mapping.txt` is generated, not edited:

1. Dump the registries on two dedicated servers with `tools/ffd/RegDump.java` (compile against the Forge universal jar,
   put it in `mods/`; it writes `regdump.txt` when the server has started): FFD alone with
   `-Dregdump.filter=farmers_future_delight`, and Backport Core with every backport, no filter.
2. `python -I tools/ffd/generate.py <ffd regdump.txt> <family regdump.txt>`.

The generator matches names (with a few aliases and fixed states for blocks 1.12 already has), then states: the
properties each block keeps in its meta must agree; `waterlogged` and `level` are dropped. Glow lichen compares as six
faces across both mods' blocks. A name in several backports lists all, first installed wins.

## Test (2026-11-30)

Rig `G:\VBPTest\ffdconv` (FFD 1.6.1 alone, Forge 2860) made a 732-chunk `ffd_cac` world, seed 12345, with markers near
spawn (64, -64): FFD blocks, two chests and a barrel with FFD and vanilla items, and named mobs at y -61/-60, 8 and
300. Rig `G:\VBPTest\ffdfamily` (the released family jars, this mod's 1.2.1 build, Fluidlogged API) opened a copy of it.
`tools/ffd/Probe.java` loads the chunks around spawn through the game, prints the markers and marks the chunks dirty so
the game saves them through this mod's writer. `tools/ffd/compare.py` then checks every block of every populated chunk
against the world before, through the table; `tools/ffd/census.py` counts blocks, tile entities and entities.

* Converted in 1-2 s: 657 chunks, 9,682,829 FFD blocks, 2,638 sections outside 0-255 (10.8 million blocks below 0,
  40,960 above 255), 134 waterlogged vanilla blocks (shipwreck and ruin stairs, fences, bars, 7 chests) kept dry, 75
  never-populated chunks dropped, 1 tile entity renamed (the barrel) and 15 removed (FFD's cave vines; ours need none).
* Straight after the conversion: 27,873,280 blocks compared, 0 differences. After the game loaded and saved them:
  differences only where the game itself changes blocks (double plant tops' facing bit, bubble columns over magma).
  No FFD id is left in any chunk.
* The markers at y -61, 8 and 300 are the backports' blocks at the right state; the chests and barrel keep every item
  (FFD's renamed, a damaged netherite sword keeps its wear); the goat and axolotl are this mod's, the drowned Update
  Aquatic's, a pig at y 301 is still there; bedrock is at -64.
* A second start does not convert again.
* Found by the test: Caves & Cliffs' terrain took FFD's dummy kelp and seagrass (first by name) for new ocean chunks;
  `StateMap.byModernName` now skips dummy blocks.

Not tested: a single-player world (same code, integrated server), a 0-255 world FFD made, RoughlyEnoughIDs or
JustEnoughIDs together with FFD, worlds of FFD before 1.6.1 (the table is 1.6.1's; the 347 block names of an FFD 1.4.6
world are all in it, but their metas were not compared).
