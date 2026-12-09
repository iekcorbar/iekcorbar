"""Generate the 93 Sakagura drink item models — one recognisable bottle shape.

Owner decision 2026-12-09: every drink is a real bottle (stepped shoulders, long
neck, lip, cork and a paper label), not a cup/mug/glass. Only the liquid colour,
cap and label ink differ per recipe. The models use the shared Sakagura palette
atlas, so they also get the tuned GUI / first-person display transforms and can
be rendered by tools/preview3d.py.

Run from the Sakagura folder:
    python -I tools/make_drink_models.py
    python -I tools/make_pack.py resourcepack
"""
import os
import sys

import yaml

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)  # -I removes the script dir from sys.path; put it back
import make_pack as mp  # noqa: E402  (shared palette, box(), model(), write())

mp.ROOT = os.path.abspath(os.path.join(HERE, "..", "resourcepack"))
RECIPES = os.path.join(HERE, "..", "src", "main", "resources", "recipes.yml")
TEXTURES_DIR = os.path.join(mp.ROOT, "assets", "sakagura", "textures", "item")
ITEMS_DIR = os.path.join(mp.ROOT, "assets", "sakagura", "items")

COLOR_MAP = {
    "BLACK": (24, 24, 28), "DARK_RED": (110, 20, 20), "RED": (190, 30, 45),
    "GREEN": (40, 150, 60), "ORANGE": (230, 130, 40), "WHITE": (242, 238, 228),
    "BLUE": (40, 110, 200), "PURPLE": (128, 50, 160), "YELLOW": (244, 210, 50),
    "PINK": (246, 160, 190), "BROWN": (120, 70, 40), "GRAY": (128, 128, 132),
    "CYAN": (80, 200, 210), "MAGENTA": (210, 60, 190), "LIME": (120, 200, 70),
}

# Only liquid-looking palette cells, nearest RGB wins.
LIQUID_COLORS = [
    "sake", "beer_amber", "beer_dark", "wine_red", "wine_white", "cider",
    "tea_green", "coffee", "cocoa", "cream", "mint", "berry", "citrus",
    "cerulean", "smoke", "glow_drink", "gold_drink", "rose", "red", "cherry",
    "grape", "yuzu", "blossom", "hop", "grain", "blueberry", "strawberry",
]

# Explicit overrides where the nearest RGB would give the wrong feel.
COLOR_OVERRIDE = {
    "sake": "sake", "nigori": "sake", "shochu": "sake", "amazake": "sake",
    "hot_choc": "cocoa", "chocolate_heart_flip": "cocoa",
    "beer": "beer_amber", "hop_ale": "beer_amber", "warren_weizen": "beer_amber",
    "darkbeer": "beer_dark", "midnight_stout": "beer_dark",
    "red_wine": "wine_red", "berry_wine": "berry", "crimson_elixir": "wine_red",
    "wyrms_regret": "wine_red", "persephone": "wine_red", "blind_date": "wine_red",
    "cidre": "cider", "molten_face": "cider", "apple_liquor": "cider",
    "matcha_latte": "tea_green", "kogen_mule": "tea_green", "zen_garden": "tea_green",
    "dragon_breath_tea": "tea_green", "mugicha": "cider", "stone_brewed": "smoke",
    "iced_coffee": "coffee", "sable_silk": "coffee",
    "ramune": "cerulean", "gin": "cerulean", "juniper_gin": "cerulean",
    "yuzu_chuhai": "citrus", "glow_grog": "glow_drink", "wartshine": "glow_drink",
    "crock_o_gold": "gold_drink", "fool_gold": "gold_drink", "golden_koi_sake": "gold_drink",
    "absinthe": "mint", "zombiezestzinger": "mint", "bog_kelp_collins": "mint",
    "sakura_liqueur": "rose", "momo_sake": "rose", "pounders_punch": "rose",
    "sleepweave": "rose", "unrequited": "rose",
    "blank_slate": "smoke", "sculk_swill": "smoke",
}

