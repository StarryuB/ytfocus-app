#!/usr/bin/env bash
# YTFocus heap sampler for the rig. WRITTEN, NOT RUN on any device. Needs: adb with ONE device, node on the host.
# Samples the app process every INTERVAL seconds for DURATION seconds WHILE a load runs, and reports the PEAK of each number.
# It makes no load itself. Start the load (64 MITM sessions, 16 MiB uploads) from LOAD_CMD or by hand, see docs/HEAP_SAMPLE.md.
# Reuses tools/heap-probe-parse.js (meminfo parser). Rig rules: jobs go through the rig agent, run under the rig lock, never touch another agent's prefs or images, send no APK to anyone.
set -u
ADB=${ADB:-adb}                      # several words are fine: ADB="adb -s 127.0.0.1:5555"
PKG=${PKG:-com.ytfocus.app}
DURATION=${DURATION:-120}            # seconds of sampling
INTERVAL=${INTERVAL:-2}              # seconds between samples (dumpsys meminfo itself takes about 1 s)
LOAD_CMD=${LOAD_CMD:-}               # optional host command started in the background when sampling starts; stopped at the end
LABEL=${LABEL:-load}                 # free text kept in the report
OUT=${OUT:-heap-sample-out/$(date +%Y%m%d-%H%M%S)}
HERE=$(cd "$(dirname "$0")" && pwd)
PARSE="node $HERE/heap-probe-parse.js"
mkdir -p "$OUT"
A() { $ADB shell "$@" | tr -d '\r'; }

pid() { A pidof "$PKG" | awk '{print $1}'; }
PID=$(pid)
[ -n "$PID" ] || { echo "app $PKG is not running (start the filter first); abort" >&2; exit 1; }
LIMIT_RAW=$(A getprop dalvik.vm.heapgrowthlimit)
LIMIT_MIB=$(echo "$LIMIT_RAW" | sed -n 's/^\([0-9]\+\)m$/\1/p')
[ -n "$LIMIT_MIB" ] || LIMIT_MIB=$(A getprop dalvik.vm.heapsize | sed -n 's/^\([0-9]\+\)m$/\1/p')
echo "pid=$PID pkg=$PKG out=$OUT heap limit=${LIMIT_RAW:-unknown} -> ${LIMIT_MIB:-unknown} MiB" >&2
$ADB logcat -c >/dev/null 2>&1

kbline() { A cat /proc/$PID/status 2>/dev/null | sed -n "s/^$1:[[:space:]]*\([0-9]\+\).*/\1/p"; }
threads() { local t; t=$(A cat /proc/$PID/status 2>/dev/null | sed -n 's/^Threads:[[:space:]]*//p'); [ -n "$t" ] || t=$(A run-as "$PKG" sh -c 'grep ^Threads: /proc/self/status' 2>/dev/null | sed 's/^Threads:[[:space:]]*//'); echo "${t:-null}"; }
fds() { local f; f=$(A ls /proc/$PID/fd 2>/dev/null | wc -l); if [ "${f:-0}" -le 0 ]; then f=$(A run-as "$PKG" sh -c 'ls /proc/self/fd' 2>/dev/null | wc -l); fi; [ "${f:-0}" -gt 0 ] && echo "$f" || echo null; }

sample() {  # index
  local f="$OUT/meminfo-$1.txt"
  A dumpsys meminfo "$PKG" > "$f"
  local m; m=$($PARSE meminfo < "$f")
  local th fd hwm rss; th=$(threads); fd=$(fds); hwm=$(kbline VmHWM); rss=$(kbline VmRSS)
  echo "$m" | node -e 'let s="";process.stdin.on("data",d=>s+=d).on("end",()=>{const o=JSON.parse(s);const n=v=>v===""||v==="null"?null:+v;o.ts=Date.now();o.threads=n(process.argv[1]);o.fds=n(process.argv[2]);o.vmHwmKb=n(process.argv[3]);o.vmRssKb=n(process.argv[4]);console.log(JSON.stringify(o))})' "$th" "$fd" "$hwm" "$rss" >> "$OUT/samples.jsonl"
  echo "sample $1 threads=$th fds=$fd vmRssKb=${rss:-null}" >&2
}

