# 1.5.5

*   **Ore Stone Variants**: worlds with 1.18 terrain had every ore twice, and that mod's stone and granite ores lay in the deepslate. Now there are 1.18's amounts at 1.18's heights, ores in granite, diorite and andesite are that mod's blocks, and ores in deepslate are deepslate ores. They drop raw iron and raw gold. New chunks only. Setting: `height.oreStoneVariants` (on).
*   Fixed, RLCraft Dregora and other Open Terrain Generator packs: the game sometimes crashed while the first land of a world was made.
*   Fixed, RLCraft Dregora: the modpack's own deepslate ores dropped the ore block. They drop raw ore now, and Silk Touch still gives the block.
*   Fixed, RLCraft Dregora: the parasite biomes had no deepslate below y 0, and their liquid ran down to the bottom of the world and slowed the game. The land below is there now, and the liquid stays where it belongs. Places already explored are repaired once, when you next go there.
*   Fixed: Galacticraft's ores (copper, tin, aluminum, silicon) had no deepslate version and lay in deepslate as stone ores. New chunks get the deepslate ones.
*   Fixed: deepslate lapis ore had no picture in Waila, and middle click gave a broken one.
*   Fixed, HBM's Nuclear Tech (every 1.12.2 edition: Community, Final, Reforged, Extended, Reloaded and Hamster Reloaded): nuclear explosions stopped at y 0. Craters and fallout go down to the bottom of the world now.
*   Fixed, HBM's Nuclear Tech: fallout left deepslate ores as they were. It changes them as it does the stone ones, and another mod's uranium ore becomes schrabidium or scorched uranium ore too.
*   Fixed, HBM's Nuclear Tech: the ores of graphite schist, and others that lie in a rock of their own, no longer have a deepslate version.
*   Fixed, HBM's Nuclear Tech (Community Edition, Final and Reforged): its ores stayed at y 5 to 60. They spread from y -64 to 63 in Caves & Cliffs worlds now, as the other editions' ores did already. In every world they are found in deepslate too.
*   Fixed, HBM's Nuclear Tech: bedrock ores and bedrock oil never generated, and depth rock hung at y 0. They are on the world's floor now, and the excavator, the mining laser and the fracking tower reach it.
*   Fixed, HBM's Nuclear Tech: the ores of graphite schist did not generate in Caves & Cliffs worlds in the Extended, Reloaded and Hamster Reloaded editions. Ores that another mod puts in a rock of its own stay in that rock.
*   Fixed: the game crashed at the start with NTM Reforged.
*   Fixed: with GregTech CEu, its stone spheres and ore veins stuck out of the ground, in water and through trees when SussyPatches was installed, and its veins were pulled apart. They generate as GregTech makes them now. New chunks only.
*   New setting `height.sealOldFloor` (on): a liquid that another mod's terrain keeps at y 0 does not run out into the caves below.

# 1.5.4

*   **Ores match your resource pack's stone.** With a resource pack that changes stone or deepslate but not an ore, the rock behind the ore changes too, at the pack's resolution. The ore itself stays as it is. Works for vanilla's ores, other mods' and a modpack's own, such as RLCraft Dregora's deepslate ores. An ore the resource pack draws itself is left alone. Setting: `deepslate.oreBackgrounds` (on).
*   A modpack's own deepslate ores, such as RLCraft Dregora's, drop what the Caves & Cliffs ones do: raw ores, or coal, redstone, lapis, emeralds and diamonds, with Fortune. They only dropped themselves. Silk Touch still gives the ore block. Setting: `deepslate.moddedRawOreDrops`.
*   Fixed: the spyglass did not zoom with OptiFine's Dynamic FOV off, as in RLCraft, or with FOV Effects turned down.
*   Fixed: with Mekanism installed, raw ores could not be melted in Tinkers' Construct's smeltery (Tinkers' Antique too). A raw ore melts into as much as its ore.

# 1.5.3

*   Fixed: with NotEnoughIDs, blocks below y 0 and above y 255 turned into other mods' blocks after a world was saved and opened again (deepslate ores became machines, logs and others). New chunks only: blocks that already changed can't be brought back.
*   Fixed: in RLCraft Dregora and other OTG worlds, other mods' ores that the world preset places itself (NuclearCraft, Biomes O' Plenty's gems and others) stayed above y 0. They go down into the deepslate too. New chunks only.
*   Fixed: some of other mods' biomes never generated in Caves & Cliffs worlds, such as Traverse's thicket, woodlands and glacier spikes. New chunks only; with such mods, new chunks in an existing world can get other biomes than before.
*   Fixed: with Biomes O' Plenty, the fog under water was black below y 0, a dark or black screen with some shader packs.
*   Fixed: with Dynamic Surroundings, thick fog hid almost everything in caves below y 0.
*   Fixed: with block ids over 4095 (Roughly Enough IDs), Better Caves did not carve its caves, worlds converted from Full-Featured Depths got wrong blocks, and other mods' blocks at the edge of an upgraded world turned to stone.

# 1.5.2

*   **The Lost Cities** (2.0.22): a new world type, Lost Cities (Caves & Cliffs), builds Lost Cities' cities, highways and railways on the 1.18 terrain from y -64 to 319. Away from them the world is a Caves & Cliffs world of that seed; only glow lichen spots can differ.
*   Lost Cities' own world types (Lost Cities, Lost Cities (BoP)) run from y -64 to 319, as OTG and RTG worlds do: Lost Cities' terrain from y 0 up, and 1.18's deepslate, caves and ores below it. Existing Lost Cities worlds can be upgraded with /cavesandcliffs upgradeworld. A config that still has the default list gets them added to height.otherWorldTypes.
*   New setting `height.flatBedrock` (off): one flat layer of bedrock at y -64 instead of 1.18's uneven floor from y -64 to -60, for quarries and other mods that need a flat floor. Caves & Cliffs worlds and OTG, RTG and Biomes O' Plenty worlds from y -64. New chunks only; the Nether keeps its own bedrock.
*   Bedrock Ores: its veins generate in the bedrock at the world's bottom, y -64 to -60 (y -64 with flat bedrock), in Caves & Cliffs worlds and OTG, RTG and Biomes O' Plenty worlds from y -64. There were none: it looked for bedrock at y 0 to 5. New chunks only.
*   Other mods' ores (Ice and Fire, Biomes O' Plenty, NuclearCraft and others) reach the deepslate in OTG and RTG worlds from y -64 too, as they already did in Caves & Cliffs worlds: an ore a mod places between y 0 and 63 goes to its 1.18 height, in its deepslate form below the stone. New chunks only.
*   Raw umbrium for Defiled Lands' umbrium ore.
*   Fixed: below y 0, bone meal on moss only spread it over blocks at the moss's own height or higher, not down onto a lower cave floor. Glow lichen did not spread at all below y 0, and dripleaves could not grow up to the top of a world from y -64.
*   Fixed: the server crashed when a world from y 0 to 255 was upgraded to y -64 to 319 in a pack with block ids over 4095 (Roughly Enough IDs or Just Enough IDs).

