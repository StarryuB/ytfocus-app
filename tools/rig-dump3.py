# rig-dump3.py: same harness as /data/vpnres/hydr2.py (crit.begin/Tab/finish), signed out, m.youtube.com.
# Dumps hydrated DOM (gz), a tag/renderer census (json) and a screenshot for each URL, to measure the toggles still marked "chưa đo".
# Run via the VPN agent like hydr2job.sh (timeout 560). Output dir /data/ytfocus/real6. Nothing here is a verified selector: leads only.
import sys,gzip,json,time,os,base64,re; sys.path.insert(0,'/data/vpnres')
from crit import *
OUTD='/data/ytfocus/real6'; os.makedirs(OUTD,exist_ok=True)
# (name, url, toggles it can measure, what to click/scroll)
CASES=[
 ('channel-mkbhd','https://m.youtube.com/@MKBHD','hideMerch (merch/product shelf, HYPOTHESIS: the channel may have one)',None),
 ('shorts-comments','SHORTS_FROM:https://m.youtube.com/@BlenderOfficial/shorts','hideCommentAvatars (mobile comment panel), shorts overlay','comments'),
 ('playlist-page','https://m.youtube.com/playlist?list=PLa1F2ddGya_-I9y1nXALrBqrZNdlUE012','hidePlaylist DOM names (playlist page; library path is exempt in code)',None),
 ('results-playlist-filter','https://m.youtube.com/results?search_query=blender+tutorial&sp=EgIQAw%253D%253D','hidePlaylist/hideMixes DOM names in results (compactPlaylistRenderer cards)',None),
 ('results-mix','https://m.youtube.com/results?search_query=taylor+swift+mix','hideMixes: search Mix card (universalWatchCardRenderer hero) DOM tags',None),
 ('hashtag-music','https://m.youtube.com/hashtag/music','hideInaptShelves / card tags on a hashtag page',None),
 ('live-nasa','https://m.youtube.com/@NASA/live','hideChat (HYPOTHESIS: live chat panel; may show Video unavailable)',None),
 ('embed','https://www.youtube.com/embed/pvUy69I_Xuk','/embed page structure (not covered by any rule)',None),
]
RE_NAMES="playlist|panel|merch|shop|product|fundrais|donat|chat|engagement|offer|ticket|ad[A-Z]|promo|mix|radio|comment|shelf|lockup"
CENSUS_JS="""(function(){var t={};document.querySelectorAll('*').forEach(function(e){var n=e.tagName.toLowerCase();if(n.indexOf('-')>0)t[n]=(t[n]||0)+1});
var names={};try{var s=document.documentElement.innerHTML.match(/ytInitialData\\s*=\\s*'((?:[^'\\\\]|\\\\.)*)'/);if(s){var j=JSON.parse(eval("'"+s[1]+"'"));(function w(o){if(Array.isArray(o))return o.forEach(w);if(o&&typeof o=='object')for(var k in o){if(/(Renderer|ViewModel)$/.test(k)&&new RegExp('%s','i').test(k))names[k]=(names[k]||0)+1;w(o[k])}})(j)}}catch(e){names._err=String(e).slice(0,80)}
return {url:location.href,title:document.title,tags:t,names:names,video:!!document.querySelector('video'),body:(document.body?document.body.innerText.slice(0,200):'')}})()""" % RE_NAMES
def shot(tab,name):
    try:
        d=tab.call('Page.captureScreenshot',{'format':'png'},t=20); open(f'{OUTD}/{name}.png','wb').write(base64.b64decode(d['result']['data'])); return name+'.png'
    except Exception as e: return 'shot-failed '+repr(e)[:60]
def dumphtml(tab,name):
    h=tab.ev('document.documentElement.outerHTML',t=40) or ''; p=f'{OUTD}/{name}.html.gz'; open(p,'wb').write(gzip.compress(h.encode('utf-8','replace'))); return os.path.getsize(p)
def run():
    L=begin('RIGDUMP3'); tab=Tab(); notes={}
    for name,url,why,act in CASES:
        try:
            if url.startswith('SHORTS_FROM:'):
                tab.nav(url[12:],35,clear=True); time.sleep(5)
                ids=json.loads(tab.ev("JSON.stringify([...new Set([...document.querySelectorAll('a[href*=\"/shorts/\"]')].map(a=>a.getAttribute('href')))].slice(0,3))") or '[]')
                if not ids: notes[name]={'why':why,'error':'no shorts link found'}; continue
                url='https://m.youtube.com'+ids[0]
            tab.nav(url,40,clear=True); time.sleep(12); tab.ev('window.scrollBy(0,1500);1'); time.sleep(3)
            if act=='comments':
                tab.ev("(function(){var b=document.querySelector('[aria-label*=omment],ytm-comments-entry-point-header-renderer,button[aria-label*=omment]');if(b){b.click();window.__cc=1}})();1"); time.sleep(5)
            c=json.loads(tab.ev('JSON.stringify('+CENSUS_JS+')',t=30) or '{}'); c['why']=why; c['clicked']=tab.ev('window.__cc||0') if act else None
            c['gz']=dumphtml(tab,name); c['shot']=shot(tab,name); c['capturedAt']=time.strftime('%FT%TZ',time.gmtime())
            notes[name]=c; print(name,{k:c.get(k) for k in ('url','title','video','gz')},list((c.get('names') or {}).items())[:12],flush=True)
        except Exception as e: notes[name]={'why':why,'error':repr(e)[:200]}; print(name,'ERR',repr(e)[:120],flush=True)
    tab.close(); json.dump(notes,open(OUTD+'/rigdump3-summary.json','w'),indent=1,ensure_ascii=False); L=finish('RIGDUMP3',L); print('\n'.join(L))
run()
