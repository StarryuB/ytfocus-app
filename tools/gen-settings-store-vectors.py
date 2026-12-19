#!/usr/bin/env python3
"""tools/gen-settings-store-vectors.py: hand-written spec for SettingsStore / Config prefs (DataStore Preferences file -> Config), shared as vectors.
toggles: the 30 stored boolean keys and their defaults (hand-written spec, kept equal to Config.TOGGLE_FIELDS by tools/settings-store-vectors-test.js, which fails when the two lists drift). scenarios: prefs written raw (typed) -> optional writes through setToggle/setKeywords -> Config read back.
A value of the wrong type under a key (string 'true' for a boolean, an int for a string) reads as the DEFAULT and never throws. Unknown keys are ignored and setToggle ignores unknown fields.
topicBool: org.json coercion of show/enabled in stored topics JSON as ANDROID does it (Boolean, or the string 'true'/'false' in any case; numbers, null and other strings give the default);
the JVM org.json of the test classpath may differ, which is what that test is for. Kotlin: SettingsStoreVectorsTest. JS: tools/settings-store-vectors-test.js (every CFG.<name> that injection.js reads is a stored key)."""
import json
TRUE = "hideHome hideSidebar hideRecommended hideChat hidePlaylist hideFundraiser hideEndscreen hideEndcards hideShorts hideComments hideMixes hideMerch hideVideoInfo hideHeader hideNotifications hideInapt hideExplore hideMoreFromYouTube hideSubscriptions disableAutoplay disableAnnotations showOnChannels".split()
FALSE = "hideInaptShelves hideActionBar hideChannelBar hideDescription hideCommentAvatars redirectHomeToSubs filterComments whitelistOn".split()   # whitelistOn: stored since the Channels page landed; the spec had missed it
toggles = {k: True for k in TRUE}; toggles.update({k: False for k in FALSE})
S = []
def sc(name, prefs=(), writes=(), toggles_exp=None, keywords=None, hideChannels=None, showKeywords=None, showChannels=None):
    S.append(dict(name=name, prefs=list(prefs), writes=list(writes), toggles=toggles_exp or {}, keywords=keywords or [], hideChannels=hideChannels or [], showKeywords=showKeywords or [], showChannels=showChannels or []))
B = lambda k, v: dict(key=k, type="bool", value=v)
Sx = lambda k, v: dict(key=k, type="string", value=v)
sc("empty file reads the defaults")
for k, d in toggles.items():
    sc("only %s flipped to %s" % (k, not d), [B(k, not d)], toggles_exp={k: not d})
    sc("%s stored equal to its default" % k, [B(k, d)])
sc("all toggles flipped", [B(k, not d) for k, d in toggles.items()], toggles_exp={k: not d for k, d in toggles.items()})
sc("wrong type: string 'false' under a default-true toggle", [Sx("hideHome", "false")])
sc("wrong type: string 'true' under a default-false toggle", [Sx("filterComments", "true")])
sc("wrong type: int 0 under a default-true toggle", [dict(key="hideShorts", type="int", value=0)])
sc("wrong type: long 1 under a default-false toggle", [dict(key="hideDescription", type="long", value=1)])
sc("wrong type: double and string set", [dict(key="hideChat", type="double", value=0.0), dict(key="hideMixes", type="stringset", value=["a"])])
sc("wrong type next to right ones: only the bad one falls back", [Sx("hideHome", "false"), B("hideSidebar", False)], toggles_exp={"hideSidebar": False})
sc("keywords stored as a boolean read as none", [B("keywords", True)])
sc("keywords stored as an int read as none", [dict(key="keywords", type="int", value=5)])
sc("topics stored as an int read as none", [dict(key="topics", type="int", value=5), Sx("keywords", "a")], keywords=["a"])
sc("unknown keys are ignored", [B("hideEverything", True), B("hideHome2", False), Sx("zzz", "x")])
sc("keywords text: blank lines and spaces dropped", [Sx("keywords", " a \n\n  \n b\n")], keywords=["a", "b"])
sc("keywords with CRLF and U+2028", [Sx("keywords", "a\r\nb\u2028c")], keywords=["a", "b", "c"])
sc("setKeywords stores the clamped text", [], [dict(op="keywords", text="  x \n\n y ")], keywords=["x", "y"])
sc("setKeywords twice: the last wins", [], [dict(op="keywords", text="a"), dict(op="keywords", text="b")], keywords=["b"])
sc("setKeywords empty clears", [Sx("keywords", "a")], [dict(op="keywords", text="")])
sc("setToggle twice: the last wins", [], [dict(op="toggle", field="hideHome", value=False), dict(op="toggle", field="hideHome", value=True)])
sc("setToggle then setKeywords: both kept", [], [dict(op="toggle", field="hideShorts", value=False), dict(op="keywords", text="k")], toggles_exp={"hideShorts": False}, keywords=["k"])
sc("setToggle over a wrong-typed value replaces it", [Sx("hideHome", "true")], [dict(op="toggle", field="hideHome", value=False)], toggles_exp={"hideHome": False})
sc("setToggle with an unknown field writes nothing", [], [dict(op="toggle", field="hideEverything", value=True), dict(op="toggle", field="", value=True)])
sc("a toggle written does not touch the others", [B("hideShorts", False)], [dict(op="toggle", field="hideHome", value=False)], toggles_exp={"hideShorts": False, "hideHome": False})
old = json.dumps([dict(name="Games", show=False, enabled=True, keywords=["minecraft", "=roblox"], channels=["TED"]), dict(name="Study", show=True, enabled=False, keywords=["lecture"], channels=[])])
sc("old install: topics without preset or id still compile; disabled Show topic is off", [Sx("topics", old), Sx("keywords", "skibidi")], keywords=["skibidi", "minecraft", "=roblox"], hideChannels=["TED"])
sc("topics + keywords: Show topic lists go to the show lists", [Sx("topics", json.dumps([dict(name="S", show=True, enabled=True, keywords=["python"], channels=["TED"])]))], showKeywords=["python"], showChannels=["TED"])
sc("unreadable topics JSON: toggles and keywords still read", [Sx("topics", "[oops"), Sx("keywords", "a"), B("hideHome", False)], toggles_exp={"hideHome": False}, keywords=["a"])
tb = []
def tbc(raw, show=None, enabled=None): tb.append(dict(topic=raw, show=show, enabled=enabled))
for v, e in [(True, True), (False, False), ("true", True), ("TRUE", True), ("True", True), ("false", False), ("FALSE", False), ("yes", False), ("", False), (1, False), (0, False), (None, False), ([], False), ({}, False)]:
    tbc(dict(name="x", show=v), show=e)
for v, e in [(True, True), (False, False), ("true", True), ("false", False), ("FALSE", False), ("no", True), ("", True), (1, True), (0, True), (None, True), ([], True)]:
    tbc(dict(name="x", enabled=v), enabled=e)
json.dump(dict(provenance=__doc__, toggles=toggles, scenarios=S, topicBool=tb), open("tests/fixtures/settings-store-vectors.json", "w"), ensure_ascii=True, indent=0)
print(len(toggles), len(S), len(tb))
