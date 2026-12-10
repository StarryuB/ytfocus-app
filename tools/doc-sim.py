#!/usr/bin/env python3
"""Static stand-in for Gradle doc tests: DocParityTest, DocViUiQuotesTest, DocEnUiQuotesTest, DocHistoryMarkTest, DocViStringsTest, DocViWordingTest, DocTogglesTest, DocTermsTest, DocConstantsTest, DocClaimsTest, DocHomeOrderTest.
Run from the repo root (the folder with README.md, docs/ and app/): python3 tools/doc-sim.py [root]
Exit 1 if any check is red. It re-implements the Kotlin checks by hand; it is NOT the real tests and NOT a compiler.
If a test changes, change this script too (the check names match the Kotlin test method names)."""
import os, re, sys
root = sys.argv[1] if len(sys.argv) > 1 else '.'
def path(p):
    for c in (p, os.path.join('app', p)):
        f = os.path.join(root, c)
        if os.path.isfile(f): return f
    raise FileNotFoundError(p)
def read(p): return open(path(p), encoding='utf-8', newline='').read()
def lines(p): return read(p).split('\n')
def by_prefix(p, pre):
    m = [l for l in lines(p) if l.startswith(pre)]
    if len(m) != 1: raise SystemExit('%s: expected exactly 1 line starting with %r, found %d' % (p, pre, len(m)))
    return m[0]
res_ok = fails = 0
def check(name, cond, msg=''):
    global res_ok, fails
    if cond: res_ok += 1
    else:
        fails += 1; print('RED  %s %s' % (name, msg))

# ---- DocParityTest
def kind(l):
    m = re.match(r'^\s*(#+ |\d+\. |- |\|)', l)
    return m.group(1).strip() if m else ('blank' if not l.strip() else 'text')
GR = re.compile(r'^\d{1,3}([.,]\d{3})+$')
def numbers(l): return sorted(re.sub(r'[.,]', '', s) if GR.match(s) else s.replace(',', '.') for s in re.findall(r'\d+(?:[.,]\d+)*', l))
def code(l): return sorted(re.sub(r'<[^>]*>', '<>', c.strip()) for c in re.findall(r'`([^`]+)`', l))
def compare(name, en, vi, upTo=None):
    a, b = lines(en), lines(vi)
    if upTo is None: check(name, len(a) == len(b), '%s has %d lines, %s has %d' % (vi, len(b), en, len(a)))
    n = upTo if upTo is not None else len(a)
    for i in range(n):
        if i >= len(b): check(name, False, '%s:%d missing' % (vi, i + 1)); break
        for what, f in (('kind', kind), ('numbers', numbers), ('code spans', code)):
            if f(a[i]) != f(b[i]): check(name, False, '%s:%d %s: %s | %s' % (vi, i + 1, what, a[i][:60], b[i][:60]))
    check(name, True)
KL = 18
m = re.search(r'knownLimitsList\(\) = compare\([^)]*upTo = (\d+)\)', '') # placeholder, upTo is read from the test file when present
try:
    t = open(path('src/test/java/com/ytfocus/app/ui/DocParityTest.kt'), encoding='utf-8').read()
    m = re.search(r'knownLimitsList\(\) = compare\("docs/KNOWN_LIMITS.md", "docs/KNOWN_LIMITS.vi.md", upTo = (\d+)\)', t)
    if m: KL = int(m.group(1))
except FileNotFoundError: pass
compare('Parity.readme', 'README.md', 'README.vi.md')
compare('Parity.releaseNotes', 'docs/RELEASE_NOTES_1.0.md', 'docs/RELEASE_NOTES_1.0.vi.md')
compare('Parity.rcChecklist', 'docs/RC_CHECKLIST.md', 'docs/RC_CHECKLIST.vi.md')
compare('Parity.knownLimitsList(upTo=%d)' % KL, 'docs/KNOWN_LIMITS.md', 'docs/KNOWN_LIMITS.vi.md', KL)
check('Parity.knownLimitsViSaysTheRestIsEnglishOnly', 'chỉ có bản tiếng Anh: [docs/KNOWN_LIMITS.md](KNOWN_LIMITS.md)' in read('docs/KNOWN_LIMITS.vi.md'))
check('Parity.readmeViPointsToTheKnownLimitsFiles', '[docs/KNOWN_LIMITS.vi.md](docs/KNOWN_LIMITS.vi.md) (English: [docs/KNOWN_LIMITS.md](docs/KNOWN_LIMITS.md))' in read('README.vi.md'))
en, vi = by_prefix('README.md', '4. **Battery.**'), by_prefix('README.vi.md', '4. **Pin.**')  # FAQ item 4, found by its start, not its line number
check('Parity.watchdogTimes', 'up to 5 minutes later (up to 1 minute with' in en and 'chậm nhất 5 phút sau. Khi bật' in vi and 'lần thử đầu sau khoảng một phút' not in vi, vi[:80])
en, vi = by_prefix('docs/KNOWN_LIMITS.md', '- **Large bodies.**'), by_prefix('docs/KNOWN_LIMITS.vi.md', '- **Nội dung lớn.**')
check('Parity.largeBodies', 'never refused for its size' in en and 'a third when the heap is under 128 MiB' in en and 'không bao giờ bị từ chối vì kích thước' in vi and 'một phần ba heap khi dưới 128 MiB' in vi and 'Content-Length trên 1 MiB' in vi and 'không được lọc' not in vi, '(Large bodies item of each KNOWN_LIMITS)')