LOAD_PID=""
if [ -n "$LOAD_CMD" ]; then bash -c "$LOAD_CMD" > "$OUT/load.log" 2>&1 & LOAD_PID=$!; echo "load started pid=$LOAD_PID" >&2; fi
end=$(( $(date +%s) + DURATION )); i=0; died=0
while [ "$(date +%s)" -lt "$end" ]; do
  now=$(pid)
  if [ "$now" != "$PID" ]; then died=1; echo "app process changed or died (was $PID, now ${now:-none}): that is itself a finding" >&2; break; fi
  sample "$i"; i=$((i + 1)); sleep "$INTERVAL"
done
[ -n "$LOAD_PID" ] && { kill "$LOAD_PID" 2>/dev/null; wait "$LOAD_PID" 2>/dev/null; }

$ADB logcat -d 2>/dev/null | grep -E 'OutOfMemoryError|pthread_create|Too many open files' | head -20 > "$OUT/logcat-oom.txt"

node -e '
const fs=require("fs");
const [file,limit,label,died,oomFile]=process.argv.slice(1);
const rows=fs.existsSync(file)?fs.readFileSync(file,"utf8").split("\n").filter(Boolean).map(l=>JSON.parse(l)):[];
const fields=[["dalvikAllocKb","Java heap allocated (Dalvik Heap, Heap Alloc)"],["dalvikSizeKb","Java heap size"],["nativeAllocKb","Native heap allocated"],["totalPssKb","Total PSS"],["vmHwmKb","VmHWM (peak RSS)"],["vmRssKb","VmRSS"],["threads","Threads"],["fds","fds"]];
const peak=k=>{const v=rows.map(r=>r[k]).filter(x=>typeof x==="number");return v.length?Math.max(...v):null;};
const mib=kb=>kb==null?"UNKNOWN":(kb/1024).toFixed(1)+" MiB";
let o="# Heap sample: "+label+"\n\nsamples: "+rows.length+(+died?" (the app process died or restarted during the run)":"")+"\n\n| Number | Peak |\n|---|---|\n";
for(const [k,n] of fields){const p=peak(k);o+="| "+n+" | "+(k==="threads"||k==="fds"?(p==null?"UNKNOWN":p):mib(p))+" |\n";}
const lim=+limit||null,j=peak("dalvikAllocKb");
o+="\n";
if(j==null) o+="UNKNOWN: Java heap could not be read on this build.\n";
else if(!lim) o+="CHECK: heap limit unknown; peak Java heap "+mib(j)+".\n";
else {const pct=j/1024/lim*100;o+=(pct<=40?"PASS":"FAIL")+": peak Java heap "+mib(j)+" is "+pct.toFixed(1)+"% of "+lim+" MiB (target 40%, the number MEMORY.md estimates at about 52%).\n";}
const th=peak("threads"),fd=peak("fds");
o+=th==null?"UNKNOWN: threads\n":(th<=1000?"PASS":"FAIL")+": peak threads "+th+" (target 1000)\n";
o+=fd==null?"UNKNOWN: fds\n":(fd<=1008?"PASS":"FAIL")+": peak fds "+fd+" (target 1008)\n";
const oom=fs.existsSync(oomFile)?fs.readFileSync(oomFile,"utf8").trim():"";
o+=oom?"FAIL: logcat has OOM, thread-start or fd errors (see logcat-oom.txt)\n":"PASS: no OOM, thread-start or fd error in logcat\n";
console.log(o);' "$OUT/samples.jsonl" "${LIMIT_MIB:-}" "$LABEL" "$died" "$OUT/logcat-oom.txt" | tee "$OUT/report.md"
echo "done: $OUT/report.md" >&2
[ "$died" = 1 ] && exit 3
exit 0
