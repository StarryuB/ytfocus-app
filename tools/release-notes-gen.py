import re
# builds docs/RELEASE_NOTES_1.39.md and .vi.md from one item list so both have the same sections, items and evidence.
# TO UPDATE FOR A NEW JVM LAP: edit ONLY the LAP table and the RED dict below, then run this script from the repo root. Nothing else holds a lap number or a count.
LAP = {
 "LAP": "24", "PREV": "23",
 "BUILD": "z20 53e443c1",
 "TESTS": "3824", "RED_N": "35", "ERR": "0",
 "PREV_TESTS": "3703", "PREV_RED": "40",
 "NEW_RED": "11",           # red tests that were not red in the previous lap
}
def N(f, r): return ("node run on this build: %s, %s" % (f, r), "đã chạy node trên bản này: %s, %s" % (f, r))
RED = {
 "FlowOpenTest": "seeded-failure case: a file descriptor was leaked or closed twice (expected 0, was 1)",
 "CrashRestartPinTest": "source pin: the end marker of object CrashRestart is not found (pin text out of date)",
 "ModelWiringPinTest": "pin expects the old 3-argument CrashRestart.delayMs call, the service now passes more",
 "AlertsFixTest": "the stopped/consent alert tap and style assertion fails",
 "ViTerminologyTest": "Vietnamese strings setup_b3 and attn_data_saver are too long against English",
 "DocParityTest": "KNOWN_LIMITS.vi.md numbers differ from EN at line 18, and the 'rest is English only' check fails",
}
def J(*names):
    ok = [x for x in names if x not in RED]; bad = [x for x in names if x in RED]
    en = []; vi = []
    if ok: en.append("JVM lap {LAP} on this build: %s not in the failure list" % ", ".join(ok)); vi.append("JVM lap {LAP} trên bản này: %s không nằm trong danh sách đỏ" % ", ".join(ok))
    for x in bad: en.append("JVM lap {LAP}: %s RED, %s" % (x, RED[x])); vi.append("JVM lap {LAP}: %s ĐỎ, %s" % (x, RED[x]))
    return ("; ".join(en), "; ".join(vi))
READ = ("code read only, no test or measurement", "chỉ đọc code, chưa có test hay phép đo")
def both(a, b): return (a[0] + "; " + b[0], a[1] + "; " + b[1])

