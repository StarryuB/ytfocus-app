# RC status 1.0: mục nào còn thiếu test / bằng chứng đo thật

Nền (cập nhật 2026-12-08): tip hiện tại là nhánh z20 = 53e443c1 (kèm test tip b1802ed9). Các dòng bên dưới ghi rõ SHA nào từng được chạy; SHA z9 897684f1 là nền cũ của bảng này.
Nguồn mục: docs/RC_CHECKLIST.md (theo section) + app/src/test/java/com/ytfocus/app/ui/DocClaimsTest.kt.

Số đo gần nhất (2026-12-08, nguồn: bản tin các lap của test agent, chưa có file log trong repo): lap 19 (z7+want/seg ff26a4e7, KHÔNG phải tip): compile xanh, JVM 3254 test, 138 đỏ, 0 error, 78 class, 5 skipped (ProxyRelayBenchTest). Lap 22 (z16 + TlsEdge): 3648 test, 32 đỏ, 0 error; đây là lần đầu z16..z20 được biên dịch (trước lap 22 chưa ai biên dịch chúng). Lap 23 (z19 71fb8318 + vá test 652dcbf4, nhánh origin the premerge work 665176dd): 3703 test, 40 đỏ, 0 error, 5 skipped (ProxyRelayBenchTest). Lớp đỏ lap 23: TlsEdgeOracleTest 7; JsonFlagsTest, JsonFuzzStructureTest, HeapScaleRealTest, DocEnUiQuotesTest, ViTerminologyTest 2 mỗi lớp; 1 mỗi lớp: ProcessStateRulePinTest, JsonModesTest, NextApiOverlayTest, Http1HeaderModelTest, Http1PoolModelTest, MitmTlsOracleTest, PostBudgetStreamTest, ProxyBackpressureTest, ProxyTestPoolsTest, RelayLimitsTest, SilentCloseKnownLimitTest, A11ySweep11Test, CertScanStateTest, DocCaFileNameTest, DocEnApplyTest, NotifL10nTest, SetupFixTest, AlertsFixTest, DnsPipelineModelTest, FgsTest, FlowScaleHeapTest, PrefsWrongTypeTest, VpnStopPathsModelTest. Lap 24 (z20 53e443c1): compile main+test xanh, test đang chạy, CHƯA có kết quả. Chưa có lap nào đạt BUILD SUCCESSFUL. Chưa có chạy nào trên MÁY VẬT LÝ. Có một chạy rig trên container: APK z15 (1.39 vc49, sha256 cf4bc3124d78aaf28ec5607878beafde1a2e1112869c759bc092560618ce000c như được báo, rút gọn; ký key YTFocus, debuggable) trên Android 14 container (redroid14_x86_64, SDK 34, Docker trên máy the build machine) với Cromite 153.0.8010.37, 2026-12-07..08: T12c ON P=45 40 MB PASS (1.38 cùng kịch bản FAIL ở khoảng 6.3-6.8 MB); ON matrix 5/7 MiB P=45 và 40 MB P=0/10/30/35 (2 lần)/45 (2 lần)/120 PASS, không bị kill; filter chạy thật (HTML m.youtube.com/results chứa ytf-css, thông báo tiếng Việt). Còn mở: trang Cromite trắng ở 15 s, Topics Show-only (nghi), P=60 và P=290. Log T12c_z15.txt, T12e_z15.txt, T12e_z15_P35-120.txt nằm trên máy rig, không trong repo. Chưa chạy trên máy vật lý, chưa Chrome, chưa Samsung hay máy hãng khác.
Trạng thái: TEST = có test JVM/jsdom tự động (chưa chắc đã chạy xanh trên z20); CODE = code xong, không có test trực tiếp; THIẾT BỊ = chỉ kiểm được trên máy thật; CHƯA = chưa làm / chưa chạy.
Mọi dòng TEST đều CHƯA KIỂM CHỨNG trên z20 53e443c1: lap 24 trên tip này chưa có kết quả (không có JVM trên máy premerge; coordinator chạy ở section 2).

