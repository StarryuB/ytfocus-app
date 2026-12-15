#!/usr/bin/env python3
"""Line counts of the app's strings at the real size and column width of each screen, at font scale 1.0/1.3/2.0 on 360 dp and 320 dp screens.
Measured with Pillow + the app's Inter variable font (greedy wrap on spaces, wght 400/500, opsz 14). It approximates Compose's TextMeasurer
(about one line of error on notes over 100 characters) and does not replace LinesAtLargeFontTest. Needs Pillow with raqm.
Usage (repo root): python3 tools/vi-largefont-measure.py [--res app/src/main/res] [--font app/src/main/res/font/inter_variable.ttf] [--ui app/src/main/java/com/ytfocus/app/ui] [--all]

Sizes and paddings are READ FROM THE CODE, not typed here:
  HexTokens.kt   NoteSp, StatusSp, BodySp, ValueSp, ChevronSp (sp)
  Page.kt        .padding(horizontal = N.dp)  -> page margin
  HexAtoms.kt    Entry/Toggle .padding(horizontal = N.dp), spacedBy(N.dp), the 38.dp switch, value widthIn(max = N.dp)
  SetupScreen.kt Label(... size = HexTokens.X ...) and mod = Modifier.padding(horizontal = N.dp) per label
Column widths (screen S dp, margin M, entry pad E, gap G):
  page label (Setup body, Cert body, Home start error)       S - 2M
  padded label (Setup notes, Cert hint lines)                 S - 2M - 2*pad
  Attention box note (home_canary, home_no_pages_warn, ...)   S - 2M - 2E
  Entry/Attention note next to the chevron                    S - 2M - 2E - G - CHEV   (CHEV = 20 dp: the one estimate, a 22 sp glyph is about 10 dp wide at 1.0)
  Toggle title and reason                                     S - 2M - 2E - G - 38
  Home status line                                            S - 2M - 20              (16 dp icon + 4 dp gap)
  Entry title (2 lines)                                       S - 2M - 2E - G - 46     (value "99  >" about 36 dp + estimate)
  Entry value (lines = 2, widthIn max 140)                    140
A cap is a policy cap (the test's), not a clip: every Label except an Entry value is lines = Int.MAX_VALUE today, so nothing is cut with an ellipsis
except the Entry values; a text over its policy cap only makes the page taller."""
import re,sys,argparse,html
from PIL import ImageFont
ap=argparse.ArgumentParser(); ap.add_argument("--res",default="app/src/main/res"); ap.add_argument("--font",default="app/src/main/res/font/inter_variable.ttf")
ap.add_argument("--ui",default="app/src/main/java/com/ytfocus/app/ui"); ap.add_argument("--all",action="store_true"); A=ap.parse_args()
def rd(f): return open(f"{A.ui}/{f}",encoding="utf-8").read()
tok=dict((m.group(1),int(m.group(2))) for m in re.finditer(r"const val (\w+Sp) = (\d+)",rd("HexTokens.kt")))
tokdp=dict((m.group(1),int(m.group(2))) for m in re.finditer(r"const val (\w+Dp) = (\d+)",rd("HexTokens.kt")))
M=tokdp["PageMarginDp"]
atoms=rd("HexAtoms.kt")
E=int(re.search(r"heightIn\(min = (?:48\.dp|HexTokens\.RowMinDp\.dp)\)\.padding\(horizontal = (\d+)\.dp",atoms).group(1))
G=int(re.search(r"horizontalArrangement = Arrangement\.spacedBy\((\d+)\.dp\)",atoms).group(1))   # the gap between title and value in the Entry/Toggle Row
SW=int(re.search(r"Box\(Modifier\.size\((\d+)\.dp",atoms).group(1))
VMAX=int(re.search(r"widthIn\(max = (\d+)\.dp\)",atoms).group(1))
setup=rd("SetupScreen.kt")
body_sp=tok[re.search(r"Label\(stringResource\(bodyRes\), size = HexTokens\.(\w+)",setup).group(1)]
note_sp=tok[re.search(r"Label\(stringResource\(R\.string\.cert_install_failed\), size = HexTokens\.(\w+)",setup).group(1)]
note_pad=int(re.search(r"cert_install_failed.*?\n\s*mod = Modifier\.padding\(horizontal = (\d+)\.dp\)",setup,re.S).group(1))
ST=tok["StatusSp"]; VAL=tok["ValueSp"]; NOTE=tok["NoteSp"]
CHEV=20; ICON=20; TITLEVAL=46
print(f"read from code: margin {M} entry pad {E} gap {G} switch {SW} value max {VMAX} | Setup body {body_sp}sp, Setup notes {note_sp}sp pad {note_pad}, status {ST}sp, note {NOTE}sp, value {VAL}sp")
def load(v,num="99"):
    x=open(f"{A.res}/{v}/strings.xml",encoding="utf-8").read(); o={}
    def fix(t):
        t=html.unescape(t).replace("\\'","'").replace('\\"','"').replace("\\n","\n"); t=re.sub(r"%\d\$d|%d",num,t); return re.sub(r"%\d\$s","Xx",t)
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S): o[m.group(1)]=fix(m.group(2))
    for m in re.finditer(r'<plurals name="([^"]+)">(.*?)</plurals>',x,re.S):
        for i in re.finditer(r'<item quantity="(\w+)">(.*?)</item>',m.group(2),re.S): o[f"{m.group(1)}#{i.group(1)}"]=fix(i.group(2))
    return o
