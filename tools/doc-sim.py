#!/usr/bin/env python3
"""Static stand-in for the Gradle doc tests that read the English docs: DocParityTest's English side,
DocEnUiQuotesTest, DocHistoryMarkTest, DocTogglesTest, DocTermsTest, DocConstantsTest, DocClaimsTest,
DocHomeOrderTest.
Run from the repo root (the folder with README.md, docs/ and app/): python3 tools/doc-sim.py [root]
Exit 1 if any check is red. It re-implements the Kotlin checks by hand; it is NOT the real tests and
NOT a compiler. If a test changes, change this script too (the check names match the Kotlin test
method names). The Vietnamese docs this script used to simulate are gone from the repo; their tests
went with them."""
import os, re, sys

root = sys.argv[1] if len(sys.argv) > 1 else '.'


def path(p):
    for c in (p, os.path.join('app', p)):
        f = os.path.join(root, c)
        if os.path.isfile(f):
            return f
    raise FileNotFoundError(p)


def read(p):
    return open(path(p), encoding='utf-8', newline='').read()


def lines(p):
    return read(p).split('\n')


res_ok = fails = 0


def check(name, cond, msg=''):
    global res_ok, fails
    if cond:
        res_ok += 1
    else:
        fails += 1
        print('RED  %s %s' % (name, msg))


def res(xmlpath, k, en=True):
    x = read(xmlpath)
    m = re.search(r'name="%s"[^>]*>(.*?)</string>' % re.escape(k), x, re.S)
    if not m:
        return None
    s = m.group(1).replace("\\'", "'")
    return s.replace('\\"', '"') if en else s


def src(p):
    return read('src/main/java/com/ytfocus/app/' + p)


def find(rx, s, flags=0):
    return re.search(rx, s, flags)


# ---- DocParityTest (English side): the guide is the document the README points at
check('Parity.guideExists', os.path.isfile(os.path.join(root, 'docs/GUIDE.md')))
check('Parity.readmePointsAtTheGuide', 'docs/GUIDE.md' in read('README.md'))

# ---- DocEnUiQuotesTest
EX = 'src/main/res/values/strings.xml'
rd = read('docs/GUIDE.md')
for k in ["t_hideMoreFromYouTube", "t_hideChannelBar", "t_hideInaptShelves", "t_redirectHomeToSubs"]:
    v = res(EX, k)
    check('EnUiQuotes.toggleNames', v is not None and v in rd, 'README lacks %s = %s' % (k, v))
for k in ["blocks_group_feed", "blocks_group_watch", "blocks_group_comments", "blocks_group_promos", "blocks_group_app"]:
    v = res(EX, k)
    check('EnUiQuotes.toggleNames', v is not None and (v + ':') in rd, 'README lacks %s = %s:' % (k, v))
check('EnUiQuotes.topicDeleted', res(EX, 'topic_deleted') == 'Deleted %1$s')
kt = res(EX, 'kw_truncated')
if kt is None:
    check('EnUiQuotes.kwTruncated', False, 'kw_truncated missing')
else:
    kt = kt.replace('%1$d', '2000').replace('%2$d', '200')
    check('EnUiQuotes.kwTruncated', kt in read('docs/device-checks.md') and kt in read('docs/RC_CHECKLIST.md'), kt[:60])
for p in ["docs/GUIDE.md", "docs/RELEASE_NOTES_1.0.md", "docs/RC_CHECKLIST.md", "docs/device-checks.md",
          "docs/HEX-DESIGN.md", "docs/KNOWN_LIMITS.md", "docs/toggle-status.md"]:
    for s in ["Tap again to delete", "Wait 6 seconds", "YTFocus-CA.pem", "Deleted: ",
              "Open Subscriptions instead of Home", "Hide channel and Subscribe button",
              '"More from YouTube" on the desktop site', "too many lines"]:
        check('EnUiQuotes.stale', s not in read(p), '%s still says "%s"' % (p, s))
check('EnUiQuotes.certName', 'YTFocus-CA-' in read('src/main/java/com/ytfocus/app/proxy/CaInstall.kt') and 'YTFocus-CA-<hash>.pem' in rd)

