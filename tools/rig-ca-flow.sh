#!/bin/sh
# Device checklist for the CA flow with a real Chrome. Needs adb, a USB-debugging device, and a DEBUGGABLE YTFocus build (release builds log no hosts: the parser then says N/V).
# Usage: tools/rig-ca-flow.sh [adb-serial] [outdir]   Does not touch other apps' data, the system CA store, or YTFocus prefs. Steps 3 and 5 are done by a person on the phone.
set -u
S=${1:-}; OUT=${2:-/tmp/rig-ca-flow}; ADB="adb${S:+ -s $S}"; D=$(dirname "$0"); mkdir -p "$OUT"
PKG=com.ytfocus.app; BROWSER=${BROWSER:-com.android.chrome}
say() { printf '\n== %s\n' "$*"; }
say "0. device"; $ADB shell getprop ro.build.version.release; $ADB shell getprop ro.product.model
$ADB shell pm list packages | grep -q "$PKG" || { echo "FAIL $PKG not installed"; exit 1; }
$ADB shell pm list packages | grep -q "$BROWSER" || { echo "FAIL $BROWSER not installed (BROWSER=org.cromite.cromite for Cromite)"; exit 1; }
$ADB shell "run-as $PKG true" >/dev/null 2>&1 && echo "debuggable build: yes" || echo "debuggable build: NOT confirmed (run-as refused); host log lines may be absent"
say "1. clear log, start the app"
$ADB logcat -c; $ADB shell am start -n "$PKG/.MainActivity" >/dev/null; sleep 3
say "2. wizard: is the CA found now? (logs isCaInstalled)"; $ADB logcat -d -s YTF-CA | tail -3
say "3. PERSON: Settings > Security > Encryption & credentials > Install a certificate > CA certificate, pick the file the app saved in Downloads (name starts with the CA prefix), confirm the warning, enter the PIN."
$ADB shell am start -a android.settings.SECURITY_SETTINGS >/dev/null
printf 'press Enter when the CA is installed (or Enter to skip if already installed) '; read _x
say "4. back to the app, start the filter"; $ADB shell am start -n "$PKG/.MainActivity" >/dev/null; sleep 2
say "5. PERSON: tap Start, accept the VPN dialog once"; printf 'press Enter when the app says running '; read _x
say "6. open m.youtube.com in $BROWSER"
$ADB shell am force-stop "$BROWSER"; $ADB shell am start -a android.intent.action.VIEW -d https://m.youtube.com/ -p "$BROWSER" >/dev/null
sleep 15
$ADB exec-out screencap -p > "$OUT/chrome.png" 2>/dev/null && echo "screenshot: $OUT/chrome.png (look for an interstitial 'Your connection is not private' = FAIL)"
say "7. log and verdict"
$ADB logcat -d -v threadtime > "$OUT/logcat.txt"
python3 "$D/rig-ca-flow-parse.py" "$OUT/logcat.txt"; RC=$?
echo "exit=$RC (0 all PASS, 1 any FAIL, 2 some N/V). Not verified by this script: the padlock itself, other Android versions, other browsers."
exit $RC
