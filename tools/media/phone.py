#!/usr/bin/env python3
"""Drives an Android emulator from a list of small steps, for the pictures in docs/media.

    SERIAL=emulator-5556 OUT=shots python3 tools/media/phone.py clean tap "Where to" shot map rec ride 12

Steps: clean (tidy status bar), ls, tap TEXT, tapn N TEXT, xy X Y, drag X1 Y1 X2 Y2 MS, text WORDS,
slow WORDS (typed letter by letter), back, wait SECONDS, shot NAME, rec NAME SECONDS, stop.
`rec` films in the background; `stop` waits for it. Texts are found through Android's own accessibility tree.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ADB = ["adb", "-s", os.environ.get("SERIAL", "emulator-5554")]
OUT = os.environ.get("OUT", ".")
if not ADB[2].startswith("emulator-"):
    sys.exit("Only for emulators (SERIAL=emulator-5554).")


def sh(*a):
    return subprocess.run(ADB + ["shell", *a], capture_output=True, text=True).stdout


def nodes():
    for _ in range(4):
        x = subprocess.run(ADB + ["exec-out", "uiautomator dump /dev/tty"], capture_output=True, text=True).stdout
        i, j = x.find("<?xml"), x.rfind("</hierarchy>")
        if i >= 0 and j > 0:
            break
        time.sleep(1)
    else:
        return []
    found = []
    for n in ET.fromstring(x[i:j + 12]).iter("node"):
        t = n.get("text") or n.get("content-desc")
        if not t and "EditText" in n.get("class"):
            t = "<edit>"
        if t:
            a, b, c, d = map(int, re.findall(r"-?\d+", n.get("bounds")))
            found.append((t, (a + c) // 2, (b + d) // 2))
    return found


def tap(t, n=0):
    seen = nodes()
    m = [x for x in seen if x[0].strip().lower() == t.lower()] or [x for x in seen if t.lower() in x[0].lower()]
    if len(m) <= n:
        print("NOT FOUND", t, [x[0][:30] for x in seen])
        return
    sh("input", "tap", str(m[n][1]), str(m[n][2]))
    print("tapped", m[n][0][:40])
    time.sleep(1)


def demo(what):
    sh("am broadcast -a com.android.systemui.demo -e command " + what)


film = None
a = sys.argv[1:]
while a:
    step = a.pop(0)
    if step == "clean":
        sh("settings put global sysui_demo_allowed 1")
        for what in ("clock -e hhmm 0930", "battery -e level 90 -e plugged false", "notifications -e visible false",
                     "network -e wifi show -e level 4 -e fully true -e mobile hide"):
            demo(what)
    elif step == "ls":
        for t, x, y in nodes():
            print(x, y, t[:110].replace("\n", " / "))
    elif step == "tap":
        tap(a.pop(0))
    elif step == "tapn":
        n = int(a.pop(0))
        tap(a.pop(0), n)
    elif step == "xy":
        sh("input", "tap", a.pop(0), a.pop(0))
        time.sleep(0.6)
    elif step == "drag":
        sh("input", "swipe", *[a.pop(0) for _ in range(5)])
        time.sleep(0.5)
    elif step == "text":
        sh("input", "text", a.pop(0).replace(" ", "%s"))
    elif step == "slow":
        for c in a.pop(0):
            sh("input", "text", c.replace(" ", "%s"))
    elif step == "back":
        sh("input", "keyevent", "4")
        time.sleep(0.8)
    elif step == "wait":
        time.sleep(float(a.pop(0)))
    elif step == "shot":
        with open(f"{OUT}/{a.pop(0)}.png", "wb") as f:
            f.write(subprocess.run(ADB + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
    elif step == "rec":
        name, secs = a.pop(0), a.pop(0)
        film = (name, subprocess.Popen(ADB + ["shell", "screenrecord", "--bit-rate", "24000000", "--time-limit", secs, f"/sdcard/{name}.mp4"]))
        time.sleep(0.8)
    elif step == "stop" and film:
        film[1].wait()
        subprocess.run(ADB + ["pull", f"/sdcard/{film[0]}.mp4", f"{OUT}/{film[0]}.mp4"], stdout=subprocess.DEVNULL)
        sh("rm", f"/sdcard/{film[0]}.mp4")
        film = None
    else:
        sys.exit(f"Unknown step: {step}")
