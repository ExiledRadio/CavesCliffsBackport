"""Builds the Farmer's Future Delight -> backport family table (upgrade/ffd, docs/FFD_WORLDS.md).

Inputs are two registry dumps made by tools/ffd/RegDump.java on dedicated servers:
  ffd.txt     Farmer's Future Delight alone (-Dregdump.filter=farmers_future_delight)
  family.txt  Backport Core and every family backport (no filter)
Each B line is: B <block> <meta> <getStateFromMeta(meta)> [(=canonical meta)] <class>; each I line an item.

Output: src/main/resources/assets/cavesandcliffsbackport/ffd/mapping.txt, read by upgrade.ffd.FfdTable:
  B <ffd block> <meta> <target block> <target meta>   (one line per FFD block and meta; several lines may list
                                                       alternatives for the same key, first installed wins)
  I <ffd item> <meta|*> <target item> <target meta|*>
  E <ffd entity> <target entity>
  T <ffd tile entity> <target tile entity>
  R <registry> <ffd name> <target name>               (enchantments, potions, potion types)
A block or item with no line is reported and removed by the conversion.

Run: python -I tools/ffd/generate.py <ffd.txt> <family.txt>
"""
import os
import re
import sys

FFD = "farmers_future_delight"
# Where a name exists in more than one backport, the first installed is used (all are listed).
ORDER = ["cavesandcliffsbackport", "updateaquaticbackport", "villagerbackport", "buzzybeesbackport",
         "netherupdatebackport", "wildupdatebackport", "trailsandtalesbackport", "trickytrialsbackport",
         "gamedropsbackport", "backportcore"]

# FFD names whose family name differs. Value: family path (any backport namespace) or "ns:path".
BLOCK_ALIASES = {
    "iron_chain": "chain",
    "kelp_young": "kelp",
    "big_dripleaf_waterlogged": "big_dripleaf",
    "pumpkin": "minecraft:pumpkin",
    "oak_button": "minecraft:wooden_button",
    "oak_pressure_plate": "minecraft:wooden_pressure_plate",
    "oak_trapdoor": "minecraft:trapdoor",
    "oak_trapdoor_waterlogged": "minecraft:trapdoor",
    "smooth_stone_slab": "minecraft:stone_slab",
}
# FFD blocks that become one fixed family state whatever their meta: 1.13's bark blocks are 1.12's six-sided logs, an
# FFD potted plant with no family pot is an empty flower pot.
FIXED = {
    "oak_wood": ("minecraft:log", 12), "spruce_wood": ("minecraft:log", 13), "birch_wood": ("minecraft:log", 14),
    "jungle_wood": ("minecraft:log", 15), "acacia_wood": ("minecraft:log2", 12), "dark_oak_wood": ("minecraft:log2", 13),
    "potted_bamboo": ("minecraft:flower_pot", 0), "potted_crimson_fungus": ("minecraft:flower_pot", 0),
    "potted_crimson_roots": ("minecraft:flower_pot", 0), "potted_warped_fungus": ("minecraft:flower_pot", 0),
    "potted_warped_roots": ("minecraft:flower_pot", 0), "smooth_stone_double_slab": ("minecraft:double_stone_slab", 0),
}
ITEM_ALIASES = {
    "oak_button": "minecraft:wooden_button",
    "oak_pressure_plate": "minecraft:wooden_pressure_plate",
    "oak_trapdoor": "minecraft:trapdoor",
    "pumpkin": "minecraft:pumpkin",
    "smooth_stone_slab": "minecraft:stone_slab",
    "iron_chain": "chain",
    "turtle_scute": "scute",
    "white_dye": "minecraft:dye@15",
    "black_dye": "minecraft:dye@0",
    "blue_dye": "minecraft:dye@4",
    "brown_dye": "minecraft:dye@3",
}
# Properties that are never stored in a family block's meta (water is the Fluidlogged API's, not a property).
IGNORED = {"waterlogged", "level"}


def parse_state(s):
    """'ns:name[a=b,c=d] (=3)' -> (props dict, canonical meta or None)."""
    canon = None
    m = re.search(r" \(=(\d+)\)$", s)
    if m:
        canon = int(m.group(1))
        s = s[:m.start()]
    props = {}
    if "[" in s:
        for kv in s[s.index("[") + 1:-1].split(","):
            k, v = kv.split("=", 1)
            props[k] = v
    return props, canon


