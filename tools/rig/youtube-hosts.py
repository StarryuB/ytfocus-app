#!/usr/bin/env python3
"""Host table of one rig scenario from the debug-build logcat of YTFocus (TcpBridge.kt lines "tcp flow ...").

  youtube-hosts.py run   --serial SERIAL --steps home:20,search:20,watch:60,shorts:30 [--hook ./step.sh] [--out DIR]
  youtube-hosts.py parse LOGFILE|-   [--md OUT.md]

run:   adb logcat -c; for each step: `adb shell log -t YTFocusRig -p i "STEP <name>"`, call `<hook> <name>` (the rig performs the step: open Home,
       search, play a video 60 s, Shorts) and wait <sec>; then dumps `adb logcat -d -s YTFocus:I YTFocusRig:I` to OUT/logcat.txt, parses it, writes OUT/hosts.md.
parse: no adb needed. Reads any logcat text (threadtime, brief, or just the message).

Lines used (TcpBridge.kt, only written by a DEBUGGABLE build, Dbg.on):
  "tcp flow <sPort> first=<n>B sni=<sni|null> hex=..."   one per TCP flow with a ClientHello  -> a flow for <sni>
  "tcp flow <sni> proxy replied: HTTP/1.1 200 ..."        the flow went to the local MITM proxy (route PROXY)
  "ECH hello to ... outer sni=<sni> ..."                  counted separately
A flow of a host without a "proxy replied 200" line went DIRECT (tunnel). Expected route comes from isTarget (FilterConfig.isTarget: youtube.com or *.youtube.com).
"""
import re, subprocess, sys, time, os, argparse, collections

HOST_OK = re.compile(r'[a-z0-9_-]+(\.[a-z0-9_-]+)*$')

def is_target(host):
    h = host.lower().rstrip('.')
    if len(h) > 253 or not HOST_OK.match(h):
        return False
    return h == 'youtube.com' or h.endswith('.youtube.com')

MSG = re.compile(r'YTFocus(?:Rig)?\s*(?:\(\s*\d+\))?\s*:\s*(.*)$')
FLOW = re.compile(r'^tcp flow (\d+) first=(\d+)B sni=(\S+)')
REPLY = re.compile(r'^tcp flow (\S+) proxy replied: (.*)$')
ECH = re.compile(r'^ECH hello to .* outer sni=(\S+)')
STEP = re.compile(r'^STEP (\S+)')

def parse(lines):
    """-> dict with steps (ordered), per-host stats."""
    step = '(before first step)'; steps = [step]
    flows = collections.defaultdict(lambda: collections.Counter())      # host -> Counter(step -> flows)
    ok = collections.Counter(); bad = collections.defaultdict(list); ech = collections.Counter(); nosni = collections.Counter()
    for raw in lines:
        m = MSG.search(raw)
        msg = m.group(1).strip() if m else raw.strip()
        if 'YTFocusRig' in raw:
            s = STEP.match(msg)
            if s:
                step = s.group(1); steps.append(step)
            continue
        f = FLOW.match(msg)
        if f:
            sni = f.group(3)
            if sni == 'null': nosni[step] += 1
            else: flows[sni.lower()][step] += 1
            continue
        r = REPLY.match(msg)
        if r:
            host, reply = r.group(1).lower(), r.group(2)
            if reply.startswith('HTTP/1.1 200'): ok[host] += 1
            else: bad[host].append(reply[:40])
            continue
        e = ECH.match(msg)
        if e: ech[e.group(1).lower()] += 1
    hosts = []
    for h, c in flows.items():
        n = sum(c.values()); p = ok[h]; fail = len(bad.get(h, []))
        hosts.append({'host': h, 'flows': n, 'proxied': p, 'proxy_failed': fail, 'direct': max(0, n - p - fail), 'steps': dict(c), 'target': is_target(h)})
    hosts.sort(key=lambda x: (-x['flows'], x['host']))
    return {'steps': steps, 'hosts': hosts, 'nosni': dict(nosni), 'ech': dict(ech)}

def verdict(h):
    if h['target'] and h['proxied'] == h['flows']: return 'ok (target, proxied)'
    if h['target'] and h['proxy_failed']: return 'MISMATCH target but proxy replied non-200 x%d' % h['proxy_failed']
    if h['target']: return 'MISMATCH target but %d flow(s) went direct' % h['direct']
    if h['proxied']: return 'MISMATCH not a target but proxied x%d' % h['proxied']
    return 'ok (not a target, direct)'

def table(res):
    L = ['| host | flows | proxied | direct | proxy failed | isTarget | verdict | per step |', '|---|---|---|---|---|---|---|---|']
    for h in res['hosts']:
        L.append('| %s | %d | %d | %d | %d | %s | %s | %s |' % (h['host'], h['flows'], h['proxied'], h['direct'], h['proxy_failed'], 'yes' if h['target'] else 'no', verdict(h),
                 ', '.join('%s:%d' % kv for kv in h['steps'].items())))
    tot = sum(h['flows'] for h in res['hosts'])
    L.append(''); L.append('flows with a host: %d, hosts: %d, flows without SNI: %s, ECH outer SNIs: %s' % (tot, len(res['hosts']), res['nosni'] or 0, res['ech'] or 0))
    mm = [h['host'] for h in res['hosts'] if verdict(h).startswith('MISMATCH')]
    L.append('mismatches: %s' % (', '.join(mm) if mm else 'none'))
    return '\n'.join(L) + '\n'

def run(a):
    adb = ['adb'] + (['-s', a.serial] if a.serial else [])
    subprocess.check_call(adb + ['logcat', '-c'])
    for part in a.steps.split(','):
        name, _, sec = part.partition(':')
        subprocess.check_call(adb + ['shell', 'log', '-t', 'YTFocusRig', '-p', 'i', 'STEP ' + name])
        if a.hook: subprocess.call([a.hook, name])
        time.sleep(float(sec or 20))
    out = subprocess.check_output(adb + ['logcat', '-d', '-s', 'YTFocus:I', 'YTFocusRig:I']).decode('utf8', 'replace')
    os.makedirs(a.out, exist_ok=True)
    open(os.path.join(a.out, 'logcat.txt'), 'w').write(out)
    res = parse(out.splitlines()); md = table(res)
    open(os.path.join(a.out, 'hosts.md'), 'w').write(md); print(md)

def main(argv=None):
    p = argparse.ArgumentParser(); sub = p.add_subparsers(dest='cmd', required=True)
    r = sub.add_parser('run'); r.add_argument('--serial'); r.add_argument('--steps', default='home:20,search:20,watch:60,shorts:30'); r.add_argument('--hook'); r.add_argument('--out', default='rig-hosts-out')
    q = sub.add_parser('parse'); q.add_argument('log'); q.add_argument('--md')
    a = p.parse_args(argv)
    if a.cmd == 'run': return run(a)
    text = sys.stdin.read() if a.log == '-' else open(a.log, encoding='utf8', errors='replace').read()
    md = table(parse(text.splitlines()))
    if a.md: open(a.md, 'w').write(md)
    print(md)

if __name__ == '__main__':
    main()
