#!/usr/bin/env python3
"""docref-lines-check: check every `file.ext:N[-M]` reference in docs/*.md against the source.

A ref with a single-name parenthetical (`ProxyServer.kt:147 (mitmServe)`) is checked against that
function: the line must sit inside the function body, found by brace depth from its declaration
with braces in comments and strings ignored, and it must be code, not a comment. Red when the line
falls outside the body (outside), lands on a comment (comment), the function is declared more than
once (ambiguous), or the name is not in the file at all (absent).

A ref without that parenthetical is checked against the backticked symbols next to it (up to 160
chars before the ref on the same line, or in the parentheses right after it): the nearest line
holding one of them within +-N lines (--tol, default 3) is ok, a farther line is drift. A ref with
no symbol at all is listed as unchecked, to be read by hand, and never fails the gate.

Exit 1 on any drift, absent, ambiguous, comment, outside or missing file.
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
FN_DECL = lambda name: re.compile(r'\bfun\s+(?:<[^>]*>\s*)?(?:[\w.]+\s*\.\s*)?' + re.escape(name) + r'\s*[<(]')
def annotation(line, m):
    """The single name in the parentheses right after the ref (`File.kt:N (relayImpl)`), or None.
    A parenthetical that is a sentence (several words, a number) names no function and returns None."""
    am = re.match(r'\s*\(([^)]*)\)', line[m.end():])
    if not am: return None
    toks = re.findall(r'[A-Za-z_][\w]*', am.group(1))
    return toks[0] if len(toks) == 1 else None
def is_comment(t):
    s = t.strip()
    return s.startswith(('//', '/*', '*', '*/'))
def body_range(L, decl):
    """(first, last) line numbers of the function whose declaration is [decl], by brace depth, or None.
    Braces inside comments and inside strings (one line or a multi-line raw string) do not count.
    A declaration with no body (an expression body, an abstract member) gives None: the caller then fails closed."""
    depth = 0; opened = False; block = False; raw = False
    for k in range(decl - 1, len(L)):
        s = L[k]; i = 0
        while i < len(s):
            if block:
                j = s.find('*/', i); 
                if j < 0: i = len(s)
                else: block = False; i = j + 2
                continue
            if raw:
                j = s.find('"""', i)
                if j < 0: i = len(s)
                else: raw = False; i = j + 3
                continue
            if s.startswith('//', i): break
            if s.startswith('/*', i): block = True; i += 2; continue
            if s.startswith('"""', i): raw = True; i += 3; continue
            c = s[i]
            if c in '"\'':
                q = c; i += 1
                while i < len(s):
                    if s[i] == '\\': i += 2; continue
                    if s[i] == q: i += 1; break
                    i += 1
                continue
            if c == '{': depth += 1; opened = True
            elif c == '}':
                depth -= 1
                if opened and depth == 0: return (decl, k + 1)
            i += 1
    return None
def check(root, tol=3, files=None, auto=False):
    idx = src_index(root); res = {'ok': [], 'drift': [], 'absent': [], 'unchecked': [], 'missing': [], 'ambiguous': [], 'comment': [], 'outside': []}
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
                ann = annotation(line, m)
                best = None; anyhit = False; amb = []; inside = False; comment = False; outside = False
                for p in cands:
                    L = open(p, encoding='utf8', errors='replace').read().split('\n')
                    if ann:
                        decls = [k for k, t in enumerate(L, 1) if FN_DECL(ann).search(t)]
                        if len(decls) > 1: amb.append((p, decls))
                        elif len(decls) == 1:
                            body = body_range(L, decls[0])
                            if body:
                                if body[0] <= a and b <= body[1]:
                                    if is_comment(L[a-1]) or is_comment(L[b-1]): comment = True
                                    else: inside = True; break
                                else: outside = True   # a call site of the named function is still fine: the symbol rule below decides
                    for k, t in enumerate(L, 1):
                        if any(s in t for s in syms):
                            anyhit = True
                            d = 0 if a - tol <= k <= b + tol else min(abs(k-a), abs(k-b))
                            if best is None or d < best[0]: best = (d, k, p)
                if inside: res['ok'].append((tag,))
                elif amb: res['ambiguous'].append((tag, ann, amb[0][0], amb[0][1][:4]))
                elif comment: res['comment'].append((tag, ann))
                elif not anyhit: res['absent'].append((tag, syms))
                elif best[0] == 0: res['ok'].append((tag,))
                elif outside: res['outside'].append((tag, ann, best[1], best[0]))
                else: res['drift'].append((tag, syms[:3], best[1], best[0]))
    return res
def report(res, root='.', top=20):
    n = sum(len(v) for v in res.values())
    print(f"{n} refs: ok {len(res['ok'])}, drift {len(res['drift'])}, symbol-absent {len(res['absent'])}, ambiguous {len(res['ambiguous'])}, on-a-comment {len(res['comment'])}, outside-the-named-function {len(res['outside'])}, unchecked {len(res['unchecked'])}, missing-file {len(res['missing'])}")
    for t, s, k, d in res['drift']: print(f"DRIFT {t} symbols={s} nearest line {k} (off {d})")
    for t, s in res['absent']: print(f"ABSENT {t} symbols={s}")
    for t, a, p, ks in res['ambiguous']: print(f"AMBIGUOUS {t} ({a}) declared {len(ks)}+ times in {p}: lines {ks}")
    for t, a in res['comment']: print(f"COMMENT {t} ({a}) lands on a comment line")
    for t, a, k, d in res['outside']: print(f"OUTSIDE {t} ({a}) is {d} lines outside the body of {a}; nearest {a} line {k}")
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
    return 1 if res['drift'] or res['absent'] or res['missing'] or res['ambiguous'] or res['comment'] or res['outside'] else 0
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
    # the function-body rule, and the three ways it must still fail
    open(tmp + '/s/B.kt', 'w').write('\n'.join(['fun bigFunction() {', '    val a = 1', '    // a comment inside', '    val b = 2', '}', 'fun smallOne() { }']) + '\n' + '\n'.join(['// pad'] * 60))
    def docB(t): open(tmp + '/docs/E.md', 'w').write(t)
    docB('the call B.kt:4 (bigFunction) inside\n'); r = check(tmp); assert len(r['ok']) == 1, r
    docB('the call B.kt:60 (bigFunction) inside\n'); r = check(tmp); assert len(r['outside']) == 1, r
    docB('the call B.kt:3 (bigFunction) inside\n'); r = check(tmp); assert len(r['comment']) == 1, r
    docB('the call B.kt:4 (nopeNopeLong) inside\n'); r = check(tmp); assert len(r['absent']) == 1, r
    shutil.rmtree(tmp); print('selftest OK (ok, tolerance, 10-line shift, unchecked, absent; body rule: inside ok, 56 lines outside red, comment red, missing symbol red)')
if __name__ == '__main__':
    a = sys.argv[1:]
    if '--selftest' in a: selftest(); sys.exit(0)
    tol = int(a[a.index('--tol') + 1]) if '--tol' in a else 3
    root = next((x for x in a if not x.startswith('--') and not x.isdigit()), '.')
    sys.exit(report(check(root, tol, auto='--auto-sym' in a), root))