# ---- strings
def res(xmlpath, k, en):
    x = read(xmlpath); m = re.search(r'name="%s"[^>]*>(.*?)</string>' % re.escape(k), x, re.S)
    if not m: return None
    s = m.group(1).replace("\\'", "'")
    return s.replace('\\"', '"') if en else s
# ---- DocViUiQuotesTest
VX = 'src/main/res/values-vi/strings.xml'
for p, k in [('README.vi.md', 'attn_proxy'), ('README.vi.md', 'alert_noalarm_title'), ('docs/RELEASE_NOTES_1.0.vi.md', 'browser_get'),
             ('docs/RC_CHECKLIST.vi.md', 'vpn_denied'), ('docs/RC_CHECKLIST.vi.md', 'alert_stopped_title'), ('docs/RC_CHECKLIST.vi.md', 't_hideInaptShelves')]:
    v = res(VX, k, False)
    check('ViUiQuotes.quoted', v is not None and v in read(p), '%s must quote %s as "%s"' % (p, k, v))
for p in ('README.vi.md', 'docs/RELEASE_NOTES_1.0.vi.md', 'docs/RC_CHECKLIST.vi.md'):
    for s in ["VPN permission denied", "Block connections without VPN", "Get Chrome", "filter stopped", "Chặn kết nối khi không có VPN", "Ẩn shelf không phù hợp", "không đặt được báo thức", "YouTube chưa được lọc"]:
        check('ViUiQuotes.stale', s not in read(p), '%s still says "%s"' % (p, s))
# ---- DocEnUiQuotesTest
EX = 'src/main/res/values/strings.xml'
rd = read('README.md')
for k in ["t_hideMoreFromYouTube", "t_hideChannelBar", "t_hideInaptShelves", "t_redirectHomeToSubs"]:
    v = res(EX, k, True); check('EnUiQuotes.toggleNames', v is not None and v in rd, 'README lacks %s = %s' % (k, v))
for k in ["blocks_group_feed", "blocks_group_watch", "blocks_group_comments", "blocks_group_promos", "blocks_group_app"]:
    v = res(EX, k, True); check('EnUiQuotes.toggleNames', v is not None and (v + ':') in rd, 'README lacks %s = %s:' % (k, v))
check('EnUiQuotes.topicDeleted', res(EX, 'topic_deleted', True) == 'Deleted %1$s')
kt = res(EX, 'kw_truncated', True)
if kt is None: check('EnUiQuotes.kwTruncated', False, 'kw_truncated missing')
else:
    kt = kt.replace('%1$d', '2000').replace('%2$d', '200'); check('EnUiQuotes.kwTruncated', kt in read('docs/device-checks.md') and kt in read('docs/RC_CHECKLIST.md'), kt[:60])
for p in ["README.md", "docs/RELEASE_NOTES_1.0.md", "docs/RC_CHECKLIST.md", "docs/device-checks.md", "docs/HEX-DESIGN.md", "docs/KNOWN_LIMITS.md", "docs/toggle-status.md"]:
    for s in ["Tap again to delete", "Wait 6 seconds", "YTFocus-CA.pem", "Deleted: ", "Open Subscriptions instead of Home", "Hide channel and Subscribe button", '"More from YouTube" on the desktop site', "too many lines"]:
        check('EnUiQuotes.stale', s not in read(p), '%s still says "%s"' % (p, s))
check('EnUiQuotes.certName', 'YTFocus-CA-' in read('src/main/java/com/ytfocus/app/proxy/CaInstall.kt') and 'YTFocus-CA-<hash>.pem' in rd)
# ---- DocHistoryMarkTest
for p in ("docs/MEMORY.md", "docs/TESTED-LOG.md", "docs/SELECTOR-AUDIT.md"):
    check('HistoryMark', any(l.startswith('> ') and ('History' in l or 'history' in l) for l in lines(p)[:4]), '%s lacks the history mark in its first 4 lines' % p)
check('HistoryMark.bugsFixed', 'Lịch sử, có thể đã cũ' in read('docs/BUGS_FIXED.md'))
# ---- more tests (r59). Files outside the tar (build.gradle.kts, filters/filters.json, TESTING.md) are SKIPPED, not green.
skipped = []
def has(p):
    try: path(p); return True
    except FileNotFoundError: return False
def need(name, *ps):
    miss = [p for p in ps if not has(p)]
    if miss: skipped.append('%s (missing %s)' % (name, ', '.join(miss))); return False
    return True
def src(p): return read('src/main/java/com/ytfocus/app/' + p)
def find(rx, s, flags=0):
    m = re.search(rx, s, flags); return m
