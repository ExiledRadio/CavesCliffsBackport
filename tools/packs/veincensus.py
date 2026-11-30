"""veincensus.py <world dir> [radius_chunks]: the modded ore veins' census (height.moddedOreVeins). Counts, over every
populated chunk (or those within radius_chunks of 0,0), the blocks a vein is made of: this mod's raw ore blocks
(raw_*_block, which nothing but the veins generates), other mods' ores and their deepslate forms (deepslate/*), granite
and tuff; per state, its total, blocks per chunk and the y range. Reads vanilla's Sections and Caves & Cliffs Backport's
"cavesandcliffsbackport:Sections" (signed Y).

veincensus.py --compare <world a> <world b> [radius_chunks]: the same for two worlds side by side (a vein world and
the same seed with the veins off)."""
import glob
import gzip
import os
import struct
import sys
import zlib
from collections import defaultdict

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scan  # noqa: E402

OURS = "cavesandcliffsbackport"


def wanted_name(name):
    ns, path = name.split(":", 1)
    if ns == OURS:
        return (path.startswith("raw_") and path.endswith("_block")) or path.startswith("deepslate/") or path == "tuff"
    if name == "minecraft:stone":
        return True
    return "ore" in path and ns != "minecraft"


def census(world, radius):
    level = scan.read_root(gzip.open(os.path.join(world, "level.dat")).read())
    ids = {e["V"]: e["K"] for e in level["FML"]["Registries"]["minecraft:blocks"]["ids"]}
    wanted = {i: n for i, n in ids.items() if wanted_name(n)}
    lookup = np.zeros(4096, dtype=bool)
    for i in wanted:
        lookup[i] = True
    counts = defaultdict(lambda: defaultdict(int))
    chunks = 0
    for rf in glob.glob(os.path.join(world, "region", "r.*.mca")):
        with open(rf, "rb") as f:
            raw = f.read()
        if len(raw) < 8192:
            continue
        for i in range(1024):
            off = struct.unpack(">I", raw[i * 4:i * 4 + 4])[0]
            if off == 0:
                continue
            sec = (off >> 8) * 4096
            ln = struct.unpack(">I", raw[sec:sec + 4])[0]
            comp = raw[sec + 4]
            data = raw[sec + 5:sec + 4 + ln]
            data = zlib.decompress(data) if comp == 2 else gzip.decompress(data)
            lv = scan.read_root(data)["Level"]
            if radius is not None and (abs(lv["xPos"]) > radius or abs(lv["zPos"]) > radius):
                continue
            if not lv.get("TerrainPopulated"):
                continue
            chunks += 1
            for s in list(lv.get("Sections", [])) + list(lv.get("cavesandcliffsbackport:Sections", [])):
                bl = np.frombuffer(s["Blocks"], dtype=np.uint8).astype(np.uint16)
                if "Add" in s:
                    a = np.frombuffer(s["Add"], dtype=np.uint8)
                    add = np.empty(4096, dtype=np.uint16)
                    add[0::2] = a & 15
                    add[1::2] = a >> 4
                    bl = bl | (add << 8)
                hit = np.nonzero(lookup[bl])[0]
                if hit.size == 0:
                    continue
                d = np.frombuffer(s["Data"], dtype=np.uint8)
                meta = np.empty(4096, dtype=np.uint16)
                meta[0::2] = d & 15
                meta[1::2] = d >> 4
                key = (bl[hit].astype(np.int64) << 4 | meta[hit]) << 12 | (hit >> 8) + (s["Y"] * 16 + 64)
                u, c = np.unique(key, return_counts=True)
                for k, n in zip(u.tolist(), c.tolist()):
                    y = (k & 4095) - 64
                    name = wanted[k >> 16]
                    m = (k >> 12) & 15
                    if name == "minecraft:stone":
                        if m != 1:
                            continue
                        label = "minecraft:granite"
                    elif name == OURS + ":tuff":
                        label = name
                    else:
                        label = "%s:%d" % (name, m)
                    counts[label][y] += n
    return chunks, counts


def summary(counts, label):
    c = counts.get(label, {})
    total = sum(c.values())
    if not total:
        return 0, None, None
    ys = [y for y, n in c.items() if n]
    return total, min(ys), max(ys)


def main():
    if sys.argv[1] == "--compare":
        worlds = sys.argv[2:4]
        radius = int(sys.argv[4]) if len(sys.argv) > 4 else None
    else:
        worlds = sys.argv[1:2]
        radius = int(sys.argv[2]) if len(sys.argv) > 2 else None
    results = [census(w, radius) for w in worlds]
    labels = sorted(set(k for _, c in results for k in c))
    head = "%-62s" % "state" + "".join("%-36s" % os.path.basename(w.rstrip("/\\")) for w in worlds)
    print(head)
    for label in labels:
        row = "%-62s" % label[:61]
        for chunks, counts in results:
            total, lo, hi = summary(counts, label)
            row += "%-36s" % ("%8d %7.2f/ch y %s..%s" % (total, total / max(chunks, 1), lo, hi) if total else "-")
        print(row)
    print("%-62s" % "chunks" + "".join("%-36s" % r[0] for r in results))


if __name__ == "__main__":
    main()
