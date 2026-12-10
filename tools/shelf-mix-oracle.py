#!/usr/bin/env python3
"""Oracle for tools/dom-fuzz-shelf-mix.js cases. Usage: python3 tools/shelf-mix-oracle.py <cases.json>
Replica (NOT the Kotlin code) of JsonFilter.shouldRemove/walk/isEmptiedSection for richSectionRenderer > richShelfRenderer > richItemRenderer(reelItemRenderer | gridVideoRenderer | lockupViewModel VIDEO),
plus the rule oracle: a shelf drops under hideShorts only when it has a Shorts leaf (reel card or Shorts header icon) AND no plain-video leaf; a shelf whose cards are all removed drops (emptied); card removal = hideShorts&reel, hide keyword, show-only miss.
Compares JSON replica vs rule vs DOM (jsdom run of the real injection.js)."""
import json,sys,unicodedata
OLD=len(sys.argv)>2 and sys.argv[2]=='--old-json'   # teeth: pre-fix JsonFilter dropped a shelf on any Shorts leaf, mixed shelves included
def norm(s): return ''.join(c for c in unicodedata.normalize('NFKD',s) if not unicodedata.combining(c)).lower().strip()
TITLE_KEYS={'title','headline'}; SHORTS_LEAF={'reelItemRenderer','shortsLockupViewModel','reelShelfRenderer'}
PLAIN={'videoRenderer','gridVideoRenderer','compactVideoRenderer','playlistRenderer'}; LIST_TYPES={'LOCKUP_CONTENT_TYPE_PLAYLIST','LOCKUP_CONTENT_TYPE_COURSE','LOCKUP_CONTENT_TYPE_PODCAST'}
def collect(n,out):
    if isinstance(n,dict):
        for k,v in n.items():
            if k in ('simpleText','content') and isinstance(v,str): out.append(v)
            else: collect(v,out)
    elif isinstance(n,list):
        for v in n: collect(v,out)
def title_of(r):
    out=[]
    for k,v in r.items():
        if k in TITLE_KEYS: collect(v,out)
        elif k=='metadata':
            def tf(n):
                if isinstance(n,dict):
                    for kk,vv in n.items():
                        if kk in TITLE_KEYS: collect(vv,out)
                        elif isinstance(vv,(dict,list)): tf(vv)
                elif isinstance(n,list):
                    for vv in n: tf(vv)
            tf(v)
    return norm(' '.join(out))
def blocks(title,cfg):
    if not title: return False
    if any(norm(k) in title for k in cfg['keywords']): return True
    if cfg['showKeywords']: return not any(norm(k) in title for k in cfg['showKeywords'])
    return False
def has_plain(n,d=0):
    if d>8: return False
    if isinstance(n,dict):
        for k,v in n.items():
            if k in PLAIN: return True
            if k=='lockupViewModel' and v.get('contentType') not in LIST_TYPES: return True
            if k in SHORTS_LEAF: continue
            if isinstance(v,(dict,list)) and has_plain(v,d+1): return True
    elif isinstance(n,list): return any(has_plain(v,d+1) for v in n)
    return False
def has_shorts(n,d=0):
    if d>8: return False
    if isinstance(n,dict):
        for k,v in n.items():
            if k in SHORTS_LEAF: return True
            if k=='iconType' and 'SHORTS' in str(v): return True
            if isinstance(v,(dict,list)) and has_shorts(v,d+1): return True
    elif isinstance(n,list): return any(has_shorts(v,d+1) for v in n)
    return False
def should_remove(el,cfg):
    for k,v in el.items():
        if k in ('richSectionRenderer','richShelfRenderer','gridShelfViewModel','shelfRenderer'):
            if cfg['hideShorts'] and has_shorts(v) and (OLD or not has_plain(v)): return True
        elif k=='richItemRenderer':
            c=v.get('content',{})
            if cfg['hideShorts'] and any(x in c for x in SHORTS_LEAF): return True
            if cfg['keywords'] or cfg['showKeywords']:
                for vk,r in c.items():
                    if isinstance(r,dict) and blocks(title_of(r),cfg): return True
    return False
def empty_section(el):
    if len(el)!=1: return False
    sec=el.get('richSectionRenderer',{}).get('content',{})
    return sec.get('richShelfRenderer',{}).get('contents')==[]
