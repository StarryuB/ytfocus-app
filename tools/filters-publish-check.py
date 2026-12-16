#!/usr/bin/env python3
"""Run before signing / publishing a new filters.json. Exit 0 = every check passed, 1 = at least one failed (each failure is one line).

  tools/filters-publish-check.py CANDIDATE [--bundled FILE] [--live FILE] [--floor N] [--presets-kt FILE] [--quiet]

CANDIDATE   the file about to be signed and published.
--bundled   the copy shipped in the app (default: filters/filters.json of this repo). Must be byte for byte the candidate.
--live      the list published now: the version must be above it.
--floor     lowest version that may be published (default 13: the last version before this check existed). The app refuses version <= its floor.
--presets-kt  Presets.kt (default: the repo one): every preset keyword in the candidate must appear in it (the two lists must stay identical).

Checks mirror FilterList.parse (FilterList.kt): size, schema, selector groups, css braces (same algorithm as cssBalanced), preset limits.
Plus one rule the app does not enforce: a keyword that is too broad for a user (see HOSTILE below).
"""
import argparse, json, os, re, sys, unicodedata

HERE = os.path.dirname(os.path.abspath(__file__)); REPO = os.path.dirname(HERE)
MAX_BYTES = 1_000_000
KT = os.path.join(REPO, 'app/src/main/java/com/ytfocus/app/inject/FilterList.kt')
REQUIRED_FALLBACK = ["containers", "title", "channel", "shortsLink", "shortsTags", "searchResults", "searchCards",
                     "watchChannel", "watchChannelBar", "shortsChannel", "comments", "autonav", "guideTitle", "guideSection"]

def required_groups():
    try:
        s = open(KT, encoding='utf-8').read()
        m = re.search(r'val REQUIRED = listOf\((.*?)\)', s, re.S)
        g = re.findall(r'"([A-Za-z]+)"', m.group(1))
        return g or REQUIRED_FALLBACK
    except Exception:
        return REQUIRED_FALLBACK

def css_balanced(css):
    """Same algorithm as FilterList.cssBalanced."""
    d = 0; i = 0; n = len(css)
    isid = lambda c: c.isalnum() or c in '-_' or ord(c) > 127
    while i < n:
        c = css[i]
        if c == '/' and i + 1 < n and css[i + 1] == '*':
            e = css.find('*/', i + 2)
            if e < 0: return False
            i = e + 2
        elif c in '"\'':
            j = i + 1
            while j < n:
                x = css[j]
                if x == '\\': j += 2
                elif x == c: j += 1; break
                elif x == '\n': break
                else: j += 1
            i = min(j, n)
        elif c in 'uU' and css[i:i + 4].lower() == 'url(' and (i == 0 or not isid(css[i - 1])):
            k = i + 4
            while k < n and css[k].isspace(): k += 1
            if k < n and css[k] in '"\'': i += 4
            else:
                j = k
                while j < n and css[j] != ')': j += 2 if css[j] == '\\' else 1
                i = min(j + 1, n)
        elif c == '\\': i += 2
        elif c == '{': d += 1; i += 1
        elif c == '}':
            d -= 1
            if d < 0: return False
            i += 1
        else: i += 1
    return d == 0

def selector_problem(s):
    if not isinstance(s, str) or not s.strip(): return 'empty or not a string'
    if len(s) > 500: return 'longer than 500'
    if '__YTF_' in s: return 'contains a __YTF_ placeholder'
    if any(c in s for c in '{};<\n\r'): return 'contains one of { } ; < or a newline'
    p = b = 0; q = ''; esc = False
    for ch in s:
        if q:
            if esc: esc = False
            elif ch == '\\': esc = True
            elif ch == q: q = ''
            continue
        if ch in '"\'': q = ch
        elif ch == '(': p += 1
        elif ch == ')': p -= 1
        elif ch == '[': b += 1
        elif ch == ']': b -= 1
        if p < 0 or b < 0: return 'unbalanced brackets'
    if q or p or b: return 'unbalanced brackets or quote'
    return None

