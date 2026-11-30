# Raw ores for other mods' ores

1.17 made iron, gold and copper ore drop raw iron, raw gold and raw copper. C&C already does this for vanilla's ores
(`deepslate.rawOreDrops`) and gives other mods' stone ores deepslate forms (stream O1, `ModdedOres`). This document
plans the same for other mods' metal ores: raw tin, raw lead, raw uranium and so on.

Status: **built (1.2.0 beta).** The user chose Option A1 (2026-11-29): drops as 1.17, raw ores under `ore<Name>` too, with a
blocklist (`deepslate.rawOreOreNames`) and a machine yield setting (`deepslate.rawOreMachineYield`, reduced by default).
Sections 4 to 7 are what was built. Code: `deepslate/ModdedRawOres`, `RawOreNames`, `RawOreMachines`, `client/RawOreClient`.

## 1. Which ores

Raw ores are a metal thing in 1.17: gem ores (diamond, emerald, lapis) never got one. So a modded ore gets a raw item
when all of these hold:

- it is a confirmed ore of stream O1 (ore dictionary `ore<Name>`, or `deepslate.moddedOresInclude`), Overworld stone;
- it drops itself (an ore that already drops a gem, dust or crystal keeps its drops);
- its metal is one of the built-in list (`ModdedRawOres.KNOWN`: tin, silver, lead, aluminum, nickel, platinum, iridium,
  mithril, uranium, osmium, thorium, boron, lithium, magnesium, zinc, tungsten, titanium, cobalt, bismuth, antimony,
  cadmium, manganese, chromium, yellorium, adamantine, cold iron) or `deepslate.moddedRawOresExtra`, and the ore smelts
  into something (else `ingot<Name>`).

The items and blocks are registered for every listed metal in every game, so registry names never depend on which
mods are installed; a metal with no ore in the game has no creative tab (so JEI leaves it out), no drops and no
recipes. Other spellings map to one metal: Aluminium and Bauxite are aluminum, Yellorite is yellorium.

One raw item per metal, not per ore: Thermal's, Immersive Engineering's, NuclearCraft's and Mekanism's lead ores all
drop the same raw lead. Iron, gold and copper ores of any mod drop C&C's own raw iron, raw gold and raw copper.

What that covers in the packs we test (from `config/cavesandcliffsbackport-modded-ores.txt` in the Dregora,
Frontier and Showcase instances):

| Mod | Ores (1.12.2) | Raw items |
| --- | --- | --- |
| Thermal Foundation | copper, tin, silver, lead, aluminum, nickel, platinum, iridium, mana infused (mithril) | copper (ours), tin, silver, lead, aluminum, nickel, platinum, iridium, mithril |
| Immersive Engineering | copper, aluminum (bauxite), lead, silver, nickel, uranium | copper (ours), aluminum, lead, silver, nickel, uranium |
| NuclearCraft | copper, tin, lead, thorium, uranium, boron, lithium, magnesium | copper (ours), tin, lead, thorium, uranium, boron, lithium, magnesium |
| Mekanism | osmium, copper, tin | osmium, copper (ours), tin |
| Ice and Fire | copper, silver (amethyst and sapphire are gems: none) | copper (ours), silver |
| Defiled Lands | hephaestite, scarlite, umbrium | none: they drop gems/dusts |
| Biomes O' Plenty, Quark | gems | none |
| Other mods (Forestry, Galacticraft, Tech Reborn, Embers, ...) | whatever passes the rules above | generated |

The list is not hard-coded: any mod's metal ore that passes the rules gets one, and the list goes to the modded-ores
file with the deepslate forms.

## 2. Art: licensed textures or generated

Checked 2026-11-29 against each mod's current repository (LICENSE, README, art license files, Modrinth license field).
The art license is what counts. Where it differs from the code license, that's noted.

