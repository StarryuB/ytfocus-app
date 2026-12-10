#!/usr/bin/env python3
"""Parses `adb logcat -d -v threadtime` of a debuggable YTFocus build after the CA-flow checklist (tools/rig-ca-flow.sh).
Reads only log lines the app writes: YTF-CA (isCaInstalled), YTFocus (tcp flow ...), YTF-PROXY (TLS handshake rejected).
Verdicts: PASS / FAIL / N/V (no evidence in the log). Exit 0 only when every check is PASS; 1 when any FAIL; 2 when none FAIL but some N/V.
Release builds log no host lines (Dbg.on false): then flows are N/V, never PASS."""
import re, sys, json

HOST_OK = re.compile(r'(^|\.)(youtube\.com|ytimg\.com|googlevideo\.com|youtube-nocookie\.com)$')
CA = re.compile(r'YTF-CA\s*:\s*isCaInstalled total=(\d+) user=(\d+) matched=(\d+|true|false) errors=(\d+)')
CA_FAIL = re.compile(r'YTF-CA\s*:\s*isCaInstalled failed: (\S+)')
FLOW = re.compile(r'YTFocus\s*:\s*tcp flow (\d+) first=(\d+)B sni=(\S+)')
REPLY = re.compile(r'YTFocus\s*:\s*tcp flow (\S+) proxy replied: (.*)$')
REFUSED = re.compile(r'proxy-connect-refused')
REJECT = re.compile(r'YTF-PROXY\s*:\s*TLS handshake rejected repeatedly for (\S+)')

def parse(lines, host_hint='youtube.com'):
    ca = None; ca_failed = None
    flows = []; replies = []; rejects = []; refused = 0
    for ln in lines:
        m = CA.search(ln)
        if m: g = m.groups(); ca = (int(g[0]), int(g[1]), {'true': 1, 'false': 0}.get(g[2], None) if not g[2].isdigit() else int(g[2]), int(g[3])); continue
        m = CA_FAIL.search(ln)
        if m: ca_failed = m.group(1); continue
        m = FLOW.search(ln)
        if m: flows.append((int(m.group(1)), int(m.group(2)), m.group(3))); continue
        m = REPLY.search(ln)
        if m: replies.append((m.group(1), m.group(2).strip())); continue
        m = REJECT.search(ln)
        if m: rejects.append(m.group(1)); continue
        if REFUSED.search(ln): refused += 1
    res = {}
    # 1. the CA is in the user store
    if ca is None and ca_failed is None: res['ca_installed'] = ('N/V', 'no isCaInstalled line (app not started, or not a log of this build)')
    elif ca is None: res['ca_installed'] = ('FAIL', 'isCaInstalled failed: ' + ca_failed)
    else:
        total, user, matched, errors = ca
        if matched >= 1 and errors == 0: res['ca_installed'] = ('PASS', f'matched={matched} user={user} total={total}')
        elif matched >= 1: res['ca_installed'] = ('PASS', f'matched={matched} but errors={errors} while scanning')
        else: res['ca_installed'] = ('FAIL', f'matched=0 user={user} total={total} errors={errors}')
    # 2. youtube flows reached the app
    yt = [f for f in flows if f[2] != 'null' and HOST_OK.search(f[2].lower().rstrip('.'))]
    if not flows: res['tcp_flow'] = ('N/V', 'no "tcp flow" lines: Chrome not opened, VPN not running, or a release build (no host logs)')
    elif not yt: res['tcp_flow'] = ('FAIL', f'{len(flows)} flows, none with a YouTube SNI: ' + ','.join(sorted({f[2] for f in flows})[:5]))
    else: res['tcp_flow'] = ('PASS', f'{len(yt)} flows to ' + ','.join(sorted({f[2] for f in yt})[:5]))
    # 3. the local proxy accepted them
    yr = [r for r in replies if HOST_OK.search(r[0].lower().rstrip('.'))]
    if not yr: res['proxy_reply'] = ('N/V', 'no "proxy replied" line for a YouTube host')
    else:
        bad = [r for r in yr if not r[1].startswith('HTTP/1.1 200')]
        res['proxy_reply'] = ('FAIL', f'{len(bad)}/{len(yr)} not 200, first: {bad[0][1]!r}') if bad else ('PASS', f'{len(yr)} replies HTTP/1.1 200')
    if refused: res['proxy_reply'] = ('FAIL', res['proxy_reply'][1] + f'; {refused} proxy-connect-refused')
    # 4. Chrome accepted the forged leaf (a rejected handshake is logged only after repeated failures)
    if rejects: res['cert_accepted_by_browser'] = ('FAIL', 'browser rejected our certificate repeatedly for: ' + ','.join(sorted(set(rejects))))
    elif yt: res['cert_accepted_by_browser'] = ('PASS', 'no repeated handshake rejection logged (weak: only repeated failures are logged; check the screenshot for the padlock/error page)')
    else: res['cert_accepted_by_browser'] = ('N/V', 'no YouTube flows')
    return res

def exit_code(res):
    v = [x[0] for x in res.values()]
    return 1 if 'FAIL' in v else (2 if 'N/V' in v else 0)

if __name__ == '__main__':
    src = open(sys.argv[1], errors='replace').read().splitlines() if len(sys.argv) > 1 and sys.argv[1] != '-' else sys.stdin.read().splitlines()
    res = parse(src)
    for k, (v, why) in res.items(): print(f'{v:5} {k}: {why}')
    if '--json' in sys.argv: print(json.dumps(res))
    sys.exit(exit_code(res))
