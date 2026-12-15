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
adb shell wm size 540x960
adb shell wm density 240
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
adb shell wm size 540x960; adb shell wm density 240; adb shell settings put system font_scale 1.0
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

step "4. skip the wizard (setup marked done) and seed the demo configuration"
python3 demo-mirror/seed_prefs.py "$OUT/prefs.pb" "$KW"
adb push "$OUT/prefs.pb" /data/local/tmp/prefs.pb >/dev/null 2>&1
cat > "$OUT/ytf_setup.xml" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><boolean name="done" value="true" /></map>
XML
adb push "$OUT/ytf_setup.xml" /data/local/tmp/ytf_setup.xml >/dev/null 2>&1
UID_APP=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
say "app uid: $UID_APP"
adb shell "mkdir -p /data/data/$PKG/files/datastore /data/data/$PKG/shared_prefs"
adb shell "cp /data/local/tmp/prefs.pb /data/data/$PKG/files/datastore/ytfocus_prefs.preferences_pb; rm -f /data/data/$PKG/files/datastore/ytfocus_prefs.preferences_pb.bak"
adb shell "cp /data/local/tmp/ytf_setup.xml /data/data/$PKG/shared_prefs/ytf_setup.xml"
adb shell "chown -R $UID_APP:$UID_APP /data/data/$PKG/files/datastore /data/data/$PKG/shared_prefs; chmod 600 /data/data/$PKG/files/datastore/ytfocus_prefs.preferences_pb; chmod 660 /data/data/$PKG/shared_prefs/ytf_setup.xml; restorecon -R /data/data/$PKG/files /data/data/$PKG/shared_prefs 2>/dev/null; ls -lZ /data/data/$PKG/files/datastore/ /data/data/$PKG/shared_prefs/" 2>&1 | tail -4
adb shell am start -W -n $PKG/.MainActivity 2>&1 | tail -1
sleep 8; shot app-home; dump_ui home

step "4b. turn the filter on once so the app generates its CA"
tap_text 'Turn filter on' || true
sleep 10
say "tun count: $(adb shell 'ip -o link show 2>/dev/null | grep -ci tun')"
shot app-once; dump_ui once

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

step "6. restart the app so it reads the new trust store, and leave the filter off"
adb shell am force-stop $PKG; sleep 3
adb shell am start -W -n $PKG/.MainActivity 2>&1 | tail -1
sleep 7; shot app-restarted; dump_ui restarted
tap_text 'Turn filter off' || true
sleep 5; shot app-off; dump_ui off

step "7. app with the seeded config"
adb shell am start -W -n $PKG/.MainActivity 2>&1 | tail -1
sleep 6; shot app-seeded; dump_ui seeded

step "7b. switch Chrome's first-run screens off and settle it on the mirror page"
adb shell am force-stop $BROWSER
adb shell 'echo "chrome --disable-fre --no-first-run --no-default-browser-check" > /data/local/tmp/chrome-command-line; chmod 644 /data/local/tmp/chrome-command-line; cat /data/local/tmp/chrome-command-line'
adb shell am set-debug-app --persistent $BROWSER
adb shell pm clear $BROWSER >/dev/null 2>&1
dismiss(){ for i in 1 2 3 4; do tap_text '^(Accept & continue|No thanks|Continue|Got it|Turn on sync|Next|Use without an account)$' || return 0; sleep 3; done; }
open_home(){ adb shell am start -a android.intent.action.VIEW -d 'https://m.youtube.com/' -p $BROWSER >/dev/null 2>&1; sleep 8; dismiss; sleep 2; }
open_home
for i in 1 2 3 4 5 6; do
  dump_ui ready >/dev/null
  if grep -q 'Relaxing Piano' "$OUT/ui-ready.xml" 2>/dev/null; then say "mirror home is on screen (attempt $i)"; break; fi
  say "home not on screen yet (attempt $i), retry"
  open_home
