#!/usr/bin/env bash
# YTFocus heap probe for the rig (lane/ytf-heap-probe). WRITTEN, NOT RUN on any device. Needs: adb with ONE device, node on the host.
# Measures the app process while N browser tabs load pages through the VPN/proxy:
#   baseline -> after each tab count (TABS) -> optional hprof at the largest count -> close tabs -> after (leak check)
# Per sample: `dumpsys meminfo` (Java/Dalvik heap, native heap, PSS), Threads from /proc/<pid>/status, fds from /proc/<pid>/fd.
# Output: $OUT/samples.jsonl, $OUT/report.md, $OUT/meminfo-*.txt, optional $OUT/peak.hprof.
# Rig: run under the rig lock and restore the VPN afterwards, e.g.  flock /tmp/rig.lock tools/heap-probe.sh ; rig_vpn_ensure.sh   (lock file and script path as the rig agent uses them; I did not read them)
# Rig rules: jobs go through the rig agent; never touch another agent's prefs/images; do NOT send any APK to anyone.
set -u
ADB=${ADB:-adb}                              # several words are fine: ADB="adb -s 127.0.0.1:5555" for the rig
PKG=${PKG:-com.ytfocus.app}                 # app id: check `adb shell pm list packages | grep ytfocus` first
BROWSER=${BROWSER:-}                          # empty: org.cromite.cromite when installed, else com.android.chrome
TABS=${TABS:-"5 10 20"}                      # tab counts to reach, in order
SETTLE=${SETTLE:-25}                         # seconds to let pages load after opening tabs
URLS=${URLS:-}                               # file with one URL per line; default list below
DUMP=${DUMP:-0}                              # 1: take an hprof at the largest tab count
OUT=${OUT:-heap-probe-out/$(date +%Y%m%d-%H%M%S)}
HERE=$(cd "$(dirname "$0")" && pwd)
PARSE="node $HERE/heap-probe-parse.js"
mkdir -p "$OUT"
A() { $ADB shell "$@" | tr -d '\r'; }

if [ -z "$BROWSER" ]; then
  if A pm list packages org.cromite.cromite | grep -q 'package:org.cromite.cromite$'; then BROWSER=org.cromite.cromite; else BROWSER=com.android.chrome; fi
fi
echo "browser=$BROWSER" >&2

DEFAULT_URLS="https://m.youtube.com/
https://m.youtube.com/feed/trending
https://m.youtube.com/results?search_query=news
https://m.youtube.com/results?search_query=music
https://m.youtube.com/results?search_query=python
https://m.youtube.com/results?search_query=cooking"
if [ -n "$URLS" ] && [ -f "$URLS" ]; then URL_LIST=$(cat "$URLS"); else URL_LIST=$DEFAULT_URLS; fi

pid() { A pidof "$PKG" | awk '{print $1}'; }
PID=$(pid)
[ -n "$PID" ] || { echo "app $PKG is not running (start the filter first); abort" >&2; exit 1; }
echo "pid=$PID pkg=$PKG out=$OUT" >&2

# heap limit of the device: dalvik.vm.heapgrowthlimit (e.g. 256m); used by the report verdict
LIMIT_RAW=$(A getprop dalvik.vm.heapgrowthlimit)
LIMIT_MIB=$(echo "$LIMIT_RAW" | sed -n 's/^\([0-9]\+\)m$/\1/p')
[ -n "$LIMIT_MIB" ] || LIMIT_MIB=$(A getprop dalvik.vm.heapsize | sed -n 's/^\([0-9]\+\)m$/\1/p')
echo "heap limit: ${LIMIT_RAW:-unknown} -> ${LIMIT_MIB:-unknown} MiB" >&2

gc() { A kill -10 "$PID" >/dev/null 2>&1; sleep 3; }   # SIGUSR1 asks ART for a GC; check with `adb logcat -d | grep -i 'concurrent\|GC'` that it ran