S={"en":load("values"),"vi":load("values-vi")}
BIG="1234567"   # a very large count, Android formats %d without thousands separators
SB={"en":load("values",BIG),"vi":load("values-vi",BIG)}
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
rows=[]
def chk(rule,key,lang,sp,scale,wdp,cap,w=400,scr=0):
    t=S[lang].get(key)
    if t is None: return
    if rule=="entry_value": t=t+"  \u203a"   # Home appends "  ›" to every value
    n=lines(t,sp,scale,wdp,w); rows.append(dict(rule=rule,key=key,lang=lang,scale=scale,scr=scr,w=wdp,n=n,cap=cap,sp=sp,wt=w,t=t))
SCR=(360,320)
for scr in SCR:
    for lang,d in S.items():
        for k in d:
            if k.startswith("t_") and not k.endswith("Note"):
                for sc in (1.3,2.0): chk("toggle",k,lang,15,sc,scr-2*M-2*E-G-SW,4,500,scr)
            if re.fullmatch(r"setup_b\d",k):
                for sc in (1.0,2.0): chk("setup_body",k,lang,body_sp,sc,scr-2*M,3,400,scr)
            if k.startswith("home_cert"):
                for sc in (1.0,2.0): chk("cert_line",k,lang,NOTE,sc,scr-2*M,5,400,scr)
            elif k.startswith("home_") and not k.startswith("home_pages"):
                for sc in (1.0,2.0): chk("home_note",k,lang,NOTE,sc,scr-2*M-2*E,3 if sc==1.0 else 5,400,scr)
            if k.startswith("attn_"):
                chk("attn",k,lang,NOTE,2.0,scr-2*M-2*E-G-CHEV,999 if k.startswith("attn_proxy") else 4,400,scr)
            if k in ("vpn_running","vpn_stopped","vpn_cert_needed","vpn_on_idle"):
                for sc in (1.3,2.0): chk("status",k,lang,ST,sc,scr-2*M-ICON,2,400,scr)
            if k in ("setup_cert","always_on_title","bg_title","topics_title","blocks_title","keywords_title","section_blocks"):
                chk("row_title",k,lang,VAL,2.0,scr-2*M-2*E-G-TITLEVAL,2,500,scr)
            if k in ("cert_admin_hint","cert_install_failed","cert_export_failed","setup_cert_steps","setup_cert_steps_14","ca_steps_honor","vpn_denied","vpn_failed","browser_missing","cert_remove"):
                for sc in (1.0,2.0): chk("setup_note",k,lang,note_sp,sc,scr-2*M-2*note_pad,999,400,scr)
            if k in ("topics_only","always_on_on","always_on_off","language_vi","language_en","status_n_more#other"):
                for sc in (1.3,2.0): chk("entry_value",k,lang,VAL,sc,VMAX,2,400,scr)

