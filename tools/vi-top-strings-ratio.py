#!/usr/bin/env python3
"""Top 20 strings by VI/EN line ratio at font 1.3 and 2.0 (320 dp), with the hyphen-aware wrap of tools/layout-320dp-audit.py and the column it assigns to each key.
ESTIMATE (Pillow + Inter, +-1 line); the column is a class guess by key prefix/length (see that file), not where each key is really used. Only keys that the audit loads (Home, Setup, Settings, HomeAttention, HomeNotice, HomeStatusLine, CertScreen). Ratio = VI lines / EN lines; ties broken by more VI lines. Run from the repo root: python3 tools/vi-top-strings-ratio.py [--md]"""
import sys,io,contextlib
src=open("tools/layout-320dp-audit.py",encoding="utf-8").read()
src=src.replace("rows.append(dict(k=k,lang=lang,sc=sc,n=n,","rows.append(dict(col=round(col,1),k=k,lang=lang,sc=sc,n=n,")
g={"__name__":"audit"}; old=sys.argv; sys.argv=["x","--scales","1.3,2.0"]
with contextlib.redirect_stdout(io.StringIO()): exec(compile(src,"layout-320dp-audit.py","exec"),g)
sys.argv=old; rows=g["rows"]
by={}
for r in rows: by[(r["k"],r["sc"],r["lang"])]=r
for sc in (1.3,2.0):
    out=[]
    for (k,s,l),r in by.items():
        if s!=sc or l!="vi" or (k,s,"en") not in by: continue
        e=by[(k,s,"en")]; out.append((r["n"]/e["n"],r["n"],k,r,e))
    out.sort(key=lambda x:(-x[0],-x[1],x[2]))
    print(f"\nFont {sc}, 320 dp: top 20 by VI/EN lines (of {len(out)} keys)\n| # | key | kind | column dp | VI lines | EN lines | ratio | VI chars/EN chars |\n|---|---|---|---|---|---|---|---|")
    for i,(q,n,k,r,e) in enumerate(out[:20],1): print(f"| {i} | {k} | {r['kind']} | {r['col']} | {n} | {e['n']} | {q:.2f} | {len(r['t'])}/{len(e['t'])} |")
