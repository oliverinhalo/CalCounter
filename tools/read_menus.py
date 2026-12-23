#!/usr/bin/env python3
"""Turns the menus of UK restaurant chains into tools/menus.tsv, which add_menus.py puts into foods.db.

Source: O'Hagan, A. (2025), Dataset to support "Voluntary UK sugar, salt, and calorie reduction targets: Adherence within
the highest-grossing restaurants", University of Oxford, https://doi.org/10.5287/ora-6raddkrg9, licensed CC BY 4.0.

Usage: read_menus.py Dataset.xlsx > menus.tsv
Requires: pip install openpyxl
"""
import argparse
import csv
import re
import sys
from collections import Counter, defaultdict
from dataclasses import dataclass, replace
from pathlib import Path

import openpyxl

NUTRIENTS = {
    "kcal": "Kcal", "protein": "Protein", "carbs": "Carb", "fat": "Fat", "sugar": "Sugar", "saturates": "Sat", "fibre": "Fibre", "salt": "Salt",
}
COLUMNS = ["chain", "name", "kind", "grams", "pieces", *NUTRIENTS]

LEFT_OUT = {"Vintage Inns"}  # has descriptions instead of names
CHAINS = {"Caffé Nero": "Caffè Nero"}
OWN_NAME = {
    "Costa": "costa coffee", "Domino's": "domino'?s", "Greggs": "greggs", "Harvester": "harvesters?", "McDonald's": "mcdonald's", "Pret": r"pret's|uk \|",
    "Prezzo": "prezzo'?s?", "Starbucks": "starbucks|trio of favourites -", "Toby Carvery": "toby('s house)?", "Wagamama": "wagamama",
}

# Counts only part of what is on the plate, or something that nobody looks up.
INCOMPLETE = re.compile(
    r"please|refer to|\bchoice|\bchoose|listed below|your way|(build|make) your own|^add |^extra |\badd |topper|topping|excluding coffee|"
    r"no garlic sprinkle|allergen|outlet only|offcuts|sharer box|dine out|sweetener|sugar stick|sachet|\bcombo\b|upsell|updated recipe|"
    r"ngci|\(\d+ (wings|chunks|strips)\)|^with|king size portion|\d+ x \d+|roi only|beyond three|"
    # Tubs from the shop are among the packaged foods already.
    r"ben & jerry's\s?-|ben & jerry's (ice cream|caramel brownie party)|magnum", re.I)
TUB_SERVES = 4.4
# On these menus toppings stand between the side dishes.
SIDE_DISH = {"Pizza Express": re.compile(r"dough|bread|sticks|calamari|marinate|chilli.*prawns|wings|chips|bruschetta|garlic mushrooms|milanese|salad|slaw|bites")}

NOISE = [(re.compile(pattern, re.I), replacement) for pattern, replacement in [
    (r"_x000D_|\u200b|\s", " "),
    (r"[®™*†•]", ""),
    (r"[’‘`´]", "'"),
    (r"–", "-"),
    (r"£\s?[\d.]+", ""),
    (r"\(((v|vg|ve|n|hs|vegan|vegetarian|new|new recipe|deep fried|oven cooked|all|side salad|cake only|\+ supplement)|(v|vg|ve|gf), ?(v|vg|ve|gf)|"
     r"\d+ ?m?l?g|(per )?\d+ ?g portion|per \w+,? average|1 of 5 a day|suitable for .*?|subject to .*?|[^()]*\bonly\b[^()]*)\)| - only selected huts$", ""),
    (r" ?- ?hot green\s+or jalapenos? peppers| \+1[01]0ml", ""),
    (r"\bb\.m\.t\b\.?", "bmt"),
    (r" - per pudding$", ""),
    (r" - (?=vegan$)", " "),
    (r"\bmac (n'|'n'|n|&|and) cheese\b", "mac & cheese"),
    (r"^pasta - (?=mac)|^children'?s side - ", ""),
    (r"(\w)- (?=\w)", r"\1 - "),
    (r"^wrap (.+)$", r"\1 wrap"),
    (r"^kettle mature (?!cheddar)", "kettle "),
    (r"\((small|regular|large) \d+g\)", r", \1"),
    (r"\s-?\s*\d+(\.\d+)?\s?(g|ml)\b\.?$", ""),
    (r"\s(v|ve|vg)$", ""),
    (r"^new (?!york)|^nut free ", ""),
    (r"\s*-\s*(weekend|midweek|deck portion|take ?away|eat in)$|\btake away$|\bnew recipe\b", ""),
    (r"\bgluten free\b", "gluten-free"),
    (r"\bpan fried\b", "pan-fried"),
    (r"^children's - |^kids' |^young guests? |^young adult ", "kids "),
    (r"^side of ", ""),
    (r" \| ", ", "),
    (r"\s*[-.]?\s*$", ""),
    (r"\s+", " "),
    (r"\s+([,)])", r"\1"),
]]

