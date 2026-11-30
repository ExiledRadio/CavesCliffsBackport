"""Checks a converted Farmer's Future Delight world block for block against the world before (docs/FFD_WORLDS.md).

  python -I tools/ffd/compare.py <FFD world before> <converted world> <mapping.txt> <family registry dump>

Every block of every chunk both worlds hold, in all 24 sections, must be what mapping.txt says (an FFD block: its
first target installed in the converted world; another block at a meta it does not use, FFD's waterlogged form:
the dry state; anything else: unchanged). Prints the counts, every kind of
difference, and the chunks the converted world dropped (FFD's unpopulated ones) or lacks.
"""
import io
import os
import re
import struct
import sys
import zlib
from collections import Counter

import nbtlib
import numpy as np

OURS = "cavesandcliffsbackport:Sections"


def table(world):
    data = nbtlib.load(os.path.join(world, "level.dat"))
    ids = {}
    for e in data["FML"]["Registries"]["minecraft:blocks"]["ids"]:
        ids[str(e["K"])] = int(e["V"])
    return ids


def region_chunks(world):
    d = os.path.join(world, "region")
    out = {}
    for name in os.listdir(d):
        if not re.match(r"r\.-?\d+\.-?\d+\.mca$", name):
            continue
        with open(os.path.join(d, name), "rb") as f:
            data = f.read()
        if len(data) < 8192:
            continue
        for i in range(1024):
            loc = struct.unpack(">I", data[i * 4:i * 4 + 4])[0]
            if loc == 0:
                continue
            off = (loc >> 8) * 4096
            length = struct.unpack(">I", data[off:off + 4])[0]
            raw = zlib.decompress(data[off + 5:off + 4 + length])
            root = nbtlib.File.parse(io.BytesIO(raw))
            lv = root["Level"]
            out[(int(lv["xPos"]), int(lv["zPos"]))] = lv
    return out


def states(sec):
    """4096 states (id << 4 | meta) of one section."""
    blocks = np.frombuffer(bytes(int(x) & 0xFF for x in sec["Blocks"]), dtype=np.uint8).astype(np.int32)
    data = np.frombuffer(bytes(int(x) & 0xFF for x in sec["Data"]), dtype=np.uint8)
    meta = np.empty(4096, dtype=np.int32)
    meta[0::2] = data & 15
    meta[1::2] = data >> 4
    if "Add" in sec:
        add = np.frombuffer(bytes(int(x) & 0xFF for x in sec["Add"]), dtype=np.uint8)
        hi = np.empty(4096, dtype=np.int32)
        hi[0::2] = add & 15
        hi[1::2] = add >> 4
        blocks = blocks | (hi << 8)
    return blocks << 4 | meta


def sections(level):
    out = {}
    for key in ("Sections", OURS):
        for sec in level.get(key, []):
            y = int(sec["Y"])
            out[y - 256 if y > 127 else y] = states(sec)
    return out


def unused_metas(dump):
    """Block -> {unused meta: the dry meta FFD's waterlogged form there stands for}, from a RegDump file."""
    canon = {}
    with open(dump, encoding="utf-8") as f:
        for line in f:
            p = line.rstrip("\n").split("\t")
            if p[0] != "B" or p[3].startswith("ERR"):
                continue
            m = re.search(r" \(=(\d+)\)$", p[3])
            canon.setdefault(p[1], {})[int(p[2])] = int(m.group(1)) if m else int(p[2])
    out = {}
    for name, metas in canon.items():
        dry = []
        for m in range(16):
            c = metas.get(m, 0)
            if c not in dry:
                dry.append(c)
        free = [m for m in range(16) if m not in dry]
        dec = {}
        for m in range(16):
            if metas.get(m, m) != m:
                i = free.index(m) if m in free else -1
                dec[m] = dry[i] if 0 <= i < len(dry) and len(free) >= len(dry) else metas[m]
        out[name] = dec
    return out


def main():
    before, after, mapping, dump = sys.argv[1:5]
    unused = unused_metas(dump)
    old_ids, new_ids = table(before), table(after)
    old_name = {v: k for k, v in old_ids.items()}
    new_name = {v: k for k, v in new_ids.items()}
    targets = {}
    with open(mapping, encoding="utf-8") as f:
        for line in f:
            p = line.split()
            if p and p[0] == "B" and (p[1], int(p[2])) not in targets and p[3] in new_ids:
                targets[(p[1], int(p[2]))] = new_ids[p[3]] << 4 | int(p[4])
    # Expected new state for every old state.
    expect = np.full(4096 << 4, -1, dtype=np.int64)
    for name, oid in old_ids.items():
        for meta in range(16):
            if name.startswith("farmers_future_delight:"):
                expect[oid << 4 | meta] = targets.get((name, meta), 0)
            elif name in new_ids:
                expect[oid << 4 | meta] = new_ids[name] << 4 | unused.get(name, {}).get(meta, meta)
    a, b = region_chunks(before), region_chunks(after)
    diffs = Counter()
    total = same = 0
    missing = [k for k in a if k not in b]
    unpopulated_missing = [k for k in missing if int(a[k].get("TerrainPopulated", 0)) == 0]
    bands = Counter()
    for key, lv in a.items():
        # FFD's never-populated chunks are dropped and made again by our terrain: nothing of theirs to keep.
        if key not in b or int(lv.get("TerrainPopulated", 0)) == 0:
            continue
        sa, sb = sections(lv), sections(b[key])
        for y in sorted(set(sa) | set(sb)):
            old = sa.get(y, np.zeros(4096, dtype=np.int32))
            new = sb.get(y, np.zeros(4096, dtype=np.int32))
            want = expect[old]
            want = np.where(want < 0, old, want)
            # Air stays air whatever its meta.
            ok = (want == new) | (((want >> 4) == 0) & ((new >> 4) == 0))
            n = int(ok.sum())
            total += 4096
            same += n
            band = "below0" if y < 0 else ("above255" if y > 15 else "0-255")
            bands[band] += 4096
            if n < 4096:
                for w, h, o in zip(want[~ok], new[~ok], old[~ok]):
                    diffs[("%s:%d" % (old_name.get(int(o) >> 4, "?"), o & 15),
                           "%s:%d" % (new_name.get(int(w) >> 4, "?"), w & 15),
                           "%s:%d" % (new_name.get(int(h) >> 4, "?"), h & 15))] += 1
    print("chunks before", len(a), "after", len(b), "missing after", len(missing),
          "(of them never populated:", len(unpopulated_missing), ")")
    print("blocks compared", total, "as expected", same, "different", total - same, dict(bands))
    for (o, w, h), n in diffs.most_common(40):
        print("  %8d  was %s  expected %s  got %s" % (n, o, w, h))


if __name__ == "__main__":
    main()
