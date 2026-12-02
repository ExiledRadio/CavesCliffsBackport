# 1.3.0

*   **`/locate biome` finds every 1.18 biome in Caves & Cliffs worlds**: meadows, groves, snowy slopes, the jagged, frozen and stony peaks and the rest are found where the 1.18 terrain has them, as in 1.18. Before, only lush and dripstone caves could be found, and `/locate biome minecraft:meadow` either failed or, with Biomes O' Plenty, found Biomes O' Plenty's spruce meadows instead (through Backport Core 1.6.0). Where another mod's biome takes a 1.18 biome's place, `/locate` finds that mod's biome by its own id.
*   **Customize for Caves & Cliffs worlds**: the Customize button on Create World opens a settings screen for the new world. Pick Normal, Large Biomes or Amplified: vanilla's own presets, with the same terrain and biomes as a 1.18.2 (or newer) Large Biomes or Amplified world of that seed. With Biomes O' Plenty or another biome mod, set how much of the world their biomes take (0 to 100%), their region size and which mods take part; the default is the config's. A button opens Backport Core's Biome Weights page. The choice is saved with the world. Servers take it from server.properties' `generator-settings` (`generator-settings=amplified`, or JSON such as `{"preset":"large_biomes","moddedShare":75,"regionSize":4,"excludedMods":["traverse"]}`, every key optional). Worlds made before keep Normal.
*   **Biomes O' Plenty worlds run from y -64 to 319.** New worlds of Biomes O' Plenty's world type (`BIOMESOP`) keep BoP's terrain, biomes, caves and structures from y 0 up, with any `tempScheme` (latitude too). Below y 0 every chunk gets 1.18's deepslate, caves, aquifers, ores, lush caves, dripstone caves and, with Wild Update Backport, the deep dark, as RTG and OTG worlds do. `/cavesandcliffs upgradeworld` now upgrades existing BoP worlds too; it refused them before. Installed configs that still list only RTG and OTG in `height.otherWorldTypes` get `BIOMESOP` added once; take it out to keep new BoP worlds at y 0 to 255.
*   **Old worlds are upgraded to y -64 to 319 as they open, as in 1.18**, with no command: a Default world (or one of a type in `height.otherWorldTypes`, Biomes O' Plenty's too) made before gets its level.dat backed up as `level.dat.before-extended-height` and switches as it loads. Explored chunks keep everything from y 0 up and get deepslate and 1.18's caves below as they load. The log says what happened and where the backup is, and in single player you're told once in chat. Back up the whole world folder before opening it with this version if you want a way back. Set `height.upgradeOldWorlds=false` to keep old worlds at y 0 to 255; `/cavesandcliffs upgradeworld` still upgrades one world at a time.
*   **A warning before a world changes**: picking a world in the world list that this mod would change as it opens (an old world it upgrades) shows what changes and where the backup goes, with Back and Continue, and a "Don't show this again" box kept per world. Continue copies the whole world into a zip in `backups` first, as newer versions' "Backup and load" does; Back leaves it untouched. Servers log the same warning and make the same zip, once per world.
*   **1.18 caves in 1.12 worlds**: new Default worlds (and Large Biomes, Amplified, Biomes O' Plenty and others that use vanilla's cave generator) get 1.18's caves under their 1.12 surface: cheese, spaghetti and noodle caves, cave entrances, 1.18's tunnels and canyons, and aquifers, in place of 1.12's caves and ravines. Lava stays below y 10, and oceans, rivers and lakes never drain into caves. Each part has a switch in the Caves category, plus a master switch to keep 1.12's caves. Existing worlds keep 1.12 caves unless you turn on Override existing worlds. Biomes and structure positions still match Chunkbase's 1.12 map.
*   **1.18 terrain in Default worlds**: a new switch, off by default, makes a new Default world a Caves & Cliffs world. Existing worlds keep their terrain; `/cavesandcliffs upgradeworld` still upgrades them.
*   **Create New World notice**: when an override will change the selected world type, the Create New World screen says so and where to turn it off.
*   **Cave frequency and heights**: new settings in the Caves category set how often each kind of cave generates and at which heights. Caves & Cliffs worlds: a chance per chunk and a start height range for 1.18's cave tunnels, deep cave tunnels and canyons, and on/off with a height range for cheese, spaghetti, noodle caves and cave entrances. Default and other 1.12 worlds: a chance and a start height range for 1.12's caves and ravines (left alone if another mod replaced them). A chance is a multiple of vanilla's: 1 is vanilla, 0 none, 2 twice as many. Every default is vanilla's, so nothing changes until you change one. New chunks only. Biomes and structure positions still match Chunkbase, except that changing the noise caves can now and then move a structure.
*   **Biome weights moved to Backport Core 1.6.0**: how often lush and dripstone caves (Default and other 1.12 worlds) generate is now set in the Biome Weights section of the settings screen's Family page, or in `config/backportcore.cfg` under `biomes.weights` as `cavesandcliffsbackport:lush_caves` and `cavesandcliffsbackport:dripstone_caves`. This mod's own `biomes.weights` is gone: the first start with this version copies your values across, then removes the old key. Caves & Cliffs worlds place every biome by its version's climate, as 1.18 does, so the family's biome weights don't change them (only 0 removes Game Drops' caves); the Customize screen and the Biome Weights page now say so, and the modded share's note says it is an average over many thousands of blocks.
*   **Other mods' ores glow with Complementary shaders**: Complementary sets a shader id aside for modded ores and finds their ore pixels itself, but lists no ores under it. Ores from other mods that the shader pack doesn't name (by their ore dictionary names) and their deepslate forms now get that id, so they glow like vanilla's when Glowing Ores is on.
*   **Deepslate forms of other mods' ores blend into deepslate** as 1.17's own deepslate ores do. Their grey and white specks (tin, aluminum, nickel, the shading around colored specks) were left as bright as on stone and stood out, most of all on lit cave floors. They now get deepslate's darker greys, as Mojang redrew vanilla's, and keep the contrast they have on stone. Colored specks are unchanged.
*   **The 1.18 height in other dimensions and world types**: `height.dimensions` lists dimension ids (the Nether -1, the End 1, other mods' dimensions) whose new worlds run from y -64 to 319. Their own terrain stays from y 0 to 255; below and above is empty, room to build. Mobs try to spawn from the new bottom up, as in 1.18, so with nothing built below 0 they come a little less often. A dimension generated before keeps y 0 to 255, and the log says why. `height.otherWorldTypes` takes any world type by name, vanilla's Large Biomes and Amplified too, not only RTG and OTG. The config says why the range itself stays y -64 to 319.
*   Fixed: an axolotl looking around was drawn turned and shifted off its hitbox, so hitting it could miss. Its body now stays turned with its head, as in 1.17, and the model sits on its hitbox again (the tail still sticks out the back, as in vanilla).
*   The coremod's shared helpers now come from Backport Core 1.6.0 (`AsmUtil`) instead of a copy in this mod. No change in game.
*   For mod authors: the cave biome weights and the composter hand-over now use Backport Core's shared code instead of copies of it. Nothing changes in game.
*   Baby mob models and the baby axolotl's animations now use Backport Core's shared model and animation code. Nothing changes in game.
*   **Goats are now Backport Core's** (Core 1.6.0), with this mod's goat settings. Goats in your worlds and goat spawn eggs load unchanged, as Core's; nothing else changes in game. With Wild Update Backport installed goats still lose a horn ramming a log or stone, as in 1.19; that needs Wild Update 1.3.0 or newer now (with an older one the goats keep their horns).
*   Caves & Cliffs worlds: new chunks no longer look on disk for a missing region file of the terrain kept ahead of the explored area, once per chunk.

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
