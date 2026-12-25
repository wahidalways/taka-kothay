"""Makes the worldwide shop list (docs/07-architecture.md section 3): python tools/shops.py <nsi.min.json>

The brands come from name-suggestion-index 9.0.20261121 (BSD 3-Clause), dist/nsi.min.json in its npm package. Only names
in Latin letters stay, as card SMS write them; one that means two categories is left out.
"""
import json
import re
import sys
import unicodedata
from pathlib import Path

SHOPS = Path(__file__).parent.parent / "core/src/main/resources/shops"
KINDS = {
    "food": "amenity/fast_food amenity/restaurant amenity/cafe amenity/ice_cream amenity/pub amenity/food_court shop/bakery shop/pastry "
            "shop/confectionery shop/chocolate shop/coffee shop/tea shop/deli",
    "groceries": "shop/supermarket shop/convenience shop/greengrocer shop/butcher shop/dairy shop/frozen_food shop/health_food shop/seafood",
    "transport": "amenity/fuel amenity/charging_station amenity/car_rental amenity/car_sharing amenity/bicycle_rental amenity/taxi",
    "health": "amenity/pharmacy shop/chemist amenity/clinic amenity/hospital amenity/dentist amenity/doctors healthcare/laboratory "
              "shop/optician shop/hearing_aids shop/medical_supply shop/nutrition_supplements",
    "education": "amenity/prep_school amenity/language_school amenity/school amenity/kindergarten amenity/driving_school",
    "shopping": "shop/clothes shop/shoes shop/furniture shop/electronics shop/department_store shop/doityourself shop/books shop/jewelry "
                "shop/cosmetics shop/beauty shop/perfumery shop/sports shop/outdoor shop/toys shop/houseware shop/mobile_phone shop/computer "
                "shop/bag shop/watches shop/gift shop/stationery shop/baby_goods shop/fashion_accessories shop/hardware shop/kitchen shop/bed "
                "shop/interior_decoration shop/variety_store shop/mall shop/video_games shop/pet shop/household_linen shop/electrical shop/craft",
}


def key(name):
    """As Shops.kt's key(): the letters and digits only."""
    plain = "".join(c for c in unicodedata.normalize("NFD", name) if not unicodedata.combining(c)).lower().replace("&", " and ")
    return re.sub(r"[^a-z0-9]", "", plain)


brands = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))["nsi"]
found = {}
for category, kinds in KINDS.items():
    for kind in kinds.split():
        for item in brands.get(f"brands/{kind}", {}).get("items", []):
            tags = item["tags"]
            for name in {item["displayName"], tags.get("name:en", ""), tags.get("brand:en", "")}:
                if name.isascii() or all(ord(c) < 0x250 or c in "’–" for c in name):
                    k = key(name)
                    if len(k) >= 4 and not k.isdigit():
                        found.setdefault(k, set()).add(category)

lines = [f"# Made by tools/shops.py from name-suggestion-index, BSD 3-Clause. Letters and digits only; the whole name has to fit."]
for category in KINDS:
    lines += [f"[{category}]"] + sorted(k for k, of in found.items() if of == {category})
(SHOPS / "world.txt").write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
print(sum(len(of) == 1 for of in found.values()), "names")
