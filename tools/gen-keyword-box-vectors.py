#!/usr/bin/env python3
"""tools/gen-keyword-box-vectors.py: shared vectors for the keyword box limits (hand-written spec, code points not UTF-16 units).
lines:  raw box text -> stored lines (KeywordText.lines / clamp): split on CR LF VT FF NEL LS PS, trim spaces/control/format at the ends, drop empty, at most 2000 lines,
        each cut to 200 code points at a cluster boundary (never half an emoji sequence or half a letter+mark).
big:    generated input (no giant file): rep * n [+ sep] -> expected count and first length.
dedupe: pairs; dup=true means KeywordText.dedupe keeps one. JS side (tools/keyword-box-vectors-test.js): a pair that dedupe merges must be ONE keyword to the filter
        (same parseKw result), otherwise dedupe would silently change what is hidden."""
import json
A = lambda n: "a" * n
FAM = "\U0001F468\u200d\U0001F469\u200d\U0001F467"
lines = []
def L(raw, exp, over=None): lines.append(dict(raw=raw, lines=exp, over=over))
L("", [], False); L("\n\n  \n", [], False); L("x", ["x"], False)
L("\u200b\n\ufeff\n\u0007\n\t\n  \n\u2060\n\u00ad\n\u0085", [], False)
L("a\u000bb\u000cc\u0085d\u2028e\u2029f\r\ng\rh\ni", list("abcdefghi"), False)
L("a\u001fb", ["a\u001fb"], False)
L("a\u200bb", ["a\u200bb"], False)
L("\u200b" + "x" + "\u200d", ["x"], False)
L(A(200), [A(200)], False); L(A(201), [A(200)], True); L(A(200) + "\u200b", [A(200)], False)
L(A(200) + "\U0001F600", [A(200)], True); L(A(199) + "\U0001F600", [A(199) + "\U0001F600"], False)
L(A(199) + "\U0001F600b", [A(199) + "\U0001F600"], True)
L(A(198) + FAM, [A(198)], True); L(A(195) + FAM, [A(195) + FAM], False)
# 2026-12-19: text entering the box is composed to NFC before it is measured, so an "e" plus U+0301 is one code point
# here: 199 a + e + U+0301 is 201 code points and 200 composed (fits whole), 198 a + e + U+0301 is 200 and 199.
L(A(199) + "e\u0301", [A(199) + "\u00e9"], False); L(A(198) + "e\u0301", [A(198) + "\u00e9"], False)
L(A(199) + "\u00e9x", [A(199) + "\u00e9"], True)
L("\u0301" * 201, ["\u0301" * 200], True)
L(A(199) + "\u2764\ufe0f", [A(199)], True)
L(A(199) + "\U0001F44D\U0001F3FD", [A(199)], True)
L("\n".join(["k%d" % i for i in range(2000)]), ["k%d" % i for i in range(2000)], False)
L("\n".join(["k%d" % i for i in range(2001)]), ["k%d" % i for i in range(2000)], True)
L("\n".join(["k%d\n" % i for i in range(2000)]) + "\n\n", ["k%d" % i for i in range(2000)], False)
L("\n".join(["k%d" % i for i in range(1999)]) + "\n \n\u200b\nlast\nextra", ["k%d" % i for i in range(1999)] + ["last", "extra"][:1], True)
# the same word pasted decomposed is stored composed, so both lines are the composed spelling (dedupe is a separate step)
L("Vi\u1ec7t\nVie\u0323\u0302t", ["Vi\u1ec7t", "Vi\u1ec7t"], False)
big = [dict(rep="a", n=1_000_000, sep="", count=1, first_len=200, over=True),
       dict(rep="\U0001F600", n=300_000, sep="", count=1, first_len=200, over=True),
       dict(rep="x", n=100_000, sep="\n", count=2000, first_len=1, over=True),
       dict(rep="\u200b", n=1_000_000, sep="", count=0, first_len=0, over=False),
       dict(rep="e\u0301", n=200_000, sep="", count=1, first_len=200, over=True),
       dict(rep=" \n", n=500_000, sep="", count=0, first_len=0, over=False)]
D = lambda a, b, dup: dict(a=a, b=b, dup=dup)
dedupe = [
 D("h\u00f2a", "ho\u0300a", True), D("Vi\u1ec7t", "Vie\u0323\u0302t", True), D("\u0110\u1ea1i", "\u0111\u1ea1i", True),
 D("\uff34\uff25\uff24", "TED", True), D("Stra\u00dfe", "STRASSE", True), D("Stra\u00dfe", "strasse", True),
 D("a  b", "a b", True), D("don't", "don\u2019t", True), D("\ufb01sh", "fish", True), D("\u2460", "1", True),
 D("\u03c3\u03bf\u03c6\u03bf\u03c2", "\u03a3\u039f\u03a6\u039f\u03a3", True),
 D("ti\u1ebfng", "tieng", False), D("h\u00f2a", "ho\u00e0", False), D("\u0111en", "den", False),
 D("\u2764\ufe0f", "\u2764", False), D("\U0001F600", "\U0001F601", False), D("\U0001F468\u200d\U0001F469", "\U0001F468\U0001F469", False),
 D("=game", "game", False), D("^game", "game", False), D("a !b", "a !c", False), D("game", "games", False), D("a\u00a0b", "a b", True),
]
json.dump(dict(provenance=__doc__, lines=lines, big=big, dedupe=dedupe), open("tests/fixtures/keyword-box-vectors.json", "w"), ensure_ascii=True, indent=0)
print(len(lines), len(big), len(dedupe))