# Status and Keywords text rows (notes wrap without a cap in code: lines = Int.MAX_VALUE or BasicText default). Measured with a small count (99) and a very large one (1234567):
# a row is listed when the large count adds a line. Widths: HomeNoticeLabel and Entry notes sit in a padded box; Keywords labels sit under the 16 dp page margin plus 16 dp.
ST_KEYS=re.compile(r"(status_(page_skipped|doh_blocked|doh_hint|none)|home_pages_filtered#\w+|status_json_skipped#\w+|status_ech#\w+|minutes_ago#\w+|attn_\w+|kw_\w+|keywords_(hint|help)|topic_syntax_hint)")
big_rows=[]
for scr in SCR:
    for lang in S:
        for k,t0 in S[lang].items():
            if not ST_KEYS.fullmatch(k): continue
            kw=k.startswith(("kw_","keywords_","topic_syntax"))
            w=scr-2*M-2*E if not kw else scr-2*M-32
            if k.startswith("attn_"): w=scr-2*M-2*E-G-CHEV
            sp=15 if k=="keywords_hint" else NOTE
            for sc in (1.3,2.0):
                a=lines(t0,sp,sc,w); b=lines(SB[lang][k],sp,sc,w)
                big_rows.append((k,lang,scr,sc,w,a,b,SB[lang][k]))
print("--- Status/Keywords text rows: lines with count 99 -> 1234567 (worst per key, 320 dp, x2.0)")
for r in sorted(big_rows):
    if r[2]==320 and r[3]==2.0: print(f"status_kw   {r[0]:26s} {r[1]} col {r[4]}: {r[5]} -> {r[6]}  {r[7][:50]!r}")
grew=[r for r in big_rows if r[6]>r[5]]
print("big count adds a line in",len(grew),"of",len(big_rows),"measured rows (a wrapping label only grows taller; nothing is cut)")
# the only capped labels: Entry values (lines = 2, max VALUE dp). A very large count can need a third line there.
cut=[]
for scr in SCR:
    for lang in S:
        for k in ("status_n_more#other","topics_only"):
            t=SB[lang].get(k)
            if t is None: continue
            for sc in (1.3,2.0):
                n=lines(t+"  \u203a",VAL,sc,VMAX)
                if n>2: cut.append((k,lang,scr,sc,n,t))
print("Entry value with 1234567 over its 2-line cap:",len(cut))
for r in cut: print("CUT",r)

# Entry rows with a text value (Home, Settings, Topics): the value column is as wide as the value (up to VMAX dp, lines = 2, ellipsis), the title gets the rest.
# Measures the title column from the real value width (the row_title rule above assumes a short value), the value's own lines, and the longest unbreakable word of the title.
NAME40="Ab"*20   # a 40-character topic name with no space
def vwidth(t,sc):
    f=font(VAL*2*sc,400); return min(VMAX,f.getlength(t)/2+0.5)
def pair(lang,title,value,sc,scr,tw=500,sp=VAL):
    vw=vwidth(value,sc); col=scr-2*M-2*E-G-vw
    nt=lines(title,sp,sc,col,tw); nv=lines(value,VAL,sc,VMAX)
    word=max(font(sp*2*sc,tw).getlength(w)/2 for w in title.split()) if title.split() else 0
    avail=scr-2*M-2*E
    return dict(lang=lang,title=title,value=value,scale=sc,scr=scr,col=round(col),vw=round(vw),nt=nt,nv=nv,broken=word>col,word=round(word),avail=avail,stack=(word+G+vw>avail))
EP=[]
for lang,d in S.items():
    g=lambda k:d.get(k)
    L=[("status_title",g("status_n_more#other") and g("status_n_more#other")+"  \u203a"),
       ("section_blocks","99  \u203a"),("keywords_title","99  \u203a"),
       ("topics_title",g("topics_only") and g("topics_only")+"  \u203a"),("setup_cert","\u2713  \u203a"),
       ("always_on_title",g("always_on_on") and g("always_on_on")+"  \u203a"),("always_on_title",g("always_on_off") and g("always_on_off")+"  \u203a"),
       ("language",g("language_"+lang) and g("language_"+lang)+"  \u203a"),   # Home shows the name of the current language, in that language
       ("language",g("language_en") and g("language_en")+"  \u203a") if False else ("language",None),
       ("filters_reset_done",g("topic_undo")),("topic_deleted",g("topic_undo")),("topic_syntax_title","\u2212")]
    for tk,v in L:
        if v is None or g(tk) is None: continue
        t=g(tk).replace("99",NAME40) if tk=="topic_deleted" else g(tk)
        for scr in SCR:
            for sc in (1.3,2.0): EP.append(pair(lang,t,v,sc,scr))
    # a topic row: the name (40 characters, no space) beside the "off" value
    if g("topic_off"):
        for scr in SCR:
            for sc in (1.3,2.0): EP.append(pair(lang,NAME40,g("topic_off")+"  \u203a",sc,scr))