# 1.5.1

*   Less memory when a world that did not stop cleanly is opened again: the 1.18 terrain journal is replayed record by record instead of read in whole first (a 2-hour flight left 128 MB).
*   Fixed: in RLCraft 2.9 and packs built on it, dropped items could not be picked up in worlds from y -64. RLTweaker 0.5's entity search (and AIReducer's, which mobs look for targets with) now counts from the world's bottom, as 0.7's already did.
*   Fixed: in Dregora packs the game could crash when a mob, item or player was above y 192. An earlier fix was skipped there.
*   Fixed: some mods' raw ores all looked like raw iron until resources were reloaded (Extended Items and Ores' tin, tungsten and others).
*   Fixed: some mods' ores floated in oceans and rivers in 1.18 terrain (The Titans Port). Ores a mod writes straight into the chunk now move down to their 1.18 height like any other.
*   Fixed: patches of lush caves on the surface, under trees and in or under structures. New chunks only; patches already there stay.
*   Needs Backport Core 1.9.1 or later. The sounds are Mojang's files, so they are no longer in this jar: a chat message offers to download them from Mojang's servers.

# 1.5.0

*   **The ground matches 26.3 block for block** in 1.18 terrain. About one column in 70,000 was a block too high or too low, enough to change a village built on it. New worlds only: existing worlds keep their terrain, also in new chunks.
*   **Map mods** show the whole height, y -64 to 319: Xaero's Minimap (23.4.0 to 26.6.0) and World Map (1.30.0 to 1.47.0), JourneyMap (5.5.2 to 6.0.12), VoxelMap (1.9.27 to 1.17.1) and MapWriter (2.8.17 and 2.8.18). Cave maps below y 0 were black or missing. Places you mapped before are corrected when you visit them again.
*   **Data packs' dimensions** can reach from y -64 to 319.
*   **Data packs' structures** are built before the trees, plants and snow of their chunk, as in current Java. No trees or leaves inside houses, and snow lies on their roofs. New chunks only.
*   Works with Pulsar Lighting Engine (0.7.6 and later) from y -64 to 319. Fixed a crash when a mob checked the light below y 0, such as Alex's Mobs' cockroach ("Index -2 out of bounds for length 24").
*   Works with the shader mods Actinium (beta 0.1.x) and AUSM (1.0.9) from y -64 to 319.
*   **Botania**: mystical flowers and glimmering mushrooms generate in the vanilla biomes of Caves & Cliffs worlds. There were none, so Botania could not be started there. New chunks only.
*   Botania below y 0: flowers stay bound to their spreader or pool, glimmering mushrooms stay put, and the Eye of the Flügel, Luminizers and the Lens of the Bore work. The Orechid turns deepslate into deepslate ores.
*   Raw ores keep their ore dictionary names with Botania installed. An existing config keeps `botania` in `deepslate.rawOreOreNames` until you remove it.
*   **Recurrent Complex**: structures that sit on bedrock, such as RLCraft's underground towns and dungeons, generate at the world's bottom, y -64, instead of just above y 0. New chunks only.
*   **Fixed a server crash** (StackOverflowError) in worlds with 1.18's caves under 1.12's terrain: a large lava lake under water turned to obsidian in one endless chain.
*   The Customize World screen lists the data packs that add biomes, and turns them on or off. A pack with its own Overworld is used instead of mods' biomes.
*   Glow item frames can be invisible or fixed, as in current Java.
*   Resource packs that replace only `spyglass.json` change the spyglass in your hand again.
*   Fixed: azalea leaves and flowering azalea leaves could not be waterlogged.
*   Fixed: waterlogged blocks in underground lakes, such as an ancient city's stairs, turned into plain water when the lake started to flow (worlds without Fluidlogged API). New chunks only.
*   1.17 and 1.18's sounds: thunder is heard up to 256 blocks away (or your view distance, if shorter) instead of everywhere. Bone meal and dyeing a sheep make a sound. Dropped items and experience follow the Ambient slider, and a cured zombie villager the Hostile one. Setting: Core's Newer Sounds (on).
*   Needs Backport Core 1.9.0 or later.

# 1.4.5

