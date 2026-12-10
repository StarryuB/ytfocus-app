#!/usr/bin/env python3
"""MODEL of the vertical layout of the Setup wizard (steps 1-5) and of the top of Home at 320 dp wide, font scale 1.0 / 1.3 / 2.0, EN and VI.
Not a render: line counts come from the Pillow model of tools/vi-largefont-measure.py (Inter, greedy wrap), heights from the Compose code read as text:
  PageScaffold: top padding 8, blocks 12 apart, header row min 48 (title 22 sp semibold, lineHeight 27 sp, no back button on Setup), margin 16.
  Setup: progress bar 4, body Label (15 sp, lineHeight 20 sp) then the main BigButton, then the Skip Action (min 48).
  BigButton: min 52, padding 8 + 8, text 16 sp lineHeight 21 sp, inside 16 dp padding.
  Home: status row (min 26, 14 sp, lineHeight 19 sp, 20 dp icon) then the main BigButton.
Line heights scale with the font scale (sp). Pages scroll (verticalScroll), so nothing is unreachable; the question is whether the main button
is in the first screen. Viewport (assumption): 568 dp tall minus 24 dp status bar and 48 dp navigation bar = 496 dp usable.
Usage (repo root, needs Pillow with raqm): python3 tools/vi-layout-model.py [--res ...] [--font ...] [--viewport 496]"""
import re,sys,argparse,html
from PIL import ImageFont
ap=argparse.ArgumentParser(); ap.add_argument("--res",default="app/src/main/res"); ap.add_argument("--font",default="app/src/main/res/font/inter_variable.ttf"); ap.add_argument("--viewport",type=float,default=496); A=ap.parse_args()
def load(v):
    x=open(f"{A.res}/{v}/strings.xml",encoding="utf-8").read(); o={}
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S):
        t=html.unescape(m.group(2)).replace("\\'","'").replace('\\"','"').replace("\\n","\n"); t=re.sub(r"%\d\$d","99",t); o[m.group(1)]=re.sub(r"%\d\$s","Xx",t)
    return o
S={"en":load("values"),"vi":load("values-vi")}
cache={}
def font(px,w):
    k=(round(px,2),w)
    if k not in cache:
        f=ImageFont.truetype(A.font,px); f.set_variation_by_axes([14,w]); cache[k]=f
    return cache[k]
def lines(t,sp,scale,wdp,w=400):
    f=font(sp*2*scale,w); W=wdp*2; n=0
    for para in t.split("\n"):
        n+=1; cur=""
        for word in para.split(" "):
            cand=(cur+" "+word) if cur else word
            if f.getlength(cand)<=W: cur=cand; continue
            if cur: n+=1
            cur=word
            while f.getlength(cur)>W:
                k=len(cur)
                while k>1 and f.getlength(cur[:k])>W: k-=1
                cur=cur[k:]; n+=1
    return n
SCR=320; PAGE=SCR-32; BTN=PAGE-32
def button(t,sc): return max(52,16+lines(t,16,sc,BTN,500)*21*sc)
rows=[]
for lang in ("en","vi"):
    d=S[lang]
    for sc in (1.0,1.3,2.0):
        for step in range(1,6):
            title=d[f"setup_t{step}"]; body=d[f"setup_b{step}"]
            btn={1:"setup_allow",2:"setup_open_settings",3:"setup_start",4:"setup_allow_unrestricted",5:"setup_finish"}[step]
            tl=lines(title,22,sc,PAGE,600); bl=lines(body,15,sc,PAGE)
            header=max(48,tl*27*sc); y=8+header+12+4+12+bl*20*sc+12
            bh=button(d[btn],sc); bottom=y+bh
            rows.append((lang,sc,f"setup {step}",tl,bl,round(y),round(bottom),bottom<=A.viewport))
        # Home top: header, status line, main button (stop/start text)
        title="YTFocus"; tl=1
        for stat in ("vpn_running","vpn_stopped","vpn_cert_needed","vpn_on_idle"):
            sl=lines(d[stat],14,sc,PAGE-20); sh=max(26,sl*19*sc)
            for b in ("start_filter","stop_filter"):
                if stat in ("vpn_stopped","vpn_cert_needed") and b=="stop_filter": continue
                if stat in ("vpn_running","vpn_on_idle") and b=="start_filter": continue
                y=8+max(48,27*sc)+12+sh+12; bh=button(d[b],sc)
                rows.append((lang,sc,f"home {stat}/{b}",tl,sl,round(y),round(y+bh),y+bh<=A.viewport))
print(f"viewport {A.viewport} dp usable; model, not a render")
print("lang scale screen: title lines, body/status lines, y(top of button), y(bottom of button), in first screen")
for r in rows:
    if r[1]==2.0 or not r[7]: print(r)
print("--- scale 1.0 and 1.3 all inside:", all(r[7] for r in rows if r[1]<2.0))
print("--- 2.0 outside:", [(r[0],r[2],r[6]) for r in rows if r[1]==2.0 and not r[7]])
