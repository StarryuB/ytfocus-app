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
for p in ("docs/GUIDE.md", "docs/RELEASE_NOTES_1.0.md"):
    for m in re.finditer(r'(\d+) (toggles|switches)', read(p)):
        check('Toggles.docsSayTheRealCount', int(m.group(1)) == n, '%s: %s (real %d)' % (p, m.group(0), n))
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

print('doc-sim: %d ok, %d red' % (res_ok, fails))
sys.exit(1 if fails else 0)
