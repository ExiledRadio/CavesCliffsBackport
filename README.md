[![Backport Family](https://media.forgecdn.net/attachments/2272/93/github-banner-v3-png.png)](https://www.curseforge.com/minecraft/mc-mods/backport-core)

# Caves & Cliffs Backport

All of 1.17 and 1.18 Caves & Cliffs on Minecraft 1.12.2: the Caves & Cliffs world type with 1.18 terrain from y -64 to 319, deepslate, copper, amethyst, dripstone, lush caves, powder snow, candles, glow squid, axolotls, goats and 1.18's music. Seeds match 1.18.2.

## Install

1. Download `Backport-CavesAndCliffs-<version>.jar` from [Releases](https://github.com/ExiledRadio/CavesCliffsBackport/releases) and `Backport-Core-<version>.jar` (1.7.0 or newer) from [Backport Core's releases](https://github.com/ExiledRadio/BackportCore/releases).
2. Put both in your `mods` folder (Forge 1.12.2, 14.23.5.2847 or newer). Client and server both need them.
3. Create a world. New worlds are Caves & Cliffs worlds; pick Default under World Type for 1.12's terrain, and set `height.upgradeOldWorlds=false` to keep it (Default worlds are otherwise upgraded the next time they open).

Back up your worlds before adding it to one you play in.

## Works with

OptiFine HD U G5 (shaders included), Alfheim 1.6, Phosphor 0.2.6 and 0.2.7, Hesperus 0.2.9.1 to 0.2.9.3, Celeritas, Nothirium and VintageFix. With Cubic Chunks the world type is a cubic one, with the same terrain.

## Building

Needs Java 8. Put Backport Core's `-dev` jar in `deps/` (named `BackportCore-<core_version>-dev.jar`, see `gradle.properties`), then run `./gradlew build`. The jar is in `build/libs/`.

## Bugs

[Discord](https://discord.gg/kxQvMDJBTN)

Not affiliated with Mojang.
