#!/usr/bin/env python3
"""VI strings.xml diff between two trees, with the wrap-line effect (calibrated model, 320 dp) for each changed key.
Usage (from the NEW tree root): python3 tools/vi-strings-diff-lines.py OLD_TREE_ROOT
Lines: tools/layout-320dp-audit.py wrap + effective font scale from tools/vi-calibrated-wrap.py, column by that audit's key class (a guess by prefix/length). Keys the audit does not load are listed without lines. ESTIMATE, not compiled."""
import sys,io,contextlib,re,os,html,importlib.util
new=os.getcwd(); old=sys.argv[1]
def load(root):
    x=open(root+"/app/src/main/res/values-vi/strings.xml",encoding="utf8").read(); o={}
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S): o[m.group(1)]=html.unescape(m.group(2)).replace("\\'","'").replace('\\"','"').replace("\\n","\n")
    return o
A,B=load(old),load(new)
ch=sorted(k for k in B if k in A and A[k]!=B[k]); add=sorted(set(B)-set(A)); rem=sorted(set(A)-set(B))
sp=importlib.util.spec_from_file_location("c",new+"/tools/vi-calibrated-wrap.py"); c=importlib.util.module_from_spec(sp); sp.loader.exec_module(c)
def lines_for(root):
    src=open(new+"/tools/layout-320dp-audit.py",encoding="utf-8").read()
    src=src.replace("rows.append(dict(k=k","rows.append(dict(col=col,k=k").replace("f=font(sp*2*sc,w);W=wdp*2","f=font(sp*2*EFF(sp,sc),w);W=wdp*2")
    g={"__name__":"audit","EFF":c.eff}; old_cwd=os.getcwd(); os.chdir(root); sa=sys.argv; sys.argv=["x","--scales","1.3,2.0"]
    try:
        with contextlib.redirect_stdout(io.StringIO()): exec(compile(src,"audit","exec"),g)
    finally: os.chdir(old_cwd); sys.argv=sa
    return {(r["k"],r["sc"]):(r["n"],r["col"],r["kind"]) for r in g["rows"] if r["lang"]=="vi"}
LO,LN=lines_for(old),lines_for(new)
print(f"changed {len(ch)}, added {len(add)}, removed {len(rem)} VI keys\n\n| key | kind | col | lines 1.3 old>new | lines 2.0 old>new | chars old>new |\n|---|---|---|---|---|---|")
for k in ch:
    a13,a20,b13,b20=LO.get((k,1.3)),LO.get((k,2.0)),LN.get((k,1.3)),LN.get((k,2.0))
    f=lambda a,b:(f"{a[0]}>{b[0]}"+(" CHANGED" if a[0]!=b[0] else "")) if a and b else "n/a"
    print(f"| {k} | {(b13 or a13 or ('','','-'))[2]} | {(b13 or a13 or ('','-'))[1]} | {f(a13,b13)} | {f(a20,b20)} | {len(A[k])}>{len(B[k])} |")
print("\nadded:",", ".join(add) or "-"); print("removed:",", ".join(rem) or "-")