def walk(node,cfg):
    removed=0
    if isinstance(node,list):
        i=len(node)-1
        while i>=0:
            el=node[i]
            if isinstance(el,dict) and should_remove(el,cfg): del node[i]; removed+=1
            elif isinstance(el,(dict,list)):
                r=walk(el,cfg); removed+=r
                if r>0 and isinstance(el,dict) and empty_section(el): del node[i]; removed+=1
            i-=1
    elif isinstance(node,dict):
        for v in list(node.values()): removed+=walk(v,cfg)
    return removed
def to_json(case):
    feed=[]
    for si,s in enumerate(case['shelves']):
        items=[]
        for ci,c in enumerate(s['cards']):
            t=c['title']
            if c['kind']=='reel': leaf={'reelItemRenderer':{'headline':{'simpleText':t},'_id':ci}}
            elif c['kind']=='grid': leaf={'gridVideoRenderer':{'title':{'simpleText':t},'_id':ci}}
            else: leaf={'lockupViewModel':{'contentType':'LOCKUP_CONTENT_TYPE_VIDEO','metadata':{'lockupMetadataViewModel':{'title':{'content':t}}},'_id':ci}}
            items.append({'richItemRenderer':{'content':leaf}})
        hdr={'richShelfRenderer':{'contents':items}}
        if s['hdrShorts']: hdr['richShelfRenderer']['icon']={'iconType':'SHORTS'}
        feed.append({'richSectionRenderer':{'content':hdr,'_sid':si}})
    return feed
def json_result(case):
    feed=to_json(case); walk(feed,case['cfg']); kept={}
    for el in feed:
        sec=el['richSectionRenderer']; kept[sec['_sid']]={ci['richItemRenderer']['content'][next(iter(ci['richItemRenderer']['content']))]['_id'] for ci in sec['content']['richShelfRenderer']['contents']}
    return kept
def rule(case):
    cfg=case['cfg'];res=[]
    for s in case['shelves']:
        cards=s['cards'];sh=s['hdrShorts'] or any(c['kind']=='reel' for c in cards);pl=any(c['kind']!='reel' for c in cards)
        if cfg['hideShorts'] and sh and not pl: res.append((True,set()));continue
        keep={i for i,c in enumerate(cards) if not ((cfg['hideShorts'] and c['kind']=='reel') or blocks(norm(c['title']),cfg))}
        res.append((bool(cards) and not keep,keep))
    return res
   # teeth: pre-fix JsonFilter dropped a shelf on any Shorts leaf, mixed shelves included
cases=json.load(open(sys.argv[1]));cnt={};fails=[];stats={'shelves':0,'dropped':0,'mixed_kept':0,'cards':0}
for c in cases:
    jr=json_result(c);ru=rule(c)
    for si,s in enumerate(c['shelves']):
        n=len(s['cards']);stats['shelves']+=1;stats['cards']+=n
        dropped,keep=ru[si];jd=si not in jr;jkeep=jr.get(si,set())
        if dropped: stats['dropped']+=1
        elif any(x['kind']=='reel' for x in s['cards']) and any(x['kind']!='reel' for x in s['cards']): stats['mixed_kept']+=1
        dd=c['dom'][si];dom_drop=dd['hidden'];dom_keep={i for i,h in enumerate(dd['cards']) if not h}
        def rec(k):
            cnt[k]=cnt.get(k,0)+1;fails.append((k,c['seed'],si,c['cfg'],[(x['kind'],x['title'][:25]) for x in s['cards']],s['hdrShorts'],'rule',dropped,sorted(keep),'json',jd,sorted(jkeep),'dom',dom_drop,sorted(dom_keep)))
        if jd!=dropped or (not dropped and jkeep!=keep): rec('JSON replica != rule')
        if dom_drop!=dropped or (not dropped and dom_keep!=keep): rec('DOM != rule'+(' (shelf drop)' if dom_drop!=dropped else ' (card set)'))
    if c.get('err'): cnt['THROW']=cnt.get('THROW',0)+1
print('cases',len(cases),json.dumps(stats));print('FAIL counts',json.dumps(cnt,indent=1))
for f in fails[:6]: print('  ',json.dumps(f))
print(('FAIL shelf-mix: '+str(len(fails))) if fails else 'PASS shelf-mix');sys.exit(1 if fails else 0)
