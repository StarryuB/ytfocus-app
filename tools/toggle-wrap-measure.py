#!/usr/bin/env python3
"""Lines each Toggle title needs at a given font scale and title-column width, measured with the app's own Inter variable font.

Usage: python3 tools/toggle-wrap-measure.py [--res app/src/main/res] [--font app/src/main/res/font/inter_variable.ttf]
Needs Pillow (with raqm). Model: Label 15sp Medium (wght 500, opsz 14), density 2 (xhdpi), greedy wrap on spaces,
a word longer than the column breaks by character. Title column = screen - 2*16 page padding - 2*16 row padding - 38 switch - 10 gap.
This approximates Compose's TextMeasurer; it is not a substitute for LinesAtLargeFontTest.
"""
import argparse, re, sys
from PIL import ImageFont

ap = argparse.ArgumentParser()
ap.add_argument("--res", default="app/src/main/res")
ap.add_argument("--font", default="app/src/main/res/font/inter_variable.ttf")
ap.add_argument("--max-lines", type=int, default=4)
a = ap.parse_args()

def load(v):
    x = open(f"{a.res}/{v}/strings.xml", encoding="utf-8").read()
    out = {}
    for m in re.finditer(r'<string name="(t_[^"]+)"[^>]*>(.*?)</string>', x, re.S):
        if m.group(1).endswith("Note"):  # notes are 13sp Normal under the title, not toggle titles
            continue
        out[m.group(1)] = m.group(2).replace("\\'", "'").replace('\\"', '"')
    return out

S = {"en": load("values"), "vi": load("values-vi")}
if sum(len(v) for v in S.values()) < 40:
    sys.exit("scan broken: too few t_* titles")

def font(px):
    f = ImageFont.truetype(a.font, px); f.set_variation_by_axes([14, 500]); return f

def lines(t, scale, col_dp):
    f = font(15 * 2 * scale); w = col_dp * 2; n = 1; cur = ""
    for word in t.split(" "):
        cand = (cur + " " + word) if cur else word
        if f.getlength(cand) <= w: cur = cand; continue
        if cur: n += 1
        cur = word
        while f.getlength(cur) > w:
            k = len(cur)
            while k > 1 and f.getlength(cur[:k]) > w: k -= 1
            cur = cur[k:]; n += 1
    return n

bad = 0
for screen in (360, 320):
    col = screen - 64 - 38 - 10
    for scale in (1.3, 2.0):
        for lang, d in S.items():
            res = sorted(((lines(t, scale, col), k) for k, t in d.items()), reverse=True)
            over = [(k, n) for n, k in res if n > a.max_lines]
            print(f"{screen}dp screen, title column {col}dp, font x{scale}, {lang}: max {res[0][0]} lines ({res[0][1]}); over {a.max_lines}: {over or 'none'}")
            if screen == 360 and over: bad += 1
sys.exit(1 if bad else 0)
