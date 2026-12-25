#!/usr/bin/env python3
"""Builds app/src/main/assets/foods.db, the read-only food database shipped with the app.

Sources
  * CoFID 2021 (McCance & Widdowson), Crown copyright, Open Government Licence v3.0
  * Open Food Facts product export, Open Database Licence (ODbL) 1.0
  * menus of UK restaurant chains, see read_menus.py, CC BY 4.0
  * some dishes in staples.txt: USDA FoodData Central, survey foods (FNDDS) 2021-2023, public domain

Usage: build_food_db.py --cofid cofid.xlsx --off en.openfoodfacts.org.products.csv.gz --out foods.db
Requires: pip install openpyxl
"""
import argparse
import gzip
import math
import re
import sqlite3
import unicodedata
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from pathlib import Path
from statistics import median, median_low, quantiles

import openpyxl

from add_menus import add_menus, plain
from group_foods import group_foods, words

SCHEMA_VERSION = 1
FROM_A_RECIPE, FROM_PACKS = 1, 2
SOURCE_COFID, SOURCE_OFF = 0, 1
KIND_AS_EATEN, KIND_UNCOOKED, KIND_COOKED, KIND_WITH_MILK = 0, 1, 2, 3
RICHEST_SOFT_DRINK = 75
LIGHTEST_FILLING_FOOD = 60

# CoFID has one latte for every coffee with milk, at two thirds of what coffee shops publish, and one hot chocolate.
# Its lagers and its average bitter have less energy than the labels of what people drink. staples.txt has better ones.
REPLACED_BY_STAPLES = {"17-632", "17-790", "17-749", "17-751", "17-506"}

# CoFID's groups of drinks, alcohol, cow's milk, other milk, milk drinks and fruit juice.
DRINKS = ("P", "Q", "BA", "BC", "BH", "FC")
POWDER = re.compile(r"\b(powder|dried)\b(?!.*made up)", re.I)

MILKS = ("Semi-skimmed milk", "Whole milk", "Skimmed milk", "Oat milk", "Soya milk", "Almond milk", "Coconut milk")

SCHEMA = """
CREATE TABLE food(
  id INTEGER PRIMARY KEY,
  group_id INTEGER NOT NULL,        -- variants of one food (raw, boiled...) share the id of the primary row
  is_primary INTEGER NOT NULL,
  source INTEGER NOT NULL,
  code TEXT NOT NULL,               -- barcode, or a stable slug for CoFID foods and food from menus
  name TEXT NOT NULL,
  brand TEXT,
  state_kind INTEGER NOT NULL,      -- 0 as eaten, 1 uncooked, 2 cooked, 3 with the milk of the label
  state_label TEXT,
  yield_factor REAL,                -- weight of this state per gram of the uncooked state
  category TEXT NOT NULL,           -- CoFID food group, or coarse product category
  is_liquid INTEGER NOT NULL,
  kcal REAL NOT NULL, protein REAL NOT NULL, carbs REAL NOT NULL, fat REAL NOT NULL,
  sugar REAL, saturates REAL, fibre REAL, salt REAL,
  serving_g REAL,                   -- missing for food from a menu that doesn't say what it weighs
  serving_label TEXT, pack_g REAL,
  pieces TEXT,                      -- "Medium egg=50;Large egg=57"
  rank REAL NOT NULL,               -- 0..1 prior for search ranking
  is_worked_out INTEGER NOT NULL DEFAULT 0  -- 1 when the values are added up from a typical recipe, 2 when they are the middle of many packs
);
"""

# ---------------------------------------------------------------- CoFID

COOKED = re.compile(
    r"^(boiled|grilled|baked|roast|fried|stewed|steamed|poached|casseroled|braised|microwaved|barbecued|"
    r"stir-fried|dry-fried|toasted|cooked|pot-roasted|pressure cooked|deep-fried|scrambled|griddled|re-?heated)", re.I)
UNCOOKED = re.compile(r"^(raw|uncooked)$", re.I)
SKIP_ROW = re.compile(
    r"weighed (with|as|whole)|^Milk, human|(?<!un)salted water|\bfat only\b|^Giblets|boiled in salted", re.I)