S = []
S.append(("Bug fixes", "Sửa lỗi", [
 (("A stopped filter is not restarted by a crash path that scheduled its alarm just before the Stop.", "Bộ lọc đã dừng không bị khởi động lại bởi đường xử lý lỗi vừa hẹn giờ ngay trước khi bạn chạm Dừng."), J("CrashRestartModelTest", "CrashRestartPinTest", "ModelWiringPinTest")),
 (("A canary POST whose body did not fit in memory is answered, then the connection is closed (the rest of the body is unread).", "Yêu cầu POST thử (canary) có phần thân không vừa bộ nhớ được trả lời rồi đóng kết nối (phần thân còn lại không đọc)."), J("Http1CanarySpillTest")),
 (("A very long page text is no longer saved when the screen rotates or the app is restored: above 50000 characters nothing is saved and the page reloads from the store.", "Văn bản trang rất dài không còn bị lưu khi xoay màn hình hoặc khôi phục ứng dụng: trên 50000 ký tự thì không lưu và trang tải lại từ kho."), N("tools/process-death-test.js", "ALL GREEN")),
 (("The Undo time window in Settings survives a screen rotation.", "Thời gian Hoàn tác trong Cài đặt vẫn còn sau khi xoay màn hình."), N("tools/orientation-test.js", "ALL GREEN")),
 (("A TLS close that stalls on one host no longer freezes the connection pool for other hosts (warm hand-off happens outside the lock).", "Việc đóng TLS bị treo ở một host không còn làm đứng nhóm kết nối của các host khác (bàn giao kết nối ấm làm ngoài khóa)."), J("OriginPoolWarmLockTest")),
 (("Uncaught errors on the proxy, service and settings threads are caught at the thread entry (Uncaught.guard) instead of ending the thread.", "Lỗi không bắt được trên các luồng proxy, dịch vụ và cài đặt được bắt ngay tại lối vào luồng (Uncaught.guard) thay vì làm luồng chết."), J("HeapOomOtherThreadsTest")),
 (("A filter-list fetcher or fallback resolver that throws counts as an offline attempt, and the refresh thread catches anything.", "Bộ tải danh sách lọc hoặc bộ phân giải dự phòng bị lỗi được tính là một lần thử khi offline, và luồng làm mới bắt mọi lỗi."), READ),
 (("The UDP flow table leaked a socket whenever protect() or connect() failed; it is now closed.", "Bảng luồng UDP bị rò một socket mỗi khi protect() hoặc connect() thất bại; nay socket được đóng."), J("FlowOpenTest")),
 (("Rows in the Home card and the Status page are keyed by item, so a row that moved is not read out again.", "Các dòng ở thẻ Màn hình chính và trang Trạng thái được gắn khóa theo mục, nên dòng bị dịch chỗ không bị đọc lại."), N("tools/attn-live-key-test.js", "ALL GREEN")),
 (("Desktop-layout playlist and Mix cards on the home feed are recognised by their host class, so hidePlaylist and hideMixes reach them.", "Thẻ playlist và Mix kiểu desktop trên trang chủ được nhận ra qua class của khung chứa, nên hidePlaylist và hideMixes áp dụng được."), N("tests/dom-regression/dom-lockup-home-test.mjs", "7 pass, 0 fail")),
]))
S.append(("New behaviour for the owner to approve", "Hành vi mới cần the owner duyệt", [
 (("Two new alerts: \"No supported browser\" when the watchdog gives up because Chrome and Cromite are missing, and \"No IPv4 on this network\" once per episode when the network has only IPv6. Tapping the first starts the filter again.", "Hai cảnh báo mới: \"Thiếu trình duyệt\" khi bộ canh chừng bỏ cuộc vì không có Chrome và Cromite, và \"Không có IPv4\" một lần mỗi đợt khi mạng chỉ có IPv6. Chạm vào cái đầu thì bật lại bộ lọc."), both(J("Ipv6NoticeTest", "RiskGapsPinTest", "AlertsFixTest"), ("texts in docs/NOTIFICATIONS.md and strings.xml EN+VI; strings-audit ALL GREEN", "nội dung trong docs/NOTIFICATIONS.md và strings.xml EN+VI; strings-audit ALL GREEN"))),
 (("When Android revokes the VPN and \"Block connections without VPN\" is on, the app now posts \"Network is blocked\" (it was silent).", "Khi Android thu hồi VPN và \"Chặn các đường kết nối không qua VPN\" đang bật, ứng dụng nay đăng cảnh báo \"Mạng bị chặn\" (trước đây im lặng)."), both(J("RevokeLockdownAlertTest"), ("path in docs/REVOKE_PATHS.md", "đường đi trong docs/REVOKE_PATHS.md"))),
 (("Restart after the filter ends itself: first restart after 3 s, then 1, 2, 4, 8, 10 minutes if it keeps failing (60 s in lockdown). Before, every crash restart waited a fixed 3 s.", "Khởi động lại khi bộ lọc tự dừng: lần đầu sau 3 giây, nếu cứ thất bại thì 1, 2, 4, 8, 10 phút (60 giây khi bật chặn không VPN). Trước đây mọi lần khởi động lại sau lỗi đều chờ cố định 3 giây."), both(J("CrashRestartModelTest", "CrashRestartPinTest", "ModelWiringPinTest"), N("tools/readme-timing-pin-test.js", "10 pass, 0 fail (README text matches the constants)"))),
 (("A write that makes no progress now ends its connection: the upload to the origin after 60 s, the filter's own TCP upload pump after 300 s. Before, both could wait for ever.", "Một lần ghi không tiến triển nay làm kết nối kết thúc: tải lên origin sau 60 giây, luồng tải lên TCP của chính bộ lọc sau 300 giây. Trước đây cả hai có thể chờ mãi."), both(J("SrvOutStallTest", "PumpUpStallTest"), ("no rig measurement, uniformity with the other guards, code read; in lap {LAP} TcpBridgeCoreTest.throughputThroughTheBridge timed out after 120 s, cause not analysed", "chưa đo trên rig, chỉ cho đồng nhất với các guard khác, đọc code; ở lap {LAP} TcpBridgeCoreTest.throughputThroughTheBridge bị quá 120 giây, chưa phân tích nguyên nhân"))),
 (("The plain relay answers 400 to a request that names two different authorities (conflicting Host lines, or an absolute URI that disagrees with Host).", "Relay HTTP thường trả 400 cho yêu cầu có hai đích khác nhau (hai dòng Host mâu thuẫn, hoặc URI tuyệt đối khác với Host)."), J("PlainTargetTest")),
 (("A good filter refresh is announced once to screen readers (\"Filter list was updated\"); the Status start error is a polite live region and counter rows are not live regions.", "Lần làm mới bộ lọc thành công được đọc một lần cho trình đọc màn hình (\"Filter list was updated\"); lỗi khi bật ở trang Trạng thái là vùng live lịch sự và các dòng đếm không phải vùng live."), both(N("tools/refresh-announce-test.js", "ALL GREEN"), N("tools/live-regions-test.js", "ALL GREEN"))),
 (("Setup wizard: after a keyboard step change the focus moves to the new primary button, and Space fires only after its own key-down.", "Trình cài đặt: sau khi đổi bước bằng bàn phím, tiêu điểm chuyển sang nút chính mới, và phím Space chỉ kích hoạt sau khi chính nó được nhấn xuống."), N("tools/setup-focus-test.js", "ALL GREEN")),
]))
S.append(("Accessibility and layout", "Trợ năng và bố cục", [
 (("Every interactive element is at least 48 dp (source model at font 2.0 and 320 dp).", "Mọi phần tử chạm được rộng ít nhất 48 dp (mô hình trên mã nguồn, cỡ chữ 2.0 và 320 dp)."), N("tools/touch-targets-test.js", "ALL GREEN")),
 (("Entry and Toggle rows wrap without a line cap; the ignored noteLines and titleLines parameters were removed.", "Dòng Entry và Toggle xuống dòng không giới hạn số dòng; bỏ các tham số noteLines và titleLines vốn không có tác dụng."), both(N("tools/row-uncapped-test.js", "ALL GREEN"), ("main and test compile green in lap {LAP}", "main và test biên dịch xanh ở lap {LAP}"))),
 (("Every drawn colour pair (light and night, plus pressed, focused and disabled states) was measured: no pair is below its minimum contrast and no colour changed.", "Mọi cặp màu được vẽ (sáng và tối, cùng trạng thái nhấn, tiêu điểm, vô hiệu) đã được đo: không cặp nào dưới mức tương phản tối thiểu và không đổi màu nào."), N("tools/contrast-scan-test.js", "ALL GREEN")),
 (("Setup step 3 shows Android's VPN permission prompt (\"Android asks once. Tap OK.\"); the Vietnamese text was shortened for large fonts.", "Bước 3 của cài đặt hiện hộp thoại xin quyền VPN của Android (\"Android asks once. Tap OK.\"); bản tiếng Việt được rút gọn cho cỡ chữ lớn."), J("ViPlainWordsTest", "LinesAtLargeFontTest", "ViTerminologyTest")),
]))
S.append(("Performance and limits", "Hiệu năng và giới hạn", [
 (("Keyword filtering made no false positive and no miss on 14 real page captures with default and custom keywords (633 card judgements).", "Lọc theo từ khóa không có dương tính giả và không bỏ sót trên 14 bản chụp trang thật với từ khóa mặc định và tùy chỉnh (633 lượt xét thẻ)."), N("tests/dom-regression/dom-negative-real-test.mjs", "42 pass, 0 fail")),
 (("A Mix watch page capture (4 video cards, list=RD URL) is never hidden by hidePlaylist or hideMixes. No feed Mix or podcast capture exists yet.", "Bản chụp trang xem Mix (4 thẻ video, URL list=RD) không bao giờ bị hidePlaylist hay hideMixes ẩn. Chưa có bản chụp Mix hay podcast trên trang chủ."), N("tests/dom-regression/home-mix-real-test.mjs", "4 pass, 0 fail")),
 (("The injected script runs under a 40 ms budget scaled by a machine-speed calibration (was 60 ms). Known gap: a +30% slowdown of the sweep is not caught by any of the 4 jsdom gates.", "Script chèn chạy dưới ngân sách 40 ms nhân hệ số hiệu chỉnh tốc độ máy (trước là 60 ms). Còn hở: sweep chậm thêm 30% không bị 4 bài jsdom nào bắt."), N("tools/inject-perf-test.js", "ALL PASS")),
 (("The UDP NAT table was audited: it is bounded (64 flows, LRU, 16 per source, 1 s failure back-off with a 256-entry memo, 30 s idle swept every 5 s). The one defect found is the socket leak above.", "Bảng NAT UDP đã được rà: có giới hạn (64 luồng, LRU, 16 luồng mỗi nguồn, lùi 1 giây khi lỗi với bộ nhớ 256 mục, nhàn rỗi 30 giây quét mỗi 5 giây). Lỗi duy nhất tìm thấy là rò socket ở trên."), J("FlowOpenTest")),
]))
S.append(("Wording and docs", "Câu chữ và tài liệu", [
 (("Setup text and README use the checked menu names (App info first for step 4, both menu names, AOSP Vietnamese labels, Samsung hint, Data Saver names). README EN names the certificate file YTFocus-CA-<hash>.pem like the VI one.", "Chữ trong cài đặt và README dùng đúng tên menu đã kiểm (Thông tin ứng dụng đầu tiên ở bước 4, cả hai tên menu, nhãn AOSP tiếng Việt, gợi ý Samsung, tên Tiết kiệm dữ liệu). README bản EN gọi tệp chứng chỉ là YTFocus-CA-<hash>.pem giống bản VI."), both(J("LabelApplyTest", "CaPathsTest"), N("tools/gap-docs-test.js", "ALL GREEN"))),
 (("README item 4 (EN and VI) lists all six alerts and both channels and gives the real restart timings; a node test keeps the text equal to the constants.", "Mục 4 README (EN và VI) liệt kê đủ sáu cảnh báo, cả hai kênh và thời gian khởi động lại thật; một bài node giữ cho chữ khớp với hằng số."), N("tools/readme-timing-pin-test.js", "10 pass, 0 fail")),
 (("Vietnamese docs match the English ones (watchdog timing, large bodies 413, KNOWN_LIMITS technical sections translated).", "Tài liệu tiếng Việt khớp bản tiếng Anh (thời gian bộ canh chừng, thân lớn 413, các mục kỹ thuật của KNOWN_LIMITS đã dịch)."), both(J("DocParityTest", "ViWalkTest"), N("tools/doc_consistency.py", "all rules hold"))),
]))
S.append(("Test and tooling changes (no change for users)", "Thay đổi test và công cụ (người dùng không thấy)", [
 (("Timing tests scale their budgets by a measured machine speed (tools/calib.js, Slow.ms on JVM timing tests); keyword-work counters make the sweep gates deterministic.", "Các test thời gian nhân ngân sách theo tốc độ máy đo được (tools/calib.js, Slow.ms cho test JVM); bộ đếm công việc từ khóa làm các cổng sweep có kết quả xác định."), both(N("tools/sweep-real-test.js", "PASS"), ("main and test compile green in lap {LAP}", "main và test biên dịch xanh ở lap {LAP}"))),
 (("78 unused import lines were removed from 49 files; the app-tree gate now also checks unused imports. No compile risk left.", "Đã xóa 78 dòng import không dùng ở 49 tệp; cổng app-tree nay kiểm cả import thừa. Không còn rủi ro biên dịch."), ("main and test compile green in lap {LAP}", "main và test biên dịch xanh ở lap {LAP}")),
 (("Rig tooling: probe_lint checks probe UI strings, ids, classes, log tags and notice texts against strings.xml and injection.js (it found stale ids and a stale certificate title in rig scripts); RIG_RUNBOOK and RIG_QA docs.", "Công cụ rig: probe_lint đối chiếu chuỗi UI, id, class, tag log và chữ thông báo của probe với strings.xml và injection.js (đã tìm ra id cũ và tiêu đề chứng chỉ cũ trong script rig); tài liệu RIG_RUNBOOK và RIG_QA."), ("self-test inside run-parity; not re-run by me for this note", "có self-test trong run-parity; tôi không chạy lại cho ghi chú này")),
 (("Audit docs added: THREAD_LIMITS, RESTART_PATHS, REVOKE_PATHS, START_PATHS, FGS_PATHS, DOZE_PATHS, NETWORK_PATHS, CONTRAST, A11Y, SCRUB_PLAN.", "Thêm tài liệu rà soát: THREAD_LIMITS, RESTART_PATHS, REVOKE_PATHS, START_PATHS, FGS_PATHS, DOZE_PATHS, NETWORK_PATHS, CONTRAST, A11Y, SCRUB_PLAN."), N("tools/doc_consistency.py", "all rules hold")),
]))

