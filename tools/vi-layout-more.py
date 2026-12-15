#!/usr/bin/env python3
"""MODEL of text wrap on the pages the first models skipped: Settings (Language), Topics list, Topic editor, Keywords, Status, and the notifications, at 320 dp wide,
font scale 1.0 / 1.3 / 2.0, EN and VI. Not a render. Line counts: Pillow + the app's Inter variable font, greedy wrap (about one line of error on long notes).
Sizes and paddings are read from the code (HexTokens.kt, Page.kt, HexAtoms.kt); the pages' structure (which string goes in which composable) was read from
SettingsScreen.kt, TopicsUi.kt and HomeScreen.kt and is written down below as ROWS. If those files change, ROWS must be checked again.
Column widths at screen S dp: page S-2M; page with a back button (title) S-2M-48; padded note S-2M-32; section caption S-2M-16; Entry title/note S-2M-2E-G-value;
Toggle title S-2M-2E-G-38. Entry value: min(140, its own width), 2 lines max. Every Label is lines = Int.MAX_VALUE except the Entry value, so a policy cap only says "taller page".
Notifications are drawn by Android, not by the app: the width is an ASSUMPTION (NOTIF_W dp of text on a 320 dp phone; it differs by Android version and maker).
Usage (repo root, Pillow with raqm): python3 tools/vi-layout-more.py [--all] [--res ...] [--font ...] [--ui ...]"""
import re,sys,argparse,html
from PIL import ImageFont
ap=argparse.ArgumentParser(); ap.add_argument("--res",default="app/src/main/res"); ap.add_argument("--font",default="app/src/main/res/font/inter_variable.ttf")
ap.add_argument("--ui",default="app/src/main/java/com/ytfocus/app/ui"); ap.add_argument("--all",action="store_true"); A=ap.parse_args()
def rd(f): return open(f"{A.ui}/{f}",encoding="utf-8").read()
tok=dict((m.group(1),int(m.group(2))) for m in re.finditer(r"const val (\w+Sp) = (\d+)",rd("HexTokens.kt")))
M=int(re.search(r"PageMarginDp = (\d+)",rd("HexTokens.kt")).group(1))
atoms=rd("HexAtoms.kt")
E=int(re.search(r"heightIn\(min = HexTokens\.RowMinDp\.dp\)\.padding\(horizontal = (\d+)\.dp",atoms).group(1))
G=int(re.search(r"spacedBy\((\d+)\.dp\)",atoms).group(1))
SW=int(re.search(r"Box\(Modifier\.size\((\d+)\.dp",atoms).group(1))
VMAX=int(re.search(r"widthIn\(max = (\d+)\.dp\)",atoms).group(1))
NOTE=tok["NoteSp"]; VAL=tok["ValueSp"]; CAP=tok["CaptionSp"]; CHEV=tok["ChevronSp"]; BODY=tok["BodySp"]
NOTIF_W=230; NOTIF_SP=14
def load(v):
    x=open(f"{A.res}/{v}/strings.xml",encoding="utf-8").read(); o={}
    def fix(t): return html.unescape(t).replace("\\'","'").replace('\\"','"').replace("\\n","\n")
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S): o[m.group(1)]=fix(m.group(2))
    for m in re.finditer(r'<plurals name="([^"]+)">(.*?)</plurals>',x,re.S):
        for i in re.finditer(r'<item quantity="(\w+)">(.*?)</item>',m.group(2),re.S): o[f"{m.group(1)}#{i.group(1)}"]=fix(i.group(2))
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
def textw(t,sp,scale,w=400): return font(sp*2*scale,w).getlength(t)/2
def fmt(t,*a):
    for i,x in enumerate(a,1): t=t.replace(f"%{i}$s",str(x)).replace(f"%{i}$d",str(x))
    return re.sub(r"%d","99",t)
SCR=320; PAGE=SCR-2*M
def valw(v,sp,scale): return min(VMAX,textw(v,sp,scale))+G
def entry_col(v,sp,scale,has_val=True):
    return PAGE-2*E-(valw(v,sp,scale) if has_val else 0)
