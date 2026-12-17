#!/usr/bin/env python3
"""Keeps `File.kt:N (symbol)` and `path/file.sh:N (symbol)` references in docs/ and README*.md on the line that shows the symbol.
Usage (repo root, or pass the root first): python3 tools/doc-line-refs.py [ROOT] --check | --fix [--dry-run]
--check: exit 1 with one short FAIL line when a ref no longer shows its symbol. A .kt/.xml ref passes when the symbol is
within 2 lines of N (same rule as doc_consistency.py). A .sh/.py/.js/.mjs ref must carry its symbol on line N itself, and that
symbol must occur on no other line of the file: a substring that appears twice pins nothing (badGateway sat on two lines of
Http1.kt while the sentence pointed at the wrong one), so such a ref is reported and the doc has to name more of the line.
--fix: rewrites only the number N, and only when the symbol is found once, or (for .kt/.xml) one of several hits is strictly
closest to the old N. Missing, ambiguous or out-of-range symbols are reported and left alone (exit 1).
Run it after merging lanes: merges shift lines and the docs drift."""
import glob, os, re, sys, difflib
args = [a for a in sys.argv[1:] if not a.startswith('--')]
ROOT = args[0] if args else os.getcwd()
FIX = '--fix' in sys.argv; DRY = '--dry-run' in sys.argv
REF = re.compile(r'`([A-Za-z]+\.(?:kt|xml)):(\d+) \(([^)]+)\)`')
# script refs: the file is named by its repo-relative path, because tools/ and tests/ are not under app/src/main
SCRIPT = re.compile(r'`([A-Za-z0-9_][A-Za-z0-9_./-]*\.(?:sh|py|js|mjs)):(\d+) \(([^)]+)\)`')
FILES = {}
for p in sorted(glob.glob(os.path.join(ROOT, 'app/src/main/**/*'), recursive=True)):
    b = os.path.basename(p)
    if b.endswith(('.kt', '.xml')) and 'values-' not in p and b not in FILES: FILES[b] = p
docs = sorted(glob.glob(os.path.join(ROOT, 'docs/**/*.md'), recursive=True) + glob.glob(os.path.join(ROOT, 'README*.md')))
cache = {}
def lines(f):
    if f not in cache: cache[f] = open(FILES[f], encoding='utf8').read().split('\n')
    return cache[f]
def lines_at(p):
    if p not in cache: cache[p] = open(p, encoding='utf8').read().split('\n')
    return cache[p]
def locate(f, n, sym):
    """-> ('ok', n) | ('move', new) | ('missing', None) | ('ambiguous', None)"""
    src = lines(f)
    if any(sym in x for x in src[max(0, n - 3):n + 2]): return 'ok', n
    hits = [i + 1 for i, x in enumerate(src) if sym in x]
    if not hits: return 'missing', None
    if len(hits) == 1: return 'move', hits[0]
    near = sorted(hits, key=lambda h: abs(h - n))   # several uses: keep the ref on the one it was closest to (a merge shifts lines, it does not reorder them)
    if abs(near[0] - n) < abs(near[1] - n): return 'move', near[0]
    return 'ambiguous', None
def locate_script(tgt, n, sym):
    """-> ('ok', n) | ('move', new) | ('nofile', None) | ('missing', None) | ('ambiguous', hits) | ('range', len)"""
    p = os.path.join(ROOT, tgt)
    if not os.path.isfile(p): return 'nofile', None
    src = lines_at(p)
    hits = [i + 1 for i, x in enumerate(src) if sym in x]
    if len(hits) > 1: return 'ambiguous', hits
    if not hits: return 'missing', None
    if n < 1 or n > len(src): return 'range', len(src)
    return ('ok', n) if hits[0] == n else ('move', hits[0])
stale = 0; fixed = 0; problems = []; where = []; diffs = []
for p in docs:
    drel = os.path.relpath(p, ROOT)
    old = open(p, encoding='utf8').read().split('\n'); new = list(old)
    for i, l in enumerate(old):
        def sub(m):
            global stale, fixed
            f, n, sym = m.group(1), int(m.group(2)), m.group(3)
            if f not in FILES: problems.append('%s:%d: %s not found' % (drel, i + 1, f)); stale += 1; return m.group(0)
            st, to = locate(f, n, sym)
            if st == 'ok': return m.group(0)
            stale += 1; where.append('%s:%d' % (drel, i + 1))
            if st in ('missing', 'ambiguous'): problems.append('%s:%d: %s:%d "%s" %s' % (drel, i + 1, f, n, sym, st)); return m.group(0)
            fixed += 1; return '`%s:%d (%s)`' % (f, to, sym)
        l = REF.sub(sub, l)
        def sub_script(m):
            global stale, fixed
            tgt, n, sym = m.group(1), int(m.group(2)), m.group(3)
            st, extra = locate_script(tgt, n, sym)
            if st == 'ok': return m.group(0)
            stale += 1; where.append('%s:%d' % (drel, i + 1))
            if st == 'move':
                fixed += 1; return '`%s:%d (%s)`' % (tgt, extra, sym)
            if st == 'nofile': problems.append('%s:%d: %s not found' % (drel, i + 1, tgt))
            elif st == 'missing': problems.append('%s:%d: %s:%d "%s" missing' % (drel, i + 1, tgt, n, sym))
            elif st == 'ambiguous': problems.append('%s:%d: %s:%d "%s" on %d lines (name more of the line)' % (drel, i + 1, tgt, n, sym, len(extra)))
            else: problems.append('%s:%d: %s:%d out of range (%d lines)' % (drel, i + 1, tgt, n, extra))
            return m.group(0)
        new[i] = SCRIPT.sub(sub_script, l)
    if new != old:
        diffs += list(difflib.unified_diff(old, new, drel, drel, lineterm='', n=0))
        if FIX and not DRY: open(p, 'w', encoding='utf8').write('\n'.join(new))
if FIX:
    print('\n'.join(diffs))
    if problems: print('\n'.join(problems))
    print('doc-line-refs: fixed %d%s' % (fixed, ' (dry run)' if DRY else ''))
    sys.exit(1 if problems else 0)
if stale:
    print('doc-line-refs FAIL: %d stale (%s)' % (stale, ', '.join(where[:3]) + '; run --fix'))
    # a missing file, a missing symbol, a symbol on several lines or a line past the end cannot be fixed by moving N:
    # say which ref and why, so the doc gets corrected instead of the number nudged
    if problems: print('\n'.join(problems))
    sys.exit(1)
print('doc-line-refs ok')
