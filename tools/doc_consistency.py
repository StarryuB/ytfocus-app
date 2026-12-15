#!/usr/bin/env python3
"""Cross-checks numbers in docs/*.md against the constants in app/src/main. Run from the repo root: python3 tools/doc_consistency.py
Each rule: a constant read from the source, and a doc row or line that mentions its symbol and must show the same value.
Exit 1 on any mismatch. Read-only. Not a replacement for reading the docs: it only covers the rules below."""
import re, sys, glob, os
SRC = {p.split('/')[-1]: open(p, encoding='utf8').read() for p in glob.glob('app/src/main/java/**/*.kt', recursive=True)}
ALL = '\n'.join(SRC.values())
def const(name):
    m = re.search(r'\b' + re.escape(name) + r'\s*(?::\s*\w+)?\s*=\s*([0-9_ *L.]+)', ALL)
    if not m: sys.exit('constant not found in source: ' + name)
    e = re.sub(r'(?<=\d)L\b', '', m.group(1).strip()).replace('_', '')
    return int(eval(e, {'__builtins__': {}}, {}))
def fmt_ms(v): return f'{v // 60000} min' if v % 60000 == 0 else f'{v // 1000} s'
def mib(v): return f'{v // (1024 * 1024)} MiB'
def doc(p): return open(p, encoding='utf8').read().split('\n')
bad = []
def row(docfile, sym, want, what):
    rows = [l for l in doc(docfile) if sym in l]
    if not rows: bad.append(f'{docfile}: no line mentions {sym} (rule: {what})'); return
    wants = want if isinstance(want, list) else [want]
    if not any(w in l for l in rows for w in wants): bad.append(f'{docfile}: {sym} should show "{want}" ({what}); line: {rows[0][:110]}')
T = 'docs/TIMEOUTS.md'
for sym, name in [('CLIENT_HEAD_READ_MS', 'CLIENT_HEAD_READ_MS'), ('HEAD_TOTAL_MS', 'HEAD_TOTAL_MS'), ('MITM_HANDSHAKE_MS', 'MITM_HANDSHAKE_MS'), ('MITM_IDLE_MS', 'MITM_IDLE_MS'),
        ('ORIGIN_CONNECT_TIMEOUT_MS', 'ORIGIN_CONNECT_TIMEOUT_MS'), ('ORIGIN_READ_TIMEOUT_MS', 'ORIGIN_READ_TIMEOUT_MS'), ('PLAIN_READ_TIMEOUT_MS', 'PLAIN_READ_TIMEOUT_MS'),
        ('Tunnel.IDLE_MS', 'IDLE_MS'), ('UDP_IDLE_MS', 'UDP_IDLE_MS'), ('WatchdogInterval.RUNNING_MS', 'RUNNING_MS'), ('Watchdog.INTERVAL_MS', 'INTERVAL_MS'),
        ('BOOT_RESTART_MS', 'BOOT_RESTART_MS'), ('WatchdogBackoff.MAX_MS', 'MAX_MS')]:
    if name == 'IDLE_MS': v = int(re.search(r'const val IDLE_MS = ([0-9_]+)', SRC['Tunnel.kt']).group(1).replace('_', ''))
    elif name == 'INTERVAL_MS': v = int(re.search(r'const val INTERVAL_MS = ([0-9_]+)L', SRC['Watchdog.kt']).group(1).replace('_', ''))
    elif name == 'MAX_MS': v = const('MAX_MS') if False else int(eval(re.search(r'const val MAX_MS = ([0-9_ *L]+)', SRC['Watchdog.kt']).group(1).replace('L', '').replace('_', '')))
    else: v = const(name)
    row(T, sym, ['| ' + fmt_ms(v), f'| {v // 1000} s'], 'timeout value')
t = open('docs/THREADS.md', encoding='utf8').read()
for name in ['MAX_FLOWS', 'MAX_HANDLER_THREADS', 'MAX_TUNNELS', 'MAX_UDP_FLOWS', 'DNS_THREADS']:
    v = const(name) if name != 'MAX_HANDLER_THREADS' else const('MAX_TUNNELS') + const('MAX_MITM_SESSIONS') + 64
    if f'{name} ({v})' not in t: bad.append(f'docs/THREADS.md: {name} should read "{name} ({v})"')
