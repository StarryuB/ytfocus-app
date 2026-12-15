#!/usr/bin/env python3
"""Strict check of quoted UI text in the docs against strings.xml (VI docs vs values-vi, EN docs vs values). Standard library only.
Usage (repo root): python3 tools/strings-quotes.py [--root DIR] [--wrong]   exit 1 when a finding exists.
A quote counts as an app string when it is at least 0.88 similar (accents and case folded), starts or ends a string by whole words, or has the same words in another order (string, sentence of one, or quoted part of one).
It must then equal that text EXACTLY (accents, case, quote marks inside, no extra period, plain spaces). Placeholders may be N, a number or <name>; (s) stands for the plural s.
Also checked: quote marks balanced, only straight "..." or curly “...” used, no NBSP or double space inside a quote, EN and VI lines carry the same number of quotes."""
import re,sys,os,html,difflib,unicodedata
args=sys.argv[1:]; root=args[args.index("--root")+1] if "--root" in args else "."
P=lambda p:os.path.join(root,p)
# The Vietnamese twins were removed with the other Vietnamese documents, so there is no EN/VI pair left
# to compare. The list stays so the parity pass has a place to come back to.
PAIRS=[]
# The English docs that carry quoted UI text; checked against values/strings.xml.
EN_DOCS=["docs/GUIDE.md","docs/RELEASE_NOTES_1.0.md","docs/RELEASE_NOTES_1.39.md","docs/KNOWN_LIMITS.md","docs/RC_CHECKLIST.md"]
# Quoted on purpose but not app strings: Android, Cromite, YouTube and file texts, short examples (same idea as DocViStringsTest)
EXTERNAL={"Chặn các đường kết nối không qua VPN","Use your current service provider","Sử dụng nhà cung cấp dịch vụ hiện tại của bạn","Block connections without VPN","Chứng chỉ CA","CA certificate","YTFocus CA","Cài đặt chứng chỉ","Install a certificate","Sử dụng DNS bảo mật","Use secure DNS","Sử dụng dữ liệu không hạn chế","Sử dụng dữ liệu di động không bị hạn chế","Unrestricted data usage","Unrestricted mobile data usage","Allowed to use data while Data saver is on","Allow app while Data saver on","Boot and update","không có địa chỉ","no address","chưa kiểm chứng","not verified","hide playlists","ẩn playlist","starts with",
 # AE-b pending (the owner): toggle names quoted without the Hide/Ẩn verb
 "Kết quả không liên quan","Unrelated results","More from YouTube"}
def load(v):
    x=open(P(f"app/src/main/res/{v}/strings.xml"),encoding="utf-8").read(); out=[]
    for m in re.finditer(r'<(?:string|plurals) name="([^"]+)"[^>]*>(.*?)</(?:string|plurals)>',x,re.S):
        its=re.findall(r'<item[^>]*>(.*?)</item>',m[2],re.S) or [m[2]]
        out+=[(m[1],html.unescape(i).replace("\\n"," ").replace("\\'","'").replace('\\"','"')) for i in its]
    if len(out)<150: sys.exit("strings-quotes: %s/strings.xml parses to only %d strings (<150; real count is 195+ as of 1.39): input empty, truncated or unreadable"%(v,len(out)))
    return out
def injection(lang):
    x=open(P("app/src/main/assets/injection.js"),encoding="utf-8").read(); out=[]
    for m in re.finditer(r"vi \? ('(?:[^'\\]|\\.)*'|\"[^\"]*\") : ('(?:[^'\\]|\\.)*'|\"[^\"]*\")",x):
        t=m[1] if lang=="values-vi" else m[2]; out.append(("injection.js",t[1:-1].replace("\\'","'")))
    if len(out)<2: sys.exit("strings-quotes: injection.js yields only %d vi? a : b pairs (<2): input empty, truncated or unreadable"%len(out))
    return out
def variants(s):
    v={s}
    for x in list(v): v.add(x.rstrip(".:"))
    for sent in re.split(r"(?<=[.!?])\s+",s):
        v.add(sent); v.add(sent.rstrip(".:!?"))
    for m in re.finditer(r"“([^”]+)”|\"([^\"]+)\"",s): v.add(m[1] or m[2])
    return {x for x in v if x}
def rx(t):
    parts=re.split(r"(%\d?\$?[ds])",t); e="".join(r"(?:\d+|N|<[^>]+>)" if re.fullmatch(r"%\d?\$?[ds]",p) else re.escape(p) for p in parts); return re.compile(e+r"\Z")
fold=lambda s:"".join(c for c in unicodedata.normalize("NFD",s.lower().replace("đ","d")) if not unicodedata.combining(c))
nrm=lambda s:re.sub(r"%\d?\$?[ds]|<[^>]+>|\b\d+\b","N",s)
def build(v):
    ex=[];fz=[]
    for k,s in load(v)+injection(v):
        for t in variants(s): ex.append((rx(t),k)); fz.append((fold(nrm(t)),k,t))
    return ex,fz
def quotes(l):
    l=re.sub(r"`[^`]*`","",l)
    return [m[1] or m[2] for m in re.finditer(r"“([^”]+)”|\"([^\"\n]+)\"",l)]
def delim(l):
    l=re.sub(r"`[^`]*`","",l); f=[]
    if re.search(r"[‘«»„]",l) or ("’" in l and "‘" in l): f.append("quote mark not allowed (use straight \" or curly “ ”)")
    if len(re.findall(r"“",l))!=len(re.findall(r"”",l)): f.append("curly quotes not balanced")
    s=re.sub(r"“[^”]*”","",l)
    if s.count('"')%2: f.append('odd number of straight " marks')
    return f
