#!/usr/bin/env python3
"""Compares the calibrated line table of two wrap models for every key tools/layout-320dp-audit.py loads (VI and EN), font 1.3 and 2.0, screens 320 and 360 dp.
OLD = a copy of tools/vi-calibrated-wrap.py before the rule fix (default: `git show d472166f:tools/vi-calibrated-wrap.py`); NEW = tools/vi-calibrated-wrap.py.
A row CHANGES when its line count or its flags (L4: >=4 lines at 2.0; SHORT: last line is one word of up to 5 chars; QUOTE: a line starts with U+201D) differ.
A key CONCLUDES differently when the set of flags over all its rows differs. Keys with a hyphen inside a word, chrome://flags or DNS-over-HTTPS are listed separately.
Usage (repo root): python3 tools/vi-wrap-table-diff.py [--old PATH] [--rows]"""
import sys,io,contextlib,importlib.util,subprocess,re,tempfile,os
A=sys.argv
old=A[A.index("--old")+1] if "--old" in A else None
if not old:
    old=os.path.join(tempfile.gettempdir(),"old-vi-calibrated-wrap.py")
    open(old,"w",encoding="utf-8").write(subprocess.run(["git","show","d472166f:tools/vi-calibrated-wrap.py"],capture_output=True,text=True,check=True).stdout)
def load(p,n):
    sp=importlib.util.spec_from_file_location(n,p); c=importlib.util.module_from_spec(sp); sp.loader.exec_module(c); return c
o=load(old,"o"); n=load("tools/vi-calibrated-wrap.py","n")
src=open("tools/layout-320dp-audit.py",encoding="utf-8").read()
src=src.replace("rows.append(dict(k=k","rows.append(dict(sp=sp,w=w,col=col,k=k")
g={"__name__":"audit"}; sa=sys.argv; sys.argv=["x","--scales","1.3,2.0"]
with contextlib.redirect_stdout(io.StringIO()): exec(compile(src,"audit","exec"),g)
sys.argv=sa
def fl(r,ls):
    f=[]
    if r["sc"]==2.0 and len(ls)>=4: f.append("L4")
    if len(ls)>1 and len(ls[-1].split(" "))==1 and len(ls[-1])<=5: f.append("SHORT")
    if any(l.startswith("\u201d") for l in ls): f.append("QUOTE")
    return f
ch=[];keyold={};keynew={};rows=0
for r in g["rows"]:
    for scr,dw in ((320,0),(360,40)):
        rows+=1
        a=o.wrapc(r["t"],r["sp"],r["sc"],r["col"]+dw,r["w"]); b=n.wrapc(r["t"],r["sp"],r["sc"],r["col"]+dw,r["w"])
        fa,fb=fl(r,a),fl(r,b)
        k=(r["k"],r["lang"]); keyold.setdefault(k,set()).update(fa); keynew.setdefault(k,set()).update(fb)
        if len(a)!=len(b) or fa!=fb or a!=b:
            ch.append((r["k"],r["lang"],scr,r["sc"],len(a),len(b),fa,fb,a==b,r["t"]))
cnt=[c for c in ch if c[4]!=c[5] or c[6]!=c[7]]
print(f"rows {rows}; rows whose text lines differ {len(ch)}; rows whose line count or flags differ {len(cnt)}; keys {len(keyold)}")
kc=sorted(k for k in keyold if keyold[k]!=keynew[k])
print(f"keys whose flag set changes: {len(kc)}")
for k in kc: print(f"  {k[0]} ({k[1]}): old {sorted(keyold[k]) or '-'} -> new {sorted(keynew[k]) or '-'}")
spec=lambda t: bool(re.search(r"\w-\w|chrome://flags|DNS-over-HTTPS",t))
print("\nrows with a line count or flag change:")
for c in cnt: print(f"  {c[0]} {c[1]} {c[2]}dp x{c[3]}: lines {c[4]}->{c[5]}, flags {c[6] or '-'}->{c[7] or '-'}{'  [hyphen/chrome://flags/DoH text]' if spec(c[9]) else ''}")
print("\nkeys with hyphen/chrome://flags/DNS-over-HTTPS text:")
seen={}
for r in g["rows"]:
    if spec(r["t"]): seen.setdefault((r["k"],r["lang"]),0)
for k in sorted(seen): print(f"  {k[0]} ({k[1]}): flags old {sorted(keyold[k]) or '-'} new {sorted(keynew[k]) or '-'}; rows changed (line text) {sum(1 for c in ch if (c[0],c[1])==k)}, line count or flags changed {sum(1 for c in cnt if (c[0],c[1])==k)}")
if "--rows" in A:
    print("\nchanged rows, line text:")
    for c in ch: print(c[:9])
