#!/bin/bash
# RIG SCENARIOS (not yet run): filter toggle and keyword change mid-session. Run on rig-b when emulator-5554 is free.
# Pre: app has keyword "=game !nba" only (datastore p1.pb), /dev/tun exists (su 0 mknod /dev/tun c 10 200), VPN on, CA installed.
# Helpers on rig-b: /data/tmp/{cdp.js,show.js,e2e.js}. Each step prints one JSON line; expected values below.
A="adb -s emulator-5554"; PK=com.ytfocus.app
fwd(){ $A forward --remove tcp:9333 2>/dev/null; $A forward tcp:9333 localabstract:chrome_devtools_remote; }
tun(){ $A shell ip addr | grep -c tun; }
cdp_count(){ node /data/tmp/e2e.js "=game !nba" "${1:-python game development tutorial}" 2>&1 | tail -1 | cut -c1-200; }
ui_tap_text(){ $A shell uiautomator dump /sdcard/u.xml >/dev/null; python3 - "$1" <<'PY'
import re,sys,subprocess
x=subprocess.run(["adb","-s","emulator-5554","shell","cat","/sdcard/u.xml"],capture_output=True,text=True).stdout
m=re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%re.escape(sys.argv[1]),x)
if not m: print("NOTFOUND",sys.argv[1]); sys.exit(1)
a=list(map(int,m.groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2)
PY
}
# --- S1: filter toggle mid-session -------------------------------------------------------------
# E1 expected: ON  -> cards>=15, hidden>=1, mismatches=0, injectedStyle=1
#              OFF -> tun=0; after reload hidden=0, injectedStyle=0 (page unfiltered, app does not crash)
#              ON again -> same as first ON (hidden>=1), no crash, pid alive
s1(){
 $A shell am start -n $PK/.MainActivity >/dev/null; sleep 3; echo "S1 on: tun=$(tun)"; fwd; cdp_count
 xy=$(ui_tap_text "Turn filter off") && $A shell input tap $xy; sleep 5; echo "S1 off: tun=$(tun) pid=$($A shell pidof $PK)"
 $A shell am start -n org.cromite.cromite/org.chromium.chrome.browser.ChromeTabbedActivity >/dev/null; sleep 2; fwd; cdp_count   # expect hidden=0 injectedStyle=0
 $A shell am start -n $PK/.MainActivity >/dev/null; sleep 3
 xy=$(ui_tap_text "Turn filter on") && $A shell input tap $xy; sleep 6; echo "S1 on again: tun=$(tun) pid=$($A shell pidof $PK)"
 $A shell am start -n org.cromite.cromite/org.chromium.chrome.browser.ChromeTabbedActivity >/dev/null; sleep 2; fwd; cdp_count
}
# --- S2: add keyword mid-session (watch page open, then keyword added in the app UI) -------------
# Step: open a watch page, note related cards (hidden count N0). Switch to app, Block by keyword -> add "tutorial", back to Cromite.
# E2 expected (to be MEASURED, current design bakes config into the page at load): same page without reload: N0 unchanged (stale);
#              reload: hidden > N0 and mismatch=0 against oracle with ["=game !nba","tutorial"]; app does not crash.
# Record explicitly whether YouTube SPA navigation (tap a related video) picks up the new keyword (JsonFilter on next /next request: expected yes).
# Command sketch (UI path may need coordinate adjust per screen): am start app -> tap "Block by keyword" -> tap text field -> input text 'tutorial' -> back.
# --- S3: remove keyword mid-session: reverse of S2; expect hidden count falls to the "=game !nba" baseline after reload.
echo "scenarios defined: s1; S2/S3 are manual-assisted (see comments)"
