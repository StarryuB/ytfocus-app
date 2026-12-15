#!/usr/bin/env python3
r"""Lint the rig QA probes (tools/rig-qa/*) against the app's own strings and DOM ids. Host only, no device, no gradle.

Why: QA probes hold UI strings, element ids, classes and log substrings. When the app changes them, the probe silently reports FAIL or a false 0
(lane/ytfjs-regression: probe read #ytf-js, which injection.js removes on purpose; lap8 looked for "Chứng chỉ HTTPS", now "Chứng chỉ").

Checks (each finding is printed as `DRIFT file:line kind text`; exit 1 if any):
  ui     lap8.py regex literals r'...': every alternative must exist in values/strings.xml or values-vi/strings.xml (anchored ^x$ = exact value,
         otherwise substring) or in injection.js. EXTERNAL_OK lists texts that belong to Android/YouTube, not to the app.
  id     getElementById('x') in probes: x must be emitted by injection.js / PageInjector.kt / injection.css, and must not be removed by injection.js itself
         (the `me.id === 'x'` self-removal).
  class  '.ytf-*' selectors in probes: the class must appear in injection.js or injection.css.
  text   the notice regex in qa136.py (VI/EN alternatives): each must appear in injection.js (\\uXXXX escapes are decoded first).
  log    qa_lap9.sh: `for k in '...'` substrings must appear in app/src/main/java; `logcat -s TAGS`: each tag must appear as a string literal there.
  ui-text-* in the other scripts: `uidump.sh 'A|B'`, `tap_text "X"`, `tap(n, r'..')`, `re.search(r'..')` and `grep -o "A\\|B"` on ui.xml. A group is DRIFT only when NONE of its alternatives is in strings.xml (EN/VI) or injection.js, so EN|VI pairs are fine; Android system UI is in UI_EXTERNAL.
  rig    the other rig scripts (tools/rig*.sh|py|js, tools/rig/*, and /tmp/rig_*.sh if present on this host): logcat tags, `logs | grep` strings,
         log regexes (re.compile(r'TAG\s*:\s*text')), Android components ($PKG/.X must be in AndroidManifest.xml), intent actions ($PKG.START),
         the default proxy port. Reported as DRIFT with the same kinds (log-tag, log-substring, log-regex, component, action, port).
  twins  (only with --en-twins, or as a count line) a lap8 regex that matches a VI string must also contain that string's EN value, else an EN rig cannot match it.
Exit 1 also when fewer than YTF_MIN_PROBE_ITEMS (default 20) items were checked (empty tree = not green).
Usage: probe_lint.py [--root REPO] [--probes DIR] [--extra FILE_OR_GLOB ...] [--en-twins] [--self-test]
"""
import re, sys, os, argparse, html

EXTERNAL_OK = {  # absence probes: the probe asserts the text is NOT on the Home screen (C6), so it is not required to be an app string
    'QUIC',
}
UI_EXTERNAL = {  # Android system UI the rig taps (file picker, VPN consent dialog, Settings), not app strings
    'Cancel', 'Confirm', 'More security & privacy', 'Connection request', 'Yêu cầu kết nối',
}
ABSENT_OK = {  # the probe counts these on the page and expects 0: injection.js inserts no notice in place of a hidden
                # container ("Nothing is inserted in place of a hidden container - no notice"), so the text is not an app string
    'Đã ẩn bởi bộ lọc YTFocus', 'Hidden by YTFocus filter', 'Kết quả đã bị ẩn', 'Results hidden',
}
SYSTEM_LOG_OK = {  # Android system log text, grepped from the whole logcat, never in app code
    'ForegroundServiceDidNotStart', 'ForegroundServiceDidNotStartInTime',
}
ALT_MAP = {  # probe text that is a prefix of a longer app string with a placeholder; value = the part that must exist
    'chưa được lọc: 0': 'chưa được lọc', 'without filtering: 0': 'without filtering', '%1$d': '%1$d',
}

def read(p):
    try: return open(p, encoding='utf-8').read()
    except FileNotFoundError: return ''

def unesc_js(s): return re.sub(r'\\u([0-9a-fA-F]{4})', lambda m: chr(int(m.group(1), 16)), s)

