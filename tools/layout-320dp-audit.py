"""Layout audit at 320 dp: line counts and mid-word breaks for the strings that Home, Setup and Settings show.
ESTIMATE, not Compose: Pillow (raqm) + the app's Inter variable font, greedy wrap on spaces. Expect about +-1 line on long notes.
Strings are classed by key prefix: t_* Toggle title (208 dp, 15sp, wght 500), attn_* note (Entry column, 13sp), t_ignored_reason (208 dp, 13sp), status_* and vpn_* notes (256 dp, 13sp), setup_bN, cert_body, status_none body (288 dp, 15sp), cert_remove and cert_cromite_hint (288 dp, 13sp);
see docs/LAYOUT_COLUMNS.md for where each column comes from;
any other string of <=34 chars with no newline is guessed as an Entry title (Entry column), the rest as a note (256 dp, 13sp); not by where each key is really used. Runtime-joined text (topic names, last page) is not measured. Nothing is compiled or run on a device.
Usage (repo root): python3 tools/layout-320dp-audit.py [--scales 1.0,1.3,2.0] [--md]
Needs Pillow with raqm. Run from the repo root so app/src/main/res and the ui sources are found."""
import re,html,sys,argparse
from PIL import ImageFont,features
assert features.check('raqm')
U="app/src/main/java/com/ytfocus/app/ui/"; R="app/src/main/res/"
keys=set()
for f in ["HomeScreen","SetupScreen","SettingsScreen","HomeAttention","HomeNotice","HomeStatusLine","CertScreen"]:
    keys|=set(re.findall(r"R\.(?:string|plurals)\.(\w+)",open(U+f+".kt",encoding="utf8").read()))
def load(v):
    x=open(f"{R}{v}/strings.xml",encoding="utf8").read();o={}
    fx=lambda t:re.sub(r"%\d\$s","Xx",re.sub(r"%\d\$d|%d","99",html.unescape(t).replace("\\'","'").replace('\\"','"').replace("\\n","\n")))
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S): o[m.group(1)]=fx(m.group(2))
    for m in re.finditer(r'<plurals name="([^"]+)">(.*?)</plurals>',x,re.S):
        for i in re.finditer(r'<item quantity="(\w+)">(.*?)</item>',m.group(2),re.S): o[m.group(1)+"#"+i.group(1)]=fx(i.group(2))
    return o
S={"en":load("values"),"vi":load("values-vi")}
F=R+"font/inter_variable.ttf"; cache={}
def font(px,w):
    k=(round(px,2),w)
    if k not in cache:
        f=ImageFont.truetype(F,px); f.set_variation_by_axes([14,w]); cache[k]=f
    return cache[k]
def chunks(word):
    """UAX 14 class HY: a line break opportunity after a hyphen-minus except before a digit. Compose without lineBreak set uses the platform breaker (see docs/LAYOUT_COLUMNS.md)."""
    return [c for c in re.split(r"(?<=[^-]-)(?!\d)", word) if c] or [word]
def wrap(t,sp,sc,wdp,w):
    f=font(sp*2*sc,w);W=wdp*2;n=0;broken=[];maxw=0
    for para in t.split("\n"):
        n+=1;cur=""
        for word in para.split(" "):
            first=True
            for c in chunks(word):
                cw=f.getlength(c)/2; maxw=max(maxw,cw)
                cand=(cur+(" " if (first and cur) else "")+c)
                if f.getlength(cand)<=W: cur=cand
                else:
                    if cur: n+=1
                    cur=c
                    if cw>wdp: broken.append(c)
                    while f.getlength(cur)>W:
                        k=len(cur)
                        while k>1 and f.getlength(cur[:k])>W:k-=1
                        cur=cur[k:];n+=1
                first=False
    return n,broken,maxw
def entry_col(t,sp,w,sc):
    """Entry with the chevron value (HexAtoms.kt Entry): title column = 256 - 10 (gap) - chevron width; when the longest word + gap + chevron does not fit, the value goes under the title and the column is 256."""
    chev=font(22*2*sc,400).getlength("\u203a")/2
    mw=max(font(sp*2*sc,w).getlength(x)/2 for x in re.split(r"[ \n]",t))
    return (256 if mw+10+chev>256 else 256-10-chev)
ap=argparse.ArgumentParser();ap.add_argument("--scales",default="1.0,1.3,2.0");ap.add_argument("--md",action="store_true");A=ap.parse_args()
SC=[float(x) for x in A.scales.split(",")]
rows=[]
for k in sorted(keys):
    for lang in S:
        t=S[lang].get(k)
        if t is None: continue
        if k=="t_ignored_reason": sp,w,col,kind=13,400,208,"reason"                            # Toggle reason line under the title
        elif re.fullmatch(r"setup_b\d",k) or k in ("cert_body","status_none"): sp,w,col,kind=15,400,288,"body"   # Label straight in PageScaffold, 15sp (docs/LAYOUT_COLUMNS.md)
        elif k in ("cert_remove","cert_cromite_hint"): sp,w,col,kind=13,400,288,"note288"   # CertScreen Label with no horizontal padding
        elif k.startswith(("status_","vpn_")): sp,w,col,kind=13,400,256,"note"
        elif k.startswith("t_") and not k.endswith("Note"): sp,w,col,kind=15,500,208,"title"      # Toggle title: 320-2*16-2*16-10-38
        elif k.startswith("attn_"): sp,w,col,kind=13,400,226,"attn"                          # Attention note under an Entry title, chevron on the right (column from entry_col)
        elif ("\n" not in t) and len(t)<=34: sp,w,col,kind=15,500,200,"entry"               # other short strings: Entry title guess with a chevron value (column from entry_col)
        else: sp,w,col,kind=13,400,256,"note"
        for sc in SC:
            if kind in ("entry","attn"): col=entry_col(t,sp,w,sc)
            n,br,mw=wrap(t,sp,sc,col,w)
            rows.append(dict(k=k,lang=lang,sc=sc,n=n,br=br,ratio=mw/col,kind=kind,t=t))
bad=[r for r in rows if r["br"]]
t3=[r for r in rows if r["kind"] in ("title","entry") and r["n"]>=3]
print(f"keys {len(keys)}, measured rows {len(rows)} (scales {SC}), mid-word breaks {len(bad)}, titles >=3 lines {len(t3)}")
for r in bad: print("BREAK",r["k"],r["lang"],r["sc"],r["n"],"lines",r["br"],repr(r["t"][:50]))
for r in t3: print("TITLE>=3",r["k"],r["lang"],r["sc"],r["n"],"lines",repr(r["t"][:50]))
if A.md:
    print("\n| key | lang | kind | scale | lines | longest word / column |\n|---|---|---|---|---|---|")
    for r in rows: print(f"| {r['k']} | {r['lang']} | {r['kind']} | {r['sc']} | {r['n']} | {r['ratio']:.2f} |")
