#!/bin/sh
# Accept the VPN consent for YTFocus without a person. Usage: tools/rig-vpn-consent.sh [adb-serial] [mode]   mode: appops (default) or tap
# appops: pre-grants ACTIVATE_VPN once per install (public source in docs/rig-automation-notes.md). tap: presses OK in com.android.vpndialogs through uiautomator.
# Not run on a phone yet. Changes no CA store, no YTFocus prefs. Only the rig runs it.
set -u
S=${1:-}; MODE=${2:-appops}; ADB="adb${S:+ -s $S}"; PKG=com.ytfocus.app
if [ "$MODE" = appops ]; then
  $ADB shell appops set "$PKG" ACTIVATE_VPN allow && $ADB shell appops get "$PKG" ACTIVATE_VPN
  exit $?
fi
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
$ADB shell uiautomator dump /sdcard/Download/ytf-vpn.xml >/dev/null 2>&1; $ADB pull /sdcard/Download/ytf-vpn.xml "$T/v.xml" >/dev/null 2>&1; $ADB shell rm -f /sdcard/Download/ytf-vpn.xml
C=$(python3 - "$T/v.xml" <<'PY'
import re,sys
try: x=open(sys.argv[1]).read()
except OSError: sys.exit(0)
for m in re.finditer(r'<node [^>]*>', x):
    n=m.group(0)
    if 'resource-id="android:id/button1"' in n and 'package="com.android.vpndialogs"' in n:
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            a=list(map(int,b.groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
)
[ -n "$C" ] || { echo "N/V no VPN consent dialog on screen"; exit 2; }
$ADB shell input tap $C && echo "tapped OK at $C"