def load_strings(path, named=False):
    out = {} if named else []
    for m in re.finditer(r'<string[^>]*?name="([^"]+)"[^>]*>(.*?)</string>', read(path), re.S):
        v = html.unescape(m.group(2)); v = v.replace("\\'", "'").replace('\\"', '"').replace('\\n', '\n').replace('\\@', '@')
        v = re.sub(r'<[^>]+>', '', v)
        if named: out[m.group(1)] = v
        else: out.append(v)
    return out

def alts(rx):
    """regex literal -> list of (text, anchored). Only plain-text alternatives; anything with real regex syntax is skipped."""
    s = rx.replace('(', '').replace(')', '')
    res = []
    for a in s.split('|'):
        anch = a.startswith('^') and a.endswith('$')
        a = a.lstrip('^'); a = a[:-1] if a.endswith('$') and not a.endswith('\\$') else a
        a = re.sub(r'\\(.)', r'\1', a)
        if re.search(r'[\[\]*+?{}\\]', a) or not a.strip(): continue
        res.append((a, anch))
    return res

def lint(root, probes, extra=None):
    A = root + '/app/src/main/'
    js = unesc_js(read(A + 'assets/injection.js')); css = read(A + 'assets/injection.css')
    pi = read(A + 'java/com/ytfocus/app/inject/PageInjector.kt')
    en = load_strings(A + 'res/values/strings.xml'); vi = load_strings(A + 'res/values-vi/strings.xml')
    allv = en + vi
    en_named = load_strings(A + 'res/values/strings.xml', True); vi_named = load_strings(A + 'res/values-vi/strings.xml', True); twins = []
    java = ''
    for d, _, fs in os.walk(A + 'java'):
        for f in fs:
            if f.endswith('.kt') or f.endswith('.java'): java += read(os.path.join(d, f)) + '\n'
    java_l = java.lower()
    removed = set(re.findall(r"me\.id === '([^']+)'", js))
    findings = []; checked = 0
    def bad(f, ln, kind, txt): findings.append(f'DRIFT {os.path.basename(f)}:{ln} {kind} {txt}')
    manifest = read(A + '../AndroidManifest.xml') or read(A + 'AndroidManifest.xml')
    files = [os.path.join(probes, f) for f in sorted(os.listdir(probes))]
    import glob
    ex = []
    for g in (extra or []): ex += sorted(glob.glob(g))
    rigf = [x for x in ex if os.path.isfile(x)]
    for idx, fp in enumerate(files + rigf):
        f = os.path.basename(fp); is_extra = idx >= len(files)
        if not os.path.isfile(fp) or f == 'probe_lint.py' or f.endswith('.pyc') or f == 'rig-ca-flow-parse-test.py' or f.startswith('test_'): continue
        body = read(fp)
        if is_extra:
            for m in re.finditer(r"getElementById\(\\?'(ytf-[^'\\]+)\\?'\)|getElementById\(\\?\"(ytf-[^\"\\]+)\\?\"\)", body):
                i = m.group(1) or m.group(2); checked += 1; ln = body[:m.start()].count('\n') + 1
                if not (i in js or i in css or i in pi): bad(fp, ln, 'id-missing', i)
                elif i in removed: bad(fp, ln, 'id-removed-by-injection.js', i)
            for m in re.finditer(r"[\"'(,\s]\.(ytf-[a-z0-9-]+)", body):
                c = m.group(1); checked += 1
                if c not in js and c not in css: bad(fp, body[:m.start()].count('\n') + 1, 'class-missing', c)
            for m in re.finditer(r"\$PKG/(\.[\w.]+)|com\.ytfocus\.app/(\.[\w.]+)", body):
                c = m.group(1) or m.group(2); checked += 1
                if f'android:name="{c}"' not in manifest: bad(fp, body[:m.start()].count('\n') + 1, 'component', c)
            for m in re.finditer(r"\$PKG\.([A-Z_]+)\b", body):
                a = f'com.ytfocus.app.{m.group(1)}'; checked += 1
                if f'"{a}"' not in java: bad(fp, body[:m.start()].count('\n') + 1, 'action', a)
            for m in re.finditer(r"PROXY_PORT:-(\d+)", body):
                checked += 1
                if m.group(1) not in java: bad(fp, body[:m.start()].count('\n') + 1, 'port', m.group(1))
            if 'logcat' in body:
                for m in re.finditer(r"re\.compile\(r'(?:[^'\\]|\\.)*'\)", body):
                    lit = m.group(0)[len("re.compile(r'"):-2]
                    ln = body[:m.start()].count('\n') + 1
                    mm = re.match(r"([A-Za-z][\w-]*)\\s\*:\\s\*([^\\()\[]*)", lit)
                    if mm:
                        checked += 1
                        if f'"{mm.group(1)}"' not in java: bad(fp, ln, 'log-tag', mm.group(1))
                        lead = mm.group(2).rstrip()
                        if lead and lead not in java: bad(fp, ln, 'log-regex', lead)
                    elif re.fullmatch(r"[\w-]+", lit):
                        checked += 1
                        if lit not in java: bad(fp, ln, 'log-regex', lit)
            svars = {}
            for m in re.finditer(r"^\s*(?:local\s+|export\s+)?([A-Za-z_]\w*)=([\"'])([^$`]*?)\2\s*(?:;|$|#)", body, re.M): svars.setdefault(m.group(1), []).append(m.group(3))
            for m in re.finditer(r"\bfor\s+([A-Za-z_]\w*)\s+in\s+((?:\"[^\"$]*\"|'[^'$]*'|[^\s;$\"']+)(?:\s+(?:\"[^\"$]*\"|'[^'$]*'|[^\s;$\"']+))*)\s*;", body):
                svars.setdefault(m.group(1), []).extend(x[0] or x[1] or x[2] for x in re.findall(r"\"([^\"]*)\"|'([^']*)'|([^\s]+)", m.group(2)))
            def expand(s):
                """-> list of strings with $X / ${X} replaced by every known value; [] if any variable is unknown."""
                outs = [s]
                for v in set(re.findall(r"\$\{?([A-Za-z_]\w*)\}?", s)):
                    if v not in svars: return []
                    outs = [re.sub(r"\$\{?" + v + r"\}?", lambda _m, val=val: val, o) for o in outs for val in svars[v]]
                return outs
            for ln, line in enumerate(body.split('\n'), 1):
                if line.lstrip().startswith('#'): continue
                groups = []
                for m in re.finditer(r"uidump\.sh\s+(?:'([^']+)'|\"([^\"]+)\")", line): groups.append((m.group(1) or m.group(2), True, 'uidump'))
                for m in re.finditer(r"tap_text\s+[\"']([^\"']+)[\"']", line): groups.append((m.group(1), True, 'tap_text'))
                for m in re.finditer(r"(?:tap\(\w+,\s*|re\.search\()r'([^']+)'(?:,\s*re\.I)?", line): groups.append((m.group(1), 'ui.xml' in body and ('(?i)' in m.group(1) or 're.I' in m.group(0) or True), 're'))
                if 'ui.xml' in line:
                    for m in re.finditer(r"grep -o(?:E)? [\"']([^\"']+)[\"']", line):
                        if 'text=' in m.group(1): continue
                        groups.append((m.group(1).replace('\\|', '|'), True, 'grep'))
                groups = [(e, ci, how) for rx, ci, how in groups for e in (expand(rx) if '$' in rx else [rx])]
                for rx, ci, how in groups:
                    al = [a for a, _ in alts(rx.replace('(?i)', ''))]
                    al = [a for a in al if len(a) >= 3 and re.search(r'[^\W\d_]', a) and not re.search(r'[<>=]', a)]
                    if not al: continue
                    checked += 1
                    low = [v.lower() for v in allv]; jsl = js.lower()
                    def known(a): return any(a.lower() in v for v in low) or a.lower() in jsl
                    if not any(known(a) for a in al):
                        if any(a in UI_EXTERNAL for a in al): continue
                        bad(fp, ln, 'ui-text-' + how, '|'.join(al))
                for m in re.finditer(r"logs \| grep -[a-z]+ \"([^\"]+)\"", line):
                    k = m.group(1); checked += 1
                    if k not in SYSTEM_LOG_OK and k.lower() not in java_l: bad(fp, ln, 'log-substring', k)
                m = re.search(r"logcat\b[^\n]*?\s-s\s+([A-Za-z][\w-]*(?:\s+[A-Za-z][\w-]*)*?)\s*(?:2>|\||\)|$)", line)
                if m:
                    for tg in m.group(1).split():
                        checked += 1
                        if f'"{tg}"' not in java: bad(fp, ln, 'log-tag', tg)
            continue
        for ln, line in enumerate(body.split('\n'), 1):
            if f.endswith('.py') and f.startswith('lap8'):
                for m in re.finditer(r"\br'((?:[^'\\]|\\.)*)'", line):
                    al = alts(m.group(1))
                    for a, anch in al:
                        if a in EXTERNAL_OK: continue
                        # every string whose VI value carries this text is a candidate owner: the same VI words can sit in
                        # two strings (a skipped-page line and the no-pages warning), and an EN twin of either one is enough
                        cands_ = [(nm, en_named[nm]) for nm, vv in vi_named.items()
                                  if (vv == a if anch else a in vv) and nm in en_named and en_named[nm] != vv]
                        if cands_ and not any(any((x == ev if xa else (x in ev or ev in x)) for x, xa in al) for _, ev in cands_):
                            twins.append(f'NOTE {os.path.basename(fp)}:{ln} no-en-twin {a!r} (EN: {cands_[0][1]!r}, string {cands_[0][0]})')
                        if a in EXTERNAL_OK: continue
                        checked += 1; a = ALT_MAP.get(a, a); anch = anch and a not in ALT_MAP.values()
                        ok = any(v == a for v in allv) if anch else (any(a in v for v in allv) or a in js)
                        if not ok: bad(fp, ln, 'ui-anchored' if anch else 'ui', a)
            if f.endswith('.py'):
                for m in re.finditer(r"getElementById\('([^']+)'\)", line):
                    i = m.group(1); checked += 1
                    if not (i in js or i in css or i in pi): bad(fp, ln, 'id-missing', i)
                    elif i in removed: bad(fp, ln, 'id-removed-by-injection.js', i)
                for m in re.finditer(r"['\"(,]\.(ytf-[a-z0-9-]+)", line):
                    c = m.group(1); checked += 1
                    if c not in js and c not in css: bad(fp, ln, 'class-missing', c)
                m = re.search(r"\brx=/(.*?)/[a-z]*;", line)
                if m:
                    for a, _ in alts(m.group(1)):
                        checked += 1
                        if a not in ABSENT_OK and a not in js: bad(fp, ln, 'notice-text', a)
            if f.endswith('.sh'):
                m = re.search(r"for k in ((?:'[^']*'\s*)+);", line)
                if m:
                    for k in re.findall(r"'([^']*)'", m.group(1)):
                        checked += 1
                        if k not in SYSTEM_LOG_OK and k.lower() not in java_l: bad(fp, ln, 'log-substring', k)
                m = re.search(r"logcat\s+-d\s+-s\s+([A-Za-z0-9_\- ]+?)\s+2>", line)
                if m:
                    for t in m.group(1).split():
                        checked += 1
                        if f'"{t}"' not in java: bad(fp, ln, 'log-tag', t)
    lint.twins = twins
    findings = list(dict.fromkeys(findings))  # a file both in the probe dir and in --extra is reported once
    return findings, checked

