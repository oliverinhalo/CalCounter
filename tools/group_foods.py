#!/usr/bin/env python3
"""Finds the products that are just another kind of an everyday food, such as Gala and Pink Lady apples.

Adds two tables to foods.db: `kind` links each of those products to its staple, and `spread` holds how much energy the
kinds have, for staples whose kinds differ. build_food_db.py runs this last; run on its own it regroups a database.

Usage: group_foods.py app/src/main/assets/foods.db [--list]
"""
import argparse
import re
import sqlite3
import unicodedata
from collections import defaultdict
from dataclasses import dataclass, field

SCHEMA = """
DROP TABLE IF EXISTS kind;
DROP TABLE IF EXISTS spread;
CREATE TABLE kind(food_id INTEGER PRIMARY KEY, staple_id INTEGER NOT NULL);
CREATE TABLE spread(
  staple_id INTEGER PRIMARY KEY,
  low REAL NOT NULL, high REAL NOT NULL  -- kcal per 100 g; the app counts the high end when the kind isn't known
);
"""

FRUIT_AND_VEGETABLES = ("FA", "D")
FEWEST_KINDS = 3
LOW_END, HIGH_END = 0.1, 0.8
LEAST_ABOVE_STAPLE, MOST_ABOVE_STAPLE = 1.04, 1.15

SPELLINGS = {
    "chillies": "chilli", "chilies": "chilli", "loaves": "loaf", "halves": "half", "leaves": "leaf", "yoghurt": "yogurt",
    "yoghourt": "yogurt", "hummus": "houmous", "humous": "houmous", "mayo": "mayonnaise", "wholewheat": "wholemeal",
    "shrimps": "prawn", "shrimp": "prawn", "beanz": "bean", "pittas": "pitta", "pita": "pitta", "bbq": "barbecue",
}
SINGULAR = {"asparagus", "couscous", "houmous", "molasses", "swiss", "haggis"}

# Part of a staple's name that a shop leaves out.
OPTIONAL = set("""
    skinless sliced fillet lean drained canned frozen fresh plain type cheese standard soft white small cooked takeaway
    fast food shop fried luxury thick dried no topside loin leg steak
""".split())

# Words that food tables use, but that don't make a product another food.
NEUTRAL = set("""
    salted slice sliced cooked range white red pink green black yellow brown purple golden dark sweet crunchy chopped
    natural the style large small medium big baby mini whole original frozen fresh freshly fine of dry dried creamy
    peeled squeezed rich mature vine cut unsalted plain ready to eat thick premium real luxury lean soft boneless
    piece wild english traditional french irish greek italian spanish welsh cornish swiss dutch scottish yorkshire
    long diced flaked ripe half best new original summer winter royal rose crisp crispy loaf bag pot tray joint
    stick family skinless raw uncooked cooking in salad size free made hand boiled steamed trimmed topped top tail
    hard on a no10 star king prime class pack 1 2 3 4 5 6 semi skimmed extra virgin spreadable double clotted dairy
    split drained seedless grated shredded ground finger button tender stem leaf thin ridge crinkle farmhouse tip
    deep blue pearl drink cooky uht pasteurised strength special meat breast
""".split())

# Words that food tables don't use, but that do make a product another food.
OTHER_FOOD = set("""
    juice smoothie puree cloudy pressed still sparkling infused flavour flavoured vegan plant protein passata spiced
    caramelised millionaire katsu sourdough gluten lactose toastie fusilli penne kombucha isotonic sport cooler splash
""".split())

# A shop never means the white one by these.
NOT_WHITE = {"brown", "dark", "wholemeal", "wholegrain", "green", "red", "50"}

# Staples whose name can't be shortened by the words in OPTIONAL, or can be shortened more.
NEEDED = {
    "White chocolate": "white chocolate",
    "Steak pie": "steak pie",
    "Tuna steak": "tuna steak",
    "Tuna in brine, drained": "tuna",
    "White roll, soft": "white roll",
    "Toffees": "toffees dairy",
    "Bourbon biscuits": "bourbon cream",
    "Tiger bread": "tiger",
}

# What a kind may add to the name of one particular staple.
ALLOWED = {
    "Baked beans": "rich tomato sauce",
    "Porridge oats": "rolled jumbo scottish oat",
    "Tomato ketchup": "sauce",
    "Orange juice": "pure smooth bit with juicy pressed from concentrate not",
    "Apple juice": "pure cloudy clear pressed from concentrate not",
    "Olive oil": "mild",
    "Ham": "smoked honey roast wafer breaded cured crumbed",
    "Milk, semi-skimmed": "lactose fat",
    "Milk, skimmed": "lactose fat",
    "Milk, whole": "lactose fat",
    "Potato crisps": "ready salted sea salt",
    "Tiger bread": "bloomer roll loaf",
    "Sea salt crackers": "black pepper rosemary",
    "Chocolate rice cakes": "milk dark",
    "Prawn linguine": "king",
    "Battered cod fillet": "beer",
    "Chow mein sauce": "stir fry",
    "Black bean sauce": "stir fry",
    "Teriyaki sauce": "stir fry",
}


