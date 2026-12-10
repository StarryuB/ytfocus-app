import json,sys
from ref import *
seed=sys.argv[1]
d=json.load(open(f'cases{seed}.json'))
tot=ex=fired=ex_w=fired_w=0; ex_c=fired_c=0
for t,k in d['pairs']:
    p=parse(k)
    if p is None: continue
    tot+=1
    mode,text,xs=p
    if not xs: continue
    ex+=1
    h=norm(d['titles'][t])
    if not h: continue
    base= word_in(text,h) if mode=='w' else h.startswith(text) if mode=='s' else text in h
    if not base: continue
    # which exclusion hit
    for n,w in xs:
        if (word_in(n,h) if w else n in h):
            fired+=1
            if w: fired_w+=1
            else: fired_c+=1
            break
print(seed,'valid',tot,'with-excl',ex,'flipped-by-excl',fired,'(whole-word excl',fired_w,'contains excl',fired_c,')')
