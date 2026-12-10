#!/usr/bin/env python3
"""tools/gen-filterlist-vectors.py: shared spec for FilterList.parse and FilterUpdater.update (hand-written, Kotlin-only: JS never parses a filter list).
parse: each case = mutations of the shipped filters/filters.json (set/delete a path, or a raw text edit) -> accept true/false (+ checks on an accepted list).
  pad_to: the compact text is padded with trailing spaces to exactly N chars (MAX_BYTES is checked on the text length).
updater: the table of outcomes. cur = version of the active list; cached = version (or null) of the list in the store with its ETag; urls/extra = fetch results per mirror.
  result kinds: ok(v, sig good|bad|none, flags) | nm (304) | fail. checked = what lastChecked is afterwards: now | retry (now - 23 h) | unchanged.
Note on the pretty printed file: the shipped filters.json has a space after the colon, so a plain text replace of compact JSON hits nothing: mutate the parsed object instead."""
import json
P = []
def pc(name, accept, ops=(), **kw): P.append(dict(name=name, accept=accept, ops=list(ops), **kw))
S = lambda path, v: dict(set=path, value=v)
D = lambda path: dict(delete=path)
GROUPS = "containers title channel shortsLink shortsTags searchResults searchCards watchChannel watchChannelBar shortsChannel comments autonav guideTitle guideSection".split()
pc("shipped list", True); pc("version 1", True, [S(["version"], 1)]); pc("version 1000000 (max)", True, [S(["version"], 1000000)]); pc("version above the cap", False, [S(["version"], 1000001)])
for v in ["0", "-1", "1.5", "null", "true", "[]"]: pc("version " + v, False, [S(["version"], json.loads(v))])
pc("version 13 (the shipped version)", True, [S(["version"], 13)])
pc("version as an object", False, [S(["version"], {"a": 1})])
pc("schema 2", False, [S(["schema"], 2)]); pc("schema missing", False, [D(["schema"])]); pc("schema as a string", False, [S(["schema"], "1")])
pc("no updated field", True, [D(["updated"])]); pc("unknown top-level key", True, [S(["note"], "x")]); pc("unknown top-level object key", True, [S(["note"], {"a": [1, 2]})])
pc("unknown selector group is ignored", True, [S(["selectors", "extra"], ["a.b"])]); pc("presets missing", True, [D(["presets"])]); pc("presets empty", True, [S(["presets"], [])])
pc("css missing", False, [D(["css"])]); pc("css blank", False, [S(["css"], "   ")]); pc("css a number", False, [S(["css"], 5)])
pc("css of 400000 chars", True, [dict(set=["css"], value="/*" + "x" * 399996 + "*/")]); pc("css of 400001 chars", False, [dict(set=["css"], value="/*" + "x" * 399997 + "*/")])
pc("css with NUL", False, [dict(append_to=["css"], value="/*\u0000*/")]); pc("css with a bidi override", False, [dict(append_to=["css"], value="/*\u202e*/")])
pc("css with tab and newline is fine", True, [dict(append_to=["css"], value="\n\t/* ok */\n")]); pc("css with @import", False, [dict(append_to=["css"], value="@import 'x';")])
pc("css with remote url", False, [dict(append_to=["css"], value="a{background:url(//x.test/y)}")]); pc("css with a body{} rule", False, [dict(append_to=["css"], value="body{display:none}")])
pc("selectors missing", False, [D(["selectors"])]); pc("selectors is an array", False, [S(["selectors"], [])])
for g in GROUPS:
    pc("group %s missing" % g, False, [D(["selectors", g])]); pc("group %s empty" % g, False, [S(["selectors", g], [])])
pc("group with 200 entries", True, [S(["selectors", "title"], ["h%d.x" % i for i in range(200)])]); pc("group with 201 entries", False, [S(["selectors", "title"], ["h%d.x" % i for i in range(201)])])
pc("group entry not a string", False, [S(["selectors", "title"], ["h3", 5])]); pc("group entry blank", False, [S(["selectors", "title"], ["h3", " "])])
pc("selector of 500 chars", True, [S(["selectors", "title"], ["a." + "x" * 498])]); pc("selector of 501 chars", False, [S(["selectors", "title"], ["a." + "x" * 499])])
for nm, sel in [("brace", "a{b}"), ("semicolon", "a;b"), ("angle bracket", "a<b"), ("token __YTF_", "a.__YTF_CONFIG__"), ("star", "*"), ("body", "body"), ("html", "html"), ("body *", "body *"), ("html:not(.x)", "html:not(.x)"),
                ("bare div", "div"), ("unbalanced paren", "a:not(b"), ("unbalanced bracket", "a[href"), ("NUL", "a\u0000b"), ("bidi isolate", "a\u2066b"), ("line separator", "a\u2028b"), ("newline", "a\nb")]:
    pc("selector " + nm, False, [S(["selectors", "title"], ["h3", sel])])