# ---- DocHistoryMarkTest
for p in ("docs/MEMORY.md", "docs/TESTED-LOG.md", "docs/SELECTOR-AUDIT.md"):
    check('HistoryMark', any(l.startswith('> ') and ('History' in l or 'history' in l) for l in lines(p)[:4]),
          '%s lacks the history mark in its first 4 lines' % p)
check('HistoryMark.bugsFixed', 'History, may be out of date' in read('docs/BUGS_FIXED.md'))

# ---- DocTogglesTest
cfg = src('inject/FilterConfig.kt')
fm = find(r'TOGGLE_FIELDS = listOf\((.*?)\)', cfg, re.S)
fields = re.findall(r'"(\w+)"', fm.group(1)) if fm else []
check('Toggles.fieldsFound', bool(fields))
defon = sum(1 for f in fields if re.search(r'val %s: Boolean = true' % f, cfg))
for d in ('values', 'values-vi'):
    keys = set(re.findall(r'name="(t_\w+)"', read('src/main/res/%s/strings.xml' % d))) - {'t_redirectNote', 't_ignored_reason'}
    check('Toggles.toggleStringsAreTheFieldsPlusTwoNotes', {'t_' + f for f in fields} == keys,
          '%s: diff %s' % (d, sorted({'t_' + f for f in fields} ^ keys)))
check('Toggles.noDuplicates', len(fields) == len(set(fields)))
n = len(fields)
# docs/RELEASE_NOTES_1.0.md describes the build that shipped, not this tree: the published v1.0 asset has 29 toggles
# (whitelistOn, the 30th field in Config today, is not in its classes.dex - checked 2026-12-17), so that file is checked
# against the shipped count while every doc about the current code stays on the code's count. Same split, same reason,
# as tools/docs-numbers-test.js.
RELEASE_1_0_TOGGLES = 29
# Same split for the bundled filter list. The published v1.0 asset shipped filters.json version 17, and that is a
# fact about the asset, not about this tree: the number below is a pin, so bumping filters.json in the tree can
# never demand an edit to the 1.0 record. docs/GUIDE.md, which describes this tree, is held to the tree instead.
RELEASE_1_0_FILTER_VERSION = 17
DOC_TOGGLE_COUNT = [("docs/GUIDE.md", n), ("docs/RELEASE_NOTES_1.0.md", RELEASE_1_0_TOGGLES)]
for p, want in DOC_TOGGLE_COUNT:
    for m in re.finditer(r'(\d+) (toggles|switches)', read(p)):
        check('Toggles.docsSayTheRealCount', int(m.group(1)) == want,
              '%s: %s (real %d%s)' % (p, m.group(0), want, ', the published v1.0 asset' if want != n else ''))
check('Toggles.onByDefault', ('%d toggles, %d on by default' % (n, defon)) in read('docs/GUIDE.md'), 'real %d/%d' % (n, defon))
h = [l for l in lines('docs/GUIDE.md') if l.startswith('## ')]
check('Toggles.eachReadmeHeadingOnce', len(set(h)) == len(h), 'docs/GUIDE.md repeats a heading')
m = find(r'name="cert_cromite_hint">(.*?)</string>', read('src/main/res/values/strings.xml'), re.S)
check('Toggles.cromiteHint', bool(m) and m.group(1).replace('\\"', '"') in read('docs/GUIDE.md'), 'docs/GUIDE.md')

# ---- DocTermsTest
for p in ("docs/GUIDE.md", "docs/HEX-DESIGN.md"):
    t = read(p).replace("Chặn các đường kết nối không qua VPN", "")
    for s in ["HTTPS certificate", "DNS-over-HTTPS blocked", "Open settings to install"]:
        check('Terms.noStaleLabels', s not in t, '%s still says "%s"' % (p, s))
check('Terms.certificateRow', 'Home > Certificate > Install certificate in settings' in read('docs/GUIDE.md'))

