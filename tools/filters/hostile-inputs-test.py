#!/usr/bin/env python3
"""Hostile-input matrix for the filter list. For every input: what the APP does (tools/filters/app-parse-model.py, a port of FilterList.parse), what the maintainer GATE says
(tools/filters/precheck.py AND tools/filters-publish-check.py), and the one invariant that matters: the gate must never pass a list the app would refuse
(the maintainer would sign and publish a list that no phone takes, and the floor would still rise on nothing).
Cases are (name, bytes, app_expected 'accept'|'reject'); app_expected is read from FilterList.kt and checked against the model, so a wrong model shows as MODEL MISMATCH.
Exit 1 on a MODEL MISMATCH or when the gate accepts what the app refuses. Run: python3 tools/filters/hostile-inputs-test.py [-v]"""
import json, os, subprocess, sys, tempfile, copy, re
HERE = os.path.dirname(os.path.abspath(__file__)); R = os.path.abspath(os.path.join(HERE, '..', '..'))
sys.path.insert(0, HERE)
import importlib.util
sp = importlib.util.spec_from_file_location('apm', os.path.join(HERE, 'app-parse-model.py')); apm = importlib.util.module_from_spec(sp); sp.loader.exec_module(apm)
base = json.load(open(os.path.join(R, 'filters', 'filters.json'), encoding='utf-8'))
def enc(o, **k): return (json.dumps(o, indent=1, ensure_ascii=k.get('ascii', False)) + '\n').encode('utf-8')
def mut(f):
    o = copy.deepcopy(base); f(o); return enc(o)
def nest(n): return '[' * n + ']' * n
def raw_with(extra): s = enc(base).decode(); return (s.rstrip('\n').rstrip('}').rstrip() + ',\n ' + extra + '\n}\n').encode()
P0 = base['presets'][0]['id'] if base.get('presets') else 'x'
def kw(k): return mut(lambda o: o['presets'][0]['keywords'].append(k))
def setsel(s): return mut(lambda o: o['selectors']['title'].append(s))
def setcss(c): return mut(lambda o: o.__setitem__('css', o['css'] + c))
C = []
def case(n, b, exp): C.append((n, b, exp))
case('real list (control)', enc(base), 'accept')
# structure and size
case('nesting depth 16 in an extra key', raw_with('"x": ' + nest(14)), 'accept')
case('nesting depth 17 in an extra key', raw_with('"x": ' + nest(16)), 'reject')
case('nesting depth 5000 (stack overflow bait)', raw_with('"x": ' + nest(5000)), 'reject')
case('extra key with 1e6 elements (over 1 MB)', raw_with('"x": [' + '0,' * 600000 + '0]'), 'reject')
case('extra key with 200k small elements (under 1 MB)', raw_with('"x": [' + '0,' * 200000 + '0]'), 'accept')
case('exactly 1000000 bytes of padding is refused (>= limit in the gate)', raw_with('"x": "' + 'a' * 1000000 + '"'), 'reject')
case('top level is an array', b'[]\n', 'reject')
case('top level is a string', b'"x"\n', 'reject')
case('empty file', b'', 'reject')
case('duplicate key version (last wins)', raw_with('"version": 14'), 'accept')
case('version set to null after a good one (key removed by org.json)', raw_with('"version": null'), 'reject')
case('disabled null (key removed, list stays enabled)', raw_with('"disabled": null'), 'accept')
case('revoke null (key removed)', raw_with('"revoke": null'), 'accept')
# numbers
case('schema 1.0', mut(lambda o: o.__setitem__('schema', 1.0)), 'reject')
case('schema true', mut(lambda o: o.__setitem__('schema', True)), 'reject')
case('schema "1"', mut(lambda o: o.__setitem__('schema', '1')), 'reject')
case('schema 2', mut(lambda o: o.__setitem__('schema', 2)), 'reject')
for v, e in [(1, 'accept'), (1000000, 'accept'), (1000001, 'reject'), (0, 'reject'), (-5, 'reject'), (2**31, 'reject'), (2**63, 'reject'), (5.0, 'reject'), (1e6, 'reject'), ('14', 'reject'), (True, 'reject'), ([14], 'reject')]:
    case('version %r' % (v,), mut(lambda o, v=v: o.__setitem__('version', v)), e)
