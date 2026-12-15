"""New recordings of vanilla's own sounds that 1.12.2 does not have (Core's sound.ModernSounds plays the rest from
the game's files).

    python tools/sounds/generate.py

The files are 26.4's, by their hash in Mojang's object store: the same recordings as in the release that brought
them, about half the size.
"""
import hashlib
import os
import sys
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import assets  # noqa: E402

# Our path under sounds/ -> hash.
FILES = {
    "item/bonemeal/bonemeal1": "36bc5d9141cf26819f795772caaf69bbe213fc1e",
    "item/bonemeal/bonemeal2": "6dc95a1516b8e454d48cd789453110f4ae770809",
    "item/bonemeal/bonemeal3": "a99e7021b3ad14414532a2c988728094a1e29967",
    "item/bonemeal/bonemeal4": "8f569038378aab43810f2b1c2f4054da7b21c3b7",
    "item/bonemeal/bonemeal5": "2ea7872655ca486677b75f64775ef59357ac2d32",
    "item/dye/dye": "d17c3ae92560cb8fb21ac26511c592bbec3d9696",
}

# Events of ours, by 26.4's names; "name" without a namespace is a file above.
EVENTS = {
    "item.bone_meal.use": ("item.bone_meal.use", [
        {"name": "item/bonemeal/bonemeal1"},
        {"name": "item/bonemeal/bonemeal1", "pitch": 0.9},
        {"name": "item/bonemeal/bonemeal1", "pitch": 1.1},
        {"name": "item/bonemeal/bonemeal2"},
        {"name": "item/bonemeal/bonemeal2", "pitch": 0.9},
        {"name": "item/bonemeal/bonemeal2", "pitch": 1.1},
        {"name": "item/bonemeal/bonemeal3"},
        {"name": "item/bonemeal/bonemeal3", "pitch": 0.9},
        {"name": "item/bonemeal/bonemeal3", "pitch": 1.1},
        {"name": "item/bonemeal/bonemeal4"},
        {"name": "item/bonemeal/bonemeal4", "pitch": 0.9},
        {"name": "item/bonemeal/bonemeal4", "pitch": 1.1},
        {"name": "item/bonemeal/bonemeal5"},
        {"name": "item/bonemeal/bonemeal5", "pitch": 0.9},
        {"name": "item/bonemeal/bonemeal5", "pitch": 1.1},
    ]),
    "item.dye.use": ("item.dye.use", [
        {"name": "item/dye/dye"},
        {"name": "item/dye/dye", "pitch": 0.9},
        {"name": "item/dye/dye", "pitch": 0.95},
        {"name": "item/dye/dye", "pitch": 1.1},
    ]),
}


def fetch(sha1):
    data = urllib.request.urlopen("https://resources.download.minecraft.net/%s/%s" % (sha1[:2], sha1)).read()
    if hashlib.sha1(data).hexdigest() != sha1:
        raise IOError("hash mismatch for " + sha1)
    return data


for path, sha1 in FILES.items():
    assets.write("sounds/%s.ogg" % path, fetch(sha1))

events = {}
for name, (subtitle, sounds) in EVENTS.items():
    events[name] = {"sounds": [dict(s, name="%s:%s" % (assets.MODID, s["name"])) for s in sounds],
                    "subtitle": "subtitles.%s.%s" % (assets.MODID, subtitle)}
if events:
    assets.merge_sounds("sounds", events)
    assets.merge_lang("sounds", sorted({"subtitles.%s.%s=%s" % (assets.MODID, sub, assets.VANILLA_LANG["subtitles." + sub])
                                        for sub, _ in EVENTS.values()}))
print("sounds: %d files, %d events" % (len(FILES), len(events)))
