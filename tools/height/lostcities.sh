#!/bin/sh
# The Lost Cities on the 1.18 terrain (LostCitiesSelfTest), on a real dedicated Forge server with Lost Cities 2.0.22:
#   1. fresh lc_cavescliffs world, lcworld: extended, cities built over the 1.18 chunks; hashes to lc-area.bin
#   2. fresh cavesandcliffs world of the same seed, lcplain: the same chunks match below y 0, and at every height
#      where Lost Cities built nothing
# Plain lostcities worlds (Lost Cities' own terrain from y 0 up, 1.18's below) are hybrid worlds:
#   tools/height/hybrid.sh <server dir> lostcities <jar>...
#
# Usage: tools/height/lostcities.sh <server dir> <jar>...
# The jars go in mods/ beside what is in <server dir>/mods-base (Lost Cities, Backport Core, Fluidlogged API). Build
# this mod's jar with the tests in first:
#   ./gradlew build -Pselftest=lcworld -PdeployDir=     (then rebuild the release jar without -Pselftest)
# Reports: <server dir>/selftest-report-<phase>.txt. Exit 0 when both phases have fail=0.
set -u
if [ $# -lt 2 ]; then
    echo "usage: $0 <server dir> <jar>..." >&2
    exit 2
fi
dir=$1
shift
forge=$(ls "$dir"/forge-1.12.2-*.jar 2>/dev/null | head -n 1)
[ -n "$forge" ] || { echo "no forge-1.12.2-*.jar in $dir" >&2; exit 2; }
java=${JAVA:-java}
[ -x /e/MincraftModding/JDK8/bin/java.exe ] && java=${JAVA:-/e/MincraftModding/JDK8/bin/java}

rm -rf "$dir/mods"
mkdir -p "$dir/mods"
cp -r "$dir/mods-base/." "$dir/mods/"
for jar in "$@"; do
    cp "$jar" "$dir/mods/"
done
status=0

run() {
    phase=$1
    type=$2
    # A fresh world each time (a reused one gives false failures).
    rm -rf "$dir/world-$phase" "$dir/selftest-report.txt"
    sed -i "s/^level-type=.*/level-type=$type/; s/^level-name=.*/level-name=world-$phase/" "$dir/server.properties"
    log="$dir/lostcities-$phase.log"
    (cd "$dir" && "$java" -Xmx4G -Dfml.queryResult=confirm ${JVM_ARGS:-} -Dcavesandcliffsbackport.selftest="$phase" \
        -jar "$(basename "$forge")" nogui < /dev/null > "$log" 2>&1) &
    pid=$!
    n=0
    while kill -0 $pid 2>/dev/null; do
        sleep 5
        n=$((n + 1))
        if [ $n -gt 180 ]; then
            echo "$phase: still running after 15 minutes, stopping it (pid $pid)"
            kill $pid
            break
        fi
    done
    wait $pid 2>/dev/null
    if [ -f "$dir/selftest-report.txt" ]; then
        cp "$dir/selftest-report.txt" "$dir/selftest-report-$phase.txt"
        tail -1 "$dir/selftest-report.txt"
        grep -q "fail=0$" "$dir/selftest-report.txt" || status=1
    else
        echo "$phase: no report (see $log)"
        status=1
    fi
}

run lcworld lc_cavescliffs
run lcplain cavesandcliffs
exit $status
