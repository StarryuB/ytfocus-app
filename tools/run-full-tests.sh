#!/bin/bash
# Full YTFocus test gate: JVM unit tests + all jsdom filter tests.
# Usage: bash tools/run-full-tests.sh [--live]   (from repo root; ends with FULLDONE)
cd "$(dirname "$0")/.."
umask 022; export TMPDIR=${TMPDIR:-/data/ytfocus/tmp-build}
log=$(mktemp "${TMPDIR:-/tmp}/ytf-full-XXXXXX.log")
flock /tmp/ytf-build.lock nice -n 19 /data/ytfocus/build/gradle-8.14.3/bin/gradle --offline --no-build-cache --rerun-tasks :app:cleanTestDebugUnitTest :app:testDebugUnitTest --console=plain > "$log" 2>&1
grc=$?
grep -E "FAILED|BUILD" "$log"
# a gradle that died without a BUILD line, or a run that executed no tests, must not read as green
jvm_ok=1
[ $grc -eq 0 ] && grep -q "BUILD SUCCESSFUL" "$log" || { echo "JVM GATE FAILED: gradle rc=$grc, no BUILD SUCCESSFUL"; jvm_ok=0; }
python3 - <<'PY' || jvm_ok=0
import glob,re,os,sys
t=f=e=0; n=0
for p in glob.glob("app/build/test-results/testDebugUnitTest/*.xml"):
    m=re.search(r"tests=\"(\d+)\" skipped=\"(\d+)\" failures=\"(\d+)\" errors=\"(\d+)\"",open(p).read(4000))
    if not m: print("JVM GATE FAILED: unreadable result", p); sys.exit(1)
    t+=int(m[1]);f+=int(m[3]);e+=int(m[4]);n+=1
print("JVM",t,f,e,"classes",n)
mn=int(os.environ.get("YTF_MIN_JVM_TESTS","1000"))
if t<mn or f or e: print("JVM GATE FAILED: tests=%d (min %d) failures=%d errors=%d"%(t,mn,f,e)); sys.exit(1)
PY
bash tools/run-parity.sh "$@"; prc=$?   # the one node test list (glob); --live adds the live/perf probes
rm -f "$log"
echo FULLDONE
[ $jvm_ok -eq 1 ] && [ $prc -eq 0 ]
