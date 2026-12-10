#!/usr/bin/env python3
"""Calibrated line table for every key tools/layout-320dp-audit.py loads (VI and EN), at font 1.3 and 2.0, screens 320 and 360 dp.
Model: tools/vi-calibrated-wrap.py (see its header for what was measured). CALIBRATED POINTS (QA PNG, rig z15, 320 dp, font 2.0): 13 sp (effective scale 1.913) and 15 sp (1.771). EXTRAPOLATED, NOT MEASURED: every other size (clamped to the nearest point), font 1.3 (linear scale), 360 dp (columns = 320 dp columns + 40), the break before a closing quote (seen once).
Columns/sizes come from the audit's class guess by key prefix/length, not from where each key is really used.
Flags: L4 (>=4 lines at 2.0), SHORT (last line is one word of up to 5 characters), QUOTE (a line starts with a closing quote U+201D).
Usage (repo root): python3 tools/vi-calibrated-table.py [--md]"""
import sys,io,contextlib,os,importlib.util
md="--md" in sys.argv
sp=importlib.util.spec_from_file_location("c","tools/vi-calibrated-wrap.py"); c=importlib.util.module_from_spec(sp); sp.loader.exec_module(c)
src=open("tools/layout-320dp-audit.py",encoding="utf-8").read()
src=src.replace("rows.append(dict(k=k","rows.append(dict(sp=sp,w=w,col=col,k=k")
g={"__name__":"audit"}; sa=sys.argv; sys.argv=["x","--scales","1.3,2.0"]
with contextlib.redirect_stdout(io.StringIO()): exec(compile(src,"audit","exec"),g)
sys.argv=sa
T=[]
for r in g["rows"]:
    for scr,dw in ((320,0),(360,40)):
        ls=c.wrapc(r["t"],r["sp"],r["sc"],r["col"]+dw,r["w"])
        fl=[]
        if r["sc"]==2.0 and len(ls)>=4: fl.append("L4")
        if len(ls)>1 and len(ls[-1].split(" "))==1 and len(ls[-1])<=5: fl.append("SHORT")
        if any(l.startswith("\u201d") for l in ls): fl.append("QUOTE")
        T.append((r["k"],r["lang"],scr,r["sc"],r["kind"],round(r["col"]+dw,1),len(ls),fl,ls[-1]))
print(f"rows {len(T)} (keys {len(set(t[0] for t in T))}), flagged {sum(1 for t in T if t[7])}")
for f in ("L4","SHORT","QUOTE"):
    print(f"{f}: {sum(1 for t in T if f in t[7])} rows, keys:",", ".join(sorted({t[0] for t in T if f in t[7]})))
if md:
    print("\n| key | lang | screen | scale | kind | column dp | lines | flags | last line |\n|---|---|---|---|---|---|---|---|---|")
    for t in sorted(T): print(f"| {t[0]} | {t[1]} | {t[2]} | {t[3]} | {t[4]} | {t[5]} | {t[6]} | {','.join(t[7]) or '-'} | {t[8][:30]} |")
