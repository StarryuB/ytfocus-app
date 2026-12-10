import json
norm=[["Straße","strasse"],["STRASSE","strasse"],["\u1E9E","ss"],["ΟΔΟΣ","οδοσ"],["Don\u2019t","don't"],["DON\u2018T","don't"],["5\u2032","5'"],["say \u201Chi\u201D",'say "hi"'],
 ["\uFF27\uFF21\uFF2D\uFF25 \uFF12\uFF10\uFF12\uFF14","game 2024"],["Vi\u1EC7t Nam","viet nam"],["Vie\u0323\u0302t Nam","viet nam"],["\u0110\u1EA1i h\u1ECDc","dai hoc"],
 ["\u200Bfoo\u200D","foo"],["  a \t\u00A0 b  ","a b"],["\uFB01ne","fine"],["\u0130stanbul","istanbul"],["\u01C5","dz"],
 ["\u1112\u1161\u11AB\u1100\u1173\u11AF","\ud55c\uae00"],["\u0e01\u0e39","\u0e01\u0e39"],["\u001Cgame\u001F","game"],["a\u0301\u0323\u0302","a"],["\u0301\u0323",""]]
T=lambda name,show,kw=(),ch=(),enabled=True:{"name":name,"show":show,"enabled":enabled,"keywords":list(kw),"channels":list(ch)}
cards=[("Stra\u00DFe Tour 2024","Reise"),("STRASSE walk","Reise"),("Don\u2019t Stop Me Now","Queen"),("Vi\u1EC7t Nam travel","Anh"),("Vie\u0323\u0302t Nam food","Anh"),
 ("\uFF27\uFF21\uFF2D\uFF25 night","Fun"),("Piano lesson","TED-Ed"),("Cooking pasta","Wasted Time"),("NBA game highlights","Sport"),("Game dev log","Dev"),("Python tutorial","Fireship"),("Minecraft let's play","Gamer")]
sc=[
 ("hide sharp s matches both spellings",[T("a",False,["stra\u00DFe"])],False,[0,1] if False else [0]),
]
def hid(*i): return list(i)
sc=[
 ("hide sharp s keyword hides both spellings",[T("a",False,["Stra\u00DFe"])],False,hid(0,1)),
 ("hide ss keyword hides both spellings",[T("a",False,["strasse"])],False,hid(0,1)),
 ("hide straight apostrophe hits the curly title",[T("a",False,["don't"])],False,hid(2)),
 ("hide curly apostrophe hits the same title",[T("a",False,["don\u2019t"])],False,hid(2)),
 ("hide NFC keyword hits NFC and NFD titles",[T("a",False,["vi\u1EC7t"])],False,hid(3,4)),
 ("hide plain keyword folds accents on both",[T("a",False,["viet"])],False,hid(3,4)),
 ("hide plain keyword hits a full-width title",[T("a",False,["game"])],False,hid(5,8,9,11)),
 ("hide whole word game keeps full-width GAME? no: =game is one whole word",[T("a",False,["=game"])],False,hid(5,8,9)),
 ("hide whole word with exclusion",[T("a",False,["=game !=nba"])],False,hid(5,9)),
 ("hide channel by whole word: TED hits TED-Ed, not Wasted",[T("a",False,[],["TED"])],False,hid(6)),
 ("disabled topic changes nothing",[T("a",False,["piano"],[],False)],False,hid()),
 ("show-only keeps matching cards, hides the rest",[T("s",True,["python"])],False,hid(0,1,2,3,4,5,6,7,8,9,11)),
 ("show-only channel",[T("s",True,[],["Fireship"])],False,hid(0,1,2,3,4,5,6,7,8,9,11)),
 ("hide wins over show-only",[T("s",True,["game"]),T("h",False,["nba"])],False,hid(0,1,2,3,4,6,7,8,10,11) if False else hid(0,1,2,3,4,6,7,8,10)),
 ("two show-only topics: either keeps a card",[T("s1",True,["python"]),T("s2",True,["piano"])],False,hid(0,1,2,3,4,5,7,8,9,11)),
 ("disabled show-only does not turn show-only on",[T("s",True,["python"],[],False)],False,hid()),
 ("show-only is skipped on a page the user owns (exempt)",[T("s",True,["python"])],True,hid()),
 ("hide still applies on an exempt page",[T("s",True,["python"]),T("h",False,["piano"])],True,hid(6)),
]
out={"provenance":"tools/gen-topic-vectors.py: hand-written spec vectors. JS: tools/topic-vectors-test.js (injection.js in jsdom + the real norm). Kotlin: TopicVectorsTest (JsonFilter.norm, Topics.compile + JsonFilter).",
 "norm":[{"in":a,"out":b} for a,b in norm],
 "cards":[{"title":a,"channel":b} for a,b in cards],
 "scenarios":[{"name":n,"topics":t,"exempt":e,"hidden":h} for n,t,e,h in sc]}
open('tests/fixtures/topic-vectors.json','w').write(json.dumps(out,indent=1,ensure_ascii=True))
print(len(norm),len(sc))
