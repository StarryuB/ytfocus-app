import json,sys,unicodedata as U
sys.path.insert(0,sys.argv[1]+'/tools/fuzz')
import ref
R=json.load(open(sys.argv[2])); bad=0; n=0
for r in R:
    l=r['l']
    if 'err' in r: bad+=1; print('THREW',ascii(l)[:100],r['err']); continue
    p=ref.parse(l); n+=1
    kw=r['kw']
    exp=None if p is None else {'mode':{'c':'contains','w':'word','s':'starts'}[p[0]],'text':p[1],'excl':[{'text':t,'word':w} for t,w in p[2]]}
    exp=json.loads(json.dumps(exp))   # lone surrogate halves pair up when json re-reads them: same as JS UTF-16
    if exp!=kw:
        bad+=1
        if bad<=8: print('DIFF',ascii(l)[:90],'js=',ascii(json.dumps(kw))[:120],'ref=',ascii(json.dumps(exp))[:120])
print('compared',n,'diffs',bad)
