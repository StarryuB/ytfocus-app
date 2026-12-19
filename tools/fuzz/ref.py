# Independent reference, written from the written spec (not from matcher code).
#
# Spec of 2026-12-17, the part this file covers: an accented keyword matches its OWN accents only, an unaccented keyword
# folds every variant, and the tone of a diphthong may sit on either vowel in oa / oe / uy (hoà = hòa, thuỷ = thủy).
import re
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
TONES='\u0300\u0301\u0303\u0309\u0323'   # grave, acute, tilde, hook above, dot below
def norm_exact(s):
    """Accents kept (spec of 2026-12-17). The tone of a diphthong is moved to the second vowel, so the two legitimate
    spellings of one word agree: hoà = hòa, khoẻ = khỏe, thuỷ = thủy. A different tone is still a different word."""
    t=U.normalize('NFKC',s.replace('\u2122','').replace('\u2120','').replace('\uFE0E','').replace('\uFE0F',''))
    t=''.join(c for c in t if cat(c)!='Cf')
    d=_drop_leading_marks(U.normalize('NFD',t))
    d=re.sub('([oO])(['+TONES+'])([aAeEyY])',lambda m:m.group(1)+m.group(3)+m.group(2),d)
    d=re.sub('([uU])(['+TONES+'])([yY])',lambda m:m.group(1)+m.group(3)+m.group(2),d)
    t=U.normalize('NFC',d)
    t=t.lower().replace('\u00df','ss').replace('\u03c2','\u03c3').replace('\u0131','i')
    for q in '\u2018\u2019\u201b\u2032': t=t.replace(q,"'")
    for q in '\u201c\u201d\u201f': t=t.replace(q,'"')
    out=[];prev=False
    for c in t:
        if c in WS:
            if not prev: out.append(' ')
            prev=True
        else: out.append(c); prev=False
    return ''.join(out).strip(' \x1c\x1d\x1e\x1f')
def _drop_leading_marks(t):
    """A mark with no letter before it is not an accent, so it starts no word: norm() drops every mark that has no base
    (its fold loop starts with keep=False), and the exact form drops the run at the start for the same reason. A mark
    later in the text stays: it belongs to the character before it, whatever that character is (an emoji included)."""
    i=0
    while i<len(t) and cat(t[i])[0]=='M': i+=1
    return t[i:]
def accented(s):
    """Carries an accent of its own: a combining mark after a base, or a d-stroke."""
    return any(c in '\u0111\u0110' for c in s) or any(cat(c)[0]=='M' for c in U.normalize('NFD',s))
def form(s):
    return norm_exact(s) if accented(s) else norm(s)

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
    # U+FE0E / U+FE0F choose how the character before them is drawn, they are not part of the letter: dropped here before
    # the split, exactly where parseKw (injection.js) and JsonFilter.Kw drop them (rule of 2026-12-19, #132). They are
    # marks, so norm() already folded them; the exact form keeps marks, which is why norm_exact drops them below.
    line=line.replace('\u2122','').replace('\u2120','').replace('\uFE0E','').replace('\uFE0F','') # same strip as JsonFilter.Kw and injection.js parseKw
    t=U.normalize('NFKC',line)
    t=''.join(c for c in t if cat(c)!='Cf')
    t=strip_ws(t)
    # split on '!' at start or preceded by whitespace
    cuts=[i for i,c in enumerate(t) if c=='!' and (i==0 or t[i-1] in WS)]
    parts=[];last=0
    for i in cuts:
        parts.append(t[last:i]); last=i+1
    parts.append(t[last:])
    # Bang rule of 2026-12-19: "!" at the start of the line or after whitespace is the exclusion operator only when what
    # follows it holds a letter or a digit (\p{L} or \p{N}). A bang followed by punctuation alone stays part of the PHRASE,
    # not of the exclusion before it, and a bang with nothing after it is dropped. Same rule as parseKw in
    # app/src/main/assets/injection.js and JsonFilter.Kw.
    kept=[parts[0]]
    for x in parts[1:]:
        p=strip_ws(x)
        if p.startswith('='): p=p[1:]
        if not p: continue
        if any(cat(c)[0] in 'LN' for c in p): kept.append(x)
        else: kept[0]=kept[0]+' !'+x
    parts=kept
    raw=strip_ws(parts[0]); ex=[]
    for x in parts[1:]:
        x=strip_ws(x); w=x.startswith('=')
        if w: x=x[1:]
        n=form(x)
        if n: ex.append((n,w,accented(x)))
    if not raw: return None
    mode='c'
    if raw[0]=='=': mode='w'; raw=raw[1:]
    elif raw[0]=='^': mode='s'; raw=raw[1:]
    text=strip_ws(form(raw))
    if not text: return None
    return mode,text,accented(raw),ex
def match(kw,title):
    """Two forms of the page text, as the page builds them: the folded one an unaccented rule looks in, the exact one an
    accented rule looks in (spec of 2026-12-17). A rule or exclusion that carries an accent keeps its own accents."""
    p=parse(kw)
    if p is None: return None
    mode,text,exact,ex=p
    hf=norm(title); he=norm_exact(title)
    h=he if exact else hf
    if not h: return False
    ok = word_in(text,h) if mode=='w' else h.startswith(text) if mode=='s' else text in h
    if not ok: return False
    for t,w,e in ex:
        hh=he if e else hf
        if not hh: continue
        if (word_in(t,hh) if w else t in hh): return False
    return True
