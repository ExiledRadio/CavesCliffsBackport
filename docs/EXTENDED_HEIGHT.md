# Extended height (y -64 to 319): design

Decision (the user, relayed 2026-11-07): stream T is option A, full 1.18 world height. Bytecode patching is
approved **for this part only**. This document came before any of its code.

**Status (2026-11-11):** the height coremod (part 1) is built on branch `cc-height`, as designed here, with what
building it added: per-section entity lists (so mobs below 0 render and area queries find them), the falling-block
limits, the build limit, spawn heights from the bottom, the fog near the bottom, chunk receive/unload re-render
ranges and the entity lists `RenderGlobal` reads. How it works, every site and what was tested:
`docs/streams/height.md`. The speed numbers are in section 4. Alfheim was first refused (the user, 2026-11-11: it packs y in 8
bits in its `LightingEngine` and replaces `Chunk.relightBlock`); Alfheim 1.6 is now patched in its own classes (section
3, branch `cc-alfheim`).

The work splits in two:

1. **The height coremod** (`com.exiledradio.cavesandcliffsbackport.height`, its own small package): makes a
   1.12.2 world hold, save, send, light and draw blocks from y -64 to 319. No terrain in it.
2. **The 1.18 terrain** (`terrain`, plain Forge code, no patches): density terrain, noise caves, aquifers, ore
   veins, mountain biomes, cave regions as real 3D areas. Written on top of the coremod's small API.

Everything below was read from Forge 14.23.5.2847's sources (the line numbers are from its `forgeSrc`
sources jar) and from the installed Fluidlogged API 3.3.3 and Celeritas 2.5.0 jars.

## 1. Where vanilla assumes 0-255

### 1.1 The section layout we keep

A 1.12 chunk is `ExtendedBlockStorage[16]`, slot `y >> 4`. Ours becomes 24 slots, laid out so **every slot a
1.12 mod can compute is still right**:

| Slots | Heights | Why there |
| --- | --- | --- |
| 0-15 | y 0-255 | unchanged: `storageArrays[y >> 4]` in any mod keeps working |
| 16-19 | y 256-319 | the natural continuation: a mod computing `y >> 4` for y up to 319 lands on the right slot |
| 20-23 | y -64 to -1 | out of the way: vanilla and well-behaved mods guard `y >= 0` before indexing |

(The existing extended-height mods put -64..-1 at 16-19, so a mod indexing `y >> 4` for y 256-319 reads the
wrong blocks. Ours does not; its only cost is that "slot index x 16" is not the height for slots 20-23, and
`ExtendedBlockStorage.getYLocation()` stays correct for all of them.)

The layout only applies to worlds that have extended height (1.6). Every other world keeps 16 slots.

### 1.2 What gets patched

Our own ASM transformer, one small class per target class, each change matched against the instruction
pattern it expects (section 2). "Site" means one place in one method.

| Class | Methods / sites | Change |
| --- | --- | --- |
| `World` | `isOutsideBuildHeight` (282); `isAreaLoaded` y check (336); `getLight`, `getLightFromNeighbors`, `getLightFromNeighborsFor`, `getLightFor` (744-939: `y < 0` gives 0, `y >= 256` gives 15); `canSnowAt`/`canBlockFreeze` light checks (2962, 3015); `getHeight` / `getActualHeight` stay, made per world | `0` and `256` become this world's min and max |
| `WorldProvider` | `getHeight`, `getActualHeight` (603, 608) | 320 for an extended overworld |
| `Chunk` | constructor: array size; `getBlockState` (540), `setBlockState` (593), `getLightFor`/`setLightFor`/`getLightSubtracted` (692-742), `getBlockStorageArray` users inside it, `isEmptyBetween` (1191), `getTopFilledSegment`, `generateSkylightMap`, `generateHeightMap`, `relightBlock` (the `& 255` at 396), `checkSkylightNeighborHeight`/`updateSkylightNeighborHeight`, `enqueueRelightChecks`, `getPrecipitationHeight`, the client `read` (1240-1276) | `storageArrays[y >> 4]` becomes `Heights.slot(world, y)`; `y >= 0 && y >> 4 < length` becomes `Heights.inside(world, y)`; top-down loops start at the world's top and stop at its bottom; `getTopFilledSegment` walks slots in height order; the heightmap keeps full ints |
| `ChunkCache` | `getBlockState`, `getLightFor`, `getCombinedLight`, `isSideSolid` (97-211) | world min/max instead of 0/256 |
| `AnvilChunkLoader` | `writeChunkToNBT` (354: `Y & 255`), `readChunkFromNBT` | slots 0-15 stay in `Sections` exactly as vanilla writes them; slots 16-23 go to a second list, `cavesandcliffsbackport:Sections`, with signed `Y` (section 1.5) |
| `SPacketChunkData` | constructor (`65535` means a full chunk), `calculateChunkSize`, `extractChunkData` | "full chunk" becomes all 24 sections; the section mask is already an int, so 24 bits fit |
| `PlayerChunkMapEntry` | `blockChanged` (209-213: `x << 12 \| z << 8 \| y` in a short), `update` (161, 183, 250, 274) | changes outside 0-255 are kept as positions in a side list and sent as single-block packets; the packet format itself does not change |
| `Entity` | `onEntityUpdate`/`outOfWorld` (585: `posY < -64`) | the void starts 64 below the world's bottom |
| `ViewFrustum` (client) | `createRenderChunks`, `updateChunkPositions`, `getRenderChunk` (62: `countChunksY = 16`, 154) | 24 render chunks high, starting at the world's bottom |
| `RenderGlobal` (client) | `getRenderChunkOffset` (1053: `0 <= y < 256`), `setupTerrain`'s start chunk | world min/max |
| `EntityRenderer` / `WorldProvider` (client) | void fog and the sky going dark below the horizon | 1.18 has no void fog; off for extended worlds |

Not patched, on purpose:

* `ChunkPrimer` (a fixed 16x256x16 array): our terrain writes straight into the chunk's sections; other
  generators keep their 0-255 primer.
* `SPacketMultiBlockChange`'s format: handled on the sending side (above), so packet-reading mods see
  vanilla packets.
* `BlockPos`: its long form already holds y from -2048 to 2047.
* Random ticks (`WorldServer.updateBlocks`): they walk the section array and use `getYLocation()`, which is
  right for every slot.

