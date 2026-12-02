#!/bin/sh
# Other dimensions from y -64 to 319 (height.dimensions, HeightDimensionsSelfTest) on the dev server, two servers on one
# Default world:
#   1. heightdims1: the list -1, 1, 1801, 1802 (and Twilight Forest's 7 when its jar is in eclipse/mods)
#   2. heightdims2: the list emptied; what was made extended stays extended, its blocks came back from disk
# The list is put back to empty afterwards, and level-type to DEFAULT. height.upgradeOldWorlds is off for the second
# run (the 0-255 overworld would be upgraded as it opens) and back on afterwards.
#   sh tools/height/dimensions.sh
set -u
root="$(cd "$(dirname "$0")/../.." && pwd)"
props="$root/eclipse/server.properties"
cfg="$root/eclipse/config/cavesandcliffsbackport.cfg"
level="$(sed -n 's/^level-name=//p' "$props")"
rm -rf "$root/eclipse/${level:-world}"
sed -i 's/^level-type=.*/level-type=DEFAULT/' "$props"
list="-1,1,1801,1802"
if ls "$root"/eclipse/mods/twilightforest-*.jar >/dev/null 2>&1; then
    list="$list,7"
fi
cfgw="$cfg"
command -v cygpath >/dev/null 2>&1 && cfgw="$(cygpath -w "$cfg")"
status=0
run() {
    rm -f "$root/eclipse/selftest-report.txt"
    (cd "$root" && ./gradlew runServer -Pselftest="$1" -PccbDeployDir= > "$root/build/selftest-$1.log" 2>&1) || status=1
    if [ -f "$root/eclipse/selftest-report.txt" ]; then
        cp "$root/eclipse/selftest-report.txt" "$root/eclipse/selftest-report-$1.txt"
        tail -1 "$root/eclipse/selftest-report.txt"
        grep -q "fail=0$" "$root/eclipse/selftest-report.txt" || status=1
    else
        echo "$1: no report (see build/selftest-$1.log)"
        status=1
    fi
}
mkdir -p "$root/build"
python -I "$root/tools/height/set_list.py" "$cfgw" dimensions "$list"
run heightdims1
python -I "$root/tools/height/set_list.py" "$cfgw" dimensions ""
sed -i 's/B:upgradeOldWorlds=true/B:upgradeOldWorlds=false/' "$cfg"
run heightdims2
sed -i 's/B:upgradeOldWorlds=false/B:upgradeOldWorlds=true/' "$cfg"
exit $status
