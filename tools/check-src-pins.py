#!/usr/bin/env python3
# Source-pin check. Tests that pin main source text (contains/indexOf/startsWith/between/after literals, Regex(...) patterns, marker lists)
# break silently when main is refactored. This lists pins whose text exists nowhere in main, docs or assets.
# Text is normalised like SrcPin.flat (comments and whitespace removed). Heuristic: negative pins (assertFalse, !contains) are skipped.
# Usage: python3 tools/check-src-pins.py [repo-root] [--min N] [--all] [--no-allow] [--check] [--write-allow]
#   --check        pre-push gate: one short line, exit 0 clean / 1 stale pins (no per-pin detail beyond file:line)
#   --write-allow  MERGES the unmatched pins into the allowlist (existing entries and comments are kept); review the diff before committing
# Exit code 1 when a pin is not found and is not listed in tools/src-pins-allow.txt (format: TestFile.kt<TAB>first 70 chars of the normalised pin).
import re, os, sys
args = [a for a in sys.argv[1:] if not a.startswith('--')]
MIN = 3
if '--min' in sys.argv:
    MIN = int(sys.argv[sys.argv.index('--min') + 1]); args = [a for a in args if a != str(MIN)]
R = (args[0] if args else '.').rstrip('/') + '/'
SHOW_ALL = '--all' in sys.argv
def strip(src):
    o = []; i = 0; n = len(src)
    while i < n:
        c = src[i]
        if src.startswith('//', i):
            while i < n and src[i] != '\n': i += 1
        elif src.startswith('/*', i):
            d = 1; i += 2
            while i < n and d > 0:
                if src.startswith('/*', i): d += 1; i += 2
                elif src.startswith('*/', i): d -= 1; i += 2
                else: i += 1
        elif src.startswith('"""', i):
            e = src.find('"""', i + 3); e = n - 3 if e < 0 else e
            o.append(src[i:e + 3]); i = e + 3
        elif c == '"' or c == "'":
            o.append(c); i += 1
            while i < n and src[i] != c:
                if src[i] == '\\' and i + 1 < n: o.append(src[i]); i += 1
                o.append(src[i]); i += 1
            if i < n: o.append(src[i]); i += 1
        else: o.append(c); i += 1
    return ''.join(o)
ws = lambda s: re.sub(r'\s+', '', s)
raw_files = {}; flat_s = []; flat_r = []; unreadable = []
EXT = ('.kt', '.xml', '.java', '.pro', '.txt', '.js', '.html', '.json', '.md', '.kts', '.toml', '.mjs', '.sh', '.py')
for base in ('app/src/main', 'app', 'docs', 'filters', 'tests', '.'):
    for dp, dn, fn in os.walk(R + base):
        rel = dp[len(R):]
        if '/build' in dp or '/.git' in dp or 'node_modules' in dp or 'src/test' in dp: continue
        if base in ('.', 'app') and rel.count('/') > (0 if base == '.' else 1): continue
        if base == 'tests' and rel.count('/') > 2: continue
        for f in fn:
            if f.endswith(EXT):
                p = os.path.join(dp, f)
                if p in raw_files: continue
                try: t = open(p, encoding='utf-8').read()
                except Exception as e: unreadable.append((p, e)); continue   # a file this check cannot read is a hole in the search: say it, do not skip it
                if len(t) > 3000000: continue
                raw_files[p] = t
                flat_s.append(ws(strip(t)) if f.endswith('.kt') else ws(t)); flat_r.append(ws(t))
allS = ''.join(flat_s); allR = ''.join(flat_r)
allRaw = '\n'.join(raw_files.values()); allStripRaw = '\n'.join(strip(t) if p.endswith('.kt') else t for p, t in raw_files.items())
def unesc(s):
    return re.sub(r'\\(.)', lambda m: {'n': '\n', 't': '\t', '"': '"', "'": "'", '\\': '\\', '$': '$', 'r': '\r'}.get(m.group(1), '\\' + m.group(1)), s)
def exists(lit):
    k = ws(lit)
    return k in allS or k in allR
