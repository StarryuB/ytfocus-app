import json
A="a"*500
M=[
(["=game"],"Game on",True),(["=game"],"Gamer on",False),(["=game"],"video-game review",True),(["=game"],"games",False),
(["^game"],"Game dev",True),(["^game"],"The game",False),(["^game"],"Gamer",True),
(["^"],"anything",False),(["="],"anything",False),(["!nba"],"nba",False),(["!nba"],"hello",False),(["^="],"x",False),
(["game !nba"],"Game nba",False),(["game !nba"],"Game nfl",True),(["game !nba !nfl"],"Game nfl",False),(["game !=nba"],"game nbab",True),(["game !=nba"],"game nba",False),(["=game !=nba"],"NBA game",False),
(["a!b"],"a!b",True),(["a !b"],"a b",False),(["a !b"],"a c",True),
(["nba","nfl"],"NFL week",True),(["nba","nfl"],"golf",False),(["nba","","  "],"golf",False),(["nba",""],"NBA",True),
(["a"],"Banana",True),(["a"],"xyz",False),(["=a"],"a b",True),(["=a"],"ab",False),
(["..."],"wait... what",True),(["..."],"wait what",False),(["?"],"why?",True),(["?"],"why",False),(["-"],"a-b",True),(["-"],"ab",False),
([A],A,True),([A],"a"*499,False),([A],"b"+A,True),
(["foo  bar"],"foo bar",True),(["foo bar"],"foo   bar",True),(["foo\tbar"],"foo bar",True),
(["("],"f(x)",True),(["["],"a[1]",True),(["*"],"5*3",True),(["*"],"abc",False),(["+"],"1+1",True),(["+"],"11",False),
(["."],"abc",False),(["."],"a.b",True),(["\\"],"c:\\dir",True),(["\\"],"abc",False),(["a|b"],"a|b",True),(["a|b"],"a",False),
(["$"],"$5",True),(["$"],"5",False),(["(a"],"(a)",True),([".*"],"abc",False),([".*"],"x.*y",True),
(["\\d"],"123",False),(["\\d"],"a\\d",True),(["[a-z]"],"abc",False),(["x[a-z]"],"x[a-z]",True),(["a{2}"],"aa",False),(["a{2}"],"a{2}",True),
(["a)"],"a)",True),(["(?i)game"],"GAME",False),(["(?i)game"],"(?i)game",True),
(["=(f"],"x (f y",True),(["=f(x)"],"call f(x) now",True),(["^[a"],"[a b",True),(["^[a"],"x [a",False),
]
out={"provenance":"tools/gen-kw-modes-vectors.py: hand-written spec for keyword modes (=word, ^prefix, !exclude, lists, one character, punctuation only, 500 characters, double spaces, regex characters read as plain text). JS: tools/kw-modes-vectors-test.js (injection.js parseKw/kwMatches/norm). Kotlin: KwModesVectorsTest (JsonFilter on a one-card page).",
 "match":[{"kws":k,"title":t,"hit":h} for k,t,h in M]}
open('tests/fixtures/kw-modes-vectors.json','w').write(json.dumps(out,indent=1))
print(len(M))
