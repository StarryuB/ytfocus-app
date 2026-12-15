#!/usr/bin/env bash
# Runs on the GitHub Actions host while the emulator is booted. Drives the whole demo and
# leaves screenshots + the raw recording in out/.
set -uo pipefail
OUT=out; mkdir -p "$OUT"
APK=demo/ytfocus-1.0-vc78.apk
PKG=com.ytfocus.app
BROWSER=com.android.chrome
KW=Minecraft
exec > >(tee "$OUT/log.txt") 2>&1
step(){ echo; echo "=== $* ==="; }
say(){ echo "[$(date -u +%H:%M:%S)] $*"; }

dump_ui(){ # $1 = tag
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui-$1.xml" >/dev/null 2>&1
  adb shell rm -f /sdcard/ui.xml
  python3 - "$OUT/ui-$1.xml" <<'PY'
import re,sys
try: x=open(sys.argv[1],encoding='utf-8',errors='replace').read()
except OSError: print("  (no dump)"); raise SystemExit
seen=[]
for m in re.finditer(r'<node [^>]*?>', x):
    n=m.group(0)
    for attr in ('text','content-desc'):
        v=re.search(attr+r'="([^"]*)"',n)
        if v and v.group(1).strip() and v.group(1).strip() not in seen:
            seen.append(v.group(1).strip())
print("  texts:", " | ".join(seen[:60]))
PY
}