def number(value):
    """CoFID uses Tr for trace, N for present-but-unknown, and brackets for estimates."""
    if value is None:
        return None
    text = str(value).strip().strip("[]()")
    if text == "Tr":
        return 0.0
    try:
        return float(text)
    except ValueError:
        return None


@dataclass
class Row:
    code: str
    name: str
    group: str
    water: float
    kcal: float
    protein: float
    carbs: float
    fat: float
    sugar: float = None
    saturates: float = None
    fibre: float = None
    salt: float = None
    is_worked_out: int = 0


def label_carbohydrate(carbs, starch, sugars, disaccharides):
    """CoFID states carbohydrate as monosaccharide equivalents; food labels state actual weight.

    Converting keeps staples comparable with packets: starch / 1.10, disaccharides / 1.05.
    """
    if carbs is None or starch is None:
        return carbs, sugars
    starch_like = min(starch, carbs)
    other = max(0.0, carbs - starch_like)
    pairs = min(disaccharides, other)
    label_carbs = starch_like / 1.10 + (other - pairs) + pairs / 1.05
    label_sugars = None if sugars is None else max(0.0, sugars - pairs) + pairs / 1.05
    return label_carbs, label_sugars


def read_cofid(path):
    book = openpyxl.load_workbook(path, read_only=True)

    def sheet(title):
        rows = list(book[title].iter_rows(values_only=True))
        header = [str(h).strip() if h else "" for h in rows[0]]
        return header, [r for r in rows[3:] if r[0]]

    header, minerals = sheet("1.4 Inorganics")
    sodium_col = next(i for i, h in enumerate(header) if h.startswith("Sodium"))
    sodium = {(r[0], r[1]): number(r[sodium_col]) for r in minerals}

    header, proximates = sheet("1.3 Proximates")
    col = {h: i for i, h in enumerate(header)}
    result = []
    for r in proximates:
        get = lambda title: number(r[col[title]])
        kcal, protein, fat, carbs = (get(t) for t in (
            "Energy (kcal) (kcal)", "Protein (g)", "Fat (g)", "Carbohydrate (g)"))
        if None in (kcal, protein, fat, carbs):
            # Tea and herbal infusions list energy as trace; anything else incomplete is unusable.
            continue
        disaccharides = sum(get(t) or 0 for t in ("Sucrose (g)", "Maltose (g)", "Lactose (g)"))
        carbs, sugar = label_carbohydrate(carbs, get("Starch (g)"), get("Total sugars (g)"), disaccharides)
        fibre = get("AOAC fibre (g)")
        if fibre is None and get("NSP (g)") is not None:
            fibre = get("NSP (g)") * 1.33  # published NSP to AOAC approximation
        na = sodium.get((r[0], r[1]))
        result.append(Row(r[0], re.sub(r"\s+", " ", r[1]).strip(), r[3], get("Water (g)") or 0, kcal, protein, carbs,
                          fat, sugar, get("Satd FA /100g fd (g)"), fibre, None if na is None else na * 2.5 / 1000))
    return result


@dataclass
class Group:
    name: str
    aliases: str
    category: str
    states: list            # (label, kind, Row)
    pieces: str = None
    rank: float = 0.3
    slug: str = field(default=None)

    def __post_init__(self):
        self.slug = self.slug or slug(self.name)


def state_kind(label):
    if label in ("Raw", "Dry"):
        return KIND_UNCOOKED
    if label in ("As eaten", "Fresh", "Canned, drained", "Pickled"):
        return KIND_AS_EATEN
    if label in MILKS:
        return KIND_WITH_MILK
    return KIND_COOKED


NUTRIENTS = ("kcal", "protein", "carbs", "fat", "sugar", "saturates", "fibre", "salt")
PART_OF_RECIPE = re.compile(r"(\d+) (\D+)")
NAME_KEEPING_SLUG = re.compile(r"(.+) \(([a-z0-9-]+)\)")