# threads: Threads: line of /proc/<pid>/status; fds: ls /proc/<pid>/fd. Both can be denied to the shell user on some builds:
# then fall back to run-as (debuggable builds only) and finally to "null" (the report says UNKNOWN, it does not guess).
threads() { local t; t=$(A cat /proc/$PID/status 2>/dev/null | sed -n 's/^Threads:[[:space:]]*//p'); [ -n "$t" ] || t=$(A run-as "$PKG" sh -c 'grep ^Threads: /proc/self/status' 2>/dev/null | sed 's/^Threads:[[:space:]]*//'); echo "${t:-null}"; }
fds() { local f; f=$(A ls /proc/$PID/fd 2>/dev/null | wc -l); if [ "${f:-0}" -le 0 ]; then f=$(A run-as "$PKG" sh -c 'ls /proc/self/fd' 2>/dev/null | wc -l); fi; [ "${f:-0}" -gt 0 ] && echo "$f" || echo null; }

sample() {  # phase tabs
  local phase=$1 tabs=$2 f="$OUT/meminfo-$1-$2-$(date +%H%M%S).txt"
  A dumpsys meminfo "$PKG" > "$f"
  local m; m=$($PARSE meminfo < "$f")
  local th fd; th=$(threads); fd=$(fds)
  echo "$m" | node -e 'let s="";process.stdin.on("data",d=>s+=d).on("end",()=>{const o=JSON.parse(s);o.phase=process.argv[1];o.tabs=+process.argv[2];o.ts=Date.now();o.threads=process.argv[3]==="null"?null:+process.argv[3];o.fds=process.argv[4]==="null"?null:+process.argv[4];console.log(JSON.stringify(o))})' "$phase" "$tabs" "$th" "$fd" >> "$OUT/samples.jsonl"
  echo "sample $phase tabs=$tabs threads=$th fds=$fd" >&2
}

open_tabs() {  # from-count to-count
  local from=$1 to=$2 i=$1
  while [ "$i" -lt "$to" ]; do
    local url; url=$(echo "$URL_LIST" | sed -n "$(( i % $(echo "$URL_LIST" | wc -l) + 1 ))p")
    # create_new_tab is a Chrome extra as I remember it; if tabs do not multiply, count them by hand and say so in the report
    A am start -a android.intent.action.VIEW -d "'$url#t$i'" --ez create_new_tab true -p "$BROWSER" >/dev/null
    sleep 2; i=$((i + 1))
  done
}

sample baseline 0
cur=0; last=0
for n in $TABS; do
  open_tabs "$cur" "$n"; cur=$n; last=$n
  sleep "$SETTLE"
  # 4 samples 5 s apart: heap and threads move while pages stream
  for k in 1 2 3 4; do sample "tabs" "$n"; sleep 5; done
done

if [ "$DUMP" = "1" ] && [ "$last" -gt 0 ]; then
  gc
  rem=/data/local/tmp/ytf-peak.hprof
  A am dumpheap "$PKG" "$rem" >/dev/null 2>&1
  sleep 15   # dumpheap is asynchronous; poll until the size stops growing
  prev=-1; for k in 1 2 3 4 5 6; do cur_sz=$(A stat -c %s "$rem" 2>/dev/null || echo 0); [ "$cur_sz" = "$prev" ] && break; prev=$cur_sz; sleep 5; done
  $ADB pull "$rem" "$OUT/peak.hprof" >&2 && A rm "$rem"
  if command -v hprof-conv >/dev/null 2>&1; then hprof-conv "$OUT/peak.hprof" "$OUT/peak-std.hprof" >&2; echo "converted: $OUT/peak-std.hprof (open in Android Studio profiler or MAT; dominator tree, look at byte[] and char[] by GC root)" >&2; else echo "hprof-conv not on PATH (Android SDK platform-tools/tools): the raw file is ART format; convert before MAT" >&2; fi
fi

# close the tabs: stop the browser (rig browser only), wait, GC, measure again
A am force-stop "$BROWSER"; sleep 60; gc
PID=$(pid); [ -n "$PID" ] || { echo "app process died during the run: that is itself a finding (check logcat for OutOfMemoryError / pthread_create)" >&2; exit 3; }
sample after 0

$PARSE report "$OUT/samples.jsonl" "${LIMIT_MIB:-}" | tee "$OUT/report.md"
echo "done: $OUT/report.md" >&2
