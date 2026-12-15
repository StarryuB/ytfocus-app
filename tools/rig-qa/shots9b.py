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

def setlang(want):
    # want 'en' or 'vi' via in-app Language screen
    sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(2.5)
    for _ in range(3):
        if goto(r'^(Ngôn ngữ|Language)$'): break
        back(); sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(2)
    n=dump(); print('LANGPAGE',[(e['t'][:25],e['b']) for e in n if e['t']],flush=True)
    r=has(n,r'^(English|Tiếng Anh)$' if want=='en' else r'^(Tiếng Việt|Vietnamese)$')
    if r: tap(r[0]); time.sleep(2)
    else: print('NOLANGOPT',want,flush=True)
    back(); time.sleep(1)
def run(lang,font):
    tag=f'{lang}_font{font.replace(".","")}'
    sh(f'settings put system font_scale {font}'); sh('wm density 360'); sh('settings put system accelerometer_rotation 0; settings put system user_rotation 0')
    time.sleep(2)
    setlang(lang)
    sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(3)
    for _ in range(4):
        if has(dump(),r'Chặn theo từ khóa|Block by keyword|[Kk]eyword'): break
        back(); sh('am start -n com.ytfocus.app/.MainActivity'); time.sleep(2)
    n=dump(); print('LANGCHECK',tag,[e['t'] for e in n if e['t']][:6],flush=True)
    sh('input swipe 705 300 705 1000 400'); time.sleep(1)
    shot(f'home_{tag}')
    if goto(r'^(Chứng chỉ|Certificate|HTTPS certificate)'): shot(f'cert_{tag}'); sh('input swipe 705 1000 705 300 500'); time.sleep(1); shot(f'cert_cromite_hint_{tag}'); back()
    if goto(r'^(Ngôn ngữ|Language)$'): shot(f'language_{tag}'); back()
    if goto(r'^(Chủ đề|Topics)$'):
        shot(f'topics_{tag}')
        n=dump(); p=has(n,r'Programming|Lập trình')
        if p:
            tap(p[0]); shot(f'topic_editor_{tag}')
            fr=scroll_find(r'^(Cú pháp từ khóa|Keyword syntax)$')
            if fr: tap(fr); shot(f'topic_syntax_hint_{tag}_open'); sh('input swipe 705 1000 705 300 500'); time.sleep(1); shot(f'topic_syntax_hint_{tag}_open2')
            back()
        back()
    if goto(r'^(Chặn theo từ khóa|Block by keyword)'): shot(f'keywords_{tag}'); back()
try:
    for font in ('2.0','1.0'):
        for lang in ('en','vi'):
            try: run(lang,font)
            except Exception as ex: print('ERR',lang,font,repr(ex)[:150],flush=True)
finally:
    try: setlang('vi')
    except Exception as ex: print('ERR restore',repr(ex)[:100],flush=True)
    sh('wm density reset'); sh('settings put system font_scale 1.0')
    print('RESTORED',sh('wm density').replace('\n','|'),sh('settings get system font_scale'),flush=True)
