import re,subprocess,time
A=['adb','-s','127.0.0.1:5555']
def sh(c,t=30): return subprocess.run(A+['shell',c],capture_output=True,text=True,timeout=t).stdout.strip()
def res(i,r,d=''): print('RES',i,r,d,flush=True)
def _ip(): return sh('ip -br addr')
def tun(): return 'tun0' in _ip()
def eth(): return any(l.startswith('eth0') and 'UP' in l for l in _ip().splitlines())
def pid(): return sh('pidof com.ytfocus.app')
def nodes():
    sh('uiautomator dump /sdcard/e9.xml'); x=sh('cat /sdcard/e9.xml')
    out=[]
    for m in re.finditer(r'<node[^>]*>',x):
        s=m.group(0); g=lambda k:(re.search(k+'="([^"]*)"',s) or [0,''])[1]
        b=list(map(int,re.findall(r'\d+',g('bounds')))) or [0,0,0,0]
        out.append(dict(t=g('text'),d=g('content-desc'),c=g('clickable')=='true',b=b,cls=g('class'),rid=g('resource-id'),pk=g('package')))
    return out
def app(): sh('am start -n com.ytfocus.app/.MainActivity >/dev/null 2>&1 || monkey -p com.ytfocus.app -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1'); time.sleep(2.5)
def check(tag):
    n=nodes(); txt=[e for e in n if e['t']]
    clipped=[e['t'][:30] for e in n if e['b'][2]>720 or e['b'][3]>1280]
    small=[(e['t'][:20],e['b'][3]-e['b'][1]) for e in n if e['c'] and 0<e['b'][3]-e['b'][1]<96]
    for e in n:
        if e['c'] and 0<e['b'][3]-e['b'][1]<96: print('RAWSMALL',tag,e,flush=True)
    res(tag+'.ui',"INFO",f'nodes={len(n)} texts={len(txt)} offscreen={clipped[:5]} clickable<96px={small[:6]} pid={pid()} tun0={tun()} eth0={eth()}')
    return n
def waittun(t=60):
    s=time.time()
    while time.time()-s<t:
        if tun(): return round(time.time()-s,1)
        time.sleep(1)
    return None
def prefs_ok(): pass
app(); n0=check('base'); p0=pid()
# S2/C3/C4 attempts
res('S2','NOT-RUN','pageSkipped needs a response above the limit from real youtube; rig cannot craft a TLS youtube origin; no am/cmd/settings hook found: '+sh('cmd -l | grep -ci ytfocus'))
res('C3','NOT-RUN','breaking cert needs deleting YTFocus CA from user store (destructive, shared with Chrome-CA agent); not done')
res('C4','NOT-RUN','transient state window <1s, uiautomator cannot catch it')
# font 2.0
sh('settings put system font_scale 2.0'); time.sleep(4); app(); n=check('font2.0')
res('FONT2.0','PASS' if pid() and tun() else 'FAIL',f'pid_same={pid()==p0} tun0={tun()} nodes={len(n)}')
sh('input swipe 700 900 700 300'); n=check('font2.0.scrolled')
sh('settings put system font_scale 1.0'); time.sleep(3)
# battery saver
sh('cmd battery unplug >/dev/null 2>&1'); sh('settings put global low_power 1'); time.sleep(4); app(); n=check('saver')
res('SAVER','PASS' if pid() and tun() else 'FAIL',f'low_power={sh("settings get global low_power")} pid_same={pid()==p0} tun0={tun()}')
sh('settings put global low_power 0'); sh('cmd battery reset >/dev/null 2>&1')
# locale
o=sh('settings get system system_locales')
r=sh('cmd locale set-app-locales com.ytfocus.app --locales vi-VN 2>&1')
if not r or 'rror' not in r:
    time.sleep(3); app(); n=check('locale-vi')
    res('LOCALE','PASS' if pid() and tun() else 'FAIL',f'vi texts={[e["t"] for e in n if e["t"]][:6]} pid_same={pid()==p0}')
    sh('cmd locale set-app-locales com.ytfocus.app --locales ""')
else: res('LOCALE','NOT-RUN',r[:120])
# airplane x3
for i in range(1,4):
    sh('settings put global airplane_mode_on 1; am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true >/dev/null'); time.sleep(5); a=(tun(),eth(),'set='+sh('settings get global airplane_mode_on'))
    if a[2]!='set=1': res(f'AIR{i}','NOT-RUN','airplane setting did not change on redroid'); continue
    sh('settings put global airplane_mode_on 0; am broadcast -a android.intent.action.AIRPLANE_MODE --ez state false >/dev/null'); t=waittun(90); time.sleep(3)
    res(f'AIR{i}','PASS' if t is not None and eth() else 'FAIL',f'during tun0,eth0={a} tun0_recover_s={t} pid_same={pid()==p0} airplane={sh("settings get global airplane_mode_on")}')
res('AIR.final','INFO',f'tun0={tun()} eth0={eth()} font={sh("settings get system font_scale")} low_power={sh("settings get global low_power")}')