# ---- DocViStringsTest
def norm(s): return re.sub(r'\s+', ' ', re.sub(r'%\d?\$?[ds]', 'N', s), flags=re.A).strip(' \t\n\r\f\v')
vx = read(VX)
strs = [m.group(1).replace("\\'", "'").replace('\\"', '"').replace('\\n', '\n') for m in re.finditer(r'<(?:string|item)[^>]*>(.*?)</(?:string|item)>', vx, re.S)]
known = set()
for s in strs: known.add(norm(s)); known.add(norm(s.replace('%1$d', '2000').replace('%2$d', '200')))
DIA = re.compile('[ăâđêôơưàáạảãèéẹẻẽìíịỉĩòóọỏõùúụủũỳýỵỷỹ]', re.I)
EXC = {"Chặn các đường kết nối không qua VPN", "Sử dụng nhà cung cấp dịch vụ hiện tại của bạn", "Video không khả dụng", "Kết quả đã bị ẩn", "không có địa chỉ", "chưa kiểm chứng", "Kết quả không liên quan", "bước N trên 3", "Bước N trong 3", "Bước 2 trong 3"}
for p in ("README.vi.md", "docs/RELEASE_NOTES_1.0.vi.md", "docs/RC_CHECKLIST.vi.md"):
    for i, raw in enumerate(lines(p)):
        line = re.sub(r'`[^`]*`', '', raw)
        for m in re.finditer(r'"([^"]+)"', line):
            q = norm(m.group(1).replace('<tên>', '%1$s')).rstrip('.:')
            if len(q) < 4 or not DIA.search(q) or q in EXC: continue
            check('ViStrings.everyQuotedViewPhraseIsAnAppString', any(q == k or q == k.rstrip('.') or q in k for k in known), '%s:%d: "%s" is not a values-vi string' % (p, i + 1, q))
m = find(r'name="topic_deleted">(.*?)</string>', vx)
check('ViStrings.deletedAndUndo', bool(m) and m.group(1) == 'Đã xóa %1$s' and 'Đã xóa <tên>' in read('docs/RC_CHECKLIST.vi.md') and 'Đã xóa:' not in read('docs/RC_CHECKLIST.vi.md'))
check('ViStrings.videoUnavailable', 'Video không khả dụng' in read('src/main/assets/injection.js'))
check('ViStrings.resultsHiddenNotice', "vi ? 'Kết quả đã bị ẩn' : 'Results hidden'" in read('src/main/assets/injection.js'))
# ---- DocViWordingTest
vdocs = ("README.vi.md", "docs/RELEASE_NOTES_1.0.vi.md", "docs/RC_CHECKLIST.vi.md")
allv = '\n'.join(read(p) for p in vdocs)
check('ViWording.oneNameForTheWatchdog', len(re.findall(r'\(watchdog\)', allv)) == 1 and 'bộ canh chừng (watchdog)' in read('README.vi.md') and 'watchdog (bộ canh chừng)' not in allv, 'count=%d' % len(re.findall(r'\(watchdog\)', allv)))
for p in vdocs:
    for s in ["bấm vào", "không bấm được", "ngân sách", "kết nối an toàn", "tên lớp của chúng", "Game và Drama", "**Filter list.**", "Cài chứng chỉ qua Settings", "Home feed đã đăng nhập"]:
        check('ViWording.staleWordsAreGone', s not in read(p), '%s still says "%s"' % (p, s))
rv, nv = read('README.vi.md'), read('docs/RELEASE_NOTES_1.0.vi.md')
check('ViWording.replacementsArePresent', 'chạm để mở cài đặt thông báo' in rv and '**Danh sách lọc (filter list).**' in rv and 'bắt tay TLS thất bại' in nv and 'hạn mức bộ nhớ' in nv)
# ---- DocTogglesTest
cfg = src('inject/FilterConfig.kt')
fm = find(r'TOGGLE_FIELDS = listOf\((.*?)\)', cfg, re.S)
fields = re.findall(r'"(\w+)"', fm.group(1)) if fm else []
check('Toggles.fieldsFound', bool(fields))
defon = sum(1 for f in fields if re.search(r'val %s: Boolean = true' % f, cfg))
for d in ('values', 'values-vi'):
    keys = set(re.findall(r'name="(t_\w+)"', read('src/main/res/%s/strings.xml' % d))) - {'t_redirectNote', 't_ignored_reason'}
    check('Toggles.toggleStringsAreTheFieldsPlusTwoNotes', {'t_' + f for f in fields} == keys, '%s: diff %s' % (d, sorted({'t_' + f for f in fields} ^ keys)))
check('Toggles.noDuplicates', len(fields) == len(set(fields)))
n = len(fields)
for p in ("README.md", "docs/RELEASE_NOTES_1.0.md"):
    for m in re.finditer(r'(\d+) (toggles|switches)', read(p)): check('Toggles.docsSayTheRealCount', int(m.group(1)) == n, '%s: %s (real %d)' % (p, m.group(0), n))
for p in ("README.vi.md", "docs/RELEASE_NOTES_1.0.vi.md"):
    for m in re.finditer(r'(\d+) công tắc', read(p)): check('Toggles.docsSayTheRealCount', int(m.group(1)) == n, '%s: %s (real %d)' % (p, m.group(0), n))
check('Toggles.onByDefault', ('%d toggles, %d on by default' % (n, defon)) in read('README.md') and ('%d công tắc, %d bật sẵn' % (n, defon)) in read('README.vi.md'), 'real %d/%d' % (n, defon))
for p in ("README.md", "README.vi.md"):
    h = [l for l in lines(p) if l.startswith('## ')]; check('Toggles.eachReadmeHeadingOnce', len(set(h)) == len(h), p)
for d, p in (('values', 'README.md'), ('values-vi', 'README.vi.md')):
    m = find(r'name="cert_cromite_hint">(.*?)</string>', read('src/main/res/%s/strings.xml' % d), re.S)
    check('Toggles.cromiteHint', bool(m) and m.group(1).replace('\\"', '"') in read(p), p)
