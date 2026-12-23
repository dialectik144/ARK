"""Exercise the installed APK through the Android UI; keep screenshots and XML."""
import hashlib
import argparse
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from smoke_scroll import encode_input_text, scroll_direction, swipe_gesture, visible_content

PACKAGE = "org.dialectik.ark"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("results_dir")
parser.add_argument(
    "--suite",
    choices=("deterministic", "live-integration"),
    default="deterministic",
    help="Run fixture-backed UI regression or real external catalogue/download checks.",
)
ARGS = parser.parse_args()
RESULTS = pathlib.Path(ARGS.results_dir)
RESULTS.mkdir(parents=True, exist_ok=True)
FIXTURE = pathlib.Path("app/src/test/resources/official-openzim-small.zim")
FIXTURE_NAME = "ark-smoke-fixture.zim"
INVALID_NAME = "ark-smoke-invalid.zim"


def adb(*args, timeout=30):
    return subprocess.check_output(["adb", *args], timeout=timeout)


def shell(*args):
    return adb("shell", *args)


def hierarchy():
    last_error = None
    # UIAutomator can return a truncated document while Android is redrawing.
    # Retry the dump so a transport race does not become a product failure.
    for _ in range(5):
        try:
            shell("uiautomator", "dump", "/data/local/tmp/ark-smoke.xml")
            data = adb("exec-out", "cat", "/data/local/tmp/ark-smoke.xml")
            start = data.find(b"<?xml")
            if start >= 0:
                data = data[start:]
            end = data.find(b"</hierarchy>")
            if end >= 0:
                data = data[:end + len(b"</hierarchy>")]
            root = ET.fromstring(data)
            (RESULTS / "last-screen.xml").write_bytes(data)
            return root
        except (ET.ParseError, subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
            last_error = error
            time.sleep(0.25)
    raise last_error


def nodes(root, label, *, selected=None, clickable=None, package=PACKAGE, prefix=False):
    for node in root.iter("node"):
        if package is not None and node.get("package") != package:
            continue
        values = [node.get("text", ""), node.get("content-desc", "")]
        if not any(value.startswith(label) if prefix else value == label for value in values):
            continue
        if selected is not None and node.get("selected") != str(selected).lower():
            continue
        if clickable is not None and node.get("clickable") != str(clickable).lower():
            continue
        yield node


def find_scrolled_down(label, *, timeout=120):
    """Find a label far below the fold, scrolling only downwards.

    The shared find(scroll=True) searches both directions around its starting
    point; a full-length draft answer can push its excerpts section far below.
    """
    deadline = time.monotonic() + timeout
    last_error = None
    while time.monotonic() < deadline:
        try:
            root = hierarchy()
            match = next(nodes(root, label), None)
            if match is not None:
                return match
            swipe(up=True)
        except (ET.ParseError, subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
            last_error = error
        time.sleep(0.3)
    raise AssertionError(f"Missing UI element {label!r} after scrolling down") from last_error


def swipe(up=True):
    shell(*swipe_gesture(up))


def find(label, *, selected=None, clickable=None, package=PACKAGE, prefix=False, scroll=False, timeout=45):
    deadline = time.monotonic() + timeout
    last_error = None
    # A caller returning from a picker may know the target is near the top of
    # the restored page. All other scroll searches start toward lower content.
    direction = scroll != "top"
    before_swipe = None
    while True:
        try:
            root = hierarchy()
            match = next(nodes(root, label, selected=selected, clickable=clickable, package=package, prefix=prefix), None)
            if match is not None:
                return match
            current_view = visible_content(root, PACKAGE)
            if before_swipe is not None:
                direction = scroll_direction(before_swipe, current_view, direction)
                before_swipe = None
            if time.monotonic() >= deadline:
                break
            if scroll:
                before_swipe = current_view
                swipe(up=direction)
        except (ET.ParseError, subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
            last_error = error
            if time.monotonic() >= deadline:
                break
        time.sleep(0.3)
    try:
        root=hierarchy()
        print("Visible UI:", [(node.get("package"), node.get("text"), node.get("content-desc"))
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
    shell("input", "text", encode_input_text(value))


def screenshot(name):
    (RESULTS / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    (RESULTS / f"{name}.xml").write_bytes(ET.tostring(hierarchy(), encoding="utf-8"))


def back():
    shell("input", "keyevent", "KEYCODE_BACK")


def private_directory(directory):
    result = subprocess.run(
        ["adb", "shell", "run-as", PACKAGE, "ls", directory],
        capture_output=True, text=True, timeout=30)
    if result.returncode != 0:
        return []
    return [f"{directory}/{name.strip()}" for name in result.stdout.splitlines() if name.strip()]


def write_private(path, data):
    subprocess.run(
        ["adb", "shell", "run-as", PACKAGE, "dd", f"of={path}"],
        input=data, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=True, timeout=30)


def read_private(path):
    return adb("exec-out", "run-as", PACKAGE, "cat", path)


def corrupt_verification_index():
    expected = "files/archive-verification/" + hashlib.sha256(FIXTURE.read_bytes()).hexdigest() + ".idx"
    indexes = [path for path in private_directory("files/archive-verification") if path.endswith(".idx")]
    assert indexes == [expected], f"Expected only the imported fixture's archive index, got {indexes!r}"
    path = indexes[0]
    data = bytearray(read_private(path))
    assert len(data) > 32, "Persisted verification index is unexpectedly short"
    # Flip one byte in the first chunk's SHA-256 so the bound reader must reject
    # the stale index, rescan the archive, and rebuild the index before reading.
    data[24 + 7] ^= 0x5a
    write_private(path, bytes(data))
    assert read_private(path) == bytes(data), "Failed to persist the stale verification index"


def stub_damaged_model():
    sha = "a" * 64
    content = b"broken-model-bytes"
    metadata = f"originalName=damaged.litertlm\nbytes={len(content)}\nsha256={sha}\n".encode()
    pointer = f"generation={sha}\n".encode()
    generation = f"files/models/generations/{sha}"
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", generation)
    write_private(generation + "/model.litertlm", content)
    write_private(generation + "/metadata.properties", metadata)
    write_private("files/models/active.properties", pointer)


def assert_absent(fragment, *, scroll=False):
    for attempt in range(3 if scroll else 1):
        root = hierarchy()
        for node in root.iter("node"):
            text = (node.get("text") or "") + " " + (node.get("content-desc") or "")
            assert fragment not in text, f"Unexpected UI text {fragment!r} in {text!r}"
        if scroll:
            swipe(up=True)


def tab(label):
    tap(label, clickable=True)
    find(label, selected=True)


def start():
    shell("am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
    find("Home", selected=True)


def choose_file(name):
    try:
        tap(name, package=None, timeout=8)
    except AssertionError:
        tap("Show roots", package=None)
        tap("Downloads", package=None)
        tap(name, package=None)


def choose_fixture():
    choose_file(FIXTURE_NAME)


def exercise():
    start()
    find("Your offline knowledge library")
    screenshot("01-home")

    tab("Library")
    find("Your library is empty")
    screenshot("02-library-empty")
    tap("Add offline knowledge")
    find("Step 1 · Start here: foundational offline knowledge", prefix=True, scroll=True)
    find("Choose a Wikipedia download")
    tap("Choose another collection", scroll=True, clickable=True)
    find("Wiktionary")
    tap("Cancel")
    screenshot("03-acquisition")
    tap("Import from device", scroll=True, clickable=True)
    # Wait for the picker activity to actually be visible before cancelling.
    find("Show roots", package=None)
    back()
    find("Choose a Wikipedia download", scroll="top", timeout=90)
    # Guided setup below the foundational step: with no region configured
    # yet Step 2 prompts for one, and Step 3 lists optional sources.
    find("Step 2 · Relevant to your region", prefix=True, scroll=True)
    find("Step 3 · Specialist and other-region sources (optional)", prefix=True, scroll=True)
    back()
    find("Your library is empty")
    
    tab("Search")
    find("Find an article")
    type_text("Article title or pack name", "arksmokenomatch", scroll=True)
    screenshot("04-search-keyboard")
    back()
    tap("Search", selected=False, clickable=True)
    find("No offline knowledge yet")
    screenshot("05-search-empty")

    tab("Ask ARK")
    tap("Set up offline AI", clickable=True, scroll=True)
    find("Find a model")
    screenshot("06-offline-ai-settings")
    tap("Model actions", scroll=True, clickable=True)
    tap("Test compatibility", scroll=True, clickable=True)
    find("Works on this device")
    screenshot("07-device-setup")
    back()
    tap("Add answer-checking file", scroll=True, clickable=True)
    find("Show roots", package=None)
    back()
    find("Answer checking", scroll=True)
    tap("Change", scroll=True, clickable=True)
    find("Offline library — used for answers")
    find("Your situation — setup preview only")
    tap("Offline library — used for answers")
    tap("Save")
    find("Your situation (setup preview)", prefix=True, scroll=True)
    tap("Change", scroll=True, clickable=True)
    tap("Offline library — used for answers")
    tap("Save")
    find("Offline library", prefix=True, scroll=True)
    screenshot("08-access-settings")
    back()
    find("Ask ARK", selected=True)

    tab("More")
    # This target is near the bottom. A bidirectional sweep can end back near
    # the top at timeout even though the stable selector exists below the fold.
    find_scrolled_down("Check for updates", timeout=60)
    find("Check for updates", clickable=True)
    tap("Open preparedness", clickable=True, scroll=True)
    find("Readiness overview")
    screenshot("09-preparedness")
    tap("View recommended plan", scroll=True, clickable=True)
    tap("Save plan")
    find("Household size:", prefix=True, scroll=True)
    # Household emergency plan: record one field, save, restart, verify it persisted.
    find("No plan yet", scroll=True)
    tap("Open emergency plan", clickable=True, scroll=True)
    find("No plan yet", scroll=True)
    tap("e.g. Community hall, corner of Main and Park", scroll=True)
    shell("input", "text", "Hall")
    back()
    tap("Save emergency plan", clickable=True, scroll=True)
    find("Plan started", prefix=True, scroll=True)
    shell("am", "force-stop", PACKAGE)
    start()
    tab("More")
    tap("Open preparedness", clickable=True, scroll=True)
    find("Plan started", prefix=True, scroll=True)
    tap("Open emergency plan", clickable=True, scroll=True)
    find("Hall", scroll=True)
    tap("Open preparedness", clickable=True, scroll=True)
    # Situation snapshot: only explicit user-entered content is saved, with a
    # visible region/time boundary; the record survives force-stop/restart.
    tap("Record current situation", clickable=True, scroll=True)
    type_text("e.g. Local power outage", "Local outage", scroll=True)
    back()
    type_text("What have you directly observed or been told?", "Mains power is out", scroll=True)
    back()
    tap("Save situation report", clickable=True, scroll=True)
    find("Recorded by you", prefix=True, scroll=True)
    find("Mains power is out", scroll=True)
    shell("am", "force-stop", PACKAGE)
    start()
    tab("More")
    tap("Open preparedness", clickable=True, scroll=True)
    find("Local outage", scroll=True)
    find("Configured region", scroll=True)
    screenshot("09c-situation-report")
    # User profile: the user chooses a region and may record household and
    # environment context. Saving writes the shared region preference, so
    # the emergency strip number follows; the summary survives restart.
    tap("Edit your profile", clickable=True, scroll="top", timeout=120)
    find("Your profile")
    tap("Profile region", clickable=True, scroll=True)
    tap("Australia")
    type_text("e.g. Two adults and a child", "Two adults and a child", scroll=True)
    back()
    type_text("e.g. Coastal town, flood-prone creek nearby", "Flood-prone creek nearby", scroll=True)
    back()
    tap("Save profile", clickable=True, scroll=True)
    find("Profile saved on this device.")
    find("Two adults and a child", scroll=True)
    find("Flood-prone creek nearby", scroll=True)
    find("Emergency · call 000")
    screenshot("09d-user-profile")
    shell("am", "force-stop", PACKAGE)
    start()
    tab("More")
    tap("Open preparedness", clickable=True, scroll=True)
    find("Two adults and a child", scroll=True)
    find("Flood-prone creek nearby", scroll=True)
    find("Australia", scroll=True)
    find("Emergency · call 000")
    screenshot("09e-user-profile-restored")
    swipe(up=True)
    swipe(up=True)
    tap("Open saved supplies", scroll=True, clickable=True)
    find("No supplies yet")
    tap("Browse common supplies", clickable=True)
    find("Search common supplies")
    screenshot("09b-common-supplies")
    tap("Water · L", prefix=True, clickable=True)
    type_text("Quantity", "12", scroll=True)
    back()
    tap("Save", clickable=True)
    find("Water", scroll=True)
    find("12 L", prefix=True, scroll=True)
    screenshot("10-supplies")
    tap("Add 1 to Water", scroll=True, clickable=True)
    find("13 L", prefix=True, scroll=True)
    tap("Remove 1 from Water", scroll=True, clickable=True)
    find("12 L", prefix=True, scroll=True)
    back()
    swipe(up=True)
    swipe(up=True)
    tap("Estimate how long supplies last", scroll=True, clickable=True)
    type_text("Available quantity (litres, kg, or units)", "12", scroll=True)
    back()
    type_text("Number of people", "2", prefix=True, scroll=True)
    back()
    type_text("Quantity used per person per day", "3", scroll=True)
    back()
    tap("Calculate duration", scroll=True, clickable=True)
    find("Estimated duration: 2 days", prefix=True, scroll=True)
    screenshot("11-calculator")

    # Use the repository's existing real OpenZIM test file. Import via the
    # Android document picker, then exercise the actual bound source reader on the fixture’s textual Language entry.
    shell("mkdir", "-p", "/sdcard/Download")
    adb("push", str(FIXTURE), "/sdcard/Download/"+FIXTURE_NAME)
    invalid = RESULTS / "ark-smoke-invalid.zim"
    invalid.write_text("this is not a ZIM archive", encoding="utf-8")
    adb("push", str(invalid), "/sdcard/Download/"+INVALID_NAME)
    for filename in (FIXTURE_NAME, INVALID_NAME):
        shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
              "-d", "file:///sdcard/Download/"+filename)
    tab("Library")
    tap("Add offline knowledge", clickable=True)
    tap("Import from device", scroll=True, clickable=True)
    find("Show roots", package=None)
    choose_file(INVALID_NAME)
    find("Couldn’t add this knowledge pack", prefix=True, timeout=30)
    tab("Library")
    find("Your library is empty", scroll=True)
    screenshot("11b-invalid-import-rejected")
    tap("Add offline knowledge", clickable=True)
    tap("Import from device", scroll=True, clickable=True)
    find("Show roots", package=None)
    choose_fixture()
    find(FIXTURE_NAME, scroll=True)
    screenshot("12-library-populated")
    corrupt_verification_index()
    tab("Search")
    type_text("Article title or pack name", "Language", scroll=True)
    back()
    tap("Search", selected=False, clickable=True)
    try:
        tap("View source", scroll=True, clickable=True, timeout=20)
    except AssertionError:
        tap("View details", scroll=True, clickable=True)
        print("Actual source-reader error:", [n.get("text","") for n in hierarchy().iter("node")], flush=True)
        screenshot("failed-source-reader-details")
        raise
    find("Source details")
    details=[node.get("text","") for node in hierarchy().iter("node")]
    assert any("Document: Language" in value for value in details), details
    screenshot("13-exact-source")
    tap("Close", clickable=True)
    tap("Read article", scroll=True, clickable=True)
    find("A+", clickable=True)
    for unexpected in ("This article was not found", "Webpage not available", "net::ERR"):
        assert_absent(unexpected)
    tap("Bookmark this article", clickable=True)
    find("Remove bookmark", clickable=True)
    tap("A+", clickable=True)
    screenshot("13a-reader")
    back()

    shell("am", "force-stop", PACKAGE)
    start()
    tab("Library")
    find(FIXTURE_NAME)
    tap("Open reader", clickable=True)
    find("A+", clickable=True)
    find("Bookmarks are available in articles")
    for unexpected in ("This article was not found", "Webpage not available", "net::ERR"):
        assert_absent(unexpected)
    back()
    tab("Search")
    type_text("Article title or pack name", "Language", scroll=True)
    back()
    tap("Search", selected=False, clickable=True)
    tap("Read article", scroll=True, clickable=True)
    find("Remove bookmark", clickable=True)
    assert_absent("This article was not found")
    screenshot("13a-bookmark-persisted")
    tap("Remove bookmark", clickable=True)
    find("Bookmark this article", clickable=True)
    back()
    tab("Library")
    find(FIXTURE_NAME)
    # Guided setup with Australia configured in the profile above: Step 2
    # lists region-relevant online sources, labelled not installed. The
    # imported fixture is a manual pack, so no Kiwix/Wikipedia pack may be
    # claimed installed from it.
    tap("Add offline knowledge", clickable=True)
    find("Step 1 · Start here: foundational offline knowledge", prefix=True, scroll=True)
    find("Step 2 · Relevant to your region · Australia", prefix=True, scroll=True)
    find("Australian Red Cross", prefix=True, scroll=True)
    # The foundational Kiwix row must explicitly say that a previously
    # imported manual fixture did not make a Kiwix/Wikipedia pack ready.
    find("Ready offline now:", prefix=True, scroll=True)
    find("Step 3 · Specialist and other-region sources (optional)", prefix=True, scroll=True)
    back()
    tab("More")
    tap("Open knowledge sources", clickable=True, scroll=True)
    find("Knowledge sources")
    # The region was already chosen in the profile above; the directory
    # must show that same region and still allow changing it here.
    tap("Region: Australia", clickable=True)
    tap("Australia")
    find("Relevant to Australia", scroll=True)
    find("Australian Red Cross", prefix=True, scroll=True)
    screenshot("13b-knowledge-directory")
    back()
    shell("am", "force-stop", PACKAGE)
    start()
    tab("More")
    tap("Open knowledge sources", clickable=True, scroll=True)
    find("Knowledge sources")
    find("Region: Australia", clickable=True)
    find("Relevant to Australia", scroll=True)
    find("Australian Red Cross", prefix=True, scroll=True)
    screenshot("13c-region-persisted")
    back()
    tap("Open preparedness", clickable=True, scroll=True)
    find("Water — ", prefix=True, scroll=True)
    tap("Open my supplies", scroll=True, clickable=True)
    find("Water", scroll=True)
    find("12 L", prefix=True, scroll=True)
    tap("Remove Water", scroll=True, clickable=True)
    find("No supplies yet", scroll=True)

    shell("cmd", "uimode", "night", "yes")
    shell("settings", "put", "system", "font_scale", "1.30")
    tab("Home")
    find("Your offline knowledge library")
    screenshot("14-dark-larger-text")
    for label in ("Library", "Search", "Ask ARK", "More", "Home"):
        tab(label)
    screenshot("15-narrow-navigation")


def live_knowledge_catalogue():
    start()
    tab("Library")
    tap("Add offline knowledge", clickable=True)
    tap("Choose a Wikipedia download", clickable=True, scroll=True)
    find("Choose Wikipedia", timeout=90)
    options=[n.get("text") for n in hierarchy().iter("node")
             if n.get("package")==PACKAGE and " • " in n.get("text","")]
    assert options, "Kiwix catalogue did not expose a downloadable option"
    tap(options[0])
    try:
        find("Cancel", timeout=90)
    except AssertionError:
        tap("Couldn’t read download details. Tap for details.", clickable=True, timeout=5)
        print("Actual Kiwix metadata error:", [n.get("text","") for n in hierarchy().iter("node")], flush=True)
        screenshot("failed-knowledge-metadata-details")
        raise
    root=hierarchy()
    messages=[n.get("text","") for n in root.iter("node")]
    assert any("Source: https://" in value and ".zim" in value and ".zim.meta4" not in value for value in messages), messages
    assert any("Publisher checksum available." in value for value in messages), messages
    screenshot("16-live-knowledge-download-confirmation")

    # Real acquisition journey for the smallest catalogue pack: download it,
    # force-stop ARK mid-transfer (DownloadManager carries on), reopen, then
    # publisher-verify, add to Library, search and read. Manual import is
    # not substituted for this path.
    title=options[0].split(" • ")[0].strip()
    tap("Download", clickable=True)
    # Wait until the task is registered and visible before interrupting, so
    # the force-stop races neither the tap nor the task-record write.
    find("Refresh downloads", clickable=True, scroll=True, timeout=60)
    shell("am", "force-stop", PACKAGE)
    start()
    tab("Library")
    deadline=time.monotonic()+300
    action_label=None
    while time.monotonic()<deadline:
        for candidate in (f"Verify {title}", f"Add verified {title} to library"):
            try:
                find(candidate, clickable=True, timeout=8)
                action_label=candidate
                break
            except AssertionError:
                pass
        if action_label:
            break
        try:
            tap("Refresh downloads", clickable=True, timeout=5)
        except AssertionError:
            tab("Library")
        time.sleep(2)
    assert action_label, f"Downloaded pack {title!r} never became actionable in Library"
    if action_label.startswith("Verify "):
        tap(action_label, clickable=True)
        find(f"Add verified {title} to library", clickable=True, scroll=True, timeout=300)
    screenshot("16b-live-pack-verified")
    tap(f"Add verified {title} to library", clickable=True, scroll=True)
    find(title, scroll=True, timeout=180)
    screenshot("16c-live-pack-in-library")
    tab("Search")
    type_text("Article title or pack name", title, scroll=True)
    back()
    tap("Search", selected=False, clickable=True)
    tap("Read article", scroll=True, clickable=True, timeout=120)
    find("A+", clickable=True, timeout=120)
    for unexpected in ("This article was not found", "Webpage not available", "net::ERR"):
        assert_absent(unexpected)
    screenshot("16d-live-pack-reader")
    back()


def live_model_catalogue():
    start()
    tab("Ask ARK")
    tap("Set up offline AI", clickable=True, scroll=True)
    tap("Find a model", scroll=True, clickable=True)
    find("Choose a field companion model", timeout=90)
    tap("Balanced offline AI", prefix=True)
    find("Cancel")
    screenshot("17-live-model-download-confirmation")
    tap("Cancel")
    tap("Review all model options", scroll=True, clickable=True)
    tap("Lightweight offline AI", prefix=True)
    tap("Download", clickable=True)
    find("Verify and install", clickable=True, scroll=True, timeout=180)
    tap("Verify and install", clickable=True)
    find("Offline AI is installed and ready.", scroll=True, timeout=115)
    find("Installed · digest verified", scroll=True, timeout=20)
    screenshot("18-live-model-installed")
    shell("am", "force-stop", PACKAGE)
    start()
    tab("More")
    tap("Open offline setup", clickable=True, scroll=True)
    find("Installed · ", prefix=True, scroll=True)

    # Genuine grounded generation with the installed 135M model: import the
    # fixture pack, ask a question it can answer, and open the citation.
    shell("mkdir", "-p", "/sdcard/Download")
    adb("push", str(FIXTURE), "/sdcard/Download/"+FIXTURE_NAME)
    shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
          "-d", "file:///sdcard/Download/"+FIXTURE_NAME)
    tab("Library")
    tap("Add offline knowledge", clickable=True)
    tap("Import from device", scroll=True, clickable=True)
    find("Show roots", package=None)
    choose_fixture()
    find(FIXTURE_NAME, scroll=True)
    tab("Ask ARK")
    type_text("Ask a question", "Language", scroll=True)
    back()
    tap("Ask offline AI", clickable=True, scroll=True)
    try:
        find("AI draft · unverified", prefix=True, scroll=True, timeout=240)
    except AssertionError:
        try:
            tap("View details", scroll=True, clickable=True, timeout=15)
            print("Actual draft failure:", [n.get("text","") for n in hierarchy().iter("node") if n.get("text")], flush=True)
            screenshot("failed-draft-details")
        except Exception:
            pass
        raise
    assert_absent("ARK couldn’t generate a draft")
    find_scrolled_down("Library excerpts retrieved")
    screenshot("19-live-model-draft")
    tap("Read article", scroll=True, clickable=True, timeout=90)
    find("A+", clickable=True)
    assert_absent("This article was not found")
    screenshot("20-live-citation-reader")


def model_lifecycle():
    # Model import cancellation and unsupported-format preflight are local and
    # deterministic. No catalogue or model download is needed to assert that
    # neither flow activates a model.
    shell("mkdir", "-p", "/sdcard/Download")
    invalid_model = RESULTS / "ark-smoke-unsupported-model.bin"
    invalid_model.write_bytes(b"not a LiteRT-LM model")
    adb("push", str(invalid_model), "/sdcard/Download/ark-smoke-unsupported-model.bin")
    shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
          "-d", "file:///sdcard/Download/ark-smoke-unsupported-model.bin")
    start()
    tab("Ask ARK")
    tap("Set up offline AI", clickable=True, scroll=True)
    find("Offline model status: No model installed")
    tap("Model actions", clickable=True, scroll=True)
    tap("Import model file", clickable=True)
    find("Show roots", package=None)
    back()
    find("No model installed", scroll=True)
    tap("Model actions", clickable=True, scroll=True)
    tap("Import model file", clickable=True)
    find("Show roots", package=None)
    choose_file("ark-smoke-unsupported-model.bin")
    find("Not supported · a .litertlm model bundle is required")
    try:
        find("Import model", clickable=True, timeout=2)
    except AssertionError:
        pass
    else:
        raise AssertionError("Unsupported model format exposed an Import model action")
    tap("Cancel import and keep the current model unchanged", package=None, clickable=True)
    find("No model installed", scroll=True)
    screenshot("15-model-import-rejected")
    shell("am", "force-stop", PACKAGE)
    stub_damaged_model()
    start()
    tab("More")
    tap("Open offline setup", clickable=True, scroll=True)
    find("Installed · ", prefix=True, scroll=True)
    find("Check model integrity", clickable=True, scroll=True)
    screenshot("16-model-metadata-only")
    tap("Check model integrity", clickable=True, scroll=True)
    find("Integrity check failed", prefix=True, timeout=30)
    tap("Close model integrity details", clickable=True)
    find("Repair or replace offline AI", clickable=True, scroll=True)
    screenshot("17-model-damaged")
    tap("Model actions", clickable=True, scroll=True)
    tap("Remove offline AI", clickable=True)
    tap("Remove", clickable=True)
    find("Model actions for No model installed", scroll="top", timeout=90)
    find("Find a model", clickable=True, scroll=True)
    screenshot("18-model-removed")


def state_restore():
    # Migration proof: preferences extracted from a previous install
    # (written here directly, byte-for-byte as adb run-as extraction would
    # produce) are read back by the app after a signer-change reinstall.
    start()
    shell("am", "force-stop", PACKAGE)
    items = '[{"name":"Water","quantity":12.0,"unit":"L","category":"water","expiry":"","location":""}]'
    write_private("shared_prefs/resources.xml",
                  f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map><string name=\"items\">{items}</string></map>\n".encode())
    write_private("shared_prefs/readiness.xml",
                  b"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map><int name=\"household_size\" value=\"7\" /></map>\n")
    write_private("shared_prefs/catalogue.xml",
                  b"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map><string name=\"region\">Australia</string></map>\n")
    start()
    tab("More")
    tap("Open preparedness", clickable=True, scroll=True)
    find("Readiness overview")
    swipe(up=True)
    swipe(up=True)
    tap("Open my supplies", scroll=True, clickable=True)
    find("Water", scroll=True)
    find("12 L", prefix=True, scroll=True)
    screenshot("21-state-restored-supplies")
    tab("More")
    tap("Open knowledge sources", clickable=True, scroll=True)
    find("Region: Australia", clickable=True)
    screenshot("22-state-restored-region")


def run_test(name, test):
    print("Starting "+name, flush=True)
    try:
        shell("am", "force-stop", PACKAGE)
        shell("pm", "clear", PACKAGE)
        shell("cmd", "uimode", "night", "no")
        shell("settings", "put", "system", "font_scale", "1.0")
        test()
        print("Passed "+name, flush=True)
        return True
    except Exception:
        import traceback
        traceback.print_exc()
        return False
    finally:
        try:
            screenshot("final-"+name)
        except Exception:
            import traceback
            traceback.print_exc()


if ARGS.suite == "deterministic":
    suite_tests = [
        ("consumer-flow", exercise),
        ("model-lifecycle", model_lifecycle),
        ("state-restore", state_restore),
    ]
else:
    suite_tests = [
        ("live-knowledge-catalogue", live_knowledge_catalogue),
        ("live-model-catalogue", live_model_catalogue),
    ]
print("Android smoke suite: " + ARGS.suite, flush=True)
results = [run_test(name, test) for name, test in suite_tests]
if not all(results):
    raise SystemExit("Android smoke suite failed: " + ARGS.suite)