def self_test(root, probes, extra=None):
    import tempfile, shutil
    f, n = lint(root, probes, extra)
    assert not f, 'current probes must be clean: ' + str(f)
    t = tempfile.mkdtemp()
    try:
        for x in os.listdir(probes):
            if os.path.isfile(probes + '/' + x): shutil.copy(probes + '/' + x, t)
        p = t + '/lap8.py'; s = read(p)
        s += "\nhas(n,r'^Chứng chỉ HTTPS$')\nhas(n,r'^Khong co that nhu nay$')\n"; open(p, 'w').write(s)
        p = t + '/qa136.py'; s = read(p) + "\nX=\"document.getElementById('ytf-js'); document.getElementById('ytf-nope'); document.querySelector('.ytf-nope-cls')\"\n"; open(p, 'w').write(s)
        p = t + '/qa_lap9.sh'; s = read(p) + "\nfor k in 'zz-no-such-log' ; do echo; done\nL=$($A logcat -d -s NoSuchTag 2>/dev/null)\n"; open(p, 'w').write(s)
        open(t + '/rig-x.sh', 'w').write('PKG=com.ytfocus.app\nSVC="$PKG/.vpn.NoSuchService"\nrsh "am startservice -a $PKG.NOPE"\nPORT=${PROXY_PORT:-49999}\nlogs | grep -c "zz no such text"\n$ADB logcat -d -s NoTag 2>/dev/null\n./uidump.sh \'zz nonexist uidump\'\ntap_text "zz nonexist taptext"\nr=tap(n,r\'zz nonexist tapre\')\nre.search(r\'zz nonexist research\',t)\nadb shell cat /sdcard/ui.xml | grep -o "zz nonexist grep\\|zz other"\nXV="zz nonexist var"\ntap_text "$XV"\nfor L in "zz nonexist loop"; do tap_text "${L}"; done\nOKV="Back"\ntap_text "$OKV"\n')
        open(t + '/rig-y.py', 'w').write("# logcat\nR = re.compile(r'NoTag2\\s*:\\s*never logged (\\d+)')\nQ = re.compile(r'never-logged-literal')\n")
        f2, _ = lint(root, t, [t + '/rig-x.sh', t + '/rig-y.py'])
        kinds = {x.split()[2] for x in f2}
        want = {'ui-anchored', 'id-removed-by-injection.js', 'id-missing', 'class-missing', 'log-substring', 'log-tag', 'component', 'action', 'port', 'log-regex', 'ui-text-uidump', 'ui-text-tap_text', 'ui-text-re', 'ui-text-grep'}
        names = [x for x in f2 if x.split()[2] == 'ui-text-tap_text']
        assert any('zz nonexist var' in x for x in names) and any('zz nonexist loop' in x for x in names), 'shell variable / loop value not resolved: ' + str(names)
        assert not any(x.endswith(' Back') for x in f2), 'a variable holding a known app string was flagged'
        assert want <= kinds, f'lint missed kinds {want - kinds}; got {sorted(kinds)}'
    finally: shutil.rmtree(t)
    print(f'probe_lint self-test ok ({n} items checked clean, mutated copy flagged {len(f2)})')