_MATCHERS={}
_WORDS={}
def _matcher(t):
    m=_MATCHERS.get(id(t))
    if m is None: m=_MATCHERS[id(t)]=difflib.SequenceMatcher(None,"",t[0])
    return m
def appmatch(q,ex,fz):
    """Exact app string, or the closest one when q is near it; None when q is not app text."""
    q2=q.replace("(s)","s")
    if any(r.match(q2) or r.match(q) for r,_ in ex): return "exact"
    fq=fold(nrm(q2)); wq=fq.split()
    memo={}
    def near(t):
        r=memo.get(id(t))
        if r is not None: return r
        a=t[0]; w=_WORDS.get(id(t))
        if w is None: w=_WORDS[id(t)]=(a.split(),sorted(a.split()))
        if len(wq)>=2 and len(w[0])>len(wq) and (" ".join(w[0][:len(wq)])==fq or " ".join(w[0][-len(wq):])==fq): r=1.0
        elif len(wq)>=2 and sorted(wq)==w[1]: r=1.0
        elif 2.0*min(len(fq),len(a))/(len(fq)+len(a))<0.88: r=0   # real_quick_ratio upper bound, same formula as difflib: skip the matcher when the lengths alone rule a match out
        else:
            sm=_matcher(t); sm.set_seq1(fq); r=sm.ratio() if sm.real_quick_ratio()>=0.88 and sm.quick_ratio()>=0.88 else 0   # seq2 (the app string) is fixed, so its index is built once per string, not once per quote
        memo[id(t)]=r; return r
    best=max(fz,key=near)
    return best if near(best)>=0.88 else None
def other_marks(l):
    """Text in ASCII single quotes or in code ticks: UI names belong in "..." or “...”."""
    out=[("single",m[1]) for m in re.finditer(r"(?<![\w’'])'([^'\n]{6,}?)'(?![\w'])",re.sub(r"`[^`]*`","",l))]
    return out+[("code ticks",m[1]) for m in re.finditer(r"`([^`\n]{6,})`",l)]
HOME={"vi":"Màn hình chính","en":"Home"}
PROSE=re.compile(r"\s+(?:in settings|trong cài đặt|opens|mở|deletes|xóa|counts|đếm|goes|và|and|then|rồi|to|đến)\b.*$")
def crumbs(l,lang):
    """App paths 'Home > A > B' (VI 'Màn hình chính > ...'): each step after Home is an app string. A step that ends in prose or punctuation ends the path."""
    l=re.sub(r"`[^`]*`","",l); out=[]
    for m in re.finditer(re.escape(HOME[lang])+r"(?= > )",l):
        for x in l[m.end():].split(" > ")[1:]:
            x=x.strip(); end=bool(re.search(r"[,.:;()“\"]",x)) or bool(PROSE.search(x))
            x=re.split(r"[,.:;()“\"]",x)[0].strip(); x=PROSE.sub("",x)
            x=re.sub(r"^(?:hàng|row) ","",x); x=re.sub(r" row$","",x).strip()
            if x: out.append(x)
            if end: break
    return out
def check(doc,lang,D,out):
    ex,fz=D; lines=open(P(doc),encoding="utf-8").read().split("\n")
    for n,l in enumerate(lines,1):
        if re.match(r"\s*\|",l) and False: continue
        for m in delim(l): out.append((doc,n,"",m))
        for x in crumbs(l,lang):
            if not any(r.match(x) for r,_ in ex): out.append((doc,n,x,"path step is not an app string"+(" (closest: %s)"%b[1] if (b:=appmatch(x,ex,fz)) and b!="exact" else "")))
        for q in quotes(l):
            if "\u00a0" in q or "  " in q: out.append((doc,n,q,"NBSP or double space inside quote")); continue
            if q in EXTERNAL or len(q)<6: continue
            r=appmatch(q,ex,fz)
            if r and r!="exact": out.append((doc,n,q,"is not exactly the app string %s: %s"%(r[1],r[2])))
        for k,q in other_marks(l):
            if q in EXTERNAL or (k=="code ticks" and re.search(r"[=!^<>@]",q)): continue  # keyword and markup examples are code, not UI text
            m=appmatch(q,ex,fz)
            if m and (k=="single" or m=="exact"): out.append((doc,n,q,"app text in %s, put it in \"...\""%("single quotes" if k=="single" else k)))
def parity(out):
    for a,b in PAIRS:
        if 'KNOWN_LIMITS' in a: continue
        va=open(P(a),encoding="utf-8").read().split("\n"); eb=open(P(b),encoding="utf-8").read().split("\n")
        if len(va)!=len(eb): out.append((a,0,"","line count differs from "+b)); continue
        for n,(x,y) in enumerate(zip(va,eb),1):
            if len(quotes(x))!=len(quotes(y)): out.append((a,n,"","INFO quote count %d differs from EN %d"%(len(quotes(x)),len(quotes(y)))))
def run():
    out=[]
    for d in [p for pair in PAIRS for p in pair]+EN_DOCS:
        try: sz=os.path.getsize(P(d))
        except OSError: sz=0
        if sz<500: out.append((d,0,"","doc is only %d bytes (<500): empty, truncated or unreadable"%sz))
    vi=build("values-vi"); en=build("values")
    for a,b in PAIRS: check(a,"vi",vi,out)
    for b in EN_DOCS: check(b,"en",en,out)
    parity(out); return out
if __name__=="__main__":
    o=run()
    bad=[f for f in o if not f[3].startswith("INFO")]
    for f in o: print(("INFO" if f[3].startswith("INFO") else "WRONG")+" %s:%d \"%s\" %s"%f)
    print("strings-quotes: %d findings, %d info (EN/VI quote counts)"%(len(bad),len(o)-len(bad))); sys.exit(1 if bad else 0)
