#!/usr/bin/env python3
"""Claim table: doc sentence | real place | correct?  --wrong: fail while a certain overclaim is still in the docs."""
import sys, re, pathlib
R = pathlib.Path(__file__).resolve().parent.parent
def rd(p): return (R / p).read_text(encoding="utf-8")
ROWS = [
 ("1.39:38 Setup step 3 explains what a VPN is", "strings.xml setup_b3 (EN 'Android asks once. Tap OK.')", "lech"),
 ("1.0:15,49 After 3 failed TLS handshakes ... unfiltered for 5 minutes", "proxy/MitmFailPolicy.kt (per host; 5,10,20,40,60 min)", "lech"),
 ("README:31 Install certificate in settings opens the installer", "ui/CertScreen.kt (Android 11+: exports PEM, opens Security settings)", "long, de xuat"),
 ("README:145 Chrome and Cromite do not do this (ECH)", "no source in repo", "chua kiem duoc"),
 ("1.0:12-13 / README:41 action to allow unrestricted battery/data use", "HomeScreen attn_battery / attn_data_saver (opens settings)", "dung, long"),
 ("Home notes (canary, cert untrusted, always-on, proxy)", "HomeScreen.kt attn rows", "dung"),
 ("Undo for Reset filter list / Delete topic (5 s)", "TopicsUi.kt TopicUndo.WINDOW_MS", "dung"),
 ("Search 'Results hidden' / 'Video unavailable' notices", "assets/injection.js", "dung"),
 ("Get Chrome button when browser is missing", "HomeScreen / SetupScreen browser_missing", "dung"),
]
def wrong():
    bad = []
    for f in ("docs/RELEASE_NOTES_1.39.md", "docs/RELEASE_NOTES_1.39.vi.md"):
        l = rd(f).split("\n")[37]
        if "explains what a VPN" in l or "giải thích VPN là gì" in l: bad.append(f + ":38 VPN overclaim")
    sx = rd("app/src/main/res/values/strings.xml")
    m = re.search(r'name="setup_b3"[^>]*>([^<]*)<', sx)
    if not m or "VPN" in m.group(1): bad.append("setup_b3 EN changed: re-check 1.39:38")
    for f, key in (("docs/RELEASE_NOTES_1.0.md", "for one host"), ("docs/RELEASE_NOTES_1.0.vi.md", "cho một máy chủ")):
        for n in (15, 49):
            l = rd(f).split("\n")[n - 1]
            if "3 " in l and "TLS" in l and key not in l: bad.append("%s:%d lacks per-host/escalation" % (f, n))
            if "TLS" in l and "60" not in l: bad.append("%s:%d lacks escalation 60 min" % (f, n))
    mp = rd("app/src/main/java/com/ytfocus/app/proxy/MitmFailPolicy.kt")
    if "shl" not in mp: bad.append("MitmFailPolicy lost escalation: re-check docs")
    return bad
if __name__ == "__main__":
    if "--table" in sys.argv:
        for r in ROWS: print("| " + " | ".join(r) + " |")
    elif "--wrong" in sys.argv:
        b = wrong()
        for x in b: print("WRONG:", x)
        print("ok" if not b else "%d overclaims" % len(b)); sys.exit(1 if b else 0)
    else: print("use --table or --wrong")