print("--- Entry rows (title column from the real value width), worst cases at 320 dp, x2.0")
for r in EP:
    if r["scr"]==320 and r["scale"]==2.0 and (r["nt"]>=4 or (r["broken"] and not r["title"].startswith(NAME40)) or r["nv"]>2): print(f'entry_pair  {r["lang"]} col {r["col"]} (value {r["vw"]} dp, {r["nv"]} lines): title {r["nt"]} lines{" BROKEN MID-WORD" if r["broken"] else ""}  {r["title"][:44]!r} | {r["value"]!r}')

print("--- Entry value max width sweep (320 dp, x2.0 and x1.3): titles that break mid-word / values over 2 lines for each max")
for vm in (100,110,120,130,140):
    bad=[]
    for lang,d in S.items():
        for tk,vk in (("language","language_"+lang),("always_on_title","always_on_on"),("always_on_title","always_on_off"),("status_title","status_n_more#other"),("topics_title","topics_only"),("filters_reset_done","topic_undo"),("topic_syntax_title",None),("setup_cert",None),("section_blocks",None),("keywords_title",None)):
            v=d.get(vk) if vk else "\u2713"
            if v is None: continue
            v=v+("  \u203a" if tk!="filters_reset_done" else "")
            for scr in (320,):
                for sc in (1.3,2.0):
                    f=font(VAL*2*sc,400); vw=min(vm,f.getlength(v)/2+0.5); col=scr-2*M-2*E-G-vw
                    fw=font(VAL*2*sc,500); word=max(fw.getlength(w)/2 for w in d[tk].split())
                    nv=lines(v,VAL,sc,vm)
                    if word>col or nv>2: bad.append((lang,tk,sc,round(word),round(col),nv))
    print("max",vm,"->",len(bad),"problem rows",bad[:6])
# Stack rule (Entry, HexAtoms): the value goes under the title when the longest word of the title plus the gap plus the value width does not fit the row.
_real=[r for r in EP if not r["title"].startswith(NAME40)]
_brk=[r for r in _real if r["broken"]]; _stk=[r for r in _real if r["stack"]]
print("--- Entry stack rule: before / after")
print("before: titles that break inside a word:",len(_brk),[(r["lang"],r["scr"],r["scale"],r["title"],r["word"],"dp word in",r["col"],"dp") for r in _brk])
print("rule stacks:",len(_stk),"of",len(_real),"rows:",[(r["lang"],r["scr"],r["scale"],r["title"],f'word {r["word"]}+{G}+value {r["vw"]} > {r["avail"]}') for r in _stk])
print("after: titles that break inside a word:",len([r for r in _stk if r["word"]>r["avail"]])+len([r for r in _brk if not r["stack"]]),"| value lines when stacked (full width):",[lines(r["value"],VAL,r["scale"],r["avail"]) for r in _stk])
print("stacked at 360 dp or at font 1.3 (must stay 0):",len([r for r in _stk if r["scr"]==360 or r["scale"]==1.3]))

# Topics list rows, presets, topic detail and Settings rows. The subtitle of a topic is "<mode>, <N keywords>, <M channels>" (topic_counts of two plurals).
def wrapl(t,sp,scale,wdp,w=400):
    f=font(sp*2*scale,w); W=wdp*2; out=[]
    for para in t.split("\n"):
        cur=""
        for word in para.split(" "):
            cand=(cur+" "+word) if cur else word
            if f.getlength(cand)<=W: cur=cand; continue
            if cur: out.append(cur)
            cur=word
        out.append(cur)
    return out
