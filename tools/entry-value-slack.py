#!/usr/bin/env python3
"""How close each Entry value (the only Labels cut with an ellipsis: lines = 2, widthIn max 140 dp) is to a third line, at font scale 2.0.
Measured with Pillow + the app's Inter variable font (greedy wrap on spaces, wght 400, opsz 14), like tools/vi-largefont-measure.py: an approximation of
Compose's TextMeasurer, not a replacement for it. Needs Pillow with raqm. Sizes come from the code (HexTokens.ValueSp, HexAtoms.kt widthIn max); the
strings come from values and values-vi. Home appends "  ›" to every value; the numbers are the largest the code allows (topics 100, keywords 2000, blocks = toggle count).
Slack: the line count when the text is 0%, 3%, 6% and 10% wider than the model. A row that reaches 3 lines at a small margin would end in "…".
Usage (repo root): python3 tools/entry-value-slack.py [--res app/src/main/res] [--font app/src/main/res/font/inter_variable.ttf] [--ui app/src/main/java/com/ytfocus/app/ui]"""
import re,argparse,html
from PIL import ImageFont
ap=argparse.ArgumentParser(); ap.add_argument("--res",default="app/src/main/res"); ap.add_argument("--font",default="app/src/main/res/font/inter_variable.ttf")
ap.add_argument("--ui",default="app/src/main/java/com/ytfocus/app/ui"); A=ap.parse_args()
rd=lambda f: open(f"{A.ui}/{f}",encoding="utf-8").read()
VAL=int(re.search(r"const val ValueSp = (\d+)",rd("HexTokens.kt")).group(1))
atoms=rd("HexAtoms.kt"); VMAX=int(re.search(r"widthIn\(max = (\d+)\.dp\)",atoms).group(1))
CAP=int(re.search(r"Label\(shown, muted = true, lines = (\d+)",atoms).group(1))
def load(v):
    x=open(f"{A.res}/{v}/strings.xml",encoding="utf-8").read(); o={}
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S): o[m.group(1)]=html.unescape(m.group(2))
    for m in re.finditer(r'<plurals name="([^"]+)">(.*?)</plurals>',x,re.S):
        for i in re.finditer(r'<item quantity="(\w+)">(.*?)</item>',m.group(2),re.S): o[f"{m.group(1)}#{i.group(1)}"]=html.unescape(i.group(2))
    return o
S={"en":load("values"),"vi":load("values-vi")}
f=ImageFont.truetype(A.font,VAL*2.0*2); f.set_variation_by_axes([14,400])   # 15 sp x 2.0 font scale, 2 px per dp
def lines(t,wider):
    W=VMAX*2; n=1; cur=""
    for word in t.split(" "):
        cand=(cur+" "+word) if cur else word
        if f.getlength(cand)*wider<=W: cur=cand; continue
        if cur: n+=1
        cur=word
        while f.getlength(cur)*wider>W:
            k=len(cur)
            while k>1 and f.getlength(cur[:k])*wider>W: k-=1
            cur=cur[k:]; n+=1
    return n
def fmt(t,n): return re.sub(r"%\d\$d|%d",str(n),t)
CH="  \u203a"
cases=[("language","langName",lambda L:S[L]["language_vi"]+CH),("language","langName",lambda L:S[L]["language_en"]+CH),
 ("topics_only","topics_only, 100",lambda L:fmt(S[L]["topics_only"],100)+CH),("status_n_more","status_n_more, 99",lambda L:fmt(S[L]["status_n_more#other"],99)+CH),
 ("always_on","on",lambda L:S[L]["always_on_on"]+CH),("always_on","off",lambda L:S[L]["always_on_off"]+CH),
 ("keywords_title","keyword count 2000",lambda L:"2000"+CH),("topics_title","topic count 100",lambda L:"100"+CH),("section_blocks","toggle count 29",lambda L:"29"+CH),
 ("topic_undo","Undo",lambda L:S[L]["topic_undo"])]
print(f"font {VAL} sp x 2.0, column {VMAX} dp, cap {CAP} lines; lines at text 0% / 3% / 6% / 10% wider than the model")
print("row | text | EN | VI")
for name,what,fn in cases:
    out=[]
    for L in ("en","vi"):
        t=fn(L); out.append(f"{t!r}: "+" / ".join(str(lines(t,w)) for w in (1.0,1.03,1.06,1.10)))
    print(f"{name} ({what}) | "+" | ".join(out))