SPELLING = {
    "2 scoops": "", "atra": "astra", "billionaires": "billionaire's", "bm": "beyond meat", "canelloni": "cannelloni", "cheeze": "cheese", "dominos": "",
    "giardianiera": "giardiniera", "guacomole": "guacamole", "honeycombe": "honeycomb", "hummus": "houmous", "humous": "houmous", "jalapeno": "jalapeño",
    "jalapenos": "jalapeños", "kimchee": "kimchi", "marinate": "marinated", "mash potato": "mashed potato", "mediteranean": "mediterranean",
    "millionaires": "millionaire's", "mlk": "milk", "mozarella": "mozzarella", "peperoni": "pepperoni", "ravilolini": "ravioli", "raviloni": "ravioli",
    "smokey": "smoky", "uk": "", "vegeterian": "vegetarian", "watermellon": "watermelon",
}
MISSPELT = re.compile(r"\b(" + "|".join(SPELLING) + r")\b", re.I)

PROPER_NAMES = (
    "McMuffin|McNuggets|McNugget|McFlurry|McPlant|McCrispy|McSpicy|McChicken|Big Mac|Big Tasty|Filet-O-Fish|BBQ|BLT|VLT|BMT|HP|GFC|M&M's|KitKat|Oreo|Maltesers|"
    "Smarties|Milkybar|Aero|Rolo|Magnum|Heinz|Doritos|Kettle|Loacker|Burts|Metcalfe's|Tim's|Rodda's|Terry's|Lotus|Biscoff|Cadbury|Ben & Jerry's|Quorn|Lurpak|Balocco|"
    "Grenade|Fulfil|Bedetti|Ginsters|Pom-Bear|Lyle's|Flahavan's|Special K|Coco Pops|Rice Krispies|Bran Flakes|Frosties|Weetabix|Candy Kittens|After Eight|Eat Natural|"
    "Philly|Texas|Texan|Tex Mexan|Mexican|Mexicana|Italian|Greek|Korean|Thai|Japanese|Caribbean|Jamaican|Kansas|Memphis|Caesar|Hawaiian|American|Americano|Scottish|"
    "English|Yorkshire|Cumberland|Lorne|Portuguese|Belgian|Danish|Victoria|Bramley|Sicilian|Bakewell|Wiltshire|Swedish|Cajun|Kentucky|Brazilian|Bombay|New York|"
    "New Yorker|Christmas|Bavarian|Tottenham|Cornish|British|Devon|Frank's|RedHot|Buffalo|Tuscan|Violife|Sunday|Saturday|Mon - Fri|Beechdean|Northern Bloc|Phish Food|"
    "Beyond Meat|San Marzano|Bourbon|Eton|Dijon|Whopper|XL|WW|Pret|Prezzo"
).split("|")
PROPER = re.compile(r"(?<!\w)(" + "|".join(re.escape(name) for name in sorted(PROPER_NAMES, key=len, reverse=True)) + r")(?!\w)", re.I)
RIGHT_CASE = {name.lower(): name for name in PROPER_NAMES}