def orphan(ls):
    """A break between a number and its noun: a line (not the last) that ends in a number token."""
    return [ls[i] for i in range(len(ls)-1) if re.search(r"(?:^|\s)\d+,?$",ls[i].strip())]
NB="\u00a0"
def counts(lang,kw,ch,nb=False):
    v="values-vi" if lang=="vi" else "values"
    a=load(v,str(kw)); b=load(v,str(ch))
    pk=lambda d,k,n: d[k+"#"+("one" if n==1 and (k+"#one") in d else "other")]
    ks=pk(a,"topic_n_keywords",kw); cs=pk(b,"topic_n_channels",ch)
    if nb: ks=ks.replace(str(kw)+" ",str(kw)+NB,1); cs=cs.replace(str(ch)+" ",str(ch)+NB,1)
    mode=S[lang]["topic_mode_show"]
    return mode+", "+(S[lang]["topic_empty"] if kw==0 and ch==0 else S[lang]["topic_counts"].replace("Xx",ks,1).replace("Xx",cs,1) if "Xx" in S[lang]["topic_counts"] else ks+", "+cs)
print("--- Topics list subtitle (note, 13sp): where the lines break (320/360 dp, x1.3/x2.0)")
orph=[];orph_nb=[];maxl=0
for lang in S:
    for (kw,ch) in ((44,0),(1,1),(0,5),(999,12),(44,1)):
        for scr in SCR:
            for sc in (1.3,2.0):
                for val in ("\u203a","T\u1eaft  \u203a" if lang=="vi" else "Off  \u203a"):
                    vw=min(VMAX,font(VAL*2*sc,400).getlength(val)/2+0.5); col=scr-2*M-2*E-G-vw
                    t=counts(lang,kw,ch); ls=wrapl(t,NOTE,sc,col); o=orphan(ls)
                    maxl=max(maxl,len(ls))
                    if o: orph.append((lang,scr,sc,kw,ch,val.strip(),round(col),ls))
                    t2=counts(lang,kw,ch,True); ls2=wrapl(t2,NOTE,sc,col)
                    if orphan(ls2): orph_nb.append((lang,scr,sc,kw,ch))
print("subtitle lines: at most",maxl,"| number separated from its noun at a line end:",len(orph),"cases; with U+00A0 between number and noun:",len(orph_nb))
for o in orph[:8]: print("  ",o[:7],o[7])
tot=sum(1 for lang in S for kc in ((44,0),(1,1),(0,5),(999,12),(44,1)) for scr in SCR for sc in (1.3,2.0) for _ in (0,1))
print("  of",tot,"measured subtitles")
# other rows: presets, topic detail and Settings (title column from the real value width, like the Entry rows above)
OT=[]
for lang,d in S.items():
    pn=[d["preset_code"],d["preset_study"],d["preset_games"],d["preset_drama"]]
    for name in pn:
        for val in ("\u2713","+"):
            OT.append((lang,"preset",d["preset_only_show"].replace("Xx",name),val))
    for tk,val in (("topic_mode_show","\u2713"),("topic_mode_hide",""),("topic_delete",""),("topics_add","+"),("reset_filters",""),("language_en","\u2713"),("language_vi","\u2713"),("topic_syntax_title","+")):
        if tk in d: OT.append((lang,tk,d[tk],val))
bad=[]
for lang,k,title,val in OT:
    for scr in SCR:
        for sc in (1.3,2.0):
            vw=min(VMAX,font(VAL*2*sc,400).getlength(val)/2+0.5) if val else 0
            col=scr-2*M-2*E-G-vw if val else scr-2*M-2*E
            wd=max(font(VAL*2*sc,500).getlength(w)/2 for w in title.split())
            n=lines(title,VAL,sc,col,500)
            if wd>col: bad.append((lang,k,scr,sc,title,round(wd),round(col)))
print("preset / detail / Settings rows measured:",len(OT)*4,"| title word wider than its column:",len(bad),bad[:5])
# Toggle on the topic page: title beside the 38 dp switch
tb=[]
for lang,d in S.items():
    for tk in ("topic_on",):
        for scr in SCR:
            for sc in (1.3,2.0):
                col=scr-2*M-2*E-G-SW; wd=max(font(VAL*2*sc,500).getlength(w)/2 for w in d[tk].split())
                if wd>col: tb.append((lang,tk,scr,sc))
