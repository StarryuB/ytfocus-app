import json
M=[ # kw, title, hit
("h\u00f2a b\u00ecnh","Ho\u00e0 B\u00ecnh ca",True),("ho\u00e0","H\u00f2a",True),("ho\u0300a","H\u00d2A",True),("ho\u00e0 b\u00ecnh","H\u00f2a B\u00ecnh",True),
("ti\u1ebfng vi\u1ec7t","Tie\u0302\u0301ng Vie\u0323\u0302t d\u1ec5",True),("tie\u0302\u0301ng","Ti\u1ebfng Anh",True),
("\u0111\u01b0\u1eddng","DUONG xa",False),("duong","\u0110\u01af\u1edcNG xa",True),("\u0110","d",False),("\u0111a","\u00f0a",False),
("=\u0111a","\u0110a d\u1ea1ng",True),("=\u0111a","\u0110an xong",False),("=\u0111a","\u0110\u00e3 xong",False),("=da","\u0110\u00e0 N\u1eb5ng",True),
("vi\u1ec7t\u200c","Vi\u1ec7t Nam",True),("vi\u1ec7t\u200b","Vi\u1ec7t Nam",True),("\u0301viet","Viet Nam",True),
("^vi\u00ea","Vi\u1ec7t Nam",False),("^viet","Nam Vi\u1ec7t",False),("vi\u1ec7t !nam","Vi\u1ec7t Nam",False),("vi\u1ec7t !nam","Vi\u1ec7t ki\u1ec1u",True),
("\u0110\u1ea0I H\u1eccC","\u0111\u1ea1i h\u1ecdc online",True),("\u0111\u1ea1i h\u1ecdc","\u0110\u1ea0I H\u1eccC",True),("caf\u00e9","Cafe",False),("cafe","Caf\u00e9",True),
("hoa","H\u00f2a H\u1ea3o",True),("=hoa","Bu\u1ed5i h\u00f2a nh\u1ea1c",True),("=hoa","Ho\u00e0ng",False),
("Vie\u0323\u0302t","vi\u1ec7t",True),
]
L=[("Vi\u1ec7t Nam\n\u00a0 \nNam\u200b\r\n\u0110\u1ea1i h\u1ecdc\u2028x",["Vi\u1ec7t Nam","Nam","\u0110\u1ea1i h\u1ecdc","x"]),
 ("Vie\u0323\u0302t",["Vie\u0323\u0302t"]),("\ufeffvi\u1ec7t",["vi\u1ec7t"]),("  ti\u1ebfng  \n\n\n  vi\u1ec7t\t",["ti\u1ebfng","vi\u1ec7t"]),("\u200b\n\u00a0\n",[])]
D=[(["Vi\u1ec7t","Vie\u0323\u0302t"],1),(["h\u00f2a","ho\u00e0"],2),(["\u0110\u1ea1i","\u0111\u1ea1i"],1),(["ti\u1ebfng","tieng"],2),(["Vi\u1ec7t","VI\u1ec6T","vi\u1ec7t"],1),(["don't","don\u2019t"],1)]
out={"provenance":"tools/gen-ime-vi-vectors.py: hand-written spec vectors for Vietnamese keyword input. match: JS tools/ime-vi-vectors-test.js (injection.js parseKw/kwMatches/norm) and Kotlin ImeViVectorsTest (JsonFilter on a one-card page). lines and dedupe: Kotlin only (KeywordText), JS has no keyword box. Tone placement hoa-with-grave vs hoa-grave-on-a is one word to the filter (accents fold) but two lines to dedupe (accent-distinct policy).",
 "match":[{"kw":a,"title":b,"hit":c} for a,b,c in M],"lines":[{"raw":a,"lines":b} for a,b in L],"dedupe":[{"lines":a,"kept":b} for a,b in D]}
open('tests/fixtures/ime-vi-vectors.json','w').write(json.dumps(out,indent=1)+'\n')
print(len(M),len(L),len(D))