HOSTILE_MIN_PLAIN = 3   # a plain keyword (no =) matches as a substring: under 3 letters/digits it hits half of YouTube
HOSTILE_MIN_WORD = 2    # =word (whole word) or ^prefix: at least 2
def keyword_problem(kw):
    term = re.split(r'\s+!', kw.strip(), maxsplit=1)[0].strip()   # the part before the exclusions
    core = re.sub(r'^[=^]+', '', term)
    n = len(re.sub(r'\s+', '', core))   # symbols count: =c++ and =c# are 3 and 2
    if term.startswith('=') or term.startswith('^'):
        if n < HOSTILE_MIN_WORD: return 'whole-word/prefix keyword with %d character(s)' % n
    elif n < HOSTILE_MIN_PLAIN:
        return 'plain keyword with %d character(s) matches inside many words (use =word)' % n
    return None

def bad_char(c, allow_ws):
    # same rule as FilterList.strOk / precheck.py: Cc (css may keep TAB LF CR), unpaired surrogates, U+2028/2029, U+202A-202E, U+2066-2069
    o = ord(c)
    if unicodedata.category(c) == 'Cc' and not (allow_ws and c in '\n\t\r'): return True
    return 0xD800 <= o <= 0xDFFF or o in (0x2028, 0x2029) or 0x202A <= o <= 0x202E or 0x2066 <= o <= 0x2069

def walk_strings(v, path, out, allow_ws=False):
    if isinstance(v, str):
        for c in v:
            if bad_char(c, allow_ws): out.append('%s holds U+%04X, which the app refuses (control, line/paragraph separator or bidi control)' % (path, ord(c))); break
    elif isinstance(v, dict):
        for k, x in v.items():
            walk_strings(k, path + '{key}', out); walk_strings(x, path + '.' + str(k), out, allow_ws=(path == '$' and k == 'css'))
    elif isinstance(v, list):
        for i, x in enumerate(v): walk_strings(x, '%s[%d]' % (path, i), out)