M = 'docs/MEMORY.md'
for sym, v in [('BodyBudget.LIMIT', mib(const('LIMIT') if False else 40 * 1024 * 1024)), ('TailBudget.LIMIT', '16 MiB'), ('MAX_REWRITE ', mib(const('MAX_REWRITE'))), ('MAX_REWRITE_JSON', mib(const('MAX_REWRITE_JSON'))), ('MAX_CHUNKED', mib(const('MAX_CHUNKED')))]:
    row(M, sym, v, 'memory constant')
assert re.search(r'LIMIT = 40L \* 1024 \* 1024', SRC['Http1.kt']) and re.search(r'LIMIT = 16L \* 1024 \* 1024', SRC['Http1.kt'])
K = 'docs/KNOWN_LIMITS.md'
kl = open(K, encoding='utf8').read()
dn = re.sub(r'/\*.*?\*/', '', SRC['DohBlock.kt'][SRC['DohBlock.kt'].index('val NAMES'):SRC['DohBlock.kt'].index('private fun ip')], flags=re.S)
n_names = len(re.findall(r'"[^"]+"', dn)); n_ips = len(re.findall(r'\bip\(\d', SRC['DohBlock.kt'].split('private val IPS')[1].split('/**')[0]))
if f'{n_names} well-known DoH host names and {n_ips} well-known addresses' not in kl: bad.append(f'{K}: DoH counts should be {n_names} names and {n_ips} addresses')
if f"limited to {const('MAX_BYTES'):,} bytes" not in kl: bad.append(f'{K}: filters.json cap should be {const("MAX_BYTES"):,} bytes')
if f"grows past {mib(const('MAX_CHUNKED'))} is not held in memory" not in kl: bad.append(f'{K}: chunked cap {mib(const("MAX_CHUNKED"))} missing')
if f"HTML page over {mib(const('MAX_REWRITE'))}" not in kl or f"JSON answer over {mib(const('MAX_REWRITE_JSON'))}" not in kl: bad.append(f'{K}: rewrite caps')
if f"Undo lasts {const('WINDOW_MS') // 1000} seconds" not in kl: bad.append(f'{K}: undo window')
for p in sorted(glob.glob('docs/*.md')) + ['docs/GUIDE.md', 'docs/GUIDE.vi.md', 'TESTING.md']:
    for i, l in enumerate(doc(p), 1):
        if re.search(r'\blanes?\b|lane[/-]', l, re.I): bad.append(f'{p}:{i}: names a lane')
        if '\u2014' in l and p in ('docs/THREADS.md', 'docs/TIMEOUTS.md', 'docs/KNOWN_LIMITS.md', 'docs/RESTART_PATHS.md'): bad.append(f'{p}:{i}: em dash')
# internal names stay out of the user-facing docs and the release docs (EN and VI)
USER_DOCS = ['docs/GUIDE.md', 'docs/GUIDE.vi.md', 'RELEASING.md', 'docs/KNOWN_LIMITS.md', 'docs/KNOWN_LIMITS.vi.md', 'docs/RC_CHECKLIST.md', 'docs/RC_CHECKLIST.vi.md'] + sorted(glob.glob('docs/RELEASE_NOTES_*.md'))
RIG_FREE = ["docs/GUIDE.md", "docs/GUIDE.vi.md", "docs/KNOWN_LIMITS.md", "docs/KNOWN_LIMITS.vi.md", "docs/RELEASE_NOTES_1.0.md", "docs/RELEASE_NOTES_1.0.vi.md"]
for p in USER_DOCS:
    for i, l in enumerate(doc(p), 1):
        if re.search(r'\bcoordinator\b', l, re.I): bad.append(f'{p}:{i}: internal role name (coordinator); say who builds and signs the APK')
        if p in RIG_FREE and re.search(r'\brig\b', l, re.I): bad.append(f'{p}:{i}: internal name (rig); say emulator or test machine')
