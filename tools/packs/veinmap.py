"""veinmap.py <veins-on world> <veins-off world or ->  <out.png> <radius_chunks> <slice_z or -> <metal=modid:name:meta>...:
pictures of the modded ore veins (height.moddedOreVeins): the blocks where the two worlds (same seed and mods, the
veins on and off) differ are the veins. Left: top-down, per column the vein metal with the most ore and raw blocks
there (metals by their ore, from the log's "Modded ore veins" line, and raw ore block), filler-only columns dim.
Right: a vertical cut along z = slice_z (default: where the most vein ore is), y -64 to 63: stone, deepslate,
granite, tuff, air, and the vein metals in their colors. One block per pixel, scaled up."""
import glob
import gzip
import os
import struct
import sys
import zlib

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scan  # noqa: E402

OURS = "cavesandcliffsbackport"
PALETTE = [(230, 120, 40), (90, 170, 255), (240, 220, 60), (200, 80, 220), (80, 220, 120), (255, 80, 80),
           (160, 160, 255), (255, 170, 200), (120, 255, 240), (200, 200, 120)]


def load(world, radius):
    level = scan.read_root(gzip.open(os.path.join(world, "level.dat")).read())
    ids = {e["V"]: e["K"] for e in level["FML"]["Registries"]["minecraft:blocks"]["ids"]}
    side = 2 * radius * 16
    vol = np.zeros((side, 128, side), dtype=np.int32)  # x, y + 64, z: block id << 4 | meta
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
            data = raw[sec + 5:sec + 4 + ln]
            data = zlib.decompress(data) if raw[sec + 4] == 2 else gzip.decompress(data)
            lv = scan.read_root(data)["Level"]
            cx, cz = lv["xPos"] + radius, lv["zPos"] + radius
            if not (0 <= cx < 2 * radius and 0 <= cz < 2 * radius):
                continue
            for s in list(lv.get("Sections", [])) + list(lv.get("cavesandcliffsbackport:Sections", [])):
                y0 = s["Y"] * 16 + 64
                if y0 < 0 or y0 >= 128:
                    continue
                bl = np.frombuffer(s["Blocks"], dtype=np.uint8).astype(np.int32)
                if "Add" in s:
                    a = np.frombuffer(s["Add"], dtype=np.uint8)
                    add = np.empty(4096, dtype=np.int32)
                    add[0::2] = a & 15
                    add[1::2] = a >> 4
                    bl = bl | (add << 8)
                d = np.frombuffer(s["Data"], dtype=np.uint8)
                meta = np.empty(4096, dtype=np.int32)
                meta[0::2] = d & 15
                meta[1::2] = d >> 4
                v = (bl << 4 | meta).reshape(16, 16, 16)  # y, z, x
                vol[cx * 16:cx * 16 + 16, y0:y0 + 16, cz * 16:cz * 16 + 16] = v.transpose(2, 0, 1)
    return ids, vol