| Mục RC (checklist) | Trạng thái | Bằng chứng | Ai cần làm |
|---|---|---|---|
| 1. Chốt 1 commit RC trên main, ghi SHA | CHƯA | chưa merge về main; tip mới nhất là nhánh z20 53e443c1 | coordinator |
| 1. Working tree sạch, không còn placeholder trong README/RELEASE_NOTES | XONG (bản 1.0) | 0 TBD trong RELEASE_NOTES_1.0.md và .vi.md, điền từ bản build 1.0 ngày 2026-12-14 | — |
| 2. run-full-tests.sh: BUILD SUCCESSFUL + JVM + FULLDONE | CHƯA trên tip hiện tại | lap 23 (z19 71fb8318 + 652dcbf4): 3703 test, 40 đỏ, 0 error, 5 skipped, không BUILD SUCCESSFUL; lap 24 trên z20 53e443c1: compile xanh, chưa có kết quả test | coordinator (máy build) |
| 2. run-parity.sh: PARITY ALL PASS | CHƯA trên z20 | như trên | coordinator |
| 2. run-rc.sh với YTF_REAL_DIR thật, YTF_REQUIRE_REAL=1 | CHƯA trên z20 | cần real captures trên rig | VPN agent / rig |
| 2. Test nào skip đều có lý do trong TESTING.md | TEST (tĩnh) | tools/check-test-skips.py: ok trên z9 (chưa chạy lại trên z20) | tự động (pre-push) |
| 3. versionName "1.0", versionCode > 49 | XONG (bản 1.0) | app/build.gradle.kts hiện versionCode 78, versionName 1.0 (DocClaimsTest pin đúng "it is 78 at 1.0") | coordinator lúc commit release |
| 3. CHANGELOG tách Verified / Not verified | CODE | cấu trúc đã có; phải rà lại sau khi section 2 chạy | coordinator |
| 3. Commit "release 1.0" + tag v1.0 | CHƯA | — | coordinator |
| 4. filters precheck.py: PRECHECK OK | CHƯA | cần repo ytfocus-filters cạnh repo app | filter-list owner |
| 4. dry-run-release.sh: DRY RUN OK (key thử) | CHƯA | như trên | filter-list owner |
| 4. PUBLIC_KEY_B64 trong FilterList.kt khớp pubkey.pem | CHƯA | chưa đối chiếu | filter-list owner |
| 4. filters/filters.json bundled cùng version | TEST | DocClaimsTest.numbersMatchCode pin version trong notes khớp filters.json | tự động |
| 4. Không sign/publish list trước build 1.0 | CODE (quy trình) | ghi trong checklist | filter-list owner |
| 5. Keystore release (KHANG cấp/duyệt) | CHƯA, cần the owner | keystore không bao giờ trong repo | KHANG + coordinator |
| 5. gradle assembleRelease có ký | CHƯA | chờ section 3 | coordinator |
| 5. apksigner verify --print-certs + so fingerprint bản trước | CHƯA cho 1.0 | tool đã thử trên APK cũ 2026-12-08, rc=0 (ghi trong checklist) | coordinator |
| 5. aapt dump badging: versionName 1.0 + versionCode mới | CHƯA cho 1.0 | tool đã thử trên APK cũ | coordinator |
| 5. sha256sum APK vào RELEASE_NOTES/STATUS/release page | CHƯA | — | coordinator |
| 6. Rig: install -r, baseline, Home running + CA OK + trang được lọc | CHƯA cho 1.0 | emulator result từ các vòng trước (TESTING.md, redroid 14 + Cromite 153); z15 (1.39) chạy trên container redroid 14 + Cromite 153, T12c và ON matrix PASS, xem đoạn "Số đo gần nhất"; chưa chạy trên bản 1.0 hay tip z20 | VPN agent / rig |
| 6. Cài lần đầu trên máy thật (= A1) | THIẾT BỊ, cần the owner | chưa từng cài trên máy thật | KHANG |
| 6. Update từ bản cũ: hideInaptShelves OFF, ghi chú trong release notes | TEST (notes) + THIẾT BỊ | DocClaimsTest.unrelatedResultsSentenceIsNotBackwards pin notes nhắc hideInaptShelves; "Not tested on a phone" | KHANG (kiểm trên máy) |
| 6. Soak 48h: crash 0, restart 0, P1 mở 0 | CHƯA | chờ APK 1.0 | rig (2 ngày) |
| 7-A1. Cài cert qua Settings (kể cả Honor/MagicOS), Chrome stock chấp nhận | THIẾT BỊ, cần the owner | JVM: CaFromV12Test, CaConstraintsTest, CaFaultTest...; wizard trên máy thật chưa | KHANG |
| 7-A2. Lọc trong Chrome stock 19/20 lần | THIẾT BỊ, cần the owner | emulator Cromite 153 có rig A/B (TESTING.md); Chrome stock trên máy thật chưa | KHANG |
| 7-A3. Android 15+: foreground-service type, restart sau reboot ≤ 120 s | THIẾT BỊ, cần the owner | JVM: BootStartTest, ytf-BootAuditTest, ytf-WatchdogRestartTest; FGS type ghi "doc-based, not tested on a device" (TESTING.md:37) | KHANG |
| 7-A4. Pin và Doze qua đêm, đếm watchdog restart | THIẾT BỊ, cần the owner | JVM: DozeRearmTest, WatchdogIntervalTest; đo pin thật chưa | KHANG |
| 7-A5. Signed-in home feed, Shorts player, trang watch bị chặn | THIẾT BỊ, cần the owner | jsdom/JVM: SignedInJsonTest + signed-in 17 (TESTING.md); emulator bị bot check, chưa signed-in thật | KHANG |
| 7-A6. Always-on VPN + Block connections without VPN | THIẾT BỊ, cần the owner | JVM: AlwaysOnTest, LockdownEscapeTest, LockdownUxTest, ytf-LockdownNoteTest | KHANG |
| 7-A7. Update từ APK cũ giữ keywords/topics/cert/switches | THIẾT BỊ, cần the owner | JVM: UpgradeFromOldInstallTest, UpgradePathTest, UpgradeAndSkewTest; trên máy thật chưa | KHANG |
| 7 device-checks: Boot/update (BootReceiver, ReplaceReceiver) | THIẾT BỊ, cần the owner | JVM: BootConsentTest, BootFailTest, ytf-BootPlanTest; reboot thật chưa | KHANG |
| 7 device-checks: Reboot không unlock 2 phút (direct boot) | THIẾT BỊ, cần the owner | chỉ có kỳ vọng ghi trong checklist | KHANG |
| 7 device-checks: onRevoke khi app VPN khác chạy | THIẾT BỊ, cần the owner | JVM: RevokeWarnTest | KHANG |
| 7 device-checks: Live regions nói qua TalkBack (9 mục) | THIẾT BỊ, cần the owner | JVM: LiveRegionCoverageTest, StatusA11yTest, HomeA11yOrderTest (semantics); TalkBack nói thật chưa | KHANG |
| 7 device-checks: Telex tiếng Việt qua IME thật (Gboard/Unikey, 5 mục) | THIẾT BỊ, cần the owner | JVM: ImeVi3Test, ImeViVectorsTest, ImeViFuzzTest, ImeCommitTest...; checklist ghi rõ unit test không giả được IME composition | KHANG |
| 8. Sign + publish filter list (sau soak), verify cả 2 URL | CHƯA, cần the owner/owner | chỉ owner có key | KHANG hoặc filter-list owner |
| 9. GitHub release v1.0 + APK + sha256 + notes giữ mục "Not verified" | CHƯA | — | coordinator |
| 9. Báo the owner release (không đính kèm APK) | CHƯA, cần the owner nhận tin | — | coordinator → KHANG |
| 9. Tải APK đã publish, so sha256 | CHƯA | — | coordinator |
| 9. STATUS.md cập nhật APK/commit/sha256/filters | CHƯA | STATUS.md tồn tại, chưa có mục 1.0 | coordinator |
| 9. Rig canh 1h trên list đã publish: Home hiện version mới, không reject chữ ký | CHƯA | — | VPN agent / rig |

Tóm tắt khoảng trống lớn:
1. Section 2 chưa đạt trên bất kỳ tip RC nào: lap 23 (z19 71fb8318 + 652dcbf4) còn 40 đỏ / 3703 test; lap 24 trên z20 53e443c1 compile xanh, test đang chạy, chưa có kết quả - coordinator.
2. Mọi mục section 7 đều THIẾT BỊ và cần KHANG: máy thật chưa từng cài bản nào (A1..A7, live regions, Telex IME).
3. Soak 48h chỉ bắt đầu sau khi có APK ký.
4. Keystore + ký filters: chỉ KHANG / filter-list owner.
5. Còn 9 TBD trong mỗi bản RELEASE_NOTES phải điền trước khi đóng gói.
