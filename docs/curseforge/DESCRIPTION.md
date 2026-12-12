![Backport Family](https://media.forgecdn.net/attachments/2272/92/hero-family-v3-png.png)

[![Join the Discord](https://discord.com/api/guilds/1532942417618141204/widget.png?style=banner2)](https://discord.gg/kxQvMDJBTN) [![Source code](https://media.forgecdn.net/attachments/2272/79/source-card-png.png)](https://github.com/ExiledRadio/CavesCliffsBackport)

[![Backport Core](https://media.forgecdn.net/attachments/2272/69/gcard-backport-core-png.png)](https://www.curseforge.com/minecraft/mc-mods/backport-core) [![Update Aquatic (1.13)](https://media.forgecdn.net/attachments/2272/70/gcard-update-aquatic-png.png)](https://www.curseforge.com/minecraft/mc-mods/update-aquatic-backport) [![Village & Pillage (1.14)](https://media.forgecdn.net/attachments/2272/71/gcard-village-pillage-png.png)](https://www.curseforge.com/minecraft/mc-mods/villager-backport) [![Buzzy Bees (1.15)](https://media.forgecdn.net/attachments/2272/72/gcard-buzzy-bees-png.png)](https://www.curseforge.com/minecraft/mc-mods/buzzy-bees-backport) [![Nether Update (1.16)](https://media.forgecdn.net/attachments/2272/73/gcard-nether-update-png.png)](https://www.curseforge.com/minecraft/mc-mods/nether-backport) [![Wild Update (1.19)](https://media.forgecdn.net/attachments/2272/75/gcard-wild-update-png.png)](https://www.curseforge.com/minecraft/mc-mods/wild-update-backport) [![Trails & Tales (1.20)](https://media.forgecdn.net/attachments/2310/246/gcard-trails-tales-png.png)](https://www.curseforge.com/minecraft/mc-mods/trails-tales-backport) [![Tricky Trials (1.21)](https://media.forgecdn.net/attachments/2272/77/gcard-tricky-trials-png.png)](https://www.curseforge.com/minecraft/mc-mods/trials-backport) [![Game Drops (26.x)](https://media.forgecdn.net/attachments/2272/78/gcard-game-drops-png.png)](https://www.curseforge.com/minecraft/mc-mods/game-drops-backport)

***

# Caves & Cliffs Backport

All of 1.17 and 1.18 Caves & Cliffs, on Minecraft 1.12.2. It needs Backport Core on the client and the server.

> 💬 [Join the Discord](https://discord.gg/kxQvMDJBTN) for bug reports and questions.
>
> ☕ [Support the backports on Ko-fi](https://ko-fi.com/exiledradio).
>
> 🧩 [Tested mods and known conflicts](https://github.com/ExiledRadio/BackportCore/blob/main/docs/COMPATIBILITY.md): what works with the backports, by version.

![A cutaway of 1.18 terrain: mountains above, lush and dripstone caves inside, lava aquifers below](https://media.forgecdn.net/attachments/2316/98/cc-hero-cutaway-wide-jpg.jpg)

## 1.18 terrain

New worlds are Caves & Cliffs worlds, as 1.18's terrain is vanilla's default: 1.18's overworld, mountains up to y 319, caves down to bedrock at y -64, and 1.18's biomes. Seeds give the same terrain, biomes and structure spots as 1.18.2, so Chunkbase works.

The new biomes are meadows, groves, snowy slopes, jagged, frozen and stony peaks, lush caves and dripstone caves.

|                                                                                                                   |                                                                                                                      |
| ----------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------- |
| <img src="https://media.forgecdn.net/attachments/2205/647/cc-jagged-peaks-jpg.jpg" alt="Jagged peaks with goats"> | <img src="https://media.forgecdn.net/attachments/2319/67/cc-meadow-v2-jpg.jpg" alt="A meadow below the mountains">     |
| <img src="https://media.forgecdn.net/attachments/2315/525/cc-lush-caves-jpg.jpg" alt="A lush cave"> | <img src="https://media.forgecdn.net/attachments/2315/526/cc-dripstone-caves-jpg.jpg" alt="A dripstone cave"> |

Underground there are cheese, spaghetti and noodle caves, aquifers with their own water and lava levels, ore veins, and deepslate below y 0. The ground is shaped around villages and outposts as in 1.18. Settings change how often each kind of cave generates and at which heights, in 1.12 worlds too. The defaults are vanilla's.

Generation runs on worker threads, ahead of where you're going. It is faster than vanilla 1.12's.

Default is still under World Type, for 1.12's terrain, and a server keeps the type it names in server.properties. A config option turns the new default off. Default worlds start at 0-255 and are upgraded the next time they open, unless `height.upgradeOldWorlds` is off (see below). They still get the 1.17 blocks, ores, geodes and cave biomes in new chunks. New Default worlds get 1.18's caves under their 1.12 surface; a switch keeps 1.12's caves, and another makes a new Default world fully 1.18.

Customize on Create World picks vanilla's Large Biomes or Amplified (seeds still match 1.18) and, with Biomes O' Plenty, how much of the world other mods' biomes take.

**Biomes O' Plenty, Defiled Lands, Traverse** and any mod with biomes in Forge's BiomeManager: in Caves & Cliffs worlds their biomes replace the closest 1.18 biome in some regions, as TerraBlender does in 1.18. They keep their own top blocks, trees, plants, ores and mobs. The Customize screen (or the `height` settings, for every new world) sets how much of the world they take, the region size, and which mods take part. Without such a mod, the terrain is exactly 1.18's.

![A huge cave above a lava aquifer](https://media.forgecdn.net/attachments/2315/527/cc-deep-caves-jpg.jpg)

## Upgrading an old world

A world made before is upgraded to y -64 to 319 when it opens, as 1.18 upgraded old worlds. level.dat is backed up first, and explored chunks get deepslate and the new caves below y 0 as they load. Set `height.upgradeOldWorlds=false` to keep old worlds at 0 to 255; `/cavesandcliffs upgradeworld` then upgrades one world when an operator runs it and confirms.

Explored chunks keep everything from y 0 up. Below them come deepslate, caves, ores and aquifers down to y -64, and their bedrock floor moves there too. New chunks get 1.18's terrain and biomes, blended into the old ones at the border. No new structure starts in or reaches into an old chunk.

It works on Default, RTG, OTG and Biomes O' Plenty worlds and can't be undone, so back up the world first. RTG, OTG and Biomes O' Plenty worlds keep their world type: their new chunks keep their own terrain from y 0 up and get 1.18's below.

|                                                                                        |                                                                                         |
| -------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| <img src="https://media.forgecdn.net/attachments/2315/528/cc-upgrade-before-jpg.jpg" alt="An old 1.12 world before the upgrade"> | <img src="https://media.forgecdn.net/attachments/2315/529/cc-upgrade-after-jpg.jpg" alt="The same world after the upgrade"> |

## Mobs

Axolotls live in lush cave water in four colors. Breeding rarely gives a blue one. They hunt fish, squid and drowned, and play dead to heal. Finish off a mob one is fighting and you get Regeneration. Carry them in a bucket and breed them with tropical fish.

Glow squid glow in deep, dark water. Their glow ink sacs make glow item frames and glowing sign text.

Goats live on the mountains, jump up to five blocks and ram anything that stands still. One in fifty is a screaming goat.

![Axolotls in a lush cave pool](https://media.forgecdn.net/attachments/2316/100/cc-axolotls-clean-jpg.jpg)

![An axolotl hunting cod in a lush cave pool](https://media.forgecdn.net/attachments/description/1788326/description_8d5829ce-bcf8-46d1-af7e-17cce75805e7.gif)

![Glow squid glowing in a dark cave lake](https://media.forgecdn.net/attachments/description/1788326/description_b9d00235-657d-4ab5-8cd9-c7934f7c6e11.gif)

## Amethyst

Amethyst geodes are deep underground. Budding amethyst grows clusters you can mine for shards. Shards make tinted glass and the spyglass.

![Inside an amethyst geode](https://media.forgecdn.net/attachments/2315/532/cc-amethyst-geode-jpg.jpg)

## Copper

Copper ore drops raw copper. Copper blocks age from orange to green. Wax them with honeycomb to keep the color, or scrape them back with an axe. Lightning rods catch lightning, and a strike cleans the copper around it.

![Copper blocks in every stage of aging](https://media.forgecdn.net/attachments/2205/641/cc-copper-jpg.jpg)

## Other mods' ores

Every other mod's stone ore gets a deepslate form, as 1.18 gave vanilla's ores: the same drops, experience, Fortune, ore dictionary names and smelting, 1.5 times as hard, with the mod's own texture drawn on deepslate. In Caves & Cliffs worlds, other mods' ores also generate lower, down into the deepslate, as 1.18 moved vanilla's. An ore its mod gives no ore dictionary name can be added by name with the `moddedOresInclude` setting.

Deepslate ores have their own switch, `deepslate.ores`. With this mod's deepslate off, they still generate in another mod's deepslate.

Other mods' metal ores drop raw ores, as 1.17's iron, gold and copper do: raw tin, raw lead, raw uranium and so on, with Fortune, and blocks of each. A raw ore smelts into one ingot. Machines that double ores (Thermal Expansion, Mekanism, Immersive Engineering, NuclearCraft, Tech Reborn, Ender IO) take raw ores at two thirds of the ore's output, as current Mekanism does (3 raw ores make 4 dust); the `rawOreMachineYield` setting makes it the same as the ore. Where the ore's own mod licenses its newer raw ore art for reuse, the raw ore uses it; the others are drawn from the metal's own colors.

In Caves & Cliffs worlds, other mods' metals also get 1.18's large ore veins, like the copper and iron veins: long ribbons of tin, nickel or aluminum ore in granite above y 0, and lead, silver, osmium or uranium in tuff below, with raw ore blocks in them. Settings: `moddedOreVeins`, `moddedOreVeinMetals`, `moddedOreVeinFrequency`.

![Modded deepslate ores along a mine tunnel](https://media.forgecdn.net/attachments/2316/99/cc-modded-deepslate-ores-v2-jpg.jpg)

## Blocks

Deepslate and its cobbled, polished, brick and tile forms, deepslate ores, raw iron, gold and copper, tuff, calcite, dripstone and pointed dripstone, moss, azalea, cave vines with glow berries, big and small dripleaf, spore blossoms, hanging roots, rooted dirt, glow lichen, powder snow, candles in sixteen colors, smooth basalt, the light block, and lava and powder snow cauldrons.

![A big dripleaf tipping under a chicken](https://media.forgecdn.net/attachments/description/1788326/description_d13b295b-9823-4c6a-b992-6d4050f4f39a.gif)

![A villager sinking into powder snow](https://media.forgecdn.net/attachments/description/1788326/description_9ecbe2a3-db0e-458b-a74b-592a19bc432c.gif)

![Dripstone filling a cauldron](https://media.forgecdn.net/attachments/description/1788326/description_6f5abfa2-42d9-42c8-8038-9feb3512c42c.gif)

## The rest of 1.17 and 1.18

You also get freezing in powder snow, 1.18's music and its own tracks in lush and dripstone caves, the Otherside music disc, 1.18's title screen and splashes, and 1.18's fog and cloud height.

Every feature can be turned off in Backport Core's settings screen, under Mod Options.

![Caves & Cliffs Backport's settings](https://media.forgecdn.net/attachments/2215/354/cc-settings-jpg.jpg)

## Compatibility

**Farmer's Future Delight**: a world made with it can be opened with this mod and the other backports instead. It is converted once as it loads: its 1.18 world becomes a Caves & Cliffs world, everything from y -64 to 319 stays, and its blocks, items and mobs become the backports'. Back up the world first.

**OptiFine**: 1.18 terrain works with OptiFine HD U G5, with shaders (shadow pass included) and with Render Regions on or off.

**Quark**: its marble, limestone, jasper and slate, its underground biomes and its varied dungeons all generate in Caves & Cliffs worlds. 1.18's granite, diorite and andesite blobs step aside where Quark places its own. Quark's candles, speleothems and crystals live beside ours.

**Dynamic Trees**: its trees replace the 1.18 trees, tree by tree by the biome each stands in, so they don't grow twice.

**Realistic Terrain Generation, Open Terrain Generator and Biomes O' Plenty**: new RTG, OTG and Biomes O' Plenty (`BIOMESOP`) worlds run from y -64 to 319. Their own terrain, biomes and structures stay from y 0 up. Below y 0 come 1.18's deepslate, caves, aquifers, ores, lush caves, dripstone caves and, with Wild Update Backport, the deep dark.

**Cubic Chunks**: the Caves & Cliffs world type becomes a cubic world with the same 1.18 terrain, block for block, from y -64 to 319.

**Lighting and rendering**: Alfheim 1.6, Phosphor 0.2.6 and 0.2.7, Hesperus 0.2.9.1 to 0.2.9.3, Celeritas, Nothirium, VintageFix, Valkyrie 0.3-Dev-5, Entity Culling and RenderLib all light and draw y -64 to 319. PaperFixes 2.0.1's pathfinding caches see y -64 to 319. With Nothirium and shaders together, flying fast can run Nothirium out of direct memory; a larger `-XX:MaxDirectMemorySize` helps.

**RLCraft and RLCraft Dregora**: tested in both. A Caves & Cliffs world replaces Open Terrain Generator's terrain, so Dregora's own biomes and structures are only in Default worlds. Default worlds still get the 1.17 blocks, ores, geodes and cave biomes in new chunks.

**StellarCore**: works with any settings.

**[Alfheim Lighting Engine](https://www.curseforge.com/minecraft/mc-mods/alfheim-lighting-engine)** (optional, recommended): a faster lighting engine, so worlds generate faster, on Forge and Cleanroom. Use version 1.6: with any other version, the y -64 to 319 height turns itself off and the log says why.

**Waterlogging**: candles, pointed dripstone, glow lichen, dripleaf, hanging roots, amethyst buds, lightning rods, light blocks, and the deepslate and copper stairs and slabs hold water, through Backport Core.

**[Village & Pillage Backport](https://www.curseforge.com/minecraft/mc-mods/villager-backport)**: in Caves & Cliffs worlds, its villages and outposts generate on 1.18 terrain and the ground is shaped around them, and the terrain grows its bamboo, berry bushes and flowers. The composter takes the lush cave plants, foxes walk on powder snow, and the wandering trader sells pointed dripstone.

**[Update Aquatic Backport](https://www.curseforge.com/minecraft/mc-mods/update-aquatic-backport)**: in Caves & Cliffs worlds, its oceans, coral, kelp, shipwrecks and ocean ruins follow 1.18's biomes and placement. Axolotls hunt its fish and drowned and breed with a bucket of tropical fish, and drowned drop copper.

**[Buzzy Bees Backport](https://www.curseforge.com/minecraft/mc-mods/buzzy-bees-backport)**: honeycomb waxes copper and makes candles, goats can't jump off honey blocks, and trees in Caves & Cliffs worlds get bee nests.

**[Nether Update Backport](https://www.curseforge.com/minecraft/mc-mods/nether-backport)**: basalt smelts into smooth basalt, striders freeze in powder snow, mineshafts hang chains, and a doused soul campfire keeps its food. In Caves & Cliffs worlds, ruined portals follow 1.18's placement.

**[Wild Update Backport](https://www.curseforge.com/minecraft/mc-mods/wild-update-backport)**: installed when a world is created, it adds mangrove swamps and the deep dark, and this mod's goats are used. Its allays duplicate with amethyst, water turns rooted dirt into mud, mud under pointed dripstone turns into clay, and sculk spreads over tuff, calcite, dripstone and deepslate.

**[Trails & Tales Backport](https://www.curseforge.com/minecraft/mc-mods/trails-tales-backport)**: installed when a world is created, it adds cherry groves. Desert wells get suspicious sand, the brush and copper trim use this mod's copper, and sniffer eggs hatch twice as fast on moss.

**[Tricky Trials Backport](https://www.curseforge.com/minecraft/mc-mods/trials-backport)**: its copper and tuff are this mod's. In Caves & Cliffs worlds, trial chambers generate at their full depth.

**[Game Drops Backport](https://www.curseforge.com/minecraft/mc-mods/game-drops-backport)**: installed when a world is created, it adds the dappled forest and the sulfur caves. Baby goats and axolotls get 26.1's baby models.

Mods tested with the backports, with versions: [COMPATIBILITY.md](https://github.com/ExiledRadio/BackportCore/blob/main/docs/COMPATIBILITY.md). Report others in the Discord.

## Requirements

Minecraft 1.12.2 with Forge 14.23.5.2847 or newer, and [Backport Core](https://www.curseforge.com/minecraft/mc-mods/backport-core) 1.7.0 or newer. The CurseForge app installs Backport Core with it. [Fluidlogged API](https://www.curseforge.com/minecraft/mc-mods/fluidlogged-api) is optional and takes over waterlogging when installed. [Alfheim](https://www.curseforge.com/minecraft/mc-mods/alfheim-lighting-engine) 1.6 is optional and recommended, for faster world generation.

Removing this mod from a Caves & Cliffs world keeps everything from y 0 to 255. Everything below and above is lost, and the bottom of the world is open.

***

Also by me: [Village & Pillage Backport](https://www.curseforge.com/minecraft/mc-mods/villager-backport), all of 1.14 on 1.12.2, [Update Aquatic Backport](https://www.curseforge.com/minecraft/mc-mods/update-aquatic-backport), all of 1.13 on 1.12.2, [Buzzy Bees Backport](https://www.curseforge.com/minecraft/mc-mods/buzzy-bees-backport), all of 1.15 on 1.12.2, [Nether Update Backport](https://www.curseforge.com/minecraft/mc-mods/nether-backport), all of 1.16 on 1.12.2, [Wild Update Backport](https://www.curseforge.com/minecraft/mc-mods/wild-update-backport), all of 1.19 on 1.12.2, [Trails & Tales Backport](https://www.curseforge.com/minecraft/mc-mods/trails-tales-backport), all of 1.20 on 1.12.2, [Tricky Trials Backport](https://www.curseforge.com/minecraft/mc-mods/trials-backport), all of 1.21 on 1.12.2, [Game Drops Backport](https://www.curseforge.com/minecraft/mc-mods/game-drops-backport), the 26.x game drops on 1.12.2, and [Enchantment Recipes](https://www.curseforge.com/minecraft/mc-mods/rlcraft-enchantment-recipes), which lets you craft enchanted books from mod materials.

**Recommended: [JustEnoughIDs](https://www.curseforge.com/minecraft/mc-mods/jeid) or [Roughly Enough IDs](https://www.curseforge.com/minecraft/mc-mods/reid).** Minecraft 1.12.2 has 4096 block ids, and the backports together register a lot of blocks and items. With several backports in a big pack the game can run out of ids and crash at startup ("Invalid id 4096 - maximum id range exceeded"). Either mod raises the limit.

## Credits

**Original content: [Minecraft](https://www.minecraft.net), by [Mojang Studios](https://www.minecraft.net/en-us/about-minecraft).** Every feature this mod adds is from a later version of Minecraft. The textures, models, sounds, music and translations are Mojang's and remain theirs. The features' names and designs are Mojang's too.

**How this mod differs from the original:** Minecraft's newer versions don't run on 1.12.2. This mod is a Forge mod for Minecraft 1.12.2 that reimplements those features on the older game, matching the newer versions as closely as it can. It is not a copy or port of another mod. Where 1.12.2 can't do something the same way, the description above says so.

This is an unofficial fan project, made under Mojang's [Minecraft Usage Guidelines](https://www.minecraft.net/en-us/usage-guidelines). Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

**Raw ore textures for other mods' ores:** from [Mekanism](https://github.com/mekanism/Mekanism) (MIT, Aidan C. Brady), [Tech Reborn](https://github.com/TechReborn/TechReborn) (MIT, TechReborn), [Galacticraft](https://github.com/TeamGalacticraft/Galacticraft) (MIT, Team Galacticraft), [Ice and Fire](https://github.com/AlexModGuy/Ice_and_Fire) (LGPL-3.0) and [Forestry Community Edition](https://github.com/thedarkcolour/ForestryCE) (LGPL-3.0). Their licenses ship beside them in the jar.

Source: [github.com/ExiledRadio/CavesCliffsBackport](https://github.com/ExiledRadio/CavesCliffsBackport)