tap_text(){ # $1 = regex; taps the centre of the first matching node
  local pat="$1" xy
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui-tap.xml" >/dev/null 2>&1
  adb shell rm -f /sdcard/ui.xml
  xy=$(python3 - "$OUT/ui-tap.xml" "$pat" <<'PY'
import re,sys
pat=sys.argv[2]
try: x=open(sys.argv[1],encoding='utf-8',errors='replace').read()
except OSError: raise SystemExit
rx=re.compile(pat,re.I)
for m in re.finditer(r'<node [^>]*?>', x):
    n=m.group(0)
    for attr in ('text','content-desc'):
        v=re.search(attr+r'="([^"]*)"',n)
        if v and v.group(1).strip() and rx.search(v.group(1).strip()):
            b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
            if b:
                a=list(map(int,b.groups()))
                print((a[0]+a[2])//2,(a[1]+a[3])//2); raise SystemExit
PY
)
  if [ -z "$xy" ]; then say "tap: no node matching /$pat/"; return 1; fi
  say "tap /$pat/ at $xy"; adb shell input tap $xy; return 0
}

shot(){ adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null; say "shot $1 ($(stat -c%s "$OUT/$1.png" 2>/dev/null) B)"; }

step "0. settle"
sleep 20
adb wait-for-device
adb shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus' | head -2

step "1. screen: 720x1280 @ 320dpi"
adb shell wm size 720x1280
adb shell wm density 320
adb shell settings put system font_scale 1.0
sleep 4
adb shell wm size; adb shell wm density

step "2. root, writable system (a reboot is needed once), hosts + DNAT"
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
say "remount: $(adb remount 2>&1 | tail -1)"
adb reboot; sleep 8; adb wait-for-device
for i in $(seq 1 60); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 5
done
say "rebooted: $(adb shell getprop sys.boot_completed | tr -d '\r')"
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
say "remount after reboot: $(adb remount 2>&1 | tail -1)"
adb shell 'echo test > /system/etc/security/cacerts/.wtest && echo "system writable" && rm -f /system/etc/security/cacerts/.wtest' 2>&1 | tail -2
adb shell wm size 720x1280; adb shell wm density 320; adb shell settings put system font_scale 1.0
adb shell settings put global captive_portal_mode 0
adb shell settings put global captive_portal_detection_enabled 0
printf '10.0.2.2 youtube.com\n10.0.2.2 m.youtube.com\n10.0.2.2 www.youtube.com\n10.0.2.2 i.ytimg.com\n' > "$OUT/hosts"
adb push "$OUT/hosts" /data/local/tmp/hosts >/dev/null
adb shell 'mount --bind /data/local/tmp/hosts /system/etc/hosts 2>&1; echo "--- hosts:"; cat /system/etc/hosts | head -2'
adb shell 'iptables -t nat -F OUTPUT 2>/dev/null; iptables -t nat -A OUTPUT -p tcp --dport 443 -j DNAT --to-destination 10.0.2.2:443; iptables -t nat -L OUTPUT -n 2>&1 | tail -2'

step "3. install YTFocus (debug build) + VPN consent"
adb install -r -g "$APK" 2>&1 | tail -2
adb shell dumpsys package $PKG | grep -E 'versionCode|versionName|targetSdk' | head -3
adb shell appops set $PKG ACTIVATE_VPN allow && say "ACTIVATE_VPN allowed"

step "4. first run: walk the setup wizard (Allow -> Skip cert -> Turn on -> Finish)"
adb shell am start -W -n $PKG/.MainActivity 2>&1 | tail -1
sleep 8; shot app-first; dump_ui first
for i in $(seq 1 14); do
  if tap_text '^(Allow|Not now|Skip for now.*|Skip|Turn on|Turn on the filter|Finish|Continue|Got it|OK)$'; then sleep 4; else break; fi
done
say "wizard done, tun count: $(adb shell 'ip -o link show 2>/dev/null | grep -ci tun')"
if [ "$(adb shell 'ip -o link show 2>/dev/null | grep -ci tun' | tr -d '\r')" = "0" ]; then
  say "no tun yet: one more attempt from the app"
  adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 4
  tap_text '^(Turn on|Turn on the filter|Allow|OK)$' || true
  sleep 8
  say "tun count now: $(adb shell 'ip -o link show 2>/dev/null | grep -ci tun')"
fi
sleep 4; shot app-after-wizard; dump_ui wizard
say "tun interfaces: $(adb shell 'ip -o link show 2>/dev/null | grep -ci tun')"

step "5. trust stores: the app's own CA + the mirror CA go into the user store"
adb shell 'ls -l /data/data/com.ytfocus.app/files/ca/' 2>&1 | head -5
adb exec-out cat /data/data/com.ytfocus.app/files/ca/cert.der > "$OUT/ytfocus-ca.der" 2>/dev/null
if [ -s "$OUT/ytfocus-ca.der" ]; then
  openssl x509 -inform der -in "$OUT/ytfocus-ca.der" -out "$OUT/ytfocus-ca.pem" 2>/dev/null
  say "app CA: $(openssl x509 -in "$OUT/ytfocus-ca.pem" -noout -subject 2>&1)"
else
  say "NO app CA file"; fi
adb shell 'mkdir -p /data/misc/user/0/cacerts-added'
for pem in "$OUT/ytfocus-ca.pem" demo-mirror/certs/ca.pem; do
  [ -s "$pem" ] || continue
  H=$(openssl x509 -in "$pem" -noout -subject_hash_old 2>/dev/null | head -1)
  [ -n "$H" ] || continue
  adb push "$pem" "/data/misc/user/0/cacerts-added/$H.0" >/dev/null 2>&1
  say "installed $(basename "$pem") as $H.0"
done
adb shell 'chmod 644 /data/misc/user/0/cacerts-added/*.0; chown system:system /data/misc/user/0/cacerts-added/*.0; restorecon -R /data/misc/user/0/cacerts-added 2>/dev/null; ls -lZ /data/misc/user/0/cacerts-added/' 2>&1 | tail -5

# the same two CAs into the SYSTEM store: the app's own upstream connection uses the platform
# trust manager, which does not read the user store
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
for pem in "$OUT/ytfocus-ca.pem" demo-mirror/certs/ca.pem; do
  [ -s "$pem" ] || continue
  H=$(openssl x509 -in "$pem" -noout -subject_hash_old 2>/dev/null | head -1)
  [ -n "$H" ] || continue
  adb push "$pem" "/system/etc/security/cacerts/$H.0" 2>&1 | tail -1
  adb shell "chmod 644 /system/etc/security/cacerts/$H.0; chown root:root /system/etc/security/cacerts/$H.0; restorecon /system/etc/security/cacerts/$H.0 2>/dev/null"
done
adb shell 'ls -l /system/etc/security/cacerts/ | tail -4' 2>&1

step "6. seed the demo configuration (all hide toggles off, one keyword, filter off)"
adb shell am force-stop $PKG
python3 demo-mirror/seed_prefs.py "$OUT/prefs.pb" "$KW"
UID_APP=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
say "app uid: $UID_APP"
adb push "$OUT/prefs.pb" /data/local/tmp/prefs.pb >/dev/null 2>&1
adb shell "mkdir -p /data/data/$PKG/files/datastore; cp /data/local/tmp/prefs.pb /data/data/$PKG/files/datastore/ytfocus_prefs.preferences_pb; rm -f /data/data/$PKG/files/datastore/ytfocus_prefs.preferences_pb.bak; chown $UID_APP:$UID_APP /data/data/$PKG/files/datastore/ytfocus_prefs.preferences_pb; chmod 600 /data/data/$PKG/files/datastore/ytfocus_prefs.preferences_pb; restorecon -R /data/data/$PKG/files/datastore 2>/dev/null; ls -lZ /data/data/$PKG/files/datastore/" 2>&1 | tail -3

step "7. app with the seeded config"
adb shell am start -W -n $PKG/.MainActivity 2>&1 | tail -1
sleep 6; shot app-seeded; dump_ui seeded

step "8. Chrome first run, then the mirror home page (filter off)"
adb shell pm clear $BROWSER >/dev/null 2>&1
adb shell am start -a android.intent.action.VIEW -d 'https://m.youtube.com/' -p $BROWSER 2>&1 | tail -1
sleep 14; shot chrome-1; dump_ui chrome1
for i in 1 2 3; do
  if tap_text 'Accept & continue|No thanks|Got it|Use without an account|Turn on sync|Next'; then sleep 5; else break; fi
done
sleep 3; shot chrome-2; dump_ui chrome2

step "9a. put the filter in the off state the video starts from"
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 3
tap_text 'Turn filter off' || true
sleep 5; shot pre-off; dump_ui pre-off
adb shell am start -a android.intent.action.VIEW -d 'https://m.youtube.com/' -p $BROWSER >/dev/null 2>&1
sleep 8; shot pre-home; dump_ui pre-home

step "9. RECORD"
CHROME_MAIN=com.android.chrome/com.google.android.apps.chrome.Main
tab(){ adb shell input tap "$1" 1180; }   # 90 Home, 270 Shorts in the page's own bottom bar
adb shell rm -f /sdcard/demo.mp4
adb shell 'screenrecord --time-limit 200 --bit-rate 6000000 --size 720x1280 /sdcard/demo.mp4' &
RECPID=$!
sleep 4
say "scene 1: Home, filter off"
adb shell am start -n $CHROME_MAIN >/dev/null 2>&1; sleep 4
tab 90; sleep 6
adb shell input swipe 360 950 360 520 300; sleep 2
adb shell input swipe 360 950 360 520 300; sleep 3
shot rec-1-home-off
say "scene 2: turn the filter on in the app"
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 3
tap_text 'Turn filter on' || true
sleep 7; shot rec-2-app-on; dump_ui app-on
say "scene 3: Home again, now filtered"
adb shell am start -n $CHROME_MAIN >/dev/null 2>&1; sleep 3
tab 90; sleep 7
shot rec-3-home-on
adb shell input swipe 360 950 360 520 300; sleep 2
adb shell input swipe 360 950 360 520 300; sleep 3
shot rec-3b-home-on-scrolled
say "scene 4: Shorts A, then swipe up"
tab 270; sleep 8
shot rec-4-short-a; dump_ui short-a
adb shell input swipe 360 950 360 260 220; sleep 10
shot rec-5-short-after-swipe; dump_ui short-after
say "scene 5: the app's keyword list and Filter is on"
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 3
tap_text 'Block by keyword' || true
sleep 4; shot rec-6-keywords; dump_ui keywords
adb shell input keyevent 4; sleep 3
shot rec-7-home-on; dump_ui home-on
sleep 3
say "stop recording"
adb shell 'pkill -INT screenrecord' >/dev/null 2>&1
wait $RECPID 2>/dev/null
sleep 2
adb pull /sdcard/demo.mp4 "$OUT/demo-raw.mp4" >/dev/null 2>&1 && say "demo-raw.mp4 $(stat -c%s "$OUT/demo-raw.mp4") bytes" || say "NO mp4"

step "10. evidence: logcat + mirror log"
adb shell 'logcat -d 2>/dev/null | grep -iE "ytfocus|ytf" | tail -60' > "$OUT/logcat-ytfocus.txt" 2>/dev/null || true
wc -l "$OUT/logcat-ytfocus.txt"
tail -40 /tmp/mirror.log > "$OUT/mirror-requests.txt" 2>/dev/null || true

step "done"
ls -la "$OUT"
