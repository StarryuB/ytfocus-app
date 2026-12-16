#!/usr/bin/env python3
# Test for tools/filters-publish-check.py: builds throw-away filters files and runs the script on them. Prints "ran N cases" and FAIL lines.
import json, os, subprocess, sys, tempfile
HERE = os.path.dirname(os.path.abspath(__file__)); REPO = os.path.dirname(HERE)
SCRIPT = os.path.join(HERE, 'filters-publish-check.py')
BASE = json.load(open(os.path.join(REPO, 'filters', 'filters.json')))
fails = []; ran = 0
def kt_for(obj):
    f = tempfile.mktemp(suffix='.kt')
    with open(f, 'w') as h:
        for pr in (obj or {}).get('presets', []):
            for k in pr.get('keywords', []): h.write('"' + k.replace('\\', '\\\\').replace('"', '\\"').replace('$', '\\$') + '"\n')
    return f
def run(obj, *a, raw=None, bundled='same', kt=True):
    d = tempfile.mkdtemp(prefix='fpc-'); p = os.path.join(d, 'filters.json')
    open(p, 'wb').write(raw if raw is not None else json.dumps(obj).encode())
    args = [sys.executable, SCRIPT, p] + list(a)
    if kt and obj is not None: args += ['--presets-kt', kt_for(obj)]
    if bundled == 'same': args += ['--bundled', p]
    elif bundled: args += ['--bundled', bundled]
    r = subprocess.run(args, capture_output=True, text=True); return r.returncode, r.stdout + r.stderr
def case(name, ok, detail=''):
    global ran; ran += 1
    if not ok: fails.append(name); print('FAIL %s %s' % (name, detail))
def mod(f):
    o = json.loads(json.dumps(BASE)); f(o); return o