def add_up(name, category, parts):
    """The food made of [parts], which are grams and rows. Nutrients that one of them doesn't tell count as none of it."""
    total = sum(grams for grams, _ in parts)
    amounts = [sum(grams * (getattr(row, nutrient) or 0) for grams, row in parts) / total for nutrient in NUTRIENTS]
    return Row("", name, category, 0, *amounts, is_worked_out=FROM_A_RECIPE)


class Packs:
    """What the packs of all brands say that have the same name."""

    SAYS_NOTHING = {"and", "the", "with", "of", "in", "british"}
    FEWEST_BRANDS = 4
    MOST_APART, HARDLY_ANY_KCAL = 1.9, 15

    def __init__(self, products):
        self.by_name = defaultdict(lambda: defaultdict(list))
        for product in products:
            brand = product["brand"] or ""
            self.by_name[self.key(product["name"]) - self.key(brand)][brand].append(product)

    def key(self, name):
        return frozenset(word for word in words(name) if word not in self.SAYS_NOTHING and not word.isdigit())

    def middle(self, name, category, names):
        """Every brand counts once, however many of its packs were typed in."""
        brands = defaultdict(list)
        for key in {self.key(each) for each in names}:
            for brand, products in self.by_name[key].items():
                brands[brand] += products
        if len(brands) < self.FEWEST_BRANDS:
            raise ValueError(f"Only {len(brands)} brands sell {names}")

        def said(nutrient):
            known = [[p[nutrient] for p in products if p[nutrient] is not None] for products in brands.values()]
            return [median(amounts) for amounts in known if amounts]

        def middle_of(nutrient):
            amounts = said(nutrient)
            return median(amounts) if amounts else None

        lower, _, upper = quantiles(said("kcal"), n=4, method="inclusive")
        if upper > self.MOST_APART * (lower + self.HARDLY_ANY_KCAL):
            raise ValueError(f"{name}: brands say anything from {lower:.0f} to {upper:.0f} kcal, so their middle would be neither")
        return Row("", name, category, 0, *map(middle_of, NUTRIENTS), is_worked_out=FROM_PACKS)


class StaplesReader:
    """Reads staples.txt, which says at its top how it is written."""

    def __init__(self, rows, packs):
        self.packs = packs
        self.by_code, self.by_name, self.ingredients = {}, {}, {}
        for row in rows:
            self.by_code.setdefault(row.code, row)
            self.by_name[row.name] = row
        self.category = None

    def read(self, text):
        groups = []
        for line in text.splitlines():
            if line.startswith("@"):
                name, values = line[1:].split(" = ")
                self.ingredients[name] = self.row(name, values)
            elif line.startswith("["):
                self.category = line.strip("[]")
            elif line.strip() and not line.startswith("#"):
                groups.append(self.group(*(part.strip() for part in line.split("|"))))
        return groups

    def row(self, name, values):
        if values.startswith("~"):
            return self.by_name[values[1:]]
        if values[0] in "*?":
            nutrients = [float(value) for value in values[1:].split(",")]
            water = nutrients.pop() if len(nutrients) > len(NUTRIENTS) else 0
            return Row("", name, self.category, water, *nutrients, is_worked_out=FROM_A_RECIPE if values[0] == "?" else 0)
        if values[0] == "%":
            return self.packs.middle(name, self.category, (values[1:] or name).split(", "))
        if PART_OF_RECIPE.match(values):
            return add_up(name, self.category, self.parts(values))
        return self.by_code[values]

    def parts(self, recipe):
        found = (PART_OF_RECIPE.fullmatch(part).groups() for part in recipe.split(" + "))
        return [(int(grams), self.ingredients[ingredient]) for grams, ingredient in found]

    def group(self, name, aliases, states, pieces):
        kept = NAME_KEEPING_SLUG.fullmatch(name)
        name, slug = kept.groups() if kept else (name, None)
        values = dict(state.strip().split("=", 1) for state in states.split(";"))
        if "Milk" in values:
            recipe = values.pop("Milk")
            values = {milk: values.get(milk) or recipe.replace(" milk", f" {milk.lower()}") for milk in MILKS}
        found = [(label, state_kind(label), self.row(name, value)) for label, value in values.items()]
        category = next((row.group for _, _, row in found if row.code), self.category)
        return Group(name, aliases, category, found, self.weigh(pieces, next(iter(values.values()))), rank=1.0, slug=slug)

    def weigh(self, pieces, recipe):
        """A piece without a weight is the whole of the recipe."""
        named = [piece.strip() for piece in pieces.split(";") if piece.strip()]
        return ";".join(piece if "=" in piece else f"{piece}={sum(grams for grams, _ in self.parts(recipe))}" for piece in named) or None