pc("selector :is(a, b) with a comma is one selector", True, [S(["selectors", "title"], ["h3", ":is(a.x, b.y)"])]); pc("specific selector a[href]", True, [S(["selectors", "title"], ["h3", "a[href]"])])
def preset(i, kws): return dict(id="p%d" % i, show=False, keywords=kws)
pc("preset keyword of 200 chars", True, [S(["presets"], [preset(1, ["a" * 200])])]); pc("preset keyword of 201 chars", False, [S(["presets"], [preset(1, ["a" * 201])])])
pc("preset keyword blank", False, [S(["presets"], [preset(1, ["x", "  "])])]); pc("preset keyword not a string", False, [S(["presets"], [preset(1, ["x", 5])])])
pc("preset with 500 keywords", True, [S(["presets"], [preset(1, ["k%d" % i for i in range(500)])])]); pc("preset with 501 keywords", False, [S(["presets"], [preset(1, ["k%d" % i for i in range(501)])])])
pc("50 presets", True, [S(["presets"], [preset(i, ["k"]) for i in range(50)])]); pc("51 presets", False, [S(["presets"], [preset(i, ["k"]) for i in range(51)])])
pc("5000 keywords in total", True, [S(["presets"], [preset(i, ["k%d_%d" % (i, j) for j in range(100)]) for i in range(50)])]); pc("5050 keywords in total", False, [S(["presets"], [preset(i, ["k%d_%d" % (i, j) for j in range(101)]) for i in range(50)])])
pc("duplicate preset ids", False, [S(["presets"], [preset(1, ["a"]), preset(1, ["b"])])]); pc("preset id blank", False, [S(["presets"], [dict(id=" ", show=False, keywords=["a"])])])
pc("preset id missing", False, [S(["presets"], [dict(show=False, keywords=["a"])])]); pc("preset keywords missing", False, [S(["presets"], [dict(id="a", show=False)])]); pc("presets entry not an object", False, [S(["presets"], ["x"])])
for nm, ch in [("NUL", "\u0000"), ("BEL", "\u0007"), ("DEL", "\u007f"), ("C1 control", "\u0085"), ("line separator", "\u2028"), ("paragraph separator", "\u2029"), ("RLO", "\u202e"), ("LRE", "\u202a"), ("RLI", "\u2067"), ("PDI", "\u2069"), ("lone high surrogate", "\ud800"), ("lone low surrogate", "\udc00")]:
    pc("preset keyword with " + nm, False, [S(["presets"], [preset(1, ["a" + ch + "b"])])])
for nm, ch in [("ZWSP", "\u200b"), ("ZWJ", "\u200d"), ("ZWNJ", "\u200c"), ("LRM", "\u200e"), ("RLM", "\u200f"), ("soft hyphen", "\u00ad"), ("word joiner", "\u2060"), ("combining acute", "\u0301"), ("variation selector", "\ufe0f"), ("emoji pair", "\U0001f600")]:
    pc("preset keyword with " + nm + " is fine", True, [S(["presets"], [preset(1, ["a" + ch + "b"])])])
pc("disabled true", True, [S(["disabled"], True)], check=dict(disabled=True)); pc("disabled false", True, [S(["disabled"], False)], check=dict(disabled=False)); pc("disabled as a string", False, [S(["disabled"], "yes")]); pc("disabled as a number", False, [S(["disabled"], 1)])
pc("revoke list", True, [S(["revoke"], [5, 6])], check=dict(revoke=[5, 6])); pc("revoke empty", True, [S(["revoke"], [])]); pc("revoke 50 entries", True, [S(["revoke"], list(range(100, 150)))]); pc("revoke 51 entries", False, [S(["revoke"], list(range(100, 151)))])
pc("revoke not an array", False, [S(["revoke"], 5)]); pc("revoke entry 0", False, [S(["revoke"], [0])]); pc("revoke entry a string", False, [S(["revoke"], ["5"])]); pc("revoke entry above the cap", False, [S(["revoke"], [1000001])])
pc("depth 16 in an unknown key", True, [dict(set=["deep"], value="NEST15")]); pc("depth 17 in an unknown key", False, [dict(set=["deep"], value="NEST16")])
pc("one BOM in front", True, [dict(raw_prefix="\ufeff")]); pc("two BOMs in front", False, [dict(raw_prefix="\ufeff\ufeff")]); pc("replacement character in the text", False, [dict(append_to=["css"], value="/*\ufffd*/")])
pc("truncated at 60 percent", False, [dict(raw_truncate=0.6)]); pc("truncated at 99 percent", False, [dict(raw_truncate=0.99)]); pc("empty text", False, [dict(raw_replace="")]); pc("not JSON", False, [dict(raw_replace="hello")]); pc("a JSON array", False, [dict(raw_replace="[]")])
pc("text of exactly 1000000 chars", True, [dict(pad_to=1000000)]); pc("text of 1000001 chars", False, [dict(pad_to=1000001)]); pc("text of 999999 chars", True, [dict(pad_to=999999)])
U = []
def uc(name, cur, cached=None, urls=(), extra=(), outcome="", applied=None, stored=None, checked="now", force=True, last_checked=None, extra_called=None, cached_disabled=False, disabled_applied=None):
    U.append(dict(name=name, cur=cur, cached=cached, cached_disabled=cached_disabled, urls=list(urls), extra=list(extra), outcome=outcome, applied=applied, stored=stored if stored is not None else cached, checked=checked, force=force, last_checked=last_checked, extra_called=extra_called, disabled_applied=disabled_applied))