# ---- DocTermsTest
for p in ("README.md", "docs/HEX-DESIGN.md", "README.vi.md", "docs/RC_CHECKLIST.vi.md", "docs/RELEASE_NOTES_1.0.vi.md"):
    t = read(p).replace("Chặn các đường kết nối không qua VPN", "")
    for s in ["HTTPS certificate", "Chứng chỉ HTTPS", "DNS-over-HTTPS blocked", "không dùng VPN", "Open settings to install", "màn Chứng chỉ"]:
        check('Terms.noStaleLabels', s not in t, '%s still says "%s"' % (p, s))
check('Terms.certificateRow', 'Home > Certificate > Install certificate in settings' in read('README.md') and 'Chứng chỉ > Cài chứng chỉ trong cài đặt' in read('README.vi.md'))
for p in ("README.vi.md", "docs/RC_CHECKLIST.vi.md", "docs/RELEASE_NOTES_1.0.vi.md"):
    prose = ' '.join(x for i, x in enumerate(read(p).split('`')) if i % 2 == 0)
    m = re.search(r'(?<![/\w-])[Aa]pp(?![/\w-]|\.\w)', prose, re.A)  # Kotlin \w is ASCII only
    check('Terms.viProseSaysUngDungNotApp', m is None, '%s says app: %s' % (p, prose[max(0, m.start() - 20):m.end() + 20] if m else ''))
# ---- DocConstantsTest
notes, fault = read('docs/RELEASE_NOTES_1.0.md'), read('docs/fault-paths-expected.md')
check('Constants.tunnelCap', 'MAX_TUNNELS = 128' in src('proxy/SlowGuards.kt') and 'Tunnel cap 128' in notes and 'Tunnel cap 128' in fault)
check('Constants.offlineBackoff', 'OFFLINE_RETRY_MS = 60L * 60 * 1000' in src('inject/FilterList.kt') and 'backs off 1 h' in notes and 'backs off 1 h' in fault)
check('Constants.relayReadTimeout', 'PLAIN_READ_TIMEOUT_MS = 30_000' in src('proxy/PlainRelay.kt') and '30 s read timeout' in notes and 'read timeout 30 s' in fault)
s = src('proxy/MitmFailPolicy.kt')
check('Constants.handshakeFailurePolicy', 'threshold: Int = 3' in s and 'windowMs: Long = 5 * 60_000' in s and 'tunnelMs: Long = 5 * 60_000' in s and '3 handshake failures in 5 min tunnel the host for 5 min' in fault)
check('Constants.a6Watchdog.src', 'INTERVAL_MS = 60_000L' in src('vpn/Watchdog.kt'))
ts = [('checklist', read('docs/RC_CHECKLIST.md')), ('notes', notes)]
if need('Constants.a6 TESTING.md', 'TESTING.md'): ts.insert(0, ('TESTING.md', read('TESTING.md')))
for nm, t in ts: check('Constants.a6Allowance', '90 s' in t and '60 s restart timer' in t and 'the tick while "Block connections without VPN" is on' in t, nm)
for nm, t in (('checklist vi', read('docs/RC_CHECKLIST.vi.md')), ('notes vi', nv)): check('Constants.a6AllowanceVi', '90 s' in t and 'bộ hẹn giờ 60 s' in t and 'nhịp kiểm tra khi bật' in t, nm)
# ---- DocClaimsTest
def rs(d, k):
    m = find(r'name="%s">(.*?)</string>' % k, read('src/main/res/%s/strings.xml' % d), re.S); return m.group(1) if m else None
chk, chkv = read('docs/RC_CHECKLIST.md'), read('docs/RC_CHECKLIST.vi.md')
for s in ["Filters youtube.com in Chrome and Cromite", "Only Chrome and Cromite are filtered", "Neither Chrome nor Cromite", "these two browsers"]: check('Claims.noTwoBrowserClaims', s not in notes, 'notes: ' + s)
for s in ["trong Chrome và Cromite trên", "Chỉ Chrome và Cromite được lọc", "Chưa cài Chrome hay Cromite", "hai trình duyệt này"]: check('Claims.noTwoBrowserClaims', s not in nv, 'notes vi: ' + s)
bm = rs('values', 'browser_missing'); check('Claims.browserMissingQuoted', bm is not None and bm in notes)
for k in ('vpn_running', 'vpn_stopped'):
    a, b = rs('values', k), rs('values-vi', k)
    check('Claims.spokenLabels', a is not None and '"' + a + '"' in chk, 'checklist ' + k); check('Claims.spokenLabels', b is not None and '"' + b + '"' in chkv, 'checklist vi ' + k)
check('Claims.spokenLabels', 'Tap again to delete' not in chk and 'Tap again to delete' not in chkv and 'Wait 6 seconds' not in chk and 'Undo' in chk and 'Deleted <name>' in chk and 'Deleted: ' not in chk and 'Hoàn tác' in chkv)
w = find(r'WINDOW_MS = (\d+)_000L', src('ui/TopicsUi.kt')); w = w.group(1) if w else None
check('Claims.undoWindow', w is not None and ('Wait %s seconds' % w) in chk and ('Đợi %s giây' % w) in chkv, 'WINDOW=%s' % w)
mx = int(find(r'MAX_LINES = (\d+)', src('inject/KeywordText.kt')).group(1)); pm = find(r'paste ([\d,]+) lines', chk)
check('Claims.keywordLimit', bool(pm) and int(pm.group(1).replace(',', '')) > mx and ("Only the first %d lines or 256 KiB are kept" % mx) in chk, 'MAX_LINES=%d' % mx)
if need('Claims.versionCode', 'app/build.gradle.kts'):
    g = read('app/build.gradle.kts'); code = find(r'versionCode = (\d+)', g).group(1); name = find(r'versionName = "([^"]+)"', g).group(1)
    check('Claims.versionCode', ('it is %s at %s' % (code, name)) in chk and ('(%s là %s)' % (name, code)) in chkv)
