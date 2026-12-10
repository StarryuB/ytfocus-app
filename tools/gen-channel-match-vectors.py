import json
H=[ # chs, channel, matches
(["TED"],"TED-Ed",True),(["TED"],"TEDx Talks",False),(["TED"],"TED Talks",True),(["TED"],"Wasted",False),(["TED-Ed"],"TED",False),(["TED-Ed"],"TED-Ed Lessons",True),
(["Vevo"],"Adele",False),(["Vevo"],"AdeleVEVO",False),(["Vevo"],"Adele - Vevo",True),(["vevo"],"VEVO",True),
(["@fireship"],"@Fireship",True),(["@fireship"],"Fireship",False),(["fireship"],"@Fireship",True),(["Fireship"],"Fireship Dev",True),
(["S\u01a1n T\u00f9ng"],"S\u01a1n T\u00f9ng M-TP",True),(["son tung"],"S\u01a1n T\u00f9ng M-TP",True),(["S\u01a1n T\u00f9ng M-TP"],"SON TUNG M-TP",True),(["\u0110en V\u00e2u"],"den vau",True),
(["\U0001F3AE"],"Gamer \U0001F3AE",True),(["\U0001F3AE"],"Music",False),(["Gamer"],"Gamer \U0001F3AE",True),
(["\uff34\uff25\uff24"],"TED Talks",True),(["TED"],"\uff34\uff25\uff24 Talks",True),(["\uff34\uff25\uff24"],"Wasted",False),
(["AT&T"],"AT&T Official",True),(["AT&T"],"AT&T-Wireless",True),(["AT"],"AT&T",True),(["Q&A"],"Q&A Show",True),(["Q"],"Q&A",True),(["Q&A"],"QA Show",False),
(["\u2605"],"\u2605 Music \u2605",True),(["\u2605"],"Music",False),(["\u266a\u266a"],"\u266a\u266a Lofi",True),(["!!!"],"!!! Band",True),(["!!!"],"Band",False),
(["=TED"],"TED-Ed",True),(["^TED"],"TED-Ed",True),(["^TED"],"Wasted",False),(["=="],"x",False),
(["TED !=Ed"],"TED-Ed",False),(["TED !=Ed"],"TED Talks",True),
([""],"Anything",False),(["  "],"Anything",False),(["TED"],"",False),([],"TED",False),(["nba",""],"NBA",True),
(["2"],"2 Chainz",True),(["50"],"50 Cent",True),(["50"],"A50",False),(["my_channel"],"my_channel official",True),(["my"],"my_channel",True),
(["fireship"],"FIRESHIP",True),(["\u6771\u4eac"],"\u6771\u4eac Vlog",True),(["\u6771\u4eac"],"\u6771\u4eac\u90fd",False),
(["a.b"],"a.b",True),(["a.b"],"axb",False),(["("],"( x",True),(["(a)"],"(a) show",True),(["*"],"* star",True),(["TED","Fireship"],"Fireship",True),
]
out={"provenance":"tools/gen-channel-match-vectors.py: hand-written spec for hideChannels / showChannels (channel names are whole words; = and ^ at the start are ignored; ! exclusions work). 'match' is whether the channel list matches the channel name: with hideChannels the card is hidden, with showChannels (Show-only) the card is KEPT. JS: tools/channel-match-vectors-test.js (injection.js chanKw/kwMatches/norm). Kotlin: ChannelMatchVectorsTest (JsonFilter, one card with that channel, hide and show configs).",
 "match":[{"chs":c,"channel":n,"match":m} for c,n,m in H]}
open('tests/fixtures/channel-match-vectors.json','w').write(json.dumps(out,indent=1))
print(len(H))
