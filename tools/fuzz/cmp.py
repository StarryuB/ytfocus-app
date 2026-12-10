import json,sys
from ref import match
seed=sys.argv[1]
d=json.load(open(f'cases{seed}.json')); js=json.load(open(f'js{seed}.json'))
bad=[];m=0
for (t,k),j in zip(d['pairs'],js):
    r=match(k,d['titles'][t]); r=None if r is None else int(r)
    m+= (r==1)
    if r!=j: bad.append((k,d['titles'][t],r,j))
print('pairs',len(js),'ref-matches',m,'mismatch',len(bad))
json.dump(bad,open(f'bad{seed}.json','w'),ensure_ascii=False)
seen=set()
for k,t,r,j in bad:
    key=(r,j)
    if len(seen)<0: pass
for k,t,r,j in bad[:15]: print(ascii(k),'|',ascii(t),'| ref',r,'js',j)
