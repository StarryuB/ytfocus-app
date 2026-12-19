#!/usr/bin/env python3
"""tools/gen-topics-store-vectors.py: hand-written spec for the Topics store (Topics.kt, pure functions on the stored JSON text) as shared vectors.
Each scenario: start (stored text or null) -> ops in order -> expect (topics, ids checked only when given; otherwise non-blank and unique) | unchanged (text identical to start) | expect_count.
compiled/cards: Topics.compile(base, parse(result)) must give these lists, and the cards must be blocked / kept by the real filter. Kotlin: TopicsStoreVectorsTest.
JS: tools/topics-store-vectors-test.js feeds the same compiled lists + cards to the real cardBlocked (JS never sees topics, only the 4 compiled lists), and checks unreadable
stores fail open (empty lists hide nothing). The 5 s Undo window is UI timing and is not in these vectors."""
import json
def T(name, kw=(), ch=(), show=False, enabled=True, preset="", id=None):
    d = dict(name=name, show=show, enabled=enabled, keywords=list(kw), channels=list(ch), preset=preset)
    if id is not None: d["id"] = id
    return d
def stored(*ts): return json.dumps(list(ts), ensure_ascii=True)
S = []
def sc(name, start=None, ops=(), expect=None, unchanged=False, expect_count=None, compiled=None, cards=None, base=None):
    S.append(dict(name=name, start=start, ops=list(ops), expect=expect, unchanged=unchanged, expect_count=expect_count, compiled=compiled, cards=cards, base=base or []))
def E(name, kw=(), ch=(), show=False, enabled=True, preset="", id=None):
    d = dict(name=name, show=show, enabled=enabled, keywords=list(kw), channels=list(ch), preset=preset)
    if id is not None: d["id"] = id
    return d
A = lambda n: "a" * n
FAM = "\U0001F468\u200d\U0001F469\u200d\U0001F467"
# add / order
sc("append to null", None, [dict(op="append", t=T("A", ["x"]))], [E("A", ["x"])])
sc("append to blank", "  ", [dict(op="append", t=T("A"))], [E("A")])
sc("append keeps order", stored(T("A", id="1"), T("B", id="2")), [dict(op="append", t=T("C"))], [E("A", id="1"), E("B", id="2"), E("C")])
sc("append with a taken id gets a fresh id", stored(T("A", id="k")), [dict(op="append", t=T("B", id="k"))], [E("A", id="k"), E("B")])
sc("append with a free id keeps it", stored(T("A", id="k")), [dict(op="append", t=T("B", id="z"))], [E("A", id="k"), E("B", id="z")])
# cap 100
full = [T("t%d" % i, id="i%d" % i) for i in range(100)]
sc("append at 100 changes nothing", stored(*full), [dict(op="append", t=T("extra"))], expect_count=100)
sc("insertAt at 100 changes nothing", stored(*full), [dict(op="insertAt", i=0, t=T("extra"))], expect_count=100)
sc("addPreset at 100 changes nothing", stored(*full), [dict(op="addPreset", name="P", preset=dict(id="p1", show=False, keywords=["k"]))], expect_count=100)
sc("append at 99 gives 100", stored(*full[:99]), [dict(op="append", t=T("last"))], expect_count=100)
sc("101 stored topics read as 100", json.dumps([T("t%d" % i, id="i%d" % i) for i in range(101)]), [], expect_count=100)
sc("junk entries do not use up the 100 slots", json.dumps([None, 5, "x", []] * 40 + [T("t%d" % i, id="i%d" % i) for i in range(100)]), [], expect_count=100)
sc("1000 junk entries then a topic: the scan stops at 1000", json.dumps([None] * 1000 + [T("late")]), [], expect_count=0)
# name and text limits
sc("name of 200 code points kept", stored(T(A(200))), [], [E(A(200), id="L0")])
sc("name of 201 cut to 200", stored(T(A(201))), [], [E(A(200), id="L0")])
sc("name cut never splits a ZWJ emoji", stored(T(A(198) + FAM)), [], [E(A(198), id="L0")])
sc("keywords: strings only, blanks dropped, trimmed", json.dumps([dict(name="A", keywords=["  x  ", "", "   ", None, 5, {"a": 1}, "y"], channels=[])]), [], [E("A", ["x", "y"], id="L0")])
sc("a keyword over 200 is cut", stored(T("A", [A(201)])), [], [E("A", [A(200)], id="L0")])
sc("2001 keywords read as 2000", stored(T("A", ["k%d" % i for i in range(2001)])), [], expect_count=1)
sc("missing fields default (show false, enabled true)", json.dumps([dict(name="A")]), [], [E("A", id="L0")])
sc("extra unknown fields are ignored", json.dumps([dict(name="A", keywords=["x"], color="red", v=9)]), [], [E("A", ["x"], id="L0")])
sc("BOM in front of the JSON is ignored", "\ufeff" + stored(T("A", id="q")), [], [E("A", id="q")])
# ids
sc("missing and repeated ids become L+index", json.dumps([T("A", id="d"), T("B", id="d"), T("C")]), [], [E("A", id="d"), E("B", id="L1"), E("C", id="L2")])
sc("L id that is taken gets a suffix", json.dumps([T("A", id="L1"), T("B")]), [], [E("A", id="L1"), E("B", id="L1-1")])
# unreadable / foreign: fail-open and never overwritten
for nm, txt in [("torn write", '[{"name":"A","keywords":["x"'), ("not json", "hello"), ("object, not array (unknown schema)", '{"version":9,"topics":[{"name":"A"}]}'), ("deep nesting", "[" * 5000)]:
    ops = [dict(op="append", t=T("n")), dict(op="removeAt", i=0), dict(op="replaceAt", i=0, set=dict(name="z")), dict(op="insertAt", i=0, t=T("n")),
           dict(op="removeIfEmpty", i=0, dn="New topic"), dict(op="removeById", id="x"), dict(op="replaceById", id="x", set=dict(name="z")), dict(op="addPreset", name="P", preset=dict(id="p", show=False, keywords=["k"]))]
    sc("unreadable (%s) is never overwritten by any edit" % nm, txt, ops, unchanged=True, compiled=dict(keywords=[], hideChannels=[], showKeywords=[], showChannels=[]), cards=[dict(title="anything", channel="x", blocked=False)])
