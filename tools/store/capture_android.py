"""Capture an existing Daybreak build on a fresh, dedicated English Android emulator."""
from pathlib import Path
import subprocess
import sys
import re
import time
from xml.etree import ElementTree

serial = sys.argv[1]
output = Path(".scratch/captures")
output.mkdir(exist_ok=True, parents=True)
package = "com.kovlen.daybreak"

def adb(*parts):
    return subprocess.check_output(["adb", "-s", serial, *map(str, parts)], timeout=40)

def nodes():
    for _ in range(4):
        raw = adb("exec-out", "uiautomator", "dump", "/dev/tty")
        if b"</hierarchy>" in raw:
            tree = ElementTree.fromstring(raw[raw.index(b"<?xml"):raw.index(b"</hierarchy>")+12])
            return [n.attrib for n in tree.iter("node") if n.get("package") == package]
        time.sleep(1)
    raise RuntimeError("UI not available")

def click(label, scroll=False):
    for _ in range(3):
        visible = nodes()
        for node in visible:
            if label in (node["text"], node["content-desc"]):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
                adb("shell", "input", "tap", (x1 + x2) // 2, (y1 + y2) // 2)
                time.sleep(.85)
                return
        if scroll:
            adb("shell", "input", "swipe", 535, 1420, 535, 485, 530)
        time.sleep(.7)
    raise RuntimeError((label, [n["text"] for n in visible if n["text"]]))

def snapshot(slug):
    data = adb("exec-out", "screencap", "-p")
    if not data.startswith(b"\x89PNG"):
        raise ValueError("Expected Android PNG screenshot")
    (output / (slug + ".png")).write_bytes(data)
    print(slug, flush=True)

def ready():
    if not serial.startswith("emulator-") or adb("emu", "avd", "name").splitlines()[0] not in (b"DaybreakStore", b"KovlenStore"):
        raise ValueError("Use a clean emulator named DaybreakStore")
    if b"1080x1920" not in adb("shell", "wm", "size"):
        raise ValueError("Set emulator display to 1080x1920")
    adb("shell", "input", "keyevent", "WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "am", "start", "-W", "-n", package + "/.MainActivity")
    time.sleep(1)

def captures():
    ready()
    for scale in ["window_animation_scale", "transition_animation_scale", "animator_duration_scale"]:
        adb("shell", "settings", "put", "global", scale, 0)
    click("Try the weekday routine")
    snapshot("06-routine")
    click("Save alarm")
    time.sleep(3.2)
    snapshot("07-alarms")
    capture_missions()

def capture_missions():
    click("Missions")
    snapshot("01-missions")
    for label, slug in [("Math", "02-math"), ("Memory", "04-memory"), ("Color hunt", "03-color")]:
        click(label, scroll=True)
        if label != "Memory":
            expected = "Solve the problem" if label == "Math" else "Shuffle color"
            if not any(n["text"] == expected for n in nodes()):
                raise RuntimeError("Mission did not finish opening")
        else:
            time.sleep(.35)
        snapshot(slug)
        adb("shell", "input", "keyevent", "BACK")
        time.sleep(1.2)
    click("Sleep")
    snapshot("05-sleep")

if __name__ == "__main__":
    captures()
