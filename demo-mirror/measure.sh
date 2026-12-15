#!/usr/bin/env bash
# Measures the emulator's real capture frame rate at several screen sizes.
# The page is served over plain HTTP on the host (no TLS, no CA work) so the only variable is rendering.
set -uo pipefail
OUT=out; mkdir -p "$OUT"
BROWSER=com.android.chrome
PORT=8080
TAG="${1:-nowindow}"
exec > >(tee "$OUT/measure-$TAG.txt") 2>&1
say(){ echo "[$(date -u +%H:%M:%S)] $*"; }

adb wait-for-device
adb shell 'echo "chrome --disable-fre --no-first-run --no-default-browser-check" > /data/local/tmp/chrome-command-line; chmod 644 /data/local/tmp/chrome-command-line' >/dev/null 2>&1
adb shell am set-debug-app --persistent $BROWSER >/dev/null 2>&1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
say "device: $(adb shell getprop ro.build.version.sdk | tr -d '\r')"

printf 'size | nb_frames | duration | fps\n' > "$OUT/fps-$TAG.md"

measure(){ # $1 = WxH  $2 = density
  local size="$1" dens="$2" f="$OUT/m-$1.mp4"
  adb shell wm size "$size"; adb shell wm density "$dens"; sleep 3
  adb shell am force-stop $BROWSER; sleep 1
  adb shell am start -a android.intent.action.VIEW -d "http://10.0.2.2:$PORT/home.html" -p $BROWSER >/dev/null 2>&1
  sleep 8
  adb shell input tap 180 700 >/dev/null 2>&1 || true
  sleep 2
  adb shell rm -f /sdcard/m.mp4
  adb shell 'screenrecord --time-limit 10 --bit-rate 4000000 /sdcard/m.mp4' &
  local rp=$!
  for i in $(seq 1 12); do
    adb shell input swipe 270 800 270 250 120 >/dev/null 2>&1
    adb shell input swipe 270 250 270 800 120 >/dev/null 2>&1
  done
  wait $rp 2>/dev/null
  sleep 2
  adb pull /sdcard/m.mp4 "$f" >/dev/null 2>&1
  local n d fps
  n=$(ffprobe -v error -select_streams v:0 -count_frames -show_entries stream=nb_read_frames -of default=nw=1:nk=1 "$f" 2>/dev/null | head -1)
  d=$(ffprobe -v error -show_entries format=duration -of default=nw=1:nk=1 "$f" 2>/dev/null | head -1)
  fps=$(python3 -c "n=float('${n:-0}'); d=float('${d:-0}'); print('%.2f' % (n/d if d else 0))")
  say "$size -> frames=$n duration=$d fps=$fps"
  printf '%s | %s | %s | %s\n' "$size" "${n:-0}" "${d:-0}" "$fps" >> "$OUT/fps-$TAG.md"
}

measure 720x1280 320
measure 540x960 240
measure 480x854 213
measure 360x640 160
cat "$OUT/fps-$TAG.md"
