#!/bin/sh
# /locate biome for every 1.18 biome (LocateBiomesSelfTest): a new Caves & Cliffs world on seed 650 (where the bug was
# found: 1.2.1's search took old-growth taigas for meadows and never found the meadow at -440, -150), then
# `gradlew runServer -Pselftest=locatebiomes`. Puts level-type and level-seed back afterwards.
#   sh tools/terrain/locate-biomes.sh [seed, default 650]
set -e
root="$(cd "$(dirname "$0")/../.." && pwd)"
props="$root/eclipse/server.properties"
level="$(sed -n 's/^level-name=//p' "$props")"
oldseed="$(sed -n 's/^level-seed=//p' "$props")"
rm -rf "$root/eclipse/${level:-world}"
sed -i 's/^level-type=.*/level-type=cavesandcliffs/' "$props"
sed -i "s/^level-seed=.*/level-seed=${1:-650}/" "$props"
status=0
(cd "$root" && ./gradlew runServer -Pselftest=locatebiomes) || status=$?
sed -i 's/^level-type=.*/level-type=DEFAULT/' "$props"
sed -i "s/^level-seed=.*/level-seed=$oldseed/" "$props"
rm -rf "$root/eclipse/${level:-world}"
tail -3 "$root/eclipse/selftest-report.txt" 2>/dev/null || true
exit $status
