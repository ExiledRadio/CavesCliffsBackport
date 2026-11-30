# Raw ores for other mods' ores

1.17 made iron, gold and copper ore drop raw iron, raw gold and raw copper. C&C already does this for vanilla's ores
(`deepslate.rawOreDrops`) and gives other mods' stone ores deepslate forms (stream O1, `ModdedOres`). This document
plans the same for other mods' metal ores: raw tin, raw lead, raw uranium and so on.

Status: **audit and design done; waiting on the drop decision (section 3) before building.**

## 1. Which ores

Raw ores are a metal thing in 1.17: gem ores (diamond, emerald, lapis) never got one. So a modded ore gets a raw item
when all of these hold:

- it is a confirmed ore of stream O1 (ore dictionary `ore<Name>`, or `deepslate.moddedOresInclude`), Overworld stone;
- it drops itself (an ore that already drops a gem, dust or crystal keeps its drops);
- there is an `ingot<Name>` in the ore dictionary for the same `<Name>`.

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

## 3. The drop question (decision needed)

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