th = open('docs/THREADS.md', encoding='utf8').read()
if '= 988' not in th: bad.append('docs/THREADS.md: thread ceiling should end at 988')
mm = open('docs/MEMORY.md', encoding='utf8').read()
if '**988**' not in mm: bad.append('docs/MEMORY.md: thread ceiling should be 988')
ft = open('app/src/test/java/com/ytfocus/app/proxy/ThreadFdCeilingTest.kt', encoding='utf8').read()
if 'assertEquals(988, threadCeiling())' not in ft: bad.append('ThreadFdCeilingTest does not pin 988')
if 'assertEquals(1008, fdCeiling())' not in ft or '**1008**' not in mm: bad.append('FD ceiling should be 1008 in ThreadFdCeilingTest and docs/MEMORY.md')
for p, ph in (('TESTING.md', 'the tick while "Block connections without VPN" is on'), ('docs/RC_CHECKLIST.md', 'the tick while "Block connections without VPN" is on'), ('docs/RELEASE_NOTES_1.0.md', 'the tick while "Block connections without VPN" is on')):
    if ph not in open(p, encoding='utf8').read(): bad.append(f'{p}: A6 must say the 60 s timer is the lockdown tick')

# ---- numbers that appear in many docs: QUIC entry life, tail budget, rewrite caps, watchdog tick ----
def const_in(fname, name):
    m = re.search(r'\b' + re.escape(name) + r'\s*(?::\s*\w+)?\s*=\s*([0-9_ *L.]+)', SRC[fname])
    if not m: sys.exit(f'constant {name} not found in {fname}')
    return int(eval(re.sub(r'(?<=\d)L\b', '', m.group(1).strip()).replace('_', ''), {'__builtins__': {}}, {}))
QUIC_H = const_in('YtIpSet.kt', 'ttlFloorMs') // 3_600_000
if const_in('YtIpSet.kt', 'ttlCapMs') // 3_600_000 != QUIC_H: bad.append('YtIpSet: ttlFloorMs and ttlCapMs differ; the docs say one number, update the rule')
TAIL = const_in('Http1.kt', 'LIMIT') if False else None
tb = re.search(r'object TailBudget[^{]*\{[^}]*?LIMIT\s*=\s*([0-9 *L]+)', SRC['Http1.kt'])
TAIL_MIB = int(eval(tb.group(1).replace('L', ''), {'__builtins__': {}}, {})) // (1024 * 1024) if tb else sys.exit('TailBudget.LIMIT not found')
HTML_MIB = const_in('Http1.kt', 'MAX_REWRITE') // (1024 * 1024)
JSON_MIB = const_in('Http1.kt', 'MAX_REWRITE_JSON') // (1024 * 1024)
RUN_MIN = const_in('Watchdog.kt', 'RUNNING_MS') // 60000
DOWN_S = const_in('Watchdog.kt', 'INTERVAL_MS') // 1000
HISTORY = re.compile(r'was \d|when this was measured|(?-i:Measured on)|was measured|from the older|từng ghi|before mem|after mem|History|Lịch sử|Lone .* before|\(was |it was ', re.I)
docs_all = sorted(glob.glob('docs/*.md')) + ['docs/GUIDE.md', 'docs/GUIDE.vi.md', 'TESTING.md']
for p in docs_all:
    for i2, l in enumerate(doc(p), 1):
        w = f'{p}:{i2}:'
        if HISTORY.search(l): continue
        if re.search(r'QUIC|YtIpSet', l) and not re.search(r'filter list|danh sách lọc|OFFLINE|FilterUpdater', l, re.I):
            for n, u in re.findall(r'\b(\d+) ?(hours?|h|giờ)\b', l):
                if int(n) != QUIC_H: bad.append(f'{w} QUIC entry life says {n} {u}, YtIpSet says {QUIC_H} h')
        for n in re.findall(r'(?:tail budget|TailBudget(?:\.LIMIT)?)\s+(\d+) MiB', l) + re.findall(r'(\d+) MiB tail budget', l):
            if int(n) != TAIL_MIB: bad.append(f'{w} tail budget says {n} MiB, TailBudget.LIMIT is {TAIL_MIB} MiB')
        for n in re.findall(r'MAX_REWRITE (\d+) MiB', l) + re.findall(r'HTML page over (\d+) MiB', l) + re.findall(r'(?<![\d.,])(\d+) MiB (?:for|với) HTML', l):
            if int(n) != HTML_MIB: bad.append(f'{w} HTML cap says {n} MiB, MAX_REWRITE is {HTML_MIB} MiB')
        for n in re.findall(r'MAX_REWRITE_JSON (\d+) MiB', l) + re.findall(r'JSON answer over (\d+) MiB', l) + re.findall(r'(?<![\d.,])(\d+) MiB (?:for|với) JSON', l):
            if int(n) != JSON_MIB: bad.append(f'{w} JSON cap says {n} MiB, MAX_REWRITE_JSON is {JSON_MIB} MiB')
        if p not in ('docs/vi-proposals.md', 'docs/vi-wording-proposals.md', 'docs/vi-doc-claims-audit.md') and not re.search(r'Doze', l) and re.search(r'alarm|watchdog|restart timer', l, re.I):
            for n, u in re.findall(r'(?:every|mỗi) (\d+) ?(min|minutes?|phút|s|seconds?|giây)\b', l):
                secs = int(n) * (60 if u in ('min', 'minute', 'minutes', 'phút') else 1)
                ok_run = secs == RUN_MIN * 60
                ok_down = secs == DOWN_S
                if not (ok_run or ok_down): bad.append(f'{w} watchdog tick "every {n} {u}": code has {RUN_MIN} min running, {DOWN_S} s down or lockdown')
                elif ok_down and not re.search(r'5 min|5 phút|down|lockdown|Block connections|Chặn kết nối|tắt|retry|thử lại|fails|failed', l, re.I):
                    bad.append(f'{w} "every {DOWN_S} s" without saying it applies only when down or with lockdown (running tick is {RUN_MIN} min)')