# ---- DocConstantsTest
notes, fault = read('docs/RELEASE_NOTES_1.0.md'), read('docs/fault-paths-expected.md')
check('Constants.tunnelCap', 'MAX_TUNNELS = 128' in src('proxy/SlowGuards.kt') and 'Tunnel cap 128' in notes and 'Tunnel cap 128' in fault)
check('Constants.offlineBackoff', 'OFFLINE_RETRY_MS = 60L * 60 * 1000' in src('inject/FilterList.kt') and 'backs off 1 h' in notes and 'backs off 1 h' in fault)
check('Constants.relayReadTimeout', 'PLAIN_READ_TIMEOUT_MS = 30_000' in src('proxy/PlainRelay.kt') and '30 s read timeout' in notes and 'read timeout 30 s' in fault)
s = src('proxy/MitmFailPolicy.kt')
check('Constants.handshakeFailurePolicy', 'threshold: Int = 3' in s and 'windowMs: Long = 5 * 60_000' in s
      and 'tunnelMs: Long = 5 * 60_000' in s and '3 handshake failures in 5 min tunnel the host for 5 min' in fault)
check('Constants.a6Watchdog.src', 'INTERVAL_MS = 60_000L' in src('vpn/Watchdog.kt'))
ts = [('checklist', read('docs/RC_CHECKLIST.md')), ('notes', notes)]
if os.path.isfile(os.path.join(root, 'TESTING.md')):
    ts.insert(0, ('TESTING.md', read('TESTING.md')))
for nm, t in ts:
    check('Constants.a6Allowance', '90 s' in t and '60 s restart timer' in t and 'the tick while "Block connections without VPN" is on' in t, nm)

# ---- DocClaimsTest
chk = read('docs/RC_CHECKLIST.md')
for s in ["Filters youtube.com in Chrome and Cromite", "Only Chrome and Cromite are filtered", "Neither Chrome nor Cromite", "these two browsers"]:
    check('Claims.noTwoBrowserClaims', s not in notes, 'notes: ' + s)
bm = res(EX, 'browser_missing')
check('Claims.browserMissingQuoted', bm is not None and bm in notes)
for k in ('vpn_running', 'vpn_stopped'):
    a = res(EX, k)
    check('Claims.spokenLabels', a is not None and '"' + a + '"' in chk, 'checklist ' + k)
check('Claims.spokenLabels', 'Tap again to delete' not in chk and 'Wait 6 seconds' not in chk and 'Undo' in chk and 'Deleted <name>' in chk and 'Deleted: ' not in chk)
w = find(r'WINDOW_MS = (\d+)_000L', src('ui/TopicsUi.kt'))
w = w.group(1) if w else None
check('Claims.undoWindow', w is not None and ('Wait %s seconds' % w) in chk, 'WINDOW=%s' % w)
mx = int(find(r'MAX_LINES = (\d+)', src('inject/KeywordText.kt')).group(1))
pm = find(r'paste ([\d,]+) lines', chk)
check('Claims.keywordLimit', bool(pm) and int(pm.group(1).replace(',', '')) > mx and ("Only the first %d lines or 256 KiB are kept" % mx) in chk, 'MAX_LINES=%d' % mx)
if os.path.isfile(os.path.join(root, 'app/build.gradle.kts')):
    g = read('app/build.gradle.kts')
    code = find(r'versionCode = (\d+)', g).group(1)
    name = find(r'versionName = "([^"]+)"', g).group(1)
    check('Claims.versionCode', ('it is %s at %s' % (code, name)) in chk)
check('Claims.numbersMatchCode', find(r'MAX_REWRITE = (\d+) \* 1024 \* 1024', src('proxy/Http1.kt')).group(1) == '6'
      and 'size limit (6 MiB for HTML, 4 MiB for JSON)' in notes)
check('Claims.numbersMatchCode', 'INTERVAL_MS = 60_000L' in src('vpn/Watchdog.kt') and 'every 60 seconds' in notes)
check('Claims.numbersMatchCode', 'ttlFloorMs: Long = 24 * 3_600_000L' in src('vpn/YtIpSet.kt') and 'for 24 hours per address' in notes)
check('Claims.numbersMatchCode', 'listOf("8.8.8.8", "1.1.1.1")' in src('vpn/YtVpnService.kt') and '8.8.8.8, then 1.1.1.1' in notes)

# ---- restored from the pre-1.0 script: the same checks, English side only (the Vietnamese docs are gone)
def norm(s):
    return re.sub(r'\s+', ' ', re.sub(r'%\d?\$?[ds]', 'N', s), flags=re.A).strip(' \t\n\r\f\v')


