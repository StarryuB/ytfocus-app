#!/usr/bin/env python3
"""Notification text (alert_*_text, BigTextStyle, WatchdogRestart.post) at 320 dp: where the collapsed one-line text is cut and how many lines the expanded text needs.
ESTIMATE, not Android: Pillow + Inter (the system font is Roboto/Google Sans, similar width within a few %), greedy wrap. Notification text is 14 sp; collapsed = 1 line with an ellipsis, expanded BigText = wrapped. System widths are not in the app code: assumed 264 dp text column at 320 dp (shade side margin 8 + content padding 16 + right padding 16 + small-icon column removed) and 304 at 360 dp. Run from the repo root."""
import sys,io,contextlib,importlib.util
spec=importlib.util.spec_from_file_location("m","tools/vi-largefont-measure.py"); m=importlib.util.module_from_spec(spec); sys.argv=["x"]
with contextlib.redirect_stdout(io.StringIO()): spec.loader.exec_module(m)
KEYS=["alert_stopped_text","alert_noalarm_text","alert_lockdown_text","alert_browser_text","alert_ipv6_text","alert_consent_text","ca_failed","home_cert_paused"]
print("| key | lang | chars | dp col | scale | collapsed shows | expanded lines |"); print("|---|---|---|---|---|---|---|")
for k in KEYS:
    for lang in ("vi","en"):
        t=m.S[lang].get(k)
        if t is None: continue
        for col in (264,304):
            for sc in (1.0,1.3,2.0):
                f=m.font(14*2*sc,400); W=col*2
                first=m.wrapl(t,14,sc,col)[0]
                cut = len(first)<len(t.replace("\n"," "))
                print(f"| {k} | {lang} | {len(t)} | {col} | {sc} | {first[:60]!r}{' CUT' if cut else ''} | {len(m.wrapl(t,14,sc,col))} |")
