# Caves & Cliffs Backport: screenshots

`DESCRIPTION.md` names each image by its URL. Once a new shot is on the project's Images tab, put its URL in the
table and swap it into `DESCRIPTION.md` in place of the image it replaces.

Scenes are in the Prism instance **Backport Showcase**, world `Caves and Cliffs Showcase` (seed 650, Caves & Cliffs
world type, y -64 to 319). The 2026-12 revamp (R2-R5 in `Releases/screenshot-scenes/REVAMP_PLAN.md`) replaced most of
the shots. Its scenes were built on the `G:\VBPTest\showcase-ccdtb` rig, in `CavesAndCliffsShowcase`, a copy of that
world, so the coordinates below are the instance's. The upgrade pair comes from two other worlds on the same rig (see
below).

The finals are in `Releases/screenshot-scenes/ccdtb-review/finals/`, named as below. They were shot with
Complementary Reimagined r5.7.1 under OptiFine HD U G5, from a client with the instance's mods joined to the rig, so
the instance itself was not used. Cave stills use gamma 1.0 (Bright). Shader settings are the defaults, except that the
hero, the upgrade pair and the dripleaf, powder snow and Dynamic Trees GIFs were taken with atmospheric fog distance 300
and fog multiplier 0.50. The default fog hides the lower half of the hero cutaway.

| File | Where it sits | Replaces | Scene | Brightness | Taken | URL |
| --- | --- | --- | --- | --- | --- | --- |
| `cc-hero-cutaway.jpg` | featured, header | `cc-featured` | Hero cutaway | 153 | yes | |
| `cc-jagged-peaks` | 1.18 terrain, grid top left | | 1 below, not retaken | | no | |
| `cc-meadow.jpg` | 1.18 terrain, grid top right | `cc-meadow` | Meadow | 144 | yes | |
| `cc-lush-caves.jpg` | 1.18 terrain, grid bottom left | `cc-lush-caves` | Lush cave | 65 | yes | |
| `cc-dripstone-caves.jpg` | 1.18 terrain, grid bottom right | `cc-dripstone-caves-lifted` | Dripstone cave | 77 | yes | |
| `cc-deep-caves.jpg` | 1.18 terrain, after the caves paragraph | `cc-deep-caves` | Deep caves | 72 | yes | |
| `cc-upgrade-before.jpg` | upgrading worlds, left | `cc-upgrade-badlands-river` | Upgrade pair | 155 | yes | |
| `cc-upgrade-after.jpg` | upgrading worlds, right | `cc-upgrade-taiga-badlands` | Upgrade pair | 150 | yes | |
| `cc-axolotls.jpg` | Mobs | `cc-axolotls` | Axolotls | 66 | yes | |
| `cc-gif-axolotl-play-dead.gif` | Mobs, after the axolotls | new | Axolotl GIF | | yes | |
| `cc-glow-squid.jpg` | Mobs | `cc-glow-squid` | Glow squid | 99 | yes | |
| `cc-amethyst-geode.jpg` | Amethyst | `cc-amethyst-geode` | Geode | 81 | yes | |
| `cc-copper` | Copper | | 9 below, not retaken | | no | |
| `cc-gif-big-dripleaf.gif` | Blocks | new | Dripleaf GIF | | yes | |
| `cc-gif-powder-snow.gif` | Blocks | new | Powder snow GIF | | yes | |
| `cc-gif-dripstone-cauldron.gif` | Blocks | new | Cauldron GIF | | yes | |
| `cc-modded-deepslate-ores.jpg` | Modded ores | `cc-modded-deepslate-ores` | Ore vein | 70 | yes | |
| `cc-settings` | The rest of 1.17 and 1.18 | | none | | no | |

All URLs are prefixed with `https://media.forgecdn.net/attachments/`. Delete each replaced image from the Images tab
once its replacement is live. GIFs are full frames with one palette and no transparency, 480-640 px wide, under 4 MB.

`cc-jagged-peaks` and `cc-copper` were not part of this revamp and have no shader version yet. The old `cc-featured`
and `cc-jagged-peaks` cameras stood where the hero cutaway now removes the mountain, so in the rig's world they are
gone; the instance's world still has them.

## Building the revamp scenes in the instance