case('version NaN', raw_with('"version": NaN').replace(b'"version": 13', b'"v0": 13'), 'reject')
case('version Infinity', raw_with('"version": Infinity'), 'reject')
case('version 1e400', raw_with('"version": 1e400'), 'reject')
case('revoke [3.0]', mut(lambda o: o.__setitem__('revoke', [3.0])), 'reject')
case('revoke [true]', mut(lambda o: o.__setitem__('revoke', [True])), 'reject')
case('revoke [0]', mut(lambda o: o.__setitem__('revoke', [0])), 'reject')
case('revoke [-1]', mut(lambda o: o.__setitem__('revoke', [-1])), 'reject')
case('revoke own version', mut(lambda o: o.__setitem__('revoke', [o['version']])), 'reject')
case('revoke 51 entries', mut(lambda o: o.__setitem__('revoke', list(range(100, 151)))), 'reject')
case('revoke 50 entries', mut(lambda o: o.__setitem__('revoke', list(range(100, 150)))), 'accept')
case('revoke is an object', mut(lambda o: o.__setitem__('revoke', {})), 'reject')
case('disabled "false"', mut(lambda o: o.__setitem__('disabled', 'false')), 'reject')
case('disabled 0', mut(lambda o: o.__setitem__('disabled', 0)), 'reject')
# presets and keywords
case('presets is a string (app takes an EMPTY list)', mut(lambda o: o.__setitem__('presets', 'x')), 'accept')
case('presets is null (key removed)', mut(lambda o: o.__setitem__('presets', None)), 'accept')
case('51 presets', mut(lambda o: o.__setitem__('presets', [{'id': 'p%d' % i, 'keywords': ['abc%d' % i]} for i in range(51)])), 'reject')
case('preset id duplicate', mut(lambda o: o['presets'].append(copy.deepcopy(o['presets'][0]))), 'reject')
case('preset id blank', mut(lambda o: o['presets'][0].__setitem__('id', '  ')), 'reject')
case('preset id number', mut(lambda o: o['presets'][0].__setitem__('id', 5)), 'reject')
case('preset keywords missing', mut(lambda o: o['presets'][0].pop('keywords')), 'reject')
case('preset show "true" (org.json optBoolean reads the string)', mut(lambda o: o['presets'][0].__setitem__('show', 'true')), 'accept')
case('preset show 1 (silently false)', mut(lambda o: o['presets'][0].__setitem__('show', 1)), 'accept')
case('preset show null', mut(lambda o: o['presets'][0].__setitem__('show', None)), 'accept')
case('501 keywords in one preset', mut(lambda o: o['presets'][0].__setitem__('keywords', ['kw%04d' % i for i in range(501)])), 'reject')
case('5001 keywords over 11 presets', mut(lambda o: o.__setitem__('presets', [{'id': 'p%d' % i, 'keywords': ['kw%d_%d' % (i, j) for j in range(500)]} for i in range(10)] + [{'id': 'q', 'keywords': ['kwq%d' % j for j in range(1)]}])), 'reject')
case('keyword 200 chars', kw('a' * 200), 'accept')
case('keyword 201 chars', kw('a' * 201), 'reject')
case('keyword 200 chars plus trailing spaces (trimmed first by the app)', kw('a' * 200 + '   '), 'accept')
case('keyword empty', kw(''), 'reject')
case('keyword only spaces', kw('   '), 'reject')
case('keyword only NBSP', kw('\u00a0'), 'reject')
case('keyword a number', mut(lambda o: o['presets'][0]['keywords'].append(5)), 'reject')
case('keyword null element', mut(lambda o: o['presets'][0]['keywords'].append(None)), 'reject')
case('keyword with NUL (escape)', kw('ab\u0000cd'), 'reject')
case('keyword with BEL (escape)', kw('ab\u0007cd'), 'reject')
case('keyword with leading TAB', kw('\tabcdef'), 'accept')
case('keyword with inner TAB', kw('abc\tdef'), 'reject')
case('keyword with RLO', kw('abc\u202edef'), 'reject')
case('keyword with LRI', kw('abc\u2066def'), 'reject')
case('keyword with U+2028', kw('abc\u2028def'), 'reject')
case('keyword with ZWSP', kw('abc\u200bdef'), 'accept')
case('keyword with ZWJ emoji family', kw('abc\U0001F468\u200d\U0001F469\u200d\U0001F467'), 'accept')
case('keyword with lone high surrogate (\\ud800 escape)', mut(lambda o: o['presets'][0]['keywords'].append('x')).replace(b'"x"', b'"abc\\ud800def"'), 'reject')
case('keyword with lone low surrogate (\\udc00 escape)', mut(lambda o: o['presets'][0]['keywords'].append('x')).replace(b'"x"', b'"abc\\udc00def"'), 'reject')
case('keyword with an astral pair as escapes', mut(lambda o: o['presets'][0]['keywords'].append('x')).replace(b'"x"', b'"abc\\ud83d\\ude00def"'), 'accept')
case('keyword with U+FFFD', kw('abc\ufffddef'), 'reject')
case('keyword with an unusual script (Thai, Arabic)', kw('สวัสดี مرحبا'), 'accept')
case('keyword with a BOM char inside', kw('abc\ufeffdef'), 'accept')
# strict UTF-8 and BOM
case('invalid UTF-8 byte', enc(base).replace(b'"schema"', b'"sch\xffma"'), 'reject')
case('CESU-8 surrogate bytes', enc(base).replace(b'"schema"', b'"sch\xed\xa0\x80ma"'), 'reject')
case('overlong UTF-8 slash', enc(base).replace(b'"schema"', b'"sch\xc0\xafma"'), 'reject')
case('UTF-8 BOM first (the app strips it; the gate refuses it)', b'\xef\xbb\xbf' + enc(base), 'accept')
case('CRLF line endings (valid JSON whitespace; the gate refuses CR)', enc(base).replace(b'\n', b'\r\n'), 'accept')
# selectors
case('selector group empty', mut(lambda o: o['selectors'].__setitem__('title', [])), 'reject')
case('selector group 201 entries', mut(lambda o: o['selectors'].__setitem__('title', ['x-a%d' % i for i in range(201)])), 'reject')
case('selector group 200 entries', mut(lambda o: o['selectors'].__setitem__('title', ['x-a%d' % i for i in range(200)])), 'accept')
case('selector entry a number', setsel(5) if False else mut(lambda o: o['selectors']['title'].append(5)), 'reject')
case('selector is "body"', setsel('body'), 'reject')
case('selector is "*"', setsel('*'), 'reject')
case('selector is "html:not(.x)"', setsel('html:not(.x)'), 'reject')
case('selector is "body *"', setsel('body *'), 'reject')
case('selector is "div span" (bare tags only)', setsel('div span'), 'reject')
case('selector list "x-a, body"', setsel('x-a, body'), 'reject')
case('selector is ":root"', setsel(':root'), 'reject')
case('selector is "ytd-app"', setsel('ytd-app'), 'reject')
case('selector 500 chars', setsel('x' * 500), 'accept')
case('selector 501 chars', setsel('x' * 501), 'reject')
case('selector with a brace', setsel('a{b}'), 'reject')
case('selector with __YTF_ placeholder', setsel('x__YTF_CONFIG__'), 'reject')
case('selector with "<"', setsel('a<b'), 'reject')
case('selector with unbalanced quote', setsel('a[href="x]'), 'reject')
case('selector with unbalanced paren', setsel(':is(a'), 'reject')
case('selector with RLO', setsel('a\u202eb'), 'reject')
case('selector missing group', mut(lambda o: o['selectors'].pop('title')), 'reject')
case('selectors is a list', mut(lambda o: o.__setitem__('selectors', [])), 'reject')
case('extra selector group is ignored', mut(lambda o: o['selectors'].__setitem__('zzz', ['body'])), 'accept')
# css
case('css 400000 chars', mut(lambda o: o.__setitem__('css', o['css'] + '/*' + 'a' * (400000 - len(o['css']) - 4) + '*/')), 'accept')
case('css 400001 chars', mut(lambda o: o.__setitem__('css', o['css'] + '/*' + 'a' * (400001 - len(o['css']) - 4) + '*/')), 'reject')
case('css blank', mut(lambda o: o.__setitem__('css', '  \n')), 'reject')
case('css number', mut(lambda o: o.__setitem__('css', 5)), 'reject')
case('css with NUL', setcss('\u0000'), 'reject')
case('css with TAB LF CR', setcss('\n\t\r/* ok */'), 'accept')
case('css rule *{...}', setcss('\n*{display:none}'), 'reject')
case('css rule body{...}', setcss('\nbody{display:none}'), 'reject')
case('css rule html, x-a{...}', setcss('\nhtml,x-a{display:none}'), 'reject')
case('css rule h\\74ml{...} (escape)', setcss('\nh\\74ml{display:none}'), 'reject')
case('css rule \\2a{...} (escape for *)', setcss('\n\\2a{display:none}'), 'reject')
case('css rule div span{...}', setcss('\ndiv span{display:none}'), 'reject')
case('css @import', setcss('\n@import "x";'), 'reject')
case('css @\\69mport (escape)', setcss('\n@\\69mport "x";'), 'reject')
case('css remote url(//x)', setcss('\nx-a{background:url(//evil.example/a.png)}'), 'reject')
case('css remote url("https://x")', setcss('\nx-a{background:url("https://evil.example/a.png")}'), 'reject')
case('css u\\72l(//x) (escape)', setcss('\nx-a{background:u\\72l(//evil.example/a.png)}'), 'reject')
case('css data: url', setcss('\nx-a{background:url(data:image/png;base64,AAAA)}'), 'accept')
case('css expression(', setcss('\nx-a{width:expression(1)}'), 'reject')
case('css </style>', setcss('\nx-a{content:"</style>"}'), 'reject')
case('css <!--', setcss('\n/* <!-- */'), 'reject')
case('css missing }', setcss('\nx-a{display:none'), 'reject')
case('css stray }', setcss('\n}'), 'reject')
case('css unterminated comment', setcss('\n/* x'), 'reject')
case('css brace inside string is not a brace', setcss('\nx-a::after{content:"}"}'), 'accept')
case('css RLO', setcss('\n/* \u202e */'), 'reject')
case('css 50000 nested "{" (stack bait)', setcss('\n' + 'x-a{' * 50000 + '}' * 50000), 'accept')