def auto_group(rows, used):
    """Groups remaining CoFID rows that differ only by cooking method."""
    buckets = defaultdict(list)
    for row in rows:
        if (row.code, row.name) in used or SKIP_ROW.search(row.name):
            continue
        base, method = [], None
        for segment in row.name.split(", "):
            if method is None and base and (COOKED.match(segment) or UNCOOKED.match(segment)):
                method = segment
            else:
                base.append(segment)
        buckets[", ".join(base)].append((method, row))
    groups = []
    for base, members in buckets.items():
        states = []
        for method, row in members:
            if method is None:
                label, kind = "As eaten", KIND_AS_EATEN
            elif UNCOOKED.match(method):
                label, kind = "Raw", KIND_UNCOOKED
            else:
                label = re.sub(r" in unsalted water|, medium-rare", "", method)
                label = label[0].upper() + label[1:]
                kind = KIND_COOKED
            states.append((label, kind, row))
        states.sort(key=lambda s: ({KIND_UNCOOKED: 0, KIND_AS_EATEN: 1, KIND_COOKED: 2}[s[1]], len(s[0])))
        if len(states) == 1 and states[0][1] == KIND_UNCOOKED and states[0][2].group[0] in "FGHDO":
            # Fruit, nuts, herbs: "raw" is simply how it is eaten unless a cooked row exists.
            if states[0][2].group[0] in "FGH":
                states = [("As eaten", KIND_AS_EATEN, states[0][2])]
        groups.append(Group(base, "", states[0][2].group, states))
    return groups


def yield_factor(uncooked, cooked, category):
    """Grams of cooked food made by one gram of uncooked food.

    Meat, fish and eggs lose water and fat but keep protein; plants keep their non-fat dry matter.
    """
    if category[0] in "MJC":
        ratio = uncooked.protein / cooked.protein if cooked.protein > 3 else None
    else:
        dry = lambda r: 100 - r.water - r.fat
        ratio = dry(uncooked) / dry(cooked) if dry(cooked) > 1 else None
    if ratio is None or not 0.35 <= ratio <= 4.5:
        return None
    return round(ratio, 3)


# ---------------------------------------------------------------- Open Food Facts

def clean_text(text, limit):
    if not text:
        return None
    text = unicodedata.normalize("NFC", text)
    for entity, char in (("&quot;", '"'), ("&amp;", "&"), ("&#39;", "'"), ("&lt;", "<"), ("&gt;", ">")):
        text = text.replace(entity, char)
    text = re.sub(r"\s+", " ", re.sub("[®™©]", "", text).replace("’", "'").replace("‘", "'")).strip(" ,;-.")
    if len(text) > 6 and (text.isupper() or text.islower()):
        text = re.sub(r"[^\W\d_]+('[a-z]+)?", lambda m: m.group(0).capitalize(), text.lower())
    return text[:limit].strip() or None


COMPANY = re.compile(r",?\s+(foods?\s+)?((uk|gb)\s+)?(ltd|limited|plc|inc|llc|gmbh( & co\.? kg)?|s\.?p\.?a)\.?$", re.I)


def clean_brand(text):
    """'H J Heinz Foods UK Ltd' -> 'H J Heinz'. A pack shows the brand, not the company that owns it."""
    brand = clean_text(text, 40)
    return brand and (COMPANY.sub("", brand).strip(" ,") or brand)


