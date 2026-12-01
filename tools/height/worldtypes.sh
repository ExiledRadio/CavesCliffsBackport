#!/bin/sh
# A vanilla world type in height.otherWorldTypes (HybridSelfTest's hybridnew and hybridreload, on the dev server): a new
# world of that type runs from y -64 to 319, its own terrain from y 0 up, 1.18's below.
#   sh tools/height/worldtypes.sh [level-type, default largeBiomes]
# The list and level-type are put back afterwards (RTG, OTG; DEFAULT). hybrid.sh runs the same phases with RTG or OTG
# on a real server.
set -u
type="${1:-largeBiomes}"
root="$(cd "$(dirname "$0")/../.." && pwd)"
props="$root/eclipse/server.properties"
cfg="$root/eclipse/config/cavesandcliffsbackport.cfg"
level="$(sed -n 's/^level-name=//p' "$props")"
rm -rf "$root/eclipse/${level:-world}"
cfgw="$cfg"
command -v cygpath >/dev/null 2>&1 && cfgw="$(cygpath -w "$cfg")"
sed -i "s/^level-type=.*/level-type=$type/" "$props"
python -I "$root/tools/height/set_list.py" "$cfgw" otherWorldTypes "RTG,OTG,$type"
status=0
mkdir -p "$root/build"
for phase in hybridnew hybridreload; do
    rm -f "$root/eclipse/selftest-report.txt"
    (cd "$root" && ./gradlew runServer -Pselftest="$phase" -PccbDeployDir= > "$root/build/selftest-$phase-$type.log" 2>&1) || status=1
    if [ -f "$root/eclipse/selftest-report.txt" ]; then
        cp "$root/eclipse/selftest-report.txt" "$root/eclipse/selftest-report-$phase-$type.txt"
        tail -1 "$root/eclipse/selftest-report.txt"
        grep -q "fail=0$" "$root/eclipse/selftest-report.txt" || status=1
    else
        echo "$phase: no report (see build/selftest-$phase-$type.log)"
        status=1
    fi
done
python -I "$root/tools/height/set_list.py" "$cfgw" otherWorldTypes "RTG,OTG"
sed -i 's/^level-type=.*/level-type=DEFAULT/' "$props"
exit $status