def kt_literal(s):
    return s.replace('\\', '\\\\').replace('"', '\\"').replace('$', '\\$')

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('candidate'); ap.add_argument('--bundled', default=os.path.join(REPO, 'filters', 'filters.json'))
    ap.add_argument('--live'); ap.add_argument('--floor', type=int, default=13)
    ap.add_argument('--presets-kt', default=os.path.join(REPO, 'app/src/main/java/com/ytfocus/app/inject/Presets.kt'))
    ap.add_argument('--quiet', action='store_true')
    ap.add_argument('--allow-high-revoke', action='store_true', help='emergency: allow a revoke entry above the list\'s own version')
    a = ap.parse_args()
    bad = []
    raw = open(a.candidate, 'rb').read()
    if len(raw) >= MAX_BYTES: bad.append('size %d bytes, must be under %d' % (len(raw), MAX_BYTES))
    try:
        text = raw.decode('utf-8'); o = json.loads(text.lstrip('\ufeff'))
        if not isinstance(o, dict): raise ValueError('not an object')
    except Exception as e:
        print('FAIL not valid JSON/UTF-8: %s' % e); return 1
    walk_strings(o, '$', bad)
    if '\ufffd' in text: bad.append('contains U+FFFD (a broken encoding)')
    if o.get('schema') != 1: bad.append('schema must be 1')
    v = o.get('version')
    if not isinstance(v, int) or isinstance(v, bool) or not 1 <= v <= 1_000_000: bad.append('version must be an int in 1..1000000')
    else:
        floor = a.floor
        if v > 900_000: bad.append('version %d is near the cap 1000000: a list with a higher version can then never replace it (use a small step)' % v)
        if v <= floor: bad.append('version %d must be above the floor %d' % (v, floor))
        if v > 900_000: bad.append('version %d is within 100000 of the cap 1000000 (runaway counter); the app drops a list above 1000000 for ever' % v)
        if a.live:
            try:
                lv = json.load(open(a.live, encoding='utf-8'))['version']
                if v <= lv: bad.append('version %d must be above the live published version %d' % (v, lv))
                elif v - lv > 1000: bad.append('version %d is a jump of more than 1000 over the live version %d (a typo or a runaway counter)' % (v, lv))
                elif v - lv > 1000: bad.append('version jump %d -> %d is more than 1000 (typo? a bad high version blocks later fixes)' % (lv, v))
            except Exception as e: bad.append('cannot read --live: %s' % e)
    if 'revoke' in o:
        r = o['revoke']
        if not isinstance(r, list): bad.append('revoke must be a list of integers')
        else:
            if len(r) > 50: bad.append('revoke has %d entries, max 50 (the app drops the whole list otherwise)' % len(r))
            for x in r:
                if not isinstance(x, int) or isinstance(x, bool) or not 1 <= x <= 1_000_000: bad.append('revoke entry %r must be an int in 1..1000000' % (x,)); continue
                if isinstance(v, int) and not isinstance(v, bool):
                    if x == v: bad.append('revoke lists the list\'s own version %d (self revoke)' % x)
                    elif x > v and not a.allow_high_revoke: bad.append('revoke entry %d is above the list version %d: needs --allow-high-revoke (emergency only)' % (x, v))
    css = o.get('css')
    if not isinstance(css, str) or not css.strip(): bad.append('css missing or blank')
    else:
        if not css_balanced(css): bad.append('css: { } not balanced (missing or stray brace, or unterminated comment)')
        low = css.lower()
        if '</' in css or '<!--' in css or '@import' in low or 'expression(' in low: bad.append('css: contains </, <!--, @import or expression(')
    sel = o.get('selectors')
    if not isinstance(sel, dict): bad.append('selectors missing')
    else:
        for k in required_groups():
            g = sel.get(k)
            if not isinstance(g, list) or not g: bad.append('selectors.%s missing or empty' % k); continue
            if len(g) > 200: bad.append('selectors.%s has %d entries, max 200' % (k, len(g)))
            for s in g:
                pr = selector_problem(s)
                if pr: bad.append('selectors.%s: %r %s' % (k, s, pr))
    ps = o.get('presets', [])
    if not isinstance(ps, list): bad.append('presets must be a list'); ps = []
    if len(ps) > 50: bad.append('more than 50 presets')
    ids = set(); total = 0
    kt = None
    try: kt = open(a.presets_kt, encoding='utf-8').read()
    except Exception as e:
        # an unreadable Presets.kt used to leave kt=None, which silently skipped the keyword comparison for every
        # preset: the list then passed a check nobody ran. Say it instead.
        bad.append('cannot read Presets.kt (%s): %s' % (a.presets_kt, e))
    for p in ps:
        pid = p.get('id') if isinstance(p, dict) else None
        if not isinstance(pid, str) or not pid.strip(): bad.append('preset without an id'); continue
        if pid in ids: bad.append('duplicate preset id %r' % pid)
        ids.add(pid)
        kws = p.get('keywords')
        if not isinstance(kws, list): bad.append('preset %s: keywords must be a list' % pid); continue
        if len(kws) > 500: bad.append('preset %s: more than 500 keywords' % pid)
        total += len(kws)
        for kw in kws:
            if not isinstance(kw, str) or not kw.strip() or len(kw) > 200: bad.append('preset %s: bad keyword %r' % (pid, kw)); continue
            pr = keyword_problem(kw)
            if pr: bad.append("preset %s: %r %s" % (pid, kw, pr))
            if kt is not None and kt_literal(kw.strip()) not in kt: bad.append('preset %s: %r is not in Presets.kt (lists differ)' % (pid, kw))
    if total > 5000: bad.append('%d preset keywords, max 5000' % total)
    try:
        if open(a.bundled, 'rb').read() != raw: bad.append('bundled copy (%s) is not byte-identical to the candidate' % a.bundled)
    except Exception as e: bad.append('cannot read bundled copy: %s' % e)
    for pp in ps:
        if isinstance(pp, dict) and 'show' in pp and not isinstance(pp['show'], bool):
            bad.append('preset %s: show must be a JSON true/false (the app reads "true" as true and 1 as false)' % pp.get('id'))
    # the authoritative check: a port of FilterList.parse. Whatever it refuses, no phone takes, so the list must not be signed.
    try:
        import importlib.util
        sp = importlib.util.spec_from_file_location('app_parse_model', os.path.join(HERE, 'filters', 'app-parse-model.py'))
        apm = importlib.util.module_from_spec(sp); sp.loader.exec_module(apm); apm.parse(raw)
    except Exception as e:
        if type(e).__name__ == 'Rej': bad.append('the app would refuse this list (tools/filters/app-parse-model.py): %s' % e)
        else: bad.append('app-parse-model.py could not run: %r' % e)
    if bad:
        for b in bad: print('FAIL ' + b)
        if not a.quiet: print('filters-publish-check: %d problem(s), do not sign this file' % len(bad))
        return 1
    print('filters-publish-check OK: version %s, %d bytes' % (v, len(raw)))
    return 0

if __name__ == '__main__': sys.exit(main())