def main():
    world, offworld, out = sys.argv[1], sys.argv[2], sys.argv[3]
    radius = int(sys.argv[4])
    ids, vol = load(world, radius)
    if offworld == "-":
        vein = np.ones(vol.shape, dtype=bool)  # no veins-off world: every such block counts
    else:
        offids, offvol = load(offworld, radius)
        # Block ids differ between worlds: the other world's, by name, as this one's (unknown: -1).
        byname = {n: i for i, n in ids.items()}
        remap = np.full(4096, -1, dtype=np.int32)
        for i, n in offids.items():
            if n in byname:
                remap[i] = byname[n]
        offvol = np.where(remap[offvol >> 4] < 0, -1, remap[offvol >> 4] << 4 | (offvol & 15))
        # The veins' filler (granite or tuff where the veins-off world has stone or deepslate), and 2 blocks around
        # it: the tech mods' own ore placement is not the same from run to run, so a plain difference is noisy.
        rev0 = {v: n for n, v in ids.items()}
        st, gr = rev0["minecraft:stone"] << 4, rev0["minecraft:stone"] << 4 | 1
        tf, dp = rev0[OURS + ":tuff"] << 4, rev0[OURS + ":deepslate"] << 4
        filler = ((vol == gr) & (offvol == st)) | (((vol >> 4) == (tf >> 4)) & ((offvol >> 4) == (dp >> 4)))
        vein = filler.copy()
        for axis in range(3):
            for shift in (1, 2, -1, -2):
                vein |= np.roll(filler, shift, axis=axis)
        vein &= vol != offvol
    name = {i: n for i, n in ids.items()}
    # Vein metals: from the raw ore blocks, and the ores the log line lists (passed as the remaining arguments).
    metals = {}
    extra = sys.argv[6:]
    for e in extra:  # metal=modid:name:meta
        metal, ore = e.split("=", 1)
        bid, meta = ore.rsplit(":", 1)
        rawname = OURS + ":raw_" + metal + "_block"
        for i, n in name.items():
            if n == rawname:
                metals.setdefault(metal, []).append(i << 4)
        for i, n in name.items():
            if n == bid:
                metals.setdefault(metal, []).append(i << 4 | int(meta))
            if n == OURS + ":deepslate/" + bid.replace(":", "/") + ("" if meta == "0" else "_" + meta):
                metals.setdefault(metal, []).append(i << 4)
    rev = {v: n for n, v in ids.items()}
    stone = rev["minecraft:stone"] << 4
    granite = stone | 1
    tuff = rev.get(OURS + ":tuff", -1) << 4
    deep = rev.get(OURS + ":deepslate", -1) << 4
    side = vol.shape[0]
    cls = np.zeros(vol.shape, dtype=np.int8)  # 0 other, 1 stone, 2 deepslate, 3 granite, 4 tuff, 10+ metal
    cls[vol == stone] = 1
    cls[(vol >> 4) == (deep >> 4)] = 2
    cls[vol == granite] = 3
    cls[(vol >> 4) == (tuff >> 4)] = 4
    cls[vol == 0] = 5
    order = sorted(metals)
    for k, m in enumerate(order):
        for v in metals[m]:
            cls[(vol == v) & vein] = 10 + k
    top = np.zeros((side, side, 3), dtype=np.uint8) + 25
    count = (cls >= 10).sum(axis=1)
    fill = (((cls == 3) | (cls == 4)) & vein).sum(axis=1)
    top[fill > 0] = (70, 60, 60)
    best = np.zeros((side, side), dtype=np.int32) - 1
    bestn = np.zeros((side, side), dtype=np.int32)
    for k in range(len(order)):
        n = (cls == 10 + k).sum(axis=1)
        better = n > bestn
        best[better] = k
        bestn[better] = n[better]
    for k in range(len(order)):
        top[best == k] = PALETTE[k % len(PALETTE)]
    zc = int(sys.argv[5]) + radius * 16 if sys.argv[5] != "-" else int(np.argmax(count.sum(axis=0)))
    # The cut: 256 blocks around the x with the most vein blocks along z = zc; vein filler bright, other granite
    # and tuff as plain rock.
    sl = cls[:, :, zc].copy()  # x, y
    vs = vein[:, :, zc]
    sl[((sl == 3) | (sl == 4)) & ~vs] = 1
    sl[(sl == 3) & vs] = 6
    sl[(sl == 4) & vs] = 7
    per_x = ((sl >= 6) & (sl < 8)).sum(axis=1) + 4 * (sl >= 10).sum(axis=1)
    win = min(256, side)
    x0 = int(np.clip(np.argmax(np.convolve(per_x, np.ones(win), "valid")), 0, side - win))
    sl = sl[x0:x0 + win]
    colors = {0: (40, 40, 40), 1: (125, 125, 125), 2: (75, 75, 82), 5: (12, 12, 20), 6: (205, 130, 105),
              7: (150, 160, 120)}
    cut = np.zeros((128, win, 3), dtype=np.uint8)
    for c, rgb in colors.items():
        cut[(sl == c).T] = rgb
    for k in range(len(order)):
        cut[(sl == 10 + k).T] = PALETTE[k % len(PALETTE)]
    cut = cut[::-1]  # y up
    scale = 2
    a = Image.fromarray(top).resize((side * scale, side * scale), Image.NEAREST)
    b = Image.fromarray(cut).resize((win * 4, 128 * 4), Image.NEAREST)
    img = Image.new("RGB", (a.width + b.width + 30, max(a.height, b.height) + 40 + 18 * len(order)), (0, 0, 0))
    img.paste(a, (0, 40))
    img.paste(b, (a.width + 30, 40))
    dr = ImageDraw.Draw(img)
    dr.text((4, 4), "top-down: vein blocks per column (%d x %d blocks)" % (side, side), fill=(255, 255, 255))
    dr.text((a.width + 34, 4), "cut at z = %d, x %d to %d, y -64 (bottom) to 63 (line: y 0); vein granite and tuff light" % (
        zc - radius * 16, x0 - radius * 16, x0 + win - radius * 16), fill=(255, 255, 255))
    dr.line([(a.width + 30, 40 + 64 * 4), (img.width, 40 + 64 * 4)], fill=(255, 255, 255))
    y = max(a.height, b.height) + 44
    for k, m in enumerate(order):
        dr.rectangle([4, y, 16, y + 12], fill=PALETTE[k % len(PALETTE)])
        dr.text((22, y), "%s: %d ore and raw blocks in veins" % (m, int((cls == 10 + k).sum())), fill=(255, 255, 255))
        y += 18
    img.save(out)
    print("saved", out, "metals", order, "cut z", zc - radius * 16)


if __name__ == "__main__":
    main()