RENAMED = {
    "Burger King": {"bacon double cheese xl": "bacon double cheeseburger xl"},
    "Greggs": {
        "baguettes": "plain baguette", "gingerbread men": "gingerbread man", "hash browns": "hash browns (2)",
        "hot milk chocolate cookies": "hot milk chocolate cookies (2)", "hot yum yums": "hot yum yums (2)", "peach melba": "peach melba slice",
        "sausage bean & cheese melt": "sausage, bean & cheese melt", "triple chocolate brownies": "mini triple chocolate brownie",
    },
    "Harvester": {"just half chicken": "half chicken"},
    "KFC": {"2 corn cobettes (large)": "corn cobettes (2)", "hashbrown": "hash brown"},
    "McDonald's": {"chicken selects": "chicken selects (3)"},
    "Nando's": {
        "1/2 chicken": "half chicken", "1/4 chicken": "quarter chicken", "10 wing roulette": "roulette wings (10)", "one pastel de nata": "pastel de nata",
    },
    "Papa John's": {"not-chicken' vegan bites": "not-chicken vegan bites"},
    "Pizza Express": {"olives marinated": "marinated olives"},
    "Pizza Hut": {
        "cheesy garlic tear & share 4": "cheesy garlic tear & share", "northern bloc vanilla ice cream": "vanilla ice cream",
        "rolo cookie dough northern bloc ice cream": "Rolo cookie dough with ice cream",
    },
    "Pret": {
        "bar - dark chocolate with sea salt": "dark chocolate with sea salt bar", "croissant almond": "almond croissant",
        "gingerbread biscuit godfrey": "gingerbread biscuit", "jambon beurre": "jambon beurre baguette", "nuts, fruit, chocolate": "nuts, fruit & chocolate",
    },
    "Subway": {
        "bacon": "bacon breakfast sub", "bacon & sausage": "bacon & sausage breakfast sub", "egg & cheese": "egg & cheese breakfast sub",
        "sausage": "sausage breakfast sub",
    },
    "Toby Carvery": {"99' ice cream cone": "ice cream cone", "toast - with a selection of jams & spreads": "toast with jam or spread"},
}
UNCLEAR = {
    "Burger King": {"9 vegan nuggets"},
    "Greggs": {
        "large white bloomer", "malted brown loaf", "pepperoni", "savoury mince pie", "sweetcure bacon", "white & wholemeal loaf", "white & wholemeal rolls",
    },
    "Harvester": {"bbq pulled pork", "cheese and bacon", "chorizo melt", "the nacho burger", "veggie bbq"},
    "Hungry Horse": {"crispy chicken sandwich", "frozen jacket potato", "oriental salt & pepper seasoning", "sauce korean bbq"},
    "Nando's": {"four pastel de natas"},
    "Papa John's": {"the sweetheart"},
    "Pizza Hut": {"beechdean dairies vanilla ice cream", "rob n nick vanilla ice cream", "rolo cookie dough vanilla ice cream", "seasoned fries"},
    "Starbucks": {"mini caramel waffles"},
    "Toby Carvery": {"mashed potato", "parsley sauce - per spoonful", "special k - per spoonful"},
}

IS_BREAD = re.compile(
    r"sandwich|wrap|panini|toastie|baguette|roll|bap|bagel|ciabatta|focaccia|pitta|\bsub|melt|bake|pasty|slice|flatbread|stottie|bite|buns?\b|twister|papadia|"
    r"lattice|muffin|banh mi|burger|hot wrap", re.I)
KIND_OF_SANDWICH = {"Subway": "sub", "Domino's": "wrap", "Pizza Hut": "flatbread", "McDonald's": "wrap"}
IS_PIZZA = re.compile(r"pizza|calzone|pizzetta", re.I)
ALWAYS_SEVERAL = re.compile(r"(fries|chips|wedges|crisps|bites|goujons|browns|sticks|jalapeños|nuggets|beans)$", re.I)