# A few get a wax-seal coloured cork so the shelf isn't 93 identical caps.
CAP_OVERRIDE = {
    **{s: "red" for s in ("red_wine", "berry_wine", "crimson_elixir", "hanabi_bomb", "blind_date")},
    **{s: "gold_drink" for s in ("crock_o_gold", "fool_gold", "golden_koi_sake", "sunday_golden")},
    **{s: "mint" for s in ("absinthe", "zombiezestzinger")},
}


def parse_color(value):
    value = str(value).strip().strip('"').strip("'")
    if value in COLOR_MAP:
        return COLOR_MAP[value]
    value = value.lstrip("#")
    if len(value) == 6:
        try:
            return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))
        except ValueError:
            pass
    return (200, 160, 80)


def nearest_color(rgb):
    return min(LIQUID_COLORS, key=lambda k: sum((a - b) ** 2 for a, b in zip(rgb, mp.PALETTE[k])))


def b(x1, y1, z1, x2, y2, z2, col, top=None):
    e = mp.box(x1, y1, z1, x2, y2, z2, col)
    if top:
        e["faces"]["up"] = {"uv": mp.uv(top), "texture": "#p"}
    return e


def bottle(liq, cap="cork", ink="ink"):
    """One recognisable bottle: foot, straight body, stepped shoulders, long
    neck, lip, cork, paper label and a glass shine stripe."""
    return [
        b(5.4, 0, 5.4, 10.6, 0.8, 10.6, "glass", top="glass_l"),
        b(5.1, 0.8, 5.1, 10.9, 1.5, 10.9, "glass_l", top="glass_l"),
        b(5.6, 1.5, 5.6, 10.4, 7.6, 10.4, liq, top=liq + "_l"),
        b(5.2, 1.5, 5.2, 5.6, 7.6, 10.8, "glass"),
        b(10.4, 1.5, 5.2, 10.8, 7.6, 10.8, "glass_l"),
        b(6.0, 7.6, 6.0, 10.0, 8.8, 10.0, liq, top=liq + "_l"),
        b(6.6, 8.8, 6.6, 9.4, 9.8, 9.4, liq, top=liq + "_l"),
        b(7.1, 9.8, 7.1, 8.9, 12.6, 8.9, liq),
        b(7.0, 12.6, 7.0, 9.0, 13.2, 9.0, "glass_l", top="glass_l"),
        b(7.3, 13.2, 7.3, 8.7, 14.1, 8.7, cap, top=cap + "_d"),
        b(6.2, 2.8, 5.38, 9.8, 5.2, 5.55, "paper"),
        b(6.6, 3.6, 5.34, 9.4, 4.0, 5.42, ink),
        b(9.45, 2.0, 5.6, 9.85, 6.8, 5.68, "glass_l"),
    ]


def main():
    with open(RECIPES, encoding="utf-8") as f:
        recipes = yaml.safe_load(f).get("recipes", {})
    os.makedirs(ITEMS_DIR, exist_ok=True)

    # old per-drink PNGs are no longer used — remove them so the pack auditor
    # doesn't report them as orphans
    if os.path.isdir(TEXTURES_DIR):
        for fn in os.listdir(TEXTURES_DIR):
            if fn.startswith("drink_") and fn.endswith(".png"):
                os.remove(os.path.join(TEXTURES_DIR, fn))

    for slug, recipe in recipes.items():
        liq = COLOR_OVERRIDE.get(slug) or nearest_color(parse_color(recipe.get("color", "ORANGE")))
        cap = CAP_OVERRIDE.get(slug, "cork")
        mp.model(f"drink_{slug}", bottle(liq, cap))  # writes model + items/ def + display transforms
        old_def = os.path.join(ITEMS_DIR, f"{slug}.json")  # stale defs from older versions
        if os.path.exists(old_def):
            os.remove(old_def)
    print(f"Generated {len(recipes)} bottle models")


if __name__ == "__main__":
    main()