ok = lambda v, sig="good", dis=False: dict(k="ok", v=v, sig=sig, disabled=dis)
NM = dict(k="nm"); FAIL = dict(k="fail"); BAD = dict(k="ok", v=None, sig="good", raw="not json")
uc("newer, good signature", 5, None, [ok(6)], outcome="UPDATED", applied=6, stored=6)
uc("newer, bad signature", 5, None, [ok(6, "bad")], outcome="REJECTED", checked="retry")
uc("newer, no signature", 5, None, [ok(6, "none")], outcome="REJECTED", checked="retry")
uc("same version, good signature", 5, None, [ok(5)], outcome="UNCHANGED")
uc("older version, good signature", 5, None, [ok(4)], outcome="UNCHANGED")
uc("signed but unparsable", 5, None, [BAD], outcome="REJECTED", checked="retry")
uc("version above the cap, signed", 5, None, [ok(1000001)], outcome="REJECTED", checked="retry")
uc("one mirror failing", 5, None, [FAIL], outcome="OFFLINE", checked="retry", extra_called=True)
uc("all mirrors failing", 5, None, [FAIL, FAIL], extra=[FAIL], outcome="OFFLINE", checked="retry", extra_called=True)
uc("304 with the cached list and its ETag", 5, 5, [NM], extra=[ok(9)], outcome="UNCHANGED", extra_called=False)
uc("304 without a cache: not trusted", 5, None, [NM], extra=[FAIL], outcome="OFFLINE", checked="retry", extra_called=True)
uc("bad first mirror, good second", 5, None, [ok(6, "bad"), ok(6)], outcome="UPDATED", applied=6, stored=6)
uc("failing first mirror, good second", 5, None, [FAIL, ok(6)], outcome="UPDATED", applied=6, stored=6)
uc("mirrors fail, pinned extra is good", 5, None, [FAIL], extra=[ok(6)], outcome="UPDATED", applied=6, stored=6, extra_called=True)
uc("mirrors rejected, pinned extra is good", 5, None, [ok(6, "bad")], extra=[ok(6)], outcome="UPDATED", applied=6, stored=6, extra_called=True)
uc("mirror answers UNCHANGED: the extra is not asked", 5, None, [ok(5)], extra=[ok(9)], outcome="UNCHANGED", extra_called=False)
uc("mirror updates: the extra is not asked", 5, None, [ok(6)], extra=[ok(9)], outcome="UPDATED", applied=6, stored=6, extra_called=False)
uc("within 24 h and not forced: skipped, nothing fetched", 5, None, [ok(6)], outcome="SKIPPED", checked="unchanged", force=False, last_checked="recent")
uc("not forced but the last check is old: fetched", 5, None, [ok(6)], outcome="UPDATED", applied=6, stored=6, force=False, last_checked="old")
uc("a clock in the future counts as never checked", 5, None, [ok(6)], outcome="UPDATED", applied=6, stored=6, force=False, last_checked="future")
uc("replay of an older list is blocked by the cached disabled list (floor)", 5, 9, [ok(7)], outcome="UNCHANGED", cached_disabled=True)
uc("a list above the floor passes", 5, 9, [ok(10)], outcome="UPDATED", applied=10, stored=10, cached_disabled=True)
uc("a disabled list is saved and reported (it raises the floor)", 5, None, [ok(6, "good", True)], outcome="UPDATED", applied=6, stored=6, disabled_applied=True)
json.dump(dict(provenance=__doc__, parse=P, updater=U), open("tests/fixtures/filterlist-vectors.json", "w"), ensure_ascii=True, indent=0)
print(len(P), len(U))
