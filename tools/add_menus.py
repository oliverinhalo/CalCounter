#!/usr/bin/env python3
"""Puts the food in tools/menus.tsv, which read_menus.py made from the menus of UK restaurant chains, into foods.db.

build_food_db.py runs this; run on its own it replaces the menus of a database.

Usage: add_menus.py app/src/main/assets/foods.db
"""
import argparse
import csv
import re
import sqlite3
import unicodedata
from pathlib import Path

MENUS = Path(__file__).with_name("menus.tsv")
SOURCE_MENU = 2
NUTRIENTS = ("kcal", "protein", "carbs", "fat", "sugar", "saturates", "fibre", "salt")
CATEGORY = {
    "Burgers": "AB", "Chicken": "MC", "Desserts": "AN", "Pizzas": "AE", "Potato Sides": "DAP", "Salads": "DR", "Sandwiches": "AB", "Sauces": "W",
}
MIXED_DISH = "MR"
NO_SIZE = {"portion", "of", "all", "it", "share", "for", "one", "whole"}

# Below the well-known products, so that a sausage roll is only Greggs's when that was asked for.
RANK = 0.2

# The nutrients of a food that isn't weighed are stored as if the usual helping were 100 g. The app doesn't show that weight.
GRAMS_OF_UNWEIGHED = 100

# As often as the rarest word of a staple, which build_food_db.py takes for no typing mistake either.
USES_OF_WORD = 4

# Common words match thousands of foods. Sorting them by this small table spares the phone reading each of them from the large one.
SEARCH_ORDER = """
DROP TABLE IF EXISTS search_order;
CREATE TABLE search_order(
  food_id INTEGER PRIMARY KEY,
  rank INTEGER NOT NULL,                 -- that of the food in thousandths
  letters INTEGER NOT NULL, letters_with_brand INTEGER NOT NULL
);
INSERT INTO search_order SELECT id, round(rank * 1000), length(name), length(name) + length(ifnull(brand, '')) FROM food ORDER BY id;
"""


COOP = re.compile(r"\bco[- ]?op(?:erative)?\b(?: food\b)?")
MARKS_AND_SPENCER = re.compile(r"\b(?:m ?(?:&|and|n) ?s|marks ?(?:&|and) ?spencers?)\b(?: food\b)?")


def plain(text):
    """Written as SearchText.words in the app reads what is typed, so that "McVitie's" is one word and every spelling of a shop is the same."""
    text = unicodedata.normalize("NFD", re.sub("['‘’]", "", text.lower()))
    text = "".join(c for c in text if unicodedata.category(c) != "Mn")
    return MARKS_AND_SPENCER.sub("marks spencer", COOP.sub("coop", text))


def words(text):
    return re.findall(r"[a-z0-9]+", plain(text))


def texts_to_search(db):
    """Sizes are searched too, for "footlong meatball marinara"."""
    for id, name, brand, pieces in db.execute("SELECT id, name, brand, pieces FROM food WHERE source = ?", (SOURCE_MENU,)).fetchall():
        labels = [word for piece in pieces.split(";") for word in words(piece.rsplit("=", 1)[0])]
        yield id, plain(name), plain(brand), " ".join(dict.fromkeys(word for word in labels if word.isalpha() and word not in NO_SIZE))


def take_out(db):
    """The search table keeps no texts and has to be told what it knew. So after a change to texts_to_search, begin with a database without menus."""
    db.executemany("INSERT INTO food_search(food_search, rowid, name, brand, aliases) VALUES('delete', ?, ?, ?, ?)", texts_to_search(db))
    db.execute("DELETE FROM food WHERE source = ?", (SOURCE_MENU,))


def row_of(id, item):
    grams = float(item["grams"] or GRAMS_OF_UNWEIGHED)
    amounts = [item[nutrient] and round(float(item[nutrient]) * 100 / grams, 2) for nutrient in NUTRIENTS]
    shares = [piece.rsplit("=", 1) for piece in item["pieces"].split(";")]
    return {
        "id": id, "group_id": id, "is_primary": 1, "source": SOURCE_MENU, "code": "-".join(words(f"{item['chain']} {item['name']}")),
        "name": item["name"], "brand": item["chain"], "state_kind": 0, "category": CATEGORY.get(item["kind"], MIXED_DISH), "is_liquid": 0,
        **{nutrient: None if amount == "" else amount for nutrient, amount in zip(NUTRIENTS, amounts)},
        "serving_g": grams if item["grams"] else None,
        "pieces": ";".join(f"{name}={round(float(share) * grams, 2):g}" for name, share in shares), "rank": RANK,
    }


def add_menus(db):
    take_out(db)
    first = db.execute("SELECT max(id) + 1 FROM food").fetchone()[0]
    with MENUS.open(encoding="utf-8", newline="") as file:
        rows = [row_of(id, item) for id, item in enumerate(csv.DictReader(file, delimiter="\t"), first)]
    columns = list(rows[0])
    db.executemany(f"INSERT INTO food({', '.join(columns)}) VALUES({', '.join(':' + column for column in columns)})", rows)
    db.executemany("INSERT INTO food_search(rowid, name, brand, aliases) VALUES(?, ?, ?, ?)", texts_to_search(db))
    db.execute("INSERT INTO food_search(food_search) VALUES('optimize')")
    db.execute(f"CREATE UNIQUE INDEX IF NOT EXISTS food_menu ON food(code) WHERE source = {SOURCE_MENU}")

    known = {word for row in rows for word in words(f"{row['name']} {row['brand']}") if re.fullmatch(r"[a-z]{4,}", word)}
    db.executemany("INSERT OR IGNORE INTO word VALUES(?, ?)", [(word, USES_OF_WORD) for word in sorted(known)])
    db.execute("UPDATE meta SET value = (SELECT count(*) FROM food) WHERE key = 'foods'")
    db.executescript(SEARCH_ORDER)
    db.commit()
    print(f"{len(rows)} foods from the menus of {len({row['brand'] for row in rows})} chains")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("database")
    args = parser.parse_args()
    with sqlite3.connect(args.database) as connection:
        add_menus(connection)
        connection.execute("VACUUM")
