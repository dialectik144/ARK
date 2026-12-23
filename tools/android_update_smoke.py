"""Verify release APK fresh install and stable-to-stable update on Android.

The release APK is not debuggable, so user state is created and checked only
through the real UI. The update itself goes through the Android package manager
(`adb install -r`), which enforces the same package identity, version and
signing-certificate rules as the user-approved package installer.
"""
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "org.dialectik.ark"

RESULTS = pathlib.Path(sys.argv[1])
PREVIOUS_APK = pathlib.Path(sys.argv[2]) if sys.argv[2] else None
CURRENT_APK = pathlib.Path(sys.argv[3])
PREVIOUS_CODE = int(sys.argv[4])
CURRENT_CODE = int(sys.argv[5])
SIGNER = sys.argv[6]
FRESH_ONLY = PREVIOUS_APK is None or PREVIOUS_CODE <= 0
RESULTS.mkdir(parents=True, exist_ok=True)


def adb(*args, timeout=60):
    return subprocess.check_output(["adb", *args], timeout=timeout)


def shell(*args):
    return adb("shell", *args)


def hierarchy():
    shell("uiautomator", "dump", "/data/local/tmp/ark-update-smoke.xml")
    data = adb("exec-out", "cat", "/data/local/tmp/ark-update-smoke.xml")
    (RESULTS / "last-screen.xml").write_bytes(data)
    return ET.fromstring(data)


def nodes(root, label, *, selected=None, clickable=None, prefix=False, contains=False):
    for node in root.iter("node"):
        if node.get("package") != PACKAGE:
            continue
        values = [node.get("text", ""), node.get("content-desc", "")]
        if contains:
            matched = any(label in value for value in values)
        elif prefix:
            matched = any(value.startswith(label) for value in values)
        else:
            matched = any(value == label for value in values)
        if not matched:
            continue
        if selected is not None and node.get("selected") != str(selected).lower():
            continue
        if clickable is not None and node.get("clickable") != str(clickable).lower():
            continue
        yield node


def swipe(up=True):
    # Stay inside the content viewport above the fixed emergency/navigation
    # chrome on the 720x1280 emulator.
    shell("input", "swipe", "360", "780" if up else "280", "360", "280" if up else "780", "700")


