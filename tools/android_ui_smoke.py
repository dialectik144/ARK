import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "org.dialectik.ark"
RESULTS = pathlib.Path(sys.argv[1])
RESULTS.mkdir(parents=True, exist_ok=True)


def adb(*args, timeout=30):
    return subprocess.check_output(["adb", *args], timeout=timeout)


def shell(*args):
    return adb("shell", *args)


def hierarchy():
    shell("uiautomator", "dump", "/sdcard/ark-smoke.xml")
    data = adb("exec-out", "cat", "/sdcard/ark-smoke.xml")
    (RESULTS / "last-screen.xml").write_bytes(data)
    return ET.fromstring(data)


def find(label, *, selected=None, clickable=None):
    deadline = time.monotonic() + 35
    last_error = None
    while time.monotonic() < deadline:
        try:
            root = hierarchy()
            for node in root.iter("node"):
                if node.get("package") == PACKAGE and node.get("text") == label:
                    if selected is not None and node.get("selected") != str(selected).lower():
                        continue
                    if clickable is not None and node.get("clickable") != str(clickable).lower():
                        continue
                    return node
        except (ET.ParseError, subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
            last_error = error
        time.sleep(0.5)
    raise AssertionError(f"Missing UI element {label!r} (selected={selected})") from last_error


def tap(label, *, selected=None):
    node = find(label, selected=selected, clickable=None if label == "Article title or topic" else True)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.attrib["bounds"]))
    assert x2 > x1 and y2 > y1, (label, node.attrib["bounds"])
    shell("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def screenshot(name):
    (RESULTS / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def back():
    shell("input", "keyevent", "KEYCODE_BACK")


def exercise():
    shell("am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
    find("Home", selected=True)
    find("Your offline knowledge library")
    screenshot("01-home")

    tap("Library")
    find("Library", selected=True)
    find("Your library is empty")
    screenshot("02-library")
    tap("Add offline knowledge")
    find("Choose a file")
    back()
    find("Your library is empty")

    tap("Search")
    find("Search", selected=True)
    find("Find an article")
    tap("Article title or topic")
    shell("input", "text", "arksmokenomatch")
    screenshot("03-search-keyboard")
    back()
    find("Search", selected=True)
    tap("Search", selected=False)
    find("No offline knowledge yet")
    screenshot("04-search")

    tap("Ask ARK")
    find("Ask ARK", selected=True)
    find("Set up offline AI")
    screenshot("05-ask-ark")
    tap("Set up offline AI")
    find("Add offline AI model")
    screenshot("06-offline-ai-settings")
    back()
    find("Ask ARK", selected=True)

    tap("More")
    find("More", selected=True)
    tap("Open preparedness")
    find("Emergency information")
    screenshot("07-preparedness")
    back()
    find("More", selected=True)

    shell("cmd", "uimode", "night", "yes")
    shell("settings", "put", "system", "font_scale", "1.30")
    tap("Home")
    find("Home", selected=True)
    find("Your offline knowledge library")
    screenshot("08-dark-larger-text")


try:
    exercise()
finally:
    screenshot("final-screen")
