#!/bin/bash
# rig.sh <tag> <cc-jar|none> [seed] [radius-chunks]
#
# Mowzie's Mobs Frostmaw / Barakoa village census. Pregenerates a square of chunks (default seed 1234, radius 150 =
# 300 x 300 chunks, about 19 minutes) on the dedicated server in G:/VBPTest/mowzie/server, then lists every
# Frostmaw/Barako candidate chunk with its biome, Mowzie's 0.8 chance roll, the ground and whether the boss is there.
# Every candidate is accounted for as "roll" (Mowzie's own chance), "above100"/"below50" (outside the shipped height
# window), "noground" or "expected"; an "expected ... no" row is a placement C&C still loses.
#
# Rig layout: G:/VBPTest/mowzie/jars holds the jars named below, server/ a Forge 2847 server. Pass "none" for a 1.12
# baseline. Results: G:/VBPTest/mowzie/world-<tag>, out-<tag>.log, bosses-<tag>.txt.
#
# Seed 1234, radius 150: baseline 16 Frostmaw spots, 4 lost to the roll, 12 Frostmaws; C&C 1.2.1 14 spots
# (1.18 biome layout), 3 lost to the roll, 11 Frostmaws; 22 Barako spots, 7 lost to the roll, 15 villages.
set -e
RIG=G:/VBPTest/mowzie
HERE="$(cd "$(dirname "$0")" && pwd -W 2>/dev/null || pwd)"
tag=$1; cc=$2; seed=${3:-1234}; radius=${4:-150}
jars="!mixinbooter-12.5.jar,Chunk Pregenerator-V1.12-2.5.1.jar,llibrary-1.7.20-1.12.2.jar,mowziesmobs_1.12.2_1.5.8.jar"
if [ "$cc" != "none" ]; then
    cp "$cc" "$RIG/jars/CavesAndCliffsBackport-rig.jar"
    jars="$jars,fluidlogged-api-485654-8445863.jar,BackportCore-1.5.0.jar,CavesAndCliffsBackport-rig.jar"
fi
python -I "$HERE/drive.py" "$tag" "$jars" "$seed" "$radius"
python -I "$HERE/bosscheck.py" "$RIG/world-$tag" "$seed" $((radius * 16)) | tee "$RIG/bosses-$tag.txt"