# ---- `File.kt:N (symbol)` references in docs must still point at the symbol (within 2 lines) ----
FILES = {}
for pth in glob.glob('app/src/main/**/*', recursive=True):
    b = pth.split('/')[-1]
    if b.endswith(('.kt', '.xml')) and ('values-' not in pth) and b not in FILES: FILES[b] = pth
for p in docs_all:
    for i3, l in enumerate(doc(p), 1):
        for f, n, sym in re.findall(r'`([A-Za-z]+\.(?:kt|xml)):(\d+) \(([^)]+)\)`', l):
            if f not in FILES: bad.append(f'{p}:{i3}: {f} not found'); continue
            src = open(FILES[f], encoding='utf8').read().split('\n'); n = int(n)
            if not any(sym in x for x in src[max(0, n - 3):n + 2]): bad.append(f'{p}:{i3}: {f}:{n} does not show "{sym}"')

# docs/FILTER_PUBLISHING.md: the numbers and rules it states are read from FilterList.kt and the repo
FP = 'docs/FILTER_PUBLISHING.md'
if not os.path.exists(FP): bad.append(FP + ': missing')
else:
    fp = open(FP, encoding='utf8').read()
    FL = SRC['FilterList.kt']
    css_cap = int(re.search(r'css\.length > ([0-9_]+)', FL).group(1).replace('_', ''))
    sig_cap = int(re.search(r'sb\.length > ([0-9]+)', FL).group(1))
    sigfile_cap = int(re.search(r'it\.size <= ([0-9]+)', FL).group(1))
    for want, why in [(f"{const('MAX_BYTES'):,} bytes", 'MAX_BYTES'), (f"{const('MAX_VERSION'):,}", 'MAX_VERSION'), (f"{css_cap:,} characters", 'css length cap'),
                      (f"at most {const('MAX_REVOKE')} versions", 'MAX_REVOKE'), (f"{sig_cap} characters", 'signature text cap'), (f"{sigfile_cap} bytes", 'signature file cap'),
                      ('PUBLIC_KEY_B64', 'key constant'), ('SHA256withECDSA', 'signature algorithm') if 'SHA256withECDSA' in FL else ('ECDSA', 'signature algorithm')]:
        if want not in fp: bad.append(f'{FP}: should state {want} ({why})')
    if 'cand.version <= bundled.version' not in FL: bad.append('FilterList.effective no longer reads cand.version <= bundled.version: update ' + FP)
    if 'on a tie the bundled list stays' not in fp.lower(): bad.append(FP + ': must say that on a tie the bundled list stays (FilterList.effective)')
    for must in ['tools/css-sync-test.js', 'tools/filters/precheck.py', 'sign.sh', 'verify.sh', 'RELEASING.md']:
        if must not in fp: bad.append(f'{FP}: must mention {must}')
        elif not os.path.exists(must) and must not in ('sign.sh', 'verify.sh'): bad.append(f'{FP}: {must} does not exist')
    if not re.search(r'filters\.json.*byte', fp, re.S) or 'injection.css' not in fp: bad.append(FP + ': must state that css is byte-equal to injection.css')