SHOPS = {
    "coop": "Co-op", "the coop": "Co-op", "marks spencer": "M&S", "marks spencer hall": "M&S", "marks spencer foods": "M&S", "by sainsburys": "Sainsbury's",
}
FEWEST_OF_A_BRAND = 3
WORD = re.compile(r"[^\W\d_]{2,}")


def spell_alike(products):
    """Whoever adds a product types its names anew: "TESCO", "tesco" and "Tesco", or "Cheese" as the brand of some cheese."""
    said = lambda name: re.sub(r"[\W_]+", " ", plain(name or "")).strip()
    brands, spellings = defaultdict(Counter), defaultdict(Counter)
    for p in products:
        brands[said(p["brand"])][p["brand"]] += 1
        for word in WORD.findall(p["name"]):
            spellings[word.lower()][word] += 1
    usual = lambda counts: max(counts, key=counts.get)
    calm = lambda word: usual(spellings[word.group().lower()]) if word.group().isupper() else word.group()
    for p in products:
        name, brand = WORD.sub(calm, p["name"]), said(p["brand"])
        p["name"] = name[0].upper() + name[1:]
        if brand:
            says_nothing = brand == said(name) and brands[brand].total() < FEWEST_OF_A_BRAND
            p["brand"] = None if says_nothing else SHOPS.get(brand) or usual(brands[brand])


CATEGORIES = [  # first match wins; values reuse CoFID's first-letter scheme where one fits
    ("Q", r"en:(alcoholic-beverages|beers|wines|spirits|ciders)"),
    ("AD", r"en:(pastas|noodles)"),
    ("AC", r"en:rices"),
    ("AI", r"en:(breakfast-cereals|mueslis|porridge)"),
    ("AF", r"en:breads"),
    ("AM", r"en:(biscuits|biscuits-and-cakes|cakes|pastries)"),
    ("SN", r"en:(crisps|salty-snacks|chips-and-fries)"),
    ("SEA", r"en:(chocolates|confectioneries|candies|chocolate-candies)"),
    ("P", r"en:(beverages|plant-based-milk-alternatives|juices)"),
    ("BA", r"en:milks"),
    ("BL", r"en:cheeses"),
    ("BN", r"en:(yogurts|fermented-milk-products)"),
    ("WC", r"en:(sauces|condiments|dressings)"),
    ("OC", r"en:(vegetable-oils|olive-oils)"),
    ("OA", r"en:(butters|margarines|spreadable-fats)"),
    ("MA", r"en:(meats|sausages|hams|poultries|chickens)"),
    ("JA", r"en:(seafood|fishes)"),
    ("WA", r"en:soups"),
    ("MR", r"en:meals"),
    ("DB", r"en:(legumes|pulses)"),
    ("F", r"en:fruits(,|$)"),
    ("DG", r"en:vegetables(,|$)"),
    ("GA", r"en:nuts(,|$)"),
]
CATEGORIES = [(c, re.compile(p)) for c, p in CATEGORIES]
QUANTITY = re.compile(r"([\d.,]+)\s*(kg|g|ml|cl|l|litres?|grams?)\b", re.I)


def product_category(tags):
    for code, pattern in CATEGORIES:
        if pattern.search(tags or ""):
            return code
    return "X"


def parse_quantity(text):
    """'4 x 125 g' -> 500, '1.5L' -> 1500."""
    if not text:
        return None, False
    m = QUANTITY.search(text)
    if not m:
        return None, False
    try:
        amount = float(m.group(1).replace(",", "."))
    except ValueError:
        return None, False
    unit = m.group(2).lower()
    scale = {"kg": 1000, "cl": 10}.get(unit, 1000 if unit.startswith("l") else 1)
    amount *= scale
    multi = re.search(r"(\d+)\s*[x×]\s*$", text[:m.start()], re.I)
    if multi:
        amount *= int(multi.group(1))
    return (amount if 0 < amount <= 20000 else None), unit in ("ml", "cl") or unit.startswith("l")


