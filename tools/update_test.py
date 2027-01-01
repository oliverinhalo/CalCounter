"""Updates the app on a running emulator the ways a person can, and checks that everything in it is still there.

Needs what tools/build_for_update.sh built. The last release is filled by its own copy of tools/smoke_test.py, because that
knows its screens. Then come an update by hand, one from inside the app, and one that the app installs by itself.
"""
import hashlib
import http.server
import importlib.util
import json
import re
import threading
import time
from pathlib import Path
from types import ModuleType

import smoke_test as phone
from smoke_test import APP, adb, eventually, rows, see, shell, shot, step, tap

BUILT = Path("build/update")
DIARY = f"/data/data/{APP}/databases/diary.db"
SETTINGS = f"/data/data/{APP}/files/datastore/settings.preferences_pb"
LATER = "99.0.0"
CHANGES_BY_ITSELF = {"opened_version", "last_update_check", "reminded_until", "install_updates", "updates_by_themselves", "tried_to_install"}


def last_releases_test() -> ModuleType:
    spec = importlib.util.spec_from_file_location("previous_smoke_test", "build/previous/tools/smoke_test.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


# ---- What is in the app ----

def fields(message: bytes) -> list[tuple[int, bytes]]:
    """The fields of a protocol buffer as they are, which is enough to compare them."""
    def number() -> int:
        nonlocal at
        value = shift = 0
        while True:
            byte = message[at]
            at += 1
            value |= (byte & 127) << shift
            shift += 7
            if byte < 128:
                return value

    found, at = [], 0
    while at < len(message):
        tag = number()
        start = at
        match tag & 7:
            case 0: number()
            case 1: at += 8
            case 2:
                length = number()
                start = at
                at += length
            case 5: at += 4
        found.append((tag >> 3, message[start:at]))
    return found


def settings() -> dict[str, bytes]:
    local = BUILT / "settings.pb"
    adb("pull", SETTINGS, str(local))
    pairs = [dict(fields(entry)) for _, entry in fields(local.read_bytes())]
    return {pair[1].decode(): pair[2] for pair in pairs}


def tables() -> dict[str, list[dict]]:
    names = [name for name, in rows(DIARY, "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata', 'room_master_table')")]
    content = {}
    for name in names:
        columns = [column[1] for column in rows(DIARY, f"PRAGMA table_info({name})")]
        content[name] = [dict(zip(columns, row)) for row in rows(DIARY, f"SELECT * FROM {name} ORDER BY rowid")]
    return content


class Content:
    def __init__(self) -> None:
        shell(f"am force-stop {APP}")  # so that nothing is written while it's read
        self.tables, self.settings = tables(), settings()

    def missing_from(self, later: "Content") -> list[str]:
        """New tables, columns and settings are fine. What was there has to be there unchanged."""
        gone = []
        for name, before in self.tables.items():
            after = later.tables.get(name, [])
            if len(before) != len(after) or any(new.get(column, "gone") != value for old, new in zip(before, after) for column, value in old.items()):
                gone.append(f"{name}: {before} became {after}")
        gone += [f"{key}: {value} became {later.settings.get(key)}" for key, value in self.settings.items() if key not in CHANGES_BY_ITSELF and later.settings.get(key) != value]
        return gone


def check_nothing_is_lost(before: Content) -> None:
    open_app()  # which is when the database is brought up to date
    see("Add food")
    see("Chicken breast, skinless")
    missing = before.missing_from(Content())
    if missing:
        raise AssertionError("Lost in the update:\n" + "\n".join(missing))
    print(f"  all there: {', '.join(f'{len(found)} {name}' for name, found in before.tables.items() if found)}, {len(before.settings)} settings")


def open_app() -> None:
    shell(f"am start -W -n {APP}/.MainActivity")


def installed_version() -> str:
    found = re.search(r"versionName=(\S+)", shell(f"dumpsys package {APP}"))
    return found.group(1) if found else "none"


# ---- What the app finds on the internet ----

def offer(apk: Path) -> None:
    content = apk.read_bytes()
    release = json.dumps({
        "tag_name": f"v{LATER}", "html_url": "http://localhost:8000/page", "body": "- **Better.** In every way\n\n**Install:** open the file",
        "assets": [{"name": f"CalCounter-{LATER}.apk", "browser_download_url": f"http://localhost:8000/CalCounter-{LATER}.apk", "size": len(content), "digest": f"sha256:{hashlib.sha256(content).hexdigest()}"}],
    }).encode()

    class GitHub(http.server.BaseHTTPRequestHandler):
        def do_GET(self) -> None:
            answer = release if self.path == "/latest" else content
            self.send_response(200)
            self.send_header("Content-Length", str(len(answer)))
            self.end_headers()
            self.wfile.write(answer)

        def log_message(self, form: str, *parts) -> None:
            print("  asked for " + form % parts)

    threading.Thread(target=http.server.ThreadingHTTPServer(("localhost", 8000), GitHub).serve_forever, daemon=True).start()
    adb("reverse", "tcp:8000", "tcp:8000")


# ---- The updates ----

def fill_last_release() -> Content:
    adb("install", str(BUILT / "previous.apk"), timeout=300)
    print(f"  version {installed_version()}")
    previous = last_releases_test()
    previous.first_run()
    previous.log_chicken(DIARY)
    previous.take_a_suggestion(DIARY)
    previous.cook_salmon(DIARY)
    previous.keep_track_of_the_body(DIARY)
    return Content()


def update_by_hand(before: Content) -> None:
    step("Install this version over the last release")
    adb("install", "-r", str(BUILT / "this.apk"), timeout=300)
    print(f"  version {installed_version()}")
    check_nothing_is_lost(before)


def update_in_the_app(before: Content) -> None:
    step("Update from inside the app")
    open_app()
    tap("Settings")
    tap("Updates and about")
    tap("Check for updates")
    see(f"Version {LATER} is ready")
    see("Better")
    shot("30-update")
    tap("Read more")
    see("Better. In every way")
    tap("Update now")
    eventually("Android asks", lambda: any(phone.words(node) == "Update" for node in phone.nodes()))
    shot("31-android-asks")
    tap("Update")
    eventually("the later version is installed", lambda: installed_version() == LATER)
    check_nothing_is_lost(before)


def update_by_itself(before: Content) -> None:
    step("Let the app update itself while nobody is using it")
    adb("install", "-r", "-d", str(BUILT / "this.apk"), timeout=300)
    open_app()
    tap("Settings")
    tap("Updates and about")
    # It is on from the start. Turning it off and on again makes it look right away.
    tap("Install updates by itself")
    time.sleep(2)
    tap("Install updates by itself")
    time.sleep(2)
    shot("32-by-itself")
    if installed_version() == LATER:
        raise AssertionError("It updated while it was being used")
    shell("input keyevent HOME")
    eventually("the later version is installed", lambda: installed_version() == LATER, 300)
    check_nothing_is_lost(before)


def main() -> None:
    phone.OUT.mkdir(parents=True, exist_ok=True)
    phone.become_root()
    phone.start_in_the_evening()
    phone.let_the_phone_settle()
    adb("logcat", "-c")
    try:
        step("Fill the last release")
        before = fill_last_release()
        update_by_hand(before)
        offer(BUILT / "later.apk")
        # What somebody allows on the page that Android opens for it.
        shell(f"appops set {APP} REQUEST_INSTALL_PACKAGES allow")
        update_in_the_app(before)
        update_by_itself(before)
        phone.crashed()
    finally:
        (phone.OUT / "logcat.txt").write_text(adb("logcat", "-d", check=False))
    print("Nothing was lost.")


if __name__ == "__main__":
    main()