if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    here = os.path.dirname(os.path.abspath(__file__))
    ap.add_argument('--root', default=os.path.normpath(here + '/../..')); ap.add_argument('--probes', default=here); ap.add_argument('--self-test', action='store_true'); ap.add_argument('--en-twins', action='store_true', help='also fail on VI regexes without an EN alternative (use when the rig runs in EN)')
    ap.add_argument('--extra', nargs='*', default=None, help='other rig scripts (globs); default: tools/rig*.sh|py|js, tools/rig/* (add scripts outside the repo, such as /tmp/rig_*.sh, only by passing them here)')
    a = ap.parse_args()
    if a.extra is None: a.extra = [a.root + '/tools/rig*.sh', a.root + '/tools/rig*.py', a.root + '/tools/rig*.js', a.root + '/tools/rig/*.sh', a.root + '/tools/rig/*.py']
    if a.self_test: self_test(a.root, a.probes, a.extra); sys.exit(0)
    f, n = lint(a.root, a.probes, a.extra)
    tw = lint.twins
    if a.en_twins:
        f = f + tw
    mn = int(os.environ.get('YTF_MIN_PROBE_ITEMS', '20'))
    if n < mn: f = f + [f'DRIFT probe_lint saw only {n} items (< {mn}): wrong --root/--probes, or the probes lost their checks (vacuous green)']
    print('\n'.join(f) if f else f'probe_lint: {n} probe items checked, no drift')
    if tw and not a.en_twins: print(f'probe_lint: {len(tw)} VI-only regex(es) with no EN twin (lap8 is VI-locale by design; run --en-twins before an EN rig run)')
    sys.exit(1 if [x for x in f if x.startswith(("DRIFT", "NOTE"))] else 0)