check('Claims.numbersMatchCode', find(r'MAX_REWRITE = (\d+) \* 1024 \* 1024', src('proxy/Http1.kt')).group(1) == '6' and 'size limit (6 MiB for HTML, 4 MiB for JSON)' in notes)
check('Claims.numbersMatchCode', 'INTERVAL_MS = 60_000L' in src('vpn/Watchdog.kt') and 'every 60 seconds' in notes and 'mỗi 60 giây' in nv)
check('Claims.numbersMatchCode', 'ttlFloorMs: Long = 24 * 3_600_000L' in src('vpn/YtIpSet.kt') and 'for 24 hours per address' in notes)
check('Claims.numbersMatchCode', 'listOf("8.8.8.8", "1.1.1.1")' in src('vpn/YtVpnService.kt') and '8.8.8.8, then 1.1.1.1' in notes)
if need('Claims.filtersVersion', 'filters/filters.json') or need('Claims.filtersVersion', 'app/filters/filters.json'):
    pass
fj = None
for c in ('filters/filters.json', 'app/filters/filters.json'):
    if has(c): fj = c
if fj: check('Claims.filtersVersion', ('bundled filter list in this build is version %s' % find(r'"version"\s*:\s*(\d+)', read(fj)).group(1)) in notes)
check('Claims.stepsFour', 'STEPS = 3' in src('ui/SetupFlow.kt') and '3 steps' in chk)
for nm, t in (('checklist', chk), ('device-checks', read('docs/device-checks.md'))): check('Claims.noSpokenStep', 'spoken as "Step N of 4"' not in t, nm)
check('Claims.noSpokenStep', 'Step %' not in src('ui/SetupScreen.kt') and '"Step ' not in src('ui/SetupScreen.kt'), 'Step N of M spoken via setup_step_of is deliberate (d66d9f25)')
sp = rs('values', 'status_page_skipped')
check('Claims.statusStringsQuoted', sp is not None and sp.startswith('Pages shown without filtering: ') and '"Pages shown without filtering: N"' in notes and 'Filtering skipped: %1$d response' in read('src/main/res/values/strings.xml'))
check('Claims.unrelatedResults', 'still show by default, because their switch is off by default' not in notes and 'vẫn bật theo mặc định (chỉ là chỗ quảng cáo)' not in nv and 'hideInaptShelves' in notes)
# ---- DocHomeOrderTest
hm = read('src/main/java/com/ytfocus/app/ui/HomeAttention.kt')
em = find(r'enum class Attn\(val tier: Int\) \{(.*?)\}', hm, re.S)
order = re.findall(r'([A-Z_]+)\(2\)', em.group(1)) if em else []
ix = order.index if order else None
check('HomeOrder.codeOrder', bool(order) and ix('CANARY') < ix('CERT_EXPIRING') < ix('BATTERY_LIMIT') and ix('NOTIF_OFF') < ix('PROXY'))
_vi_terms = ['chứng chỉ sắp hết hạn', 'giới hạn pin', 'Trình tiết kiệm dữ liệu', 'DNS riêng tư dùng tên máy chủ', 'thông báo đang tắt', 'phát hiện proxy Wi-Fi']
_vi_idx = [read('README.vi.md').find(t) for t in _vi_terms]
check('HomeOrder.readme', 'no YouTube page filtered yet, YouTube may have changed its layout, certificate expiring or expired, battery limit, Data Saver, Private DNS uses a hostname, notifications off' in read('README.md') and all(i >= 0 for i in _vi_idx) and _vi_idx == sorted(_vi_idx) and 'attnTier(a: Attn, certExpired: Boolean): Int = if (a == Attn.CERT_EXPIRING && certExpired) 1' in hm)
# ---- README claims vs code (r62). Each check reads the constant from the code and the sentence from README.md.
rdm = read('README.md'); rdv = read('README.vi.md')
# every double-quoted phrase in README.md is a values/strings.xml text, an injection.js text, or a listed non-app name
exs = read(EX)
enstrs = [norm(m.group(1).replace("\\'", "'").replace('\\"', '"').replace('\\n', '\n')) for m in re.finditer(r'<(?:string|item)[^>]*>(.*?)</(?:string|item)>', exs, re.S)]
injs = read('src/main/assets/injection.js')
NOT_APP = {'Block connections without VPN', 'gamer', 'TED-Ed', 'TED Talks', 'TEDx', 'geometry nodes', 'blueprint', 'Boot and update', 'Filtering skipped: N response(s)',
           'N connection(s) used ECH and were not filtered.', 'Unrestricted data usage', 'Unrestricted mobile data usage', 'Allowed to use data while Data saver is on', 'Allow app while Data saver on', 'no alarm', 'Use your current service provider'}
for i, l in enumerate(rdm.split('\n'), 1):
    for m in re.finditer(r'"([^"]+)"', re.sub(r'`[^`]*`', '', l)):
        q = norm(m.group(1)).rstrip('.:')
        if len(q) < 4 or q in NOT_APP or m.group(1) in NOT_APP: continue
        check('ReadmeClaims.quotedPhraseIsAnAppString', any(q == k or q == k.rstrip('.') or q in k for k in enstrs) or q in injs, 'README.md:%d "%s"' % (i, m.group(1)))
