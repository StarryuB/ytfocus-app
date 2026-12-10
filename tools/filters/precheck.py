#!/usr/bin/env python3
"""Pre-sign check of filters.json, mirroring what the app (FilterList.parse + FilterVerifier) will accept.
Usage: precheck.py FILE [--same-as OTHER] [--sig SIGFILE] [--allow-disabled]
Exit 0 and "PRECHECK OK" only when every check passes. Stdlib only. It does not replace FilterListTest (the real parser)."""
import argparse, base64, binascii, json, sys, unicodedata

MAX_BYTES, MAX_VERSION = 1_000_000, 1_000_000
errs = []
def bad(m): errs.append(m)

def bad_char(c, allow_ws):
    """Same rule as FilterList.strOk in the app: refuse Cc (css may keep TAB, LF, CR), unpaired surrogates, U+2028/2029, U+202A-202E, U+2066-2069.
    Other Cf (ZWSP, ZWNJ, ZWJ, LRM/RLM, 00AD, 2060, FE0F) and Mn are allowed. Applies to the decoded strings, so \\u2028 escapes are caught too."""
    o = ord(c)
    if unicodedata.category(c) == "Cc" and not (allow_ws and c in "\n\t\r"): return True
    return 0xD800 <= o <= 0xDFFF or o in (0x2028, 0x2029) or 0x202A <= o <= 0x202E or 0x2066 <= o <= 0x2069

def walk_strings(v, path, allow_ws=False):
    if isinstance(v, str):
        for i, c in enumerate(v):
            if bad_char(c, allow_ws): bad("%s[%d] holds U+%04X, which the app refuses (control, line/paragraph separator or bidi control)" % (path, i, ord(c))); break
    elif isinstance(v, dict):
        for k, x in v.items():
            walk_strings(k, path + "{key}"); walk_strings(x, path + "." + str(k), allow_ws=(path == "$" and k == "css"))
    elif isinstance(v, list):
        for i, x in enumerate(v): walk_strings(x, "%s[%d]" % (path, i))

ap = argparse.ArgumentParser()
ap.add_argument("file"); ap.add_argument("--same-as"); ap.add_argument("--sig"); ap.add_argument("--allow-disabled", action="store_true")
a = ap.parse_args()
raw = open(a.file, "rb").read()
if raw.startswith(b"\xef\xbb\xbf"): bad("starts with a UTF-8 BOM (the signature would cover it; do not emit one)")
if b"\r" in raw: bad("contains CR: line endings must be LF only (git or an editor may have converted them)")
if len(raw) > MAX_BYTES: bad("larger than %d bytes: the app rejects the whole list" % MAX_BYTES)
if not raw.endswith(b"\n") or raw.endswith(b"\n\n"): bad("must end with exactly one LF")
try:
    text = raw.decode("utf-8")
except UnicodeDecodeError as e:
    bad("not valid UTF-8: %s" % e); text = ""
if "\ufffd" in text: bad("contains U+FFFD")
o = None
try:
    o = json.loads(text)
except Exception as e:
    bad("not valid JSON: %s" % e)
if isinstance(o, dict):
    if o.get("schema") != 1 or type(o.get("schema")) is not int: bad("schema must be the integer 1")
    v = o.get("version")
    if not isinstance(v, int) or isinstance(v, bool) or not (0 < v <= MAX_VERSION): bad("version must be an integer from 1 to %d" % MAX_VERSION)
    c = o.get("css")
    if not isinstance(c, str) or not c.strip() or len(c) > 400_000: bad("css must be a non-empty string up to 400000 chars")
    walk_strings(o, "$")
    d = o.get("disabled", False)
    if not isinstance(d, bool): bad("disabled must be a boolean")
    elif d and not a.allow_disabled: bad("disabled is true: this list switches the filter off for every phone. Pass --allow-disabled only for a deliberate kill switch")
    print("version=%s disabled=%s revoke=%s" % (o.get("version"), d, o.get("revoke", [])))
elif o is not None: bad("top level must be a JSON object")
if a.same_as:
    if open(a.same_as, "rb").read() != raw: bad("not byte-identical to %s" % a.same_as)
if a.sig:
    s = open(a.sig, "rb").read()
    if s.endswith(b"\n"): s = s[:-1]
    if not s or any(ch in s for ch in (b"\n", b"\r", b" ", b"\t")): bad("signature must be ONE line of plain base64 (the app decodes with the basic decoder; wrapped lines fail)")
    else:
        try:
            der = base64.b64decode(s, validate=True)
            if not (8 <= len(der) <= 80) or der[0] != 0x30: bad("signature is not a DER ECDSA P-256 signature shape (%d bytes)" % len(der))
        except (binascii.Error, ValueError):
            bad("signature is not valid base64")
for e in errs: print("FAIL:", e)
print("PRECHECK OK" if not errs else "PRECHECK FAILED")
sys.exit(1 if errs else 0)
