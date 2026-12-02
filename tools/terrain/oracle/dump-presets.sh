#!/bin/sh
# Vanilla 1.18.2 oracles for the Large Biomes and Amplified presets (C&C Customize screen).
# Run from E:/MincraftModding/Workspaces/MC1182Reference: sh dump-presets.sh large_biomes amplified
J="/c/Program Files/Java/jdk-17/bin/java"
for p in "$@"; do
  out=oracle-out-$p
  mkdir -p $out
  echo "== $p terrain"; "$J" -Dpreset=$p @vanilla.args oracle.Oracle1182Terrain $out 4000 3 28
  echo "== $p fill"; "$J" -Dpreset=$p @vanilla.args net.minecraft.world.level.levelgen.VanillaFillDump $out 20 700
  echo "== $p biomes"; "$J" -Dpreset=$p @vanilla.args net.minecraft.world.level.levelgen.VanillaBiomeDump $out 24 400 1024
  echo "== $p surface"; "$J" -Dpreset=$p @vanilla.args net.minecraft.world.level.levelgen.VanillaSurfaceDump $out 12 200 4
  echo "== $p done"
done
