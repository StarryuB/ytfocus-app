#!/usr/bin/env python3
"""Every place a test or script can skip instead of run is listed in docs/GATE-SKIPS.md with a class and a reason.
Fails on: (1) a skip site (Kotlin assume*/@Ignore/@Disabled, or a script line that prints SKIP / ENV-SKIP / SKIP-FIXTURE / skip:, or calls skip "...") that the doc does not list with the same count,
(2) a doc row whose file no longer has a skip site, (3) a row without a class (valid, enable, dead) or without a reason, (4) check-test-skips.py whitelisting a file that has no skip call.
Text only, no build. Run from the repo root: python3 tools/skips-documented-test.py. Prints the table it found with --list."""
import os, re, sys
ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
DOC = os.path.join(ROOT, 'docs', 'GATE-SKIPS.md')
KT_SKIP = re.compile(r'@Ignore\b|@Disabled\b|\bassume(?:True|False|NotNull|That|NoException)\s*\(')
SCRIPT_SKIP = [re.compile(p) for p in (
    r'(?:console\.log|echo|print|say)\b[^\n]*?(?:ENV-SKIP|SKIP|\bskip:)',
    r'(?:\|\||&&)\s*skip\s+["\']',
    r'^\s*skip\(\)\s*\{')]
SELF = {'tools/skips-documented-test.py'}
def rel(p): return os.path.relpath(p, ROOT).replace(os.sep, '/')
def walk(top, exts):
    for d, ds, fs in os.walk(os.path.join(ROOT, top)):
        ds[:] = [x for x in ds if x not in ('node_modules', 'fixtures', 'build', '.git', '__pycache__')]
        for f in sorted(fs):
            if f.endswith(exts): yield os.path.join(d, f)
found = {}
for p in walk('app/src/test', ('.kt',)):
    n = 0
    for line in open(p, encoding='utf-8'):
        if re.match(r'\s*(import |/\*|\*|//)', line): continue
        if KT_SKIP.search(re.sub(r'/\*.*?\*/|//.*$', '', line)): n += 1
    if n: found[rel(p)] = n
for top in ('tools', 'tests', 'app/src/test'):
    for p in walk(top, ('.js', '.mjs', '.sh', '.py')):
        r = rel(p)
        if r in SELF: continue
        n = 0
        for line in open(p, encoding='utf-8', errors='replace'):
            if re.match(r'\s*(#|//|\*|/\*)', line): continue
            if any(s.search(line) for s in SCRIPT_SKIP): n += 1
        if n: found[r] = n
if '--list' in sys.argv:
    for k, v in sorted(found.items()): print(v, k)
    sys.exit(0)
bad = []
rows = {}
if not os.path.exists(DOC): bad.append('docs/GATE-SKIPS.md is missing')
else:
    for line in open(DOC, encoding='utf-8'):
        m = re.match(r'\|\s*`([^`]+)`\s*\|\s*(\d+)\s*\|\s*(\w+)\s*\|\s*(.*?)\s*\|\s*$', line)
        if not m: continue
        path, n, cls, why = m.group(1), int(m.group(2)), m.group(3), m.group(4)
        if path in rows: bad.append('%s listed twice in docs/GATE-SKIPS.md' % path)
        rows[path] = (n, cls, why)
        if cls not in ('valid', 'enable', 'dead'): bad.append('%s: class "%s" is not valid, enable or dead' % (path, cls))
        if len(why) < 15: bad.append('%s: reason too short (a skip needs its reason written down)' % path)
for path, n in sorted(found.items()):
    if path not in rows: bad.append('%s: %d skip site(s) not listed in docs/GATE-SKIPS.md' % (path, n))
    elif rows[path][0] != n: bad.append('%s: doc says %d skip site(s), the file has %d' % (path, rows[path][0], n))
for path, (n, cls, why) in sorted(rows.items()):
    if path not in found and n != 0: bad.append('%s: listed with %d skip site(s) but the file has none' % (path, n))
    if n == 0 and cls != 'dead': bad.append('%s: 0 skip sites must be class dead' % path)
    if not os.path.exists(os.path.join(ROOT, path)): bad.append('%s: file does not exist' % path)
# the Kotlin whitelist of check-test-skips.py must not allow a file that has no skip call (a stale allowance lets a new skip in unseen)
cts = open(os.path.join(ROOT, 'tools', 'check-test-skips.py'), encoding='utf-8').read()
if len(re.findall(r'^WHITELIST\s*=', cts, re.M)) != 1: bad.append('check-test-skips.py has %d "WHITELIST =" assignments (a second one silently overrides the first, and this check reads only the first): keep exactly one' % len(re.findall(r'^WHITELIST\s*=', cts, re.M)))
wl = re.search(r'^WHITELIST = \{([^}]*)\}', cts, re.M)
for name in re.findall(r"'(\w+\.kt)'", wl.group(1) if wl else ''):
    hit = [k for k in found if k.endswith('/' + name)]
    if not hit: bad.append('check-test-skips.py WHITELIST allows %s but it has no skip call: drop the entry' % name)
if not found: bad.append('found no skip site at all: wrong root?')
for b in bad: print('FAIL ' + b)
print('skips-documented: %s (%d files with skip sites, %d doc rows)' % ('FAILED (%d)' % len(bad) if bad else 'ok', len(found), len(rows)))
sys.exit(1 if bad else 0)
