"""bosscheck.py <world-dir> <seed> <radius-blocks>

Every Frostmaw/Barako candidate chunk (Mowzie's Mobs 1.5.8, frequency 12) inside the radius, with:
  the column biome at (8, 8) by registry name, Mowzie's 0.8 generation-chance roll (the second nextFloat of the
  populate random, after the Barako village's), the ground height and block, and whether a Frostmaw/Barako was saved
  within 24 blocks.
Prints only candidates whose biome is in the snowy or savanna set (1.12 names, which is also what C&C's columns hold).
"""
import os, sys, gzip, zlib, struct, collections


M64 = (1 << 64) - 1


def s64(v):
    v &= M64
    return v - (1 << 64) if v >= 1 << 63 else v


class JRandom:
    def __init__(self, seed): self.set(seed)

    def set(self, seed): self.s = (seed ^ 0x5DEECE66D) & ((1 << 48) - 1)

    def next(self, bits):
        self.s = (self.s * 0x5DEECE66D + 0xB) & ((1 << 48) - 1)
        r = self.s >> (48 - bits)
        return r - (1 << bits) if r >= 1 << (bits - 1) else r

    def nextInt(self, n):
        if n & -n == n:
            return (n * (self.next(31) & 0x7FFFFFFF)) >> 31
        while True:
            bits = self.next(31) & 0x7FFFFFFF
            val = bits % n
            if bits - val + (n - 1) < (1 << 31): return val

    def nextLong(self):
        return s64((self.next(32) << 32) + self.next(32))

    def nextFloat(self):
        return (self.next(24) & 0xFFFFFF) / float(1 << 24)


def jdiv(a, b):
    q = abs(a) // abs(b)
    return q if (a >= 0) == (b > 0) else -q


def candidate(cx, cz, seed, freq=12):
    m = freq + 8
    i, j = cx, cz
    if cx < 0: cx -= m - 1
    if cz < 0: cz -= m - 1
    k, l = jdiv(cx, m), jdiv(cz, m)
    r = JRandom(s64(k * 341873128712 + l * 132897987541 + seed + 14357617))
    k *= m; l *= m
    return i == k + r.nextInt(m - 8) and j == l + r.nextInt(m - 8)


def jlong_div2_mul2(v):
    # Java: v / 2L * 2L + 1L with truncation toward zero
    q = abs(v) // 2
    q = q if v >= 0 else -q
    return s64(q * 2 + 1)


def populate_rand(seed, cx, cz):
    r = JRandom(seed)
    k = jlong_div2_mul2(r.nextLong())
    l = jlong_div2_mul2(r.nextLong())
    r.set(s64((cx * k + cz * l) ^ seed))
    return r


def read_nbt(buf):
    pos = [0]

    def rd(fmt):
        v = struct.unpack_from(">" + fmt, buf, pos[0]); pos[0] += struct.calcsize(">" + fmt); return v[0]

    def payload(t):
        if t == 1: return rd("b")
        if t == 2: return rd("h")
        if t == 3: return rd("i")
        if t == 4: return rd("q")
        if t == 5: return rd("f")
        if t == 6: return rd("d")
        if t == 7:
            n = rd("i"); b = buf[pos[0]:pos[0] + n]; pos[0] += n; return b
        if t == 8:
            n = rd("H"); s = buf[pos[0]:pos[0] + n].decode("utf-8", "replace"); pos[0] += n; return s
        if t == 9:
            et = rd("b"); n = rd("i"); return [payload(et) for _ in range(n)]
        if t == 10:
            d = {}
            while True:
                tt = rd("b")
                if tt == 0: return d
                n = rd("H"); name = buf[pos[0]:pos[0] + n].decode("utf-8", "replace"); pos[0] += n
                d[name] = payload(tt)
        if t == 11:
            n = rd("i"); v = struct.unpack_from(">%di" % n, buf, pos[0]); pos[0] += 4 * n; return list(v)
        if t == 12:
            n = rd("i"); pos[0] += 8 * n; return None
        raise ValueError(t)

    t = rd("b"); n = rd("H"); pos[0] += n
    return payload(t)


world, seed, rad = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
level = read_nbt(gzip.decompress(open(os.path.join(world, "level.dat"), "rb").read()))
regs = level["FML"]["Registries"]
blocks = {e["V"]: e["K"] for e in regs["minecraft:blocks"]["ids"]}
biomes = {e["V"]: e["K"] for e in regs["minecraft:biomes"]["ids"]}

