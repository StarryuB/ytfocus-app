#!/usr/bin/env python3
"""docref-lines-check: for every `file.ext:N[-M]` reference in docs/*.md, find the backticked
symbols next to it (up to 160 chars before the ref on the same line, or in the parentheses right
after it) and check that one of them appears within +-3 lines of the target. Prints drift
(symbol found elsewhere in the file, with the nearest line), absent (symbol not in the file at
all) and unchecked (no symbol near the ref). Exit 1 when any drift/absent/missing file.
--auto-sym: for refs without a backticked symbol, use camelCase/UPPER_SNAKE words of the doc line.
Usage: python3 tools/docref-lines-check.py [repo_root] [--tol N] [--auto-sym] [--selftest]"""
import os, re, sys, tempfile, shutil
REF = re.compile(r'([\w./-]+\.(?:kt|js|py|java|xml|sh|kts)):(\d+)(?:-(\d+))?')
IDENT = re.compile(r'[A-Za-z_][\w]{3,}')
SKIP = {'true','false','null','this','fun','val','var','class','object','internal','private','return','void','const','else','when'}
def src_index(root):
    idx = {}
    for r, d, fs in os.walk(root):
        if any(x in r for x in ('node_modules', '/.git', '/build')): continue
        for f in fs: idx.setdefault(f, []).append(os.path.join(r, f))
    return idx
def symbols(line, m):
    before = line[max(0, m.start()-160):m.start()]
    after = line[m.end():m.end()+80]
    segs = re.findall(r'`([^`]+)`', before)
    am = re.match(r'\s*\(([^)]*)', after)
    if am: segs += re.findall(r'`?([^`]+)`?', am.group(1))
    out = []
    for s in segs:
        if REF.search(s): continue
        for t in IDENT.findall(s):
            if t.lower() in SKIP or t.lower() in ('http', 'tests', 'docs'): continue
            if t not in out: out.append(t)
    return out[-6:]
CAMEL = re.compile(r'\b(?:[a-z]+[A-Z]\w*|[A-Z][a-z0-9]+[A-Z]\w*|[A-Z][A-Z0-9]+_[A-Z0-9_]+)\b')
STOP = {'HTTP','CONNECT','GET','POST','HEAD','TLS','DNS','TCP','UDP','VPN','NUL','YouTube','YTFocus','RFC'}
def auto_symbols(line, m):
    """camelCase / CamelCase / UPPER_SNAKE words in the doc line around the ref (no backticks needed)."""
    stems = {os.path.splitext(os.path.basename(x.group(1)))[0] for x in REF.finditer(line)}
    lo = max(0, m.start()-200)
    if lo: lo = line.find(' ', lo) + 1 or lo
    hi = min(len(line), m.end()+80)
    if hi < len(line): hi = line.rfind(' ', m.end(), hi) if line.rfind(' ', m.end(), hi) > 0 else hi
    seg = line[lo:hi]
    seg = REF.sub(' ', seg)
    out = []
    for t in CAMEL.findall(seg):
        if t in stems or t in STOP or len(t) < 5: continue
        if t not in out: out.append(t)
    return out[-6:]
def check(root, tol=3, files=None, auto=False):
    idx = src_index(root); res = {'ok': [], 'drift': [], 'absent': [], 'unchecked': [], 'missing': []}
    docs = files or [os.path.join(r, f) for r, d, fs in os.walk(os.path.join(root, 'docs')) for f in fs if f.endswith('.md')]
    for doc in sorted(docs):
        for i, line in enumerate(open(doc, encoding='utf8', errors='replace').read().split('\n'), 1):
            for m in REF.finditer(line):
                name, a = m.group(1), int(m.group(2)); b = int(m.group(3) or a)
                base = os.path.basename(name)
                cands = [p for p in idx.get(base, []) if p.endswith(name.lstrip('./')) or '/' not in name]
                rel = os.path.relpath(doc, root); tag = f"{rel}:{i} {name}:{a}" + (f"-{b}" if b != a else '')
                if not cands: res['missing'].append((tag,)); continue
                syms = symbols(line, m)
                if not syms and auto: syms = auto_symbols(line, m)
                if not syms: res['unchecked'].append((tag,)); continue
                best = None; anyhit = False
                for p in cands:
                    L = open(p, encoding='utf8', errors='replace').read().split('\n')
                    for k, t in enumerate(L, 1):
                        if any(s in t for s in syms):
                            anyhit = True
                            d = 0 if a - tol <= k <= b + tol else min(abs(k-a), abs(k-b))
                            if best is None or d < best[0]: best = (d, k, p)
                if not anyhit: res['absent'].append((tag, syms))
                elif best[0] == 0: res['ok'].append((tag,))
                else: res['drift'].append((tag, syms[:3], best[1], best[0]))
    return res