def words(text):
    text = unicodedata.normalize("NFD", text.lower().replace("'", "").replace("’", "").replace("&", " and "))
    text = "".join(c for c in text if unicodedata.category(c) != "Mn")
    return [singular(w) for w in re.split(r"[^a-z0-9%]+", text) if w]


def singular(word):
    if word in SPELLINGS:
        return SPELLINGS[word]
    if word in SINGULAR:
        return word
    if len(word) > 4 and word.endswith("ies"):
        return word[:-3] + "y"
    if len(word) > 4 and word.endswith("oes"):
        return word[:-2]
    if len(word) > 3 and word.endswith("s") and not word.endswith("ss"):
        return word[:-1]
    return word


@dataclass
class Staple:
    id: int
    name: str
    category: str
    nutrients: tuple
    named: frozenset = field(init=False)
    needed: frozenset = field(init=False)
    allowed: frozenset = field(init=False)

    def __post_init__(self):
        self.named = frozenset(words(self.name))
        self.needed = frozenset(words(NEEDED.get(self.name, ""))) or (self.named - OPTIONAL) or self.named
        self.allowed = self.named | frozenset(words(ALLOWED.get(self.name, "")))


def names_another(staple, said, named_staples):
    """'Sweet potato wedges' name sweet potatoes, so they aren't potato wedges."""
    if "white" in staple.named and said & NOT_WHITE:
        return True
    return any(not other.needed <= staple.allowed for other in named_staples)


def is_close(staple, product):
    """Whether two foods are so alike that it hardly matters which one was eaten."""
    margins = ((12, 0.2), (2.5, 0.25), (4, 0.25), (2, 0.25))  # least margin and share, for kcal, protein, carbs and fat
    return all(abs(p - s) <= max(least, share * s) for s, p, (least, share) in zip(staple, product, margins))


def find_kinds(staples, products, table_words):
    other_foods = (table_words - NEUTRAL) | OTHER_FOOD
    by_word = defaultdict(list)
    for staple in staples:
        by_word[min(staple.needed)].append(staple)
    kinds = defaultdict(list)
    for product_id, name, is_drink, nutrients in products:
        said = set(words(name))
        named = [s for w in said for s in by_word[w] if s.needed <= said]
        fitting = [
            s for s in named
            if not (is_drink and s.category.startswith(FRUIT_AND_VEGETABLES))
            and not (said - s.allowed) & other_foods and is_close(s.nutrients, nutrients) and not names_another(s, said, named)
        ]
        if fitting:
            best = max(fitting, key=lambda s: (len(s.named & said), -len(s.named), -abs(s.nutrients[0] - nutrients[0])))
            kinds[best.id].append((product_id, name, nutrients[0]))
    return {staple: found for staple, found in kinds.items() if len(found) >= FEWEST_KINDS}


def spread(staple, kinds):
    """The energy of a low and a high kind, or None when it's hardly more than the staple's own."""
    staple_kcal, *grams = staple.nutrients
    most_above = min(MOST_ABOVE_STAPLE, 100 / max(sum(grams), 1))  # 100 g can't hold more than 100 g of nutrients
    energies = sorted([staple_kcal] + [kcal for _, _, kcal in kinds])
    low, high = (energies[round(share * (len(energies) - 1))] for share in (LOW_END, HIGH_END))
    if high <= staple_kcal * LEAST_ABOVE_STAPLE:
        return None
    return round(min(low, staple_kcal), 1), round(min(high, staple_kcal * most_above), 1)


def group_foods(db, verbose=False):
    nutrients = "kcal, protein, carbs, fat"
    staples = [Staple(id, name, category, tuple(n)) for id, name, category, *n in db.execute(
        f"SELECT id, name, category, {nutrients} FROM food WHERE source = 0 AND is_primary = 1 AND rank >= 1 AND is_worked_out != 1")]
    products = [(id, name, is_drink, tuple(n)) for id, name, is_drink, *n in db.execute(
        f"SELECT id, name, is_liquid OR category = 'P', {nutrients} FROM food WHERE source = 1")]
    table_words = {w for name, in db.execute("SELECT name FROM food WHERE source = 0") for w in words(name)}
    kinds = find_kinds(staples, products, table_words)

    db.executescript(SCHEMA)
    for staple in sorted(staples, key=lambda s: s.name):
        found = kinds.get(staple.id, [])
        db.executemany("INSERT INTO kind VALUES(?, ?)", [(id, staple.id) for id, _, _ in found])
        energy = spread(staple, found) if found else None
        if energy:
            db.execute("INSERT INTO spread VALUES(?, ?, ?)", (staple.id, *energy))
        if found and verbose:
            some = "; ".join(name for _, name, _ in found[:: max(1, len(found) // 8)][:9])
            print(f"{staple.name} {staple.nutrients[0]:.0f}: {len(found)} kinds, {energy or 'much the same'}. {some}")
    db.commit()
    print(f"{sum(map(len, kinds.values()))} products are kinds of {len(kinds)} staples")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("database")
    parser.add_argument("--list", action="store_true", help="show some of the kinds of every staple")
    args = parser.parse_args()
    with sqlite3.connect(args.database) as connection:
        group_foods(connection, args.list)
        connection.execute("VACUUM")
