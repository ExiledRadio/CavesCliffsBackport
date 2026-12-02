"""Stream Gt assets: the boat advancement. The goat itself (texture, sounds, name) is Backport Core's since Core 1.6.0.

    python tools/goat/generate.py
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import assets  # noqa: E402

M = assets.MODID
lang = []

# 1.17's "Whatever Floats Your Goat!". It has no item of ours to hang an item_exists condition on, so it
# loads only when our own condition (goat/GoatCondition, named in advancements/_factories.json) says goats are on.
factories = os.path.join(assets.ASSETS, "advancements", "_factories.json")
known = json.load(open(factories, encoding="utf-8")) if os.path.exists(factories) else {}
known.setdefault("conditions", {})["goats"] = "com.exiledradio.%s.goat.GoatCondition" % M
assets.write_json("advancements/_factories.json", known)
path = "husbandry/ride_a_boat_with_a_goat"
assets.port_advancement(path, "minecraft:husbandry/root", "minecraft:boat", lang)
full = os.path.join(assets.ASSETS, "advancements", *(path + ".json").split("/"))
data = json.load(open(full, encoding="utf-8"))
data["conditions"] = [{"type": "%s:goats" % M}]
assets.write_json("advancements/%s.json" % path, data)

assets.merge_lang("goat", sorted(lang))
print("goat: %d lang lines" % len(lang))