good = mod(lambda o: o.update(version=max(o['version'], 13) + 1))
rc, out = run(good, '--floor', '13'); case('good list passes', rc == 0, out)
rc, out = run(mod(lambda o: o.update(version=13)), '--floor', '13'); case('version == 13 fails', rc == 1 and 'version' in out, out)
rc, out = run(mod(lambda o: o.update(version=20)), '--floor', '20'); case('version == floor fails', rc == 1 and 'floor' in out, out)
live = tempfile.mktemp(suffix='.json'); json.dump(dict(BASE, version=40), open(live, 'w'))
rc, out = run(mod(lambda o: o.update(version=30)), '--live', live); case('version below the live published one fails', rc == 1, out)
rc, out = run(mod(lambda o: o.update(version=41)), '--live', live); case('version above live passes', rc == 0, out)
rc, out = run(None, raw=b'{"version": 20,'); case('broken JSON fails', rc == 1 and 'JSON' in out, out)
def empty(o): o['selectors']['comments'] = []
rc, out = run(mod(lambda o: (o.update(version=50), empty(o)))); case('empty selector group fails', rc == 1 and 'comments' in out, out)
def missing(o): del o['selectors']['autonav']
rc, out = run(mod(lambda o: (o.update(version=50), missing(o)))); case('missing selector group fails', rc == 1 and 'autonav' in out, out)
def badsel(o): o['selectors']['title'] = ['a[x']
rc, out = run(mod(lambda o: (o.update(version=50), badsel(o)))); case('unbalanced selector fails', rc == 1 and 'title' in out, out)
rc, out = run(mod(lambda o: o.update(version=50, css=o['css'] + ' .x{color:red'))); case('css missing } fails', rc == 1 and 'css' in out, out)
rc, out = run(mod(lambda o: o.update(version=50, css=o['css'] + ' }'))); case('css stray } fails', rc == 1 and 'css' in out, out)
rc, out = run(mod(lambda o: o.update(version=50, css=o['css'] + ' .y::after{content:"}"}'))); case('css brace in string is fine', rc == 0, out)
big = mod(lambda o: o.update(version=50, css=o['css'] + '/*' + 'x' * 1_000_000 + '*/'))
rc, out = run(big); case('size over 1,000,000 bytes fails', rc == 1 and '1000000' in out.replace(',', ''), out)
def hostile(o): o['presets'][0]['keywords'].append('ai')
rc, out = run(mod(lambda o: (o.update(version=50), hostile(o)))); case('2 letter keyword without = fails', rc == 1 and "'ai'" in out, out)
def hostile2(o): o['presets'][0]['keywords'].append('x !foo')
rc, out = run(mod(lambda o: (o.update(version=50), hostile2(o)))); case('1 letter keyword with exclusion still fails', rc == 1 and 'x !foo' in out, out)
def ok2(o): o['presets'][0]['keywords'].append('=ai !=art')
rc, out = run(mod(lambda o: (o.update(version=50), ok2(o)))); case('=ai whole word is allowed', rc == 0, out)
def dupid(o): o['presets'].append(dict(o['presets'][0]))
rc, out = run(mod(lambda o: (o.update(version=50), dupid(o)))); case('duplicate preset id fails', rc == 1 and 'duplicate' in out, out)
rc, out = run(good, bundled=None); case('default bundled path is the repo copy: differs -> fails', rc == 1 and 'bundled' in out, out)
other = tempfile.mktemp(suffix='.json'); open(other, 'w').write(json.dumps(good, indent=1))
rc, out = run(good, bundled=other); case('bundled copy differing by a byte fails', rc == 1 and 'bundled' in out, out)
rc, out = run(mod(lambda o: (o.update(version=50), o['presets'][0]['keywords'].append('brand new keyword'))), kt=False); case('keyword missing from the repo Presets.kt fails', rc == 1 and 'Presets.kt' in out, out)
rc, out = run(good, '--presets-kt', '/nonexistent/Presets.kt', kt=False); case('an unreadable Presets.kt fails instead of skipping the keyword check', rc == 1 and 'Presets.kt' in out, out)
rc, out = run(good, '--floor', '13', '--quiet'); case('quiet prints one line', rc == 0 and out.strip().count('\n') == 0, out)
rc, out = run(mod(lambda o: o.update(version=900001))); case('runaway version near the cap fails', rc == 1 and 'cap' in out, out)
rc, out = run(mod(lambda o: o.update(version=1100)), '--live', live); case('jump of more than 1000 over live fails', rc == 1 and 'jump' in out, out)
rc, out = run(mod(lambda o: o.update(version=1040)), '--live', live); case('jump of exactly 1000 over live passes', rc == 0, out)
def rv(r, v=50, **k): return mod(lambda o: o.update(version=v, revoke=r, **k))
rc, out = run(rv([50])); case('self revoke fails', rc == 1 and 'revoke' in out, out)
rc, out = run(rv([49])); case('revoke of an older version passes', rc == 0, out)
rc, out = run(rv([1000000], 15)); case('revoke above own version needs the flag', rc == 1 and 'allow-high-revoke' in out, out)
rc, out = run(rv([1000000], 15), '--allow-high-revoke'); case('emergency revoke passes with the flag', rc == 0, out)
rc, out = run(rv(list(range(1, 52)))); case('more than 50 revoke entries fails', rc == 1 and 'revoke' in out, out)
rc, out = run(rv(['14'])); case('string in revoke fails', rc == 1 and 'revoke' in out, out)
rc, out = run(rv([-1])); case('negative in revoke fails', rc == 1 and 'revoke' in out, out)
rc, out = run(rv([1.5])); case('float in revoke fails', rc == 1 and 'revoke' in out, out)
def kwadd(k): return mod(lambda o: (o.update(version=60), o['presets'][0]['keywords'].append(k)))
rc, out = run(kwadd('abc\u202edef')); case('bidi control in a keyword fails', rc == 1 and '202E' in out, out)
rc, out = run(kwadd('abc\u2028def')); case('line separator in a keyword fails', rc == 1 and '2028' in out, out)
rc, out = run(kwadd('abc\x07def')); case('control character in a keyword fails', rc == 1 and '0007' in out, out)
rc, out = run(mod(lambda o: o.update(version=60, css=o['css'] + '\n\t.z{x:y}\n'))); case('tab and newline in css are fine', rc == 0, out)
rc, out = run(mod(lambda o: o.update(version=60, css=o['css'] + '\u2028'))); case('line separator in css fails', rc == 1 and '2028' in out, out)
def badsel2(o): o['selectors']['title'].append('a\u202eb')
rc, out = run(mod(lambda o: (o.update(version=60), badsel2(o)))); case('bidi control in a selector fails', rc == 1 and '202E' in out, out)
rc, out = run(kwadd('zero\u200bwidth ok')); case('zero width space stays allowed (same rule as the app)', rc == 0, out)
print('ran %d cases' % ran); sys.exit(1 if fails else 0)
