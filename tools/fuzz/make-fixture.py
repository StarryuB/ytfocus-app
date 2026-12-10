# usage: python3 gen.py 7 && python3 make-fixture.py  (writes kw-fuzz.tsv.gz; copy to app/src/test/resources/)
import json,gzip
from ref import match
d=json.load(open('cases7.json')); T=d['titles'][:1500]; rows=[]
for t,k in d['pairs']:
    if t>=1500: break
    r=match(k,T[t]); e='N' if r is None else ('1' if r else '0')
    rows.append(T[t].encode().hex()+'\t'+k.encode().hex()+'\t'+e)
open('kw-fuzz.tsv.gz','wb').write(gzip.compress('\n'.join(rows).encode(),9,mtime=0))
