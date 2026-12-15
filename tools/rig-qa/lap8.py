import re,subprocess,time,sys
A=['adb','-s','127.0.0.1:5555']
def sh(c,t=30): return subprocess.run(A+['shell',c],capture_output=True,text=True,timeout=t).stdout
def res(i,r,d=''): print('RES',i,r,d,flush=True)
def dump():
    sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml'); n=[]
    for m in re.finditer(r'<node[^>]*>',x):
        s=m.group(0); g=lambda k:(re.search(k+r'="([^"]*)"',s) or [0,''])[1]
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s)
        if b: n.append(dict(t=g('text'),d=g('content-desc'),c=g('clickable')=='true',b=tuple(map(int,b.groups()))))
    return n
def has(n,rx): return [e for e in n if re.search(rx,e['t']) or re.search(rx,e['d'])]
def h(e): return e['b'][3]-e['b'][1]
def tap(e):
    b=e['b']; sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1.5)
def back(): sh('input keyevent 4'); time.sleep(1.2)
def swipe_up():
    sz=re.search(r'(\d+)x(\d+)',sh('wm size')).groups(); w,hh=int(sz[0]),int(sz[1])
    # current orientation: use dump bounds max
    return w,hh
def scroll(n):
    mx=max(e['b'][2] for e in n); my=max(e['b'][3] for e in n)
    # start above the keyword text fields (they swallow vertical drags): 45% of the screen height
    sh(f'input swipe {mx//2} {int(my*0.45)} {mx//2} {int(my*0.08)} 500'); time.sleep(1)
def find_scroll(rx,tries=4):
    allv=[]; n=dump()
    for i in range(tries):
        f=has(n,rx)
        allv+=n
        if f: return f[0],n,allv
        scroll(n); n=dump()
    return None,n,allv
def rot(v): sh(f'settings put system user_rotation {v}'); time.sleep(2.5)
def home():
    sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(2.5)
    for _ in range(3):
        n=dump()
        if has(n,r'^Chặn theo từ khóa$|^Block by keyword$'): return n
        back(); sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(2)
    return dump()