done
grep -o 'Relaxing Piano[^<"]*' "$OUT/ui-ready.xml" 2>/dev/null | head -1
shot chrome-ready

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
SIZE_LINE=$(adb shell wm size | tr -d '\r' | grep -m1 'x' | awk '{print $NF}')
SW=$(echo "$SIZE_LINE" | cut -dx -f1); SH=$(echo "$SIZE_LINE" | cut -dx -f2)
[ -n "${SW:-}" ] && [ -n "${SH:-}" ] || { SW=540; SH=960; }
say "gesture grid: ${SW}x${SH}"
open_home(){ adb shell am start -a android.intent.action.VIEW -d 'https://m.youtube.com/' -p $BROWSER >/dev/null 2>&1; }
open_short(){ adb shell am start -a android.intent.action.VIEW -d "https://m.youtube.com/shorts/$1" -p $BROWSER >/dev/null 2>&1; }
chrome_foreground(){ local f; f=$(adb shell dumpsys window 2>/dev/null | grep -m1 -E 'mCurrentFocus|mFocusedApp'); say "focus: $f"; case "$f" in *com.android.chrome*) return 0;; *) say "ERROR: Chrome is not in front"; return 1;; esac; }
changed(){ # $1 = md5 before; 0 when the screen changed
  local after; after=$(adb exec-out screencap -p | md5sum | cut -d' ' -f1)
  [ "$after" != "$1" ]
}
dismiss
adb shell rm -f /sdcard/demo.mp4
adb shell 'screenrecord --time-limit 175 --bit-rate 6000000 /sdcard/demo.mp4' > "$OUT/screenrecord.log" 2>&1 &
RECPID=$!
sleep 5
say "screenrecord started on $(adb shell wm size | tr -d '\r' | tail -1)"
say "scene 1: filter OFF, Home, scrolled through"
open_home; sleep 8; chrome_foreground || exit 1
shot m-home-off-start
adb shell input swipe $((SW/2)) $((SH*80/100)) $((SW/2)) $((SH*40/100)) 800; sleep 4
adb shell input swipe $((SW/2)) $((SH*80/100)) $((SW/2)) $((SH*40/100)) 800; sleep 4
adb shell input swipe $((SW/2)) $((SH*80/100)) $((SW/2)) $((SH*40/100)) 800; sleep 4
shot m-home-off-end
say "scene 2: filter OFF, Shorts A -> B -> C -> D"
open_short A; sleep 9; chrome_foreground || exit 1
shot m-shorts-off-start
adb shell input swipe $((SW/2)) $((SH*83/100)) $((SW/2)) $((SH*31/100)) 800; sleep 6
adb shell input swipe $((SW/2)) $((SH*83/100)) $((SW/2)) $((SH*31/100)) 800; sleep 6
adb shell input swipe $((SW/2)) $((SH*83/100)) $((SW/2)) $((SH*31/100)) 800; sleep 6
shot m-shorts-off-end
say "scene 3: the app, filter off"
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 4
shot m-app-off
say "scene 4: turn the filter on"
tap_text 'Turn filter on' || true
sleep 8
shot m-app-on
say "scene 5: filter ON, Home"
adb shell am start -n $CHROME_MAIN >/dev/null 2>&1; sleep 3
open_home; sleep 9; chrome_foreground || exit 1
shot m-home-on-start
adb shell input swipe $((SW/2)) $((SH*80/100)) $((SW/2)) $((SH*40/100)) 800; sleep 4
adb shell input swipe $((SW/2)) $((SH*80/100)) $((SW/2)) $((SH*40/100)) 800; sleep 4
shot m-home-on-end
say "scene 6: filter ON, Shorts A -> one swipe -> D"
open_short A; sleep 9; chrome_foreground || exit 1
shot m-shorts-on-start
swipe_up(){ # swipe inside the page; it must change the screen AND keep Chrome in front
  local before after i
  before=$(adb exec-out screencap -p | md5sum | cut -d' ' -f1)
  for i in 1 2 3; do
    adb shell input swipe $((SW/2)) $((SH*83/100)) $((SW/2)) $((SH*31/100)) 220
    sleep 3
    after=$(adb exec-out screencap -p | md5sum | cut -d' ' -f1)
    if [ "$before" != "$after" ]; then
      say "swipe changed the screen (try $i)"
      chrome_foreground || return 1
      return 0
    fi
    say "swipe did not change the screen, retry $i"
  done
  say "ERROR: the swipe never changed the screen"
  return 1
}
swipe_up || { say "ERROR: short D not reached"; exit 1; }
sleep 8
shot m-shorts-on-end
say "scene 7: the app's keyword list and Filter is on"
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 4
tap_text 'Block by keyword' || true
sleep 4
shot m-app-final-start
adb shell input keyevent 4; sleep 4
shot m-app-final-end
sleep 3
say "stop recording"
adb shell 'pkill -INT screenrecord' >/dev/null 2>&1
wait $RECPID 2>/dev/null
for i in $(seq 1 20); do
  [ -z "$(adb shell pidof screenrecord 2>/dev/null | tr -d '\r')" ] && break
  sleep 2
done
sleep 2
tail -5 "$OUT/screenrecord.log" 2>/dev/null
adb shell 'ls -l /sdcard/demo.mp4' 2>&1 | tail -1
adb pull /sdcard/demo.mp4 "$OUT/demo-raw.mp4" >/dev/null 2>&1
ls -l "$OUT/demo-raw.mp4" 2>&1 | tail -1
ffprobe -v error -select_streams v:0 -show_entries stream=r_frame_rate,nb_frames -show_entries format=duration -of default=nw=1 "$OUT/demo-raw.mp4" 2>&1 | head -6

step "10. evidence: logcat + mirror log"
adb shell 'logcat -d 2>/dev/null | grep -iE "ytfocus|ytf" | tail -60' > "$OUT/logcat-ytfocus.txt" 2>/dev/null || true
wc -l "$OUT/logcat-ytfocus.txt"
tail -40 /tmp/mirror.log > "$OUT/mirror-requests.txt" 2>/dev/null || true

step "done"
ls -la "$OUT"