SNOWY = {"minecraft:ice_flats", "minecraft:ice_mountains", "minecraft:taiga_cold", "minecraft:taiga_cold_hills",
         "minecraft:mutated_ice_flats", "minecraft:mutated_taiga_cold"}
SAVANNA = {"minecraft:savanna", "minecraft:savanna_rock", "minecraft:mutated_savanna", "minecraft:mutated_savanna_rock"}

cands = {}
bosses = []
reg = os.path.join(world, "region")
for f in os.listdir(reg):
    if not f.endswith(".mca"): continue
    rx, rz = int(f.split(".")[1]), int(f.split(".")[2])
    data = open(os.path.join(reg, f), "rb").read()
    if len(data) < 8192: continue
    for i in range(1024):
        cx, cz = rx * 32 + (i & 31), rz * 32 + (i >> 5)
        if abs(cx * 16 + 8) > rad + 32 or abs(cz * 16 + 8) > rad + 32: continue  # bosses stray past the edge
        loc = struct.unpack_from(">I", data, i * 4)[0]
        off = loc >> 8
        if off == 0: continue
        o = off * 4096
        ln = struct.unpack_from(">I", data, o)[0]
        raw = data[o + 5:o + 4 + ln]
        # Bosses can sit in a neighbour chunk; parse every chunk but only cheaply look at entities.
        is_cand = candidate(cx, cz, seed) and abs(cx * 16 + 8) <= rad and abs(cz * 16 + 8) <= rad
        unz = zlib.decompress(raw)
        if not is_cand and b"mowziesmobs:frostmaw" not in unz and b"mowziesmobs:barako" not in unz:
            continue
        lvl = read_nbt(unz)["Level"]
        for e in lvl.get("Entities") or []:
            eid = e.get("id", "")
            if eid in ("mowziesmobs:frostmaw", "mowziesmobs:barako"):
                p = e["Pos"]
                bosses.append((eid.split(":")[1], p[0], p[1], p[2]))
        if is_cand:
            cands[(cx, cz)] = lvl


def column(lvl, lx, lz):
    col = {}
    for s in lvl["Sections"]:
        y0 = s["Y"] * 16
        bl, add, db = s["Blocks"], s.get("Add"), s["Data"]
        for ly in range(16):
            idx = ly * 256 + lz * 16 + lx
            bid = bl[idx]
            if add:
                a = add[idx >> 1]
                bid |= ((a >> 4) if idx & 1 else (a & 15)) << 8
            d = db[idx >> 1]
            col[y0 + ly] = (blocks.get(bid, str(bid)), (d >> 4) if idx & 1 else (d & 15))
    return col


SOLIDISH = ("air", "log", "leaves", "snow_layer", "tallgrass", "double_plant", "water", "flowing_water", "vine",
            "sapling", "flower", "deadbush", "fern", "bush", "berr", "torch", "reeds", "mushroom", "powder_snow")

out = collections.Counter()
for (cx, cz), lvl in sorted(cands.items()):
    b = lvl["Biomes"][8 * 16 + 8] & 0xFF
    name = biomes.get(b, str(b))
    kind = "frostmaw" if name in SNOWY else "barako" if name in SAVANNA else None
    if not kind: continue
    r = populate_rand(seed, cx, cz)
    f1 = r.nextFloat()
    f2 = r.nextFloat()
    roll = f1 if kind == "barako" else f2
    chance_ok = roll <= 0.8
    col = column(lvl, 8, 8)
    ground = None
    for y in range(max(col), -65, -1):
        bb = col.get(y)
        if bb and not any(s in bb[0].split(":")[1] for s in SOLIDISH):
            ground = (y, bb[0].split(":")[1]); break
    x, z = cx * 16 + 8, cz * 16 + 8
    near = [bo for bo in bosses if bo[0] == kind and abs(bo[1] - x) < 24 and abs(bo[3] - z) < 24]
    if not chance_ok:
        why = "roll"
    elif ground is None:
        why = "noground"
    elif ground[0] > 100:
        why = "above100"
    elif ground[0] <= 50:
        why = "below50"
    else:
        why = "expected"
    got = "YES" if near else "no"
    out[(kind, why, got)] += 1
    print("%-8s %6d %6d %-28s roll=%.3f ground=%s %-9s %s" % (kind, x, z, name, roll, ground, why, got))
for k, v in sorted(out.items()):
    print(k, v)