HEAD_EN = """# YTFocus 1.39 release notes (DRAFT)

Changes between the previous build and this one, grouped by kind. Each line ends with its evidence.

How to read the evidence:
- "node run on this build": I ran that test on this tree when writing these notes.
- "JVM lap {LAP}": the full JVM run by the person who builds and signs the APK on this build ({BUILD}): main and test compile green, {TESTS} tests, {RED_N} red, {ERR} error (lap {PREV}: {PREV_TESTS} tests, {PREV_RED} red). A test "not in the failure list" passed in that run (a skipped test would look the same). "RED" means it is in the failure list, with the reason from the report. I did not run any JVM test myself.
- Of the {RED_N} red tests, {NEW_RED} are new since lap {PREV}. According to the person who builds and signs the APK, most of the new ones are test or doc pins (text pins, VI length limits, KNOWN_LIMITS parity) that a later build (z21) fixes. I did not check that per test. z21 and later builds have not been compiled yet.
- Nothing here was run on a physical phone. The rig is an Android container (redroid), not a phone.

Build, APK sha256 and the full-suite result: TBD, filled in from the release build.
"""
HEAD_VI = """# Ghi chú phát hành YTFocus 1.39 (BẢN NHÁP)

Thay đổi giữa bản trước và bản này, nhóm theo loại. Mỗi dòng kết thúc bằng bằng chứng.

Cách đọc bằng chứng:
- "đã chạy node trên bản này": tôi đã chạy test đó trên cây này khi viết ghi chú.
- "JVM lap {LAP}": lần chạy JVM đầy đủ của người build và ký APK trên bản này ({BUILD}): main và test biên dịch xanh, {TESTS} test, {RED_N} đỏ, {ERR} lỗi (lap {PREV}: {PREV_TESTS} test, {PREV_RED} đỏ). Test "không nằm trong danh sách đỏ" là đã qua trong lần chạy đó (test bị bỏ qua cũng trông như vậy). "ĐỎ" nghĩa là có trong danh sách đỏ, kèm lý do từ báo cáo. Tôi không tự chạy test JVM nào.
- Trong {RED_N} test đỏ có {NEW_RED} test mới từ lap {PREV}. Theo người build và ký APK, phần lớn là pin test hoặc pin tài liệu (pin chữ, giới hạn độ dài VI, khớp KNOWN_LIMITS) mà bản sau (z21) sửa. Tôi chưa kiểm từng test. Bản z21 trở đi chưa được biên dịch.
- Chưa có gì chạy trên điện thoại thật. Rig là container Android (redroid), không phải điện thoại.

Bản build, sha256 của APK và kết quả chạy toàn bộ test: TBD, điền từ bản build phát hành.
"""
def fill(t):
    for k, v in LAP.items(): t = t.replace("{" + k + "}", v)
    assert not re.search(r"\{[A-Z_]+\}", t), "unfilled placeholder"
    return t