# docs/CAPTURES_WANTED.md: capture table pinned to toggles, tools and docs that exist
CW = 'docs/CAPTURES_WANTED.md'
if not os.path.exists(CW): bad.append(CW + ': missing')
else:
    cw = open(CW, encoding='utf8').read()
    for t in ['hideEndcards', 'hideDescription', 'filterComments', 'hideChat', 'hideExplore', 'hideMerch', 'hideFundraiser', 'hideNotifications', 'hideMoreFromYouTube', 'hideMixes']:
        if t not in cw: bad.append(CW + ': toggle missing: ' + t)
        elif not any(t in v for v in SRC.values()): bad.append(CW + ': toggle not in source: ' + t)
    for f in ['tools/rig-cdp.js', 'docs/RIG_RUNBOOK.md', 'tools/toggle-evidence.js', 'tools/capture-signedin.mjs', 'tests/dom-regression/fixtures/fixture-meta.json']:
        if f not in cw: bad.append(CW + ': must mention ' + f)
        if not os.path.exists(f): bad.append(CW + ': file does not exist: ' + f)
    if 'Not done, needs an account' not in cw: bad.append(CW + ': needs the "Not done, needs an account" section')
    if re.search(r'\blanes?\b', cw, re.I): bad.append(CW + ': must not name lanes')
    for nm in re.findall(r"`([\w-]+\.html\.gz)`", cw):
        if os.path.exists('tests/dom-regression/fixtures/' + nm): bad.append(CW + ': name already taken: ' + nm)

# the rig DevTools port: rig-cdp.js default must equal the rig scripts' default and the runbook
RC = open('tools/rig-cdp.js', encoding='utf8').read()
CC = open('tools/rig/cdp-common.sh', encoding='utf8').read()
cc_port = re.search(r'CDP_PORT=\$\{CDP_PORT:-([0-9]+)\}', CC).group(1)
if 'process.env.CDP_PORT' not in RC: bad.append('tools/rig-cdp.js: must read CDP_PORT from the environment')
m_rc = re.search(r'process\.env\.CDP_PORT\s*\|\|\s*\W?([0-9]+)', RC)
if not m_rc or m_rc.group(1) != cc_port: bad.append('tools/rig-cdp.js: default port must be ' + cc_port + ' (tools/rig/cdp-common.sh)')
if 'adb forward tcp:' + cc_port not in open('docs/RIG_RUNBOOK.md', encoding='utf8').read(): bad.append('docs/RIG_RUNBOOK.md: must forward tcp:' + cc_port)
if os.path.exists('docs/CAPTURES_WANTED.md'):
    _cw = open('docs/CAPTURES_WANTED.md', encoding='utf8').read()
    if 'CDP_PORT' not in _cw or cc_port not in _cw or '9333' in _cw: bad.append('docs/CAPTURES_WANTED.md: must name CDP_PORT and port ' + cc_port + ', not 9333')

print('\n'.join(bad) if bad else 'doc_consistency: all rules hold')
sys.exit(1 if bad else 0)