def plausible(kcal, protein, carbs, fat, fibre, category):
    if not (0 <= kcal <= 905 and all(0 <= x <= 100.5 for x in (protein, carbs, fat))):
        return False
    if protein + carbs + fat > 104:
        return False
    if category == "Q":
        return True
    expected = 4 * protein + 4 * carbs + 9 * fat + 2 * (fibre or 0)
    # Polyols and rounding explain small gaps; larger ones are almost always typing errors.
    return abs(expected - kcal) <= max(25, 0.2 * max(expected, kcal))


OFF_COLUMNS = (
    "code", "product_name", "brands", "quantity", "categories_tags", "serving_size", "serving_quantity",
    "product_quantity", "unique_scans_n", "energy-kcal_100g", "energy-kj_100g", "energy_100g", "proteins_100g",
    "carbohydrates_100g", "fat_100g", "sugars_100g", "saturated-fat_100g", "fiber_100g", "salt_100g")


def uk_rows(path):
    """Streams UK products from the export (plain or gzipped) without loading it into memory."""
    opener = gzip.open if path.suffix == ".gz" else open
    with opener(path, "rb") as lines:
        header = next(lines).decode().rstrip("\n").split("\t")
        wanted = [header.index(c) for c in OFF_COLUMNS]
        countries = header.index("countries_tags")
        for line in lines:
            if b"en:united-kingdom" not in line:
                continue
            cells = line.decode("utf-8", "replace").rstrip("\n").split("\t")
            if len(cells) == len(header) and "en:united-kingdom" in cells[countries]:
                yield [cells[i] or None for i in wanted]


def read_off(path):
    stats = defaultdict(int)

    def num(value):
        try:
            out = float(value)
            return out if math.isfinite(out) and out >= 0 else None
        except (TypeError, ValueError):
            return None

    products = {}
    for (code, name, brand, quantity, tags, serving, serving_q, product_q, scans, kcal, kj, energy,
         protein, carbs, fat, sugar, saturates, fibre, salt) in uk_rows(path):
        stats["uk"] += 1
        code = (code or "").strip()
        name, brand = clean_text(name, 90), clean_brand((brand or "").split(",")[0])
        if not code.isdigit() or not 7 <= len(code) <= 14 or not name or len(name) < 3:
            stats["bad name or code"] += 1
            continue
        protein, carbs, fat = num(protein), num(carbs), num(fat)
        kcal = num(kcal)
        if kcal is None:
            kilojoules = num(kj) or num(energy)
            kcal = kilojoules / 4.184 if kilojoules is not None else None
        fibre = num(fibre)
        category = product_category(tags)
        if None in (kcal, protein, carbs, fat) or not plausible(kcal, protein, carbs, fat, fibre, category):
            stats["implausible nutrition"] += 1
            continue
        sugar, saturates, salt = num(sugar), num(saturates), num(salt)
        pack, pack_liquid = parse_quantity(quantity)
        serving_g = num(serving_q)
        if serving_g is not None and not 0.5 <= serving_g <= 1500:
            serving_g = None
        liquid = pack_liquid or bool(re.search(r"\d\s*(ml|cl)\b", serving or "", re.I)) or category == "P" and kcal < RICHEST_SOFT_DRINK
        products[code] = dict(
            code=code, name=name, brand=brand, category=category, liquid=liquid, kcal=kcal, protein=protein,
            carbs=carbs, fat=fat,
            sugar=sugar if sugar is not None and sugar <= carbs + 0.5 else None,
            saturates=saturates if saturates is not None and saturates <= fat + 0.5 else None,
            fibre=fibre if fibre is not None and fibre <= 100 else None,
            salt=salt if salt is not None and salt <= 100 else None,
            serving_g=serving_g, serving_label=clean_text(serving, 40) if serving_g else None,
            pack_g=num(product_q) if num(product_q) and num(product_q) <= 20000 else pack,
            scans=num(scans) or 0)
    spell_alike(products.values())
    stats["kept"] = len(products)
    print("Open Food Facts:", dict(stats))
    return list(products.values())


# ---------------------------------------------------------------- output

def slug(name):
    return re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-")


def unique_by_slug(groups):
    """Slugs identify foods in the user's diary, so they must be unique. Staples come first and win."""
    seen, result = {}, []
    for group in groups:
        if group.slug in seen:
            print(f"Skipping duplicate {group.name!r} {[s[2].name for s in group.states]}")
            continue
        seen[group.slug] = group
        result.append(group)
    return result