print("topic toggle title wider than its column:",len(tb))

# Every string that has a count, measured only where the code shows it: (column, size). Plain space vs the first space after each number replaced by U+00A0.
print("--- Number left alone at a line end (strings with a count, at the width and size where each is used)")
USE={"attn_cert_expiring":("entry_note",NOTE),"home_cert_expiring":("page",NOTE),"home_pages_filtered":("notice",NOTE),"status_json_skipped":("notice",NOTE),
     "status_ech":("notice",NOTE),"kw_truncated":("kwlabel",NOTE),"minutes_ago":("notice",NOTE),"status_page_skipped":("notice",NOTE),"status_doh_blocked":("notice",NOTE),
     "status_n_more":("value",VAL),"topics_only":("value",VAL),"preset_only_show":("entry_title",VAL),"kw_warn_glued_bang":("kwlabel",NOTE),"kw_warn_exclusion_only":("kwlabel",NOTE),"kw_warn_double_marker":("kwlabel",NOTE)}
def _w(use,scr):
    return {"notice":scr-2*M-2*E,"page":scr-2*M,"entry_note":scr-2*M-2*E-G-CHEV,"kwlabel":scr-2*M-32,"value":VMAX,"entry_title":scr-2*M-2*E-G-60}[use]
_orph={}
for lang in S:
    for k,t99 in S[lang].items():
        base=k.split("#")[0]
        if base not in USE or not re.search(r"\d+ ",t99): continue
        use,sp=USE[base]
        for scr in SCR:
            for sc in (1.3,2.0):
                w=_w(use,scr); ls=wrapl(t99,sp,sc,w)
                if orphan(ls):
                    t2=re.sub(r"(\d+) ",lambda m:m.group(1)+NB,t99)
                    _orph.setdefault(k,[]).append((lang,scr,sc,use,bool(orphan(wrapl(t2,sp,sc,w))),ls))
for k,v in sorted(_orph.items()):
    print(f"orphan {k:28s} {len(v):3d} cases, still orphan with U+00A0 after every number: {sum(x[4] for x in v)}  e.g. {v[0][:4]} {v[0][5]}")
# kw_truncated shows the real limits (2000 lines, 200 characters), not 99
_kt=[]
for lang in S:
    t=S[lang]["kw_truncated"].replace("99","2000",1).replace("99","200",1)
    for scr in SCR:
        for sc in (1.3,2.0):
            w=_w("kwlabel",scr); ls=wrapl(t,NOTE,sc,w)
            t2=re.sub(r"(\d+) ",lambda m:m.group(1)+NB,t)
            _kt.append((lang,scr,sc,bool(orphan(ls)),bool(orphan(wrapl(t2,NOTE,sc,w)))))
print("kw_truncated with 2000 and 200: lone number in",sum(x[3] for x in _kt),"of",len(_kt),"cases; with U+00A0 after every number:",sum(x[4] for x in _kt))
print("keys with a lone number at a line end:",len(_orph))

# Setup wizard (SetupBody): 5 steps in the page column (8 dp top, 12 dp between blocks): title row (min 48), progress (4), step text, then the button block.
# Heights are in dp: Label line height = (size + LineExtraSp) x font scale; BigButton min 52 (text SemiBold ButtonSp, 16 dp vertical padding); Action min 48.
LE=tok["LineExtraSp"]; BODY=tok["BodySp"]; BTN=tok["ButtonSp"]; BTNMIN=int(re.search(r"ButtonMinDp = (\d+)",rd("HexTokens.kt")).group(1))
USABLE={"640 dp tall phone":568,"568 dp tall phone":496}   # screen height minus about 24 dp status bar and 48 dp navigation bar
print("--- Setup wizard: step text, buttons, and where the first button ends (dp from the top of the page column)")
SU=[]
for lang in S:
    d=S[lang]
    for scr in SCR:
        for sc in (1.0,1.3,2.0):
            for n in range(1,6):
                tl=lines(d[f"setup_t{n}"],22,sc,scr-2*M,600); bl=lines(d[f"setup_b{n}"],BODY,sc,scr-2*M)
                bkey={1:"setup_allow",2:"setup_open_settings",3:"setup_start",4:"setup_allow_unrestricted",5:"setup_finish"}[n]
                bn=lines(d[bkey],BTN,sc,scr-2*M-32,600)
                y=8+max(48,tl*(22+LE)*sc)+12+4+12+bl*(BODY+LE)*sc+12
                bh=max(BTNMIN,bn*(BTN+LE)*sc+16)
                SU.append(dict(lang=lang,scr=scr,sc=sc,n=n,tl=tl,bl=bl,bn=bn,top=round(y),bottom=round(y+bh)))