sc("unreadable store keeps base keywords only (fail-open for topics)", "oops", [], unchanged=True, base=["spoiler"],
   compiled=dict(keywords=["spoiler"], hideChannels=[], showKeywords=[], showChannels=[]), cards=[dict(title="spoiler alert", channel="x", blocked=True), dict(title="cats", channel="x", blocked=False)])
# remove / replace / insert / undo
base3 = stored(T("A", id="1"), T("B", id="2"), T("C", id="3"))
sc("removeAt middle", base3, [dict(op="removeAt", i=1)], [E("A", id="1"), E("C", id="3")])
sc("removeAt out of range changes nothing", base3, [dict(op="removeAt", i=7), dict(op="removeAt", i=-1)], [E("A", id="1"), E("B", id="2"), E("C", id="3")])
sc("removeById", base3, [dict(op="removeById", id="3")], [E("A", id="1"), E("B", id="2")])
sc("removeById of a gone id changes nothing", base3, [dict(op="removeById", id="nope")], [E("A", id="1"), E("B", id="2"), E("C", id="3")])
sc("replaceById edits in place and keeps the id", base3, [dict(op="replaceById", id="2", set=dict(name="B2", keywords=["k"], id="HACK"))], [E("A", id="1"), E("B2", ["k"], id="2"), E("C", id="3")])
sc("replaceById of a gone id changes nothing", base3, [dict(op="replaceById", id="9", set=dict(name="X"))], [E("A", id="1"), E("B", id="2"), E("C", id="3")])
sc("replaceAt out of range changes nothing", base3, [dict(op="replaceAt", i=3, set=dict(name="X"))], [E("A", id="1"), E("B", id="2"), E("C", id="3")])
sc("Undo of a delete puts the topic back at its place", base3, [dict(op="undoDelete", id="2")], [E("A", id="1"), E("B", id="2"), E("C", id="3")])
sc("Undo of deleting the first and the last", base3, [dict(op="undoDelete", id="1"), dict(op="undoDelete", id="3")], [E("A", id="1"), E("B", id="2"), E("C", id="3")])
sc("insertAt clamps the index", base3, [dict(op="insertAt", i=-5, t=T("F")), dict(op="insertAt", i=99, t=T("L"))], expect_count=5)
sc("Undo after another topic was added keeps both", base3, [dict(op="removeById", id="2"), dict(op="append", t=T("D", id="4")), dict(op="insertAt", i=1, t=T("B", id="2"))], [E("A", id="1"), E("B", id="2"), E("C", id="3"), E("D", id="4")])
# removeIfEmpty
untouched = stored(T("New topic", id="n"))
sc("removeIfEmpty drops an untouched New topic", untouched, [dict(op="removeIfEmpty", i=0, dn="New topic")], [])
sc("removeIfEmpty drops a blank name", stored(T("\u200b  ", id="n")), [dict(op="removeIfEmpty", i=0, dn="New topic")], [])
sc("removeIfEmpty keeps a topic with a keyword", stored(T("New topic", ["x"], id="n")), [dict(op="removeIfEmpty", i=0, dn="New topic")], [E("New topic", ["x"], id="n")])
sc("removeIfEmpty keeps a topic with a channel", stored(T("New topic", ch=["c"], id="n")), [dict(op="removeIfEmpty", i=0, dn="New topic")], [E("New topic", ch=["c"], id="n")])
sc("removeIfEmpty keeps a preset topic", stored(T("New topic", preset="p", id="n")), [dict(op="removeIfEmpty", i=0, dn="New topic")], [E("New topic", preset="p", id="n")])
sc("removeIfEmpty keeps a named topic", stored(T("Mine", id="n")), [dict(op="removeIfEmpty", i=0, dn="New topic")], [E("Mine", id="n")])
sc("removeIfEmptyById ignores a shifted index", stored(T("Mine", id="m"), T("New topic", id="n")), [dict(op="insertAt", i=0, t=T("Z", id="z")), dict(op="removeIfEmptyById", id="n", dn="New topic")], [E("Z", id="z"), E("Mine", id="m")])
# presets
P = dict(id="gaming", show=False, keywords=["minecraft", "roblox"])
sc("addPreset adds with the preset id and keywords", None, [dict(op="addPreset", name="Gaming", preset=P)], [E("Gaming", ["minecraft", "roblox"], preset="gaming")])
sc("addPreset twice with the same preset id adds once", None, [dict(op="addPreset", name="Gaming", preset=P), dict(op="addPreset", name="Gaming", preset=P)], expect_count=1)
sc("addPreset name clash (any case) gets a number", stored(T("gaming", id="g")), [dict(op="addPreset", name="Gaming", preset=P)], [E("gaming", id="g"), E("Gaming 2", ["minecraft", "roblox"], preset="gaming")])
sc("addPreset clash twice: 2 then 3", stored(T("Gaming", id="g"), T("Gaming 2", id="g2")), [dict(op="addPreset", name="Gaming", preset=P)], [E("Gaming", id="g"), E("Gaming 2", id="g2"), E("Gaming 3", ["minecraft", "roblox"], preset="gaming")])
sc("addPreset with a blank name uses the preset id", None, [dict(op="addPreset", name=" \u200b ", preset=P)], [E("gaming", ["minecraft", "roblox"], preset="gaming")])
# round trip + compile
# The stored keyword below arrives decomposed and is read back composed: Topics.parse (and mergeText on an edit)
# pass every keyword and channel through KeywordText.line, which composes NFC (2026-12-19). A topic NAME is not
# composed (cleanName), so it keeps the spelling it was stored with - that is why only the keyword changes here.
sc("round trip keeps quotes, backslashes, emoji, NFD", stored(T('Q"uote\\', ['say "hi"', "back\\slash", "\U0001F3AE", "vie\u0323\u0302t"], ["@a"], id="r")), [], [E('Q"uote\\', ['say "hi"', "back\\slash", "\U0001F3AE", "vi\u1ec7t"], ["@a"], id="r")])
sc("a no-op edit twice is stable", base3, [dict(op="replaceById", id="1", set=dict()), dict(op="replaceById", id="1", set=dict())], [E("A", id="1"), E("B", id="2"), E("C", id="3")])
cs = stored(T("H", ["game"], ["Spam"], id="1"), T("S", ["python"], ["TED"], show=True, id="2"), T("Off", ["cats"], enabled=False, id="3"), T("OffS", ["rust"], show=True, enabled=False, id="4"))
sc("compile folds enabled topics only, base first, hide and show split", cs, [], expect_count=4, base=["base"],
   compiled=dict(keywords=["base", "game"], hideChannels=["Spam"], showKeywords=["python"], showChannels=["TED"]),
   cards=[dict(title="Python basics", channel="X", blocked=False), dict(title="Rust", channel="X", blocked=True), dict(title="game python", channel="X", blocked=True),
          dict(title="cats", channel="TED", blocked=False), dict(title="Cats", channel="Spam", blocked=True), dict(title="base python", channel="TED", blocked=True)])
sc("disabling the only Show topic turns Show-only off", stored(T("S", ["python"], show=True, enabled=False, id="2")), [], expect_count=1,
   compiled=dict(keywords=[], hideChannels=[], showKeywords=[], showChannels=[]), cards=[dict(title="cats", channel="X", blocked=False)])
json.dump(dict(provenance=__doc__, scenarios=S), open("tests/fixtures/topics-store-vectors.json", "w"), ensure_ascii=True, indent=0)
print(len(S))
