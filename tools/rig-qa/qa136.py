import socket; socket.setdefaulttimeout(30)
import sys,json,time,urllib.request
sys.path.insert(0,'/work/bn')
from cdphelper import cdp
P=9341
import cdphelper
_src=open(cdphelper.__file__).read().replace('/devtools/page/{pid}','{pid}'); _ns={}; exec(compile(_src,'cp','exec'),_ns); cdp_raw=_ns['cdp']
def http(p): return urllib.request.urlopen(f"http://127.0.0.1:{P}{p}",timeout=10).read().decode()
bw=json.loads(http('/json/version'))['webSocketDebuggerUrl']; BP='/'+bw.split('/',3)[3]
TID=cdp_raw(BP,'Target.createTarget',{'url':'about:blank'},mid=3,port=P)['result']['targetId']
PATH='/devtools/page/'+TID
cdp_raw(PATH,'Page.bringToFront',{},mid=4,port=P)
def page(): return PATH
def cdp(pid,method,params=None,mid=1,port=P): return cdp_raw(pid,method,params,mid=mid,port=port)
def ev(pid,expr):
    r=cdp_raw(pid,"Runtime.evaluate",{"expression":expr,"returnByValue":True},mid=2,port=P)
    return r.get("result",{}).get("result",{}).get("value")
JS="""JSON.stringify((()=>{const sel='ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-rich-item-renderer,ytm-playlist-video-renderer';
const vis=[...document.querySelectorAll(sel)].filter(e=>getComputedStyle(e).display!=='none'&&!e.closest('.ytf-keyword-hidden')&&e.offsetHeight>0).length;
const rx=/Đã ẩn bởi bộ lọc YTFocus|Hidden by YTFocus filter|Kết quả đã bị ẩn|Results hidden/;
const nt=[...document.querySelectorAll('*')].filter(e=>e.children.length===0&&rx.test(e.textContent)&&e.offsetHeight>0).length;
const v=document.querySelector('video');
return {t:Math.round(performance.now()/1000),cards:vis,hidden:document.querySelectorAll('.ytf-keyword-hidden').length,msg:document.querySelectorAll('ytm-message-renderer').length,blocked:document.documentElement.classList.contains('ytf-blocked'),empty:document.querySelectorAll('ytm-message-renderer').length>0,emptyH:(document.querySelector('ytm-message-renderer')||{}).offsetHeight||0,notices:nt,filtering:!!document.getElementById('ytf-css'),ytfJs:!!document.getElementById('ytf-css'),vid:v?v.readyState:-1,body:document.body.innerText.replace(/\\s+/g,' ').slice(0,90),err:0}})())"""
def run(name,url,secs=60,step=5):
    pid=page(); cdp(pid,"Page.navigate",{"url":url},mid=1,port=P)
    first=None; last=None
    t0=time.time()
    while time.time()-t0<secs:
        time.sleep(step)
        try: s=ev(pid,JS)
        except Exception as e: s=json.dumps({"err":str(e)[:60]})
        d=json.loads(s) if s else {'err':'ev-none'}
        last=s
        ok=d.get('cards',0)>=1 or d.get('msg',0)>=1 or d.get('notices',0)>=1 or d.get('blocked')
        print(time.strftime('%H:%M:%S'),name,int(time.time()-t0),s,flush=True)
        if ok and first is None: first=int(time.time()-t0)
    print('RESULT',name,'first_ok_s=',first,'PASS' if first is not None else 'FAIL',flush=True)
    return last
if __name__=="__main__":
    S="https://m.youtube.com/"
    for i in range(5): run(f"E2.{i}",S+"results?search_query=kotlin+coroutines&hl=vi")
    run("E1",S+"results?search_query=french&hl=vi")
    run("N8vi",S+"?hl=vi"); run("N8en",S+"?hl=en")
    pid=page(); cdp(pid,"Page.navigate",{"url":S+"results?search_query=kotlin+tutorial&hl=vi"},mid=1,port=P); time.sleep(15)
    href=ev(pid,"(document.querySelector('a[href^=\"/watch?v=\"]')||{}).getAttribute&&document.querySelector('a[href^=\"/watch?v=\"]').getAttribute('href')")
    print('watch href',href)
    if href:
        for i in range(3): run(f"E3.{i}",S+href.lstrip('/')+"&hl=vi")
    run("E6back",S+"?hl=vi",30)
    try: cdp_raw(BP,'Target.closeTarget',{'targetId':TID},mid=5,port=P)
    except Exception as e: print('close',e)