*   **1.18 terrain in step with 26.3**: in Caves & Cliffs worlds, this mod's terrain now places fallen trees, leaf litter, bushes, firefly bushes, wildflowers and cactus flowers (with Tricky Trials Backport) and Game Drops Backport's dappled forest (poplars, shelf mushrooms, red shrubs) where and as often as 26.3 does. Tricky Trials and Game Drops no longer add them a second time. New chunks only.
*   With Game Drops Backport installed, Caves & Cliffs worlds follow 26.3's placement rules: tuff in ore veins by height, large dripstone, lakes, seagrass and lily pads as in 26.x. New chunks only.
*   Fixed bare forests and bare strips along the borders of Biomes O' Plenty's biomes (and other mods' biomes) in Caves & Cliffs worlds, and trees of both kinds growing together on the other side. New chunks only.
*   The borders of Biomes O' Plenty's biomes in Caves & Cliffs worlds wind like the 1.18 biomes' instead of following a 4-block staircase. In an existing world, new chunks can show a 1-2 block seam where they meet old ones.
*   With Roughly Enough IDs, biomes with ids above 255 (Update Aquatic's oceans, modded biomes) no longer save as other biomes in Caves & Cliffs worlds (fire dragon roosts on oceans, wetlands as open water). New chunks only.
*   Dynamic Trees: 1.18 trees no longer grow beside dynamic ones where a pack keeps vanilla trees (cancelvanilla false).
*   Fixed a server crash (ConcurrentModificationException in PlayerAdvancements) when a world loaded or after `/reload` in large packs. Adding axolotls and goats to Two by Two and glow berries to A Balanced Diet no longer reloads every player's advancements.
*   Other mods' deepslate ores show a higher-resolution resource pack's deepslate (32x and up) at its own resolution behind the ore. Before, the pack's deepslate was shrunk to the ore texture's 16x. The ore's specks are enlarged by whole pixels, without blur. This also covers packs made for 1.13 to 26.x, which Backport Core 1.8.0 reads.
*   **YUNG's mods**: in Caves & Cliffs worlds, Better Caves carves from y 0 up (1.18's caves stay below y 0) and Better Mineshafts builds the mineshafts. YUNG's Law's rules reach below y 0, and its Ore Deletion Mode removes the deepslate forms of the ores in its whitelist.
*   Lycanites Mobs and Bloodmoon spawn below y 0 in Caves & Cliffs worlds.
*   RLTweaker: its faster block collision and its item and player searches work below y 0 (no walking through blocks, sneak pickup works).
*   Fixed: mobs placed by world generation were checked for room at the wrong spot (near 0, 0), which could load chunks there.
*   Faster world generation: fewer block writes, cached biome answers for other mods' structure checks, and nearest-structure searches (Roguelike Dungeons asks in every chunk) reuse their checks.
*   Better Caves carves before the 1.18 features, so no plants float over its caves.
*   Geodes and dripstone caves no longer cause cascading world generation. Trial chambers clear the terrain around them as in 1.21.
*   In RLCraft Dregora: the OTG Underneath teleport works from the world's real floor and top, a metal's existing deepslate ore (such as Dregora's deepslate lead ore) is placed in place of this mod's, and the towers and cities level the 1.18 terrain to their ground.
*   With Lost Infinity installed, the 1.18 terrain puts Update Aquatic Backport's kelp in oceans, not Lost Infinity's.
*   Works with Backport Core's light engine (Alfheim and Phosphor switched off by it no longer count as installed).
*   Farmer's Future Delight's effects and potions map to the family's `minecraft:` ids.
*   CraftTweaker: `mods.backport.CopperWax` and `mods.backport.RawOreMachines` change copper waxing and the raw ore machine recipes.
*   Fixed: bone meal on a lone top half of a small dripleaf turned the block under it into a big dripleaf. Bone meal now needs a whole small dripleaf, as in 26.4.
*   Fixed: with Phosphor, a Caves & Cliffs world could crash in the world tick (`Chunk.recheckGapsGetLowestHeight`) near the edge of the chunks a client had loaded.
*   The mod list shows the mod's icon.
*   Needs Backport Core 1.8.0 or later.

# 1.4.0

*   **Deepslate ores on their own switch** (`deepslate.ores`, on by default): with `deepslate.enabled` off they still generate, in another mod's deepslate, so a pack can take deepslate from another mod and keep these ores and other mods' deepslate ores. Off, stone ores stay stone ores in deepslate.
*   Fixed: with this mod's deepslate off, Caves & Cliffs worlds left empty ore-shaped holes in the deepslate below y 0 (another mod's deepslate, or none). Deepslate ores, infested deepslate and the veins' raw ore blocks had no block to become and turned to air. They now follow the deepslate that is there: this mod's ores, or stone ores, or stone where no deepslate is installed. Dripstone, moss and rooted dirt of streams switched off become stone and dirt instead of holes too. New chunks only.
*   Fixed: a Caves & Cliffs world with lush caves switched off crashed as it was created (`BlockGlowLichen`, in 1.2.1 too). Every block stream can now be off in a Caves & Cliffs world: what its blocks were turns to the nearest 1.12 block (an amethyst geode's inside to stone, azalea leaves to oak leaves) or to nothing for a plant (lichen, vines, dripleaf, spore blossoms, buds), and a waterlogged one to the water it stood in.
*   Fixed: deepslate placed with `/fill` or `/setblock` without a data value, or by other mods, lay on its side. It now stands upright, as vanilla's. Generated deepslate and deepslate placed by hand were already right.
*   Fixed Biomes O' Plenty's snowy coniferous forest, snowy forest, tundra and other snow-covered BoP biomes generating with few or no trees in Caves & Cliffs worlds. New chunks only.
*   Fixed square gaps in the snow of modded biomes. New chunks only.
*   Fixed forests generating without trees in Caves & Cliffs worlds made with Tricky Trials.
*   Fixed stone lines along chunk borders through cave pools and lava lakes. New chunks only.
*   Fixed: kelp floating in the ocean in Caves & Cliffs worlds with a kelp mod that has one block for the whole stalk (Oceanic Expanse) and no Update Aquatic Backport. Only the tips generated; the stalks under them now do too.
*   Farmer's Future Delight's enchantments and the trident's follow the family's new `minecraft:` enchantment ids.
*   Music now uses Mojang's current vanilla audio files, about half the size, same tracks.
*   Sound effects and title panoramas shared with other backports now come from Backport Core, so the jar is smaller. Nothing sounds or looks different.
*   Needs Backport Core 1.7.0 or later.

# 1.3.0

*   **1.18 caves in 1.12 worlds**: new Default worlds, and other world types that use vanilla's cave generator, get 1.18's cheese, spaghetti and noodle caves, cave entrances, tunnels, canyons and aquifers under their 1.12 surface. Oceans, rivers and lakes never drain into them. Each part has a switch in the Caves category. Existing worlds keep 1.12 caves unless Override Existing Worlds is on. Biome and structure positions still match Chunkbase's 1.12 map.
*   **Biomes O' Plenty worlds run from y -64 to 319**: BoP's terrain stays from y 0 up, with 1.18's deepslate, caves, ores, and lush and dripstone caves below, plus the deep dark with Wild Update Backport.
*   **Old worlds upgrade to y -64 to 319 as they open**, with level.dat backed up first. Explored chunks keep everything from y 0 up and get 1.18's underground as they load. Set `height.upgradeOldWorlds=false` to keep old worlds as they are.
*   **A warning before a world changes**: the world list shows what will change, with Back and Continue. Continue zips the whole world into `backups` first. Servers log the warning and make the same zip.
*   **Customize for Caves & Cliffs worlds**: pick Normal, Large Biomes or Amplified, matching 1.18.2's presets for the seed. With Biomes O' Plenty or another biome mod, set their share of the world, their region size and which mods take part. Servers read it from `generator-settings` in server.properties.
*   **Biome weights work in Caves & Cliffs worlds**: Backport Core's biome weights (mangrove swamps, warm oceans, cherry groves, the deep dark, lush and dripstone caves and the rest) now scale those biomes in 1.18-terrain worlds too. A weight grows or shrinks the biome's patches where the seed puts them, so a higher weight makes them larger rather than much closer. At 1 nothing changes.
*   **`/locate biome` finds every 1.18 biome** in Caves & Cliffs worlds. Before, it found only lush and dripstone caves.
*   **1.18 terrain in Default worlds**: a new switch, off by default, makes new Default worlds Caves & Cliffs worlds.
*   **Cave frequency and heights**: settings in the Caves category for how often each kind of cave generates and at which heights. The defaults are vanilla's. New chunks only.
*   **The 1.18 height in other dimensions and world types**: `height.dimensions` gives listed dimensions y -64 to 319, with empty room below and above their terrain. `height.otherWorldTypes` takes any world type by name.
*   **Goats moved to Backport Core.** Goats in your worlds load unchanged. With Wild Update Backport, goats lose a horn ramming only with Wild Update 1.3.0 or newer.
*   **Biome weights moved to Backport Core**: lush and dripstone caves are set in the Biome Weights section at the bottom of Backport Core's Family page, or `biomes.weights` in `config/backportcore.cfg`. Your old `biomes.weights` values are copied over on first start.
*   Create New World says when an override will change the selected world type.
*   Other mods' ores glow with Complementary shaders' Glowing Ores.
*   Deepslate forms of other mods' ores use deepslate's darker greys, so their specks no longer stand out.
*   Fixed: an axolotl looking around was drawn off its hitbox, so hits could miss.
*   Fixed: in Default, Biomes O' Plenty and other worlds with 1.18 caves, caves and canyons cut open lakes, rivers and the sea, so water poured down into them. Caves now stop short of surface water, as in 1.12.
*   Less lag in Caves & Cliffs worlds: new chunks no longer check the disk for missing region files.
*   The jar is now named `Backport-CavesAndCliffs-1.3.0.jar`. If you install by hand, delete the old `CavesAndCliffsBackport-*.jar` first, or Forge stops with a duplicate mod error.
*   For mod authors: the coremod helpers, cave biome weights, composter hand-over, baby models and axolotl animations use Backport Core's shared code.

Needs Backport Core 1.6.0 or newer.

# 1.2.1

*   **Large ore veins for other mods' metals** in Caves & Cliffs worlds, made as 1.18 makes the copper and iron veins: long ribbons of the ore (its deepslate form in deepslate) with raw ore blocks, in granite from y 0 to 50 (tin, aluminum, zinc, nickel) or in tuff from y -60 to -8 (lead, silver, osmium, uranium, thorium, yellorium). They take about as much rock as vanilla's veins and leave vanilla's where they are. In RTG, OTG and upgraded worlds only the deep ones, below y 0. Settings: `moddedOreVeins`, `moddedOreVeinMetals` (which metals, which band, which mod's ore), `moddedOreVeinFrequency`. New chunks only.
*   **Worlds from Farmer's Future Delight**: open a Farmer's Future Delight world with this mod (and the other backports) instead, and it is converted once as it loads. Its 1.18 world becomes a Caves & Cliffs world with everything kept from y -64 to 319, and its blocks, items, mobs, biomes, enchantments and potions become the backports'. Chests and barrels keep their items. Waterlogged blocks stay, dry. level.dat and every region and player file are backed up first (in the world's ffd-backup folder). A file that cannot be converted is left as it was, named in the log, converted chunk by chunk as it loads, and tried again at every start until it converts. Blocks no installed backport has are removed, and the log lists them.
*   Fixed: in a world that still lists a removed mod's blocks, new Caves & Cliffs chunks could place that mod's missing kelp and seagrass (invisible) instead of Update Aquatic Backport's.
*   **Fixed a startup crash in big packs** ("Invalid id 4096 - maximum id range exceeded"): deepslate forms of other mods' ores and raw ore blocks are no longer added once the 4096 block ids are nearly used up. The log says which were left out; JustEnoughIDs or RoughlyEnoughIDs raise the limit.
*   Fixed: with Apotheosis, the spawners in Caves & Cliffs worlds' dungeons failed to save and lost their mob ("TileEntityMobSpawner is missing a mapping"), and could crash the game when sent to a player.
*   **Mowzie's Mobs bosses in Caves & Cliffs worlds**: the Frostmaw and Barakoa villages (with Barako) were mostly missing or buried in rock. Mowzie's search for the ground stopped at 1.18's trees and snow, and started inside mountains taller than y 100. They now generate on the surface, including on 1.18's higher ground: Mowzie's default ceiling of y 100 is lifted to the top of the world in Caves & Cliffs worlds (a ceiling you changed in Mowzie's config is kept). Every spot that passes Mowzie's own 80% chance now gets its boss. Seed 1234, 300 x 300 chunks: 11 Frostmaws and 15 Barakoa villages, against 12 and 4 in a 1.12 world; the counts differ because 1.18's biome layout puts different spots in snowy biomes and savannas.
*   Farmer's Future Delight worlds: stripped logs, wood trapdoors, buttons and pressure plates, blue ice and sea pickles become Backport Core 1.5.1's when it has them.
*   **Cave biome frequency**: `biomes.weights` sets how often lush caves and dripstone caves generate in Default and other 1.12 worlds: 1 is as before, 2 doubles them, 0.5 halves them, 0 turns them off. Caves & Cliffs worlds keep 1.18's. New chunks only.