for u in SU:
    if u["scr"]==320 and u["sc"]==2.0: print(f'setup step {u["n"]} {u["lang"]} 320dp x2.0: title {u["tl"]} lines, text {u["bl"]} lines, button {u["bn"]} lines, button spans {u["top"]}..{u["bottom"]} dp')
for nm,h in USABLE.items():
    off=[u for u in SU if u["bottom"]>h]
    print(f"first button ends below the visible {h} dp ({nm}) without scrolling: {len(off)} of {len(SU)} cases",[(u["lang"],u["scr"],u["sc"],u["n"],u["bottom"]) for u in off][:6])
# step 2 notes below the buttons, and the Chrome store button on step 3
for lang in S:
    d=S[lang]; fname="YTFocus-CA-1a2b3c4d.pem"
    for scr in (320,):
        for sc in (1.3,2.0):
            w=scr-2*M-32
            for k in ("cert_admin_hint","setup_cert_steps","setup_cert_steps_14","ca_steps_honor"):
                t=d[k].replace("Xx",fname)
                fw=font(NOTE*2*sc,400).getlength(fname)/2
                print(f"step2 note {k:20s} {lang} {scr}dp x{sc}: {lines(t,NOTE,sc,w)} lines | file name {round(fw)} dp in a {w} dp column{' (wider than the column: breaks at a hyphen or inside)' if fw>w else ''}")
    for k in ("browser_get","vpn_try_again","setup_vpn_settings","setup_skip"):
        print(f"action {k:20s} {lang} 320dp x2.0: {lines(d[k],VAL,2.0,320-2*M-24,500)} lines (min target 48 dp, grows)")

# System notifications (collapsed: title and text are one line each, ellipsized; expanded BigTextStyle wraps the same text).
# Estimates: text column = screen width - 80 dp (icon column and end margin), title column = that minus 24 dp (expand arrow); 14 sp, title Medium.
# Expanded budget about 200 dp of text height (the system caps an expanded notification at about 284 dp minus header and title); line height 14 sp x 1.4.
print("--- Notifications: where the collapsed line is cut")
def cut_at(t,sp,sc,wdp,w):
    f=font(sp*2*sc,w); W=wdp*2
    if f.getlength(t)<=W: return len(t)
    k=len(t)
    while k>0 and f.getlength(t[:k]+"\u2026")>W: k-=1
    return k
KEYS=[("alert_stopped","filter stopped"),("alert_noalarm","restart"),("alert_browser","browser"),("alert_ipv6","IPv4"),("alert_consent","VPN"),("alert_lockdown","blocked")]
NJ=[]
for lang in S:
    d=S[lang]
    for k in [a for a,_ in KEYS]:
        t=d[k+"_text"]; ti=d[k+"_title"]
        for scr in (360,320):
            for sc in (1.0,1.3,2.0):
                c=cut_at(t,14,sc,scr-80,400); ct=cut_at(ti,14,sc,scr-104,500)
                first=t.split(". ")[0]+"."
                nl=lines(t,14,sc,scr-80)
                NJ.append((lang,k,scr,sc,c,len(t),len(first),ct,len(ti),nl,nl*14*1.4*sc))
for r in NJ:
    lang,k,scr,sc,c,n,f,ct,nt,nl,h=r
    if scr==320 and sc in (1.0,2.0):
        print(f"{lang} {k:14s} 320dp x{sc}: text shows {c}/{n} chars, first sentence {f} chars {'CUT' if c<f else 'whole'}; title shows {ct}/{nt}; expanded {nl} lines about {round(h)} dp {'over 200 dp' if h>200 else ''}")