# toggles: README lists each section's toggles in the order of TOGGLE_GROUPS (HomeScreen.kt)
hs = src('ui/HomeScreen.kt'); blk = hs[hs.index('TOGGLE_GROUPS = listOf('):]; blk = blk[:blk.index('\n\n')] if '\n\n' in blk else blk[:3000]
tl = [l for l in rdm.split('\n') if l.startswith('- **Hide page elements**')]
gs = re.findall(r'R\.string\.(\w+) to listOf\((.*?)\)(?:,\n|\))', blk, re.S)
check('ReadmeClaims.toggleSections', bool(tl) and len(gs) == 5, 'groups %d' % len(gs))
if tl and gs:
    t0 = tl[0]
    for g, fl in gs:
        gm = re.search(r'name="%s"[^>]*>(.*?)</string>' % g, exs); labs = [re.search(r'name="t_%s"[^>]*>(.*?)</string>' % k, exs).group(1) for k in re.findall(r'"(\w+)"', fl)]
        pos = [(t0[t0.index(gm.group(1) + ':'):].find(x) if gm and (gm.group(1) + ':') in t0 else -1) for x in labs]
        check('ReadmeClaims.toggleOrder', gm is not None and -1 not in pos and pos == sorted(pos), '%s: %s' % (g, labs))