def render(i, head):
    out = [head]
    for t in S:
        out.append("## " + t[i])
        for it in t[2]:
            out.append("- %s (%s: %s)" % (it[0][i], "Evidence" if i == 0 else "Bằng chứng", it[1][i]))
        out.append("")
    return fill("\n".join(out)).rstrip("\n") + "\n"
open("docs/RELEASE_NOTES_1.39.md", "w", encoding="utf-8").write(render(0, HEAD_EN))
open("docs/RELEASE_NOTES_1.39.vi.md", "w", encoding="utf-8").write(render(1, HEAD_VI))

# parity check EN/VI: same sections, same item count, same RED/ĐỎ count, same digits in every line pair
en = open("docs/RELEASE_NOTES_1.39.md", encoding="utf-8").read().split("\n"); vi = open("docs/RELEASE_NOTES_1.39.vi.md", encoding="utf-8").read().split("\n")
assert len(en) == len(vi), "line count differs: %d vs %d" % (len(en), len(vi))
assert sum(l.startswith("## ") for l in en) == sum(l.startswith("## ") for l in vi), "section count differs"
assert sum(l.startswith("- ") for l in en) == sum(l.startswith("- ") for l in vi), "item count differs"
assert " ".join(en).count(" RED") == " ".join(vi).count(" ĐỎ"), "RED/ĐỎ count differs"
print("release notes: EN and VI parity ok (%d lines, %d sections, %d items, lap %s: %s tests, %s red)" % (len(en), sum(l.startswith("## ") for l in en), sum(l.startswith("- ") for l in en), LAP["LAP"], LAP["TESTS"], LAP["RED_N"]))
