import random,json,sys
seed=int(sys.argv[1]) if len(sys.argv)>1 else 1
R=random.Random(seed)
VI=['nhạc','trẻ','hay','nhất','mưa','đêm','Sài Gòn','điện thoại','bóng đá','Việt Nam','tập','cuối','hài','hước','game','mới','review','Đức','ăn','uống','phở','bún','chả','cá','Hà Nội','đường','phố','yêu','em','anh','không','được','vlog','remix','live','NBA','FIFA','mobile','học','tiếng','Anh','lập trình','Python','C++','C#','F1','2024','10h','4K','tử vi','xổ số','bói','tình','cảm','drama','phốt','sốc','khó tin','trời ơi','ơi','ừ','ờ','ạ']
TEEN=['ko','k0','hok','j','dc','đc','vs','zui','z','wa','wá','oke','okla','kg','hqua','bít','iu','mk','ngta','cx','nc','thik','ak','hihi','kkk','=))','<3',':v']
EMO=['🔥','😂','🎵','👍','❤️','🇻🇳','👨‍👩‍👧','🏳️‍🌈','✨','💯','🤣','1️⃣','©','™']
CJK=['音楽','你好','日本語','한국어','東京','ありがとう','ｶﾀｶﾅ','中文']
SPEC=['|','/','-','_','.',',',':',';','(',')','[',']','#','@','~','&','*','+','"',"'",'?','!','!!','—','–','…','«','»','\\','$','%','^','=','<','>','{','}']
NFKC=['Ａ','ｇａｍｅ','ﬁ','①','Ⅷ','𝐠𝐚𝐦𝐞','𝓷𝓫𝓪','K','ℌ','㎏','ß','İ','ı','ŉ','ǆ','ﬃ','⁵','½','ｎｂａ','ＮＢＡ','！','＝','＾','ｘ','ǅ','ᴀ','ℕ','Å','ẛ̣','ﷺ','㍿','ꜰ','ǰ','ΐ','ς','Σ']
INV=['\u200b','\u200c','\u200d','\u2060','\ufeff','\u00ad','\u202e','\u200e','\u061c','\u180e']
SP=[' ',' ',' ','  ','\u00a0','\u3000','\u2003','\t','\u202f','\u1680','\u2009','\u0085','\u2028']
COMB=['\u0301','\u0323','\u0302','\u031b','\u0308','\u20dd','\u0345']
def strip(s):
    import unicodedata as U
    return ''.join(c for c in U.normalize('NFD',s) if U.category(c)[0]!='M').replace('đ','d').replace('Đ','D')
def tok():
    r=R.random()
    if r<.38: w=R.choice(VI)
    elif r<.55: w=strip(R.choice(VI))
    elif r<.65: w=R.choice(TEEN)
    elif r<.71: w=R.choice(EMO)
    elif r<.76: w=R.choice(CJK)
    elif r<.84: w=R.choice(SPEC)
    elif r<.92: w=R.choice(NFKC)
    elif r<.95: w=R.choice(VI).upper()
    else: w=R.choice(VI).title()
    if R.random()<.04: w=R.choice(INV).join(list(w)[:2])+w[2:] if len(w)>2 else w+R.choice(INV)
    if R.random()<.03: w+=R.choice(COMB)
    if R.random()<.02:
        import unicodedata as U; w=U.normalize(R.choice(['NFD','NFKD','NFC']),w)
    return w
def sep(): return R.choice(SP) if R.random()<.5 else ' '
def title():
    n=R.randint(1,9); out=tok()
    for _ in range(n-1): out+=sep()+tok() if R.random()<.9 else tok()
    return out
titles=[title() for _ in range(10000)]
def kwtext(t):
    # fragment from a random title
    ws=t.split(' ') if R.random()<.7 else list(t)
    if not ws: return tok()
    if R.random()<.6:
        i=R.randrange(len(ws)); j=min(len(ws),i+R.randint(1,3)); s=' '.join(ws[i:j])
    else:
        s=t; a=R.randrange(len(s)+1); b=min(len(s),a+R.randint(1,12)); s=s[a:b]
    if R.random()<.35: s=strip(s)
    if R.random()<.15: s=s.upper()
    if R.random()<.1: s=tok()
    return s
def kwline():
    t=R.choice(titles)
    L=R.choice(['','','','=','^','=','^','^=','=^','^^','＝','＾',' = ','^ ',' '])+kwtext(t)
    for _ in range(R.choice([0,0,0,1,1,2,3])):
        m=R.choice(['!','!=','!','!=','！','!^','! ','!!','!=!'])
        g=R.choice([' ',' ',' ',' ','','\t','\u00a0','\u3000','\u200b'])
        L+=g+m+kwtext(R.choice(titles))
    if R.random()<.04: L=L+' '+R.choice(INV)
    if R.random()<.03: L=R.choice(INV)+L
    if R.random()<.03: L=R.choice(['!','!=','=','^'])
    return L
kws=[kwline() for _ in range(1500)]
pairs=[]
for t in range(len(titles)):
    for _ in range(20):  # 20 random keywords per title, half biased to its own fragments
        k=R.choice(kws) if R.random()<.5 else (lambda: (R.choice(['','=','^'])+kwtext(titles[t])+(R.choice(['',' !'+kwtext(R.choice(titles)),' !='+kwtext(R.choice(titles))])) ))()
        pairs.append((t,k))
def own(t):
    import re
    ws=[w for w in re.split(r'[\s]+',titles[t]) if w]
    if not ws: return R.choice(kws)
    w=R.choice(ws); w2=R.choice(ws)
    if R.random()<.3: w=''.join(c for c in w if c.isalnum()) or w
    k=R.choice(['=','=','^',''])+w
    for _ in range(R.choice([0,1,1,2])):
        k+=R.choice([' ','  ','\t'])+R.choice(['!','!=','!^'])+R.choice([w2,strip(w2),w2[:3],w2[1:]])
    return k
pairs=[(t,own(t) if R.random()<.5 else k) for t,k in pairs]
json.dump({'titles':titles,'pairs':pairs},open(f'cases{seed}.json','w'),ensure_ascii=False)
print(len(titles),len(pairs))
