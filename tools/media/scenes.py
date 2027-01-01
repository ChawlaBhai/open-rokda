#!/usr/bin/env python3
"""Makes every picture in docs/media from a folder of recordings: python3 tools/media/scenes.py FOLDER [NAME ...]

The folder holds what phone.py filmed. README.md beside this file says how."""
import os
import re
import sys

from compose import Scene

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
BG, LINE, INK, DIM, GREEN, LAVENDER = "#0A0A0B", "#2C2C30", "#FFFFFF", "#8E8E96", "#4CC764", "#A79BFF"
FILMS = sys.argv[1]
MEDIA = ROOT + "/docs/media/"
LOGO = re.sub(r"<rect[^>]*/>", "", open(ROOT + "/assets/rokda-logo.svg").read(), count=1)      # without its dark tile


def film(n):
    return f"{FILMS}/{n}"


def scene(w, h, bg=BG, line=LINE, **k):
    return Scene(w, h, bg, line, {"Jakarta": ROOT + "/app/src/main/res/font/jakarta.ttf"}, **k)


def phone(s, src, x, y, h, **k):
    s.put(src, x, y, round(h * 1080 / 2340), h, r=round(h * 0.05), **k)


def say(s, words, x, y, size, fill, weight=700):
    s.svg(f'<text x="{x}" y="{y}" font-family="Jakarta" font-weight="{weight}" font-size="{size}" fill="{fill}" letter-spacing="{-size / 50}">{words}</text>')


def hero():
    s = scene(1200, 720)
    say(s, "Type it", 84, 290, 92, INK, 800)
    say(s, "like a text.", 84, 392, 92, GREEN, 800)
    say(s, "chai 40, auto 120 yesterday, rent 15k", 88, 462, 27, DIM, 600)
    phone(s, film("type.mp4"), 740, 40, 880)
    s.loop(MEDIA + "hero.webp", 9, first=3.7)


def split():
    s = scene(1200, 720)
    for i, n in enumerate(("bill", "split", "people")):
        phone(s, film(n + ".png"), 79 + i * 374, 40, 640)
    s.still(MEDIA + "split.webp")


def month():
    s = scene(1200, 720)
    phone(s, film("scrub.mp4"), 90, 40, 640, start=0.9)
    s.put(film("scrub.mp4"), 455, 40, 660, 415, r=30, start=0.9, crop="1000:629:40:385", rim=5)
    s.put(film("where.png"), 455, 475, 660, 205, r=30, crop="1000:310:40:815", rim=5)
    s.loop(MEDIA + "month.webp", 7.4)


def widgets():
    s = scene(1200, 560, bg=LAVENDER)
    s.put(film("widgets.png"), 46, 60, 347, 440, r=64, crop="456:578:59:97", rim=0)
    s.put(film("widgets.png"), 429, 60, 725, 440, r=64, crop="960:583:59:731", rim=0)
    s.still(MEDIA + "widgets.webp")


def social():
    s = scene(1280, 640)
    s.svg(LOGO.replace("<svg ", '<svg x="56" y="76" width="330" height="163" preserveAspectRatio="xMinYMid meet" ', 1))
    say(s, "Type it", 80, 320, 84, INK, 800)
    say(s, "like a text.", 80, 412, 84, GREEN, 800)
    say(s, "A money notebook for Android.", 84, 484, 28, DIM, 600)
    say(s, "Open source. It can't go online.", 84, 524, 28, DIM, 600)
    phone(s, film("type.mp4"), 760, 40, 880, start=4.4)
    s.still(MEDIA + "social.png", corners=False)


if __name__ == "__main__":
    os.makedirs(MEDIA, exist_ok=True)
    for n in sys.argv[2:] or ("hero", "split", "month", "widgets", "social"):
        globals()[n]()
