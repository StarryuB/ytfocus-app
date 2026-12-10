#!/usr/bin/env python3
"""Strings audit for docs/STRINGS_AUDIT_VS_SPEC.md: key parity EN/VI, format specifiers, left-over placeholders, spacing, same-text pairs. Run from the repo root: python3 tools/strings-audit.py"""
import re,sys,xml.etree.ElementTree as ET
R="app/src/main/res/"
def load(p):
    d={}
    for e in ET.parse(R+p).getroot():
        if e.tag=="string": d[e.get("name")]="".join(e.itertext())
        elif e.tag=="plurals": d[e.get("name")]=" | ".join(i.get("quantity")+":"+"".join(i.itertext()) for i in e)
    return d
en=load("values/strings.xml"); vi=load("values-vi/strings.xml"); bad=0
print(len(en),len(vi),"EN-only",[k for k in en if k not in vi],"VI-only",[k for k in vi if k not in en])
bad+=len([k for k in en if k not in vi])+len([k for k in vi if k not in en])
fm=lambda s:sorted(set(re.findall(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]",s)))
for k in en:
    if k in vi and fm(en[k])!=fm(vi[k]): print("FMT",k); bad+=1
for pre,dd in (("en:",en),("vi:",vi)):
    for k,v in dd.items():
        if re.search(r"todo|lorem|fixme|xxx|tbd|\?\?\?|asdf",v,re.I): print("PLACEHOLDER",pre+k); bad+=1
        if v!=v.strip() or "  " in v or "..." in v: print("SPACE/DOTS",pre+k); bad+=1
print("same text:",[k for k in en if k in vi and en[k]==vi[k] and len(en[k])>3])
print("FAILED" if bad else "ok"); sys.exit(1 if bad else 0)
