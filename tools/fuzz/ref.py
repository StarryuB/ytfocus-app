# Independent reference, written from the written spec (not from matcher code).
#
# Spec of 2026-12-17, as the owner stated it:
#   * an accented keyword matches its OWN accents only; an unaccented keyword folds every variant;
#   * the tone of a diphthong may sit on either vowel in oa / oe / uy, for every tone (hoà = hòa, thuỷ = thủy);
#   * U+FE0E and U+FE0F choose how a character is drawn, not what it is, so they are dropped before comparison;
#   * a bang starts an exclusion only when what follows it holds a letter or a digit; a bang with nothing after it is
#     dropped, and a bang followed by punctuation alone stays part of the phrase;
#   * "=word" is a whole-word match and "^word" is a prefix match, both on the form the law picks.
import re
import unicodedata as U

WS=set(' \t\n\v\f\r\u00a0\u1680\u2028\u2029\u202f\u205f\u3000\ufeff')|{chr(c) for c in range(0x2000,0x200b)}
TONES='\u0300\u0301\u0303\u0309\u0323'          # grave, acute, tilde, hook above, dot below
PRESENTATION='\uFE0E\uFE0F'                     # variation selectors 15 and 16

def cat(c): return U.category(c)
def _drop_presentation(s): return s.replace('\u2122','').replace('\u2120','').translate({ord(c):None for c in PRESENTATION})

def norm(s):
    s=_drop_presentation(s)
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
    s=s.lower().replace('\u00df','ss').replace('\u03c2','\u03c3').replace('\u0131','i')
    for q in '\u2018\u2019\u201b\u2032': s=s.replace(q,"'")
    for q in '\u201c\u201d\u201f': s=s.replace(q,'"')
    return _collapse(s)

def _drop_orphan_marks(t):
    """A mark with no letter to sit on is not an accent: keep a mark only directly after a letter."""
    out=[]; prev_letter=False
    for c in t:
        if cat(c)[0]=='M':
            if prev_letter: out.append(c)
            continue
        out.append(c); prev_letter=cat(c)[0]=='L'
    return ''.join(out)

def norm_exact(s):
    """Accents kept. The tone of oa/oe/uy is moved to the second vowel so both spellings agree."""
    s=_drop_presentation(s)
    t=U.normalize('NFKC',s)
    t=''.join(c for c in t if cat(c)!='Cf')
    d=_drop_orphan_marks(U.normalize('NFD',t))
    d=re.sub('([oO])(['+TONES+'])([aAeEyY])', lambda m: m.group(1)+m.group(3)+m.group(2), d)
    d=re.sub('([uU])(['+TONES+'])([yY])', lambda m: m.group(1)+m.group(3)+m.group(2), d)
    t=U.normalize('NFC',d)
    t=t.lower().replace('\u00df','ss').replace('\u03c2','\u03c3').replace('\u0131','i')
    for q in '\u2018\u2019\u201b\u2032': t=t.replace(q,"'")
    for q in '\u201c\u201d\u201f': t=t.replace(q,'"')
    return _collapse(t)

def _collapse(s):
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

def accented(s):
    """Carries an accent of its own: a combining mark after a base, or a d-stroke."""
    return any(c in 'đĐ' for c in s) or any(cat(c)[0]=='M' for c in U.normalize('NFD',s))

def form(s):
    return norm_exact(s) if accented(s) else norm(s)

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
    """-> (mode, raw phrase, [(raw exclusion, whole-word?)]) or None when the line is ignored."""
    line=_drop_presentation(line)
    t=U.normalize('NFKC',line)
    t=''.join(c for c in t if cat(c)!='Cf')
    t=strip_ws(t)
    # a bang splits only when what follows holds a letter or a digit; an empty one is dropped; anything else stays
    cuts=[i for i,c in enumerate(t) if c=='!' and (i==0 or t[i-1] in WS)]
    segs=[]; last=0
    for i in cuts: segs.append(t[last:i]); last=i+1
    segs.append(t[last:])
    kept=[]; head=segs[0]
    for seg in segs[1:]:
        probe=strip_ws(seg)
        if probe.startswith('='): probe=probe[1:]
        if not probe: continue
        if any(c.isalnum() for c in probe): kept.append(seg)
        else: head=head+' !'+seg
    raw=strip_ws(head)
    ex=[]
    for x in kept:
        x=strip_ws(x); w=x.startswith('=')
        if w: x=x[1:]
        if strip_ws(x): ex.append((x,w))
    if not raw: return None
    mode='c'
    if raw[0]=='=': mode='w'; raw=raw[1:]
    elif raw[0]=='^': mode='s'; raw=raw[1:]
    if not strip_ws(raw): return None
    if not form(raw): return None        # a phrase that folds away to nothing: the line is ignored, not a no-match
    return mode, raw, ex

def match(kw,title):
    p=parse(kw)
    if p is None: return None
    mode,raw,ex=p
    h_fold=norm(title); h_exact=norm_exact(title)
    hay=h_exact if accented(raw) else h_fold
    text=form(raw)
    if not hay or not text: return False
    ok = word_in(text,hay) if mode=='w' else hay.startswith(text) if mode=='s' else text in hay
    if not ok: return False
    for raw_ex,w in ex:
        t=form(raw_ex)
        if not t: continue
        h2=h_exact if accented(raw_ex) else h_fold
        if (word_in(t,h2) if w else t in h2): return False
    return True
