#!/bin/sh
# Data packs' structures in the 1.18 terrain (StructureOrderSelfTest): built before their chunk's trees, whole across a
# restart, with their chests, water and item frames. A new Caves & Cliffs world, two servers on it.
#   sh tools/terrain/structure_order.sh [gradle arguments]
set -e
root="$(cd "$(dirname "$0")/../.." && pwd)"
props="$root/eclipse/server.properties"
level="$(sed -n 's/^level-name=//p' "$props" | tr -d '\r')"
world="$root/eclipse/${level:-world}"
pack="$root/eclipse/config/backportcore/datapacks/structure_order"
python -I "$root/tools/terrain/structure_order_pack.py" "$pack"
sed -i 's/^level-type=.*/level-type=cavesandcliffs/' "$props"
rm -rf "$world"
status=0
run() {
    phase="$1"
    shift
    (cd "$root" && ./gradlew runServer --offline -Pselftest="$phase" "$@") || status=$?
    cat "$root/eclipse/selftest-report.txt" 2>/dev/null || true
}
run structorder1 "$@"
run structorder2 "$@"
sed -i 's/^level-type=.*/level-type=DEFAULT/' "$props"
rm -rf "$world" "$pack"
exit $status
