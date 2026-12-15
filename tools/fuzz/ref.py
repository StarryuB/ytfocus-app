# Independent reference, written from the written spec (not from matcher code).
import unicodedata as U
WS=set(' \t\n\v\f\r\u00a0\u1680\u2028\u2029\u202f\u205f\u3000\ufeff')|{chr(c) for c in range(0x2000,0x200b)}
def cat(c): return U.category(c)
def norm(s):
    s=s.replace('\u2122','').replace('\u2120','') # trade mark signs: stripped before NFKD like injection.js/JsonFilter (else NFKD turns them into letters)
    s=U.normalize('NFKD',s)
    s=''.join(c for c in s if cat(c)!='Cf')
    # accents fold only after Latin/Greek/Cyrillic; elsewhere marks are part of the letter
    o=[];keep=False
    for c in s:
        if cat(c)[0]=='M':
            if keep: o.append(c)
            continue
        keep=cat(c)[0]=='L' and U.name(c,'').split(' ')[0] not in ('LATIN','GREEK','CYRILLIC')
        o.append(c)
    s=U.normalize('NFC',''.join(o))
    s=''.join('d' if c in 'đĐðÐ' else c for c in s)
    s=s.lower().replace('\u00df','ss').replace('\u03c2','\u03c3').replace('\u0131','i') # Turkish dotless i folds to i like JsonFilter.norm and injection.js norm (38bef8c4)
    for q in '\u2018\u2019\u201b\u2032': s=s.replace(q,"'")
    for q in '\u201c\u201d\u201f': s=s.replace(q,'"')
    out=[];prev=False
    for c in s:
        if c in WS:
            if not prev: out.append(' ')
            prev=True
        else: out.append(c); prev=False
    return ''.join(out).strip(' \x1c\x1d\x1e\x1f')
def strip_ws(s):
    i,j=0,len(s)
    while i<j and (s[i] in WS or '\x1c'<=s[i]<='\x1f'): i+=1
    while j>i and (s[j-1] in WS or '\x1c'<=s[j-1]<='\x1f'): j-=1
    return s[i:j]
def isword(c): return cat(c)[0] in 'LNM'
def word_in(needle,hay):
    n=len(needle); i=hay.find(needle)
    while i!=-1:
        before=i==0 or not isword(hay[i-1])
        after=i+n==len(hay) or not isword(hay[i+n])
        if before and after: return True
        i=hay.find(needle,i+1)
    return False
def parse(line):
    line=line.replace('\u2122','').replace('\u2120','') # same strip as JsonFilter.Kw and injection.js parseKw
    t=U.normalize('NFKC',line)
    t=''.join(c for c in t if cat(c)!='Cf')
    t=strip_ws(t)
    # split on '!' at start or preceded by whitespace
    cuts=[i for i,c in enumerate(t) if c=='!' and (i==0 or t[i-1] in WS)]
    parts=[];last=0
    for i in cuts:
        parts.append(t[last:i]); last=i+1
    parts.append(t[last:])
    raw=strip_ws(parts[0]); ex=[]
    for x in parts[1:]:
        x=strip_ws(x); w=x.startswith('=')
        if w: x=x[1:]
        n=norm(x)
        if n: ex.append((n,w))
    if not raw: return None
    mode='c'
    if raw[0]=='=': mode='w'; raw=raw[1:]
    elif raw[0]=='^': mode='s'; raw=raw[1:]
    elif raw[0]=='~': mode='c'; raw=raw[1:]   # "~word": contains, even when the box matches whole words
    text=strip_ws(norm(raw))
    if not text: return None
    return mode,text,ex
def match(kw,title):
    p=parse(kw)
    if p is None: return None
    mode,text,ex=p
    h=norm(title)
    if not h: return False
    ok = word_in(text,h) if mode=='w' else h.startswith(text) if mode=='s' else text in h
    if not ok: return False
    for t,w in ex:
        if (word_in(t,h) if w else t in h): return False
    return True