Estimated size: about 15 classes, 60 sites. Each site is a few instructions; nothing replaces a whole method.

### 1.3 `y >> 4` in other mods

Mods that index sections for y 0-319 work (1.1). Mods that loop `0 .. world.getHeight()` see 0-319 and miss
the deep part, which is harmless. Mods that loop over the section array and use `index << 4` as the height
read slots 20-23 as y 320-383: wrong, but only for blocks below y 0. Known users get listed as they are found
(the pack's structure mods first: Ruins, Battle Towers, Lycanites, Roguelike Dungeons, Recurrent Complex).

### 1.4 Lighting

Sky light enters at the top of the world (320) and goes down to its bottom; the heightmap holds real heights
(negative ones too). Block light needs only the range checks above. **Alfheim and Phosphor replace vanilla's
lighting engine**, and RLCraft Revamped uses Alfheim: their engines carry their own 0-255 assumptions. Alfheim 1.6 and
Phosphor (0.2.6, 0.2.7, Hesperus 0.2.9.1-0.2.9.3) have a compat path each (section 3: a wider position key, sections by
slot, boundary flags two sections to a bit).

### 1.5 The save format, and removing the mod

* Slots 0-15 are written to `Level.Sections` exactly as vanilla writes them. Slots 16-23 go to
  `Level.cavesandcliffsbackport:Sections`, a list vanilla never reads.
* **Removing the mod**: the world still loads, with no crash and no regenerated chunks. Everything from 0 to
  255 is there; blocks below 0 and above 255 are gone. Bedrock was at -64, so the bottom of the world is open
  at y 0 and players can fall out. That is said plainly in the config comment and the mod description.
* The world's height is saved in its own data (`cavesandcliffsbackport_height` in `data/`), never guessed.

### 1.6 Which worlds, and existing worlds

* Extended height is a property of a world, chosen when it is created: a world type "Caves & Cliffs"
  (`cavesandcliffs`), and a config switch that makes it the default for new worlds. Other mods' world types join it
  through `height.otherWorldTypes` (section 10), other dimensions through `height.dimensions` (section 11). By
  default the Nether and the End keep 0-255.
* **Existing worlds are upgraded as they open** (`height.upgradeOldWorlds`, on by default, section 9), the way 1.18
  upgraded old worlds: a 0-255 Default world, or one of a type in `height.otherWorldTypes`, gets level.dat backed up
  and switches to y -64..319 at load. With the setting off, worlds keep 0-255 until an operator runs
  `/cavesandcliffs upgradeworld`.
* The 1.17 streams already built (deepslate layer, ores, geodes) keep working in old worlds within 0-255. In an
  extended world, the deepslate layer pass steps aside (it already skips worlds whose minimum is below 0), and
  the terrain places deepslate itself.

## 2. ASM, not mixins

Our own ASM coremod (`IFMLLoadingPlugin` plus one `IClassTransformer`), with no MixinBooter, which is the
user's standing preference. Mixins are not much safer here:

* Almost every site is a constant (`0`, `256`, `16`, `255`, `65535`) or an array index inside a vanilla
  method. In mixin terms that is `@ModifyConstant`/`@Redirect` on the same instructions, with the same
  conflicts when another mod touches the same method.
* Fluidlogged API, which Backport Core requires, is ASM too, and patches the same classes (`Chunk`,
  `ChunkCache`, `World`, `WorldServer`, `RenderChunk`). Two ASM transformers that each change a few
  instructions in place can run in either order; a mixin `@Overwrite` would not.
* Not depending on MixinBooter means no version clash with Cleanroom's built-in mixin or with packs that
  ship their own.

Rules for the transformer:

* Each site has an exact pattern (opcode sequence plus owner/name/descriptor, SRG names in production, MCP in
  the dev environment through FML's deobfuscation flag). If a pattern is not found, the transformer logs which
  site failed and turns extended height off for the session, rather than half-patching a class.
* Every patched site calls into one class, `height.Heights`, with plain static methods (`minY(World)`,
  `maxY(World)`, `slot(World, int)`, `inside(World, int)`, `sections(World)`), so the patches stay tiny and
  their logic is ordinary Java that can be unit-tested.
* A world without extended height takes the same code paths as vanilla, and `Heights` answers 0/256/16 for it.
* Packaging: the mod jar carries `FMLCorePlugin` and `FMLCorePluginContainsFMLMod` in its manifest, as
  Fluidlogged API does, so it stays one jar. The plugin does nothing unless extended height is possible
  (config on, no conflicting mod found).
* Mojang's frames: a class Forge does not patch (here `ViewFrustum`, `SPacketChunkData`) keeps ProGuard's
  stack-map frames, which mark a local TOP once vanilla stops reading it. Inserted code that loads such a local
  is a `VerifyError` in the real game only (dev runs recompile Minecraft with javac), so inserted loads read only
  `this` or values vanilla still reads after that point. The start-up check above loads each target without
  linking it, which does not verify it. Before a release, `tools/release/boot-server.sh <server dir> <log>
  <Backport Core jar> build/libs/<this mod>.jar` boots the release jars on a plain dedicated server with
  `-Dcavesandcliffsbackport.loadPatched=true`: `PatchCheck` then loads, links and verifies every class this mod's
  two transformers patch (`ChangesTransformer`'s too) and logs `PATCHCHECK ok`. The family's frame verifier
  (`family-notes/tools/verify/ScanAll.java`) checks both sides against the real client jar; `smallchanges` has
  the JVM verify each patched SRG class of `ChangesTransformer`.

## 3. Compatibility

| | Status | What to do |
| --- | --- | --- |
| **Fluidlogged API** (Core requires it) | Its transformers touch the same `Chunk`/`World` methods (`setBlockState`, `getPrecipitationHeight`, `enqueueRelightChecks`, light lookups); ours change other instructions in them, so both apply in either order. **But** its per-chunk fluid storage packs a position into 16 bits with y as 8 of them (`FluidStateCapabilityVanilla.serializeY` is `y << 8`): fluidlogged blocks below 0 or above 255 would land on the wrong heights. | Needs a fix outside our patches: (a) ask its author for a wider key in extended worlds (it already abstracts the serializer and has a Cubic Chunks path); or (b) Core's `Waterloggable` adapter keeps fluid states outside 0-255 itself. Until then, waterlogging works only within 0-255 in extended worlds. To settle with the Core maintainer. |
| **Cleanroom** | Runs Forge coremods and plain `IClassTransformer`s. | Test on the Dregora Cleanroom instances. |
| **Celeritas** | Replaces vanilla's chunk rendering and sizes its own section range (it hard-coded 0-16). | **Done (stream H):** its section range, and the three places it reads sections by index, are patched; tested in the Dregora Celeritas instance (blocks and built sections at -64 and 304). |
| **OptiFine** | Rewrites much of `RenderGlobal` and chunk rendering. A strict pattern miss in a client class turns extended height off with a message, rather than crashing. | Test with the Shaders instance. |
| **VintageFix** | Its `chunk_access` mixin overwrites `Chunk.getBlockState` with a 0-255 body. | **Done (stream H):** that overwrite gets the same patch as vanilla's method (Mixin reads it through our transformer); tested in the Dregora Fast instance. |
| **Nothirium** | Its own chunk renderer, camera-centred in y, with three 0-16 section limits. | **Done (stream H):** the limits and its section lookup are patched; tested in the Fast instance. |
| **Valkyrie** (Red Studio) | Without OptiFine, `@Overwrite`s `ViewFrustum.createRenderChunks`, `updateChunkPositions`, `markBlocksForUpdate`, `getRenderChunk` and `RenderGlobal.getRenderChunkOffset` with y from 0 and a 0-256 walk; Mixin applies them after our transformer, so the frustum ran y 0-383 (nothing below 0 drawn; `renderEntities` crashed above y 320). | **Done (1.1.6):** `asm/ValkyriePatches` patches its two mixin classes as Mixin reads them (as Alfheim's), with vanilla's changes; made for 0.3-Dev-5, a miss refuses with Valkyrie named (`height/ValkyrieCheck`). With Celeritas its RenderGlobal mixin does not apply (Celeritas owns `setupTerrain`). Tested on Cleanroom 0.7.14 with and without Celeritas. |
| **PaperFixes** (Elephant1214) | Its Lithium ports `pathing_chunk_cache.ChunkCacheMixin` (`pathingChunkCache`) and `path_node_cache.WalkNodeProcessorMixin` (`pathNodeCache`) overwrite `ChunkCache.getBlockState` and `WalkNodeProcessor.checkNeighborBlocks` with a 0-256 bound and `getBlockStorageArray()[y >> 4]`. ChunkCache is what render chunks rebuild from and what pathfinding reads: nothing below 0 or above 255 was drawn, and mobs saw air there (no step up). | **Done (1.1.6):** `asm/PaperFixesPatches` patches both mixin classes as Mixin reads them: bounds -64..320 and section reads through `HeightHooks.sectionAt` (a 0-255 world reads as before). Made for 2.0.1; a miss or an unread class with its option on refuses with PaperFixes and the two options named (`height/PaperFixesCheck`). `HeightSelfTest.pathing` (a zombie walks up a step at y -40) runs in the height suite and on the client test's integrated server. Tested on Cleanroom 0.6.13. |
| **Roughly Enough IDs / Just Enough IDs** (mod id `jeid`) | Their `BlockStateContainer.getDataForNBT` mixin writes palette indices and keeps the palette in the container; their `AnvilChunkLoader` mixin saves it as `Palette` for vanilla's `Sections` only. Our list's sections were saved without it and read back as block ids: below 0 and above 255, chunks came back as air, stone and nulls after a reload. Biomes become an int array: `getBiomeArray()` is a throwaway array of their error biome, and after `generateChunk` they refill the ints from the biome provider. | **Done (1.1.6):** `height/IdsCompat` saves and reads `Palette` (and REID's `Add2`) in our list through their `INewBlockStateContainer`, puts our generator's surface biomes in their int array once the chunk is in the world (`ChunkEvent.Load`, after their refill), and our biome readers read the ints. Resolved by name (no dependency); same interfaces in JEID 1.0.3-1.0.4 and REID 2.0-2.3. At start-up a 4096-block section of every saveable vanilla state is round-tripped through our save code; a miss refuses with the version named. A section an older C&C saved without its palette is left empty (never decoded) and its tag kept in `<world>/cavesandcliffsbackport_lost_sections/`. `tools/height/ids-selftest.sh` (`IdsSelfTest`). |
| **StellarCore** | `WorldBlockPosJudgement` overwrites `World.isOutsideBuildHeight` with 0-255. | Handled: with StellarCore installed, our mixin config `mixins.cavesandcliffsbackport.stellarcore.json` (plugin `height.asm.StellarCoreMixinPlugin`) rewrites the overwritten body's `y < 0` / `y >= 256` to the world's height after Mixin applies it (exact match, 1.5.22 and 1.6.0). If the body is anything else, the probe at world load keeps the world 0-255 and names the StellarCore version; `B:WorldBlockPosJudgement=false` is the fallback. |
| **Alfheim 1.6** | Replaces the lighting engine (1.4) with mixins: packs y in 8 bits of its queue key, reads sections by `y >> 4`, keeps one boundary flag bit per section in a `short`, and `@Overwrite`s `Chunk.relightBlock` and `getLightFor`. | **Done (branch `cc-alfheim`):** its `LightingEngine` and mixin classes are patched as Mixin reads them (26 sites): with extended height on, a key with 9 bits of y (x and z within 16,777,216), sections by slot, flags two sections to a bit (same save format), our `relightBlock` sites back in its overwrite. Exactly 1.6: any other version refuses, with the reason. Tested on a dedicated server (light across chunk borders and down shafts below 0, across a restart; Default-world light unchanged) and in the Dregora Cleanroom copies (`height.md`). |
| **Phosphor** (and its fork Hesperus) | Replaces the lighting engine (1.4), with Alfheim's 8-bit y (Alfheim descends from it). | **Done (branch `cc-phosphor`):** the Alfheim design, in Phosphor's own classes (`LightingEngine`, `LightingHooks`, `LightingEngineHelpers`, `MixinChunk`; 28 sites). Phosphor 0.2.6 and 0.2.7 and Hesperus 0.2.9.1-0.2.9.3 (the same bytecode where it matters); any other version refuses, with the reason. Tested on the dev server (`height.md`). |
| **Cubic Chunks** | Stores any height in 16x16x16 cubes. | The coremod refuses to turn on; the Caves & Cliffs world type is a Cubic Chunks one instead (y -64 to 319, the same 1.18 terrain in cubes; `docs/streams/cubicchunks.md`). |
| **The other extended-height mods** (Caves Not Cliffs, Farmer's Future Delight) | Same job, different layouts. | Detected at startup; extended height refuses to turn on, with a message. |

## 4. Speed

Hard requirement (RLCraft Revamped). The measurement already on file: vanilla 68 chunks/s, the existing
extended-height terrain mods about 15 (4.5x slower), on the 14900K, same seed.

* **Height alone** (vanilla terrain in an extended world, the patches active): **at most 1.2x vanilla's time
  per chunk.** The extra 128 blocks of height are mostly empty sections above (never allocated) and solid
  stone below, which our generator writes section by section.
  **Measured 2026-11-11** (`python tools/height/bench.py 2`: the `heightbench` self-test on a dev server pinned to
  the E-cores, logical processors 16-31; seed 1718; a 24x24 square of chunks at chunk (1000, 1000), generated and
  populated, after an 8x8 warm-up; then each chunk written to NBT as a save does, four times; a fresh world per run;
  best of two rounds; every other stream's world generators on in all three modes):

  | Mode | Generate + populate | Write to NBT | Chunks/s | vs vanilla |
  | --- | --- | --- | --- | --- |
  | vanilla (`height.enabled=false`: nothing patched) | 11.96 ms/chunk | 3.14 ms | 83.6 | 1 |
  | coremod on, Default world | 12.47 ms | 3.48 ms | 80.2 | gen x1.04, gen+save x1.06 |
  | coremod on, Caves & Cliffs world (y -64..319) | 13.30 ms | 4.10 ms | 75.2 | **gen x1.11, gen+save x1.15** |

  Within the 1.2x target. The extended world's extra cost is the four deep sections each chunk now has (filling
  them, and writing them to the save); the run-to-run spread of vanilla itself was about 7%.
* **1.18 terrain**: **at most 2x vanilla's time per chunk, aim 1.5x**, and at least 34 chunks/s on the same
  machine and seed. How: 1.18's own cell interpolation (density sampled at 4x8x4 cell corners only), column
  noise cached per chunk column, and noise for chunks around the one being generated computed ahead on a
  small worker pool (the main thread then only fills blocks). No noise sampled per block.
  **Measured 2026-11-12** (stream G, `docs/streams/generator.md`): the 1.18 generator takes **0.61x** vanilla
  1.12's time per chunk on the 16 E-cores (5.99 vs 9.76 ms/chunk, 167 chunks/s; `tools/terrain/genbench.py`, this
  section's harness) and 0.69x on four E-cores (7.20 vs 10.43 ms). Head-to-head with Chunk Pregenerator on plain
  servers (`tools/terrain/pregenbench.py`): 57.2 chunks/s, vanilla 46.9, Caves Not Cliffs 9.7, Farmer's Future
  Delight 8.8. With trees and vegetation merged (same day): **0.44x** (5.13 vs 11.63 ms/chunk, 195 chunks/s) and
  57.1 chunks/s against vanilla's 49.6 head-to-head.
* **Measured** before each part merges: a pregeneration benchmark on a dedicated dev server, fixed seed, a
  fixed square of chunks, chunks/s and ms/chunk against plain vanilla on the same build, run pinned to the
  E-cores (memory note on P-core instability).

## 5. Test plan

Automated, headless, no hand play.

1. **`Heights` logic**: plain unit tests of the slot layout (every y from -64 to 319 to its slot and back),
   with and without extended height. No patches involved.
2. **Patched paths** (`-Pselftest=height`, dev server with the coremod loaded through
   `-Dfml.coreMods.load`): set and read a block at every height; light it, and check sky light at -64 under
   open sky and block light at 319; save a chunk to NBT and read it back (both section lists, signed `Y`);
   write `SPacketChunkData` to a buffer and check the section mask and size; change 20 blocks below 0 in one
   tick and check single-block packets go out; an entity falls into the void below -128; a non-extended world
   behaves as vanilla (the whole existing self-test suite passes unchanged). Mob spawner blocks
   (`SpawnerHeightChecks`): zombie, skeleton, spider and pig spawners at y -40, -10, 5 and 100 spawn alike for a
   survival and a creative player, and not for a spectator. With Tricky Trials Backport in `eclipse/mods`
   (`TrialSpawnerHeightChecks`), a trial spawner's wave and reward at y -40 as at y 100. No patch was needed:
   every read on the spawner path goes through `World` methods that are already patched.
3. **Removal**: copy an extended test world, strip our section list from its region files with a script, load
   it on a server without the mod: it loads, 0-255 intact, no chunk regenerated.
4. **Client**: a client self-test that creates a single-player world through the integrated server, waits for
   the chunks around the player, and checks the render frustum is 24 high and that the client chunks hold
   blocks at -64 and 319. Logged, not looked at. With OptiFine/Celeritas: start-up and that same log.
5. **Pattern drift**: the transformer reports, per site, found or not; the test fails on any "not found".
6. **Speed**: section 4's benchmark, recorded in this document with its numbers.

## 6. For other mods (Backport Core)

`WorldHeights` in Core already answers min/max height for the other extended-height mods. It gets a branch for
ours (CORE_REQUESTS 11), so Wild Update's deep dark and Tricky Trials' trial chambers use 1.18's real heights
in our worlds and 0-255 elsewhere.

## 7. Order

1. This document (now). The user reviews it.
2. Read Alfheim's lighting and Celeritas's section manager (section 3); settle Fluidlogged API's y packing with
   Core's maintainer.
3. The coremod with `Heights`, tests 1, 2, 5; then save, packets, removal (test 3); then the client (test 4).
4. The terrain on top, part by part, each benchmarked (test 6).

## 8. Open points for the user

* **Alfheim**: works (1.6; section 3). A new Alfheim version refuses extended height until its patterns are checked.
* **Fluidlogged blocks outside 0-255** wait for (a) or (b) in section 3.
* **Old worlds stay 0-255** unless upgraded (section 9).

## 9. Upgrading an old world

`/cavesandcliffs upgradeworld` (operator level 4: the server console, or a single player with cheats on) upgrades a
0-255 Default world to y -64..319 the way 1.18 upgraded worlds from 1.17. Package `upgrade`; the terrain side is
`terrain.UpgradeTerrain`, `terrain.core.Upgrade` and `terrain.core.Blending`.

**The command.** `upgradeworld` explains what happens and asks for `upgradeworld confirm` within 60 seconds. Confirm
saves the world, copies `level.dat` to `level.dat.before-extended-height` and writes
`data/cavesandcliffsbackport_upgrade.dat` (state pending); it tells the player to back up the world folder and
restart. `upgradeworld cancel` clears a pending request; `upgradeworld status` reports progress. It refuses when:
extended height is off (Cubic Chunks, Caves Not Cliffs, Farmer's Future Delight, an Alfheim other than 1.6, a
Phosphor other than the supported ones, the config switch, a missed patch site: `HeightContent.refusal()`); StellarCore
keeps `World.isOutsideBuildHeight` at 0-255; the structure guard patch was not applied; the world type is not
Default (1.18 upgraded Default, Large Biomes and Amplified; this mod has only Default's terrain); the world is
extended or upgraded already, or the request is pending.

**At open, without the command** (`height.upgradeOldWorlds`, default true; `upgrade.AutoUpgrade`). 1.18 upgraded an
old world when it was opened. With the setting on, `WorldUpgrade.worldConstructed` finds an overworld with no upgrade
state and asks `AutoUpgrade.run`, which leaves it alone, with a log line saying why, when: the world has no chunks yet
(a new world: it is made at the configured height instead); it has an upgrade state or its height file says y -64
already; its type is neither Default nor in `height.otherWorldTypes`; extended height is off or refused (the
command's reasons; `AutoUpgrade.heightOff` logs for the "off" case, which returns before the upgrade code); or
level.dat can't be copied. Otherwise it copies `level.dat` to `level.dat.before-extended-height` (every time, over an
older copy), marks the world pending as `upgradeworld confirm` does, logs the backup's full path, and the switch below
runs in the same call, before any chunk is loaded or ticked. Server side, so the same on a dedicated server; in single
player the first player in is told once in chat, with the backup's path. A world made 0-255 on purpose in a game with
the setting on is upgraded at its next open, so the setting's comment says to turn it off for such games; the command
stays for upgrading one world at a time with the setting off. Self-test `autoupgrade` runs every case on fixture
folders; `tools/height/dimensions.sh` turns the setting off for its second run, which reopens a 0-255 Default world.

**Warning and backup** (`upgrade.LoadChanges`, `upgrade.client.LoadWarningScreen`). Everything that changes an
existing world as it opens answers one query, `LoadChanges.describe(worldDir, WorldInfo)`: translation keys for plain
lines saying what changes, nothing written. The upgrade above is built in; other parts register a
`LoadChanges.Source`. In single player the world list's entries are swapped (`LoadWarningClient`, at the screen's
init) for ones that ask before vanilla's own join: a world that would change shows what changes, that the whole world
is copied first and where, Back and Continue, and "Don't show this again", which is kept in the world's
`data/cavesandcliffsbackport_loadwarning.dat` so each world asks once. Back changes nothing. At load, before anything
changes (`HeightHooks.worldConstructed`, server thread), `LoadChanges.atLoad` logs the same lines and, the first
time, zips the whole world (all but session.lock) to `backups/<date>_<folder>.zip` beside `saves`, or beside a
server's world folder, as modern vanilla's "Backup and load" does; the zip's path is kept in the same file. A
dedicated server has no screen: the log is its warning, and the zip is made all the same. If the zip fails, the
world is left as it is at that load. Client test `runClient -Pclienttest=loadwarning` drives the real world list.

**The switch, at load** (`WorldUpgrade.worldConstructed`, from `HeightHooks.worldConstructed`, before the world's
height is read and before its chunk generator exists). The checks run again; then every chunk in `region/*.mca` is
recorded as old (one bit per chunk, from the region headers), `cavesandcliffsbackport_terrain.dat` says 1.18 (with the
newer biomes the installed backports have), `cavesandcliffsbackport_height.dat` says -64..319, the state file says
upgraded (written last, atomically), and the world type becomes Caves & Cliffs (level.dat gets it at the next save;
an upgraded state file puts it back if level.dat lags). Stopping or crashing at any point leaves the old world or the
upgraded one.

**Old chunks** (`ModernGenerator.upgradeChunk`, on `ChunkDataEvent.Load`, before the chunk joins the world). A chunk
whose save has no `cavesandcliffsbackport:Sections` list was written by the 0-255 world. As in 1.18
(`ChunkHeightAndBiomeFix`, `BelowZeroRetrogen`, `ChunkStatus.NOISE`):

| 1.18 | Here |
| --- | --- |
| Retrogen only for chunks with bedrock somewhere at y 0 that are not air all over y 0 | Same; others stay empty below 0 |
| `missing_bedrock`: columns with air at y 0 stay air below 0 | Same |
| Noise, surface rules and carvers only in y -64..-1 (the generation height accessor); carvers up to y -1 | Same (`Region.writeTop`, `Carvers.highest`) |
| Bedrock at y 0..4 becomes deepslate (`replaceOldBedrock`); the surface rules put the new floor at -64 | Same |
| Features write only below 0 (`WorldGenRegion.ensureCanWrite`), in any of the 3x3 chunks | Same, for features of the upgraded chunk |
| Chunks the old version never populated: retrogen to their status, then features at every height | Same (`Upgrade.decorateAll`, 1.12's `TerrainPopulated` false) |
| Biomes below 0: the old column biome, but lush and dripstone caves stay | Same; 1.12 biomes become 1.18's by Mojang's renames (`BiomeMap.upgraded`) |
| Carvers skip what lies within 4 blocks of the old 0..255 box (`addAroundOldChunksCarvingMaskFilter`) | Same (`Blending.CarveMask`) |
| Old blocks the features read from y 0 up | The old chunk's blocks; a block the 1.18 terrain has no code for reads as stone (air, water and lava as themselves) |

The chunk's light is checked again once its neighbors load (`setLightPopulated(false)`), so lava and lichen below 0
light up. Its 3D biomes are saved with it (`cavesandcliffsbackport:Biomes3D`), since they are not the noise's.
Nothing from y 0 up changes but the bedrock rule, in a chunk 1.12 populated.

**New chunks** blend toward old ones within 7 chunks, as `Blender` does: the offset, factor and jaggedness splines
lerp toward the old terrain's heights (`blendOffsetAndFactor`), the density at noise corners right at the border toward
the old blocks' (`blendDensity`, read as `BlendingData.getDensityColumn` reads them), and the biomes toward the old
ones (`blendBiome`, with the same shift noise). The old chunks' data is read from loaded chunks or straight from the
region files (`upgrade.OldChunks`, no chunk is loaded). Differences: the inverse-distance sums visit old chunks in a
fixed order, not fastutil's hash order (last-bit differences); `Blender.generateBorderTicks` is not ported (the
generator's own fluid updates cover the border); a feature of an old chunk being upgraded that crosses into a neighbor
written already is cut there, as any feature crossing into an existing chunk in this generator is.

**Structures** (`upgrade.StructureGuard`). Every 1.12 structure generator makes its starts in
`MapGenStructure.recursiveGenerate`; the coremod hands each new start to the guard there (a mod-compat site: a miss
leaves the class alone and only blocks the upgrade). A start whose chunk is old, or whose bounding box reaches into an
old chunk, is emptied (no pieces; kept so the chunk is not asked again). That covers 1.12's own structures, Backport
Core's `ScatteredStructure`, `ModernJigsaw` and data-driven structures, ancient cities and trial chambers, and other
mods' `MapGenStructure`s; structures that other mods build from an `IWorldGenerator` of their own are not covered.
Starts saved before the upgrade are read from the save and go on as before.

**Tests.** `sh tools/height/upgrade.sh -Pcore_version=1.4.5` (`UpgradeSelfTest`, three servers on one world):
`upgrade1` makes a Default world, a 12 x 12 chunk area around a village with known blocks, and runs the command;
`upgrade2` checks the old chunks byte for byte from y 0 up, deepslate, caves, ores and bedrock below, the bedrock
hole, new chunks at full height, the border, the structures and the command's refusal; `upgrade3` restarts and
checks every chunk loads as it was saved and none is upgraded twice. Results (2026-11-23): 144 old chunks upgraded as
they loaded in 3.2 s; 9,326,498 blocks from y 0 up the same, 110,686 bedrock blocks now deepslate, none else changed;
below 0, 1.45 million deepslate, 12,660 deepslate ores, bedrock at -64 in every column but the hole's. At the border
the new terrain's ground is 0.3 blocks from the old on average (the unblended 1.18 terrain 1.9). 16 structure starts
since the upgrade: 12 built, all clear of the old chunks; 4 emptied; the village saved before the upgrade keeps its
pieces.

A world made with Farmer's Future Delight (its own y -64..319 world type) is converted when it is opened without it, and becomes an upgraded world whose chunks are all old and done: `docs/FFD_WORLDS.md`.

## 10. Other mods' world types (RTG, OTG, Biomes O' Plenty)

New worlds of a world type in `height.otherWorldTypes` (default `RTG`, `OTG`, `BIOMESOP`) run from y -64 to 319 under their own
terrain. They keep their world type, chunk generator, biome provider and structures. Each chunk gets 1.18's part below
y 0 by section 9's old-chunk rule, so every chunk of such a world is an old chunk (`WorldUpgrade.hybrid`, saved as
`Hybrid` in `cavesandcliffsbackport_upgrade.dat`). The user chose this level on 2026-11-24 ("A"). The alternative, 1.18's
caves and aquifers from their surface down, was not built.

* **Which worlds.** `HeightHooks.worldConstructed`: a world with no saved height and no region files, of a listed type.
  It is extended, and `WorldUpgrade.startHybrid` writes the state and the 1.18 terrain choice (`ModernTerrain.chooseModern`,
  with the installed backports' newer biomes). An existing world of a listed type stays 0-255, but
  `/cavesandcliffs upgradeworld` accepts it. Its old chunks upgrade as in section 9, and it stays its type.
* **The pipeline beside their generator.** `ModernTerrain.host(world)` is the world's `ModernGenerator` in a Caves &
  Cliffs world. In a hybrid world it is a `ModernGenerator` built with `hybrid` (made on first use), which is not the
  world's generator. It replaces no structure generator and has no beards. The world events (tick, save, chunk load,
  save and unload, world unload) go to it. `ModernTerrain.owns` stays false, so this mod's 1.17 generators keep
  decorating y 0-255. The deepslate layer runs there too (`DeepslateLayer.eligible`).
* **When a chunk gets its part.** A chunk loaded from disk gets it at `ChunkDataEvent.Load` (section 9). A chunk the
  generator just made gets it at `ChunkEvent.Load`. `ChunkProviderServer.provideChunk` posts that right after
  `generateChunk` and before `populate`, so 1.12's population sees the finished chunk
  (`ModernGenerator.hybridChunkMade`). The chunk's sky light map is generated again.
* **Neighbors not made yet** (`UpgradeTerrain.hybrid`). They count as old and still to upgrade, with their blocks from
  y 0 up unknown. Features read the noise's blocks there and write only below 0 (`Region.writeTop`). Nothing blends:
  every chunk is old, and 1.18's Blender inside old land changes nothing. The carvers keep 1.18's mask around old
  chunks. 1.12's population decorates from y 0 up (`decorateAll` is never set).
* **Biomes.** A held chunk's fill may run before the chunk exists, so its stored biomes are redone from the real chunk
  when it is written (`Upgrade.retrogenBiomes`). From y 0 up they are its column biome. Below 0 they are the column
  biome too, except lush caves, dripstone caves and the deep dark, which stay (1.19 keeps the deep dark as well; Default
  upgrades now do too). A biome 1.18 has no counterpart of (OTG's own, other mods') is plains there, not the noise's.
  `ModernTerrain.biomeAt` answers only below 0 in these worlds, so from y 0 up this mod's 1.17 cave regions decide
  lush and dripstone as before.
* **OTG above y 255** (`height.compat.OtgHooks`, patch `ModCompatPatches.OtgMaterialPatch`): OTG's
  `ForgeWorld.getMaterial` answers null for y 256 and up, and its snow and ice pass (`FrozenSurfaceHelper`) walks down
  from the height map without expecting one. So anything built above 255 beside a chunk OTG then populated crashed the
  server (found by the client test's room at y 300). Above 255 it now gets the block there (air where not loaded).
  `HybridSelfTest.otgAbove255`: a platform at y 280 in a cold biome, then its neighbors. It crashes with
  `-Dcavesandcliffsbackport.height.skipOtgPatch=true` and passes without it.
* **Structures.** The structure guard does nothing in a hybrid world. The generator's structures are the same ones
  as before the upgrade and start where they always did.
* **The client.** It decides extended height from the world type, which here is RTG's or OTG's. `height.HeightPacket`
  (id 66) tells it the overworld is extended, and `height.client.ClientHeight` extends the client world and lays out
  the render chunks again (`RenderGlobal.loadRenderers`), remaking the chunk provider's `EmptyChunk` (built with
  16 sections of entity lists: `RenderGlobal.renderEntities` crashed with index 20 next to unloaded chunks).
  - It is sent once per connection, as the connection starts (FML's `ServerConnectionFromClientEvent`, before the
    join packet). The client keeps it until it disconnects (`HeightHooks.serverOverworldExtended`, cleared on
    connect and disconnect), so every overworld client world (login, portal, respawn) is extended when it is made.
  - It is not enough to send it when the player joins the world: a respawn from another dimension sends the chunks
    near the spawn before the player joins (`recreatePlayerEntity`, when another player keeps them sent). Measured
    with `RespawnProbe`: 72-81 of 81 chunks.
  - It is also sent from `EntityJoinWorldEvent`, as a fallback (the client then extends its current world).
  - No packet goes to a player with no FML dispatcher (another mod's fake player): FML would throw.
* **Tests.** `sh tools/height/hybrid.sh <server dir> <RTG|OTG> <jar>` runs four servers (`HybridSelfTest`):
  - `hybridnew`: a fresh world;
  - `hybridreload`: a restart;
  - `hybridrespawn`: over real ticks, with a witness at the spawn, a login and respawns from the Nether and the End
    (`RespawnProbe`);
  - `hybridold1`: a 0-255 world of the type, then the command;
  - `hybridold2`: the upgrade.

**Biomes O' Plenty (1.3.0).** BoP 7.0.1.2445's world type is `BIOMESOP` (`WorldTypeBOP`), and its generator
`ChunkGeneratorOverworldBOP` implements IChunkGenerator directly. It needed no code of its own: its biomes lay bedrock
at y <= rand(5) as vanilla's do (`BOPOverworldBiome.genTerrainBlocks`), so every chunk has bedrock at y 0 and takes the
hybrid rule. Its caves and ravines are vanilla's `MapGenCaves`/`MapGenRavine` through `InitMapGenEvent`, and its
decoration (gem ores at y 4-32 and the rest) runs from population, from y 0 up. Its `generator-settings` JSON
(`tempScheme` and the rest) stays in level.dat through the upgrade.
* **Defaults.** `BIOMESOP` joined the default list in 1.3.0. `ConfigMigration` adds it, once, to an installed config
  whose list is still `RTG, OTG` (Forge never writes a changed default into an existing file). It records the step in
  `config/cavesandcliffsbackport-migrations.txt`, so a player who takes it out again keeps it out; a list someone
  edited is left alone. Self-test `configmigration` (in `all`).
* **Tests** (rig `G:\VBPTest\cc-hybrid-bop`, Forge 2860, BoP universal jar, Core 1.6.0, Fluidlogged API):
  `sh tools/height/hybrid.sh <rig> BIOMESOP <jar>` passes all five phases with BoP's default settings and with
  `generator-settings={"tempScheme":"latitude"}`: hybridnew 275/0 (324 chunks: 248,632 bedrock blocks at y 0..4 became
  deepslate, 0 other changes from y 0 up; lush caves below 0), hybridreload 14/0, hybridrespawn 16/0, hybridold1 3/0
  (the command accepts the BoP world), hybridold2 21/0 (100 old chunks upgraded, every block from y 0 up kept,
  level.dat backed up as `level.dat.before-extended-height`). The structure guard stays off, as for RTG and OTG: BoP's
  structures start where they always did.
* **In game** (shot rig `G:\VBPTest\ccbop-shots`, latitude, seed 12345): a 0-255 BoP world was upgraded by the
  command after the migration added `BIOMESOP` on the server's first 1.3.0 start; 1,167 old chunks. Census of 2,044
  chunks: no BoP block below y 0 (its gem ores stay at y 4-32 and get this mod's deepslate forms in the deepslate band),
  no bedrock left at y 0..4. The same world not upgraded stays 0-255 after the update (it has region files).

**Other world types, beyond RTG and OTG (1.3.0).** Any world type can be listed by its level.dat name, vanilla's too
(`largeBiomes`, `amplified`, `customized`), as long as it is not `default` (that is section 9's upgrade). The hybrid
rule needs nothing from RTG or OTG: it takes the chunk the world's own generator made, and gives 1.18's part below 0 to
any chunk with bedrock at y 0 (section 9's retrogen rule). A world type with no bedrock at y 0 (a void or sky world)
stays empty below 0. `tools/height/worldtypes.sh <type>` runs `hybridnew` and `hybridreload` on the dev server with that
vanilla type listed.

## 11. Other dimensions (1.3.0)

`height.dimensions` (dimension ids, empty by default) gives other dimensions y -64 to 319. Code: `height.HeightDimensions`
(the server's decision, the saved height), `height.HeightDimensionsPacket` (packet 67, the client's notice).

* **Which dimensions.** A listed dimension made for the first time: no saved height and no region files in its folder.
  Its height is saved in its own `data/` (`DIM-1/data/cavesandcliffsbackport_height.dat`), so deleting the folder starts
  it again. A dimension made extended stays extended when its id leaves the list; the log says so. One generated before
  keeps 0-255, and the log names its folder. The overworld (0) is never listed: it goes by its world type.
* **What fills the extra height.** Nothing. The dimension's own generator makes its terrain from y 0 to 255 as before
  (a 1.12 `ChunkPrimer` holds nothing else), and the 8 extra sections start empty: room to build below the floor and
  above the roof. 1.18 never extended the Nether or the End either (its Nether is 0-255 with the roof at 128), so there
  is no 1.18 terrain to put there.
* **Refusals.** A listed dimension stays 0-255, with a log line naming the dimension and the reason, when: it was
  generated before; its world answers the build height itself (a mod's World subclass or a mixin overriding
  `isOutsideBuildHeight` or `isValid`: the same probe as the overworld's, run on each such world); or extended height
  is off for the session (`HeightContent.refusal()`). Entries that are not whole numbers, and 0, are logged once and left
  out.
* **Mob spawning.** Spawn attempts draw their height from the world's bottom, as 1.18's do and as in an extended
  overworld (`Heights.spawnY`). With nothing built below 0 the draws there find empty space, so a dimension's mobs come
  less often: in the Nether, with its roof at 128, about a third of the attempts land below the floor. The user chose
  this over vanilla's draw from y 0 on 2026-12-01, so that builds below 0 get mobs too.
* **Differences from the overworld.** The deepslate layer, if a pack lists the dimension in `deepslate.dimensions`, still runs there (its terrain is a 1.12
  one). The Nether's actual height stays 128 (its roof and portals), its world height becomes 320; portal searches run
  from 127 down to -64 (section 1.2), 1.5 times the rows. The End's void starts at -128.
* **The client.** It extends a dimension's client world as it makes it, from the set the server sent. The set goes out
  when the connection starts (every loaded extended dimension, and every listed one that will be extended when it
  loads: the player's own dimension is loaded just before), to every player whenever a dimension becomes extended as
  it loads (a portal or a respawn loads the target first, then sends the respawn packet), and when a player joins an
  extended dimension (a fallback that extends the current client world).
* **Tests.** `sh tools/height/dimensions.sh` (`HeightDimensionsSelfTest`, two servers on one Default world):
  `heightdims1` lists -1, 1, a dimension of the test's own (1801, an overworld-like generator, as mining dimension mods
  make) and 1802 (a region file made before it loads), plus Twilight Forest's 7 when its jar is in `eclipse/mods`; it
  checks each one's height, saved height, own terrain, empty extra sections, blocks at -64, -1, 256 and 319, block light
  at -40, spawn heights from the bottom, the void, the refusal of 1802, an unlisted 1803, and the client notice. `heightdims2` empties the
  list: the dimensions stay extended and their blocks at -60 and 300 load from disk. The client test (`runClient
  -Pclienttest=height`) checks a listed Nether and End on the client (extended, frustum 24 high, blocks at -60 and 300
  arrive) when the dev config lists them, and that they are not extended when it does not.

## 12. A configurable top (research only, not built)

Asked 2026-12-01 (code quality plan, Q5 phase B): what would a top other than 319, e.g. up to 511, cost? The bottom
stays -64 here; a lower bottom moves vanilla's section 0 and is not considered.

**What is per world already.** The world's min and max are fields on each `World` (`HeightWorld`), saved in its
`data/`, and every patched site asks `Heights` for them. Section 1.1's layout is the part that is fixed: `HeightLayout`
maps y to a slot with constants (slots 0-19 for y 0-319, 20-23 for y -64..-1), and the compat patches find a section from
a section y alone (`HeightHooks.sectionAt` for Celeritas, Nothirium, OptiFine, PaperFixes), with no world at hand. A
taller top makes the low slots move (to 32-35 for a top of 511), so the mapping would have to come from the section
array's length, which every one of those sites can see. That part is mechanical: `HeightLayout` and its 9 callers, and
the -64/320/24 constants in 7 files (and the literal -64 and 320 in a few terrain classes).

**What breaks at 32 sections (a top of 447).** Up to y 447 the chunk has 32 sections and these still fit:

| Limit | Where | Up to 447 | 511 (36 sections) |
| --- | --- | --- | --- |
| Section mask, an `int` | `SPacketChunkData`, our `fullChunkFilter` | 32 bits, all set (-1) | does not fit: the packet needs a second mask, a format change every packet-reading mod (proxies, replay mods, Celeritas' and OptiFine's chunk receive) sees |
| Alfheim and Phosphor boundary flags, a `short`, two sections to a bit | our Alfheim and Phosphor patches, saved in each chunk | 16 bits x 2 = 32 sections, same save format | three sections to a bit (more boundary checks, same format) or an `int` (a save format change their worlds would keep) |
| Alfheim and Phosphor queue key, 9 bits of y | `AlfheimKey`, `PhosphorHooks` | -64..447 exactly | 10 bits: bit 59 is spare, so x and z keep their range |
| Section `Y` in our save list, a signed byte | `HeightHooks.writeSection` | fits | fits (to y 2047) |
| `PlayerChunkMapEntry`'s changed-section bits | vanilla, sections 0-15 only | ours go through the side list | the same |

**What costs at any taller top.**

* **Client memory and frame time.** Vanilla's `ViewFrustum` allocates render chunks for the whole height at every render
  distance: 33 x 33 x 24 = 26,136 at 16 chunks now, 34,848 at a top of 447 (x1.33), 39,204 at 511 (x1.5). Celeritas,
  Nothirium and OptiFine size their section grids the same way. Empty render chunks are cheap to draw but each holds
  its objects and is visited by the visibility walk every frame.
* **Every renderer patch again.** Celeritas, Nothirium, OptiFine (with and without Render Regions and shaders),
  Valkyrie, PaperFixes, Alfheim, Phosphor and the ID mods (section 3) were each built and tested against 24 sections;
  each would need the matrix of tops tested, in the Dregora Cleanroom instances and on Forge.
* **Sky light.** It enters at the top and fills down to the first opaque block; above the terrain the sections stay
  unallocated, so the cost is the walk, not storage.
* **The 1.18 terrain.** Its noise is 1.18's, -64..320 (`NoiseSettings` height 384, the top slide). A taller world
  gets the same terrain with more air above it; taller mountains would be a terrain change of its own, against seed
  parity with Chunkbase.
* **Mods that ask the height.** `world.getHeight()` answers the new top; mods that size arrays from it (map mods,
  structure scanners) need checking again. Backport Core's `WorldHeights` passes the real range to the family.
* **Changing an existing world's top.** Growing it is possible in principle (the new sections start empty, the save
  list is keyed by section y), shrinking never (blocks above would be lost). It would need its own command, as
  section 9's.

**Estimate.** A configurable top up to 447, per world and chosen at creation: about 2 weeks (the length-based layout,
the constants, a `height.maxY` setting with the allowed values 320, 384 and 448, the client notice carrying the range,
then the full height suite and the renderer matrix at each top). 511: the same plus a chunk packet format change and
the Alfheim/Phosphor flag layout, and the compat retest that comes with a packet change; at least twice that. The
range stays fixed until a pack asks for one of these with a reason the empty space above 319 does not already meet.
