"""Uses the release build on a running emulator the way a person would, and checks what it stored.

    smoke_test.py <app.apk>

Unit tests run unshrunk code against fakes. This catches what only shows on a phone: code the shrinker removed, camera
and barcode libraries that don't load, and whether Health Connect accepts what the app writes. It needs an emulator image
that allows `adb root`, to read the databases. Screenshots go to build/smoke.
"""
import json
import os
import re
import shlex
import sqlite3
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from datetime import date, datetime, timedelta
from pathlib import Path

APP = "app.calcounter"
OUT = Path("build/smoke")
ADB = str(Path(os.environ["ANDROID_HOME"], "platform-tools", "adb")) if "ANDROID_HOME" in os.environ else "adb"
BEANS = "Beanz in a rich tomato sauce"  # the product whose barcode tools/emulator.sh hangs on the wall


def adb(*args: str, check: bool = True, timeout: int = 120) -> str:
    result = subprocess.run([ADB, *args], capture_output=True, timeout=timeout)
    output = result.stdout.decode(errors="replace")
    if check and result.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)}: {output}{result.stderr.decode(errors='replace')}")
    return output


def shell(command: str, **options) -> str:
    return adb("shell", command, **options)


# ---- What is on the screen ----

def nodes() -> list[ET.Element]:
    dump = adb("exec-out", "uiautomator dump /dev/tty", check=False)
    start, end = dump.find("<?xml"), dump.rfind("</hierarchy>")
    if start < 0 or end < 0:
        return []  # The screen was still moving.
    return list(ET.fromstring(dump[start:end + len("</hierarchy>")]).iter("node"))


def words(node: ET.Element) -> str:
    return node.get("text") or node.get("content-desc") or ""


def find(text: str) -> ET.Element | None:
    """The node that says exactly [text], or else one that contains it."""
    screen = nodes()
    exact = [n for n in screen if text in (n.get("text"), n.get("content-desc"))]
    return next(iter(exact or [n for n in screen if text in words(n)]), None)


def wait_for(text: str, seconds: int) -> ET.Element | None:
    deadline = time.time() + seconds
    while time.time() < deadline:
        crashed()
        node = find(text)
        if node is not None:
            return node
        time.sleep(0.5)
    return None


def see(text: str, seconds: int = 30) -> ET.Element:
    node = wait_for(text, seconds)
    if node is not None:
        return node
    shot("failed")
    raise AssertionError(f"Never saw '{text}'. On screen: {[words(n) for n in nodes() if words(n)]}")


def tap(text: str, seconds: int = 30) -> None:
    left, top, right, bottom = edges(see(text, seconds))
    shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")
    time.sleep(0.4)


def back_to(text: str) -> None:
    """The first press may only close the keyboard."""
    for _ in range(3):
        shell("input keyevent BACK")
        if wait_for(text, 6) is not None:
            return
    see(text, 1)


def scroll_to(text: str) -> None:
    """Goes down until the text is there, or until the page has ended."""
    before = None
    while find(text) is None:
        now = [words(node) for node in nodes()]
        if now and now == before:
            break
        before = now
        shell("input swipe 540 1700 540 900 300")
        time.sleep(0.5)
    see(text, 1)


def edges(node: ET.Element) -> tuple[int, ...]:
    """Left, top, right and bottom."""
    return tuple(map(int, re.findall(r"\d+", node.get("bounds"))))


def tap_in_diary(text: str) -> None:
    """Looks for the row from the top, and scrolls until it is clear of the bar along the bottom and of any message above that."""
    see("Add food")
    gone("Undo")
    for _ in range(4):  # even a row that is on the screen can be half under the title bar
        shell("input swipe 540 900 540 1900 200")
    time.sleep(0.5)
    for _ in range(12):
        row, bar = find(text), find("Add food")
        if row is not None and bar is not None and edges(row)[3] < edges(bar)[1] - 40:
            break
        shell("input swipe 540 1400 540 1000 300")
        time.sleep(0.5)
    tap(text)


def gone(text: str) -> None:
    """Waits for a message to leave. One that stays is no reason to stop."""
    deadline = time.time() + 15
    while find(text) is not None and time.time() < deadline:
        time.sleep(0.5)


