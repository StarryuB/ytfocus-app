#!/usr/bin/env python3
"""External-fact claims in docs: claim | source URL | excerpt | read on | verdict.  --wrong fails while a refuted/overstated claim is in the docs."""
import sys, pathlib
R = pathlib.Path(__file__).resolve().parent.parent
def rd(p): return (R / p).read_text(encoding="utf-8")
D = "2026-12-08"
ROWS = [
 ("README:31 'Install certificate in settings opens the installer' (Android 11+)",
  "https://issuetracker.google.com/issues/151858120; https://httptoolkit.com/blog/android-11-trust-ca-certificates/; https://commonsware.com/R/pages/chap-security-004.html",
  "\"Can't install CA certificates. CA certificates can put your privacy at risk and must be installed in Settings.\" (Google issue, 18 Mar 2020); \"in Android 11 ... impossible for any app ... to prompt to install a CA certificate\" (HTTP Toolkit)",
  "lech: da va (EN)"),
 ("README:145 'Chrome and Cromite do not do this' (ECH)",
  "https://chromestatus.com/feature/6196703843581952; https://chromium.googlesource.com/chromium/src/+/d7b0a766146de2f43d2bfc721cf217f7d7784703",
  "TLS Encrypted Client Hello (ECH): Status Enabled by default (Chrome 117); commit 'Enable ECH by default'",
  "lech: da va (EN)"),
 ("BROWSERS:7 'ECH in Chrome: not verified from a primary source'",
  "https://chromestatus.com/feature/6196703843581952", "Enabled by default (Chrome 117)", "cu: da cap nhat"),
 ("README:30 Samsung Auto Blocker path Settings > Security and privacy > Auto Blocker",
  "https://www.samsung.com/us/support/answer/ANS10003636/", "\"Open the Settings menu. Then ... select Security and privacy. Tap Auto Blocker.\"", "dung, giu"),
 ("README:32 Settings > Security & privacy > More security settings > Encryption & credentials > Install a certificate (AOSP 13-16 security_dashboard_settings.xml links security_advanced_settings; 12 and 12L link encryption_and_credential directly)",
  "https://support.google.com/pixelphone/answer/2844832", "\"Tap Security & privacy More security settings Encryption & credentials. Tap Install a certificate\" (page lists only Wi-Fi certificate; 'CA certificate' + 'Install anyway' not on this page)", "dung phan duong dan; 'CA certificate' chua co nguon chinh thuc, giu"),
 ("README:40 Chrome Settings > Privacy and security > Use secure DNS",
  "https://support.google.com/chrome/answer/10468685", "\"More > Settings > Privacy and security\" then \"Under Security, tap Use secure DNS\"", "dung, giu"),
 ("README:118 Pixel 'Unrestricted data usage' ('Unrestricted mobile data usage' on Android 15)",
  "https://support.google.com/pixelphone/answer/7055392", "\"Network & internet > Data Saver > Unrestricted data\" (menu name; per-app toggle label not on page)", "chua bac, de xuat lam mem"),
 ("README:35 / BROWSERS:22 Cromite flag allow-user-certificates", "https://github.com/bromite/bromite/pull/1110 (as cited in BROWSERS.md)", "not re-read here", "giu, nguon da ghi trong BROWSERS"),
]
def wrong():
    bad = []
    r = rd("docs/GUIDE.md").split("\n")
    if "opens the installer)" in r[30] and "Android 10" not in r[30]: bad.append("README:31 says it opens the installer with no Android version")
    if "Chrome and Cromite do not do this" in r[144]: bad.append("README:145 says Chrome and Cromite do not use ECH")
    if "ECH/QUIC in Chrome: not verified from a primary source" in rd("docs/BROWSERS.md"): bad.append("BROWSERS:7 ECH still 'not verified'")
    return bad
if __name__ == "__main__":
    if "--table" in sys.argv:
        for r in ROWS: print("| " + " | ".join(r[:3]) + " | " + D + " | " + r[3] + " |")
    elif "--wrong" in sys.argv:
        b = wrong()
        for x in b: print("WRONG:", x)
        print("ok" if not b else "%d overclaims" % len(b)); sys.exit(1 if b else 0)
    else: print("use --table or --wrong")
