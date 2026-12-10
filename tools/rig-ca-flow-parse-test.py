#!/usr/bin/env python3
import importlib.util, os, sys
sp = importlib.util.spec_from_file_location('p', os.path.join(os.path.dirname(os.path.abspath(__file__)), 'rig-ca-flow-parse.py'))
p = importlib.util.module_from_spec(sp); sp.loader.exec_module(p)
T = '12-08 00:41:%02d.123  1234  1250 %s %-8s: %s'
def L(s, lvl, tag, m): return T % (s, lvl, tag, m)
GOOD = [
 L(1,'I','YTF-CA','isCaInstalled total=140 user=1 matched=1 errors=0'),
 L(5,'I','YTFocus','tcp flow 51234 first=517B sni=m.youtube.com hex=160301020001'),
 L(5,'I','YTFocus','tcp flow m.youtube.com proxy replied: HTTP/1.1 200 Connection Established'),
 L(6,'I','YTFocus','tcp flow 51240 first=517B sni=i.ytimg.com hex=160301020001'),
 L(6,'D','YTFocus','tcp flow 51240 upstream EOF, FIN to client'),
]
def run(name, lines, want, code):
    r = p.parse(lines); got = {k: v[0] for k, v in r.items()}
    assert got == want, (name, got)
    assert p.exit_code(r) == code, (name, p.exit_code(r))
    print('ok', name)
run('good', GOOD, {'ca_installed':'PASS','tcp_flow':'PASS','proxy_reply':'PASS','cert_accepted_by_browser':'PASS'}, 0)
run('ca-missing', [L(1,'I','YTF-CA','isCaInstalled total=140 user=0 matched=0 errors=0')] + GOOD[1:], {'ca_installed':'FAIL','tcp_flow':'PASS','proxy_reply':'PASS','cert_accepted_by_browser':'PASS'}, 1)
run('ca-scan-threw', [L(1,'W','YTF-CA','isCaInstalled failed: KeyStoreException')] + GOOD[1:], {'ca_installed':'FAIL','tcp_flow':'PASS','proxy_reply':'PASS','cert_accepted_by_browser':'PASS'}, 1)
run('browser-rejects', GOOD + [L(9,'W','YTF-PROXY','TLS handshake rejected repeatedly for m.youtube.com; passing it through for 5 min')], {'ca_installed':'PASS','tcp_flow':'PASS','proxy_reply':'PASS','cert_accepted_by_browser':'FAIL'}, 1)
run('proxy-refused', GOOD[:2] + [L(5,'I','YTFocus','tcp flow m.youtube.com proxy replied: null')], {'ca_installed':'PASS','tcp_flow':'PASS','proxy_reply':'FAIL','cert_accepted_by_browser':'PASS'}, 1)
run('release-build-no-host-lines', [GOOD[0]], {'ca_installed':'PASS','tcp_flow':'N/V','proxy_reply':'N/V','cert_accepted_by_browser':'N/V'}, 2)
run('other-sni-only', [GOOD[0], L(5,'I','YTFocus','tcp flow 4000 first=300B sni=example.org hex=16')], {'ca_installed':'PASS','tcp_flow':'FAIL','proxy_reply':'N/V','cert_accepted_by_browser':'N/V'}, 1)
run('suffix-trick', [GOOD[0], L(5,'I','YTFocus','tcp flow 4000 first=300B sni=notyoutube.com hex=16')], {'ca_installed':'PASS','tcp_flow':'FAIL','proxy_reply':'N/V','cert_accepted_by_browser':'N/V'}, 1)
run('empty', [], {'ca_installed':'N/V','tcp_flow':'N/V','proxy_reply':'N/V','cert_accepted_by_browser':'N/V'}, 2)
# the app logs matched as a Boolean (Certs.kt: matched=${scan.matched}); measured on a z15 run, the digits-only pattern gave N/V
REAL = L(1,'I','YTF-CA','isCaInstalled total=141 user=6 matched=true errors=0')
run('real-log-matched-true', [REAL] + GOOD[1:], {'ca_installed':'PASS','tcp_flow':'PASS','proxy_reply':'PASS','cert_accepted_by_browser':'PASS'}, 0)
run('real-log-matched-false', [L(1,'I','YTF-CA','isCaInstalled total=141 user=0 matched=false errors=0')] + GOOD[1:], {'ca_installed':'FAIL','tcp_flow':'PASS','proxy_reply':'PASS','cert_accepted_by_browser':'PASS'}, 1)
print('all ok')
