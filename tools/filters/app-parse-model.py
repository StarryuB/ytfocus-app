#!/usr/bin/env python3
"""Python model of FilterList.parse (FilterList.kt) for hostile-input tests. NOT the app: a port read from the Kotlin source, run on the rig host (no JVM here).
Usage: app-parse-model.py FILE      exit 0 = the app would accept (prints ACCEPT ...), 1 = REJECT <reason>.
Android org.json differences that Python cannot show (read, not run): the app's parser is lenient (comments, single quotes, unquoted strings, trailing text after the object)
so it accepts MORE syntax than json.loads; a key set to null is removed (modelled below); a duplicate key keeps the last value (modelled)."""
import json, re, sys, unicodedata

MAX_BYTES, MAX_VERSION, MAX_DEPTH, MAX_PRESETS, MAX_KW_TOTAL, MAX_REVOKE = 1_000_000, 1_000_000, 16, 50, 5000, 50
REQUIRED = ["containers", "title", "channel", "shortsLink", "shortsTags", "searchResults", "searchCards",
            "watchChannel", "watchChannelBar", "shortsChannel", "comments", "autonav", "guideTitle", "guideSection"]
EVERYTHING = re.compile(r'^(\*|html|body|head|:root|ytd-app|ytm-app|ytd-page-manager)$', re.I)
GENERIC_TAG = re.compile(r'^(div|span|a|p|li|ul|ol|img|section|main|header|footer|nav|button|input|svg|path)$', re.I)
REMOTE_URL = re.compile(r'url\(\s*[\'"]?\s*(https?:)?//', re.I)
SEP = re.compile(r'[\s>+~]+')
class Rej(Exception): pass
def rej(m): raise Rej(m)

def depth_ok(t):
    d = 0; ins = esc = False
    for ch in t:
        if ins:
            if esc: esc = False
            elif ch == '\\': esc = True
            elif ch == '"': ins = False
            continue
        if ch == '"': ins = True
        elif ch in '{[':
            d += 1
            if d > MAX_DEPTH: return False
        elif ch in '}]': d -= 1
    return True

def str_ok(s, allow_ws=False):
    for c in s:
        o = ord(c)
        if unicodedata.category(c) == 'Cc' and not (allow_ws and c in '\n\t\r'): return False
        if o in (0x2028, 0x2029) or 0x202A <= o <= 0x202E or 0x2066 <= o <= 0x2069 or 0xD800 <= o <= 0xDFFF: return False
    return True

def is_ws(c): return c.isspace() or unicodedata.category(c) == 'Zs'
def kt_trim(s):
    a, b = 0, len(s)
    while a < b and is_ws(s[a]): a += 1
    while b > a and is_ws(s[b - 1]): b -= 1
    return s[a:b]
def is_hex(c): return c in '0123456789abcdefABCDEF'
def is_ident(c): return c.isalnum() or c in '-_' or ord(c) > 127

def css_balanced(css):
    d = i = 0; n = len(css)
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
        elif c in 'uU' and css[i:i + 4].lower() == 'url(' and (i == 0 or not is_ident(css[i - 1])):
            k = i + 4
            while k < n and is_ws(css[k]): k += 1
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

def decode_escapes(css):
    if '\\' not in css: return css
    out = []; n = len(css); i = 0
    while i < n:
        c = css[i]
        if c != '\\': out.append(c); i += 1; continue
        if i + 1 >= n: i += 1; continue
        e = css[i + 1]
        if is_hex(e):
            j = i + 1
            while j < n and j < i + 7 and is_hex(css[j]): j += 1
            cp = int(css[i + 1:j], 16)
            if j < n and is_ws(css[j]): j += 1
            out.append(chr(cp) if 1 <= cp <= 0x10FFFF and not 0xD800 <= cp <= 0xDFFF else '\ufffd'); i = j
        elif e in '\n\r': i += 2
        else: out.append(e); i += 2
    return ''.join(out)

