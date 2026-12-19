#!/usr/bin/env python3
"""Rebuild the three published screenshots from a folder of real captures.

Usage: python3 tools/store-shots.py <capture-dir> --apk-sha <sha256 of the APK that was installed> [--out docs/screenshots] [--crop-top N] [--crop-bottom N] [--dry-run]

--crop-top / --crop-bottom remove the device's status bar and navigation bar, in pixels of the capture (a 720x1280 rig
capture at density 2: 72 and 96). Store pictures carry the app, not the phone's clock.

The capture folder holds one PNG per screen, language and palette, named <screen>-<lang>-<mode>.png, where
screen is one of home, blocks, keywords, topics, setup, language; lang is en or vi; mode is light or dark.
The naming tolerates an extra font-scale part (<screen>-<lang>-fs1.0-<mode>.png) so the Robolectric harness
output can be passed straight in.

Writes, overwriting in place so every existing link keeps working:
  hero.png              1800x1172, three phones: Home, Hide page elements, Topics (light, English)
  dark-home-en.jpg      300x493, Home in dark mode
  dark-topics-en.jpg    300x493, Topics in dark mode
and prints a manifest (file, what it replaces, APK sha) that goes into the PR body.
"""
import argparse, os, re, sys
from PIL import Image, ImageDraw

SCREENS = ("home", "blocks", "keywords", "topics", "setup", "language")
HERO = (("home", "Filter on"), ("blocks", "Hide page elements"), ("topics", "Topics"))
CANVAS = (1800, 1172)
MARGIN = 40
GAP = 30
CORNER = 36
BG = (246, 247, 248)
CAPTION = (120, 126, 134)
SMALL = (300, 493)


def find(folder, screen, lang, mode, crop=(0, 0)):
    pat = re.compile(rf"^{screen}-{lang}-(?:fs[\d.]+-)?{mode}\.png$")
    hits = [f for f in os.listdir(folder) if pat.match(f)]
    if not hits:
        raise SystemExit(f"missing capture: {screen}-{lang}-{mode}.png in {folder}")
    if len(hits) > 1:
        raise SystemExit(f"ambiguous capture for {screen}-{lang}-{mode}: {hits}")
    im = Image.open(os.path.join(folder, hits[0])).convert("RGB")
    top, bottom = crop
    if top or bottom:
        im = im.crop((0, top, im.width, im.height - bottom))
    return im


def phone(im, width):
    im = im.resize((width, int(im.height * width / im.width)), Image.LANCZOS)
    mask = Image.new("L", im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, im.width - 1, im.height - 1], radius=CORNER, fill=255)
    out = Image.new("RGB", im.size, (255, 255, 255))
    out.paste(im, (0, 0), mask)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("folder")
    ap.add_argument("--apk-sha", required=True)
    ap.add_argument("--out", default="docs/screenshots")
    ap.add_argument("--crop-top", type=int, default=0)
    ap.add_argument("--crop-bottom", type=int, default=0)
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()

    crop = (a.crop_top, a.crop_bottom)
    for screen, lang, mode in [("home", "en", "light"), ("blocks", "en", "light"), ("topics", "en", "light"),
                               ("home", "en", "dark"), ("topics", "en", "dark")]:
        im = find(a.folder, screen, lang, mode, crop)
        if im.height < 1000:
            print(f"warning: {screen}-{lang}-{mode} is only {im.width}x{im.height}; store images want a full-resolution capture")

    canvas = Image.new("RGB", CANVAS, BG)
    d = ImageDraw.Draw(canvas)
    # the three phones share the canvas width, so a capture with a different aspect still fits */
    width = (CANVAS[0] - 2 * MARGIN - (len(HERO) - 1) * GAP) // len(HERO)
    first = phone(find(a.folder, HERO[0][0], "en", "light", crop), width)
    top = max(40, (CANVAS[1] - (first.height + 40)) // 2)
    x = MARGIN
    for screen, caption in HERO:
        im = phone(find(a.folder, screen, "en", "light", crop), width)
        canvas.paste(im, (x, top))
        tw = d.textlength(caption)
        d.text((x + (im.width - tw) / 2, top + im.height + 18), caption, fill=CAPTION)
        x += im.width + GAP

    hero = os.path.join(a.out, "hero.png")
    home = os.path.join(a.out, "dark-home-en.jpg")
    topics = os.path.join(a.out, "dark-topics-en.jpg")
    if a.dry_run:
        for p in (hero, home, topics):
            print(f"would write {p}")
        return

    canvas.save(hero)
    find(a.folder, "home", "en", "dark", crop).resize(SMALL, Image.LANCZOS).save(home, quality=82)
    find(a.folder, "topics", "en", "dark", crop).resize(SMALL, Image.LANCZOS).save(topics, quality=82)
    print(f"wrote {hero} {canvas.size[0]}x{canvas.size[1]}")
    print(f"wrote {home} {SMALL[0]}x{SMALL[1]}")
    print(f"wrote {topics} {SMALL[0]}x{SMALL[1]}")
    print(f"captured from APK sha256 {a.apk_sha}")


if __name__ == "__main__":
    main()