hm = read('src/main/java/com/ytfocus/app/ui/HomeAttention.kt')
em = find(r'enum class Attn\(val tier: Int\) \{(.*?)\}', hm, re.S)
order = re.findall(r'([A-Z_]+)\(2\)', em.group(1)) if em else []
ix = order.index if order else None
check('HomeOrder.codeOrder', bool(order) and ix('CANARY') < ix('CERT_EXPIRING') < ix('BATTERY_LIMIT') and ix('NOTIF_OFF') < ix('PROXY'))
check('HomeOrder.readme', 'no YouTube page filtered yet, YouTube may have changed its layout, certificate expiring or expired, battery limit, Data Saver, Private DNS uses a hostname, notifications off' in read('docs/GUIDE.md') and 'attnTier(a: Attn, certExpired: Boolean): Int = if (a == Attn.CERT_EXPIRING && certExpired) 1' in hm)

# ---- README claims vs code: the sentences are read from docs/GUIDE.md, the long guide the README points at
rdm = read('docs/GUIDE.md')
exs = read(EX)
enstrs = [norm(m.group(1).replace("\\'", "'").replace('\\"', '"').replace('\\n', '\n')) for m in re.finditer(r'<(?:string|item)[^>]*>(.*?)</(?:string|item)>', exs, re.S)]
injs = read('src/main/assets/injection.js')
NOT_APP = {'Block connections without VPN', 'gamer', 'TED-Ed', 'TED Talks', 'TEDx', 'geometry nodes', 'blueprint', 'Boot and update', 'Filtering skipped: N response(s)',
           'N connection(s) used ECH and were not filtered.', 'Unrestricted data usage', 'Unrestricted mobile data usage', 'Allowed to use data while Data saver is on', 'Allow app while Data saver on', 'no alarm', 'Use your current service provider'}
for i, l in enumerate(rdm.split('\n'), 1):
    for m in re.finditer(r'"([^"]+)"', re.sub(r'`[^`]*`', '', l)):
        q = norm(m.group(1)).rstrip('.:')
        if len(q) < 4 or q in NOT_APP or m.group(1) in NOT_APP:
            continue
        check('ReadmeClaims.quotedPhraseIsAnAppString', any(q == k or q == k.rstrip('.') or q in k for k in enstrs) or q in injs, 'docs/GUIDE.md:%d "%s"' % (i, m.group(1)))
hs = src('ui/HomeScreen.kt')
blk = hs[hs.index('TOGGLE_GROUPS = listOf('):]
blk = blk[:blk.index('\n\n')] if '\n\n' in blk else blk[:3000]
tl = [l for l in rdm.split('\n') if l.startswith('- **Hide page elements**')]
gs = re.findall(r'R\.string\.(\w+) to listOf\((.*?)\)(?:,\n|\))', blk, re.S)
check('ReadmeClaims.toggleSections', bool(tl) and len(gs) == 5, 'groups %d' % len(gs))
if tl and gs:
    t0 = tl[0]
    for g, fl in gs:
        gm = re.search(r'name="%s"[^>]*>(.*?)</string>' % g, exs)
        labs = [re.search(r'name="t_%s"[^>]*>(.*?)</string>' % k, exs).group(1) for k in re.findall(r'"(\w+)"', fl)]
        pos = [(t0[t0.index(gm.group(1) + ':'):].find(x) if gm and (gm.group(1) + ':') in t0 else -1) for x in labs]
        check('ReadmeClaims.toggleOrder', gm is not None and -1 not in pos and pos == sorted(pos), '%s: %s' % (g, labs))


def cst(rx, p):
    m = find(rx, src(p))
    return m.group(1) if m else None