def css_preludes(css):
    out = []; pre = []; n = len(css); i = 0
    while i < n:
        c = css[i]
        if c == '/' and i + 1 < n and css[i + 1] == '*':
            e = css.find('*/', i + 2)
            if e < 0: pre.append('/*'); i += 2
            else: pre.append(' '); i = e + 2
        elif c in '"\'':
            j = i + 1
            while j < n:
                x = css[j]
                if x == '\\': j += 2
                elif x == c: j += 1; break
                elif x == '\n': break
                else: j += 1
            pre.append(c + c); i = min(j, n)
        elif c in 'uU' and css[i:i + 4].lower() == 'url(' and (i == 0 or not is_ident(css[i - 1])):
            k = i + 4
            while k < n and is_ws(css[k]): k += 1
            if k < n and css[k] in '"\'': pre.append('url('); i += 4
            else:
                j = k
                while j < n and css[j] != ')': j += 2 if css[j] == '\\' else 1
                pre.append('url()'); i = min(j + 1, n)
        elif c == '\\':
            if i + 1 >= n: i += 1
            elif is_hex(css[i + 1]):
                j = i + 1
                while j < n and j < i + 7 and is_hex(css[j]): j += 1
                cp = int(css[i + 1:j], 16)
                if j < n and is_ws(css[j]): j += 1
                pre.append(chr(cp) if 1 <= cp <= 0x10FFFF and not 0xD800 <= cp <= 0xDFFF else '\ufffd'); i = j
            else: pre.append(css[i + 1]); i += 2
        elif c == '{': out.append(kt_trim(''.join(pre))); pre = []; i += 1
        elif c == '}': pre = []; i += 1
        else: pre.append(c); i += 1
    return out

def trailing_groups_start(s):
    n = len(s); ok = [False] * (n + 1); ok[n] = True
    nxt_p = [-1] * (n + 2); nxt_s = [-1] * (n + 2)
    for i in range(n - 1, -1, -1):
        nxt_p[i] = i if s[i] == ')' else nxt_p[i + 1]
        nxt_s[i] = i if s[i] == ']' else nxt_s[i + 1]
    for p in range(n - 1, -1, -1):
        any_ = False
        if s[p] == '[':
            e = nxt_s[p + 1]
            if e >= 0 and ok[e + 1]: any_ = True
        elif s[p] == ':':
            q = p + 1
            while q < n and (('a' <= s[q] <= 'z') or ('A' <= s[q] <= 'Z') or s[q] == '-'): q += 1
            if q > p + 1:
                if ok[q]: any_ = True
                if q < n and s[q] == '(':
                    e = nxt_p[q + 1]
                    if e >= 0 and ok[e + 1]: any_ = True
        ok[p] = any_
    for p in range(n):
        if ok[p]: return p
    return n

def matches_everything(sel):
    if EVERYTHING.match(sel): return True
    segs = [x for x in SEP.split(sel) if x]
    if not segs: return False
    last = segs[-1]; core = last[:trailing_groups_start(last)]
    return (bool(core) and core != last and bool(EVERYTHING.match(core))) or (not core and last.startswith(':')) or bool(EVERYTHING.match(last)) or all(GENERIC_TAG.match(x) or EVERYTHING.match(x) for x in segs)

def split_top(sel):
    out = []; d = 0; q = ''; esc = False; st = 0
    for i, ch in enumerate(sel):
        if q:
            if esc: esc = False
            elif ch == '\\': esc = True
            elif ch == q: q = ''
            continue
        if ch in '"\'': q = ch
        elif ch in '([': d += 1
        elif ch in ')]': d -= 1
        elif ch == ',' and d == 0: out.append(sel[st:i]); st = i + 1
    out.append(sel[st:]); return out

def selector_ok(sel):
    if not sel.strip() or len(sel) > 500 or not str_ok(sel): return False
    if '__YTF_' in sel or any(c in sel for c in '{};<\n\r'): return False
    p = b = 0; q = ''; esc = False
    for ch in sel:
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
        if p < 0 or b < 0: return False
    if q or p or b: return False
    return not any(matches_everything(kt_trim(x)) for x in split_top(sel))

BAD = ('</', '<!--', '@import', 'expression(')
def css_ok(css):
    if not css_balanced(css): return False
    low = css.lower()
    if any(x in low for x in BAD) or REMOTE_URL.search(css): return False
    dec = decode_escapes(css)
    if dec != css:
        dl = dec.lower()
        if any(x in dl for x in BAD) or REMOTE_URL.search(dec): return False
    for pre in css_preludes(css):
        if pre.startswith('@'): continue
        if any(matches_everything(kt_trim(x)) for x in pre.split(',')): return False
    return True

