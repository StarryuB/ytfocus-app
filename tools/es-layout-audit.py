#!/usr/bin/env python3
"""Spanish line counts at the real size and column width of each screen, on 320 dp and 360 dp, at font scale 1.0/1.3/2.0.
Reuses the wrap model of tools/vi-largefont-measure.py (Pillow + raqm + the app's Inter, greedy wrap, sizes read from the code):
the geometry comes from the English rows that model already computes, the text is values-es, and a string is flagged when it
needs more lines than the policy cap for its rule. The one-line failure messages in a live region are measured on their own
(LIVE below): they have no rule in the model, nothing there is cut, and the invariant they carry is Spanish lines <= English
lines in the column they really sit in.

Usage (repo root): python3 tools/es-layout-audit.py [N]   (N = how many near-cap rows to list, default 12)
Exit 1 when any Spanish string is over its cap. Needs Pillow with raqm.
"""
import sys, io, contextlib, importlib.util

try:
    from PIL import ImageFont, features
    if not features.check("raqm"):
        raise ImportError("raqm")
except Exception as e:
    print(f"SKIP es-layout-audit: Pillow with raqm is not available ({e})")
    sys.exit(0)

spec = importlib.util.spec_from_file_location("m", "tools/vi-largefont-measure.py")
m = importlib.util.module_from_spec(spec)
sys.argv = ["x"]
with contextlib.redirect_stdout(io.StringIO()):
    spec.loader.exec_module(m)

N = int(sys.argv[1]) if len(sys.argv) > 1 else 12
ES = m.load("values-es")
ESB = m.load("values-es", m.BIG)

over, near = [], []
for r in m.rows:
    if r["lang"] != "en":
        continue
    key, sp, scale, w, wt, cap = r["key"], r["sp"], r["scale"], r["w"], r["wt"], r["cap"]
    if key not in ES:
        continue
    t = ES[key]
    n = m.lines(t, sp, scale, w, wt)
    en_n = r["n"]
    row = (key, r["rule"], r["scr"], scale, w, n, cap, en_n, len(t), len(m.S["en"].get(key, "")))
    if cap < 999 and n > cap:
        over.append(row)
    elif cap < 999 and n >= cap:
        near.append(row)

# The seven one-line failure messages that appear in a polite live region: Home's status area (the filter on/off write and the
# toggle write), the topic editor, the Add-topic notes, the channel list. Nothing there is cut (lines = Int.MAX_VALUE), so the
# invariant is not a cap but Spanish lines <= English lines: an extra line lands exactly when the user is already stuck.
# No rule in the model covers them, and their column is not the model's guess: it is read from the code below.
LIVE = {
    "filter_state_save_failed": 0,   # HomeScreen.kt: Label straight in the page column, no padding
    "keywords_save_failed": 16,      # HomeScreen.kt: Modifier.padding(horizontal = 16.dp)
    "toggle_save_failed": 16,        # HomeScreen.kt: Modifier.padding(horizontal = 16.dp)
    "topic_save_failed": 16,         # TopicsUi.kt: Modifier.padding(horizontal = 16.dp)
    "topics_add_failed": 16,         # TopicsUi.kt: Card { Box(Modifier.padding(horizontal = 16.dp)) }
    "topics_full": 16,               # TopicsUi.kt: Card { Box(Modifier.padding(horizontal = 16.dp)) }
    "whitelist_save_failed": 16,     # HomeScreen.kt: Modifier.padding(horizontal = 16.dp)
}
for k, pad in LIVE.items():
    if k not in m.S["en"] or k not in ES:
        continue
    for scr in (360, 320):
        w = scr - 2 * m.M - 2 * pad
        for scale in (1.0, 1.3, 2.0):
            en_n = m.lines(m.S["en"][k], m.tok["NoteSp"], scale, w)
            es_n = m.lines(ES[k], m.tok["NoteSp"], scale, w)
            if es_n > en_n:   # cap = the English line count: the row is the failure, and it prints as ES/EN
                over.append((k, "live_region", scr, scale, w, es_n, en_n, en_n, len(ES[k]), len(m.S["en"][k])))

def show(x):
    key, rule, scr, scale, w, n, cap, en_n, le, ln = x
    return f"| {key} | {rule} | {scr}dp | x{scale} | {w}dp | {n}/{cap} | {en_n} | {le}/{ln} |"

print("| string | rule | screen | scale | column | ES lines/cap | EN lines | chars ES/EN |")
print("|---|---|---|---|---|---|---|---|")
for x in sorted(over, key=lambda x: (x[0], x[2], x[3])):
    print("OVER " + show(x))
for x in sorted(near, key=lambda x: (x[0], x[2], x[3]))[:N]:
    print("near " + show(x))
print(f"\nover cap: {len(over)} rows on {len({x[0] for x in over})} strings; at cap: {len(near)} rows")
sys.exit(1 if over else 0)
