#!/bin/bash
# Full YTFocus test gate: JVM unit tests + all jsdom filter tests.
# Usage: bash tools/run-full-tests.sh [--live]   (from repo root; ends with FULLDONE)
cd "$(dirname "$0")/.."
umask 022; export TMPDIR=${TMPDIR:-/work/ytf/tmp-build}
log=$(mktemp "${TMPDIR:-/tmp}/ytf-full-XXXXXX.log")
flock /tmp/ytf-build.lock nice -n 19 /work/ytf/build/gradle-8.14.3/bin/gradle --offline --no-build-cache --rerun-tasks :app:cleanTestDebugUnitTest :app:testDebugUnitTest --console=plain > "$log" 2>&1
grc=$?
grep -E "FAILED|BUILD" "$log"
# a gradle that died without a BUILD line, a run that executed no tests, or a run whose tests were mostly
# skipped, must not read as green
jvm_ok=1
[ $grc -eq 0 ] && grep -q "BUILD SUCCESSFUL" "$log" || { echo "JVM GATE FAILED: gradle rc=$grc, no BUILD SUCCESSFUL"; jvm_ok=0; }
python3 - <<'PY' || jvm_ok=0
import glob,re,os,sys
t=f=e=s=0; n=0
for p in glob.glob("app/build/test-results/testDebugUnitTest/*.xml"):
    m=re.search(r"tests=\"(\d+)\" skipped=\"(\d+)\" failures=\"(\d+)\" errors=\"(\d+)\"",open(p).read(4000))
    if not m: print("JVM GATE FAILED: unreadable result", p); sys.exit(1)
    t+=int(m[1]);s+=int(m[2]);f+=int(m[3]);e+=int(m[4]);n+=1
print("JVM",t,"skipped",s,f,e,"classes",n)
mn=int(os.environ.get("YTF_MIN_JVM_TESTS","1000"))
# a skipped test ran nothing, so it cannot count towards the green: the ceiling is the number of skip sites
# tools/check-test-skips.py whitelists (22 in ContinuationReplay, ContinuationAudit, ProxyRelayBench,
# FileWritersHostile, SettingsStoreHostile, RealData, RealDataPresenceTest, TlsEdgeOracle, DestGateRed,
# SilentCasesProposalRed, HomeKeywordsSaveFailure, FilterResetFailure). Raise it only with a docs/GATE-SKIPS.md row.
# 22 -> 44 on 2026-12-17: the RealData sites now SKIP instead of failing on a machine without the captures (measured
# 44 skipped on the full suite, hark, head 34de97e); the ceiling is the measured number, not slack.
ms=int(os.environ.get("YTF_MAX_JVM_SKIPS","44"))
if t<mn or f or e: print("JVM GATE FAILED: tests=%d (min %d) failures=%d errors=%d"%(t,mn,f,e)); sys.exit(1)
if s>ms: print("JVM GATE FAILED: %d tests skipped (max %d): a skipped test ran nothing, so the run cannot be green (see the skip-site list in the comment above)"%(s,ms)); sys.exit(1)
PY
bash tools/run-parity.sh "$@"; prc=$?   # the one node test list (glob); --live adds the live/perf probes
rm -f "$log"
echo FULLDONE
[ $jvm_ok -eq 1 ] && [ $prc -eq 0 ]