def small_int(v, mx):
    if isinstance(v, bool) or not isinstance(v, int): return None
    return v if 1 <= v <= mx else None

def android_object(pairs):
    d = {}
    for k, v in pairs:
        if v is None: d.pop(k, None)   # org.json: put(name, null) removes the key
        else: d[k] = v
    return d

def opt_boolean(v):
    if isinstance(v, bool): return v
    if isinstance(v, str) and v.lower() in ('true', 'false'): return v.lower() == 'true'
    return False

def parse(raw):
    if len(raw) > MAX_BYTES: rej('over 1000000 bytes')
    try: text = raw.decode('utf-8')
    except UnicodeDecodeError: rej('not strict UTF-8')
    if len(text) > MAX_BYTES: rej('over 1000000 chars')
    text = text[1:] if text.startswith('\ufeff') else text
    if '\ufffd' in text: rej('U+FFFD')
    if not depth_ok(text): rej('nesting deeper than %d' % MAX_DEPTH)
    try: o = json.loads(text, object_pairs_hook=android_object, parse_constant=lambda c: 'NaN-literal')
    except Exception as e: rej('JSON: %s' % e)
    if not isinstance(o, dict): rej('top level is not an object')
    if small_int(o.get('schema'), 1) != 1: rej('schema')
    version = small_int(o.get('version'), MAX_VERSION)
    if version is None: rej('version')
    css = o.get('css')
    if not isinstance(css, str): rej('css not a string')
    if not css.strip() or len(css) > 400_000: rej('css blank or over 400000 chars')
    if not str_ok(css, True): rej('css has a forbidden character')
    if not css_ok(css): rej('css refused (braces, </, @import, expression(, remote url, or a match-everything rule)')
    sel = o.get('selectors')
    if not isinstance(sel, dict): rej('selectors')
    for k in REQUIRED:
        a = sel.get(k)
        if not isinstance(a, list) or not a or len(a) > 200: rej('selectors.%s' % k)
        for s in a:
            if not isinstance(s, str) or not selector_ok(s): rej('selectors.%s entry %r' % (k, s))
    disabled = False
    if 'disabled' in o:
        if not isinstance(o['disabled'], bool): rej('disabled not a boolean')
        disabled = o['disabled']
    revoke = []
    if 'revoke' in o:
        ra = o['revoke']
        if not isinstance(ra, list): rej('revoke not a list')
        if len(ra) > MAX_REVOKE: rej('revoke over 50')
        for r in ra:
            r = small_int(r, MAX_VERSION)
            if r is None: rej('revoke entry')
            if r == version: rej('revoke names own version')
            revoke.append(r)
    pa = o.get('presets', [])
    if not isinstance(pa, list): pa = []   # optJSONArray gives null for a non-array: the app takes an EMPTY preset list
    if len(pa) > MAX_PRESETS: rej('presets over 50')
    total = 0; ids = set(); presets = []
    for p in pa:
        if not isinstance(p, dict): rej('preset not an object')
        pid = p.get('id')
        if not isinstance(pid, str): rej('preset id')
        ka = p.get('keywords')
        if not isinstance(ka, list): rej('preset keywords')
        if not pid.strip() or not str_ok(pid) or len(ka) > 500 or pid in ids: rej('preset id/keywords limits')
        ids.add(pid); total += len(ka)
        if total > MAX_KW_TOTAL: rej('keywords over 5000')
        kws = []
        for k in ka:
            if not isinstance(k, str): rej('keyword not a string')
            kws.append(kt_trim(k))
        if any(not k or len(k) > 200 or not str_ok(k) for k in kws): rej('keyword empty, over 200 or forbidden char')
        presets.append((pid, opt_boolean(p.get('show')), kws))
    return {'version': version, 'disabled': disabled, 'revoke': revoke, 'presets': presets}

if __name__ == '__main__':
    try:
        r = parse(open(sys.argv[1], 'rb').read())
        print('ACCEPT version=%d presets=%d disabled=%s' % (r['version'], len(r['presets']), r['disabled'])); sys.exit(0)
    except Rej as e:
        print('REJECT: %s' % e); sys.exit(1)
