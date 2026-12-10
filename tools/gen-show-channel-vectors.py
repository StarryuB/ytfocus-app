import json
def V(t,c,blocked,hk=(),hc=(),sk=(),sc=(),ex=False): return dict(hk=list(hk),hc=list(hc),sk=list(sk),sc=list(sc),title=t,channel=c,exempt=ex,blocked=blocked)
L=[
V("Any video","Any",False),
V("Any video","Any",False,sc=[]),
V("Any video","Any",False,sk=[""],sc=["  "]),
V("Cats","TED",False,sc=["TED"]),
V("Cats","Wasted",True,sc=["TED"]),
V("Cats","TED-Ed",False,sc=["TED"]),
V("Cats","TEDx",True,sc=["TED"]),
V("Cats","TED",False,sc=["ted"]),
V("Cats","",True,sc=["TED"]),
V("","TED",False,sc=["TED"]),
V("","Other",True,sc=["TED"]),
V("Cats","@Fireship",False,sc=["fireship"]),
V("Cats","Fireship",True,sc=["@fireship"]),
V("Cats","Son Tung",False,sc=["S\u01a1n T\u00f9ng"]),
V("Cats","TED",False,sc=["=TED"]),V("Cats","TED",False,sc=["^TED"]),V("Cats","Wasted",True,sc=["^TED"]),
V("Cats","A",False,sc=["A","B"]),V("Cats","B",False,sc=["A","B"]),V("Cats","C",True,sc=["A","B"]),
V("Cats","AT&T",False,sc=["AT&T"]),V("Cats","Q&A",False,sc=["Q&A"]),V("Cats","\u2605",False,sc=["\u2605"]),V("Cats","Music",True,sc=["\u2605"]),
# Show keywords on title and channel
V("Learn Python","X",False,sk=["python"]),V("Learn Java","X",True,sk=["python"]),V("Learn Java","Python Hub",False,sk=["python"]),
V("Learn Python","X",False,sk=["python"],sc=["TED"]),V("Cats","TED",False,sk=["python"],sc=["TED"]),V("Cats","X",True,sk=["python"],sc=["TED"]),
V("Learn Python","X",True,sk=["python !beginner"],sc=[]) if False else V("Python beginner","X",True,sk=["python !beginner"]),
V("Python pro","X",False,sk=["python !beginner"]),
# hide + show together
V("Cats","TED",True,hc=["TED"],sc=["TED"]),
V("Cats","TED",True,hc=["TED"],sk=["cats"]),
V("Python spoiler","TED",True,hk=["spoiler"],sc=["TED"]),
V("Python spoiler","X",True,hk=["spoiler"],sk=["python"]),
V("Python","TED",True,hk=["python"],sc=["TED"]),
V("Cats","Other",True,hc=["TED"],sc=["TED"]),
V("Cats","TED-Ed",False,hc=["TED-Ed"],sc=["TED"]) if False else V("Cats","TED-Ed",True,hc=["TED-Ed"],sc=["TED"]),
V("Cats","TED Talks",False,hc=["TED-Ed"],sc=["TED"]),
V("Cats","Y",False,hc=["TED"]),V("Cats","TED",True,hc=["TED"]),
V("Cats","Y",True,hk=["cats"],sc=["Y"]),
V("Cats","Y",True,hk=["y"],sc=["Y"]),
# exempt (channel page / library): Show-only ignored, hide still applies
V("Cats","Other",False,sc=["TED"],ex=True),V("Cats","Other",False,sk=["python"],ex=True),
V("Cats","TED",True,hc=["TED"],sc=["TED"],ex=True),V("Spoiler","X",True,hk=["spoiler"],sk=["python"],ex=True),V("Cats","X",False,hk=["spoiler"],sk=["python"],ex=True),
V("","",False,sc=["TED"]),
]
out={"provenance":"tools/gen-show-channel-vectors.py. Rule read from code (injection.js cardBlocked = JsonFilter.Blocker.blocks): 1) hide keywords (title and channel) and hide channels win outright; 2) else if any Show-only list (keywords or channels) is non-empty and not exempt: the card stays only if a show keyword matches title or channel, or a show channel matches the channel, otherwise it is hidden; 3) empty or blank show lists = no filter; exempt (channel page without showOnChannels, library) = Show-only ignored, hide still applies; card with empty title and channel is never blocked.",
"cases":L}
open('tests/fixtures/show-channel-vectors.json','w').write(json.dumps(out,indent=1)); print(len(L))