def rounded(value, digits=2):
    return None if value is None else round(value, digits)


def filling_words(staples):
    """What foods with calories are called, such as "bacon" and "bread"."""
    kind = lambda group: words(group.name.split(",")[0])[-1]
    light = {kind(g) for g in staples if min(r.kcal for _, _, r in g.states) < LIGHTEST_FILLING_FOOD}
    return {kind(g) for g in staples} - light - {"sugar", "flake", "powder"}  # "zero sugar", "sea salt flakes" and "electrolyte powder"


def lacks_nutrition(product, filling):
    """Water and tea have no calories, but for a loaf of bread that only means that nobody typed them in."""
    said = words(product["name"])
    return product["kcal"] == 0 and not product["liquid"] and product["category"] not in ("P", "Q") and bool(said) and said[-1] in filling


FEWEST_THAT_AGREE = 3


def unlike_most_others(products):
    """Mostly typing errors, such as a Mars bar with 199 kcal per 100 g where eight others have 442. Gives what the others have for each barcode."""
    copies = defaultdict(list)
    for p in products:
        if p["brand"]:
            brand = frozenset(words(p["brand"]))
            copies[frozenset(words(p["name"])) - brand, brand].append(p)
    for alike in copies.values():
        usual = median_low(p["kcal"] for p in alike)
        others = [p for p in alike if abs(p["kcal"] - usual) > max(10, usual / 10)]
        if len(alike) - len(others) >= max(FEWEST_THAT_AGREE, len(others) + 1):
            yield from ((p["code"], usual) for p in others)


PLANT_DRINK = re.compile(r"\b(soya|soy|oat|oatly|almond|coconut|hazelnut|cashew|rice)\b")
NO_PLANT_MILK = re.compile(r"\b(milk|mylk|yog\w*|cream|single|double|water|juice|shake\w*|coffee|latte|mocha|frapp\w*|iced|espresso|kefir|smoothi?e|sauce|soup|wine|hydrate|powder|matcha|chai|breakfast)\b")


def is_called_milk(product):
    """No pack of soya milk may say "milk" (only "soya drink"), but everyone does."""
    name = plain(product["name"])
    return (product["category"] == "P" and product["liquid"] and product["kcal"] < 90
            and bool(PLANT_DRINK.search(f"{name} {plain(product['brand'] or '')}")) and not NO_PLANT_MILK.search(name))


