#!/usr/bin/env python3
"""Fixed-seed fuzz cases for cardBlocked (injection.js) vs Blocker.blocks (JsonFilter.kt). Writes the cases WITHOUT answers;
node tools/blocker-fuzz-test.js --write fills 'blocked' from the real injection.js; ShowChannel/BlockerFuzzTest.kt checks Kotlin against it. No JVM needed to generate.

Usage: python3 tools/gen-blocker-fuzz.py [--out PATH]   (default tests/fixtures/blocker-fuzz.json)
One command that reproduces the whole committed file, answers included: tools/gen-blocker-fuzz.sh."""
import json, random, unicodedata, sys
R = random.Random(20261207)
ASCII = ["a","b","c","ted","TED","Game","game","video","x","Q&A","AT&T","my_channel","a.b","c++","50","1","Vevo","nba","python"]
VI = ["\u0111en","\u0110en","V\u00e2u","s\u01a1n","T\u00f9ng","\u0111\u00e3","\u0111\u00e0","\u0111a","vi\u1ec7t","Vi\u1ec7t","nam","\u1ea3nh","\u00f4ng","\u01b0"]
VI += [unicodedata.normalize("NFD", t) for t in VI[:8]]
FW = ["\uff34\uff25\uff24","\uff47\uff41\uff4d\uff45","\uff01","\uff11\uff12","\u3000"]
SS = ["\u00df","stra\u00dfe","STRA\u1e9eE","gro\u00df","\u00dfx"]
EMO = ["\U0001F3AE","\u2764\ufe0f","\U0001F468\u200d\U0001F469","\u2605","\u266a","\U0001F1FB\U0001F1F3","\u2122","\u2026"]
CTL = ["\u0000","\u0007","\u200b","\u200d","\ufeff","\u0301","\u00ad","\t","\n","\u2028"]
RTL = ["\u0645\u0631\u062d\u0628\u0627","\u05e9\u05dc\u05d5\u05dd","\u202eabc","\u202b","\u200f"]
SEP = [" "," ","  ","-","_","|",". ",", ","'","\u2019","\"","\u201c"]
POOLS = [ASCII]*4 + [VI]*3 + [FW, SS, EMO, CTL, RTL]
def tok(): return R.choice(R.choice(POOLS))
def text(n=None):
    n = n or R.randint(1, 5)
    out = tok()
    for _ in range(n - 1): out += R.choice(SEP) + tok()
    return out
def kw(src):
    """keyword: often a slice of an existing text so hits happen, with random mode prefixes and exclusions"""
    base = R.choice(src) if src and R.random() < .6 else text(R.randint(1, 2))
    if base and R.random() < .5:
        i = R.randrange(len(base)); j = R.randint(i + 1, min(len(base), i + 8)); base = base[i:j]
    if R.random() < .5 and R.random() < .5: base = R.choice(["=","^","= ","^ "]) + base
    if R.random() < .25: base += R.choice([" !", " !=", " ！"]) + (tok() if R.random() < .6 else (R.choice(src) if src else "x"))
    if R.random() < .03: base = ""
    return base
def lst(k, src): return [kw(src) for _ in range(R.choice([0, 0, 1, 1, 2, 3]) if k else 0)]
cases = []
for i in range(3000):
    title = text() if R.random() > .05 else ""
    ch = text(R.randint(1, 3)) if R.random() > .08 else ""
    src = [title, ch]
    cases.append(dict(hk=lst(1, src), hc=lst(R.random() < .5, src), sk=lst(R.random() < .4, src), sc=lst(R.random() < .5, src),
                      title=title, channel=ch, exempt=R.random() < .1))
out = "tests/fixtures/blocker-fuzz.json"
if "--out" in sys.argv:
    out = sys.argv[sys.argv.index("--out") + 1]
json.dump({"seed": 20261207, "cases": cases}, open(out, "w"), ensure_ascii=True, separators=(",", ":"))
print(len(cases))
