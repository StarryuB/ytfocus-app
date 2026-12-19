#!/usr/bin/env bash
# Runs on the GitHub Actions host while the emulator is booted. Writes everything to out/.
# Real Chrome (com.android.chrome) against the debug APK built from this branch's HEAD.
set -uo pipefail
OUT=out; mkdir -p "$OUT"
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.ytfocus.app
BROWSER=com.android.chrome
HOME_URL='https://m.youtube.com/'
SEARCH_URL='https://m.youtube.com/results?search_query=music'
SHORTS_URL='https://m.youtube.com/shorts/'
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
print("  texts:", " | ".join(seen[:40]))
PY
}

tap_text(){ # $1 = regex
  local pat="$1" xy
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui-tap.xml" >/dev/null 2>&1
  adb shell rm -f /sdcard/ui.xml
  xy=$(python3 - "$OUT/ui-tap.xml" "$pat" <<'PY'
import re,sys
pat=sys.argv[2]
try: x=open(sys.argv[1],encoding='utf-8',errors='replace').read()
except OSError: raise SystemExit
rx=re.compile(pat)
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

shot(){ adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null; say "screenshot $1.png ($(stat -c%s "$OUT/$1.png" 2>/dev/null) bytes)"; }

focused(){ adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | tr -d '\r'; }

clear_anr(){ # a launcher ANR dialog sits over everything and eats every tap
  say "clearing a launcher ANR"
  adb shell am force-stop com.google.android.apps.nexuslauncher >/dev/null 2>&1
  adb shell input keyevent 3 >/dev/null 2>&1
  sleep 4
}

walk(){ # $1 tag, $2 stop regex, $3 taps regex
  local tag="$1" stop="$2" taps="$3" i
  for i in 1 2 3 4 5 6 7; do
    dump_ui "$tag-$i"
    if grep -q "isn.t responding" "$OUT/ui-$tag-$i.xml" 2>/dev/null; then clear_anr; continue; fi
    if python3 - "$OUT/ui-$tag-$i.xml" "$stop" <<'PY'
import re,sys
rx=re.compile(sys.argv[2],re.I)
try: x=open(sys.argv[1],encoding='utf-8',errors='replace').read()
except OSError: raise SystemExit(1)
sys.exit(0 if rx.search(x) else 1)
PY
    then say "$tag: stop condition met at pass $i"; return 0; fi
    tap_text "$taps" || { say "$tag: nothing to tap at pass $i"; sleep 2; }
    sleep 4
  done
}

probe(){ # $1 = tag
  adb forward --remove tcp:9222 >/dev/null 2>&1
  adb forward tcp:9222 localabstract:chrome_devtools_remote >/dev/null 2>&1
  if python3 tools/emu_probe.py "$1" "$OUT"; then say "probe $1: devtools ok"; else say "probe $1: DEVTOOLS FAILED"; fi
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui-$1.xml" >/dev/null 2>&1
  adb shell rm -f /sdcard/ui.xml
  python3 - "$OUT/ui-$1.xml" "$1" <<'PY'
import re,sys
try: x=open(sys.argv[1],encoding='utf-8',errors='replace').read()
except OSError: print("  a11y: no dump"); raise SystemExit
descs=re.findall(r'content-desc="([^"]*)"',x)
cards=[d for d in descs if re.search(r'\d[\d.,]*\s*(views|view|N lượt xem|visualiz)',d,re.I)]
errs=[d for d in descs if re.search(r"can.t be reached|could not be found|ERR_|not a bot|unusual traffic",d,re.I)]
print("  a11y: nodes=%d card_like=%d errors=%d" % (len(descs),len(cards),len(errs)))
for d in errs[:3]: print("  a11y error:", d[:140])
PY
}

wait_ready(){
  local i
  for i in $(seq 1 40); do
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && adb shell echo ok >/dev/null 2>&1; then
      say "boot_completed after ${i}0s"
      adb shell input keyevent 3 >/dev/null 2>&1
      adb shell settings put global anr_show_background 0 >/dev/null 2>&1
      sleep 30
      say "focus: $(focused)"
      return 0
    fi
    sleep 10
  done
  say "system never answered"
  return 1
}

root_ok(){
  adb root >/dev/null 2>&1; sleep 5; adb wait-for-device
  if [ "$(adb shell id 2>/dev/null | grep -c 'uid=0')" != "1" ]; then
    adb root >/dev/null 2>&1; sleep 6; adb wait-for-device
  fi
  say "adb shell id: $(adb shell id 2>/dev/null | tr -d '\r')"
}

filter_state(){
  local u t
  u=$(adb shell pm list packages -U | grep "package:$BROWSER " | grep -o 'uid:[0-9]*' | cut -d: -f2)
  t=$(adb shell 'ip -o link show 2>/dev/null | grep -cE ": tun[0-9]+:"')
  say "tun=$t chrome_uid=${u:-?} chrome_rules=$(adb shell "ip rule show | grep -c \"uidrange ${u:-0}-${u:-0}\"")"
  [ "$t" != "0" ]
}

filter_toggle(){ # $1 = on|off
  local want="$1" i
  for i in 1 2 3; do adb shell input keyevent 4 >/dev/null 2>&1; sleep 1; done
  adb shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1
  sleep 5
  dump_ui "home-$want"
  if [ "$want" = "on" ]; then
    tap_text 'Turn filter on' && { sleep 4; tap_text '^OK$|^Allow$'; sleep 12; }
    if ! filter_state; then
      say "filter still down, trying once more"
      tap_text 'Turn filter on' && { sleep 4; tap_text '^OK$|^Allow$'; sleep 12; }
    fi
  else
    tap_text 'Turn filter off' && { sleep 12; }
  fi
  filter_state
}

app_setup(){ # walk the wizard to its end, filter ON at the end
  adb shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1
  sleep 8
  local i
  for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
    dump_ui "setup-$i"
    if grep -q "isn.t responding" "$OUT/ui-setup-$i.xml" 2>/dev/null; then
      clear_anr
      adb shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1
      sleep 8
      continue
    fi
    if grep -qE "Pixel Launcher|Voice search" "$OUT/ui-setup-$i.xml" 2>/dev/null; then
      say "setup: the launcher is in front, bringing $PKG back"
      adb shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1
      sleep 8
      continue
    fi
    tap_text '^Not now$' && { sleep 3; continue; }
    tap_text '^Skip for now' && { sleep 3; continue; }
    tap_text '^Turn on$' && { sleep 5; tap_text '^OK$' ; sleep 8; continue; }
    tap_text '^Allow$' && { sleep 3; continue; }
    tap_text '^Continue$' && { sleep 3; continue; }
    tap_text '^Done$' && { sleep 3; continue; }
    tap_text '^Open settings$' && { sleep 4; adb shell input keyevent 4; sleep 2; continue; }
    if tap_text 'Turn filter off'; then sleep 3; continue; fi
    say "setup: nothing matched at pass $i"
    break
  done
  adb shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1
  sleep 5
  dump_ui app-home
  tap_text 'Turn filter on' && { sleep 4; tap_text '^OK$|^Allow$'; sleep 12; }
  filter_state
}

block_toggle(){ # $1 = row label, $2 = off|on
  local label="$1" want="$2" out i
  for i in 1 2 3; do adb shell input keyevent 4 >/dev/null 2>&1; sleep 1; done
  adb shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1
  sleep 5
  tap_text 'Hide page elements' || { say "block_toggle: no 'Hide page elements' row"; return 1; }
  sleep 4
  i=0
  while [ $i -lt 6 ]; do
    dump_ui "blocks-$i"
    out=$(python3 tools/emu_toggle.py "$OUT/ui-blocks-$i.xml" "$label" "$want")
    say "toggle probe $i: $(echo "$out" | tr '\n' ' ')"
    case "$out" in
      *OK*) adb shell input keyevent 4; sleep 3; return 0;;
      *TAP*) adb shell input tap $(echo "$out" | sed -n 's/.*TAP //p'); sleep 3;;
      *NOTFOUND*) adb shell input swipe 540 1700 540 900 300; sleep 2;;
      *) return 1;;
    esac
    i=$((i+1))
  done
  return 1
}