def build(cofid_path, off_path, staples_path, out_path):
    rows = read_cofid(cofid_path)
    products = read_off(off_path) if off_path else []
    staples = StaplesReader(rows, Packs(products)).read(staples_path.read_text())
    used = {(r.code, r.name) for g in staples for _, _, r in g.states}
    groups = unique_by_slug(staples + auto_group([r for r in rows if r.code not in REPLACED_BY_STAPLES], used))
    filling = filling_words(staples)
    products = [p for p in products if not lacks_nutrition(p, filling)]

    out_path.unlink(missing_ok=True)
    db = sqlite3.connect(out_path)
    db.executescript("PRAGMA page_size=4096; PRAGMA journal_mode=OFF;" + SCHEMA)
    placeholders = ",".join("?" * 26)
    insert = f"INSERT INTO food VALUES({placeholders})"
    next_id, search_rows = 1, []

    for group in groups:
        primary = next_id
        uncooked = next((r for _, kind, r in group.states if kind == KIND_UNCOOKED), None)
        for index, (label, kind, r) in enumerate(group.states):
            factor = 1.0 if kind == KIND_UNCOOKED else (
                yield_factor(uncooked, r, group.category) if uncooked and kind == KIND_COOKED else None)
            db.execute(insert, (
                next_id, primary, int(index == 0), SOURCE_COFID, group.slug, group.name, None, kind,
                None if label == "As eaten" else label, factor, group.category, int(r.group.startswith(DRINKS) and not POWDER.search(group.name)),
                rounded(r.kcal, 1), rounded(r.protein), rounded(r.carbs), rounded(r.fat), rounded(r.sugar),
                rounded(r.saturates), rounded(r.fibre), rounded(r.salt), None, None, None, group.pieces, group.rank, int(r.is_worked_out)))
            next_id += 1
        search_rows.append((primary, plain(group.name), "", group.aliases))

    top = max((p["scans"] for p in products), default=1) or 1
    usual_kcal, doubts = dict(unlike_most_others(products)), []
    for p in sorted(products, key=lambda p: (-p["scans"], p["code"])):
        rank = 0.65 * math.log1p(p["scans"]) / math.log1p(top)
        db.execute(insert, (
            next_id, next_id, 1, SOURCE_OFF, p["code"], p["name"], p["brand"], KIND_AS_EATEN, None, None,
            p["category"], int(p["liquid"]), rounded(p["kcal"], 1), rounded(p["protein"]), rounded(p["carbs"]),
            rounded(p["fat"]), rounded(p["sugar"]), rounded(p["saturates"]), rounded(p["fibre"]), rounded(p["salt"]),
            p["serving_g"], p["serving_label"], p["pack_g"], None, round(rank, 3), 0))
        if p["code"] in usual_kcal:
            doubts.append((next_id, rounded(usual_kcal[p["code"]], 1)))
        else:
            search_rows.append((next_id, plain(p["name"]), plain(p["brand"] or ""), "milk" if is_called_milk(p) else ""))
        next_id += 1

    db.executescript("""
      CREATE INDEX food_code ON food(code) WHERE source = 1;
      CREATE UNIQUE INDEX food_slug ON food(code) WHERE source = 0 AND is_primary = 1;
      CREATE INDEX food_group ON food(group_id) WHERE is_primary = 0;
      CREATE VIRTUAL TABLE food_search USING fts5(
        name, brand, aliases, content='', columnsize=1, detail=column,
        tokenize="unicode61 remove_diacritics 2", prefix='1 2 3');
      CREATE TABLE doubt(food_id INTEGER PRIMARY KEY, usual_kcal REAL NOT NULL);
      CREATE TABLE word(text TEXT PRIMARY KEY, uses INTEGER NOT NULL) WITHOUT ROWID;
      CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID;
    """)
    db.executemany("INSERT INTO food_search(rowid, name, brand, aliases) VALUES(?,?,?,?)", search_rows)
    db.execute("INSERT INTO food_search(food_search) VALUES('optimize')")
    db.executemany("INSERT INTO doubt VALUES(?,?)", doubts)
    # Vocabulary for spelling correction: words common enough not to be typos themselves.
    db.executescript("""
      CREATE VIRTUAL TABLE temp.vocab USING fts5vocab(main, food_search, row);
      INSERT INTO word SELECT term, doc FROM temp.vocab
        WHERE length(term) >= 4 AND term GLOB '[a-z]*' AND NOT term GLOB '*[^a-z]*'
          AND doc >= 4;
    """)
    curated = {w for g in groups for w in re.findall(r"[a-z]{4,}", f"{g.name} {g.aliases}".lower())}
    db.executemany("INSERT OR IGNORE INTO word VALUES(?, 4)", [(w,) for w in sorted(curated)])
    db.executemany("INSERT INTO meta VALUES(?,?)", [("schema", str(SCHEMA_VERSION)), ("foods", str(next_id - 1))])
    db.commit()
    add_menus(db)
    group_foods(db)
    db.execute("VACUUM")
    db.close()
    grouped = sum(len(g.states) > 1 for g in groups)
    print(f"Staples {len(staples)}, CoFID foods {len(groups)} ({grouped} with several states), products {len(products)}, {len(doubts)} of them only found by barcode")
    print(f"{out_path}: {out_path.stat().st_size / 1e6:.1f} MB")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--cofid", required=True, type=Path)
    parser.add_argument("--off", type=Path)
    parser.add_argument("--staples", type=Path, default=Path(__file__).with_name("staples.txt"))
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()
    build(args.cofid, args.off, args.staples, args.out)
