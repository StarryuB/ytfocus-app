#!/usr/bin/env python3
"""node-assert-gate: static check that every node test file can actually fail and says what it checked. Text scan, nothing is run.
Rules for each file matched by the run-parity globs (tools/*-test.js, tests/dom-regression/*-test.mjs, app/src/test/*-test.js, tests/acceptance/*/*-test.mjs):
  1. failure path: an assert call, a throw, process.exitCode = ..., or process.exit(<not the literal 0>)  (exit(0) alone cannot fail).
  2. verdict: the source prints a verdict (PASS / FAIL / ALL GREEN / all pass / passed / ok / not ok), so the runner output says what ran.
Exceptions live in tools/node-noassert-allow.txt: `path<TAB>kind<TAB>reason`, kind = probe (a generator or data dump, asserts nothing, run-parity counts it as INFO, not as a pass)
or noverdict (can fail, prints only a count line). `--list-probes` prints the probe paths for run-parity. Exit 1 on any violation or a stale allowlist entry."""
import glob, os, re, sys
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
PATTERNS = ['tools/*-test.js', 'tests/dom-regression/*-test.mjs', 'app/src/test/*-test.js', 'tests/acceptance/*/*-test.mjs']
FAILPATH = re.compile(r'\bassert\b|\bassert\.\w+\(|\bthrow\b|process\.exitCode\s*=|process\.exit\(\s*(?!0\s*\))[^)\s]')
VERDICT = re.compile(r'\bPASS\b|\bFAIL\b|ALL GREEN|all pass|\bpassed\b|\bok\b|not ok', re.I)
def strip(s):
    return re.sub(r'/\*.*?\*/|(?<![:\'"`])//[^\n]*', '', s, flags=re.S)
def files(root=ROOT):
    out = []
    for p in PATTERNS: out += sorted(glob.glob(os.path.join(root, p)))
    return [os.path.relpath(f, root).replace(os.sep, '/') for f in out]
def load_allow(root=ROOT):
    a = {}; p = os.path.join(root, 'tools/node-noassert-allow.txt')
    if os.path.exists(p):
        for l in open(p, encoding='utf-8').read().split('\n'):
            if l.strip() and not l.startswith('#'):
                f = l.split('\t')
                if len(f) >= 3: a[f[0]] = (f[1], f[2])
                else: a[f[0]] = ('?', 'malformed line (need path<TAB>kind<TAB>reason)')
    return a
def audit(root=ROOT, min_files=int(os.environ.get('YTF_MIN_NODE_TESTS', '100'))):
    fs = files(root); allow = load_allow(root); bad = []
    if len(fs) < min_files: bad.append('only %d node test files found (expected >= %d): wrong cwd or an empty checkout' % (len(fs), min_files))
    for f, (kind, why) in allow.items():
        if f not in fs: bad.append('%s: allowlist entry for a file that no longer exists' % f)
        elif kind not in ('probe', 'noverdict'): bad.append('%s: allowlist kind must be probe or noverdict (%s)' % (f, why))
    for f in fs:
        src = strip(open(os.path.join(root, f), encoding='utf-8', errors='replace').read())
        kind = allow.get(f, ('', ''))[0]
        has_fail = bool(FAILPATH.search(src)); has_verdict = bool(VERDICT.search(src))
        if kind == 'probe':
            if has_fail: bad.append('%s: listed as probe but has a failure path: remove it from the allowlist' % f)
            continue
        if not has_fail: bad.append('%s: no failure path (assert/throw/exitCode/exit(non-0)): it can only pass; add an assertion or list it as probe with a reason' % f)
        if not has_verdict and kind != 'noverdict': bad.append('%s: prints no verdict (PASS/FAIL/ALL GREEN/...): print one or list it as noverdict' % f)
        if kind == 'noverdict' and has_verdict: bad.append('%s: listed as noverdict but prints a verdict: remove it from the allowlist' % f)
    return bad
if __name__ == '__main__':
    if '--list-probes' in sys.argv:
        for f, (k, w) in sorted(load_allow().items()):
            if k == 'probe': print(f)
        sys.exit(0)
    bad = audit()
    for b in bad: print('FAIL ' + b)
    print('check-node-asserts: %s (%d files)' % ('FAILED (%d)' % len(bad) if bad else 'ok', len(files())))
    sys.exit(1 if bad else 0)
