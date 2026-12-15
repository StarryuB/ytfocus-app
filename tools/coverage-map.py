#!/usr/bin/env python3
"""Static coverage map: every Kotlin file under app/src/main/java, the tests that mention its top-level names (word match in *Test.kt, tools/*test*, tests/), grouped by package.
Text only, no build, not a coverage measurement: a mention is not proof of coverage. Usage: coverage-map.py [--md OUT] [--check]"""
import os, re, sys, json
ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
MAIN = os.path.join(ROOT, 'app/src/main/java/com/ytfocus/app')
DECL = re.compile(r'^(?:internal |private |public |abstract |open |data |sealed |enum |const )*(?:class|object|interface)\s+([A-Za-z_]\w*)', re.M)
FUN = re.compile(r'\bfun\s+(?:<[^>]*>\s*)?(?:[\w.<>?]+\.)?([A-Za-z_]\w*)\s*\(')
TOPFUN = re.compile(r'^(?:internal |private |public )*fun\s+(?:<[^>]*>\s*)?(?:[\w.<>?]+\.)?([A-Za-z_]\w*)\s*\(', re.M)
def read(p): return open(p, encoding='utf-8', errors='replace').read()
def walk(top, pred):
    for d, ds, fs in os.walk(top):
        ds[:] = [x for x in ds if x not in ('node_modules', 'build', '.git', 'fixtures', 'resources')]
        for f in sorted(fs):
            if pred(f): yield os.path.join(d, f)
files = []
for p in walk(MAIN, lambda f: f.endswith('.kt')):
    src = read(p); names = sorted(set(DECL.findall(src)) | set(n for n in TOPFUN.findall(src) if len(n) >= 8)); funs = sorted(set(n for n in FUN.findall(src) if len(n) >= 6))
    rel = os.path.relpath(p, MAIN).replace(os.sep, '/')
    files.append(dict(funs=funs, path=rel, pkg=rel.split('/')[0] if '/' in rel else 'root', lines=src.count('\n') + 1, names=names, base=os.path.basename(p)[:-3]))
tests = {}
for top, pred in (('app/src/test', lambda f: f.endswith(('.kt', '.js', '.mjs'))), ('tools', lambda f: 'test' in f and f.endswith(('.js', '.py', '.mjs'))), ('tests', lambda f: f.endswith(('.js', '.mjs', '.py')))):
    for p in walk(os.path.join(ROOT, top), pred): tests[os.path.relpath(p, ROOT)] = read(p)
kt = {k: v for k, v in tests.items() if k.endswith('.kt')}
def refs(f):
    toks = set(n for n in f['names'] if len(n) >= 4) | {f['base']}
    hit = set()
    for t, src in kt.items():
        if any(re.search(r'\b%s\b' % re.escape(n), src) for n in toks): hit.add(t)
    return hit
def srcpin_refs(f):  # tests that read the file by path (SrcPin.flatOf("src/main/.../File.kt"))
    return {t for t, s in tests.items() if f['path'] in s}
wordsof = {t: set(re.findall(r'[A-Za-z_]\w*', src)) for t, src in tests.items()}
def unnamed(funs, scope):
    """Functions whose name is a word in none of the [scope] tests. The scope is the tests that reference the function's OWN file (a test that names the class or reads the file by path), not every test: a same-named function of another file does not count."""
    seen = set()
    for t in scope: seen |= wordsof[t]
    return [n for n in funs if n not in seen]
for f in files:
    f['kt'] = sorted(refs(f))
    f['pin'] = sorted(srcpin_refs(f) - set(f['kt']))
    f['nofun'] = unnamed(f['funs'], f['kt'] + f['pin'])
    f['n'] = len(f['kt']) + len(f['pin'])
