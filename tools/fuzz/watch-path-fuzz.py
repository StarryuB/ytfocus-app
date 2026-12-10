#!/usr/bin/env python3
"""tools/fuzz/watch-path-fuzz.py: oracle for the host choice of the MITM (CONNECT authority -> parseAuthority -> FilterConfig.isTarget). Usage:
   python3 watch-path-fuzz.py gen <seed> <n> <cases.txt> <expect.txt> ; java WatchPathReplica cases.txt actual.txt ; python3 watch-path-fuzz.py cmp expect.txt actual.txt cases.txt
The oracle is written from the rules in the Kotlin comments, not from the code: a decrypted host is youtube.com or a name below it (ASCII letters, digits, '-', '_', labels not empty, one trailing dot allowed, case does not matter, at most 253 characters);
googlevideo.com, youtu.be, youtube-nocookie.com, ytimg.com and look-alikes are tunnelled untouched. Authority: host[:port], port absent or empty = 443, else 1..65535 in ASCII digits, else the whole authority is refused (empty host);
[v6] only hex digits, ':' and '.'; host characters outside letters, digits, '.', '-', '_' refuse the authority."""
import sys, random, re
def ws(c): return c.isspace() and c != '\x85'   # Kotlin trim(): Unicode white space and the C0 separators 1C-1F; NEL (85) is not
def trim(s):
    while s and ws(s[0]): s = s[1:]
    while s and ws(s[-1]): s = s[:-1]
    return s
def asc_digits(t): return all('0' <= c <= '9' for c in t)
def port(t):
    if t == '': return 443
    if len(t) <= 5 and asc_digits(t) and 1 <= int(t) <= 65535: return int(t)
    return None
HOSTCH = set('abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789.-_')
def parse(auth):
    a = trim(auth)
    if a.startswith('['):
        e = a.find(']')
        if e < 0: return ('', 443)
        h, rest = a[1:e], a[e+1:]
        p = 443 if rest == '' else (port(rest[1:]) if rest.startswith(':') else None)
        if p is None: return ('', 443)
        ok = h == '' or (len(h) <= 253 and all(c in '0123456789abcdefABCDEF:.' for c in h))
        return (h if ok else '', p)
    h, sep, rest = a.partition(':')
    p = port(rest) if sep else 443
    if p is None: return ('', 443)
    ok = h == '' or (len(h) <= 253 and all(c in HOSTCH for c in h))
    return (h if ok else '', p)
def target(host):
    h = host
    if h.endswith('.'): h = h[:-1]
    if len(h) > 253 or h == '': return False
    h = ''.join(c.lower() if c.isascii() else c for c in h)   # non-ASCII is never a certificate subject here; leave it so it fails the label test
    labels = h.split('.')
    if any(l == '' or not all(c in 'abcdefghijklmnopqrstuvwxyz0123456789_-' for c in l) for l in labels): return False
    return h == 'youtube.com' or h.endswith('.youtube.com')
BASES = ['youtube.com','www.youtube.com','m.youtube.com','music.youtube.com','studio.youtube.com','youtu.be','googlevideo.com','r1---sn-8pxuuxa-i5oz.googlevideo.com','youtube-nocookie.com','www.youtube-nocookie.com','i.ytimg.com','yt3.ggpht.com',
  'notyoutube.com','youtube.com.evil.com','evilyoutube.com','youtube.comx','xyoutube.com','youtube.co','youtube','com','.youtube.com','youtube..com','a.b.c.d.e.youtube.com','youtube.com.youtube.com','my_host.youtube.com','-.youtube.com','a'*63+'.youtube.com','a'*240+'.youtube.com',
  'YOUTUBE.COM','YouTube.Com','M.YouTube.com','WWW.YOUTUBE.COM','xn--yutube-4ya.com','xn--e1afmkfd.youtube.com','1.2.3.4','::1','youtube.com.localhost','localhost']
SUF = ['','.','..',':443',':0',':1',':80',':8443',':65535',':65536',':99999',':100000',':',':abc',':+443',':-1',':0443',':00443',':443:443','::','\uff1a443',':\uff14\uff14\uff13',' ',' :443','\t','\u00a0','\u3000','\u0000',':443\u0000','%2e','/','/watch?v=x','?x','@evil.com','#','\\',',',';','\u200b','\u2024','\uff0e','\u3002','\u212a','\u0130','\u017f','\u0131']
PRE = ['','[',']','@','user@','http://','https://','.',' ','\t','\u00a0','\u200b','\ufeff','\u0000','%','*.']
NOISE = list('.-_:[]%@/ \x00\\?#,;') + ['\u0131','\u0130','\u212a','\u017f','\uff59','\uff0e','\u3002','\u200b','\u202e','\u0430','\u03bf','\u00e9','e\u0301','\ud83d\ude00','\ud800','\udc00','\u2028','\x85','\x1f']
def mut(rnd, s):
    s = list(s)
    for _ in range(rnd.randint(1,3)):
        k = rnd.randint(0,3); i = rnd.randint(0,len(s)) if s else 0
        if k == 0: s.insert(i, rnd.choice(NOISE))
        elif k == 1 and s: s[min(i,len(s)-1)] = rnd.choice(NOISE)
        elif k == 2 and s: del s[min(i,len(s)-1)]
        elif k == 3 and s: j = min(i,len(s)-1); s[j] = s[j].upper() if rnd.random() < .5 else s[j].lower()
    return ''.join(s)
def gen(seed, n):
    rnd = random.Random(seed); out = []
    for b in BASES:
        for p in PRE:
            for s in SUF: out.append(p + b + s)
    while len(out) < n:
        b = rnd.choice(BASES); c = rnd.randint(0,2)
        base = rnd.choice(PRE) + b + rnd.choice(SUF)
        out.append(mut(rnd, base) if c else ''.join(ch.upper() if rnd.random() < .5 else ch for ch in base))
    return out[:max(n, len(BASES)*len(PRE)*len(SUF))]
def enc(s):
    u = s.encode('utf-16-le', 'surrogatepass'); return ','.join(str(u[i] | u[i+1] << 8) for i in range(0, len(u), 2))
def dec(l):
    if not l: return ''
    return b''.join(int(t).to_bytes(2, 'little') for t in l.split(',')).decode('utf-16-le', 'surrogatepass')
def expect(s):
    h, p = parse(s)
    return enc(h) + '|' + str(p) + '|' + ('1' if h and target(h) else '0') + '|' + ('1' if target(s) else '0')
if sys.argv[1] == 'gen':
    cs = gen(int(sys.argv[2]), int(sys.argv[3]))
    open(sys.argv[4], 'w').write('\n'.join(enc(c) for c in cs) + '\n'); open(sys.argv[5], 'w').write('\n'.join(expect(c) for c in cs) + '\n'); print('cases', len(cs))
else:
    e = open(sys.argv[2]).read().split('\n'); a = open(sys.argv[3]).read().split('\n'); c = open(sys.argv[4]).read().split('\n'); bad = 0; tg = 0
    for i in range(min(len(e), len(a))):
        if e[i] != a[i]:
            bad += 1
            if bad <= 12: print('DIFF', ascii(dec(c[i]))[:100], 'oracle', e[i][:60], 'code', a[i][:60])
        if e[i].split('|')[2:3] == ['1']: tg += 1
    print('compared', len(e) - 1, 'diffs', bad, 'targets', tg)
    sys.exit(1 if bad else 0)