def load(path):
    blocks, items, regs = {}, {}, []
    with open(path, encoding="utf-8") as f:
        for line in f:
            p = line.rstrip("\n").split("\t")
            if p[0] == "B":
                if p[3].startswith("ERR"):
                    continue
                props, canon = parse_state(p[3])
                blocks.setdefault(p[1], {})[int(p[2])] = (props, canon)
            elif p[0] == "I":
                items.setdefault(p[1], {})[int(p[2])] = (p[3], p[4] == "true")
            elif p[0] == "R":
                regs.append((p[1], p[2]))
    return blocks, items, regs


def stored(metas):
    """The properties a block keeps in its meta: those that differ between its canonical metas."""
    canon = [props for props, c in metas.values() if c is None]
    keys = set()
    for props in canon:
        keys |= set(props)
    return {k for k in keys if len({props.get(k) for props in canon}) > 1}


# ---------------------------------------------------------------------------------------------
# Virtual states: one property set per block family, so that blocks split across several names compare.

def lichen_faces(name, props):
    """FFD: glow_lichen[_n] (n bit0 west, bit1 east, bit2 water) + meta down/up/north/south. Ours: glow_lichen,
    _down, _up, _up_down + meta north/south/west/east."""
    faces = {k: props.get(k) == "true" for k in ("down", "up", "north", "south", "west", "east") if k in props}
    path = name.split(":", 1)[1]
    if name.startswith(FFD):
        n = int(path.rsplit("_", 1)[1]) if path != "glow_lichen" else 0
        faces["west"] = bool(n & 1)
        faces["east"] = bool(n & 2)
    else:
        faces["down"] = path.endswith("down")
        faces["up"] = "_up" in path
    return {k: str(v).lower() for k, v in faces.items()}


def virtual(name, meta, blocks):
    """(base name, properties that matter) for one block and meta."""
    props, canon = blocks[name][meta]
    if canon is not None:
        # An unused meta: FFD keeps the waterlogged form of the block's i-th dry state at its i-th unused meta
        # (WaterloggedBlockApi.freeMetadataValues); the block stays, dry.
        dry = []
        for m in range(16):
            if m in blocks[name]:
                c = blocks[name][m][1]
                c = m if c is None else c
                if c not in dry:
                    dry.append(c)
        free = [m for m in range(16) if m not in dry]
        i = free.index(meta) if meta in free else -1
        props, _ = blocks[name][dry[i] if 0 <= i < len(dry) and len(free) >= len(dry) else canon]
    path = name.split(":", 1)[1]
    if re.fullmatch(r"glow_lichen(_\d|_up|_down|_up_down)?", path):
        return "glow_lichen", lichen_faces(name, props)
    keep = stored(blocks[name]) - IGNORED
    return path, {k: v for k, v in props.items() if k in keep}


def family_targets(base, fam):
    """Family blocks named base, in ORDER; 'ns:path' picks one exactly."""
    if ":" in base:
        return [base] if base in fam else []
    out = [ns + ":" + base for ns in ORDER if ns + ":" + base in fam]
    return out


def best_meta(target, want, fam):
    """The target's canonical meta whose stored properties agree with want on every shared key; most shared wins."""
    keep = stored(fam[target]) - IGNORED
    best, score = None, -1
    for meta, (props, canon) in sorted(fam[target].items()):
        if canon is not None:
            continue
        mine = {k: v for k, v in props.items() if k in keep}
        shared = [k for k in mine if k in want]
        if any(mine[k] != want[k] for k in shared):
            continue
        # A target property the source does not have must be at its first value (meta order), as a new block's.
        if len(shared) > score:
            best, score = meta, len(shared)
    return best


def lichen_targets(fam):
    return [n for n in fam if re.fullmatch(r"cavesandcliffsbackport:glow_lichen(_up|_down|_up_down)?", n)]


def map_blocks(ffd, fam, out, missing):
    lichens = lichen_targets(fam)
    for name in sorted(ffd):
        path = name.split(":", 1)[1]
        if path.startswith("waterlogged_state/"):
            continue  # carriers, below
        for meta in range(16):
            if meta not in ffd[name]:
                continue
            base, want = virtual(name, meta, ffd)
            if base == "glow_lichen":
                # Every face set has exactly one target block and meta.
                hit = None
                for t in lichens:
                    for tm in fam[t]:
                        if fam[t][tm][1] is None and lichen_faces(t, fam[t][tm][0]) == {k: v for k, v in want.items()}:
                            hit = (t, tm)
                if hit is None and not any(v == "true" for v in want.values()):
                    hit = ("minecraft:air", 0)
                if hit:
                    out.append(("B", name, meta, hit[0], hit[1]))
                else:
                    missing.add("block " + name)
                continue
            if path in FIXED:
                out.append(("B", name, meta) + FIXED[path])
                continue
            alias = BLOCK_ALIASES.get(path, path)
            if path.endswith("_waterlogged") and path not in BLOCK_ALIASES:
                alias = path[:-len("_waterlogged")]
            targets = family_targets(alias, fam)
            if not targets:
                missing.add("block " + name)
                continue
            for t in targets:
                tm = best_meta(t, want, fam)
                if tm is not None:
                    out.append(("B", name, meta, t, tm))