def report(res, root='.', top=20):
    n = sum(len(v) for v in res.values())
    print(f"{n} refs: ok {len(res['ok'])}, drift {len(res['drift'])}, symbol-absent {len(res['absent'])}, unchecked {len(res['unchecked'])}, missing-file {len(res['missing'])}")
    for t, s, k, d in res['drift']: print(f"DRIFT {t} symbols={s} nearest line {k} (off {d})")
    for t, s in res['absent']: print(f"ABSENT {t} symbols={s}")
    for (t,) in res['missing']: print(f"MISSING-FILE {t}")
    for (t,) in res['unchecked']: print(f"UNCHECKED {t}")
    if res['unchecked']:
        print(f"-- top {top} unchecked with target line (read by hand):")
        idx = src_index(root)
        for (t,) in res['unchecked'][:top]:
            m = re.match(r'(\S+) (\S+):(\d+)', t); name, n = m.group(2), int(m.group(3))
            c = [p for p in idx.get(os.path.basename(name), []) if p.endswith(name.lstrip('./')) or '/' not in name]
            L = open(c[0], encoding='utf8', errors='replace').read().split('\n') if c else []
            print(f"  {t} -> {L[n-1].strip()[:90] if 0 < n <= len(L) else '?'}")
    return 1 if res['drift'] or res['absent'] or res['missing'] else 0
def selftest():
    tmp = tempfile.mkdtemp(); os.makedirs(tmp + '/docs'); os.makedirs(tmp + '/s')
    open(tmp + '/s/A.kt', 'w').write('\n'.join(['// x'] * 30 + ['fun alphaBeta() {}'] + ['// y'] * 30))
    def doc(n): open(tmp + '/docs/D.md', 'w').write(f'The helper (`alphaBeta`, A.kt:{n}) does it.\n')
    doc(31); r = check(tmp); assert len(r['ok']) == 1, r
    doc(34); r = check(tmp); assert len(r['ok']) == 1, r          # within tol
    doc(41); r = check(tmp); assert len(r['drift']) == 1 and r['drift'][0][3] == 10, r   # shifted by 10
    open(tmp + '/docs/D.md', 'w').write('See A.kt:5 only.\n'); r = check(tmp); assert len(r['unchecked']) == 1
    open(tmp + '/docs/D.md', 'w').write('`nopeNope` A.kt:5\n'); r = check(tmp); assert len(r['absent']) == 1
    open(tmp + '/docs/D.md', 'w').write('alphaBeta runs at A.kt:41 here\n'); r = check(tmp); assert len(r['unchecked']) == 1
    r = check(tmp, auto=True); assert len(r['drift']) == 1 and r['drift'][0][3] == 10, r
    open(tmp + '/docs/D.md', 'w').write('alphaBeta runs at A.kt:31 here\n'); r = check(tmp, auto=True); assert len(r['ok']) == 1
    shutil.rmtree(tmp); print('selftest OK (ok, tolerance, 10-line shift caught, unchecked, absent)')
if __name__ == '__main__':
    a = sys.argv[1:]
    if '--selftest' in a: selftest(); sys.exit(0)
    tol = int(a[a.index('--tol') + 1]) if '--tol' in a else 3
    root = next((x for x in a if not x.startswith('--') and not x.isdigit()), '.')
    sys.exit(report(check(root, tol, auto='--auto-sym' in a), root))