IMPORTANT = {'proxy': 3, 'vpn': 3, 'inject': 3}
def score(f): return len(f['nofun']) * IMPORTANT.get(f['pkg'], 1)
GUARDED = ('proxy', 'vpn', 'inject', 'data')
SKIP_PATH = os.path.join(ROOT, 'tools', 'coverage-map-skip.json')
MIN_WHY = 40
def load_skip():
    """[{"entry": "pkg/File.kt:function", "why": "..."}]: functions the ratchet does not ask a test for. Every entry carries its justification."""
    return json.load(open(SKIP_PATH)) if os.path.exists(SKIP_PATH) else []
def problems(files, base, skip=()):
    cand = {f['path'] for f in files if f['n'] == 0}
    cand |= {'%s:%s' % (f['path'], n) for f in files if f['pkg'] in GUARDED for n in f['nofun']}
    skipped = {e.get('entry'): (e.get('why') or '') for e in skip}
    bad = ['skip entry without a real justification (at least %d chars): %s' % (MIN_WHY, k) for k, w in sorted(skipped.items()) if len(w.strip()) < MIN_WHY]
    bad += ['skip entry that is not needed (the function is gone or a test now names it): %s (drop it from tools/coverage-map-skip.json)' % k for k in sorted(skipped) if k not in cand]
    bad += ['skipped and also recorded as untested: %s (keep it in one list)' % k for k in sorted(skipped) if k in base]
    cur = cand - set(skipped)
    bad += ['not named by any test: %s (name it in a test, record it in tools/coverage-map-untested.json, or skip it with a reason in tools/coverage-map-skip.json)' % p for p in sorted(cur) if p not in base]
    bad += ['recorded as untested but a test now names it, or it is gone: %s (drop it from tools/coverage-map-untested.json)' % p for p in sorted(base) if p not in cand]
    return bad
if '--self-test' in sys.argv:
    fs = [dict(path='proxy/A.kt', pkg='proxy', n=1, nofun=['oldFunction']), dict(path='ui/B.kt', pkg='ui', n=0, nofun=[])]
    base = {'proxy/A.kt:oldFunction', 'ui/B.kt'}
    assert problems(fs, base) == [], 'baseline'
    assert any('newFunction' in b for b in problems([dict(fs[0], nofun=['oldFunction', 'newFunction']), fs[1]], base)), 'new untested function in a guarded package not caught'
    assert not any('uiFunction' in b for b in problems([fs[0], dict(fs[1], nofun=['uiFunction'])], base)), 'ui functions are not guarded'
    assert any('proxy/C.kt' in b for b in problems(fs + [dict(path='proxy/C.kt', pkg='proxy', n=0, nofun=[])], base)), 'new file with no test not caught'
    assert any('drop it' in b for b in problems([dict(fs[0], nofun=[]), fs[1]], base)), 'stale record not caught'
    wordsof.update({'T1.kt': {'doThing', 'isIdent'}, 'T2.kt': {'otherName'}})
    assert unnamed(['isIdent', 'otherName', 'neverNamed'], ['T1.kt']) == ['otherName', 'neverNamed'], 'scope is the tests of the file only'
    assert unnamed(['isIdent'], ['T2.kt']) == ['isIdent'], 'a name in a test that does not reference the file does not count'
    assert unnamed(['isIdent'], []) == ['isIdent'], 'no referencing test: nothing is named'
    why = 'one-line forwarder; the decision it forwards to is tested elsewhere'
    sk = [{'entry': 'proxy/A.kt:newFunction', 'why': why}]
    nf = [dict(fs[0], nofun=['oldFunction', 'newFunction']), fs[1]]
    assert problems(nf, base, sk) == [], 'a skipped function with a reason passes'
    assert any('justification' in b for b in problems(nf, base, [{'entry': 'proxy/A.kt:newFunction', 'why': 'trivial'}])), 'a short reason is refused'
    assert any('justification' in b for b in problems(nf, base, [{'entry': 'proxy/A.kt:newFunction'}])), 'a missing reason is refused'
    assert any('not needed' in b for b in problems(fs, base, sk)), 'a skip for a function that is gone or named is refused'
    assert any('also recorded' in b for b in problems(nf, base | {'proxy/A.kt:newFunction'}, sk)), 'in both lists is refused'
    assert any('newFunction' in b for b in problems(nf, base, [{'entry': 'proxy/A.kt:otherName', 'why': why}])), 'a skip covers only its own entry'
    print('coverage-map self-test: ok'); sys.exit(0)