def type_text(text: str) -> None:
    """Waits for a box to have the focus, as somebody does who waits for the keyboard: a key pressed before that goes nowhere."""
    deadline = time.time() + 30
    while not any(node.get("focused") == "true" and node.get("class") == "android.widget.EditText" for node in nodes()):
        if time.time() > deadline:
            shot("failed")
            raise AssertionError(f"Nothing to type '{text}' into")
        time.sleep(0.5)
    shell("input text " + shlex.quote(text.replace(" ", "%s")))


def shot(name: str) -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / f"{name}.png").write_bytes(subprocess.run([ADB, "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)


def crashed() -> None:
    log = adb("logcat", "-d", "-b", "crash") + adb("logcat", "-d", "-b", "events", "-s", "am_anr")
    if APP in log:
        (OUT / "crash.txt").write_text(log)
        raise AssertionError(f"The app crashed or stopped responding:\n{log}")


# ---- What was stored ----

def rows(database: str, query: str) -> list[tuple]:
    """Reads a copy, together with its write-ahead log, so the app is never disturbed."""
    with tempfile.TemporaryDirectory() as folder:
        for suffix in ("", "-wal", "-shm"):
            adb("pull", database + suffix, folder, check=suffix == "")
        connection = sqlite3.connect(Path(folder, Path(database).name))
        try:
            return connection.execute(query).fetchall()
        finally:
            connection.close()


def eventually(what: str, condition, seconds: int = 90, after_crash: bool = False) -> None:
    deadline = time.time() + seconds
    while time.time() < deadline:
        if not after_crash:
            crashed()
        try:
            if condition():
                print(f"  ok: {what}", flush=True)
                return
        except (sqlite3.Error, RuntimeError):
            pass  # Caught mid-write, or not created yet.
        time.sleep(2)
    shot("failed")
    raise AssertionError(f"Never happened: {what}")


def step(title: str) -> None:
    print(title, flush=True)


# ---- The walk through ----

def first_run() -> None:
    step("First run")
    print("  " + shell(f"am start -W -n {APP}/.MainActivity").strip().replace("\n", "\n  "))
    see("I'll type it in")
    shot("1-welcome")
    tap("I'll type it in")
    tap("Start tracking")
    see("Add food")


def log_chicken(diary: str) -> None:
    step("Search for and log a cooked food")
    tap("Add food")
    tap("Food, brand or meal")
    type_text("chicken breast")
    see("chicken breast")  # every letter, in the order it was typed
    see("Chicken breast, skinless")
    shot("2-search")
    tap("Chicken breast, skinless")
    tap("Grilled")
    shot("3-portion")
    tap("Add,")
    eventually("the diary has the chicken", lambda: rows(diary, "SELECT stateLabel FROM diary_entry") == [("Grilled",)])


def search_for_drinks() -> None:
    step("Search for foods without calories")
    tap("Add food")
    tap("Food, brand or meal")
    for typed, found in (("w", "Water"), ("te", "Tea, black"), ("green t", "Green tea")):
        type_text(typed)
        see(found)
        tap("Clear")
    back_to("Add food")


def take_a_suggestion(diary: str) -> None:
    step("Add what goes with it")
    see("Goes with chicken breast")
    shot("4-suggestions")
    tap("Add White rice")
    eventually("the diary has the rice", lambda: rows(diary, "SELECT name FROM diary_entry ORDER BY id")[1:] == [("White rice, basmati",)])
    eventually("the suggestion was learned from", lambda: rows(diary, "SELECT candidate FROM suggestion WHERE taken = 1") == [("cofid:white-rice-basmati",)])


def cook_salmon(diary: str) -> None:
    step("Say how something was cooked")
    tap("Food, brand or meal")
    type_text("salmon fillet")
    tap("Salmon fillet")
    tap("How many")
    type_text("180")
    shell("input keyevent BACK")  # closes the keyboard
    scroll_to("Stainless steel pan")
    tap("Stainless steel pan")
    scroll_to("Butter for basting")
    shot("5-cooking")
    tap("Add,")
    eventually("180 g of salmon is in the diary", lambda: rows(diary, "SELECT grams FROM diary_entry WHERE name = 'Salmon fillet'") == [(180.0,)])
    eventually("the oil, salt and pepper are in the diary", lambda: cooked_with(diary) == ["Fat", "Salt", "Pepper"])
    back_to("Add food")
    scroll_to("Stainless steel pan, olive oil")  # the later in the day, the more empty meals are above it
    scroll_to("Goes with salmon fillet")
    shot("6-diary")


def look_where_protein_came_from() -> None:
    step("Look where the protein came from")
    tap_in_diary("Protein ")
    see("Nutrients")
    see("Chicken breast, skinless")
    shot("7-nutrients")
    back_to("Add food")


def cooked_with(diary: str) -> list[str]:
    [(cooking,)] = rows(diary, "SELECT cooking FROM diary_entry WHERE cooking IS NOT NULL")
    return [addition["role"] for addition in json.loads(cooking)["additions"]]


def say_a_meal(diary: str) -> None:
    step("Type a whole meal in one line")
    tap("Add food")
    tap("Food, brand or meal")
    type_text("2 eggs on toast with butter")
    see("Add 3 foods")
    shot("7-meal")
    tap("Add 3 foods")
    meal = "SELECT name FROM diary_entry ORDER BY id LIMIT -1 OFFSET 3"
    eventually("the diary has all three", lambda: [name for name, in rows(diary, meal)] == ["Egg", "White bread, sliced", "Butter"])
    tap("Undo")
    eventually("they are gone again", lambda: rows(diary, meal) == [])

    step("Log plain calories")
    tap("More")
    tap("Quick calories")
    see("When you only know the number")  # until then the search box still has the focus
    type_text("640")
    tap("Add calories")
    eventually("the diary has the calories", lambda: rows(diary, "SELECT kcal FROM diary_entry WHERE foodKey LIKE 'quick:%'") == [(640.0,)])
    tap("Undo")
    eventually("they are gone again", lambda: rows(diary, meal) == [])
    back_to("Add food")


def add_by_voice(diary: str) -> None:
    """All but the microphone, which the emulator hasn't got: what was said comes from outside, so it's shown before it's added."""
    step("Add food by voice")
    said = "cal add 250 gram sirloin steak in frying pan with a large plate of chips for dinner"
    shell(f"am start -n {APP}/.voice.VoiceActivity --es android.intent.extra.TEXT {shlex.quote(said)}")
    see("Is this right?")
    see("Dinner")
    shot("20-voice")
    tap("Add 2 foods")
    see("Added to dinner")
    shot("21-voice-added")
    added = "SELECT name, grams FROM diary_entry ORDER BY id LIMIT -1 OFFSET 3"
    eventually("the diary has the steak and the chips", lambda: rows(diary, added) == [("Sirloin steak, lean", 250.0), ("Oven chips", 225.0)])
    see("Add food")  # it closes by itself

    step("Have an assistant undo it and add something else")
    # Android reads an app's functions some time after it was installed.
    eventually("Android knows what assistants can do here", lambda: f"{APP}.voice.BaseDiaryFunctionService#logFood" in shell("cmd app_function list-app-functions"))
    print("  " + assistant("undoLast"))
    eventually("they are gone again", lambda: rows(diary, added) == [])
    print("  " + assistant("logFood", foods="cal add red apple", isConfirmed=False))
    eventually("the diary has the apple", lambda: rows(diary, added) == [("Apple", 150.0)])
    print("  " + assistant("getToday"))
    print("  " + assistant("undoLast"))
    # The later steps count what is in the diary.
    eventually("it is gone again", lambda: rows(diary, added) == [])

    step("Log water, weight and exercise the same way")
    water, weight, exercise = "SELECT ml FROM water", "SELECT kg FROM weigh_in", "SELECT kind, minutes FROM exercise"
    print("  " + assistant("logWater", millilitres=568))
    eventually("the diary has the water", lambda: rows(diary, water) == [(568,)])
    print("  " + assistant("undoLast"))
    eventually("the water is gone again", lambda: sum(ml for ml, in rows(diary, water)) == 0)
    print("  " + assistant("logExercise", exercise="running", minutes=30))
    eventually("the diary has the run", lambda: rows(diary, exercise) == [("Running", 30)])
    print("  " + assistant("undoLast"))
    eventually("the run is gone again", lambda: rows(diary, exercise) == [])
    before = rows(diary, weight)
    print("  " + assistant("logWeight", kilograms=78.4))
    eventually("the diary has the weight", lambda: rows(diary, weight) == before + [(78.4,)])
    print("  " + assistant("undoLast"))
    eventually("the weight is gone again", lambda: rows(diary, weight) == before)


def assistant(function: str, **parameters) -> str:
    """Calls one of the app's functions as Google's assistant does."""
    command = f"cmd app_function execute-app-function --package {APP} --function {APP}.voice.BaseDiaryFunctionService#{function}"
    return " ".join(shell(f"{command} --parameters {shlex.quote(json.dumps(parameters))}").split())


def minimal_view() -> None:
    step("Switch to the minimal view and back")
    tap("More")
    tap("Show just numbers")
    time.sleep(1)
    shot("8-minimal")
    tap("More")
    tap("Show pictures")


def keep_track_of_the_body(diary: str) -> None:
    step("Log water, weight and exercise")
    tap_in_diary("Water")
    see("Tap what you drank")
    shot("9-water")
    tap("Bottle")
    eventually("the diary has the bottle of water", lambda: rows(diary, "SELECT ml FROM water") == [(500,)])
    tap_in_diary("Add 250 ml of water")
    eventually("the diary has the glass of water too", lambda: rows(diary, "SELECT ml FROM water") == [(750,)])
    tap_in_diary("Log weight")
    type_text("78.4")
    see("78.4")
    shot("9-weight")
    tap("Save weight")
    eventually("the diary has the weight", lambda: rows(diary, "SELECT kg FROM weigh_in") == [(78.4,)])
    tap_in_diary("Exercise")
    tap("Running")
    shot("9-exercise")
    # The sheet's title says the same, so the button is the lowest one.
    left, top, right, bottom = max((edges(node) for node in nodes() if words(node).startswith("Add exercise")), key=lambda box: box[1])
    shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")
    eventually("the diary has the run", lambda: rows(diary, "SELECT kind, minutes FROM exercise") == [("Running", 30)])


def scan(diary: str) -> None:
    step("Scan a barcode with the camera")
    # Several times, because each one closes the camera while the next picture is still being read.
    for _ in range(4):
        tap("Scan a barcode or label")
        see(BEANS, 90)
        back_to("Scan a barcode or label")
    tap("Scan a barcode or label")
    see(BEANS, 90)
    shot("9-scanned")
    tap("Add,")
    eventually("the diary has the beans", lambda: len(rows(diary, "SELECT id FROM diary_entry")) == 4)


def photograph() -> None:
    step("Take a photo and say what's in it")
    tap("Estimate from a photo")
    tap("Take photo")
    tap("Name the foods", 90)
    type_text("crisps, chocolate")
    tap("Find these in the photo")
    scroll_to("Milk chocolate")
    shot("9-photo")
    back_to("Add food")


def share_with_health(diary: str) -> None:
    step("Share with Health Connect")
    health = shell("find /data -name healthconnect.db 2>/dev/null", check=False).split()
    if not health:
        raise AssertionError("Health Connect has no database on this image")
    records = "SELECT energy, protein FROM nutrition_record_table"

    tap("Settings")
    shot("10-settings")
    tap("Samsung Health and Google")
    tap("Send what I eat")
    eventually("Health Connect has the meals", lambda: len(rows(health[0], records)) >= 1)
    eventually("nothing is left waiting", lambda: rows(diary, "SELECT count(*) FROM health_pending") == [(0,)])
    shot("10-sharing")
    print(f"  stored: {rows(health[0], records)}")
    tap("Share weight and water")
    body = "SELECT (SELECT count(*) FROM weight_record_table), (SELECT count(*) FROM hydration_record_table)"
    eventually("Health Connect has the weight and the water", lambda: rows(health[0], body) == [(1, 1)])

    step("Take the food out again")
    tap("Back")
    tap("Diary")
    for name in ("Chicken breast, skinless", "White rice, basmati", "Salmon fillet", BEANS):
        tap_in_diary(name)
        tap("Remove from diary")
        see("Removed")
    eventually("the diary is empty", lambda: rows(diary, "SELECT count(*) FROM diary_entry") == [(0,)])
    eventually("Health Connect is empty again", lambda: rows(health[0], records) == [])
    eventually("nothing is left waiting", lambda: rows(diary, "SELECT count(*) FROM health_pending") == [(0,)])


def cook_from_a_recipe(diary: str) -> None:
    step("Share a recipe as text")
    share("Chilli\nServes 4\n500g beef mince\n2 x 400g tins chopped tomatoes")
    see("Chopped tomatoes")
    shot("11-recipe")
    tap("Save and log")
    tap("Add,")
    eventually("the meal is saved", lambda: rows(diary, "SELECT name, servings FROM saved_meal") == [("Chilli", 4.0)])
    eventually("a serving is in the diary", lambda: rows(diary, "SELECT name FROM diary_entry") == [("Chilli",)])

    step("Type an amount as a sum")
    see("Add food")
    tap_in_diary("Chilli")
    tap("How many")
    type_text("3")
    tap("Divided by")
    type_text("2")
    see("= 1.5")
    shot("19-sum")
    shell("input keyevent BACK")  # closes the keyboard
    tap("Save,")
    eventually("one and a half servings are in the diary", lambda: rows(diary, "SELECT quantity FROM diary_entry") == [(1.5,)])

    step("Offer what's left of it for tomorrow")
    day = today()
    tap(f"{day + timedelta(days=1):%A}")
    see("Chilli from today")
    shot("30-leftovers")
    tap(f"{day:%A}")

    step("Halve and delete by selecting")
    see("Add food")
    tap("More")
    tap("Select foods")
    tap("All")
    see("1 selected")
    shot("12-selected")
    tap("Amount")
    tap("Half")
    eventually("half of it is in the diary", lambda: rows(diary, "SELECT quantity FROM diary_entry") == [(0.75,)])

    step("Split the meal into its foods")
    tap_in_diary("Chilli")
    tap("What's in it")
    scroll_to("Split into separate foods")
    shot("29-whats-in-it")
    tap("Split into separate foods")
    eventually("the foods stand in its place", lambda: rows(diary, "SELECT name FROM diary_entry ORDER BY loggedAt, id") == rows(diary, "SELECT name FROM saved_meal_item ORDER BY position"))
    see("Add food")
    tap("More")
    tap("Select foods")
    tap("All")
    tap("Delete")
    eventually("the diary is empty", lambda: rows(diary, "SELECT count(*) FROM diary_entry") == [(0,)])


def read_a_cookbook() -> None:
    step("Share a photo of a cookbook page")
    page = "/data/local/tmp/recipe_page.jpg"
    adb("push", str(Path(__file__).with_name("recipe_page.jpg")), page)
    shell(f"am start -W -a android.intent.action.SEND -t image/jpeg --eu android.intent.extra.STREAM file://{page} -n {APP}/.MainActivity")
    see("Chilli con carne, 8 ingredients", seconds=60)
    shot("27-cookbook")
    tap("Open the recipe")
    see("Olive oil")
    see("Chopped tomatoes, canned")
    shot("28-cookbook-recipe")
    back_to("Add food")


def share(text: str) -> None:
    shell(f"am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT {shlex.quote(text)} -n {APP}/.MainActivity")


def look_around() -> None:
    step("Open every other screen")
    for tab in ("Meals", "Trends", "Diary"):
        tap(tab)
        time.sleep(1)
        shot(f"13-{tab.lower()}")
    tap("Today")
    see("Previous month")
    shot("13-month")
    back_to("Add food")
    shell("cmd uimode night yes")
    time.sleep(3)
    see("Add food")
    shot("14-dark")
    shell("cmd uimode night no")
    share("https://www.ocado.com/products/heinz-baked-beans-415g-1234")
    see("From Ocado")
    shot("15-link")
    tap("Back")
    see("Add food")


def what_fits() -> None:
    step("Ask what still fits")
    tap("Add food")
    tap("What fits")
    see("Up to")
    shot("16-fits")
    back_to("Trends")


def turn_the_phone() -> None:
    step("Turn the phone on its side, with buttons at the side and a keyboard")
    navigation = "com.android.internal.systemui.navbar"
    had_gestures = shell("settings get secure navigation_mode").strip() == "2"
    shell(f"cmd overlay enable-exclusive --category {navigation}.threebutton")
    shell("settings put secure show_ime_with_hard_keyboard 1")
    shell("settings put system accelerometer_rotation 0")
    shell("settings put system user_rotation 1")
    time.sleep(5)
    see("Add food")
    shot("23-side")
    left, _, right, _ = covered_by("navigationBars")
    under = [words(node) for node in nodes() if node.get("package") == APP and node.get("clickable") == "true" and edges(node)[0] < right and left < edges(node)[2]]
    assert right - left < 400 and not under, f"Buttons from {left} to {right} cover {under}"

    tap("Add food")
    tap("Food, brand or meal")
    type_text("banana")
    shows_above_keyboard("Banana")
    shot("24-side-search")
    tap("Banana")
    tap("How many")
    type_text("2")
    shows_above_keyboard("How many")
    shot("25-side-amount")

    shell("input keyevent BACK")  # closes the keyboard
    back_to("Add food")
    shell("settings put system user_rotation 0")
    if had_gestures:
        shell(f"cmd overlay enable-exclusive --category {navigation}.gestural")
    time.sleep(5)
    see("Add food")


def covered_by(kind: str) -> tuple[int, ...]:
    """Left, top, right and bottom of what the phone itself draws over the app."""
    deadline = time.time() + 30
    while time.time() < deadline:
        sources = re.findall(rf"ype={kind} .*", shell("dumpsys window"))
        for frame in (re.search(r"rame=\[(\d+),(\d+)\]\[(\d+),(\d+)\] .*isible=true", source) for source in sources):
            if frame and int(frame[3]) > int(frame[1]) and int(frame[4]) > int(frame[2]):
                return tuple(map(int, frame.groups()))
        time.sleep(1)
    shot("failed")
    raise AssertionError(f"No {kind} on the screen, only {sources}")


def shows_above_keyboard(text: str) -> None:
    time.sleep(1)
    _, keyboard, _, _ = covered_by("ime")
    _, top, _, bottom = edges(see(text))
    if not top < bottom <= keyboard:
        shot("failed")
        raise AssertionError(f"'{text}' is from {top} to {bottom}, and the keyboard starts at {keyboard}")
    print(f"  ok: '{text}' shows above the keyboard", flush=True)


def set_clock(day: date, hour: int, minute: int) -> None:
    """Moves the phone's clock, which it tells its apps about, as it does for alarms."""
    shell("settings put global auto_time 0")
    zone = datetime.strptime(shell("date +%z").strip(), "%z").tzinfo
    shell(f"cmd alarm set-time {int(datetime(day.year, day.month, day.day, hour, minute, tzinfo=zone).timestamp() * 1000)}")


def today() -> date:
    return date.fromisoformat(shell("date +%F").strip())


def start_in_the_evening() -> None:
    """At midnight the diary moves on to an empty day, which would be in the middle of a test that starts late."""
    set_clock(today(), 19, 0)


def be_reminded(diary: str) -> None:
    step("Be reminded of breakfast, and add it from the reminder")
    first_day = today()
    set_clock(first_day, 8, 0)
    tap("Settings")
    tap("Meals and reminders")
    tap("Remind me to log")
    tap("Allow")
    see("Breakfast")
    tap("Back")
    tap("Diary")
    tap("Add food")
    tap("More")
    tap("Quick calories")
    see("When you only know the number")
    type_text("420")
    tap("Add calories")
    logged = "SELECT kcal FROM diary_entry ORDER BY id"
    eventually("today's breakfast is in the diary", lambda: rows(diary, logged) == [(420.0,)])
    back_to("Add food")
    shell("input keyevent HOME")

    set_clock(first_day + timedelta(days=1), 9, 5)
    time.sleep(3)
    shell("cmd statusbar expand-notifications")
    see("Nothing logged for breakfast yet", 60)
    time.sleep(1)
    shot("17-reminder")
    tap("Add it")
    see("Added breakfast from yesterday")
    shot("18-added")
    eventually("the diary has it for the next day too", lambda: rows(diary, logged) == [(420.0,), (420.0,)])
    tap("Undo")
    eventually("it is gone again", lambda: rows(diary, logged) == [(420.0,)])
    shell("cmd statusbar collapse")

    step("Scan from Quick Settings")
    shell(f"cmd statusbar add-tile {APP}/.ScanTile")
    time.sleep(2)
    shell(f"cmd statusbar click-tile {APP}/.ScanTile")
    see(BEANS, 90)
    back_to("Scan a barcode or label")


def time_the_start() -> None:
    """The first run compiles as it goes. A phone does this overnight with the profile that comes with the app."""
    step("Start again, compiled")
    print("  " + shell(f"cmd package compile -m speed-profile -f {APP}", timeout=300).strip())
    for _ in range(3):
        shell(f"am force-stop {APP}")
        time.sleep(1)
        print("  " + " ".join(re.findall(r"TotalTime: \d+", shell(f"am start -W -n {APP}/.MainActivity"))) + " ms")
    see("Add food")


def crash_on_purpose() -> None:
    step("Nothing went wrong that didn't show")
    problems = f"/data/data/{APP}/no_backup/problems"
    reports = f"cat {problems}/*.txt 2>/dev/null"
    assert not (report := shell(reports, check=False)), report

    step("Crash, and read about it on the next start")
    shell(f"am crash {APP}")
    eventually("there is a report", lambda: "Closed" in shell(f"ls {problems}"), after_crash=True)
    print("  " + shell(reports)[:1500].replace("\n", "\n  "))
    adb("logcat", "-b", "crash", "-c")
    shell(f"am force-stop {APP}")
    shell(f"am start -W -n {APP}/.MainActivity")
    see("CalCounter closed by itself")
    shot("22-closed")
    tap("Carry on")
    see("Add food")


def become_root() -> None:
    """The emulator restarts its side of the connection for this, and drops it at first when it has only just started."""
    for _ in range(20):
        adb("root", check=False)
        adb("wait-for-device")
        if shell("id -u", check=False).strip() == "0":
            return
        time.sleep(3)
    raise RuntimeError("The emulator doesn't give root access")


def let_the_phone_settle() -> None:
    """An app that is opened while the phone is still starting up can stay black and take no taps."""
    adb("shell", "am wait-for-broadcast-idle", check=False, timeout=180)
    shell("input keyevent HOME")
    deadline, seconds_at_home = time.time() + 60, 0
    while seconds_at_home < 5 and time.time() < deadline:
        time.sleep(1)
        is_at_home = "launcher" in shell("dumpsys window | grep mCurrentFocus", check=False).lower()
        seconds_at_home = seconds_at_home + 1 if is_at_home else 0


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    become_root()
    start_in_the_evening()
    let_the_phone_settle()
    adb("install", "-r", sys.argv[1], timeout=300)
    health = ("WRITE_NUTRITION", "WRITE_WEIGHT", "WRITE_HYDRATION", "READ_WEIGHT")
    for permission in ("android.permission.CAMERA", *(f"android.permission.health.{name}" for name in health)):
        shell(f"pm grant {APP} {permission}")
    adb("logcat", "-c")

    diary = f"/data/data/{APP}/databases/diary.db"
    try:
        first_run()
        search_for_drinks()
        log_chicken(diary)
        take_a_suggestion(diary)
        cook_salmon(diary)
        look_where_protein_came_from()
        say_a_meal(diary)
        add_by_voice(diary)
        minimal_view()
        keep_track_of_the_body(diary)
        scan(diary)
        photograph()
        share_with_health(diary)
        cook_from_a_recipe(diary)
        read_a_cookbook()
        what_fits()
        look_around()
        turn_the_phone()
        be_reminded(diary)
        time_the_start()
        crashed()
        crash_on_purpose()
    finally:
        (OUT / "logcat.txt").write_text(adb("logcat", "-d", check=False))
    print("Everything works.")


if __name__ == "__main__":
    main()