PIZZA_SLICES = {"Domino's": {"personal": 4, "small": 6, "medium": 8, "large": 10}, "Papa John's": {"small": 6, "medium": 8, "large": 10, "xxl": 12}}
PIZZA_SIZE = {
    "Prezzo": re.compile(r" ?\b(classic|large)\b"),
    "Domino's": re.compile(r" standard mozzarella classic crust (personal|small|medium|large)$"),
    "Papa John's": re.compile(r" original base - (small|medium|large|xxl)$"),
    "Pizza Hut": re.compile(r" (small|medium|large) classic$"),
}
# These differ from the larger ones in more than their size.
FOR_ONE = {("Domino's", "personal"), ("Pizza Hut", "small")}
PIZZAS_SMALLEST_FIRST = ("personal", "small", "medium", "classic", "large", "xxl")
LIKELIEST_PIZZAS = ("large", "medium", "classic")
LIKELIEST_SIZES = ("medium", "regular")
MOST_KCAL_FOR_ONE = 600

# mcdonalds.com gives the weights.
MCDONALDS_FRIES = {"medium": 114, "large": 150, "small": 80}

SIZE = re.compile(r"^(?P<before>small|regular|large) (?P<name>.+)$|^(?P<name_first>.+?)(?:,| -) (?P<after>small|regular|large)$")
COUNT = [re.compile(r"^(?P<count>\d+) ?(?:x|pcs?|pieces?)? (?P<name>.+)$"), re.compile(r"^(?P<name>.*?) ?(?:\(|- )(?P<count>\d+) ?(?:pieces?|pcs?)?\)?$")]
PER = re.compile(r"^(?P<name>.*?) ?- per (?:(?P<count>\d+) )?(?P<piece>[a-z]+)$")
PIECE = {"fries": "piece", "browns": "hash brown", "yums": "yum yum", "cookies": "cookie", "strippers": "strip", "roasties": "roast potato", "tong": "portion"}

LEAST_KCAL = 10
LONGEST_NAME = 64


@dataclass(frozen=True)
class Item:
    """One thing on the menu. Its nutrients and weight are those of all of it."""
    chain: str
    name: str
    kind: str
    grams: float | None  # only where the menu gives it
    nutrients: dict
    serves: float
    size: str = ""  # a word, or the number of pieces
    pieces: tuple = ()  # names and shares of the item, the usual helping first

    @property
    def kcal(self):
        return self.nutrients["kcal"]


def number(value):
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def clean(chain, name):
    for _ in range(2):  # taking out one thing can lay bare another
        for pattern, replacement in NOISE:
            name = pattern.sub(replacement, name).strip()
        name = MISSPELT.sub(lambda m: SPELLING[m.group().lower()], name).strip()
        if chain in OWN_NAME:
            name = re.sub(rf"^({OWN_NAME[chain]})\s+", "", name, flags=re.I)
    return re.sub(r"\s+", " ", name).lower()


def in_right_case(name):
    name = PROPER.sub(lambda m: RIGHT_CASE[m.group().lower()], name.strip(" ,"))
    return name[:1].upper() + name[1:]


def is_plausible(n):
    if any(n[key] is None for key in ("kcal", "protein", "carbs", "fat")) or n["kcal"] < LEAST_KCAL:
        return False
    expected = 4 * n["protein"] + 4 * n["carbs"] + 9 * n["fat"] + 2 * (n["fibre"] or 0)
    return abs(expected - n["kcal"]) <= max(25, 0.2 * max(expected, n["kcal"]))


def read(path):
    rows = openpyxl.load_workbook(path, read_only=True, data_only=True).active.iter_rows(values_only=True)
    header = next(rows)
    rows = [dict(zip(header, row)) for row in rows]

    def grams(row):
        return 100 * row["FINAL_Kcal_single_portion"] / row["FINAL_Kcal_100"] if row["FINAL_Kcal_100"] else 0

    # Without a weight on the menu the researchers took the average of its kind, which says nothing about the food itself.
    weights = defaultdict(Counter)
    for row in rows:
        weights[row["Subcategory"]][round(grams(row))] += 1
    average = {kind: counted.most_common(1)[0][0] for kind, counted in weights.items()}

    for row in rows:
        chain, kind, weight = CHAINS.get(row["Restaurant"], row["Restaurant"]), row["Subcategory"], grams(row)
        if chain in LEFT_OUT or not weight or INCOMPLETE.search(row["Product_name"].replace("’", "'")):
            continue
        portion = {ours: number(row[f"FINAL_{theirs}_single_portion"]) for ours, theirs in NUTRIENTS.items()}
        serves = max(1, round((row["FINAL_Kcal_whole_serving"] or 0) / portion["kcal"], 2)) if portion["kcal"] else 1
        whole = {key: value and value * serves for key, value in portion.items()}
        is_weighed = abs(weight - average[kind]) > 1
        if is_plausible(whole) and not (chain == "Papa John's" and kind == "Other Sides" and not is_weighed):
            yield Item(chain, clean(chain, row["Product_name"]), kind, weight * serves if is_weighed else None, whole, serves)


