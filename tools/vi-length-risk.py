#!/usr/bin/env python3
"""Top-N VI strings by risk of not fitting at font scale 2.0, same rules as tools/vi-largefont-measure.py (import it for the wrap model).
Risk numbers per (string, rule): lines used / cap, fill = summed pixel length of the wrapped text / (cap x column width), and the smallest glyph widening (percent) that adds a line over the cap (margin). Usage (repo root): python3 tools/vi-length-risk.py [N]"""
import sys,re,importlib.util,io,contextlib
spec=importlib.util.spec_from_file_location("m","tools/vi-largefont-measure.py"); m=importlib.util.module_from_spec(spec); sys.argv=["x"]
with contextlib.redirect_stdout(io.StringIO()): spec.loader.exec_module(m)
N=int(sys.argv[1]) if len(sys.argv)>1 else 10
sp={"toggle":(15,500),"setup_body":(13,400),"home_note":(13,400),"attn":(13,400),"status":(14,400),"row_title":(15,500)}
def margin(t,s,scale,w,wt,cap):
    for pct in range(0,41):
        if m.lines(t,s,scale,w/(1+pct/100),wt)>cap: return pct
    return 40
def fill(t,s,scale,w,wt):
    f=m.font(s*2*scale,wt); return sum(f.getlength(p) for p in t.split("\n"))/(2*w)
out=[]
for r in m.rows:
    name,key,lang,tag,scale,wdp,n,cap=r["rule"],r["key"],r["lang"],r["scr"],r["scale"],r["w"],r["n"],r["cap"]
    if lang!="vi" or scale!=2.0: continue
    s,wt=r["sp"],r["wt"]; t=m.S["vi"][key]; e=m.S["en"].get(key,"")
    en_rule=[x for x in m.rows if x["rule"]==name and x["key"]==key and x["lang"]=="en" and x["scr"]==tag and x["scale"]==scale and x["w"]==wdp]
    en_n=en_rule[0]["n"] if en_rule else None
    out.append((margin(t,s,scale,wdp,wt,cap),-fill(t,s,scale,wdp,wt)/cap,name,key,tag or "-",wdp,n,cap,en_n,len(t),len(e),fill(t,s,scale,wdp,wt)/cap))
out.sort()
print("| # | rule | key | col dp | VI lines/cap | EN lines | chars VI/EN | fill | margin (% wider glyphs before +1 line) |"); print("|---|---|---|---|---|---|---|---|---|")
for i,(mg,_,name,key,tag,w,n,cap,en_n,lv,le,fl) in enumerate(out[:N],1):
    print(f"| {i} | {name} {tag} | {key} | {w} | {n}/{cap} | {en_n} | {lv}/{le} | {fl:.2f} | {mg} |")
print("rows(vi,2.0):",len(out))
