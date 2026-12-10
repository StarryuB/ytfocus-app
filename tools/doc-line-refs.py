#!/usr/bin/env python3
"""Keeps `File.kt:N (symbol)` references in docs/ and README*.md on the line where the symbol is declared.
Usage (repo root, or pass the root first): python3 tools/doc-line-refs.py [ROOT] --check | --fix [--dry-run]
--check: exit 1 with one short FAIL line when a ref no longer shows its symbol within 2 lines (same rule as doc_consistency.py).
--fix: rewrites only the number N, and only when the symbol is found once, or one of several hits is strictly closest to the old N. Missing or ambiguous symbols are reported and left alone (exit 1).
Run it after merging lanes: merges shift lines and the docs drift."""
import glob, os, re, sys, difflib
args = [a for a in sys.argv[1:] if not a.startswith('--')]
ROOT = args[0] if args else os.getcwd()
FIX = '--fix' in sys.argv; DRY = '--dry-run' in sys.argv
REF = re.compile(r'`([A-Za-z]+\.(?:kt|xml)):(\d+) \(([^)]+)\)`')
FILES = {}
for p in sorted(glob.glob(os.path.join(ROOT, 'app/src/main/**/*'), recursive=True)):
    b = os.path.basename(p)
    if b.endswith(('.kt', '.xml')) and 'values-' not in p and b not in FILES: FILES[b] = p
docs = sorted(glob.glob(os.path.join(ROOT, 'docs/**/*.md'), recursive=True) + glob.glob(os.path.join(ROOT, 'README*.md')))
cache = {}
def lines(f):
    if f not in cache: cache[f] = open(FILES[f], encoding='utf8').read().split('\n')
    return cache[f]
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
stale = 0; fixed = 0; problems = []; where = []; diffs = []
for p in docs:
    rel = os.path.relpath(p, ROOT)
    old = open(p, encoding='utf8').read().split('\n'); new = list(old)
    for i, l in enumerate(old):
        def sub(m):
            global stale, fixed
            f, n, sym = m.group(1), int(m.group(2)), m.group(3)
            if f not in FILES: problems.append('%s:%d: %s not found' % (rel, i + 1, f)); stale += 1; return m.group(0)
            st, to = locate(f, n, sym)
            if st == 'ok': return m.group(0)
            stale += 1; where.append('%s:%d' % (rel, i + 1))
            if st in ('missing', 'ambiguous'): problems.append('%s:%d: %s:%d "%s" %s' % (rel, i + 1, f, n, sym, st)); return m.group(0)
            fixed += 1; return '`%s:%d (%s)`' % (f, to, sym)
        new[i] = REF.sub(sub, l)
    if new != old:
        diffs += list(difflib.unified_diff(old, new, rel, rel, lineterm='', n=0))
        if FIX and not DRY: open(p, 'w', encoding='utf8').write('\n'.join(new))
if FIX:
    print('\n'.join(diffs))
    if problems: print('\n'.join(problems))
    print('doc-line-refs: fixed %d%s' % (fixed, ' (dry run)' if DRY else ''))
    sys.exit(1 if problems else 0)
if stale:
    print('doc-line-refs FAIL: %d stale (%s)' % (stale, ', '.join(where[:3]) + '; run --fix'))
    sys.exit(1)
print('doc-line-refs ok')
