import re,subprocess,time
A=['adb','-s','127.0.0.1:5555']
def sh(c,t=40): return subprocess.run(A+['shell',c],capture_output=True,text=True,timeout=t).stdout
def res(i,r,d=''): print('RES',i,r,d,flush=True)
def dump():
    sh('uiautomator dump /sdcard/t.xml'); x=sh('cat /sdcard/t.xml'); n=[]
    for m in re.finditer(r'<node[^>]*>',x):
        s=m.group(0); g=lambda k:(re.search(k+r'="([^"]*)"',s) or [0,''])[1]
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s)
        if b: n.append(dict(t=g('text'),d=g('content-desc'),cls=g('class'),c=g('clickable')=='true',b=tuple(map(int,b.groups()))))
    return n
def has(n,rx): return [e for e in n if re.search(rx,e['t']) or re.search(rx,e['d'])]
def tap(e): b=e['b']; sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1.5)
def back(): sh('input keyevent 4'); time.sleep(1.2)
def launch(): sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(3)
def home():
    launch()
    for _ in range(3):
        n=dump()
        if has(n,r'^Chặn theo từ khóa$'): return n
        back(); launch()
    return dump()
def edits(n): return [e for e in n if 'EditText' in e['cls']]
def ensure_vpn(): return subprocess.run(['bash','/tmp/rig_vpn_ensure.sh'],capture_output=True,text=True).returncode==0
def goto_kw():
    n=home(); r=has(n,r'^Chặn theo từ khóa$'); tap(r[0]); return dump()
def goto_topic():
    n=home(); r=has(n,r'^Chủ đề$'); tap(r[0]); n=dump(); p=has(n,r'Programming|Lập trình')
    if not p:
        print('RAW topics page',[(e['t'][:30],e['b']) for e in n if e['t']],flush=True); raise RuntimeError('no Programming row')
    tap(p[0]); return dump()
def endtype(e,w):
    tap(e); sh('input keycombination 113 123'); time.sleep(.5); sh('input text '+w)
def endclean(e,w):
    tap(e); sh('input keycombination 113 123'); time.sleep(.5)
    for _ in range(len(w)): sh('input keyevent 67')
def run(kind,i):
    w=f'zqa{kind[0]}{i}x'
    n=goto_kw() if kind=='kw' else goto_topic()
    ed=edits(n)
    if not ed: res(f'TK.{kind}{i}','NOT-RUN','no EditText'); return None
    idx=0 if kind=='kw' else i%min(3,len(ed))
    f=ed[idx]; before=f['t']
    endtype(f,w); typed=[e for e in edits(dump()) if w in e['t']]
    if not typed: res(f'TK.{kind}{i}','NOT-RUN','typing did not register before rotate (probe)'); back(); return None
    sh('settings put system accelerometer_rotation 0'); sh('settings put system user_rotation 1')  # rotate immediately
    sh('am force-stop com.ytfocus.app'); t0=time.time()
    sh('settings put system user_rotation 0'); time.sleep(1)
    ensure_vpn()
    n=goto_kw() if kind=='kw' else goto_topic()
    ed=edits(n); f2=ed[idx] if len(ed)>idx else None
    kept=bool(f2 and w in f2['t'])
    res(f'TK.{kind}{i}','KEPT' if kept else 'LOST',f'field#{idx} word={w} len_before={len(before)} len_after={len(f2["t"]) if f2 else None}')
    if kept: endclean(f2,w)
    return kept
for kind in ('kw','topic'):
    k=0
    for i in range(1,6):
        try: k+= 1 if run(kind,i) else 0
        except Exception as ex: res(f'TK.{kind}{i}','ERR',repr(ex)[:100])
    res(f'TK.{kind}.total','INFO',f'kept {k}/5')
