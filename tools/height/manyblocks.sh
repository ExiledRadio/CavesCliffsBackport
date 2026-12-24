#!/bin/sh
# The world upgrade's test (upgrade.sh) with block ids over 4095, on a real Forge server with release-style (SRG) jars:
#   sh tools/height/manyblocks.sh <server dir> <test build of this mod> <jars...>
# The mod jar is a test build (./gradlew build -Pselftest=ids, the self-tests inside); the jars are Backport Core 1.9
# with MixinBooter and Roughly Enough IDs, or Backport Core 2 alone (it has ids over 4095 itself). ManyBlocks registers
# 4200 blocks before the family's, so the test blocks and the family's own get ids over 4095. Three servers on one
# fresh Default world; the world is deleted first and after. BLOCKS=1 runs the same with ids below 4096, BLOCKS=0 without the blocks: the
# upgrade-dump.txt of the 4200 and the 1 run must be the same.
# PHASES="ffdsafety" TYPE=cavesandcliffs runs other self-tests the same way, one server each on the one world.
# <server dir> holds a Forge 1.12.2 server (forge-*.jar, minecraft_server.1.12.2.jar, libraries/, eula.txt,
# server.properties) whose mods/ and world "manyblocks" are replaced. A server that crashes stops the test.
set -u
dir=$1; mod=$2
shift 2
forge=$(ls "$dir"/forge-1.12.2-*.jar | head -n 1)
java=${JAVA:-java}
[ -x /e/MincraftModding/JDK8/bin/java.exe ] && java=${JAVA:-/e/MincraftModding/JDK8/bin/java}
props="$dir/server.properties"
for p in level-type=${TYPE:-DEFAULT} level-name=manyblocks; do
    grep -q "^${p%%=*}=" "$props" && sed -i "s/^${p%%=*}=.*/$p/" "$props" || echo "$p" >> "$props"
done
rm -rf "$dir/mods" "$dir/manyblocks" "$dir"/upgrade-*.bin "$dir"/upgrade-*.txt
mkdir -p "$dir/mods"
cp "$mod" "$@" "$dir/mods/"
status=0
for phase in ${PHASES:-upgrade1 upgrade2 upgrade3}; do
    rm -f "$dir/selftest-report.txt"
    (cd "$dir" && "$java" -Xmx3G -Dcavesandcliffsbackport.selftest=$phase \
        -Dcavesandcliffsbackport.manyblocks="${BLOCKS:-4200}" -jar "$(basename "$forge")" nogui \
        > "$phase.log" 2>&1 < /dev/null)
    echo "$phase: $(grep -o 'SELFTEST DONE.*' "$dir/$phase.log" | tail -1)"
    grep -E 'SELFTEST FAIL|MANYBLOCKS|UPGRADE BORDER|ArrayIndexOutOfBounds|Encountered an unexpected exception' "$dir/$phase.log" | cut -c1-400 | head -20
    if ! grep -q 'SELFTEST DONE.*fail=0' "$dir/$phase.log"; then
        status=1
        [ -f "$dir/selftest-report.txt" ] || { echo "$phase: the server stopped without a report"; break; }
    fi
done
rm -rf "$dir/manyblocks"
exit $status
