#!/usr/bin/env python3
"""Turns the drawings in art into Android vector drawables, and writes the Kotlin that finds those of foods.

Usage: python3 tools/build_art.py
"""

import re
import xml.etree.ElementTree as ET
from collections import Counter
from itertools import chain
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "art/food"
WATER = ROOT / "art/water"
DRAWABLES = ROOT / "app/src/main/res/drawable"
KOTLIN = ROOT / "app/src/main/kotlin/app/calcounter/ui/components/FoodArt.kt"
SVG = "{http://www.w3.org/2000/svg}"


def short(value):
    return f"{float(value):.2f}".rstrip("0").rstrip(".")


def ellipse(cx, cy, rx, ry):
    return f"M{short(cx - rx)},{short(cy)} a{short(rx)},{short(ry)} 0 1,0 {short(2 * rx)},0 a{short(rx)},{short(ry)} 0 1,0 {short(-2 * rx)},0 Z"


def rectangle(x, y, w, h, r):
    r = min(r, w / 2, h / 2)
    if r == 0:
        return f"M{short(x)},{short(y)} h{short(w)} v{short(h)} h{short(-w)} Z"
    arc = lambda dx, dy: f"a{short(r)},{short(r)} 0 0,1 {short(dx)},{short(dy)}"
    return (f"M{short(x + r)},{short(y)} h{short(w - 2 * r)} {arc(r, r)} v{short(h - 2 * r)} {arc(-r, r)} "
            f"h{short(-(w - 2 * r))} {arc(-r, -r)} v{short(-(h - 2 * r))} {arc(r, -r)} Z")


def path_data(element):
    get = lambda name, default=0.0: float(element.get(name, default))
    match element.tag.removeprefix(SVG):
        case "path":
            return re.sub(r"(\.\d*?)0+(?=\D|$)", r"\1", element.get("d")).replace(". ", " ")
        case "circle":
            return ellipse(get("cx"), get("cy"), get("r"), get("r"))
        case "ellipse":
            return ellipse(get("cx"), get("cy"), get("rx"), get("ry"))
        case "rect":
            return rectangle(get("x"), get("y"), get("width"), get("height"), get("rx"))
        case other:
            raise ValueError(f"<{other}> isn't supported")


def vector_path(element):
    fill, stroke = element.get("fill"), element.get("stroke")
    lines = [f'android:pathData="{path_data(element)}"']
    if fill and fill != "none":
        lines.append(f'android:fillColor="{fill}"')
    if stroke:
        lines.append(f'android:strokeColor="{stroke}"')
        lines.append(f'android:strokeWidth="{short(element.get("stroke-width", 1))}"')
        for name in ("linecap", "linejoin"):
            if element.get(f"stroke-{name}"):
                lines.append(f'android:strokeLine{name.removeprefix("line").capitalize()}="{element.get(f"stroke-{name}")}"')
    path = "<path " + " ".join(lines) + " />"
    transform = element.get("transform")
    if not transform:
        return f"    {path}"
    # The first transform is the outermost, as in nested groups.
    for name, values in reversed(re.findall(r"(\w+)\(([^)]*)\)", transform)):
        numbers = [short(v) for v in re.split(r"[ ,]+", values.strip())]
        match name, numbers:
            case "rotate", [angle, x, y]:
                attributes = f'android:rotation="{angle}" android:pivotX="{x}" android:pivotY="{y}"'
            case "translate", [x, y]:
                attributes = f'android:translateX="{x}" android:translateY="{y}"'
            case _:
                raise ValueError(f"transform {transform} isn't supported")
        path = f"<group {attributes}>{path}</group>"
    return f"    {path}"


def convert(source):
    paths = "\n".join(vector_path(element) for element in ET.parse(source).getroot())
    return ('<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="64dp" android:height="64dp" '
            f'android:viewportWidth="64" android:viewportHeight="64">\n{paths}\n</vector>\n')


def entries_of(enum, file):
    source = (ROOT / f"domain/src/main/kotlin/app/calcounter/domain/{file}").read_text()
    return {name.lower(): f"{enum}.{name}" for name in re.findall(r"^    ([A-Z]\w+)[(,]", source, re.M)}


def draw(source, prefix):
    for old in DRAWABLES.glob(f"{prefix}_*.xml"):
        old.unlink()
    drawings = sorted(source.glob("*.svg"))
    for drawing in drawings:
        (DRAWABLES / f"{prefix}_{drawing.stem}.xml").write_text(convert(drawing))
    return [drawing.stem for drawing in drawings]


def main():
    names = sorted(p.stem for p in SOURCE.glob("*.svg"))
    enums = {"FoodKind": entries_of("FoodKind", "FoodKind.kt"), "OwnPicture": entries_of("OwnPicture", "FoodPicture.kt"),
             "DishPicture": entries_of("DishPicture", "DishPicture.kt"), "StatePicture": entries_of("StatePicture", "StatePicture.kt")}
    if twice := [name for name, times in Counter(chain(*enums.values())).items() if times > 1]:
        raise SystemExit(f"In more than one list of pictures: {sorted(twice)}")
    if missing := set(chain(*enums.values())) ^ set(names):
        raise SystemExit(f"Drawings and FoodPicture differ: {sorted(missing)}")
    draw(SOURCE, "food")
    drinks = draw(WATER, "water")
    KOTLIN.write_text(
        "package app.calcounter.ui.components\n\nimport app.calcounter.R\n"
        + "".join(f"import app.calcounter.domain.{name}\n" for name in sorted(["FoodPicture", *enums])) + "\n"
        "// Written by tools/build_art.py.\n"
        "val FoodPicture.drawable: Int\n    get() = when (this) {\n" + "".join(f"        is {enum} -> drawingOf(this)\n" for enum in enums) + "    }\n"
        + "".join(
            f"\n@Suppress(\"CyclomaticComplexMethod\")\nprivate fun drawingOf(food: {enum}): Int = when (food) {{\n"
            + "".join(f"    {entries[n]} -> R.drawable.food_{n}\n" for n in names if n in entries) + "}\n"
            for enum, entries in enums.items()))
    print(f"{len(names)} foods and {len(drinks)} drinks of water")


if __name__ == "__main__":
    main()
