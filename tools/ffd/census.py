"""Block census of a 1.12.2 world's overworld region files (tools/ffd, docs/FFD_WORLDS.md).

  python -I tools/ffd/census.py <world dir> <out.json> [mapping.txt]

Reads level.dat's FML block table, every chunk in region/*.mca, vanilla's Sections and cavesandcliffsbackport:Sections.
Writes counts per block name:meta in three bands (below 0, 0-255, above 255), tile entities and entities by id, the
chunk-level keys seen, and a per-chunk digest of every block (name:meta per position) for compare.py.
"""
import io
import json
import os
import re
import struct
import sys
import zlib

import nbtlib

OURS = "cavesandcliffsbackport:Sections"


def registry(world):
    data = nbtlib.load(os.path.join(world, "level.dat"))
    ids = {}
    for e in data["FML"]["Registries"]["minecraft:blocks"]["ids"]:
        ids[int(e["V"])] = str(e["K"])
    return ids, str(data["Data"]["generatorName"])


def chunks(region_dir):
    for name in sorted(os.listdir(region_dir)):
        m = re.match(r"r\.(-?\d+)\.(-?\d+)\.mca$", name)
        if not m:
            continue
        with open(os.path.join(region_dir, name), "rb") as f:
            data = f.read()
        if len(data) < 8192:
            continue
        for i in range(1024):
            loc = struct.unpack(">I", data[i * 4:i * 4 + 4])[0]
            if loc == 0:
                continue
            off = (loc >> 8) * 4096
            length = struct.unpack(">I", data[off:off + 4])[0]
            kind = data[off + 4]
            raw = data[off + 5:off + 4 + length]
            raw = zlib.decompress(raw) if kind == 2 else __import__("gzip").decompress(raw)
            yield nbtlib.File.parse(io.BytesIO(raw))


def nibble(arr, i):
    b = arr[i >> 1] & 0xFF
    return (b >> 4) if i & 1 else (b & 15)


def section_blocks(sec, ids):
    blocks = bytes(int(x) & 0xFF for x in sec["Blocks"])
    data = [int(x) & 0xFF for x in sec["Data"]]
    add = [int(x) & 0xFF for x in sec["Add"]] if "Add" in sec else None
    out = []
    for i in range(4096):
        bid = blocks[i] | ((nibble(add, i) << 8) if add else 0)
        meta = nibble(data, i)
        out.append(ids.get(bid, "?%d" % bid) + ":" + str(meta) if bid else "minecraft:air:0")
    return out


def main():
    world, dest = sys.argv[1], sys.argv[2]
    ids, gen = registry(world)
    bands = {"below0": {}, "0-255": {}, "above255": {}}
    tiles, ents, keys, digest = {}, {}, {}, {}
    nchunks = populated = 0
    for root in chunks(os.path.join(world, "region")):
        level = root["Level"]
        nchunks += 1
        populated += int(level.get("TerrainPopulated", 0))
        for k in level.keys():
            keys[k] = keys.get(k, 0) + 1
        cx, cz = int(level["xPos"]), int(level["zPos"])
        secs = list(level.get("Sections", [])) + list(level.get(OURS, []))
        per = {}
        for sec in secs:
            y = int(sec["Y"])
            if y > 127:
                y -= 256
            blocks = section_blocks(sec, ids)
            band = "below0" if y < 0 else ("above255" if y > 15 else "0-255")
            for b in blocks:
                bands[band][b] = bands[band].get(b, 0) + 1
            per[y] = blocks
        digest["%d,%d" % (cx, cz)] = {str(y): "|".join(v) for y, v in per.items()} if len(sys.argv) > 3 else None
        for te in level.get("TileEntities", []):
            t = str(te["id"])
            tiles[t] = tiles.get(t, 0) + 1
        for e in level.get("Entities", []):
            t = str(e["id"])
            ents[t] = ents.get(t, 0) + 1
    out = {"world": world, "generator": gen, "chunks": nchunks, "populated": populated, "keys": keys,
           "bands": bands, "tiles": tiles, "entities": ents}
    with open(dest, "w", encoding="utf-8") as f:
        json.dump(out, f, indent=1, sort_keys=True)
    if len(sys.argv) > 3:
        with open(dest + ".digest", "w", encoding="utf-8") as f:
            json.dump(digest, f)
    tot = {b: sum(v.values()) for b, v in bands.items()}
    print(gen, nchunks, "chunks,", populated, "populated;", tot)


if __name__ == "__main__":
    main()
