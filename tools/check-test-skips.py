#!/usr/bin/env python3
"""test-reliability10: static check on app/src/test. Fails on (1) a new silent skip (assume*, @Ignore, @Disabled) outside the whitelist, (2) a wall-clock bound that does not go through Slow.ms. NOT RUN ON A BUILD: text scan only."""
import os, re, sys
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'test')
# file name -> max number of skip calls allowed (intentional gates: bench, root/permission checks, RealData itself)
# DestGateRedTest x4: @Ignore("RED until r51c ...") - lane r51c does not exist on the remote yet (checked ls-remote 2026-12-08); the DEST_GATE decision waits on the rig Sec-Fetch-Dest measurement. Remove the @Ignore in lane r51c when it lands.
WHITELIST = {'ContinuationReplayTest.kt': 2, 'ContinuationAuditTest.kt': 1, 'ProxyRelayBenchTest.kt': 1, 'ProxyBindTest.kt': 2, 'FileWritersHostileTest.kt': 2, 'SettingsStoreHostileTest.kt': 3, 'RealData.kt': 1, 'RealDataPresenceTest.kt': 1, 'TlsEdgeOracleTest.kt': 2, 'DestGateRedTest.kt': 4, 'SilentCasesProposalRedTest.kt': 2, 'FilterResetFailureTest.kt': 2}  # SilentCasesProposalRed: the two proposal @Ignore pins still waiting on the owner's decision (see docs/GATE-SKIPS.md)  # TlsEdgeOracle: Assume on JVM SSL protocol support, inline reason, not silent  # ProxyBind: the LAN probe skips (never passes) on a host with no reachable LAN address
SKIP = re.compile(r'@Ignore\b|@Disabled\b|\bassume(?:True|False|NotNull|That|NoException)\s*\(')
BOUNDS = [re.compile(p) for p in (
    r'\b(?:\w+\.)?ms\s*<=?\s*\d[\d_]*(?![\d_.])',
    r'System\.currentTimeMillis\(\)\s*-\s*\w+\s*<=?\s*\d[\d_]*(?![\d_.])',
    r'\(System\.nanoTime\(\)\s*-\s*\w+\)\s*<=?\s*\d[\d_]*_000_000_000L',
    r'/\s*1_000_000\s*<=?\s*\d[\d_]*\)',
    r'(?:\b(?:\w+\.)?ms|System\.currentTimeMillis\(\)\s*-\s*\w+)\s*>=?\s*\d[\d_]*(?![\d_.])',
    r'\d[\d_]*L?\s*>=?\s*(?:\w+\.)?ms\b')]
TIMEOUT = re.compile(r'@Test\(\s*timeout\s*=\s*(\d[\d_]*)')
bad = []; counts = {}; scanned = 0
for d, _, fs in os.walk(ROOT):
    for f in fs:
        if not f.endswith('.kt'): continue
        scanned += 1
        p = os.path.join(d, f)
        for i, line in enumerate(open(p, encoding='utf-8'), 1):
            m = TIMEOUT.search(line)
            if m and int(m.group(1).replace('_', '')) <= 120000 and f != 'Slow.kt':
                bad.append('%s:%d fixed @Test(timeout) <= 120 s: drop it, TestTimeoutRule scales with YTF_SLOW_FACTOR' % (f, i))
            code = re.sub(r'/\*.*?\*/|//.*$', '', line)
            if re.match(r'\s*(import |/\*|\*|//)', line): continue
            if SKIP.search(code): counts[f] = counts.get(f, 0) + 1
            if 'Slow.ms' not in code and f not in ('Slow.kt', 'SlowTest.kt') and any(b.search(code) for b in BOUNDS):
                bad.append('%s:%d wall-clock bound without Slow.ms: %s' % (f, i, line.strip()[:100]))
# (3) Robolectric/Compose classes run on the test thread: the watchdog can only interrupt, so no unbounded wait or blocking socket there
ROBO = re.compile(r'@(?:[\w.]*\.)?RunWith\(\s*(?:[\w.]*\.)?(?:Robolectric|AndroidJUnit4)')
BLOCK = re.compile(r'while\s*\(\s*true\s*\)|\.await\(\s*\)|\.join\(\s*\)|\.accept\(\s*\)|\.take\(\s*\)|\breadLine\(|\bServerSocket\(|\bSocket\(|\.inputStream\.read\(')
for d, _, fs in os.walk(ROOT):
    for f in fs:
        if not f.endswith('.kt'): continue
        p = os.path.join(d, f); src = open(p, encoding='utf-8').read()
        if not ROBO.search(src): continue
        for i, line in enumerate(src.split('\n'), 1):
            if re.match(r'\s*(/\*|\*|//)', line): continue
            if BLOCK.search(re.sub(r'//.*$', '', line)): bad.append('%s:%d unbounded wait / blocking IO in a Robolectric class: %s' % (f, i, line.strip()[:90]))
for f, n in sorted(counts.items()):
    if n > WHITELIST.get(f, 0): bad.append('%s: %d skip call(s), whitelist allows %d' % (f, n, WHITELIST.get(f, 0)))
MIN_FILES = int(os.environ.get('YTF_MIN_TEST_FILES', '300'))   # a wrong ROOT scans nothing and would print ok
if scanned < MIN_FILES: bad.append('scan saw only %d test files under %s (expected >= %d): wrong path or an empty checkout' % (scanned, os.path.normpath(ROOT), MIN_FILES))
for b in bad: print('FAIL ' + b)
print('check-test-skips: %s (%d files scanned)' % ('FAILED (%d)' % len(bad) if bad else 'ok', scanned))
sys.exit(1 if bad else 0)
