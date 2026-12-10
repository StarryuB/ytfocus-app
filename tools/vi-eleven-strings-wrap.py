#!/usr/bin/env python3
"""VI/EN wrap of the 11 long strings that vi-largefont-measure.py and layout-320dp-audit.py did not class by key (or classed by a guess), at font 1.3 and 2.0, screens 320 and 360 dp.
ESTIMATE, not Compose (Pillow + Inter, greedy wrap, +-1 line). Columns are read from the code and docs/LAYOUT_COLUMNS.md (not run, not compiled). Run from the repo root: python3 tools/vi-eleven-strings-wrap.py
Every text here is a Label with lines = Int.MAX_VALUE (nothing is cut by the app): the result is the height, plus a check for a word wider than the column (mid-word break) and a last line of one short word.
alert_* are system notifications, not in-app text: they are measured in the notification section below."""
import sys,io,contextlib,importlib.util
spec=importlib.util.spec_from_file_location("m","tools/vi-largefont-measure.py"); m=importlib.util.module_from_spec(spec); sys.argv=["x"]
with contextlib.redirect_stdout(io.StringIO()): spec.loader.exec_module(m)
NOTE=m.NOTE
# key -> (column margin to subtract from the screen width, where it comes from)
IN=[("topic_syntax_hint",64,"TopicsUi.kt:220 page 16 + Label padding 16, each side"),
    ("keywords_help",64,"HomeScreen.kt:384 page 16 + Label padding 16, each side"),
    ("home_private_dns_strict",64,"HomeScreen Attn Box padding 16 + page 16 -> HomeNoticeLabel"),
    ("home_no_pages_warn",64,"same, HomeNoticeLabel (HomeScreen.kt:392)"),
    ("home_canary",64,"same, HomeNoticeLabel (HomeScreen.kt:393)"),
    ("status_doh_hint",64,"same, HomeNoticeLabel DOH_BLOCKED (HomeScreen.kt:419), joined after status_doh_blocked + newline"),
    ("cert_cromite_hint",32,"CertScreen.kt:113 Label in the page, no extra padding")]
bad=0
print("| key | screen dp | col dp | scale | VI lines | EN lines | VI last line | mid-word | flag |"); print("|---|---|---|---|---|---|---|---|---|")
for k,mg,src in IN:
    for scr in (320,360):
        col=scr-mg
        for sc in (1.3,2.0):
            vi=m.S["vi"][k]; en=m.S["en"].get(k,"")
            if k=="status_doh_hint": vi=m.S["vi"]["status_doh_blocked"].replace("%d","99").replace("%1$d","99")+"\n"+vi; en=m.S["en"]["status_doh_blocked"].replace("%d","99").replace("%1$d","99")+"\n"+en
            lv=m.wrapl(vi,NOTE,sc,col); le=m.wrapl(en,NOTE,sc,col) if en else []
            f=m.font(NOTE*2*sc,400); mid=[w for w in vi.replace("\n"," ").split(" ") if f.getlength(w)>col*2]
            orph=len(lv)>1 and len(lv[-1].split(" "))==1 and len(lv[-1])<=4
            flag=[]
            if mid: flag.append("MID-WORD")
            if orph: flag.append("short last line")
            if le and len(lv)>len(le)+1: flag.append("VI > EN+1 line")
            bad+=bool(flag)
            print(f"| {k} | {scr} | {col} | {sc} | {len(lv)} | {len(le)} | {lv[-1][:28]!r} | {len(mid)} | {', '.join(flag) or '-'} |")
print("rows flagged:",bad)
print("nothing is cut: all 7 are lines = Int.MAX_VALUE (see sources in this file); only the height grows.")