rows=[]   # (screen, kind, key, lang, text, sp, weight, widthfn(scale), cap)
def add(screen,kind,key,lang,text,sp,w,wf,cap): rows.append((screen,kind,key,lang,text,sp,w,wf,cap))
for lang,d in S.items():
    n99=lambda k: d.get(k+"#other",d.get(k,""))
    newname=d["topic_new_name"]
    # --- headers: title 22 sp semibold, page with a back button
    for screen,key in (("Settings","language"),("Topics","topics_title"),("Topic editor","topic_edit_title"),("Keywords","keywords_title"),("Status","status_title"),("Cert","cert_title")):
        add(screen,"header",key,lang,d[key],22,600,lambda sc: PAGE-48,2)
    # --- Settings
    for k in ("language_en","language_vi"): add("Settings","entry title",k,lang,d[k],15,500,lambda sc: entry_col("✓",VAL,sc),2)
    add("Settings","entry title","reset_filters",lang,d["reset_filters"],15,500,lambda sc: PAGE-2*E,2)
    add("Settings","entry title","filters_reset_done",lang,d["filters_reset_done"],15,500,lambda sc,v=d["topic_undo"]: entry_col(v,VAL,sc),2)
    add("Settings","entry value","topic_undo",lang,d["topic_undo"],15,400,lambda sc: VMAX,2)
    # --- Topics list
    note_cnt=d["topic_counts"]
    nk=fmt(note_cnt,n99("topic_n_keywords"),n99("topic_n_channels"))
    for mode in ("topic_mode_show","topic_mode_hide"):
        add("Topics","entry note",mode+"+counts",lang,d[mode]+", "+nk,13,400,lambda sc,v=d["topic_off"]+"  ›": entry_col(v,VAL,sc),3)
    add("Topics","entry note","topic_mode_show+empty",lang,d["topic_mode_show"]+", "+d["topic_empty"],13,400,lambda sc,v=d["topic_off"]+"  ›": entry_col(v,VAL,sc),3)
    add("Topics","entry title","topic_new_name",lang,newname,15,500,lambda sc,v=d["topic_off"]+"  ›": entry_col(v,VAL,sc),2)
    add("Topics","entry value","topic_off",lang,d["topic_off"]+"  ›",15,400,lambda sc: VMAX,2)
    for p in ("preset_code","preset_study","preset_games","preset_drama"):
        add("Topics","entry title",p,lang,d[p],15,500,lambda sc: entry_col("✓",VAL,sc),2)
        add("Topics","entry title",p+" (only)",lang,fmt(d["preset_only_show"],d[p]),15,500,lambda sc: entry_col("✓",VAL,sc),2)
    add("Topics","entry title","topics_add",lang,d["topics_add"],15,500,lambda sc: entry_col("+",VAL,sc),2)
    add("Topics","caption","topics_presets",lang,d["topics_presets"],CAP,400,lambda sc: PAGE-16,2)
    add("Topics","entry title","topic_deleted",lang,fmt(d["topic_deleted"],newname),15,500,lambda sc,v=d["topic_undo"]: entry_col(v,VAL,sc),2)
    # --- Topic editor
    for k in ("topic_name","topic_keywords","topic_channels"): add("Topic editor","caption",k,lang,d[k],CAP,400,lambda sc: PAGE-16,2)
    for k in ("topic_mode_show","topic_mode_hide"): add("Topic editor","entry title",k,lang,d[k],15,500,lambda sc: entry_col("✓",VAL,sc),2)
    add("Topic editor","toggle title","topic_on",lang,d["topic_on"],15,500,lambda sc: PAGE-2*E-G-SW,4)
    add("Topic editor","entry title","topic_delete",lang,d["topic_delete"],15,500,lambda sc: PAGE-2*E,2)
    add("Topic editor","entry title","topic_syntax_title",lang,d["topic_syntax_title"],15,500,lambda sc: entry_col("+",VAL,sc),2)
    add("Topic editor","note","topic_hint",lang,d["topic_hint"],NOTE,400,lambda sc: PAGE-32,3)
    add("Topic editor","long help","topic_syntax_hint",lang,d["topic_syntax_hint"],NOTE,400,lambda sc: PAGE-32,999)
    for k in ("kw_warn_glued_bang","kw_warn_exclusion_only","kw_warn_double_marker"): add("Topic editor","warning",k,lang,fmt(d[k],99),NOTE,400,lambda sc: PAGE-32,3)
    add("Topic editor","warning","kw_truncated",lang,fmt(d["kw_truncated"],2000,200),NOTE,400,lambda sc: PAGE-32,3)
    # --- Keywords
    add("Keywords","placeholder","keywords_hint",lang,d["keywords_hint"],15,400,lambda sc: PAGE-32,4)
    add("Keywords","entry title","topic_syntax_title",lang,d["topic_syntax_title"],15,500,lambda sc: entry_col("+",VAL,sc),2)
    add("Keywords","long help","keywords_help",lang,d["keywords_help"],NOTE,400,lambda sc: PAGE-32,999)
    add("Keywords","warning","kw_truncated",lang,fmt(d["kw_truncated"],2000,200),NOTE,400,lambda sc: PAGE-32,3)
    # --- Status (the attention rows are attn_*, measured by tools/vi-largefont-measure.py)
    add("Status","note","status_none",lang,d["status_none"],BODY,400,lambda sc: PAGE,3)
    for k in ("vpn_denied","vpn_failed","browser_missing"): add("Status","note",k,lang,d[k],NOTE,400,lambda sc: PAGE,3)
    add("Status","note","status_page_skipped",lang,fmt(d["status_page_skipped"],99),NOTE,400,lambda sc: PAGE-32,3)
    add("Status","note","status_json_skipped",lang,fmt(n99("status_json_skipped"),99),NOTE,400,lambda sc: PAGE-32,3)
    add("Status","note","status_doh_blocked+hint",lang,fmt(d["status_doh_blocked"],99)+"\n"+d["status_doh_hint"],NOTE,400,lambda sc: PAGE-32,4)
    add("Status","note","home_pages_filtered",lang,fmt(n99("home_pages_filtered"),99,fmt(n99("minutes_ago"),99)),NOTE,400,lambda sc: PAGE-32,3)
    # --- Notifications (Android draws them: width is an assumption)
    for t,x in (("alert_stopped_title","alert_stopped_text"),("alert_noalarm_title","alert_noalarm_text"),("alert_browser_title","alert_browser_text"),
                ("alert_ipv6_title","alert_ipv6_text"),("alert_consent_title","alert_consent_text"),("alert_lockdown_title","alert_lockdown_text")):
        add("Notification","title",t,lang,d[t],NOTIF_SP,500,lambda sc: NOTIF_W,1)
        add("Notification","text (expanded)",x,lang,d[x],NOTIF_SP,400,lambda sc: NOTIF_W,999)
    add("Notification","title","notif_title",lang,d["notif_title"],NOTIF_SP,500,lambda sc: NOTIF_W,1)
    add("Notification","text (expanded)","ca_failed",lang,d["ca_failed"],NOTIF_SP,400,lambda sc: NOTIF_W,999)
    add("Notification","action button","stop_vpn",lang,d["stop_vpn"],NOTIF_SP,500,lambda sc: 90,1)
