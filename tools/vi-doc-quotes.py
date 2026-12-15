#!/usr/bin/env python3
"""Sweep of the Vietnamese docs against values-vi: quoted UI names, glossary words, long sentences, calques. Standard library only.
Usage (repo root): python3 tools/vi-doc-quotes.py [--table|--wrong]
--wrong prints only quotes that are certainly not the app's string; --table prints the rows of docs/vi-proposals.md section V. Exit 1 when --wrong finds any."""
import re,sys,difflib,unicodedata
FS=["docs/GUIDE.vi.md","docs/RELEASE_NOTES_1.0.vi.md","docs/RELEASE_NOTES_1.39.vi.md","docs/KNOWN_LIMITS.vi.md","docs/RC_CHECKLIST.vi.md"]
def load(v):
    x=open(f"app/src/main/res/{v}/strings.xml",encoding="utf-8").read(); d={}
    for m in re.finditer(r'<(?:string|plurals) name="([^"]+)"[^>]*>(.*?)</(?:string|plurals)>',x,re.S):
        its=re.findall(r'<item[^>]*>(.*?)</item>',m[2],re.S) or [m[2]]
        d[m[1]]=[i.replace("\\n"," ").replace("\\'","'").replace('\\"','"') for i in its]
    return d
VI,EN=load("values-vi"),load("values")
norm=lambda s:re.sub(r"\s+"," ",re.sub(r"%\d?\$?[ds]|<tên>|<name>","N",s)).strip().rstrip(".:")
fold=lambda s:"".join(c for c in unicodedata.normalize("NFD",s.lower().replace("đ","d")) if not unicodedata.combining(c))
# Not app strings (same list as DocViStringsTest, plus Android and YouTube texts quoted on purpose)
EXC={"Chặn các đường kết nối không qua VPN","Video không khả dụng","không có địa chỉ","chưa kiểm chứng","Kết quả không liên quan","bước N trên 4","Bước N trong 4","Bước 2 trong 4"}
def quotes(l):
    l=re.sub(r"`[^`]*`","",l); return [m[1] or m[2] for m in re.finditer(r"“([^”]+)”|\"([^\"\n]+)\"",l)]
def en_of(f): return "docs/GUIDE.md" if f=="docs/GUIDE.vi.md" else f.replace(".vi.md",".md")
wrong=[]; near=[]
for f in FS:
    vi=open(f,encoding="utf-8").read().split("\n"); en=open(en_of(f),encoding="utf-8").read().split("\n")
    for n,(a,b) in enumerate(zip(vi,en),1):
        qa,qb=quotes(a),quotes(b)
        if len(qa)!=len(qb): continue
        for x,y in zip(qa,qb):
            if x in EXC or norm(x)==norm(y): continue
            keys=[k for k,v in EN.items() if any(norm(i)==norm(y) for i in v)]
            if keys and not any(norm(x) in {norm(i) for i in VI[k]} for k in keys): wrong.append((f,n,x,keys[0],VI[keys[0]][0]))
allvi=[re.sub(r"\d+","N",norm(i)) for v in VI.values() for i in v]
for f in FS:
    for n,l in enumerate(open(f,encoding="utf-8").read().split("\n"),1):
        for q in quotes(l):
            q=re.sub(r"\d+","N",norm(q))
            if q in EXC or len(q)<6 or any(q==v or q in v for v in allvi) or (f,n,q) in [(w[0],w[1],norm(w[2])) for w in wrong]: continue
            b=max(allvi,key=lambda v:difflib.SequenceMatcher(None,fold(q),fold(v)).ratio())
            if difflib.SequenceMatcher(None,fold(q),fold(b)).ratio()>=0.85: near.append((f,n,q,b))
if "--wrong" in sys.argv:
    for w in wrong: print("WRONG %s:%d \"%s\" should be \"%s\" (%s)"%(w[0],w[1],w[2],w[4],w[3]))
    # the strict check (EN docs too, exact text, quote marks, injection.js notices) is part of --wrong
    import importlib.util,os
    sp=importlib.util.spec_from_file_location("strings_quotes",os.path.join(os.path.dirname(os.path.abspath(__file__)),"strings-quotes.py")); sq=importlib.util.module_from_spec(sp); sp.loader.exec_module(sq)
    strict=[f for f in sq.run() if not f[3].startswith("INFO")]
    for f in strict: print("WRONG %s:%d \"%s\" %s"%f)
    sys.exit(1 if wrong or strict else 0)
def prose(l): return re.sub(r"\"[^\"]*\"|“[^”]*”","Q",re.sub(r"`[^`]*`","C",l))
words=lambda s:len(re.findall(r"[\wÀ-ỹ%$-]+",s))
lines={f:open(f,encoding="utf-8").read().split("\n") for f in FS}
long_={f:sum(words(s)>40 for l in lines[f] if not l.startswith("|") for s in re.split(r"(?<=[.!?:;])\s+(?=[A-ZÀ-Ỹ“\"])",prose(l))) for f in FS}
cnt=lambda p:{f.split("/")[-1]:sum(len(re.findall(p,prose(l))) for l in lines[f]) for f in FS}
fmt=lambda d:", ".join(f"{k} {v}" for k,v in d.items() if v) or "0"
rows=[
 ("V1","Trích dẫn tên giao diện lệch chuỗi values-vi (so từng cặp EN-VI cùng dòng)",f"{len(wrong)}: "+"; ".join(f"{w[0].split('/')[-1]}:{w[1]}" for w in wrong)),
 ("V2","Trích dẫn gần giống nhưng không đúng chuỗi nào (độ giống từ 0,85, bỏ ngoại lệ)",f"{len(near)}: "+"; ".join(f"{x[0].split('/')[-1]}:{x[1]}" for x in near)),
 ("V3","Câu dài hơn 40 từ (không tính bảng, mã và phần trích)",f"{sum(long_.values())}: "+fmt({k.split('/')[-1]:v for k,v in long_.items()})),
 ("V4","“bấm” ngoài mã và phần trích (bảng thuật ngữ: Chạm)",fmt(cnt(r"\bbấm\b"))),
 ("V5","“app” viết nguyên trong văn VI (bảng thuật ngữ: ứng dụng)",fmt(cnt(r"\bapp\b"))),
 ("V6","“relay” không kèm “Bộ chuyển tiếp” (bảng thuật ngữ: Bộ chuyển tiếp (relay))",fmt(cnt(r"(?i)\brelay\b"))),
]
t="\n".join(f"| {a} | {b} | {c} |" for a,b,c in rows)
if "--table" in sys.argv: print(t); sys.exit(0)
print("| # | kiểm | kết quả |\n|---|---|---|"); print(t)
for w in wrong: print("WRONG %s:%d \"%s\" -> \"%s\" (%s)"%(w[0],w[1],w[2],w[4],w[3]))
for x in near: print("NEAR %s:%d \"%s\" ~ \"%s\""%x)