def load_base():
    """[entry, ...] or [{"entry": ..., "why": ...}]: an entry may carry the reason it is only indirectly
    covered, so the next reader does not take it for "no test at all"."""
    raw = json.load(open(os.path.join(ROOT, 'tools', 'coverage-map-untested.json')))
    out = {}
    for e in raw:
        if isinstance(e, dict): out[e.get('entry')] = e.get('why') or ''
        else: out[e] = ''
    return out
if '--check' in sys.argv:
    reasons = load_base(); base = set(reasons)
    bad = problems(files, base, load_skip())
    for b in bad: print('FAIL ' + b)
    print('coverage-map: %s (%d main files, %d recorded)' % ('FAILED (%d)' % len(bad) if bad else 'ok', len(files), len(base)))
    sys.exit(1 if bad else 0)
if '--write-baseline' in sys.argv:
    cur = sorted({f['path'] for f in files if f['n'] == 0} | {'%s:%s' % (f['path'], n) for f in files if f['pkg'] in GUARDED for n in f['nofun']})
    json.dump(cur, open(os.path.join(ROOT, 'tools', 'coverage-map-untested.json'), 'w'), indent=0); print(len(cur), 'recorded'); sys.exit(0)
out = []
out.append('# Static test coverage map\n\nGenerated by tools/coverage-map.py from the source tree (text match, no build). A test "references" a file when it names one of the file\'s classes, objects or functions (4+ chars) as a whole word, or reads the file by path through SrcPin. A function is "never named" when its name (6+ chars) appears in none of the tests that reference its own file: a mention is not proof of coverage, a missing mention is a strong sign of no test. NO TEST means no test mentions anything the file declares.\n')
tot = len(files); un = [f for f in files if f['n'] == 0]
out.append('Main files: %d. With no test reference at class level: %d. Functions (6+ chars) never named by any test: %d of %d.\n' % (tot, len(un), sum(len(f['nofun']) for f in files), sum(len(f['funs']) for f in files)))
out.append('## Ranking: files with the most functions that no test names (count x 3 for proxy, vpn, inject)\n')
out.append('| # | file | pkg | lines | functions never named by any test | test files naming the file classes | first such functions |\n|---|---|---|---|---|---|---|')
thin = sorted([f for f in files if f['nofun'] or f['n'] == 0], key=lambda f: -score(f))[:30]
for i, f in enumerate(thin, 1): out.append('| %d | %s | %s | %d | %d/%d | %d | %s |' % (i, f['path'], f['pkg'], f['lines'], len(f['nofun']), len(f['funs']), len(f['kt']), ', '.join(f['nofun'][:8])))
out.append('\n## By package\n')
for pkg in sorted(set(f['pkg'] for f in files)):
    fs = sorted([f for f in files if f['pkg'] == pkg], key=lambda f: -f['lines'])
    out.append('### %s (%d files, %d with no test reference)\n' % (pkg, len(fs), sum(1 for f in fs if f['n'] == 0)))
    out.append('| file | lines | direct test files | SrcPin only | status |\n|---|---|---|---|---|')
    for f in fs: out.append('| %s | %d | %d | %d | %s |' % (f['path'], f['lines'], len(f['kt']), len(f['pin']), 'NO TEST' if f['n'] == 0 else ('pin only' if not f['kt'] else 'ok')))
    out.append('')
text = '\n'.join(out)
if '--md' in sys.argv: open(sys.argv[sys.argv.index('--md') + 1], 'w', encoding='utf-8').write(text + '\n')
print(text[:12000])