def should_scroll(attempts):
    # Sweep down briefly, then up across the starting point, then keep
    # alternating in eight-step sweeps.
    if attempts < 4:
        return True
    return ((attempts - 4) // 8) % 2 == 1


def find(label, *, selected=None, clickable=None, prefix=False, contains=False, scroll=False, timeout=60):
    deadline = time.monotonic() + timeout
    last_error = None
    attempts = 0
    while time.monotonic() < deadline:
        try:
            root = hierarchy()
            match = next(nodes(root, label, selected=selected, clickable=clickable, prefix=prefix, contains=contains), None)
            if match is not None:
                return match
            if scroll:
                swipe(up=should_scroll(attempts))
                attempts += 1
        except (ET.ParseError, subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
            last_error = error
        time.sleep(0.3)
    try:
        root = hierarchy()
        print("Visible UI:", [(node.get("text"), node.get("content-desc"))
                              for node in root.iter("node") if node.get("text") or node.get("content-desc")], flush=True)
    except (ET.ParseError, subprocess.CalledProcessError, subprocess.TimeoutExpired):
        pass
    raise AssertionError(f"Missing UI element {label!r} (selected={selected})") from last_error


def tap(label, **kwargs):
    node = find(label, **kwargs)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.attrib["bounds"]))
    assert x2 > x1 and y2 > y1, (label, node.attrib["bounds"])
    shell("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def type_text(label, value, **kwargs):
    tap(label, **kwargs)
    shell("input", "text", value)


def back():
    shell("input", "keyevent", "KEYCODE_BACK")


def screenshot(name):
    (RESULTS / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    (RESULTS / f"{name}.xml").write_bytes(ET.tostring(hierarchy(), encoding="utf-8"))


def start():
    shell("am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
    find("Home", selected=True)


def tab(label):
    tap(label, clickable=True)
    find(label, selected=True)


def uninstall():
    subprocess.run(["adb", "uninstall", PACKAGE], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=60)


def install(apk, *, replace, expect_success=True, label="install"):
    args = ["adb", "install"] + (["-r"] if replace else []) + [str(apk)]
    result = subprocess.run(args, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=300)
    output = result.stdout
    (RESULTS / f"{label}.txt").write_text(output, encoding="utf-8")
    print(f"{label}: {output.strip()}", flush=True)
    if expect_success:
        assert result.returncode == 0 and "Success" in output, f"{label} failed: {output}"
    else:
        assert result.returncode != 0 and "Success" not in output, f"{label} unexpectedly succeeded: {output}"
    return output


def installed_version():
    dump = adb("shell", "dumpsys", "package", PACKAGE).decode("utf-8", "replace")
    (RESULTS / "package-dump.txt").write_text(dump, encoding="utf-8")
    match = re.search(r"\bversionCode=(\d+)", dump)
    assert match, "Could not read installed versionCode from dumpsys package."
    return int(match.group(1))


def verify_build_on_more(code):
    tab("More")
    find(f"build {code}", contains=True, scroll=True)
    find("Check for updates", clickable=True, scroll=True)


def create_supply_and_region():
    tab("More")
    tap("Open preparedness", clickable=True, scroll=True)
    find("Readiness overview")
    tap("Open my supplies", clickable=True, scroll=True)
    find("No supplies yet", scroll=True)
    tap("Browse common supplies", clickable=True, scroll=True)
    find("Search common supplies")
    tap("Water · L", prefix=True, clickable=True)
    type_text("Quantity", "12", scroll=True)
    back()
    tap("Save", clickable=True)
    find("Water", scroll=True)
    find("12 L", prefix=True, scroll=True)
    screenshot("01-created-supplies")
    tab("More")
    tap("Open knowledge sources", clickable=True, scroll=True)
    tap("Region: Global", clickable=True, scroll=True)
    tap("Australia")
    find("Region: Australia", clickable=True, scroll=True)
    screenshot("02-created-region")
    shell("am", "force-stop", PACKAGE)


def verify_persisted_state(label):
    start()
    tab("More")
    tap("Open preparedness", clickable=True, scroll=True)
    find("Readiness overview")
    tap("Open my supplies", clickable=True, scroll=True)
    find("Water", scroll=True)
    find("12 L", prefix=True, scroll=True)
    screenshot(f"{label}-supplies")
    tab("More")
    tap("Open knowledge sources", clickable=True, scroll=True)
    find("Region: Australia", clickable=True, scroll=True)
    screenshot(f"{label}-region")


def exercise():
    print(f"Release update smoke: previous={PREVIOUS_CODE if not FRESH_ONLY else 'none'} current={CURRENT_CODE} signer={SIGNER}", flush=True)
    uninstall()

    if not FRESH_ONLY:
        # 1. Fresh install of the previous stable release.
        install(PREVIOUS_APK, replace=False, label="install-previous-fresh")
        assert installed_version() == PREVIOUS_CODE, "Previous release versionCode mismatch after fresh install."
        start()
        verify_build_on_more(PREVIOUS_CODE)
        create_supply_and_region()

        # 2. Stable-to-stable update through Android's package manager. The
        # install succeeds only if package id and signing certificate match.
        install(CURRENT_APK, replace=True, label="update-current")
        assert installed_version() == CURRENT_CODE, "Current release versionCode mismatch after update."

        # 3. An older build with the same signer must be rejected by the package
        # manager, and the updated install must remain untouched.
        downgrade = install(PREVIOUS_APK, replace=True, expect_success=False, label="reject-downgrade")
        assert "VERSION_DOWNGRADE" in downgrade, f"Expected a version-downgrade rejection, got: {downgrade}"
        assert installed_version() == CURRENT_CODE, "Failed downgrade attempt changed the installed build."

        # 4. The updated app must retain the data created in the previous build.
        verify_persisted_state("03-updated")
        verify_build_on_more(CURRENT_CODE)
        screenshot("04-updated-about")
    else:
        install(CURRENT_APK, replace=False, label="install-current-fresh")
        assert installed_version() == CURRENT_CODE, "Current release versionCode mismatch after fresh install."
        start()
        verify_build_on_more(CURRENT_CODE)
        screenshot("01-current-about")

    # 5. A clean fresh install of the current release must also work and start
    # without leftover state.
    shell("am", "force-stop", PACKAGE)
    uninstall()
    install(CURRENT_APK, replace=False, label="install-current-fresh")
    assert installed_version() == CURRENT_CODE, "Current release versionCode mismatch after clean fresh install."
    start()
    verify_build_on_more(CURRENT_CODE)
    tab("More")
    tap("Open preparedness", clickable=True, scroll=True)
    find("Readiness overview")
    tap("Open my supplies", clickable=True, scroll=True)
    find("No supplies yet", scroll=True)
    screenshot("05-fresh-current-supplies")
    print("Passed release install/update smoke.", flush=True)


exercise()