res=[]
for (screen,kind,key,lang,text,sp,w,wf,cap) in rows:
    ln=[lines(text,sp,sc,max(wf(sc),20),w) for sc in (1.0,1.3,2.0)]
    res.append(dict(screen=screen,kind=kind,key=key,lang=lang,ln=ln,cap=cap,text=text))
over=[r for r in res if r["ln"][2]>r["cap"]]
print(f"read from code: margin {M} entry pad {E} gap {G} switch {SW} value max {VMAX} | note {NOTE}sp caption {CAP}sp value {VAL}sp body {BODY}sp | notification width ASSUMED {NOTIF_W} dp at {NOTIF_SP} sp")
print("rows",len(res),"over cap at 2.0:",len(over),"(cap: entry title 2, header 2, toggle 4, other 3, notification title 1; 999 = no cap, lines only)")
def show(r): return f'{r["screen"]:12s} {r["kind"]:16s} {r["key"]:28s} {r["lang"]} lines 1.0/1.3/2.0 = {r["ln"][0]}/{r["ln"][1]}/{r["ln"][2]} cap {r["cap"] if r["cap"]<999 else "-"}  {r["text"][:50]!r}'
for r in sorted(over,key=lambda r:(r["screen"],r["kind"],r["key"],r["lang"])): print("OVER",show(r))
print("--- no cap (long help, notification text): lines at 1.0/1.3/2.0")
for r in res:
    if r["cap"]>=999: print(show(r))
print("--- at the cap at 2.0 (no room left):")
for r in res:
    if r["cap"]<999 and r["ln"][2]==r["cap"]: print(show(r))
if A.all:
    print("--- every row")
    for r in res: print(show(r))