def map_carriers(ffd, fam, mapped, out):
    """waterlogged_state/<ns>/<block> meta i holds the i-th distinct dry state of that block (WaterloggedBlockApi
    persistedDryStates): the block's own mapping at that state's meta, dry."""
    for name in sorted(ffd):
        path = name.split(":", 1)[1]
        if not path.startswith("waterlogged_state/"):
            continue
        _, ns, src = path.split("/", 2)
        source = ns + ":" + src
        table = ffd if ns == FFD else fam
        if source not in table:
            continue
        distinct = []
        for m in range(16):
            if m not in table[source]:
                continue
            props, canon = table[source][m]
            state = canon if canon is not None else m
            if state not in distinct:
                distinct.append(state)
        for i, src_meta in enumerate(distinct):
            if ns == FFD:
                for (k, sm), targets in mapped.items():
                    if k == source and sm == src_meta:
                        for t, tm in targets:
                            out.append(("B", name, i, t, tm))
            else:
                out.append(("B", name, i, source, src_meta))


def map_items(ffd_items, fam_items, out, missing):
    for name in sorted(ffd_items):
        path = name.split(":", 1)[1]
        alias = ITEM_ALIASES.get(path, path)
        if "@" in alias:
            t, m = alias.split("@")
            out.append(("I", name, "*", t, m))
            continue
        targets = [alias] if ":" in alias else [ns + ":" + alias for ns in ORDER if ns + ":" + alias in fam_items]
        if not targets:
            missing.add("item " + name)
            continue
        sub = any(v[1] for v in ffd_items[name].values())
        for t in targets:
            tsub = any(v[1] for v in fam_items[t].values())
            # Damage is kept when both items read it the same way: as a variant (both with subtypes) or as wear (neither:
            # a damaged netherite sword stays as worn). Otherwise it means different things, and the stack takes 0.
            out.append(("I", name, "*", t, "*" if sub == tsub else "0"))


def map_regs(ffd_regs, fam_regs, out, missing):
    fam = {}
    for reg, n in fam_regs:
        fam.setdefault(reg, set()).add(n)
    for reg, n in ffd_regs:
        if reg == "BIOMES":
            continue  # the conversion maps biomes by their 1.18 names (terrain.BiomeMap)
        path = n.split(":", 1)[1]
        targets = [ns + ":" + path for ns in ORDER if ns + ":" + path in fam.get(reg, ())]
        if reg == "ENTITIES" and path == "glow_item_frame":
            targets = ["cavesandcliffsbackport:glow_item_frame"]
        if not targets:
            missing.add(reg + " " + n)
            continue
        for t in targets:
            out.append(("E" if reg == "ENTITIES" else "R", reg, n, t) if reg != "ENTITIES" else ("E", n, t))


def main():
    ffd_blocks, ffd_items, ffd_regs = load(sys.argv[1])
    fam_blocks, fam_items, fam_regs = load(sys.argv[2])
    fam_blocks = {k: v for k, v in fam_blocks.items() if not k.startswith(FFD)}
    out, missing = [], set()
    map_blocks(ffd_blocks, fam_blocks, out, missing)
    mapped = {}
    for row in out:
        mapped.setdefault((row[1], row[2]), []).append((row[3], row[4]))
    map_carriers(ffd_blocks, fam_blocks, mapped, out)
    map_items(ffd_items, fam_items, out, missing)
    map_regs(ffd_regs, fam_regs, out, missing)
    here = os.path.dirname(os.path.abspath(__file__))
    dest = os.path.join(here, "..", "..", "src", "main", "resources", "assets", "cavesandcliffsbackport", "ffd", "mapping.txt")
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    with open(dest, "w", encoding="utf-8", newline="\n") as f:
        f.write("# Farmer's Future Delight -> backport family. Generated by tools/ffd/generate.py; do not edit.\n")
        for row in out:
            f.write(" ".join(str(x) for x in row) + "\n")
    print(len(out), "lines;", len(missing), "without a counterpart:")
    for n in sorted(missing):
        print("  ", n)


if __name__ == "__main__":
    main()
