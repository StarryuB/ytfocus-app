import re,subprocess,time,os
exec(open('/tmp/fin/tk9.py').read().split("def edits")[0])
D='/work/shared/ytf-critic/shots/layout/'; os.makedirs(D,exist_ok=True)
def shot(name):
    p=D+name+'.png'
    open(p,'wb').write(subprocess.run(A+['exec-out','screencap','-p'],capture_output=True).stdout); print('SHOT',p,os.path.getsize(p),flush=True)
def goto(rx_row):
    n=dump(); r=has(n,rx_row)
    if r: tap(r[0]); return True
    return False
def scroll_find(rx,tries=5):
    for _ in range(tries):
        n=dump(); r=has(n,rx)
        if r: return r[0]
        sh('input swipe 705 1000 705 300 500'); time.sleep(1)
    return None

pp=sh('pm path com.ytfocus.app').strip().replace('package:','')
print('APK',pp,sh('sha256sum '+pp).split()[0] if pp else '',sh('dumpsys package com.ytfocus.app | grep -E "versionCode|versionName|lastUpdateTime"').replace('\n',' | '),flush=True)
try:
    for dens,dp in (('360','320dp'),('320','360dp')):
        for font in ('1.3','2.0'):
            sh(f'settings put system font_scale {font}'); sh(f'wm density {dens}'); sh('settings put system accelerometer_rotation 0; settings put system user_rotation 0'); time.sleep(3)
            sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(3)
            for _ in range(4):
                if has(dump(),r'Chứng chỉ'): break
                back(); sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(2)
            if not goto(r'^Chứng chỉ'): print('ERR no cert row',dp,font,flush=True); continue
            tag=f'vi_font{font.replace(".","")}_{dp}'
            shot(f'cert_body_{tag}'); n=dump(); print('LINES',tag,'body',[e['t'] for e in n if e['t']],flush=True)
            sh('input swipe 705 1000 705 300 500'); time.sleep(1); shot(f'cert_cromite_hint_{tag}'); n=dump(); print('LINES',tag,'hint',[e['t'] for e in n if e['t']],flush=True)
            sh('input swipe 705 1000 705 300 500'); time.sleep(1); shot(f'cert_remove_{tag}')
            back()
finally:
    sh('wm density reset'); sh('settings put system font_scale 1.0'); print('RESTORED',sh('wm density').replace('\n','|'),sh('settings get system font_scale'),flush=True)