print("collapsed text cuts the first sentence (the fact) in:",[(r[0],r[1],r[2],r[3]) for r in NJ if r[4]<r[6]][:12])
print("title cut at 320 dp x2.0:",[(r[0],r[1],r[7],r[8]) for r in NJ if r[2]==320 and r[3]==2.0 and r[7]<r[8]])
print("expanded over 200 dp at 320 dp x2.0:",[(r[0],r[1],round(r[10])) for r in NJ if r[2]==320 and r[3]==2.0 and r[10]>200])
for lang in S:
    d=S[lang]; t=d["notif_title"]
    print("running notice title",lang,f"320dp x2.0 shows {cut_at(t,14,2.0,320-104,500)}/{len(t)}")

# the last word of each title (the word that says what happened) against the cut, collapsed
lost=[]
for lang in S:
    for k,_ in KEYS:
        ti=S[lang][k+"_title"]
        for scr in (360,320):
            for sc in (1.0,1.3,2.0):
                if cut_at(ti,14,sc,scr-104,500)<len(ti.rstrip()): lost.append(f"{lang} {k} {scr}dp x{sc}: shows '{ti[:cut_at(ti,14,sc,scr-104,500)]}' of '{ti}'")
print("collapsed title cut before its last word:",len(lost))
for l in lost: print("  ",l)

# Text boxes and the keyboard (Keywords page box, topic Name/Keywords/Channels boxes). No Toast, Snackbar, dialog or popup exists in the app:
# the undo notices are Entry rows (measured above). The page column scrolls and takes the keyboard height as padding.
INP=int(re.search(r"InputSp = (\d+)",rd("HexTokens.kt")).group(1)); PAD=int(re.search(r"FieldPadDp = (\d+)",rd("HexTokens.kt")).group(1))
print("--- Text boxes: placeholder and the room left above the keyboard (keyboard height 300 dp portrait / 200 dp landscape is an assumption)")
for lang in S:
    h=S[lang]["keywords_hint"]
    for sc in (1.0,2.0):
        print(f"keywords_hint {lang} x{sc}: {lines(h,BODY,sc,320-2*M-32)} lines in a 4-line box ({4*(INP+LE)*sc+2*PAD:.0f} dp high)")
for name,H,ime in (("568 dp tall portrait",568-72,300),("640 dp tall portrait",640-72,300),("landscape 320 dp tall",320-48,200)):
    for sc in (1.0,2.0):
        one=(INP+LE)*sc+2*PAD; room=H-ime
        print(f"{name} x{sc}: room above the keyboard {room} dp, one text line with padding {one:.0f} dp, {'fits' if room>=one else 'does NOT fit'}; title row + one line {56+one:.0f} dp")
print("entry rows with the value over 2 lines (cut with an ellipsis):",[ (r["lang"],r["scr"],r["scale"],r["value"]) for r in EP if r["nv"]>2])
print("entry rows measured:",len(EP),"| title wraps mid-word (not counting the 40-character name with no space, which can only wrap by character):",sum(r["broken"] for r in EP if not r["title"].startswith(NAME40)))
over=[r for r in rows if r["n"]>r["cap"]]
print("rows",len(rows),"OVER policy cap:",len(over))
def show(r): return f'{r["rule"]:11s} {r["key"]:26s} {r["lang"]} {r["scr"]}dp col {r["w"]} @{r["sp"]}sp x{r["scale"]}: {r["n"]}/{r["cap"] if r["cap"]<999 else "-"}  {r["t"][:60]!r}'
for r in sorted(over,key=lambda r:(r["rule"],r["key"],r["scr"],r["lang"])): print("OVER",show(r))
if A.all:
    print("--- every row")
    for r in rows: print(show(r))
print("--- entry values (the only Labels with a real cap: lines = 2, max",VMAX,"dp):")
for r in rows:
    if r["rule"]=="entry_value" and r["scr"]==320 and r["scale"]==2.0: print(show(r))
print("--- setup notes (no cap in code; lines only), 320 dp:")
for r in rows:
    if r["rule"]=="setup_note" and r["scr"]==320 and r["scale"]==2.0: print(show(r))