Each scene is a command list in `G:\VBPTest\showcase-ccdtb\scenes\<scene>.txt`, written by the script of the same
name in `G:\VBPTest\showcase-ccdtb\tools\scenes\`. To build one in another copy of the world, copy the `.txt` into that
server's scenes folder and run `/sch file <scene>` (ShowcaseHelper). Vanilla `/setblock` and `/fill` refuse y below 0,
so the scripts use `/sch sb` and `/sch fl`. Never build over plain RCON.

*   `r2_lushlight`, `r2_lushmoss`, `r2_glowfloor`, `r2_light`, `r2_geode`: hidden `cavesandcliffsbackport:light`
    blocks and the cave touch-ups for the cave stills.
*   `r2_axolotls`, `r2_glowsquid`, `r2_meadow`, `r2_meadowflowers`: the mobs and flowers.
*   `r2_oreveins`: the mine gallery at `299..315, -34, 305..312` with the lead vein.
*   `r3_hero`, `r3_seal`, `r3_cavelights`: the chambers, liquid seals and lights of the cutaway. The cut itself has
    no scene file: it was `/sch fl` air over everything with z > -600 between x -930 and -350, down to y -63, with
    lava at y -63..-56. Make the cut first and build it last of all the scenes, since it takes the old featured and
    jagged peaks scenes with it.

The world's `randomTickSpeed` is 0. A spectator camera does not make chunks random-tick, so the cauldron and Dynamic
Trees GIFs need the chunks force-loaded (`/sch load`) while the tick speed is raised.

## Stills

| Scene | Teleport | Time | Notes |
| --- | --- | --- | --- |
| Hero cutaway | `/tp @p -639.5 95 -370.5 180 0` | 4000 | Floating in the cut, 230 blocks from the face. Render distance 24, and wait two minutes for every chunk. |
| Meadow | `/tp @p 60.5 112 30.5 95 -3` | 1000 | Donkeys, sheep, a rabbit and bees 4-7 blocks away in planted flowers. |
| Lush cave | `/tp @p 579.5 -18 -900.5 167 10` | any | |
| Dripstone cave | `/tp @p -977.5 17 -984.5 60 10` | any | |
| Deep caves | `/tp @p -103.5 -46 269.5 11 10` | any | |
| Axolotls | `/tp @p 572.5 -21 -938.5 -86 30` | any | All four colors and a baby in the clay pool. |
| Glow squid | `/tp @p 605.5 15 500.5 7.6 22` | 6000 | Lake floor raised to 3 deep so the squid sit close. |
| Geode | `/tp @p -283.5 -37 -43.5 -80 -5` | any | |
| Ore vein | `/tp @p 311.5 -33 311.5 155 2` | any | A 1.18 lead vein (tuff, deepslate lead ore, raw lead blocks) across a mine tunnel, with tin, silver, nickel and osmium. Needs Thermal Foundation and Mekanism. |

## Upgrade pair

Two copies of one ordinary 1.12 world (`level-type=DEFAULT`, seed 650) on the rig: `UpgradeDemoA` left as it was
(before) and `UpgradeDemo`, upgraded with `/cavesandcliffsbackport upgradeworld` then `... confirm` and reloaded
(after). Both are shot from `/tp @p 60.5 110 0.5 -90 10` at time 4000, render distance 24: the same valley, and after
the upgrade a 1.18 spire, a village and cherry trees on the horizon past the old chunks. Wait at least two minutes
after joining the upgraded world, since it generates new chunks.

## GIFs

| GIF | Camera | How |
| --- | --- | --- |
| Axolotl plays dead | `576.5 -21.4 -934.2`, yaw 180, pitch 33 | `tools/axogif.py`: a fresh AI axolotl chases a cod, takes Instant Damage, plays dead (`PlayDeadTicks:60`), recovers and chases a second cod. |
| Big dripleaf | `576.9 -21.8 -944.7`, yaw 36.9, pitch 6 | A chicken summoned over the leaf lands, the leaf tips, and it drops. Swap the axolotl scene's redstone block at `572 -22 -939` for moss while filming. |
| Powder snow | `-5.5 89.6 -232.3`, yaw 180, pitch 18, time 4000 | A villager summoned on the pit at `-6 88 -236` sinks in about six ticks. The GIF holds the first and last frames. |
| Cauldron | `-974.6 20.4 -954.2`, yaw 175, pitch 14 | Empty cauldron at `-975 19 -958` under a stalactite with water above its root. Force-load the chunks, `randomTickSpeed 2000`, a frame every 10 ticks; fills in about 150 ticks. |