def is_wanted(item):
    if item.name in UNCLEAR.get(item.chain, ()) or item.chain == "McDonald's" and item.name.endswith(" meal"):
        return False
    if item.chain in SIDE_DISH and item.kind == "Other Sides":
        return bool(SIDE_DISH[item.chain].search(item.name))
    return not (item.kind == "Desserts" and item.serves > TUB_SERVES)


def as_pizza(item):
    if item.chain in ("Greggs", "Subway"):
        return replace(item, name=re.sub(r"( pizza| slice)*$", "", item.name) + " pizza slice")
    pattern = PIZZA_SIZE.get(item.chain)
    size = pattern and pattern.search(item.name)
    name = pattern.sub("", item.name).strip() if size else item.name
    name = name if IS_PIZZA.search(name) else f"{name} pizza"
    if not size:
        return replace(item, name=name, pieces=(("Whole pizza", 1), ("Half pizza", 0.5)))
    size = size.group(1)
    return replace(item, name=f"{name}, {size}" if (item.chain, size) in FOR_ONE else name, size=size)


def piece_of(words):
    last = words.split()[-1]
    return PIECE.get(last, re.sub(r"(?<!s)s$", "", last))


def with_size_or_count(item):
    """Splits "9 chicken nuggets" and "large fries", whose other sizes are the same food."""
    size = SIZE.match(item.name)
    if size:
        return replace(item, name=size["name"] or size["name_first"], size=size["before"] or size["after"])
    per = PER.match(item.name)
    if per:
        piece, count = in_right_case(piece_of(per["piece"])), int(per["count"] or 1)
        return replace(item, name=per["name"], pieces=((f"Portion of {count}", 1), (piece, 1 / count)) if count > 1 else ((piece, 1),))
    count = next((m for m in (pattern.match(item.name) for pattern in COUNT) if m), None)
    return replace(item, name=re.sub(r" sharebox$", "", count["name"].strip()), size=count["count"]) if count else item


def described(item):
    """Adds what the menu says with a heading: under "Sandwiches" there's just "Ham & cheese"."""
    name = item.name
    if item.kind == "Pizzas":
        return as_pizza(item)
    if item.chain == "McDonald's" and name == "fries":
        medium = MCDONALDS_FRIES["medium"]
        return replace(item, grams=medium, pieces=tuple((size.capitalize(), grams / medium) for size, grams in MCDONALDS_FRIES.items()))
    if item.kind == "Sandwiches":
        wrap = re.match(r"(?:the )?(.* one) - (crispy|grilled)$", name)
        name = f"{wrap[1]} wrap, {wrap[2]}" if wrap else name if IS_BREAD.search(name) else f"{name} {KIND_OF_SANDWICH.get(item.chain, 'sandwich')}"
    elif item.kind == "Children's Meals" and not re.search(r"\bkids?\b|\bmini\b|piccolo", name):
        name = f"kids {name}"
    elif item.kind == "Salads" and not re.search(r"salad|bowl|\bbox\b", name):
        name = f"{name} salad"
    if item.chain == "Greggs" and not re.search(r"\(\d+\)$", name) and not ALWAYS_SEVERAL.search(name):
        name = re.sub(r"(?<!s)s$", "", name)
    if item.chain == "Subway" and re.search(r"\bsub(melt)?$", name):
        return replace(item, name=name, pieces=(("6-inch sub", 1), ("Footlong", 2)))
    if item.chain == "Papa John's" and name.endswith("papa bites"):
        name = f"{name} ({item.serves:.0f})"
    return with_size_or_count(replace(item, name=name))