type_keyword(){ # $1 = the word; opens Block by keyword, taps the field, types, comes back
  local word="$1" xy
  for i in 1 2 3; do adb shell input keyevent 4 >/dev/null 2>&1; sleep 1; done
  adb shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1
  sleep 5
  tap_text 'Block by keyword' || { say "type_keyword: no 'Block by keyword' row"; return 1; }
  sleep 4
  dump_ui kw-page
  xy=$(python3 - "$OUT/ui-kw-page.xml" <<'PY'
import re,sys
x=open(sys.argv[1],encoding='utf-8',errors='replace').read()
for m in re.finditer(r'<node [^>]*?>', x):
    n=m.group(0)
    c=re.search(r'class="([^"]*)"',n)
    if c and 'EditText' in c.group(1):
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        if b:
            a=list(map(int,b.groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
)
  if [ -z "$xy" ]; then say "type_keyword: no text field"; return 1; fi
  adb shell input tap $xy; sleep 2
  adb shell input keyevent 123 >/dev/null 2>&1   # move to end of the box
  adb shell input keyevent 66 >/dev/null 2>&1    # newline, so the new word is its own line
  adb shell input text "$word"; sleep 3
  dump_ui kw-typed
  adb shell input keyevent 4; sleep 2; adb shell input keyevent 4; sleep 3
  return 0
}

chrome_open(){ # $1 = tag, $2 = url, $3 = clear|keep, $4 = extra wait seconds
  [ "${3:-keep}" = "clear" ] && adb shell pm clear $BROWSER >/dev/null 2>&1
  adb shell am start -a android.intent.action.VIEW -d "$2" -p $BROWSER >/dev/null 2>&1
  sleep 14
  walk "chrome-$1" '(?s)(?!.*Welcome to Chrome).*youtube\.com' '^Wait$|Use without an account|No thanks|Accept & continue|Got it|Not now|Dismiss|Turn on sync'
  sleep "${4:-6}"
  shot "$1"
  probe "$1"
}

short_id(){ jq -r '.probe.href // ""' "$OUT/probe-$1.json" 2>/dev/null | sed -n 's#.*/shorts/\([A-Za-z0-9_-]*\).*#\1#p'; }
short_title(){ jq -r '.probe.shortsTitle // ""' "$OUT/probe-$1.json" 2>/dev/null; }

step "0. device"
adb wait-for-device
wait_ready
adb devices -l
say "android $(adb shell getprop ro.build.version.release) sdk $(adb shell getprop ro.build.version.sdk) abi $(adb shell getprop ro.product.cpu.abi)"
adb shell pm list packages | grep -Ei 'chrome|webview' || echo "  none matched"
say "chrome: $(adb shell dumpsys package $BROWSER | grep -m1 versionName)"
say "system private_dns_mode: $(adb shell settings get global private_dns_mode)"
say "head: $(git rev-parse HEAD 2>/dev/null)"
say "head subject: $(git log -1 --pretty=%s 2>/dev/null)"

step "1. install the debug APK"
sha256sum "$APK"
adb install -r -g "$APK" 2>&1 | tail -2
adb shell dumpsys package $PKG | grep -E 'versionCode|versionName' | head -2
sleep 10

step "2. first launch writes the CA; wizard; filter ON; CA into the user store"
adb shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1
sleep 12
adb shell am force-stop $PKG
adb shell appops set $PKG ACTIVATE_VPN allow
app_setup
shot app-home-after-setup
root_ok
CAFILE=$(adb shell "ls /data/data/$PKG/files/ca/cert.der 2>/dev/null" | tr -d '\r' | head -1)
[ -z "$CAFILE" ] && CAFILE=$(adb shell "ls /data/data/$PKG/files/ca/*.pem 2>/dev/null" | tr -d '\r' | head -1)
say "CA file: ${CAFILE:-none}"
if [ -n "$CAFILE" ]; then
  adb pull "$CAFILE" "$OUT/ytfocus-ca.raw" >/dev/null 2>&1
  if openssl x509 -inform PEM -in "$OUT/ytfocus-ca.raw" -out "$OUT/ytfocus-ca.pem" -noout 2>/dev/null; then say "CA was PEM"
  else openssl x509 -inform DER -in "$OUT/ytfocus-ca.raw" -out "$OUT/ytfocus-ca.pem" 2>/dev/null && say "CA was DER, converted"; fi
  openssl x509 -inform PEM -in "$OUT/ytfocus-ca.pem" -noout -subject 2>&1 | head -2
  HASH=$(openssl x509 -inform PEM -subject_hash_old -in "$OUT/ytfocus-ca.pem" 2>/dev/null | head -1)
  adb shell 'mkdir -p /data/misc/user/0/cacerts-added'
  adb push "$OUT/ytfocus-ca.pem" "/data/misc/user/0/cacerts-added/$HASH.0" 2>&1 | tail -1
  adb shell "chmod 644 /data/misc/user/0/cacerts-added/$HASH.0; chown system:system /data/misc/user/0/cacerts-added/$HASH.0" 2>&1 | tail -1
else
  say "NO CA FILE: Chrome will not trust the proxy"
fi

step "3. off-1: filter off, Chrome cleared, m.youtube.com"
filter_toggle off || say "no 'Turn filter off' button"
chrome_open off-home "$HOME_URL" clear

step "4. on-1: filter ON, default settings (hideHome on, hideHeader on) — Q1"
filter_toggle on
if filter_state; then
  chrome_open on-home "$HOME_URL" clear 12
else
  say "FILTER DID NOT COME UP: on-1 not measured"
fi

step "4b. hideHome off, so the header renders — Q2 (Sign in) screenshot and live CSS rules"
block_toggle "Hide home feed" off || say "could not flip the hideHome toggle"
chrome_open on-home-header "$HOME_URL" keep 12

step "5. search page with no keyword — the before count for Q3"
chrome_open on-search "$SEARCH_URL" keep

step "6. add the keyword official and count again — Q3"
type_keyword "official" || say "could not type the keyword"
chrome_open on-search-kw "$SEARCH_URL" keep

step "7. shorts: hideShorts off, read the first Short, block a word from its own title — Q4"
block_toggle "Hide Shorts" off || say "could not flip the hideShorts toggle"
chrome_open on-shorts-1 "$SHORTS_URL" keep 10
X=$(short_id on-shorts-1)
XT=$(short_title on-shorts-1)
say "short id=[$X] title=[$XT]"
if [ -n "$X" ]; then
  WORD=$(python3 - "$XT" <<'PY2'
import re,sys
t=sys.argv[1] if len(sys.argv)>1 else ''
stop={'official','video','shorts','youtube','music','lyrics','with','this','that','from','your','have','when','they','what','been','were','will','just','more','than','then','some','very'}
words=[w.lower() for w in re.findall(r"[A-Za-z][A-Za-z'-]{4,}", t)]
words=[w for w in words if w not in stop]
print(max(words,key=len) if words else 'comedy')
PY2
)
  say "keyword from the Short's title: [$WORD]"
  type_keyword "$WORD" || say "could not type the second keyword"
  chrome_open on-shorts-blocked "https://m.youtube.com/shorts/$X" keep 12
  Y=$(short_id on-shorts-blocked)
  YT=$(short_title on-shorts-blocked)
  say "after opening the blocked Short: id=[$Y] title=[$YT] (blocked id was [$X])"
else
  say "no Short id on /shorts/ (wall or no reel): Q4 not measured"
fi

step "8. filter OFF — do the search cards come back (Q3) and does the Short stop being skipped (Q4)"
filter_toggle off || say "no 'Turn filter off' button"
chrome_open off-search-kw "$SEARCH_URL" keep
if [ -n "${X:-}" ]; then
  chrome_open off-shorts "https://m.youtube.com/shorts/$X" keep 10
  Z=$(short_id off-shorts)
  ZT=$(short_title off-shorts)
  say "with the filter off the same Short shows: id=[$Z] title=[$ZT]"
fi

step "9. logs"
adb shell 'logcat -d | grep -i ytfocus | tail -200' > "$OUT/logcat-ytfocus.txt" || true
adb shell 'logcat -d | grep -i dns' > "$OUT/dns-log.txt" || true
say "dns log lines: $(wc -l < "$OUT/dns-log.txt")"
adb shell "find /data/data/$PKG/files -maxdepth 3 -type f 2>/dev/null | head -30" > "$OUT/app-files.txt" || true
say "app files: $(tr '\n' ' ' < "$OUT/app-files.txt")"
adb shell 'logcat -d | grep -iE "filter|filters" | tail -60' > "$OUT/filter-log.txt" || true
say "filter log lines: $(wc -l < "$OUT/filter-log.txt")"
grep -iE "version|cdn|download|embed|bundled|v19|v17" "$OUT/filter-log.txt" | tail -12 || true

step "done"
ls -la "$OUT"
