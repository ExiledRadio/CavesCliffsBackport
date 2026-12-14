"""Writes the data pack StructureOrderSelfTest builds: a hollow brick hut in every fourth chunk or so, with a chest a rule
gives its loot, a slab with water in it and an item frame. No log, leaf or plant of its own. A legacy element, whose air
leaves what is there: trees that grew first would stay in it.

python -I tools/terrain/structure_order_pack.py <pack folder>
"""
import gzip
import io
import json
import os
import struct
import sys

NS = "ccst_order"




def text(out, s):
    b = s.encode("utf-8")
    out.write(struct.pack(">H", len(b)) + b)


def tag(v):
    return 10 if isinstance(v, dict) else 9 if isinstance(v, list) else 8 if isinstance(v, str) else 6 if isinstance(v, float) else 3


def payload(out, v):
    t = tag(v)
    if t == 10:
        for k, x in v.items():
            out.write(bytes([tag(x)]))
            text(out, k)
            payload(out, x)
        out.write(b"\x00")
    elif t == 9:
        out.write(bytes([tag(v[0]) if v else 10]) + struct.pack(">i", len(v)))
        for x in v:
            payload(out, x)
    elif t == 8:
        text(out, v)
    elif t == 6:
        out.write(struct.pack(">d", v))
    else:
        out.write(struct.pack(">i", v))


def main():
    root = sys.argv[1]
    data = os.path.join(root, "data", NS)
    palette = [{"Name": "minecraft:bricks"}, {"Name": "minecraft:air"}, {"Name": "minecraft:chest", "Properties": {"facing": "north"}},
               {"Name": "minecraft:oak_slab", "Properties": {"type": "bottom", "waterlogged": "true"}}]
    blocks = []
    for x in range(9):
        for y in range(7):
            for z in range(9):
                shell = x in (0, 8) or y in (0, 6) or z in (0, 8)
                b = {"pos": [x, y, z], "state": 0 if shell else 1}
                if (x, y, z) == (4, 1, 4):
                    b = {"pos": [x, y, z], "state": 2, "nbt": {"id": "minecraft:chest"}}
                elif (x, y, z) == (2, 1, 2):
                    b["state"] = 3
                blocks.append(b)
    frame = {"pos": [4.5, 2.5, 1.03], "blockPos": [4, 2, 1], "nbt": {"id": "minecraft:item_frame", "Facing": 3}}
    template = {"DataVersion": 4671, "size": [9, 7, 9], "palette": palette, "blocks": blocks, "entities": [frame]}
    buf = io.BytesIO()
    buf.write(b"\x0a")
    text(buf, "")
    payload(buf, template)
    files = {
        "structure/hut.nbt": gzip.compress(buf.getvalue(), mtime=0),
        "worldgen/template_pool/hut.json": {"fallback": "minecraft:empty", "elements": [{"weight": 1, "element": {
            "element_type": "minecraft:legacy_single_pool_element", "location": NS + ":hut", "projection": "rigid", "processors": {"processors": [
                {"processor_type": "minecraft:rule", "rules": [{
                    "input_predicate": {"predicate_type": "minecraft:block_match", "block": "minecraft:chest"},
                    "location_predicate": {"predicate_type": "minecraft:always_true"},
                    "output_state": {"Name": "minecraft:chest", "Properties": {"facing": "north"}},
                    "block_entity_modifier": {"type": "minecraft:append_loot", "loot_table": "minecraft:chests/simple_dungeon"}}]}]}}}]},
        "worldgen/structure/hut.json": {"type": "minecraft:jigsaw", "biomes": "#minecraft:is_overworld", "max_distance_from_center": 32,
                                        "project_start_to_heightmap": "WORLD_SURFACE_WG", "size": 1, "spawn_overrides": {},
                                        "start_height": {"absolute": 0}, "start_pool": NS + ":hut", "step": "surface_structures",
                                        "use_expansion_hack": False},
        "worldgen/structure_set/huts.json": {"placement": {"type": "minecraft:random_spread", "salt": 7, "separation": 1, "spacing": 3},
                                             "structures": [{"structure": NS + ":hut", "weight": 1}]},
    }
    # A 9 x 9 square of dirt path in the ground, built before the huts (registry order: a_walk, hut).
    walk = {"DataVersion": 4671, "size": [9, 1, 9], "palette": [{"Name": "minecraft:dirt_path"}], "entities": [],
            "blocks": [{"pos": [x, 0, z], "state": 0} for x in range(9) for z in range(9)]}
    buf = io.BytesIO()
    buf.write(b"\x0a")
    text(buf, "")
    payload(buf, walk)
    files["structure/a_walk.nbt"] = gzip.compress(buf.getvalue(), mtime=0)
    files["worldgen/template_pool/a_walk.json"] = {"fallback": "minecraft:empty", "elements": [{"weight": 1, "element": {
        "element_type": "minecraft:single_pool_element", "location": NS + ":a_walk", "projection": "terrain_matching",
        "processors": {"processors": []}}}]}
    files["worldgen/structure/a_walk.json"] = dict(files["worldgen/structure/hut.json"], start_pool=NS + ":a_walk")
    files["worldgen/structure_set/a_walks.json"] = {
        "placement": {"type": "minecraft:random_spread", "salt": 8, "separation": 1, "spacing": 2},
        "structures": [{"structure": NS + ":a_walk", "weight": 1}]}
    for name, content in files.items():
        path = os.path.join(data, name)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "wb") as f:
            f.write(content if isinstance(content, bytes) else (json.dumps(content, indent=2) + "\n").encode())
    with open(os.path.join(root, "pack.mcmeta"), "w", newline="\n") as f:
        json.dump({"pack": {"pack_format": 88, "min_format": 88, "max_format": 107, "description": "self-test"}}, f)


if __name__ == "__main__":
    main()
