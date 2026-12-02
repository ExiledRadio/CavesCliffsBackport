# Architecture

Caves & Cliffs Backport brings 1.17 and 1.18 to 1.12.2, including the Caves & Cliffs world type with 1.18.2's
terrain from y -64 to 319. The plan is [docs/PLAN.md](docs/PLAN.md); this file only says where things are.

Code: `src/main/java/com/exiledradio/cavesandcliffsbackport/`. Entry points: `CavesAndCliffsBackport` (the `@Mod`
class) and `ModConfig` (`config/cavesandcliffsbackport.cfg`).

## Layout

| Class | Path |
| --- | --- |
| `ModConfig` | `ModConfig.java` (code root) |
| `Content` | `common/Content.java` |
| `ClientSetup` | `client/ClientSetup.java` |
| `Owners` | `common/Owners.java` |
| `NetworkHandler` | `network/NetworkHandler.java` |
| `LookAndFeel` | `lookfeel/LookAndFeel.java` |

Other top-level classes:

- `PatchCheck` (code root): the release-jar check behind `tools/release/boot-server.sh`; loads every class the
  coremods patch so the JVM verifies it.
- `CavesAndCliffsBackport.BIOME_WEIGHTS`: registers this mod's biomes with Backport Core's one `biomes.weights` list and reads
  them (Core 1.6.0 `worldgen.BiomeWeights`, set on Core's Biome Weights page).
- `common/Compat`: soft integrations with the family (composter hand-over, stonecutter recipes).
- `common/CaveRegions`: the 3D lush and dripstone cave regions in Default worlds (PLAN, "Shared by the cave streams").

- `ConfigMigration` (code root): changed defaults carried into an installed config from the mod constructor, once
  each, only where the old default is still there (1.3.0: `BIOMESOP` in `height.otherWorldTypes`). What ran is kept in
  `config/cavesandcliffsbackport-migrations.txt`.

No `GuiHandler`.

## Features

| Package | What it is | Vanilla version |
| --- | --- | --- |
| `amethyst` | Amethyst, budding amethyst, tinted glass, spyglass, geodes | 1.17 |
| `axolotl` | Axolotls | 1.17 |
| `babies` | Baby goat and axolotl models (Game Drops Backport's request 1) | 26.1 |
| `blocks` | Light block and other 1.17 blocks and changes | 1.17 |
| `candle` | Candles and candle cakes | 1.17 |
| `changes` | Small changes: experience orbs, mineshafts, buried strongholds, sleep and weather | 1.17, 1.18 |
| `copper` | Copper, oxidation, lightning rods | 1.17 |
| `cubic` | Cubic Chunks support: the world type as a cubic world | - |
| `deepslate` | Deepslate and its sets, calcite, tuff, smooth basalt, deepslate and raw ores | 1.17 |
| `dripstone` | Dripstone, pointed dripstone, lava cauldron | 1.17 |
| `glowsquid` | Glow squid, glow ink, glow item frames, glowing sign text | 1.17 |
| `goat` | Goats | 1.17 |
| `height` | Extended height y -64 to 319 (coremod in `height/asm`, mod hooks in `height/compat`) | 1.18 |
| `lush` | Moss, azaleas, cave vines, dripleaf, spore blossom, glow lichen, roots | 1.17 |
| `music` | 1.18 music and the Otherside disc | 1.18 |
| `ores` | Other mods' ores at 1.18 heights and in large veins | - |
| `powdersnow` | Powder snow, freezing, skeletons turning into strays | 1.17 |
| `spawning` | Local mob cap, spawn light rule, rabbit/wolf/squid spawn rules | 1.18 |
| `terrain` | The Caves & Cliffs chunk generator, biomes, features, structures; the world's settings (`WorldOptions`: preset and modded biome share, from the generator options string, edited on `client/CustomizeWorldScreen`) | 1.18.2 |
| `terrain/core` | The terrain core: noise, biomes, surface, carvers, features ([docs/TERRAIN_CORE.md](docs/TERRAIN_CORE.md)); vanilla's Normal, Large Biomes and Amplified presets (`Presets`); newer editions up to 26.4 (`Editions`) | 1.18.2 |
| `upgrade` | `/cavesandcliffs upgradeworld`, and `AutoUpgrade` (`height.upgradeOldWorlds`) at open: an old 0-255 world to y -64..319; `LoadChanges`: what changes a world as it opens, and its zip backup | 1.18 |
| `upgrade/client` | The world list's warning before a world that changes as it opens (`LoadWarningScreen`) | 1.18-26 |
| `upgrade/ffd` | Converting Farmer's Future Delight worlds ([docs/FFD_WORLDS.md](docs/FFD_WORLDS.md)) | - |
| `client`, `common`, `lookfeel`, `network` | Infrastructure | - |

`terrain/core/Trees.java` (2,567 lines) is the largest class; the code quality plan's Q6 splits it later.

## What comes from Backport Core

From the imports of `com.exiledradio.backportcore`:

- waterlogging: `waterlog.*`
- look and feel: `presentation.*` (versions, options, music, splashes, fog), settings screen `settings.Setting`
- dripstone base: `speleothem.*`
- copper aging: `copper.Oxidation`
- terrain and height: `terrain.*` (`WorldHeights`, `ModernGeneration`, `TerrainSource`...), `worldgen.*`
  (`FlatWorlds`, `FeatureSource`, `SpawnPrechecks`)
- structures: `structure.*`, `locate.*`
- ownership: `ownership.BlockOwnership`, `ownership.ItemOwnership`, `duplicate.DuplicateBlocks`
- creative tabs: `creative.*`
- trades: `trade.TradeRegistry`
- freezing: `freeze.FreezeTicks`, `CoreConfig.freezing`
- `mechanics.SleepRules`, `block.ModernWall`
- compat: `compat.DynamicTrees`, `compat.QuarkCandles`

See [Core's API](https://github.com/ExiledRadio/BackportCore/blob/main/docs/API.md).

## Moving into Core 1.6.0

- Q1, mob-model and animation library (still testing, Core branch `claude/q1-model-lib`): `babies/client/model`'s
  `ModelPart`, `PartPose`, `PartDefinition`, `MeshDefinition`, `Cube`, `CubeDeformation`, `CubeListBuilder`,
  `LayerDefinition`, `BabyModel` move to Core `client.model`; `AnimationChannel`, `AnimationDefinition`,
  `AnimationState`, `Keyframe`, `KeyframeAnimations`, `KeyframeAnimation` (used by the axolotl) to `client.anim`.
  `babies/client/BabyModels` stays.
- Q2, coremod helpers (merged into Core's `release-1128`; this repo's `claude/q2-asm-helpers` not merged yet):
  `height/asm/Asm` stays as C&C's own pattern language, its `is`/`method`/`next` delegate to Core `asm.AsmUtil`;
  `PatchCheck` calls Core `util.PatchCheck.verifyPatchedClasses`.
- Q3, helpers (merged into Core's `release-1128`; this repo's `claude/q3-helpers` not merged yet):
  `common/BiomeWeights` moves to Core `worldgen.BiomeWeights`, the composter hand-over in `common/Compat` to
  `compat.Composting`. `Compat` keeps the stonecutter.

## Coremod

`height/asm/HeightCorePlugin` (named in the jar manifest, `FMLCorePluginContainsFMLMod`) loads two transformers:
`HeightTransformer` (extended height) and `ChangesTransformer` (1.17 changes that apply in every world). The patch
classes sit beside them in `height/asm` (`ChunkPatch`, `WorldPatch`, `PhosphorPatches`, `ModCompatPatches`...).
`StellarCoreMixinPlugin` with `mixins.cavesandcliffsbackport.stellarcore.json` is the one mixin, for StellarCore.
Patches are documented in [docs/EXTENDED_HEIGHT.md](docs/EXTENDED_HEIGHT.md) (1.2, "What gets patched") and
[docs/streams/height.md](docs/streams/height.md).

## Self-tests

Tests live in `src/selftest/java/com/exiledradio/cavesandcliffsbackport/selftest/` and are compiled in only when a
property is set:

- `./gradlew runServer -Pselftest=all`: every server test except those needing their own world or server (restart,
  light engine, upgrade, ids, hybrid, flat, structsnow). `-Pselftest=deepslate,copper` runs tests by name.
- `./gradlew runClient -Pclienttest=height`: the client tests; `-Pclienttestworld=RTG` for another mod's world type.

The report is `eclipse/selftest-report.txt`. A test run puts the tests in the jar: build the release jar after the
last test run.

Scripts:

- `tools/height/selftest.sh "height,terrain"`: the named tests in a fresh Caves & Cliffs world (sets level-type
  `cavesandcliffs`, puts `DEFAULT` back after).
- `tools/height/run.sh`: compiles the height layout and patch classes alone and runs `HeightLayoutTest`,
  `AlfheimKeyTest`, `PatchCheck` (against a Minecraft jar, mcp or srg) or `DeobfJar`.
- `tools/flat/selftest.sh`: `FlatSelfTest` in a superflat world.
- `tools/height/upgrade.sh`: the world upgrade test, three servers on one world.
- `tools/terrain/restart.sh`: decoration across a server restart.
- `tools/height/hybrid.sh`: RTG/OTG/BIOMESOP world types at extended height on a real Forge server.
- `tools/height/ids-selftest.sh`, `tools/height/phosphor-selftest.sh`: REID/JEID and Phosphor/Hesperus.
- `tools/cubic/compare.sh`, `tools/cubic/bench.sh`: Cubic Chunks against the normal world, and its speed.
- `tools/release/boot-server.sh`: boots release jars on a plain Forge server.

## tools/

| Folder/script | What it does |
| --- | --- |
| `amethyst/`, `axolotl/`, `blocks/`, `candle/`, `copper/`, `deepslate/`, `dripstone/`, `glowsquid/`, `goat/`, `lush/`, `music/`, `powdersnow/`, `lookfeel/` | Asset generators for each stream (textures, sounds, names, advancements) |
| `common/generate.py` | Shared language lines: every config category and option, read from `ModConfig.java` |
| `babies/models.py` | 26.1 baby textures from the 26.3 client jar |
| `height/` | Height tools: `run.sh` and its Java tests, `generate.py` (world type name), `bench.py`, removal test (`removal.py`, `strip_sections.py`), render test instances (`render-instances.sh`, `render-matrix.sh`), `pin-ecores.ps1`, the self-test scripts above |
| `terrain/` | Terrain core tools: `run.sh` runs check and bench classes (`TerrainCheck`, `FeatureCheck`...) on the core alone; `make_*_tables.py` write the feature, fossil and structure tables from the vanilla oracles (`oracle/`, `oracle-newer/`, `oracle119/`); benchmarks (`genbench.py`, `pregenbench.py`) |
| `cubic/` | Cubic Chunks comparison and benchmark |
| `flat/` | Superflat self-test |
| `ffd/` | Farmer's Future Delight conversion: table generator, registry dump, census and compare |
| `oretextures/` | Texture families of modded ores |
| `packs/` | World scans and censuses for pack testing (blocks, ores, veins, biome patches, chunk diff), RCON, pregen, Prism launch |
| `mowzie/` | Mowzie's Mobs Frostmaw/Barakoa census rig |
| `release/boot-server.sh` | Boots release jars on a plain dedicated Forge server |
| `lang/` | `build_langs.py`: the family's eighteen languages; `vanilla_keys.py`: vanilla key map |
| `assets.py` | Shared helpers for the asset generators (modern Minecraft textures, sounds, names) |
| `check_assets.py` | Checks every block state and item can be drawn and named, without a client |

## docs/

Plain Markdown: hand-written plans, API notes, patch notes and checklists, read on GitHub and in the editor and
diffed with the code. Nothing generated.

- [PLAN.md](docs/PLAN.md): scope, streams, ownership, rules
- [EXTENDED_HEIGHT.md](docs/EXTENDED_HEIGHT.md): y -64 to 319 design, patches, tests, world upgrade
- [TERRAIN_CORE.md](docs/TERRAIN_CORE.md): the 1.18.2 terrain core, results, tools
- [MODDED_ORE_VEINS.md](docs/MODDED_ORE_VEINS.md), [MODDED_RAW_ORES.md](docs/MODDED_RAW_ORES.md): other mods' ores
- [FFD_WORLDS.md](docs/FFD_WORLDS.md): Farmer's Future Delight worlds
- [CREATIVE_TABS.md](docs/CREATIVE_TABS.md): creative tab order
- [CORE_REQUESTS.md](docs/CORE_REQUESTS.md): what this mod needs from Core
- [SESSION_BRIEFS.md](docs/SESSION_BRIEFS.md): briefs for the streams
- [streams/](docs/streams/): one file per stream
- [curseforge/](docs/curseforge/): CurseForge description, changelog, screenshots