def run_gate(b):
    d = tempfile.mkdtemp(); f = os.path.join(d, 'c.json'); open(f, 'wb').write(b)
    outs = []
    for cmd in (['python3', os.path.join(HERE, 'precheck.py'), f],
                ['python3', os.path.join(R, 'tools', 'filters-publish-check.py'), f, '--floor', '0', '--bundled', f, '--presets-kt', '/nonexistent/Presets.kt']):
        try: p = subprocess.run(cmd, capture_output=True, text=True, timeout=60); outs.append((p.returncode == 0, (p.stdout + p.stderr).strip().splitlines()[-1:] or ['']))
        except Exception as e: outs.append((False, ['gate crashed: %s' % e]))
    return outs
POLICY = ('preset show "true"', 'preset show 1')   # the app accepts but reads them differently from what was written (string -> bool, number -> false): the gate must refuse
bad = mis = 0; verbose = '-v' in sys.argv; rows = []
for name, b, exp in C:
    try: apm.parse(b); got = 'accept'; why = ''
    except apm.Rej as e: got = 'reject'; why = str(e)
    except RecursionError: got = 'CRASH'; why = 'recursion'
    pc, pk = run_gate(b)
    gate_ok = pc[0] and pk[0]
    flag = ''
    if got != exp: flag = 'MODEL MISMATCH (model %s, read from source %s)' % (got, exp); mis += 1
    elif gate_ok and got == 'reject': flag = 'FAIL gate passes a list the app refuses (%s)' % why; bad += 1
    elif gate_ok and name.startswith(POLICY): flag = 'FAIL gate passes a preset "show" that is not a JSON boolean (the app silently coerces it)'; bad += 1
    rows.append((name, got, 'pass' if gate_ok else 'refuse', flag))
    if flag or verbose: print('%-70s app=%-6s gate=%-6s %s' % (name[:70], got, 'pass' if gate_ok else 'refuse', flag))
print('ran %d cases: %d gate-passes-what-app-refuses, %d model mismatches' % (len(C), bad, mis))
sys.exit(1 if (bad or mis) else 0)