topics = src('inject/Topics.kt')
check('ReadmeClaims.caps', cst(r'MAX_TOPICS = (\d+)', 'inject/Topics.kt') == '100' and cst(r'MAX_LINES = (\d+)', 'inject/KeywordText.kt') == '2000' and cst(r'MAX_LINE_CHARS = (\d+)', 'inject/KeywordText.kt') == '200' and cst(r'MAX_NAME_CHARS = (\d+)', 'inject/Topics.kt') == '200' and cst(r'MAX_COMPILED = ([\d_]+)', 'inject/Topics.kt') == '20_000' and 'MAX_COMPILED_CHARS = 256 * 1024' in topics and cst(r'MAX_WALK_DEPTH = (\d+)', 'inject/JsonFilter.kt') == '200' and 'keyword box 2000 lines x 200 characters' in rdm and '20,000 lines and 256 KiB' in rdm and 'Filters beyond 200 JSON levels' in rdm)
check('ReadmeClaims.reset5s', 'WINDOW_MS = 5_000L' in src('ui/TopicsUi.kt') and 'Undo shows for 5 seconds' in rdm and 'shows Undo for 5 seconds' in rdm)
check('ReadmeClaims.stale14d', 'FILTERS_STALE_MS = 14L * 24 * 60 * 60 * 1000' in src('ui/HomeAttention.kt') and 'no successful refresh for 14 days' in rdm)
check('ReadmeClaims.filterUpdate', 'OFFLINE_RETRY_MS = 60L * 60 * 1000' in src('inject/FilterList.kt') and re.search(r'INTERVAL_MS = 24L \* 60 \* 60 \* 1000|INTERVAL_MS = 24 \* 60 \* 60 \* 1000|INTERVAL_MS = 86_400_000L', src('inject/FilterList.kt')) is not None and 'at most once every 24 hours (1 hour after a failed try)' in rdm)
check('ReadmeClaims.boot20s', 'BOOT_RESTART_MS = 20_000L' in src('vpn/Watchdog.kt') and 'about 20 seconds later' in rdm)
wd = src('vpn/Watchdog.kt')
check('ReadmeClaims.watchdog', 'RUNNING_MS = 5 * 60_000L' in wd and 'MAX_MS = 10 * 60_000L' in wd and 'SOON_MS = 5_000L' in wd and 'INTERVAL_MS = 60_000L' in wd and 'restarts within a few seconds; if that keeps failing, the gaps grow from 1 to 2, 4, 8 and then 10 minutes' in rdm and 'it tries every minute' in rdm)
_iv, _mx = 60_000, 10 * 60_000
check('ReadmeClaims.watchdogBackoffSequence', [min(_mx, _iv << k) // 60_000 for k in range(5)] == [1, 2, 4, 8, 10] and 'minOf(MAX_MS, Watchdog.INTERVAL_MS shl shift)' in wd and 'if (lockdown) return Watchdog.INTERVAL_MS' in wd and 'if (running && !stopRequested && armed) SOON_MS else null' in wd)
check('ReadmeClaims.lockdownAlert3', 'AFTER = 3' in src('vpn/AlwaysOn.kt') and 'After 3 failed restarts' in rdm)
check('ReadmeClaims.settingsRetry', 'var pause = 250L' in src('data/Settings.kt') and 'minOf(30_000L, pause * 2)' in src('data/Settings.kt') and 'pausing 250 ms and doubling up to 30 s' in rdm)
check('ReadmeClaims.topicCapRefused', ('if (l.size >= MAX_TOPICS) return toJson(l)' in topics) and ('A 101st topic is refused' in rdm) and ('written and then cut' not in rdm), 'Topics.append refuses at the cap; the guide must say refused')
v = res(EX, 'home_cert_paused', True)
check('ReadmeClaims.certPausedQuote', v is not None and v in rdm, 'the guide must quote home_cert_paused = "%s"' % v)

# ---- README runtime claims
ytip = src('vpn/YtIpSet.kt')
check('ReadmeRuntime.udp443', 'if (dstPort == 443 && !yt.knownOther(dstIp, nowMs)) return UdpAction.ICMP_UNREACHABLE' in ytip and 'never resolved it for another site' in rdm and 'it could be YouTube' in rdm and 'to a YouTube address is refused' not in rdm and 'All other UDP is forwarded' not in rdm, 'UdpPolicy.classify refuses UDP 443 to an address not seen resolved for another site')
dohs = src('vpn/DohBlock.kt')
dn = re.sub(r'/\*.*?\*/', '', dohs[dohs.index('val NAMES'):dohs.index('private fun ip')], flags=re.S)
check('ReadmeRuntime.dohCounts', len(re.findall(r'"([^"]+)"', dn)) == 34 and len(re.findall(r'ip\(\d+, \d+, \d+, \d+\)', dohs[dohs.index('val IPS'):dohs.index('/** The listed')])) == 11 and 'Only 34 well-known DoH host names and 11 well-known addresses' in read('docs/KNOWN_LIMITS.md'))
check('ReadmeRuntime.ytNames', 'listOf("youtube.com", "googlevideo.com", "ytimg.com", "ggpht.com", "youtube-nocookie.com", "youtu.be")' in ytip and 'youtube.com, googlevideo.com, ytimg.com, ggpht.com, youtube-nocookie.com and youtu.be' in rdm)
_brs = re.findall(r'Browser\("([a-z0-9._]+)"', src('vpn/Browsers.kt'))
check('ReadmeRuntime.browsers', len(_brs) == 13 and all(x in rdm for x in _brs) and 'DEBOUNCE_MS = 5_000L' in src('vpn/RebuildGate.kt') and 'within a few seconds' in rdm, str(_brs))
check('ReadmeRuntime.dnsUpstream', 'listOf("8.8.8.8", "1.1.1.1")' in src('vpn/YtVpnService.kt') and 'Google DNS (8.8.8.8), then 1.1.1.1 as a fallback, and last the DNS servers of your current network' in rdm)
check('ReadmeRuntime.encoding', '"gzip, identity"' in src('proxy/Http1.kt') and 'unknown Content-Encoding such as br/zstd' in src('proxy/Http1.kt') and 'unsupported compression such as br or zstd' in rdm)
check('ReadmeRuntime.mitmHostOnly', 'FilterConfig.isTarget(host)' in src('proxy/ProxyServer.kt') and 'Only youtube.com and its subdomains are filtered' in rdm)
pw = src('vpn/ProxyWatch.kt')
pd = src('vpn/PrivateDns.kt')
tb = src('vpn/TcpBridge.kt')
check('ReadmeRuntime.wifiProxy', 'startsWith("CONNECT ")' in pw and 'YtIpSet.isYtName(host)' in pw and 'only after the browser has tried to open a YouTube page' in rdm and 'does not read the proxy setting' in rdm, 'ProxyWatch only counts a CONNECT to a YouTube name; it never reads the proxy setting')
check('ReadmeRuntime.proxyNoteString', (res(EX, 'attn_proxy', True) or '') != '' and ('"' + res(EX, 'attn_proxy', True) + '"') in rdm)
check('ReadmeRuntime.privateDns', '"hostname" -> PrivateDnsMode.STRICT' in pd and 'if (f == null && sPort == 853 && !strictPrivateDns())' in tb and 'if (!DohBlock.isDohName(n)) return null' in src('vpn/DnsUtil.kt') and 'Private DNS uses a hostname' in rdm and 'A strict Private DNS host is exempt' in rdm and 'set system Private DNS to Off or Automatic' in rdm)
check('ReadmeRuntime.sniIsIp', 'n == it || n.endsWith(".$it")' in ytip and 'fun of(sni: String?, mitm: Boolean): FlowRoute = if (sni != null && mitm) PROXY else DIRECT' in src('vpn/FlowRoute.kt') and 'SNI is an IP address instead of a name is not matched as YouTube' in rdm)
vsrc = src('vpn/YtVpnService.kt')
check('ReadmeRuntime.workProfile', 'addAllowedApplication(pkg)' in vsrc and 'This is a decided limitation; it has no device check' in rdm, 'code only allows packages by name via addAllowedApplication; the one-VPN-per-profile statement is Android behaviour, not checked in code')

# ---- NotDeviceChecked: every anchor is still in its source line, and no matching source line is left out.
# The table names the document README.md; that text lives in docs/GUIDE.md now, so the key stays and the path moves.
ndc = read('docs/NOT_DEVICE_CHECKED.md')
ndrows = [l.split('|')[1:4] for l in ndc.split('\n') if l.startswith('| ') and not l.startswith('| Source') and l.count('|') >= 4]
# The Source column names the document; the long guide is docs/GUIDE.md now, and a row may still say README.md.
NDSRC = {'README.md': 'docs/GUIDE.md', 'docs/GUIDE.md': 'docs/GUIDE.md', 'KNOWN_LIMITS.md': 'docs/KNOWN_LIMITS.md', 'RELEASE_NOTES_1.0.md': 'docs/RELEASE_NOTES_1.0.md'}
for a, b, c in ndrows:
    a, b = a.strip(), b.strip()
    check('NotDeviceChecked.anchor', a in NDSRC and any(b in l for l in lines(NDSRC[a])), '%s: "%s" not found' % (a, b[:50]))
check('NotDeviceChecked.rows', len(ndrows) >= 30, str(len(ndrows)))
ndrx = re.compile(r'no device check|[Nn]ot (verified|checked|tested|measured)[^.|]*(device|phone|Honor|Samsung)|none was checked|Not run on a physical|Not a real phone|not measured on a|not checked with screenshots|not checked on the current')
for key, p in sorted({v for v in NDSRC.values()}.__iter__() and {k: v for k, v in NDSRC.items() if k == v}.items()):
    for i, l in enumerate(lines(p), 1):
        if ndrx.search(l) and not l.startswith('#') and not l.startswith('| #'):
            check('NotDeviceChecked.complete', any(a.strip() in NDSRC and NDSRC[a.strip()] == p and b.strip()[:25] in l for a, b, c in ndrows), '%s:%d is not listed in docs/NOT_DEVICE_CHECKED.md: %s' % (p, i, l[:50]))

# ---- r67: ECDSA P-256 key, proxy token scope
import base64
_fl = src('inject/FilterList.kt')
_kb = re.search(r'PUBLIC_KEY_B64 = "([^"]+)"', _fl)
_der = base64.b64decode(_kb.group(1)) if _kb else b''
check('ReadmeClaims.ecdsaP256', bool(_kb) and bytes.fromhex('2a8648ce3d0201') in _der and bytes.fromhex('2a8648ce3d030107') in _der and len(_der) == 91 and _der[-65] == 4 and 'SHA256withECDSA' in _fl and 'ECDSA P-256' in rdm, 'key OIDs id-ecPublicKey + prime256v1, 65-byte point')
_mr = next(os.path.join(root, c) for c in ('app/src/main/java', 'src/main/java') if os.path.isdir(os.path.join(root, c)))
_use = sorted(os.path.relpath(os.path.join(d, f), _mr) for d, _, fs in os.walk(_mr) for f in fs if f.endswith('.kt') and 'ProxyAuth.HEADER' in open(os.path.join(d, f), encoding='utf-8').read())
check('ReadmeRuntime.proxyTokenScope', len(_use) == 2 and any(u.endswith('proxy/ProxyServer.kt') for u in _use) and any(u.endswith('vpn/TcpUtil.kt') for u in _use) and 'ProxyAuth.HEADER.lowercase()' in src('proxy/ProxyServer.kt') and '"proxy-authorization"' in src('proxy/ProxyServer.kt') and 'its own proxy token (the X-YTF-Auth header)' in read('docs/RELEASE_NOTES_1.0.md'), str(_use))
_ts = read('docs/toggle-status.md')
check('Claims.noClassTestCount', _ts.count('none found by grep') == 1 and 'One toggle has no test naming its class (Notifications)' in read('docs/RELEASE_NOTES_1.0.md'))

# ---- r68/r69: RC_CHECKLIST steps vs code (English checklist only)
_rc = read('docs/RC_CHECKLIST.md')
check('RcChecklist.certFailNote', 'openCertSettings(ctx)' in src('ui/CertScreen.kt') and 'failed = true; com.ytfocus.app.proxy.SwallowLog.w("CertScreen.install"' in src('ui/CertScreen.kt') and 'tap Install on a phone with no screen lock' not in _rc)
check('RcChecklist.keywordNeedsReload', 'var CFG = __YTF_CONFIG__' in read('app/src/main/assets/injection.js' if os.path.isfile(os.path.join(root, 'app/src/main/assets/injection.js')) else 'src/main/assets/injection.js') and 'delay(300)' in src('ui/TopicsUi.kt') and 'reload the YouTube page' in _rc)
check('RcChecklist.a6NoForceStop', 'force-stop the app, open Chrome' not in _rc and 'clears the watchdog alarm' in _rc and 'clears the watchdog alarm' in read('docs/device-checks.md'))
_cs = lambda d: re.search(r'name="cert_state_ok">([^<]+)<', open(os.path.join(root, d), encoding='utf-8').read())
_ce = _cs('app/src/main/res/values/strings.xml' if os.path.isfile(os.path.join(root, 'app/src/main/res/values/strings.xml')) else 'src/main/res/values/strings.xml')
check('RcChecklist.certRowString', bool(_ce) and ('TalkBack says "%s")' % _ce.group(1)) in _rc and 'CA OK' not in _rc and 'cert_state_ok' in src('ui/HomeScreen.kt'))

# ---- claims that lost their Vietnamese half
for s in ["Filters youtube.com in Chrome and Cromite", "Only Chrome and Cromite are filtered", "Neither Chrome nor Cromite", "these two browsers"]:
    check('Claims.noTwoBrowserClaims', s not in notes, 'notes: ' + s)
bm = res(EX, 'browser_missing')
check('Claims.browserMissingQuoted', bm is not None and bm in notes)
for k in ('vpn_running', 'vpn_stopped'):
    a = res(EX, k)
    check('Claims.spokenLabels', a is not None and '"' + a + '"' in chk, 'checklist ' + k)
check('Claims.spokenLabels', 'Tap again to delete' not in chk and 'Wait 6 seconds' not in chk and 'Undo' in chk and 'Deleted <name>' in chk and 'Deleted: ' not in chk)
sp = res(EX, 'status_page_skipped')
check('Claims.statusStringsQuoted', sp is not None and sp.startswith('Pages shown without filtering: ') and '"Pages shown without filtering: N"' in notes and 'Filtering skipped: %1$d response' in read('src/main/res/values/strings.xml'))
check('Claims.unrelatedResults', 'still show by default, because their switch is off by default' not in notes and 'hideInaptShelves' in notes)
check('Claims.stepsFour', 'STEPS = 3' in src('ui/SetupFlow.kt') and '3 steps' in chk)
for nm, t in (('checklist', chk), ('device-checks', read('docs/device-checks.md'))):
    check('Claims.noSpokenStep', 'spoken as "Step N of 4"' not in t, nm)
check('Claims.noSpokenStep', 'Step %' not in src('ui/SetupScreen.kt') and '"Step ' not in src('ui/SetupScreen.kt'), 'Step N of M spoken via setup_step_of is deliberate (d66d9f25)')
fj = None
for c in ('filters/filters.json', 'app/filters/filters.json'):
    if os.path.isfile(os.path.join(root, c)):
        fj = c
if fj:
    _fv = find(r'"version"\s*:\s*(\d+)', read(fj)).group(1)
    # the guide describes this tree; the 1.0 notes describe the build that shipped (see RELEASE_1_0_FILTER_VERSION)
    check('Claims.filtersVersionInGuide', ('filters.json version %s' % _fv) in read('docs/GUIDE.md'), 'tree filters.json %s' % _fv)
    check('Claims.filtersVersionInReleaseNotes',
          ('bundled filter list in this build is version %d' % RELEASE_1_0_FILTER_VERSION) in notes,
          'published v1.0 asset: filters.json %d' % RELEASE_1_0_FILTER_VERSION)

# ---- toggles: the documents state the real count
_tf = find(r'val TOGGLE_FIELDS = listOf\((.*?)\n\s*\)', src('inject/FilterConfig.kt'), re.S)
_n = len(re.findall(r'"(\w+)"', _tf.group(1))) if _tf else 0
# same split as the first pass: the 1.0 notes are held to the published asset, not to this tree's count
for p, want in [("docs/GUIDE.md", _n), ("docs/RELEASE_NOTES_1.0.md", RELEASE_1_0_TOGGLES)]:
    for m in re.finditer(r'(\d+) (toggles|switches)', read(p)):
        check('Toggles.docsSayTheRealCount', int(m.group(1)) == want,
              '%s: %s (real %d%s)' % (p, m.group(0), want, ', the published v1.0 asset' if want != _n else ''))

print('doc-sim: %d ok, %d red' % (res_ok, fails))
sys.exit(1 if fails else 0)
