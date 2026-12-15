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
def run(lang,font):
    tag=f'{lang}_font{font.replace(".","")}'
    sh(f'settings put system font_scale {font}'); sh('wm density 360'); sh('settings put system accelerometer_rotation 0; settings put system user_rotation 0')
    sh(f'cmd locale set-app-locales com.ytfocus.app --locales {"vi-VN" if lang=="vi" else "en-US"}'); time.sleep(3)
    sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(3)
    for _ in range(3):
        if has(dump(),r'Chặn theo từ khóa|Block by keyword|keyword'): break
        back(); sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(2)
    shot(f'home_{tag}')
    n=dump(); print('LANGCHECK',tag,[e['t'] for e in n if e['t']][:5],flush=True)
    # cert
    if goto(r'^(Chứng chỉ|Certificate|HTTPS certificate)'): shot(f'cert_cromite_hint_{tag}'); sh('input swipe 705 1000 705 300 500'); time.sleep(1); shot(f'cert_cromite_hint_{tag}_scrolled'); back()
    # language
    if goto(r'^(Ngôn ngữ|Language)$'): shot(f'language_{tag}'); back()
    # topics
    if goto(r'^(Chủ đề|Topics)$'):
        shot(f'topics_{tag}')
        n=dump(); p=has(n,r'Programming|Lập trình')
        if p:
            tap(p[0]); shot(f'topic_syntax_hint_{tag}_closed')
            fr=scroll_find(r'^(Cú pháp từ khóa|Keyword syntax)$')
            if fr: tap(fr); shot(f'topic_syntax_hint_{tag}_open'); sh('input swipe 705 1000 705 300 500'); time.sleep(1); shot(f'topic_syntax_hint_{tag}_open2'); tap(fr) if False else None
            back()
        back()
    # keywords page
    if goto(r'^(Chặn theo từ khóa|Block by keyword)'): shot(f'keywords_{tag}'); back()
try:
    for font in ('2.0','1.0'):
        for lang in ('vi','en'):
            try: run(lang,font)
            except Exception as ex: print('ERR',lang,font,repr(ex)[:150],flush=True)
finally:
    sh('wm density reset'); sh('settings put system font_scale 1.0'); sh('cmd locale set-app-locales com.ytfocus.app --locales vi-VN')
    print('RESTORED',sh('wm density').replace('\n','|'),sh('settings get system font_scale'),flush=True)