# numbers the README states, read from the code
def cst(rx, p): m = find(rx, src(p)); return m.group(1) if m else None
topics = src('inject/Topics.kt')
check('ReadmeClaims.caps', cst(r'MAX_TOPICS = (\d+)', 'inject/Topics.kt') == '100' and cst(r'MAX_LINES = (\d+)', 'inject/KeywordText.kt') == '2000' and cst(r'MAX_LINE_CHARS = (\d+)', 'inject/KeywordText.kt') == '200' and cst(r'MAX_NAME_CHARS = (\d+)', 'inject/Topics.kt') == '200' and cst(r'MAX_COMPILED = ([\d_]+)', 'inject/Topics.kt') == '20_000' and 'MAX_COMPILED_CHARS = 256 * 1024' in topics and cst(r'MAX_WALK_DEPTH = (\d+)', 'inject/JsonFilter.kt') == '200' and 'keyword box 2000 lines x 200 characters' in rdm and '20,000 lines and 256 KiB' in rdm and 'Filters beyond 200 JSON levels' in rdm)
check('ReadmeClaims.reset5s', 'WINDOW_MS = 5_000L' in src('ui/TopicsUi.kt') and 'Undo shows for 5 seconds' in rdm and 'shows Undo for 5 seconds' in rdm)
check('ReadmeClaims.stale14d', 'FILTERS_STALE_MS = 14L * 24 * 60 * 60 * 1000' in src('ui/HomeAttention.kt') and 'no successful refresh for 14 days' in rdm)
check('ReadmeClaims.filterUpdate', 'OFFLINE_RETRY_MS = 60L * 60 * 1000' in src('inject/FilterList.kt') and re.search(r'INTERVAL_MS = 24L \* 60 \* 60 \* 1000|INTERVAL_MS = 24 \* 60 \* 60 \* 1000|INTERVAL_MS = 86_400_000L', src('inject/FilterList.kt')) is not None and 'at most once every 24 hours (1 hour after a failed try)' in rdm)
check('ReadmeClaims.boot20s', 'BOOT_RESTART_MS = 20_000L' in src('vpn/Watchdog.kt') and 'about 20 seconds later' in rdm)
wd = src('vpn/Watchdog.kt')
check('ReadmeClaims.watchdog', 'RUNNING_MS = 5 * 60_000L' in wd and 'MAX_MS = 10 * 60_000L' in wd and 'SOON_MS = 5_000L' in wd and 'INTERVAL_MS = 60_000L' in wd and 'restarts within a few seconds; if that keeps failing, the gaps grow from 1 to 2, 4, 8 and then 10 minutes' in rdm and 'it tries every minute' in rdm)
# the back-off the README sentence names, computed from the code: INTERVAL_MS shl (n-1), capped at MAX_MS
_iv, _mx = 60_000, 10 * 60_000
check('ReadmeClaims.watchdogBackoffSequence', [min(_mx, _iv << k) // 60_000 for k in range(5)] == [1, 2, 4, 8, 10] and 'minOf(MAX_MS, Watchdog.INTERVAL_MS shl shift)' in wd and 'if (lockdown) return Watchdog.INTERVAL_MS' in wd and 'if (running && !stopRequested && armed) SOON_MS else null' in wd)
check('ReadmeClaims.lockdownAlert3', 'AFTER = 3' in src('vpn/AlwaysOn.kt') and 'After 3 failed restarts' in rdm)
check('ReadmeClaims.settingsRetry', 'var pause = 250L' in src('data/Settings.kt') and 'minOf(30_000L, pause * 2)' in src('data/Settings.kt') and 'pausing 250 ms and doubling up to 30 s' in rdm)
check('ReadmeClaims.topicCapRefused', ('if (l.size >= MAX_TOPICS) return toJson(l)' in topics) and ('A 101st topic is refused' in rdm) and ('written and then cut' not in rdm), 'Topics.append refuses at the cap; README must say refused')
for tag, kk in (('Home paused row', 'home_cert_paused'),):
    v = res(EX, kk, True)
    check('ReadmeClaims.certPausedQuote', v is not None and v in rdm, 'README must quote %s = "%s"' % (kk, v))
# ---- README runtime claims (r63)
ytip = src('vpn/YtIpSet.kt')
check('ReadmeRuntime.udp443', 'if (dstPort == 443 && !yt.knownOther(dstIp, nowMs)) return UdpAction.ICMP_UNREACHABLE' in ytip and 'never resolved it for another site' in rdm and 'it could be YouTube' in rdm and 'to a YouTube address is refused' not in rdm and 'All other UDP is forwarded' not in rdm, 'UdpPolicy.classify refuses UDP 443 to an address not seen resolved for another site')
check('ReadmeRuntime.udp443Vi', 'phân giải địa chỉ đó cho trang khác' in rdv and 'Mọi UDP khác được chuyển tiếp' not in rdv)
dohs = src('vpn/DohBlock.kt'); dn = re.sub(r'/\*.*?\*/', '', dohs[dohs.index('val NAMES'):dohs.index('private fun ip')], flags=re.S)
check('ReadmeRuntime.dohCounts', len(re.findall(r'"([^"]+)"', dn)) == 34 and len(re.findall(r'ip\(\d+, \d+, \d+, \d+\)', dohs[dohs.index('val IPS'):dohs.index('/** The listed')])) == 11 and 'Only 34 well-known DoH host names and 11 well-known addresses' in read('docs/KNOWN_LIMITS.md'))
check('ReadmeRuntime.ytNames', 'listOf("youtube.com", "googlevideo.com", "ytimg.com", "ggpht.com", "youtube-nocookie.com", "youtu.be")' in ytip and 'youtube.com, googlevideo.com, ytimg.com, ggpht.com, youtube-nocookie.com and youtu.be' in rdm)
check('ReadmeRuntime.browsers', 'listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary", "org.cromite.cromite")' in src('vpn/Browsers.kt') and all(x in rdm for x in ('com.android.chrome', 'com.chrome.beta', 'com.chrome.dev', 'com.chrome.canary', 'org.cromite.cromite')) and 'DEBOUNCE_MS = 5_000L' in src('vpn/RebuildGate.kt') and 'within a few seconds' in rdm)
check('ReadmeRuntime.dnsUpstream', 'listOf("8.8.8.8", "1.1.1.1")' in src('vpn/YtVpnService.kt') and 'Google DNS (8.8.8.8), then 1.1.1.1 as a fallback, and last the DNS servers of your current network' in rdm)
check('ReadmeRuntime.encoding', '"gzip, identity"' in src('proxy/Http1.kt') and 'unknown Content-Encoding such as br/zstd' in src('proxy/Http1.kt') and 'unsupported compression such as br or zstd' in rdm)
check('ReadmeRuntime.mitmHostOnly', 'FilterConfig.isTarget(host)' in src('proxy/ProxyServer.kt') and 'Only youtube.com and its subdomains are filtered' in rdm)
# ---- README unread branches (r64)
pw = src('vpn/ProxyWatch.kt'); pd = src('vpn/PrivateDns.kt'); tb = src('vpn/TcpBridge.kt')
check('ReadmeRuntime.wifiProxy', 'startsWith("CONNECT ")' in pw and 'YtIpSet.isYtName(host)' in pw and 'only after the browser has tried to open a YouTube page' in rdm and 'does not read the proxy setting' in rdm, 'ProxyWatch only counts a CONNECT to a YouTube name; it never reads the proxy setting')
check('ReadmeRuntime.wifiProxyVi', 'chỉ báo "Phát hiện proxy Wi-Fi: YouTube không được lọc" sau khi' in rdv and 'chứ không đọc cài đặt proxy' in rdv)
check('ReadmeRuntime.proxyNoteString', (res(EX, 'attn_proxy', True) or '') != '' and ('"' + res(EX, 'attn_proxy', True) + '"') in rdm)
check('ReadmeRuntime.privateDns', '"hostname" -> PrivateDnsMode.STRICT' in pd and 'if (f == null && sPort == 853 && !strictPrivateDns())' in tb and 'if (!DohBlock.isDohName(n)) return null' in src('vpn/DnsUtil.kt') and 'Private DNS uses a hostname' in rdm and 'A strict Private DNS host is exempt' in rdm and 'set system Private DNS to Off or Automatic' in rdm)
check('ReadmeRuntime.sniIsIp', 'n == it || n.endsWith(".$it")' in ytip and 'fun of(sni: String?, mitm: Boolean): FlowRoute = if (sni != null && mitm) PROXY else DIRECT' in src('vpn/FlowRoute.kt') and 'SNI is an IP address instead of a name is not matched as YouTube' in rdm)
vsrc = src('vpn/YtVpnService.kt')
check('ReadmeRuntime.workProfile', 'addAllowedApplication(pkg)' in vsrc and 'This is a decided limitation; it has no device check' in rdm, 'code only allows packages by name via addAllowedApplication; the one-VPN-per-profile statement is Android behaviour, not checked in code')
# ---- NotDeviceChecked pins (r65): every anchor is still in its source line, and no matching source line is left out
ndc = read('docs/NOT_DEVICE_CHECKED.md')
ndrows = [l.split('|')[1:4] for l in ndc.split('\n') if l.startswith('| ') and not l.startswith('| Source') and l.count('|') >= 4]
ndsrc = {'README.md': 'README.md', 'KNOWN_LIMITS.md': 'docs/KNOWN_LIMITS.md', 'RELEASE_NOTES_1.0.md': 'docs/RELEASE_NOTES_1.0.md'}
for a, b, c in ndrows:
    a, b = a.strip(), b.strip()
    check('NotDeviceChecked.anchor', a in ndsrc and any(b in l for l in lines(ndsrc[a])), '%s: "%s" not found' % (a, b[:50]))
check('NotDeviceChecked.rows', len(ndrows) >= 30, str(len(ndrows)))
ndrx = re.compile(r'no device check|[Nn]ot (verified|checked|tested|measured)[^.|]*(device|phone|Honor|Samsung)|none was checked|Not run on a physical|Not a real phone|not measured on a|not checked with screenshots|not checked on the current')
for key, p in ndsrc.items():
    for i, l in enumerate(lines(p), 1):
        if ndrx.search(l) and not l.startswith('#') and not l.startswith('| #'):
            check('NotDeviceChecked.complete', any(a.strip() == key and b.strip()[:25] in l for a, b, c in ndrows), '%s:%d is not listed in docs/NOT_DEVICE_CHECKED.md: %s' % (p, i, l[:50]))
# ---- r67 pins: ECDSA P-256 key, proxy token scope, toggle-status "none found" count
import base64
_fl = src('inject/FilterList.kt'); _kb = re.search(r'PUBLIC_KEY_B64 = "([^"]+)"', _fl)
_der = base64.b64decode(_kb.group(1)) if _kb else b''
check('ReadmeClaims.ecdsaP256', bool(_kb) and bytes.fromhex('2a8648ce3d0201') in _der and bytes.fromhex('2a8648ce3d030107') in _der and len(_der) == 91 and _der[-65] == 4 and 'SHA256withECDSA' in _fl and 'ECDSA P-256' in rdm, 'key OIDs id-ecPublicKey + prime256v1, 65-byte point')
_mr = next(os.path.join(root, c) for c in ('app/src/main/java', 'src/main/java') if os.path.isdir(os.path.join(root, c)))
_use = sorted(os.path.relpath(os.path.join(d, f), _mr) for d, _, fs in os.walk(_mr) for f in fs if f.endswith('.kt') and 'ProxyAuth.HEADER' in open(os.path.join(d, f), encoding='utf-8').read())
check('ReadmeRuntime.proxyTokenScope', len(_use) == 2 and any(u.endswith('proxy/ProxyServer.kt') for u in _use) and any(u.endswith('vpn/TcpUtil.kt') for u in _use) and 'ProxyAuth.HEADER.lowercase()' in src('proxy/ProxyServer.kt') and '"proxy-authorization"' in src('proxy/ProxyServer.kt') and 'its own proxy token (the X-YTF-Auth header)' in read('docs/RELEASE_NOTES_1.0.md'), str(_use))
_ts = read('docs/toggle-status.md')
check('Claims.noClassTestCount', _ts.count('none found by grep') == 4 and 'Four toggles have no test naming their class (Shorts, Notifications, Explore, Annotations)' in read('docs/RELEASE_NOTES_1.0.md'))
# ---- r68 pins: RC_CHECKLIST steps vs code
_rc, _rcv = read('docs/RC_CHECKLIST.md'), read('docs/RC_CHECKLIST.vi.md')
check('RcChecklist.certFailNote', 'rememberLauncherForActivityResult(StartActivityForResult()) { tick++ }' in src('ui/CertScreen.kt') and 'failed = true; com.ytfocus.app.proxy.SwallowLog.w("CertScreen.install"' in src('ui/CertScreen.kt') and 'tap Install on a phone with no screen lock' not in _rc and 'ứng dụng bỏ qua kết quả hộp thoại' in _rcv)
check('RcChecklist.keywordNeedsReload', 'var CFG = __YTF_CONFIG__' in read('app/src/main/assets/injection.js' if os.path.isfile(os.path.join(root, 'app/src/main/assets/injection.js')) else 'src/main/assets/injection.js') and 'delay(300)' in src('ui/TopicsUi.kt') and 'reload the YouTube page' in _rc and 'tải lại trang YouTube' in _rcv)
check('RcChecklist.a6NoForceStop', 'force-stop the app, open Chrome' not in _rc and 'force-stop ứng dụng, mở Chrome' not in _rcv and 'clears the watchdog alarm' in _rc and 'clears the watchdog alarm' in read('docs/device-checks.md'))
# ---- r69 pins: RC step 6 quotes the Home certificate row string
_cs = lambda d: re.search(r'name="cert_state_ok">([^<]+)<', open(os.path.join(root, d), encoding='utf-8').read())
_ce = _cs('app/src/main/res/values/strings.xml' if os.path.isfile(os.path.join(root, 'app/src/main/res/values/strings.xml')) else 'src/main/res/values/strings.xml'); _cv = _cs('app/src/main/res/values-vi/strings.xml' if os.path.isfile(os.path.join(root, 'app/src/main/res/values-vi/strings.xml')) else 'src/main/res/values-vi/strings.xml')
check('RcChecklist.certRowString', bool(_ce) and bool(_cv) and ('TalkBack says "%s")' % _ce.group(1)) in _rc and ('TalkBack đọc "%s")' % _cv.group(1)) in _rcv and 'CA OK' not in _rc and 'CA OK' not in _rcv and 'cert_state_ok' in src('ui/HomeScreen.kt'))
for sk in skipped: print('SKIP ' + sk)
print('doc-sim: %d ok, %d red (simulation of 11 Gradle doc tests, not the real tests)' % (res_ok, fails))
sys.exit(1 if fails else 0)