pk=sh('dumpsys package com.ytfocus.app')
print('versionName',re.findall(r'versionName=(\S+)',pk)[:1],'versionCode',re.findall(r'versionCode=(\d+)',pk)[:1],flush=True)
acc0=sh('settings get system accelerometer_rotation').strip(); ur0=sh('settings get system user_rotation').strip()
print('rotation before',acc0,ur0,flush=True)
sh('settings put system accelerometer_rotation 0'); rot(0)
try:
    n=home()
    # S1, C1, C2, C6, K1
    bad=has(n,r'chưa được lọc: 0|%1\$d|without filtering: 0')
    res('S1','FAIL' if bad else 'PASS',str([e['t'] for e in bad]) or 'no skipped-page line at 0')
    skipped=has(n,r'chưa được lọc|without filtering'); print('S2 info: skipped line present at home:',[e['t'] for e in skipped],flush=True)
    res('S2','NOT-RUN','cannot force pageSkipped>0 on rig')
    ok=[e for e in n if e['t'].startswith('✓')]
    cs=[e for e in n if re.search(r'^(Đã cài|Installed|Cần chú ý|Needs attention|Đang kiểm tra|Checking)$',e['d'])]
    if not has(n,r'^Chứng chỉ$|^Certificate$'): res('C1','FAIL','no cert row')
    elif not cs: res('C1','NOT-RUN','no spoken state content-desc: APK lacks dd2583b (or uiautomator hides it); values='+str([(e['t'],e['d']) for e in n if re.search(r'[✓!…]',e['t'])]))
    else:
        res('C1','PASS' if ok and any(e['d'] in('Đã cài','Installed') for e in cs) and h(ok[0])>=0 else 'FAIL',str([(e['t'],e['d'],e['b']) for e in cs]))
        res('C2','PASS' if not has(n,r'^(Cần chú ý|Needs attention)$') else 'FAIL','')
        row=[e for e in n if e['t'].startswith('✓')]
    res('C4','NOT-RUN','transient state not captured')
    res('C3','NOT-RUN','cannot break cert on rig')
    res('C6','FAIL' if has(n,r'QUIC') else 'PASS','QUIC text at Home' if has(n,r'QUIC') else 'no QUIC at Home')
    res('K1','FAIL' if has(n,r'Mỗi dòng một từ khóa|One keyword per line') else 'PASS','help text absent from Home' )
    # C5
    t=has(n,r'^Chứng chỉ$|^Certificate$')
    if t:
        tap(t[0]); n2=dump(); res('C5','PASS' if has(n2,r'Quay lại|Back') and len(has(n2,r'Chứng chỉ|Certificate'))>=1 and not has(n2,r'^Ẩn thành phần trang$|^Hide page elements$') else 'FAIL',str([e['t'] for e in n2 if e['t']][:6])); n=home()
    # Keywords page
    kr=has(n,r'^Chặn theo từ khóa$|^Block by keyword$')
    if not kr: res('K2','FAIL','row Chặn theo từ khóa missing')
    else:
        tap(kr[0]); n=dump()
        on_kw=bool(has(n,r'Quay lại|Back')) and not has(n,r'^Ẩn thành phần trang$|^Hide page elements$')
        res('R1.pre','PASS' if on_kw else 'FAIL','on keywords page' if on_kw else str([e['t'] for e in n][:8]))
        fr,nn,allv=find_scroll(r'^Cú pháp từ khóa$|^Keyword syntax$')
        if not fr:
            res('K2','NOT-RUN','no fold row on Keywords page: APK lacks 66e4407; help visible='+str(bool(has(allv,r'Mỗi dòng một từ khóa|One keyword per line'))))
            res('K3','NOT-RUN',''); res('K4','NOT-RUN',''); res('K5','NOT-RUN',''); res('R4','NOT-RUN','')
        else:
            vis=has(nn,r'Mỗi dòng một từ khóa|One keyword per line')
            val=[e for e in nn if e['t'] in ('+','−') and abs(e['b'][1]-fr['b'][1])<80]
            res('K2','PASS' if not vis and val and val[0]['t']=='+' else 'FAIL','helpVisible=%s value=%s'%(bool(vis),[e['t'] for e in val]))
            res('K5','PASS' if h(fr)>=96 else 'FAIL','row height px %d'%h(fr))
            tap(fr); n3=dump(); op=has(n3,r'Mỗi dòng một từ khóa|One keyword per line')
            res('K3','PASS' if op else 'FAIL','help shown after tap' if op else 'not shown')
            rot(1); n4=dump(); still=bool(has(n4,r'Quay lại|Back')) and not has(n4,r'^Ẩn thành phần trang$|^Hide page elements$'); f4,n4b,a4=find_scroll(r'Mỗi dòng một từ khóa|One keyword per line',3)
            res('R1','PASS' if still else 'FAIL','landscape still on keywords page' if still else str([e['t'] for e in n4][:8]))
            res('R4','PASS' if f4 else 'FAIL','help still open after rotate' if f4 else 'help folded/lost after rotate')
            rot(0); n5=dump()
            fr2,n5b,_=find_scroll(r'^Cú pháp từ khóa$|^Keyword syntax$',3)
            if fr2:
                tap(fr2); n6=dump(); res('K4','PASS' if not has(n6,r'Mỗi dòng một từ khóa|One keyword per line') else 'FAIL','')
            else: res('K4','FAIL','row lost after rotate back')
        back()
    n=home()
    # Topics editor
    tr=has(n,r'^Chủ đề$|^Topics$')
    if tr:
        tap(tr[0]); n=dump(); pr=has(n,r'^Programming$')
        if pr:
            tap(pr[0]); n=dump(); in_ed=bool(has(n,r'^Tên$|^Name$'))
            fr,nn,allv=find_scroll(r'^Cú pháp từ khóa$|^Keyword syntax$',5)
            if not fr:
                for i in ('T1','T2','T3','R3'): res(i,'NOT-RUN','no fold row in editor after scrolling: APK lacks it; "Đặt =" visible=%s'%bool(has(allv,r'Đặt =|Prefix =')))
            else:
                lng=has(nn,r'Đặt = trước|Prefix = ')
                val=[e for e in nn if e['t'] in ('+','−') and abs(e['b'][1]-fr['b'][1])<80]
                res('T1','PASS' if not lng and val and val[0]['t']=='+' and h(fr)>=96 else 'FAIL','longHint=%s value=%s h=%d'%(bool(lng),[e['t'] for e in val],h(fr)))
                tap(fr); n2=dump(); lng2=has(n2,r'Đặt = trước|Prefix = ')
                res('T2','PASS' if lng2 else 'FAIL','hint shown' if lng2 else 'not shown (after tap)')
                rot(1); n3=dump(); a3=n3
                f3,n3b,a3=find_scroll(r'Đặt = trước|Prefix = ',4)
                ed=bool(has(a3,r'^Tên$|^Name$|Xóa chủ đề|Delete topic|Cú pháp từ khóa|Keyword syntax'))
                res('R2','PASS' if ed and has(a3,r'Programming') else 'FAIL','landscape still in Programming editor' if ed else 'left editor')
                res('R3','PASS' if f3 else 'FAIL','hint still open after rotate' if f3 else 'hint folded/lost after rotate')
                rot(0); f4,n4,_=find_scroll(r'^Cú pháp từ khóa$|^Keyword syntax$',4)
                if f4:
                    tap(f4); n5=dump(); res('T3','PASS' if not has(n5,r'Đặt = trước|Prefix = ') else 'FAIL','')
                else: res('T3','FAIL','row lost')
        else: res('T1','FAIL','Programming topic not found')
        back(); back()
    else: res('T1','FAIL','Chủ đề row missing')
    sh('screencap -p /sdcard/lap8.png')
finally:
    sh(f'settings put system user_rotation {ur0 if ur0 in "0123" else 0}'); sh(f'settings put system accelerometer_rotation {acc0 if acc0 in "01" else 1}')
    print('rotation after',sh('settings get system accelerometer_rotation').strip(),sh('settings get system user_rotation').strip(),flush=True)
    res('R6','PASS' if sh('settings get system user_rotation').strip()==(ur0 if ur0 in "0123" else '0') else 'FAIL','restored')
    sh('am start -n com.ytfocus.app/.MainActivity')
