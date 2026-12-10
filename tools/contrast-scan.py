#!/usr/bin/env python3
"""WCAG 2.x contrast of every colour pair the app draws. Reads app/src/main/res/values{,-night}/colors.xml (run from the repo root).
Text pairs need 4.5:1 (3:1 for large text, 18 sp or 14 sp bold); non-text parts (switch, progress, focus ring) need 3:1.
Usage: python3 tools/contrast-scan.py [--check]   (--check exits 1 when a required pair is below its minimum)"""
import re,sys
def load(d):
    x=open(f"app/src/main/res/{d}/colors.xml").read()
    return {m[0]:int(m[1],16) for m in re.findall(r'<color name="(\w+)">#([0-9A-Fa-f]{6})</color>',x)}
def lum(c):
    def ch(v):
        s=v/255; return s/12.92 if s<=0.03928 else ((s+0.055)/1.055)**2.4
    return 0.2126*ch(c>>16&255)+0.7152*ch(c>>8&255)+0.0722*ch(c&255)
def ratio(a,b):
    x,y=lum(a),lum(b); return (max(x,y)+0.05)/(min(x,y)+0.05)
# (what, foreground, background, minimum, where)
PAIRS=[
 ("text ink on page","ink","page",4.5,"titles, values, body"),
 ("text ink on sheet","ink","sheet",4.5,"card rows"),
 ("note quiet on page","quiet","page",4.5,"Label muted on the page"),
 ("note quiet on sheet","quiet","sheet",4.5,"notes in cards"),
 ("text warn on page","warn","page",4.5,"TopicsUi 249, 257 (13 sp)"),
 ("text warn on sheet","warn","sheet",4.5,"TopicsUi 249, 257 if drawn in a card"),
 ("button text page on ink","page","ink",4.5,"BigButton label"),
 ("switch on-track ink on sheet","ink","sheet",3.0,"Toggle track, non-text"),
 ("switch off-track outline quiet on sheet","quiet","sheet",3.0,"Toggle outline, non-text"),
 ("switch off-track fill modifier on sheet","modifier","sheet",1.0,"decorative fill (the outline carries the state)"),
 ("progress ink on page","ink","page",3.0,"wizard bars, non-text"),
 ("progress rule on page","rule","page",1.0,"unfilled bars, decorative"),
 ("hairline rule on sheet","rule","sheet",1.0,"decorative separator"),
 ("focus ring ink on page","ink","page",3.0,"keyboard focus"),
 ("focus ring ink on sheet","ink","sheet",3.0,"keyboard focus"),
]
def blend(fg,bg,a):
    """fg drawn at opacity a over bg, as 0xRRGGBB"""
    return sum(round(((fg>>sh&255)*a+(bg>>sh&255)*(1-a)))<<sh for sh in (16,8,0))
# State pairs. pressed: FocusRingIndication draws the ink colour at 10 % over the item. disabled: the Toggle row is drawn at 50 % (HexAtoms.kt 94), over its card (sheet) or the page.
# (what, foreground, background, opacity of fg, opacity of the ink press overlay on the bg, minimum, where)
STATES=[
 ("pressed: ink text on pressed sheet","ink","sheet",1.0,0.10,4.5,"card row while pressed"),
 ("pressed: ink text on pressed page","ink","page",1.0,0.10,4.5,"row on the page while pressed"),
 ("pressed: quiet note on pressed sheet","quiet","sheet",1.0,0.10,4.5,"note in a pressed card row"),
 ("pressed: quiet note on pressed page","quiet","page",1.0,0.10,4.5,"note on a pressed row"),
 ("pressed: page label on pressed button","page","ink",1.0,0.10,4.5,"BigButton (overlay is ink on ink, no change)"),
 ("focused: ring ink on pressed sheet","ink","sheet",1.0,0.10,3.0,"ring while the press overlay shows"),
 ("disabled: ink title at 50 % on sheet","ink","sheet",0.5,0.0,1.0,"exempt (WCAG 1.4.3 inactive component), measured only"),
 ("disabled: quiet note at 50 % on sheet","quiet","sheet",0.5,0.0,1.0,"exempt, measured only"),
 ("disabled: ink title at 50 % on page","ink","page",0.5,0.0,1.0,"exempt, measured only"),
 ("disabled: quiet note at 50 % on page","quiet","page",0.5,0.0,1.0,"exempt, measured only"),
]
bad=0
for d in ("values","values-night"):
    c=load(d); print(f"== {d} states")
    for what,fg,bg,fa,po,mn,where in STATES:
        base=blend(c["ink"],c[bg],po) if po else c[bg]
        top=blend(c[fg],base,fa) if fa<1 else c[fg]
        r=ratio(top,base); ok=r>=mn
        if not ok: bad+=1
        print(f"{'ok  ' if ok else 'LOW '}{r:6.2f}  min {mn:3.1f}  {what:42s} {where}")
for d in ("values","values-night"):
    c=load(d); print(f"== {d}")
    for what,fg,bg,mn,where in PAIRS:
        r=ratio(c[fg],c[bg]); ok=r>=mn
        if not ok: bad+=1
        print(f"{'ok  ' if ok else 'LOW '}{r:6.2f}  min {mn:3.1f}  {what:42s} {where}")
if "--check" in sys.argv: sys.exit(1 if bad else 0)