Rule: a raw item uses a mod's newer-version texture only when **the ore's own mod** has one and its art license allows
reuse. That keeps the look matched to the mod the ore comes from. Otherwise the icon is generated. When the same metal
comes from several mods, the licensed texture of any of those installed mods wins over the generated one (for
example, raw tin with Mekanism and Thermal both installed uses Mekanism's).

| Mod (1.12.2) | Newer-version raw art | Art license | Decision |
| --- | --- | --- | --- |
| Thermal Foundation | yes: raw tin, lead, silver, nickel (1.18+) | none; README: "this repository does not have a license! By default, that means 'All Rights Reserved.'" Modrinth: ARR. [README](https://github.com/CoFH/ThermalFoundation/blob/1.20.x/README.md) | **generate** |
| Immersive Engineering | yes: raw aluminum, lead, nickel, silver, uranium (1.18+) | custom license: "Always ask for permission before copying assets"; addons only may reuse art. [LICENSE](https://github.com/BluSunrize/ImmersiveEngineering/blob/1.21.1/LICENSE) | **generate** |
| Mekanism | yes: raw osmium, tin, lead, uranium (10.1, 1.17.1) | MIT for the whole repo, art included. [LICENSE](https://github.com/mekanism/Mekanism/blob/26.3/LICENSE) | **use art** (MIT notice + credit) |
| NuclearCraft (tomdodd4598, 1.12 only) | yes, in the 1.20+ port NuclearCraft: Neoteric (igentuman): raw boron, lead, lithium, magnesium, thorium, tin, uranium, and more | MIT, "Copyright (c) 2023 Sergey". [LICENSE](https://github.com/igentuman/NuclearCraft-Neoteric/blob/1.21/LICENSE) | **use art** (MIT notice + credit) once we confirm the raw textures are Neoteric's own (its CREDITS list the original NC artists); generate until then |
| Ice and Fire | yes: raw silver (1.19.2+) | LGPL-3.0 for the whole repo, no separate art terms. [LICENSE](https://github.com/AlexModGuy/Ice_and_Fire/blob/1.20/LICENSE) | **use art** (LGPL-3.0: license text and credit shipped beside the PNG; the PNG stays LGPL, our code doesn't) |
| Forestry | yes, in Forestry Community Edition: raw tin (1.20.1+) | LGPL-3.0 for the whole repo. [LICENSE.md](https://github.com/thedarkcolour/ForestryCE/blob/1.21.1/LICENSE.md) | **use art** (LGPL-3.0 as above) |
| Tech Reborn | yes: raw tin, lead, silver, iridium, tungsten, uranium (1.17+) | MIT; artists Yulife and Prospector credited. [LICENSE.md](https://github.com/TechReborn/TechReborn/blob/26.3/LICENSE.md) | **use art** (MIT notice + credit) |
| Galacticraft (Legacy on 1.12) | yes, in Galacticraft 5 (Fabric, pre-alpha): raw aluminum, tin, lead, titanium, desh, meteoric iron | MIT. [LICENSE](https://github.com/TeamGalacticraft/Galacticraft/blob/main/LICENSE) | **use art** (MIT notice + credit); unreleased, so pin a commit |
| Embers | yes, in Embers Rekindled: raw lead, silver (1.20.1) | repo MIT, but who drew the raw textures is unclear (original Embers art is Elucent's). [LICENSE](https://github.com/RCXcrafter/EmbersRekindled/blob/rekindled/LICENSE) | **generate** until the art's origin is confirmed |
| Extreme Reactors | yes: raw yellorium + block (1.20+) | no LICENSE in the repo; only Modrinth says MIT. [repo](https://github.com/ZeroNoRyouki/ExtremeReactors2/tree/1.21) | **generate** (unclear) |
| Tinkers' Construct | yes: raw cobalt (1.18+) | README: "Code, Textures and binaries are licensed under the MIT License." [README](https://github.com/SlimeKnights/TinkersConstruct/blob/1.20.1/README.md) | none needed: cobalt is a Nether ore, which gets no raw item |
| Mystical World | yes: raw tin, lead, silver (1.18) | code MIT, but ART_LICENSE: art "All Rights Reserved by their respective artists". [ART_LICENSE](https://github.com/MysticMods/MysticalWorld/blob/1.18/ART_LICENSE) | **generate** |
| Railcraft | yes, in Railcraft Reborn: raw lead, nickel, silver, tin, zinc (1.20.1+) | "You may NOT use Railcraft Reborn Art Assets in other projects unless the project is intended to operate alongside Railcraft Reborn." [LICENSE.md](https://github.com/railcraft-reborn/railcraft/blob/26.1.x/LICENSE.md) | **generate** |
| Astral Sorcery | yes: raw starmetal (1.21.1) | "derivative mods using any or all of the source code or assets are EXPRESSLY FORBIDDEN." [LICENSE](https://github.com/HellFirePvP/AstralSorcery/blob/1.21.1/LICENSE) | **generate** |
| Draconic Evolution | no raw draconium (dust, ingot, nugget only) | art CC BY-NC-SA 4.0, code ARR. [LICENSE.md](https://github.com/Draconic-Inc/Draconic-Evolution/blob/1.21/LICENSE.md) | nothing to copy; draconium (an End ore in 1.12) gets none |
| Thaumcraft, Defiled Lands, Biomes O' Plenty, Quark | no modern raw art / gem ores | n/a | n/a |
| Any other mod | | | **generate** |

Licensed PNGs ship under `assets/cavesandcliffsbackport/textures/item/raw_ores/<modid>/`, each with the original
license text beside it (`LICENSE-<modid>.txt`), and the credit goes in `mcmod.info` and the CurseForge description.

### The generated icon

For every raw item with no licensed texture, the client makes one at resource load, the way `ModdedOreClient` makes
the deepslate forms (an in-memory pack below every resource pack, so a pack can replace it by name):

1. Shape: vanilla 1.17's raw iron (C&C's `item/raw_iron`), whose 16x16 is a lumpy nugget with five or six shades.
2. Palette: the metal's own colors, from its `ingot<Name>` texture (first entry), or, failing that, the ore texture
   minus its stone (`OrePainter` already separates the two for the deepslate forms).
3. Mapping: the palette's colors sorted by brightness are laid over raw iron's shades by brightness, so the light and
   dark spots stay where vanilla draws them. Raw copper and raw gold use the same shape with their own palettes,
   which is how vanilla's three differ.

The raw storage block is generated the same way from vanilla's raw iron block.

## 3. The drop question (decided: A1, with a blocklist and a yield setting)

In 1.12.2 tech packs, ore blocks drop themselves and the machines are built around that: a pulverizer, crusher or
enrichment chamber takes `ore<Name>` and gives two dusts (Mekanism up to five). If the ore drops a raw item that the
machines don't know, the player can only smelt it: one ingot. That's a nerf.

This already happens today with C&C's raw iron and gold: with `rawOreDrops` on, iron ore drops raw iron, and
Thermal's pulverizer, IE's crusher and Mekanism's chambers have no recipe for it. Whatever is chosen here should fix
raw iron, gold and copper too.

### Option A: ores drop raw items, and every machine gets raw-item recipes

As 1.17. Fortune works on the raw drop (vanilla's ore formula), so a player with Fortune gets more than before;
without Fortune, the same.

The raw item needs the machines' ore recipes. Two ways:

- **A1, ore dictionary alias.** Register each raw item under `raw<Name>` and also under the ore's own `ore<Name>`.
  Every machine that looks ores up by ore dictionary then takes the raw item exactly as it takes the ore, with no
  per-mod code: Thermal's pulverizer and induction smelter, IE's crusher and arc furnace, Mekanism's whole 2x to 5x
  chain, Ender IO's SAG mill, Actually Additions' crusher, IC2's macerator, Tinkers' smeltery (melts `ore*` to two
  ingots). Risk: a few mods treat every `ore*` entry as a placeable block (ore scanners, Mekanism's digital miner
  filters, some worldgen tools). Those skip non-blocks in the mods we checked, but not every mod.
- **A2, per-mod recipes.** Keep `raw<Name>` only, and add raw-item recipes through each machine's API (Thermal IMC,
  IE `CrusherRecipe`, Mekanism `RecipeHandler`, Ender IO's XML, ...), copying each ore recipe with the raw item in.
  Safe for scanners, but only the machines we write code for; a machine from a mod we didn't cover is a nerf again.

### Option B: ores keep dropping themselves; raw items only as extras

No drop change. Raw items and raw blocks exist (smelting, 9-to-1 blocks), but nothing drops them except where a mod
or a pack's recipes say so. Nothing in any pack changes, but nothing 1.17 happens either: it adds items no one sees.

### Option C: behind a setting

Option A or B chosen by a setting, `deepslate.moddedRawOreDrops`. Either way the items exist (`deepslate.moddedRawOres`
turns them off). The question is only the default.

### Recommendation

**Option C with Option A1 as the default: ores drop raw items, raw items carry both `raw<Name>` and `ore<Name>`.**

- It's what 1.17 does, which is the family's rule (closest to vanilla), and it's already what C&C does for iron and
  gold.
- A1 is the only way that covers every machine in a 200-mod pack, including ones we've never seen, and fixes raw
  iron, gold and copper in the same stroke.
- The setting gives packs a one-line way back to 1.12.2 drops if an `ore*`-scanning mod misbehaves; the
  `ore<Name>` alias also gets its own setting (`deepslate.rawOreOreNames`), so a pack can keep raw drops and use A2's
  narrower recipes instead.
- A2 recipes are added on top for the three machines whose recipes are keyed by item at load rather than looked up by
  ore dictionary at use (to be checked per machine while building: Thermal's pulverizer caches stacks at init), so the
  alias isn't the only path for the big three.

## 4. The blocklist: who reads `ore*` entries (`deepslate.rawOreOreNames`)

Checked 2026-11-29 in the jars' bytecode (the 1.12.2 versions below), for what each mod does with a plain item listed
under `oreTin`. The ore dictionary is one list for the whole game, so a mod ID in the setting turns the `ore<Name>`
names off for every raw ore while that mod is installed; an `ore<Name>` entry turns off that name only; `*` turns all
off. `raw<Name>` and `blockRaw<Name>` stay either way.

| Mod (version) | What it does with `ore*` entries | Raw item under `oreTin` |
| --- | --- | --- |
| Mekanism 9.8.3 | ore recipes 2x to 5x; Digital Miner filters keep ItemBlocks only; **Oredictionificator** converts any stack to the chosen stack of the same `ore`/`ingot`/`dust`/`nugget` name | **misbehaves**: raw tin -> tin ore block, mined again with Fortune: a duplication loop. No API to exclude an item. **Default blocklist.** |
| Thermal Foundation 2.6.7 | **Forge Lexicon** transmutes stacks sharing an `ore`/`ingot`/`dust`... name | same loop, but it has `LexiconManager.addBlacklistEntry`: raw ores are blacklisted there (`RawOreMachines.Thermal.lexicon`). Not on the list. |
| Thermal Expansion 5.5.7 | keys every recipe by its first valid ore name | raw tin's key *is* oreTin: full yield. Fixed by a wrapper on the Pulverizer's map (section 5). |
| Immersive Engineering 0.12-98 | crusher, arc furnace, hammer recipes; Excavator outputs the preferred stack of a name | beneficial; raw ores are moved last in each ore list so "the" ore of a name stays a block |
| NuclearCraft 2.19a, Tech Reborn 2.27.3, Ender IO 5.3.72, CoFH Core 4.6.6 (Smashing) | ore recipes from ore names | beneficial |
| JAOPCA 2.3.14 | finds materials from `ore`+`ingot` pairs | beneficial (no block calls) |
| UniDict 3.0.10 | unifies recipe outputs by mod rank | harmless in a normal pack (this mod ranks last) |
| Scannable 1.6.3, Ore Excavation 1.4.150, VeinMiner 0.38.2, JER 0.9.2, CoFH World 1.4.0, Galacticraft 4.0.7 | start from blocks in the world or block names | harmless |
| Botania (Orechid), Astral Sorcery (Mineralis, perks), Custom Ore Generation, Ore Stages | **place blocks by ore name** (not checked in a jar: none on disk) | risk of placing air or crashing. **Default blocklist**, as a precaution. |
| Tinkers' Construct, AE2, Thaumcraft 6, Actually Additions | melting/grinding by `ore` prefix (from memory) | beneficial; Actually Additions' Lens of the Miner believed to check ItemBlock (unverified) |

Default: `mekanism, botania, astralsorcery, customoregen, orestages`. So in a pack with Mekanism, raw ores have
`raw<Name>` only, and only the machines of section 5 take them; a machine outside that list does not. Ore lists are
also reordered (raw ores last) at post-init and load-complete, for code that takes "the first" stack of a name
(Mekanism's Combiner output is corrected the same way).

## 5. Machines (`deepslate.rawOreMachineYield`)

REDUCED (default) gives **two thirds** of what the machine gives for the ore block. That is exactly what current
Mekanism (10.x, 1.18+) does at every tier, read from its generated recipe data (1.20.x branch, `processing/<metal>/*/from_raw_ore.json`):

| Mekanism 10 | Ore | Raw ore | Ratio |
| --- | --- | --- | --- |
| Enriching (dust) | 1 -> 2 | 3 -> 4 | 2/3 |
| Purifying (clumps) | 1 -> 3 | 1 -> 2 | 2/3 |
| Injecting (shards) | 1 -> 4 | 3 -> 8 | 2/3 |
| Dissolution (dirty slurry) | 1 -> 1000 mB | 3 -> 2000 mB | 2/3 |

So one rule, two thirds in Mekanism's own batches, gives Mekanism's numbers exactly. With Fortune III's 2.2 raw ores per
ore block (1.17's ore formula) that is about 2.9 dust per ore block in a 2x machine, against 2 from the ore block.
FULL gives the ore's output.

Each recipe is the machine's own ore recipe with the raw ore in, found by the metal's ore block, so byproducts and
energy follow the machine's own numbers (byproduct chances times 2/3). Where the input takes a stack, the batch is the
smallest of 1 to 3 raw ores that gives a whole number (Mekanism's 3 -> 4). Where it can't and the machine has chance
outputs, the fraction is a chance with the same average (1 raw ore -> 1 dust and 33% another). Where it has neither, the
batch recipe comes first and a 1-raw-ore recipe (rounded down) after it for the odd ones. Recipes are added in post-init
and again at load-complete, by reflection (no compile-time dependency).

Checked on a server with Thermal Expansion 5.5.7.1, Mekanism 9.8.3.390, Immersive Engineering 0.12-98, NuclearCraft
2.19a, Tech Reborn 2.27.3.1084 and Ender IO 5.3.72 (selftest `rawmachines`, a jar built with `-Pselftest`): 18 metals,
every lookup finds the raw ore's own recipe at two thirds of the ore's, with the ore names on and off, and FULL.

| Machine | Ore | Raw ore (REDUCED) | How it wins over the ore recipe |
| --- | --- | --- | --- |
| Thermal Expansion Pulverizer | 1 -> 2 dust + 10% byproduct | 3 -> 4 dust + 20% byproduct | names off: its own key (raw is no Thermal prefix); names on: a wrapper on `PulverizerManager.recipeMap` answers for raw ores first, put back after each ID remap (world load) |
| Mekanism Enrichment Chamber | 1 -> 2 dust | 3 -> 4 dust | exact-item map: the raw ore's own key |
| Mekanism Purification Chamber | 1 -> 3 clumps | 1 -> 2 clumps | same |
| Mekanism Chemical Injection Chamber | 1 -> 4 shards | 3 -> 8 shards | same |
| Mekanism Chemical Dissolution Chamber | 1 -> 1000 mB slurry | 3 -> 2000 mB | same |
| Immersive Engineering Crusher | 1 -> 2 dust + byproducts | 1 -> 1 dust + 33% dust + byproducts at 2/3 chance | first in `CrusherRecipe.recipeList` |
| Immersive Engineering Arc Furnace | 1 -> 2 ingots + slag | 3 -> 4 ingots, 1 -> 1 ingot | first in `ArcFurnaceRecipe.recipeList` |
| NuclearCraft Manufactory | 1 -> 2 dust | 3 -> 4 dust | appended, cache rebuilt: the last recipe for an item wins |
| NuclearCraft Melter | 1 -> 360 mB | 1 -> 240 mB | same |
| Tech Reborn Grinder | 1 -> 2 dust | 3 -> 4 dust, 1 -> 1 dust | first in its recipe queue |
| Tech Reborn Industrial Grinder | 1 + fluid -> 2 dust + small dusts | 3 + 2x fluid -> 4 dust + byproducts at 2/3 (rounded down) | first in `RecipeHandler.recipeList`, matched by item only |
| Ender IO SAG Mill | 1 -> 2 dust + byproducts | 1 -> 1 dust + 33% dust + byproducts at 2/3 chance | first in its recipe list |

FULL copies the ore recipe unchanged for the raw ore where the ore names are off; with them on, the ore recipe already
matches. Not covered (full yield through the ore names when they are on, nothing but the furnace when they are off):
Thermal's Induction Smelter and the rest of its machines, Tinkers' Construct's smeltery, AE2's grindstone, Actually
Additions' crusher, IC2's macerator and any other mod's machine. Thermal Expansion builds its recipes in its own
post-init, so most of its raw ore recipes are added at load-complete, after JEI may have read them: they work in the
machine, and may be missing from JEI's Pulverizer page.

## 6. Art shipped

Files in `assets/cavesandcliffsbackport/textures/item/raw_ores/<1.12 modid>/`, converted to 8-bit RGBA, each folder
with its license; credited in `mcmod.info` (`mod_credits`) and the CurseForge description.

| Folder (1.12.2 mod ID) | Textures | From (commit) | License file |
| --- | --- | --- | --- |
| `mekanism` | raw_osmium, raw_tin | mekanism/Mekanism 1.20.x @96c7362 | `LICENSE-mekanism.txt` (MIT) |
| `techreborn` | raw_tin, raw_lead, raw_silver, raw_iridium | TechReborn/TechReborn 26.3 @ba52743 | `LICENSE-techreborn.txt` (MIT) |
| `galacticraftcore` | raw_aluminum, raw_tin | TeamGalacticraft/Galacticraft main @6f2620e | `LICENSE-galacticraft.txt` (MIT) |
| `iceandfire` | raw_silver | AlexModGuy/Ice_and_Fire 1.20 @0526aad | `LICENSE-iceandfire.txt` (LGPL-3.0) + `LICENSE-gpl-3.0.txt` |
| `forestry` | raw_tin | thedarkcolour/ForestryCE 1.21.1 @85800f8 | `LICENSE-forestry.txt` (LGPL-3.0 and GPL-3.0) |

A licensed texture is used only when that mod's ore is one that drops the raw ore in the game, in the order
Mekanism, Tech Reborn, Forestry, Galacticraft, Ice and Fire. Everything else is generated (section 2), including
NuclearCraft's metals: Neoteric's MIT raw textures may come from the original NuclearCraft artists (its CREDITS), which
was not checked.

## 7. Settings

| Setting | Default | Meaning |
| --- | --- | --- |
| `deepslate.moddedRawOres` | true | the items, blocks, drops and recipes (restart) |
| `deepslate.moddedRawOreDrops` | true | other mods' metal ores drop their raw ore (Fortune; Silk Touch keeps the ore) |
| `deepslate.moddedRawOresExtra` | empty | more metals by ore dictionary name (restart) |
| `deepslate.rawOreOreNames` | mekanism, botania, astralsorcery, customoregen, orestages | section 4 (restart) |
| `deepslate.rawOreMachineYield` | REDUCED | section 5 (restart) |

The modded-ores report (`config/cavesandcliffsbackport-modded-ores.txt`) lists each raw ore, the mods whose ores drop
it, its ore names and every machine that got recipes.