NEGRE = re.compile(r'assertFalse|!\s*\w*[\w.]*\.?\w*\(?[^)]*contains|assertNull|assertEquals\(0|none\s*\{|assertTrue\([^)]*!|assertNotEquals|\.not\(')
STR = r'"(?:[^"\\\n]|\\.)*"'
uncompiled = []
found = []   # (file, line, kind, pin, neg)
for dp, dn, fn in os.walk(R + 'app/src/test'):
    for f in sorted(fn):
        if not f.endswith('.kt'): continue
        p = os.path.join(dp, f); raw = open(p, encoding='utf-8').read()
        if f in ('SrcPin.kt', 'SrcPinTest.kt') or ('src/main' not in raw and 'SrcPin' not in raw): continue
        t = strip(raw); lines = t.split('\n')
        def ln(pos): return t[:pos].count('\n') + 1
        def neg(pos):
            i = ln(pos) - 1
            return bool(NEGRE.search(' '.join(lines[max(0, i - 2):i + 1])))
        # 1. literal pins
        for m in re.finditer(r'\.(?:contains|indexOf|lastIndexOf|startsWith|endsWith|substringAfter|substringBefore)\(\s*(?:("""(.*?)""")|(' + STR + r'))', t, re.S):
            s = m.group(2) if m.group(2) is not None else unesc(m.group(3)[1:-1])
            if m.group(2) is None and re.search(r'\$\{?\w', m.group(3)): continue
            if len(ws(s)) >= MIN and not exists(s): found.append((f, ln(m.start()), 'literal', s, neg(m.start())))
        # 2. between/after/body marker args
        for m in re.finditer(r'\b(?:between|after|body|count)\(\s*[\w.()"/]*?,?\s*(' + STR + r')\s*,\s*(' + STR + r'|\d+)', t):
            for g in (m.group(1), m.group(2)):
                if g.startswith('"'):
                    s = unesc(g[1:-1])
                    if len(ws(s)) >= MIN and not exists(s): found.append((f, ln(m.start()), 'marker', s, neg(m.start())))
        # 3. Regex pins: must match somewhere in main (raw, stripped raw or whitespace-free)
        for m in re.finditer(r'Regex\(\s*(?:("""(.*?)""")|(' + STR + r'))', t, re.S):
            s = m.group(2) if m.group(2) is not None else unesc(m.group(3)[1:-1]) if '\\\\' not in m.group(3) else m.group(3)[1:-1].replace('\\\\', '\\')
            s = s.replace("${'$'}", '$')
            if re.search(r'\$\{?\w', s): continue
            if len(ws(s)) < MIN or s.strip() in ('\\s+', '\\s*', '\\n'): continue
            try: rx = re.compile(s, re.S | re.M)
            except re.error:
                uncompiled.append((f, ln(m.start()))); continue
            if rx.search(allRaw) or rx.search(allStripRaw) or rx.search(allS) or rx.search(allR): continue
            found.append((f, ln(m.start()), 'regex', s, neg(m.start())))
        # 4. marker lists: a listOf("a","b",...) where most literals exist in main but one does not
        for m in re.finditer(r'listOf\(((?:\s*' + STR + r'\s*,?){3,})\)', t):
            lits = [unesc(x[1:-1]) for x in re.findall(STR, m.group(1))]
            lits = [x for x in lits if len(ws(x)) >= MIN and not re.search(r'\$\{?\w', x)]
            ok = [x for x in lits if exists(x)]
            if len(lits) >= 3 and len(ok) * 2 >= len(lits) and len(ok) < len(lits):
                for x in lits:
                    if not exists(x): found.append((f, ln(m.start()), 'list', x, neg(m.start())))
allow = set()
ap = R + 'tools/src-pins-allow.txt'
if os.path.exists(ap) and '--no-allow' not in sys.argv:
    for l in open(ap, encoding='utf-8'):
        l = l.rstrip('\n')
        if l and not l.startswith('#'): allow.add(l)
key = lambda f, s: f + '\t' + ws(s)[:70]
bad = []; seen = set()
for f, l, kind, s, ng in found:
    k = key(f, s)
    if (f, l, s) in seen: continue
    seen.add((f, l, s))
    if ng and not SHOW_ALL: continue
    if k in allow: continue
    bad.append((f, l, kind, s, k))
if '--check' in sys.argv:
    if bad or unreadable:
        why = []
        if bad: why.append('%d stale pin(s): %s' % (len(bad), ', '.join(sorted({'%s:%d' % (f, l) for f, l, kind, s, k in bad})[:8])))
        if unreadable: why.append('%d source file(s) could not be read, so their text was never searched: %s' % (len(unreadable), ', '.join(p for p, e in unreadable[:8])))
        print('src-pins FAIL: ' + '; '.join(why) + '. Fix the test pin (not main), or review and run tools/check-src-pins.py --write-allow.')
    else: print('src-pins ok')
    sys.exit(1 if (bad or unreadable) else 0)
print('src-pins: %d candidate pins not found in main/docs/assets (%d allow-listed or negative)' % (len(bad), len(seen) - len(bad)))
for p, e in unreadable: print('  FAIL cannot read %s: %s' % (p, e))
for f, l, kind, s, k in bad: print('  %s:%d [%s] %s' % (f, l, kind, ws(s)[:140]))
if uncompiled: print('src-pins: %d regex pin(s) skipped, Python cannot compile them (only the Kotlin test checks them): %s' % (len(uncompiled), ', '.join('%s:%d' % (f, l) for f, l in uncompiled)))
if '--write-allow' in sys.argv:
    HEAD = '# known unmatched pins: test-local data, negative or OR-alternative pins, comment text. One per line: TestFile.kt<TAB>first 70 chars of the normalised pin.'
    old = open(ap, encoding='utf-8').read().split('\n') if os.path.exists(ap) else [HEAD]
    old = [l for l in old if l != ''] or [HEAD]
    have = set(old)
    new = [k for f, l, kind, s, k in bad if k not in have]
    new = list(dict.fromkeys(new))
    os.makedirs(os.path.dirname(ap), exist_ok=True)
    with open(ap, 'w', encoding='utf-8') as o:
        o.write('\n'.join(old + new) + '\n')
    print('wrote %s: kept %d lines, added %d' % (ap, len(old), len(new))); sys.exit(0)
sys.exit(1 if (bad or unreadable) else 0)
