#!/usr/bin/env python3
"""Static strings.xml parity check (no gradle): python3 strcheck.py <res_dir>  e.g. app/src/main/res"""
import sys, re, os, xml.etree.ElementTree as ET
res = sys.argv[1]
def load(d):
    root = ET.parse(os.path.join(res, d, "strings.xml")).getroot()
    S, P, A = {}, {}, {}
    for e in root:
        n = e.get("name")
        if e.tag == "string": S[n] = (e.text or "") if len(e) == 0 else ET.tostring(e, encoding="unicode")
        elif e.tag == "plurals": P[n] = {i.get("quantity"): i.text or "" for i in e}
        elif e.tag == "string-array": A[n] = [i.text or "" for i in e]
    return S, P, A, root
(es, ep, ea, er), (vs, vp, va, vr) = load("values"), load("values-vi")
bad = []
def ph(s): return sorted(re.findall(r"%(?:\d\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]", s))
def check_text(tag, k, t):
    if re.search(r"(?<!\\)'", t): bad.append(f"{tag} {k}: unescaped apostrophe")
    if re.search(r'(?<!\\)"', t): bad.append(f"{tag} {k}: unescaped double quote")
    for o, c in ("()", "[]", "{}", "\u201c\u201d", "\u2018\u2019"):
        if t.count(o) != t.count(c) and not (o == "\u2018" ): bad.append(f"{tag} {k}: unbalanced {o}{c} ({t.count(o)}/{t.count(c)})")
    if re.search(r"%(?![0-9]\$|%|d|s)", t) and "%%" not in t: pass
    if "&" in t and not re.search(r"&(amp|lt|gt|quot|apos);", t): pass
    if re.search(r"%\d\$", t) and not re.search(r"%\d\$", t): pass
    pl = re.findall(r"%\d\$", t)
    if pl and len(set(re.findall(r"%(\d)\$", t))) != max(int(x) for x in re.findall(r"%(\d)\$", t)): bad.append(f"{tag} {k}: placeholder numbers skip")
    if re.search(r"%\d\$", t) and re.search(r"(?<![\d$])%[ds](?!\w)", re.sub(r"%\d\$[ds]", "", t)): bad.append(f"{tag} {k}: mixes numbered and plain placeholders")
for name, S in (("EN", es), ("VI", vs)):
    for k, t in S.items(): check_text(name, k, t)
for name, P in (("EN", ep), ("VI", vp)):
    for k, d in P.items():
        for q, t in d.items(): check_text(name, f"{k}[{q}]", t)
for kind, a, b in (("string", es, vs), ("plurals", ep, vp), ("string-array", ea, va)):
    for k in sorted(set(a) - set(b)): bad.append(f"MISSING in VI: {kind} {k}")
    for k in sorted(set(b) - set(a)): bad.append(f"EXTRA in VI (not in EN): {kind} {k}")
for k in sorted(set(es) & set(vs)):
    if ph(es[k]) != ph(vs[k]): bad.append(f"placeholder mismatch {k}: EN {ph(es[k])} VI {ph(vs[k])}")
for k in sorted(set(ep) & set(vp)):
    ens = set(ph("".join(ep[k].values()))); vi_ = set(ph("".join(vp[k].values())))
    if ens != vi_: bad.append(f"plural placeholder mismatch {k}: EN {sorted(ens)} VI {sorted(vi_)}")
    if "other" not in vp[k]: bad.append(f"VI plural {k} lacks 'other'")
    if "one" not in ep[k] or "other" not in ep[k]: bad.append(f"EN plural {k} lacks one/other")
for k in sorted(set(ea) & set(va)):
    if len(ea[k]) != len(va[k]): bad.append(f"array length {k}: EN {len(ea[k])} VI {len(va[k])}")
same = [k for k in es if k in vs and es[k] == vs[k] and len(es[k]) > 12 and re.search(r"[a-z]{4}", es[k])]
print(f"EN strings {len(es)}, plurals {len(ep)}, arrays {len(ea)}; VI strings {len(vs)}, plurals {len(vp)}, arrays {len(va)}")
print("problems:", len(bad)); [print(" -", b) for b in bad]
print("VI identical to EN (maybe untranslated, >12 chars):", same)
for pat in ("status_", "home_", "kw_", "t_hideInaptShelves", "topic_counts"):
    ks = [k for k in es if k.startswith(pat)]
    print(f"{pat}*: {len(ks)} keys, VI has {sum(1 for k in ks if k in vs)}")
sys.exit(1 if bad else 0)
