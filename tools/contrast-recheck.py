#!/usr/bin/env python3
"""WCAG 2.x contrast re-check from the real colour tables. Run from the repo root: python3 tools/contrast-recheck.py [--check] [--all]
Reads app/src/main/res/values{,-night}/colors.xml and the R.color names the UI code uses, then tests EVERY text colour against EVERY surface it can sit on
(plain, pressed = ink at 10 %, disabled = 50 % alpha) and every non-text part against its surface. Text needs 4.5, non-text parts 3, decorative parts and
disabled rows are listed with the reason they are exempt. --all also prints every pair of every colour. --check exits 1 on a violation, a colour the UI uses that a
theme lacks, or when the built-in self-test (a deliberately weak palette must be caught) does not trip. Source and colour model only: no screenshot measured."""
import re, sys, glob, os
ROOT = os.getcwd()
def load(d):
    x = open(f"{ROOT}/app/src/main/res/{d}/colors.xml", encoding="utf8").read()
    return {m[0]: int(m[1], 16) for m in re.findall(r'<color name="(\w+)">#([0-9A-Fa-f]{6})</color>', x)}
def lum(c):
    def ch(v):
        s = v / 255
        return s / 12.92 if s <= 0.03928 else ((s + 0.055) / 1.055) ** 2.4
    return 0.2126 * ch(c >> 16 & 255) + 0.7152 * ch(c >> 8 & 255) + 0.0722 * ch(c & 255)
def ratio(a, b):
    x, y = lum(a), lum(b)
    return (max(x, y) + 0.05) / (min(x, y) + 0.05)
def blend(fg, bg, a):
    return sum(round(((fg >> s & 255) * a + (bg >> s & 255) * (1 - a))) << s for s in (16, 8, 0))
# Roles, each backed by a use in ui/*.kt (the usage scan below fails if a colour here is not used there).
TEXT_FG = ["ink", "quiet"]                    # Label (ink or quiet); the keyword-lint lines read as notes in quiet, so there is no warn text role
SURFACES = ["page", "sheet"]                  # page background, Card background
TEXT_ON_FILL = [("page", "ink")]              # BigButton label, switch thumb on the on-track
UI_PARTS = [("ink", "page"), ("ink", "sheet"), ("quiet", "page"), ("quiet", "sheet"),   # focus ring, back arrow, check icon, switch on-track and off outline
            ("quiet", "modifier"), ("page", "ink")]                                      # off thumb on its track, on thumb on its track
DECORATIVE = [("rule", "page", "hairline; the wizard's step bars are gone, the step count is header text"), ("rule", "sheet", "hairline between rows"),
              ("modifier", "sheet", "off-track fill; the knob's colour and position and the toggle's own semantics carry the state"),
              ("key", "modifier", "off thumb on the off track; the knob's position and the toggle's semantics carry the state")]
def evaluate(pal, name):
    bad, rows = [], []
    for fg in TEXT_FG:
        for bg in SURFACES:
            r = ratio(pal[fg], pal[bg]); rows.append((name, f"text {fg} on {bg}", r, 4.5))
            p = blend(pal["ink"], pal[bg], 0.10); r2 = ratio(pal[fg], p); rows.append((name, f"text {fg} on pressed {bg}", r2, 4.5))
    for fg, bg in TEXT_ON_FILL:
        rows.append((name, f"label {fg} on {bg} fill", ratio(pal[fg], pal[bg]), 4.5))
    for fg, bg in UI_PARTS:
        rows.append((name, f"part {fg} on {bg}", ratio(pal[fg], pal[bg]), 3.0))
    for n, w, r, m in rows:
        if r < m: bad.append((n, w, r, m))
    return rows, bad
def used_names():
    out = set()
    for p in glob.glob(f"{ROOT}/app/src/main/java/**/*.kt", recursive=True):
        out |= set(re.findall(r"R\.color\.(\w+)", open(p, encoding="utf8").read()))
    for p in glob.glob(f"{ROOT}/app/src/main/res/**/*.xml", recursive=True) + [f"{ROOT}/app/src/main/AndroidManifest.xml"]:
        out |= set(re.findall(r"@color/(\w+)", open(p, encoding="utf8").read()))
    return out
bad_total = 0
pals = {d: load(d) for d in ("values", "values-night")}
used = used_names()
print("colours the code or XML uses:", ", ".join(sorted(used)))
for d, pal in pals.items():
    missing = sorted(n for n in used if n not in pal)
    if missing: print(f"LOW  {d}: colour used but not defined: {missing}"); bad_total += 1
    unused = sorted(n for n in pal if n not in used)
    print(f"note {d}: defined but never used: {unused}")
    for n in unused:
        k = pal[n]
        astext = ", ".join(f"on {b} {ratio(k, pal[b]):.2f}" for b in ("page", "sheet", "ink"))
        assurf = ", ".join(f"under {f} {ratio(pal[f], k):.2f}" for f in ("ink", "quiet"))
        print(f"note {d}: unused {n} #{k:06x} if reused: as text {astext}; as surface {assurf}")
need = set(TEXT_FG + SURFACES + [x for p in TEXT_ON_FILL for x in p] + [x for p in UI_PARTS for x in p])
print("roles whose colour the code does not use:", sorted(need - used) or "none")
if need - used: bad_total += 1
for d, pal in pals.items():
    rows, bad = evaluate(pal, d)
    print(f"== {d}: {len(rows)} required pairs, {len(bad)} below their minimum")
    for n, w, r, m in rows: print(f"{'ok  ' if r >= m else 'LOW '}{r:6.2f}  min {m:3.1f}  {w}")
    bad_total += len(bad)
    for fg, bg, why in DECORATIVE: print(f"deco {ratio(pal[fg], pal[bg]):6.2f}  below 3 by design  {fg} on {bg}: {why}")
    for fg in TEXT_FG:
        for bg in SURFACES:
            print(f"dis  {ratio(blend(pal[fg], pal[bg], 0.5), pal[bg]):6.2f}  disabled row at 50 %  {fg} on {bg} (inactive, WCAG 1.4.3 exempt, measured only)")
    if "--all" in sys.argv:
        for a in sorted(pal):
            for b in sorted(pal):
                if a < b: print(f"all  {ratio(pal[a], pal[b]):6.2f}  {a} / {b}")
# self-test: a weak quiet colour must be caught, so a green run means something
weak = dict(pals["values"]); weak["quiet"] = 0x9AA0A8
_, wb = evaluate(weak, "selftest")
print(f"selftest: weak quiet #9AA0A8 caught in {len(wb)} pairs (must be > 0)")
if not wb: bad_total += 1
print("RESULT:", "violations" if bad_total else "all required pairs hold")
if "--check" in sys.argv: sys.exit(1 if bad_total else 0)