Needs Backport Core 1.5.0 or newer.

# 1.2.0

*   **Raw ores for other mods' ores**, as 1.17 gave iron, gold and copper: other mods' metal ores drop raw tin, raw lead, raw uranium and so on, with Fortune, and have raw ore blocks; Silk Touch still gives the ore. A raw ore smelts into one ingot. Thermal Expansion, Mekanism, Immersive Engineering, NuclearCraft, Tech Reborn and Ender IO machines take raw ores at two thirds of the ore's output, as current Mekanism (3 raw ores make 4 dust; `rawOreMachineYield`), and raw ores are listed under their ore's ore names so other machines take them too (`rawOreOreNames`; off with Mekanism installed). This also gives raw iron, gold and copper machine recipes, which they lacked. Settings: `moddedRawOres`, `moddedRawOreDrops`, `moddedRawOresExtra`.
*   **Dynamic Trees in 1.18 worlds**: with Dynamic Trees - Backport, cherry groves, mangrove swamps and pale gardens grow its dynamic trees in Caves & Cliffs worlds too. They had the static trees there.
*   **Creaking hearts**: with Tricky Trials Backport 1.1.0, the pale garden's heart trees are Dynamic Trees - Backport's creaking pale oaks too.
*   With Dynamic Trees - Backport, the azalea trees over lush caves are its dynamic azaleas in Caves & Cliffs worlds too; where it has no room, none grows. Azalea trees over lush caves also grow on mud, pale moss and powder snow in 1.12 worlds.
*   **Lighter servers**: faster biome and structure lookups in Caves & Cliffs worlds, and glow squid are only built when the spot passes their spawn rules (through Backport Core 1.5.0).
*   **Lightning rods oxidize**, as in 1.21.9: exposed, weathered and oxidized lightning rods, and waxed ones of each. Honeycomb waxes them (in hand or in the crafting grid) and an axe scrapes them, as other copper. They work the same at every stage. Lightning cleans an unwaxed rod it strikes back to new and scrapes a stage off some of the copper around it.
*   **Copper in the stonecutter** (Village & Pillage's): a block of copper cuts into 4 cut copper, 4 cut copper stairs or 8 cut copper slabs, and cut copper into 1 stairs or 2 slabs, at every oxidation stage and waxed, as in 1.17.
*   **Glow berries in mineshaft chests and moss in shipwreck supply chests**, as in 1.17 (shipwrecks come with Update Aquatic Backport).
*   **Dispensers with flint and steel light candles and candle cakes**, as in 1.17.
*   **The `playersSleepingPercentage` game rule**, as in 1.17: the share of players who must sleep to skip the night (100 by default; above 100 nights are never skipped). In multiplayer the action bar shows how many players are sleeping. Backport Core 1.5.0 adds it to every world with this mod.
*   **Vanilla advancements of 1.17 and 1.18**: *Two by Two* needs an axolotl and a goat bred, *A Balanced Diet* needs glow berries, and the new *Sound of Music* (a disc in a jukebox in a meadow, in Caves & Cliffs worlds) and *Star Trader* (a trade at y 319 or higher).
*   **Dispensers wax copper with honeycomb**, and waxing, taking wax off and scraping show 1.17's particles.
*   **A Channeling trident striking a lightning rod in a thunderstorm calls lightning onto it** (tridents come with Update Aquatic Backport).
*   **The wandering trader sells small dripleaves, rooted dirt and moss blocks**, as in 1.18.
*   **Lush caves details**: endermen carry moss blocks; azaleas count as saplings for other mods' recipes; with Buzzy Bees Backport, flowering azaleas are bee flowers and bees give cave vines glow berries; small dripleaves sit at a random offset; generated cave vines start near their full length and grow little more, as 1.18's.
*   **Powder snow**: parrots leave your shoulders in it, and fire charges and fireballs fly through it and melt it.
*   **Zombies no longer pick up glow ink sacs**, as in 1.17.1.
*   **Squid spawn from y 50 to sea level**, as in 1.18.
*   The spyglass hides the pumpkin blur and the powder snow frost while zoomed, as in 1.17.
*   **Freezing and pointed dripstone are Backport Core's now** (Core 1.5.0's freeze ticks and speleothems, shared with Game Drops Backport's freezing and icicles). Powder snow, stray conversion, drips into cauldrons and dripstone growth work as before, and saved pointed dripstone loads unchanged, even stalactites saved mid-fall. The rules follow the newest backport installed: 1.17's with Caves & Cliffs alone, 26.4's (undead never freeze, stalagmites hurt a little more) with Game Drops Backport 26.4. The lists of mobs and armor for freezing moved to Backport Core's Freezing settings; set lists need entering again there.
*   Game Drops' frostbites walk on powder snow, as in 26.4.
*   **26.4's ice caves in new Caves & Cliffs worlds** with Game Drops Backport 1.1.0: under the coldest oceans, where 26.4 puts them, with their packed ice and calcite bands. `/locate biome minecraft:ice_caves` finds them where 26.4 does.
*   New worlds with Game Drops Backport 1.1.0 get 26.4's other biome changes too: where dripstone caves or sulfur caves met lush caves, it is lush caves, and biome borders fall where 26.4's do. Existing worlds keep the biomes they were made with.
*   **`/locate biome` finds cave biomes** in Caves & Cliffs worlds: lush caves, dripstone caves, the deep dark, sulfur caves and ice caves.
*   **Biomes O' Plenty generates as it does in 1.18**: its biomes come in TerraBlender's regions (vanilla 10, Biomes O' Plenty 13, its rare biomes 2) and fill the slots of 1.18's climate that Biomes O' Plenty 1.18.2 gives them, so they follow 1.18's climate like vanilla's own biomes. 1.12 biomes 1.18 dropped stand in for the 1.18 ones 1.12 never had. Defiled Lands, Traverse and other mods share one more region. The weights and region size are in the `height` settings. New chunks only.
*   **`moddedOresInclude`** (deepslate settings): add any mod's ore by name, for ores their mods give no ore dictionary name (Super Ores, Scaling Health's heart crystal ore, Simple Pink Diamond, Synctum). They get deepslate forms and, in Caves & Cliffs worlds, 1.18's ore heights. `modid:name`, `modid:name:meta` or `modid:*`. Nether and End ores stay out.
*   Fixed: ores whose names end like "crystalore" or "synctumore" were never treated as ores.
*   Fixed: Bedrock Ores placed its ores in the deepslate of Caves & Cliffs worlds.
*   Fixed: a 1.18 terrain world could not be deleted from the world list until the game was restarted: its held terrain files stayed open after leaving it.

Needs Backport Core 1.5.0 or newer.

# 1.1.7

*   **Less lag**: axolotl spawning no longer builds an axolotl for every water block it tries; it checks the spot first. It took a fifth of every server tick.
*   **Fixed: mobs below y 0 moved wrong.** Skeletons and other strafing mobs walked straight at you instead of strafing, mobs found no ground to path to, bats turned in place and got stuck in blocks, and endermen could not teleport there. Vanilla stops these checks at y 0 or 1; in a Caves & Cliffs world they go to the world's bottom.
*   **Candles stand on furniture tables**: MrCrayfish's Furniture Mod and other furniture mods' tables, desks and counters hold candles, as any block with a full top does. A candle goes by the shape of the block's top, as current Java does.
*   **Fixed: with Galacticraft Legacy, extended height was off** and every world kept y 0-255, so nothing generated below y 0. Galacticraft's coremod changes the code where other mods' world generators run, and Caves & Cliffs took that for a conflict. Both changes now apply.

# 1.1.6

*   **Fixed: a crash loading saved chunks near a stronghold** ("Exception ticking world", in `StrongholdBurial`), in any world type, since 1.1.3.
*   **Azalea trees grow as 1.17's do**: their bending trunk, its height and the leaf spread match vanilla's, so grown azaleas are no longer too small.
*   With Dynamic Trees - Backport, lush caves' azalea trees and azalea bushes grown with bone meal are dynamic azalea trees.
*   **RTG and OTG worlds run from y -64 to 319.** New Realistic Terrain Generation and Open Terrain Generator worlds keep their own terrain, biomes and structures from y 0 up. Below y 0 every chunk gets 1.18's deepslate, caves, aquifers, ores, lush caves, dripstone caves and, with Wild Update Backport, the deep dark, as 1.18 gave old worlds. The config's `otherWorldTypes` lists the world types. Existing worlds keep y 0-255.
*   **`/cavesandcliffs upgradeworld` upgrades RTG and OTG worlds too.** They stay RTG and OTG worlds: old and new chunks keep their own terrain from y 0 up and get 1.18's below.
*   Upgraded worlds keep the deep dark below y 0 (Wild Update Backport), as 1.19 does.
*   **Fixed: with Dynamic Trees, 1.18 trees and dynamic trees generated side by side** in the 1.18 terrain where two biomes meet. Each tree now asks about the biome it stands in: Dynamic Trees' trees where it grows them, 1.18's elsewhere.
*   **Fixed: with Valkyrie, nothing below y 0 was drawn** without Celeritas or Nothirium, and the game could crash when flying above y 320. Valkyrie replaces the code that places the game's render chunks, and its copy only knew y 0-255. Valkyrie 0.3-Dev-5 now draws y -64 to 319; with another Valkyrie version the y -64 to 319 height turns itself off and the log says why.
*   **Fixed: with PaperFixes, nothing below y 0 or above y 255 was drawn, and mobs could not walk up blocks there.** Its pathingChunkCache and pathNodeCache options replace code that reads blocks for chunk drawing and pathfinding, and their copies only knew y 0-255. PaperFixes 2.0.1 now works from y -64 to 319 with both options on; with another PaperFixes version the y -64 to 319 height turns itself off and the log says why (turning both options off in config/paperfixes.cfg also works).
*   **Fixed: with Roughly Enough IDs or Just Enough IDs, the world below y 0 (and above 255) went missing** once chunks were saved and loaded again. Those sections are now saved in their format. Chunks saved this way by 1.1.5 or older can't be read back: their part below 0 stays empty, and its data is kept in the world's `cavesandcliffsbackport_lost_sections` folder. Biomes in Caves & Cliffs worlds are also right with them now (their 1.18 vegetation was missing), and `/cavesandcliffs upgradeworld` reads their old chunks correctly.

Needs Backport Core 1.4.9 or newer.

# 1.1.5

*   **Upgrade an existing world to y -64 to 319**, as 1.18 upgraded old worlds: `/cavesandcliffs upgradeworld` (operators; it asks you to confirm and backs up level.dat), then restart. Explored chunks keep everything from y 0 up. Each one gets deepslate, caves, ores and aquifers below y 0 when it first loads, and its bedrock floor moves to y -64. New chunks get the 1.18 terrain and blend into the old ones at the border. No new structure starts in or reaches into an old chunk. Default worlds only; it can't be undone, so back up the world first.
*   **1.17's and 1.18's look and feel is Backport Core's now**: Hide Lightning Flashes, the Autosave Indicator, the clouds at 192, 1.18.1's fog, 1.18.2's F3 Block and Chunk rows, the brightness default of 50, the splashes, the title and startup logos, the button, check box and Accessibility textures, the multiplayer warning and vanilla's 1.18 wording. They work as before, and a later backport installed without this one has them too. Saved option values carry over, and the brightness default is not applied a second time. The panoramas and the music stay in this mod.
*   **Shader packs know our blocks** (OptiFine): deepslate ores, deepslate, tuff and the rest get the ids a pack gives their vanilla names, so Complementary's glowing ores and block effects work on them. Deepslate forms of other mods' ores get their original ore's id.
*   **Deepslate forms of other mods' ores look cleaner**, most of all ores with grey specks (Thermal's silver and platinum, Immersive Engineering's nickel and silver). A mod's ore textures are compared with each other to find which pixels are ore and which are stone.

Needs Backport Core 1.4.7 or newer.

# 1.1.4

*   **Fixed: Scape and Run: Parasites 1.10 mobs still did not spawn below y 0** in Caves & Cliffs worlds. SRP 1.10 spawns through a new spawner that 1.1.3 did not cover; both SRP 1.9 and 1.10 are covered now.

# 1.1.3

*   **With Game Drops Backport, new worlds get its biomes where 26.3 places them**: the dappled forest beside cool plains and taigas, and sulfur caves deep under low inland ground. The rest of the biome map is unchanged. Worlds made before keep their biomes.
*   **With Game Drops Backport, baby goats and axolotls get 26.1's models**, textures and animations. They follow Game Drops' Baby Models setting.
*   **fingerspit's music** with Game Drops Backport: Ebb, Home, Memories, Nightly and Shores play in lush and dripstone caves and the mountain biomes, as in 26.2.
*   **Scape and Run: Parasites mobs spawn below y 0** in Caves & Cliffs worlds, in the deepslate layer, as they do elsewhere underground. SRP's own spawner drew spawn heights from 0 up.

# 1.1.2

*   **The spyglass comes up to the eye in third person**, as in 1.17: the arm holding it rises and follows the head, armor and sleeves with it, and the spyglass is drawn at the eye. The Zoom with Spyglass key does the same when the spyglass is in hand.

# 1.1.1

*   **The spyglass is held as its 3D model** in first and third person, as in 1.17; the flat icon stays in inventories, on the ground and in item frames.
*   **Fixed: with VintageFix, everything below y 0 was drawn bright.** VintageFix replaces the method the game reads block light with while drawing chunks, and its copy only knew y 0-255.
*   **Caves & Cliffs worlds use much less memory.** The terrain generated past the loaded chunks, waiting to be decorated, is kept packed as 1.18 keeps chunks: about a tenth of the memory it took (225 MB at render distance 52). Terrain is unchanged and generation is as fast.
*   **Fixed: after zooming in with the spyglass, only what was in view while zoomed was drawn** until you moved or turned.
*   **Fixed a thin gap along the edges of the held spyglass.**

Bonus features, not in vanilla:

*   **Zoom with Spyglass key** (Z by default): hold it to look through a spyglass anywhere in your inventory, without holding it, with the spyglass's view, sounds and slowdown. Setting `amethyst.zoomKey` turns it off.

# 1.1.0

Behavior changes from 1.17 and 1.18 to things 1.12.2 already has, other mods' ores in 1.18's layers, and fixes. Each behavior change can be turned off in the Other Changes settings.

*   **Monsters spawn only in complete darkness** (block light 0), as in 1.18, spawners included. Sky light still counts as before.
*   **Each player has their own mob cap** in multiplayer, as in 1.18: one player's farm or a crowded base no longer stops mobs spawning around everyone else.
*   **Mineshafts as 1.17 builds them**: bridges over caves stand on log supports or hang from fences and chains, nothing floats, and cobwebs are only where they touch two solid blocks.
*   **Experience orbs merge** in large numbers, as in 1.17, and stop following players who have died.
*   **Rabbits and wolves spawn on snow**, as in 1.18.
*   **Smaller 1.17 and 1.18 changes**:
    *   Strongholds under the ocean are buried in the seabed in Default worlds, as Caves & Cliffs worlds already did.
    *   Minecarts in water go half as fast, sink slowly and slow down.
    *   A shulker box item destroyed by lava, fire, cactus or an explosion drops its contents.
    *   Flowers, saplings, grass, ferns, dead bushes and sugar cane can be planted on mycelium, and pumpkins and melons grow onto it.
    *   Anvil names can be 50 characters long instead of 35.
    *   Absorption hearts show withered under Wither and stay golden under Poison instead of going blank.
    *   Sleeping through the night clears the weather only when it is raining or snowing.
    *   Horses, donkeys and mules follow players holding a golden carrot or golden apple, and llamas players holding a hay bale.
    *   Enchanting tables give off light level 7.
    *   Brushing past a wall at a shallow angle no longer stops sprinting.
*   **Snow covers structures in Caves & Cliffs worlds**: villages, igloos and other structures in snowy places get their snow layer, as in 1.18, using 1.18's temperatures for the family backports' structures too.
*   **1.20's desert wells in Caves & Cliffs worlds** with Trails & Tales Backport: a basin a block deeper, with two suspicious sand to brush.
*   **Works with StellarCore** with any settings: its `WorldBlockPosJudgement` option no longer keeps Caves & Cliffs worlds at y 0-255.
*   **Other mods' ores move down in Caves & Cliffs worlds**, as 1.18 moved vanilla's: an ore another mod generates at y 0 to 63 is placed at twice that minus 64 (y 10 at -44, y 40 at 16), in stone, deepslate or tuff (as its deepslate form in deepslate and tuff), and those veins are doubled so each block of rock keeps the mod's own amount of ore. Ores above y 63, Nether and End ores and everything else a mod generates stay where they were. Setting `height.moddedOreHeights` turns it off.
*   **Glow lichen in Default worlds is as common as in 1.18**: it was about four times as dense on cave walls, and grew on floors and dirt. It now generates as 1.18.2's feature does, on ceilings and walls of stone, deepslate, tuff, calcite and dripstone. The `lush.lichenTries` setting is gone.
*   **Deepslate forms of other mods' ores**, as 1.18 gave vanilla's: every other mod's stone ore gets a deepslate ore with the same drops, experience, Fortune, ore dictionary names and smelting, 1.5 times as hard, with its texture drawn on deepslate at load (a resource pack can replace it by name). Nether and End ores get none. They replace the stone ores in the deepslate layer of Default worlds. The list is written to `config/cavesandcliffsbackport-modded-ores.txt`; `deepslate.moddedOresExclude` leaves ores out and `deepslate.moddedOres` turns it off.
*   **Works with BuildCraft's quarry** (8.0.0 and 7.99.24.8) in Caves & Cliffs worlds: it digs down to y -64 instead of stopping at y 0. A quarry placed before this update digs on down once its world is loaded again. BuildCraft's water springs generate there again, as they do in Default worlds.
*   **KAGIC's injectors work below y 5** in Caves & Cliffs worlds: gem seeds go down to y -59, and the depth bonus no longer breaks at or below y 0. Meteor rubies fall from the top of the world.
*   **Follows Backport Core's Newer Look and Feel switch**: with it off, the autosave indicator and Hide Lightning Flashes are off too, as in 1.12.2. Each keeps its own choice for when it is back on.
*   **Real item icons on the settings screen** for the features that showed vanilla stand-ins. Goats show Wild Update Backport's goat horn when it is installed.
*   **Fixed moss carpet and powder snow breaking into missing-texture particles.**

Needs Backport Core 1.4.0 or newer.

# 1.0.0

First full release. Since the beta:

*   **New worlds are Caves & Cliffs worlds**: Create World starts on the Caves & Cliffs world type, as 1.18's terrain is vanilla's default, and a new server uses it unless server.properties names another `level-type`. Default is still under World Type for 1.12's terrain, and existing worlds keep theirs. Setting `height.defaultWorldType` turns this off.
*   **New worlds spawn where 1.18.2 puts the spawn** for the seed, so a seed's start matches Chunkbase. Worlds made with the beta keep their spawn.
*   **Fixed a server crash with EagleMixins and NuclearCraft** when an entity was above y 192 in a Caves & Cliffs world.
*   **Fixed features cut off at the edge of the explored area after a crash.** If the server crashed or was killed, trees, ores and other features crossing into ungenerated chunks could be missing there. They are now kept through a crash.
*   **Works with Phosphor** (0.2.6 and 0.2.7) **and Hesperus** (0.2.9.1 to 0.2.9.3): the Caves & Cliffs world type no longer turns itself off with them, and their lighting covers y -64 to 319.
*   **Works with Cubic Chunks**: with it installed, the Caves & Cliffs world type is a cubic world with the same 1.18 terrain, block for block, from y -64 to 319.
*   **Pale gardens** in new Caves & Cliffs worlds with Tricky Trials Backport, where 1.21.5 and later put them, so seeds match Chunkbase for 1.21.5+. A setting places them as 1.21.4 does instead.
*   **The newer versions' changes to 1.18's features**: with Wild Update or Trails & Tales installed, trees, vines, disks and the rest decorate as 1.19 and 1.20 do. Mangrove leaves that grow into water hold it.
*   **Cave and mountain music follows 1.18's biomes**: lush caves, dripstone caves and the mountain biomes play their music where the terrain really has them.
*   **Water opened by 1.12's structures flows**: an aquifer a mineshaft or another mod's structure cuts into now spills, as in 1.18.
*   **Fixed goats now and then failing a long jump** they should make.
*   **Other mods' biomes in Caves & Cliffs worlds**: Biomes O' Plenty, Defiled Lands, Traverse and any mod's biomes in Forge's BiomeManager take the place of the closest 1.18 biome in some regions, with their own top blocks, trees, plants and mobs, as TerraBlender places them in 1.18. Without such a mod the terrain is exactly 1.18's. Settings in the `height` category tune or turn it off. Fixed Biomes O' Plenty's grove and meadow standing in for 1.18's grove and meadow.

Needs Backport Core 1.3.0 or newer. Bamboo jungles grow bamboo with Village & Pillage Backport, and warm oceans grow coral reefs with Update Aquatic Backport (without it, terracotta stands in).

# 0.1.0 (beta)

First beta. Everything from 1.17 and 1.18 is in: the Caves & Cliffs world type with 1.18 terrain from y -64 to 319, deepslate, copper, amethyst, dripstone, lush caves, powder snow, candles, glow squid, axolotls, goats, 1.18's music, and its title screen. Seeds match 1.18.2. 1.18 terrain works with OptiFine (shaders included) and Alfheim 1.6.

Superflat worlds keep exactly their preset's layers (no deepslate), and get copper ore, geodes and glow lichen only when the preset has decoration, as in 1.18.

Needs Backport Core 1.3.0 or newer.

Known limits in this beta:

*   The Caves & Cliffs world type turns itself off with Cubic Chunks installed, and says so in the log. The 1.17 content still works with it.

Back up worlds before trying it. Report bugs on the Discord.
