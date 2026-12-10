#!/usr/bin/env python3
"""Measured text contrast from a screenshot: background = the most common colour in a box, text = the pixel in the box farthest from it in luminance
(anti-aliased thin text may never reach its full colour, so this is a lower bound on the drawn colour's distance; use a box that holds a whole word).
Prints both colours as #rrggbb and the WCAG 2.x ratio. Run: python3 tools/pixel-contrast.py shot.png X0 Y0 X1 Y1 [more boxes as X0 Y0 X1 Y1 ...]  |  --selftest
For the Filtering hint and the empty-search note (docs/CONTRAST_ALL_SURFACES.md): a Rig screenshot of the page in light, dark and force-dark, and one box per line of text."""
import sys
from collections import Counter
from PIL import Image
def lin(c):
    r=[]
    for v in c[:3]:
        s=v/255; r.append(s/12.92 if s<=0.03928 else ((s+0.055)/1.055)**2.4)
    return .2126*r[0]+.7152*r[1]+.0722*r[2]
def ratio(a,b):
    x,y=lin(a),lin(b); return (max(x,y)+.05)/(min(x,y)+.05)
def measure(img,box):
    px=list(img.convert("RGB").crop(box).getdata())
    bg=Counter(px).most_common(1)[0][0]
    fg=max(px,key=lambda p:abs(lin(p)-lin(bg)))
    return bg,fg,ratio(bg,fg)
hx=lambda c:"#%02x%02x%02x"%c
if __name__=="__main__":
    if sys.argv[1]=="--selftest":
        im=Image.new("RGB",(60,20),(15,15,15))
        for x in range(10,50):
            for y in range(8,12): im.putpixel((x,y),(0x77,0x77,0x77))
        bg,fg,r=measure(im,(0,0,60,20)); assert hx(bg)=="#0f0f0f" and hx(fg)=="#777777" and abs(r-4.28)<0.01,(bg,fg,r); print("selftest ok",hx(bg),hx(fg),"%.2f"%r); sys.exit(0)
    img=Image.open(sys.argv[1]); a=list(map(int,sys.argv[2:]))
    for i in range(0,len(a),4):
        bg,fg,r=measure(img,tuple(a[i:i+4])); print("box",a[i:i+4],"background",hx(bg),"text",hx(fg),"ratio %.2f"%r)