def shared(item):
    if item.serves <= 1.05:
        return (("Portion", 1),)
    everything, share = ("All of it", 1), ("Share for one", 1 / item.serves)
    return (everything, share) if item.kcal <= 900 else (share, everything)


def without_slips(pizzas):
    """A few sizes have less energy than a smaller one, because the source counted a slice as all of it."""
    right, most = {}, 0
    for size in sorted(pizzas, key=PIZZAS_SMALLEST_FIRST.index):
        if pizzas[size].kcal > most:
            right[size], most = pizzas[size], pizzas[size].kcal
    return right


def pizza_pieces(sizes, usual):
    slices = PIZZA_SLICES.get(usual.chain, {})
    names = {size: size.upper() if size == "xxl" else size for size in sizes}

    def share(size):
        return sizes[size].kcal / usual.kcal

    if len(sizes) == 1:
        return ("Whole pizza", 1), ("Half pizza", 0.5), *([("Slice", 1 / slices[usual.size])] if slices else [])
    whole = [(in_right_case(f"{names[size]} pizza"), share(size)) for size in sizes]
    half = [(f"Half {names[usual.size]} pizza", 0.5)] if usual.serves > 1 else []
    return *half, *whole, *[(in_right_case(f"{names[size]} slice"), share(size) / slices[size]) for size in sizes if size in slices and size != "small"]


def merged(items):
    """Makes one food of the sizes of a thing. Each size keeps its own energy, and the usual one gives the rest."""
    by_size = {}
    # The same thing twice is a child's helping or another base. Guessing low hides calories.
    for item in sorted(items, key=lambda item: item.kcal, reverse=True):
        by_size.setdefault(item.size, item)
    if "" in by_size:
        regular = by_size.pop("")
        if not by_size:
            return replace(regular, pieces=regular.pieces or shared(regular))
        by_size["regular"] = replace(regular, size="regular")
    is_pizza = next(iter(by_size.values())).kind == "Pizzas"
    if is_pizza:
        by_size = without_slips(by_size)
    likeliest = LIKELIEST_PIZZAS if is_pizza else LIKELIEST_SIZES
    fits_one = [size for size, item in by_size.items() if item.kcal <= MOST_KCAL_FOR_ONE] or list(by_size)[-1:]
    usual = by_size[next((size for size in likeliest if size in by_size), fits_one[0])]
    sizes = {usual.size: usual, **by_size}
    if is_pizza:
        return replace(usual, pieces=pizza_pieces(sizes, usual))
    if usual.size.isdigit():
        portions = [(f"Portion of {size}", item.kcal / usual.kcal) for size, item in sizes.items()]
        piece = in_right_case(piece_of(re.split(r" with |\(", usual.name)[0]))
        return replace(usual, pieces=(*portions, (piece, 1 / int(usual.size))))
    if len(sizes) == 1:
        return replace(usual, name=f"{usual.size} {usual.name}", pieces=shared(usual))
    return replace(usual, pieces=tuple((size.capitalize(), item.kcal / usual.kcal) for size, item in sizes.items()))


def menus(path):
    same = defaultdict(list)
    for item in filter(is_wanted, read(path)):
        item = described(replace(item, name=RENAMED.get(item.chain, {}).get(item.name, item.name)))
        name = in_right_case(item.name)
        if len(name) <= LONGEST_NAME:
            same[item.chain, name.lower()].append(replace(item, name=name))
    items = [merged(group) for (chain, name), group in same.items() if not (name.startswith("halal ") and (chain, name.removeprefix("halal ")) in same)]
    return sorted(items, key=lambda item: (item.chain, item.kind, item.name.lower()))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("dataset", type=Path)
    out = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
    out.writerow(COLUMNS)
    for item in menus(parser.parse_args().dataset):
        pieces = ";".join(f"{name}={share:.4g}" for name, share in item.pieces)
        amounts = ["" if value is None else f"{value:.4g}" for value in item.nutrients.values()]
        out.writerow([item.chain, in_right_case(item.name), item.kind, f"{item.grams:.4g}" if item.grams else "", pieces, *amounts])


if __name__ == "__main__":
    main()
