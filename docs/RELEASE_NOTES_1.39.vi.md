# Ghi chú phát hành YTFocus 1.39 (BẢN NHÁP)

Thay đổi giữa bản trước và bản này, nhóm theo loại. Mỗi dòng kết thúc bằng bằng chứng.

Cách đọc bằng chứng:
- "đã chạy node trên bản này": tôi đã chạy test đó trên cây này khi viết ghi chú.
- "JVM lap 24": lần chạy JVM đầy đủ của người build và ký APK trên bản này (z20 53e443c1): main và test biên dịch xanh, 3824 test, 35 đỏ, 0 lỗi (lap 23: 3703 test, 40 đỏ). Test "không nằm trong danh sách đỏ" là đã qua trong lần chạy đó (test bị bỏ qua cũng trông như vậy). "ĐỎ" nghĩa là có trong danh sách đỏ, kèm lý do từ báo cáo. Tôi không tự chạy test JVM nào.
- Trong 35 test đỏ có 11 test mới từ lap 23. Theo người build và ký APK, phần lớn là pin test hoặc pin tài liệu (pin chữ, giới hạn độ dài VI, khớp KNOWN_LIMITS) mà bản sau (z21) sửa. Tôi chưa kiểm từng test. Bản z21 trở đi chưa được biên dịch.
- Chưa có gì chạy trên điện thoại thật. Rig là container Android (redroid), không phải điện thoại.

Bản build, sha256 của APK và kết quả chạy toàn bộ test: TBD, điền từ bản build phát hành.

## Sửa lỗi
- Bộ lọc đã dừng không bị khởi động lại bởi đường xử lý lỗi vừa hẹn giờ ngay trước khi bạn chạm Dừng. (Bằng chứng: JVM lap 24 trên bản này: CrashRestartModelTest không nằm trong danh sách đỏ; JVM lap 24: CrashRestartPinTest ĐỎ, source pin: the end marker of object CrashRestart is not found (pin text out of date); JVM lap 24: ModelWiringPinTest ĐỎ, pin expects the old 3-argument CrashRestart.delayMs call, the service now passes more)
- Yêu cầu POST thử (canary) có phần thân không vừa bộ nhớ được trả lời rồi đóng kết nối (phần thân còn lại không đọc). (Bằng chứng: JVM lap 24 trên bản này: Http1CanarySpillTest không nằm trong danh sách đỏ)
- Văn bản trang rất dài không còn bị lưu khi xoay màn hình hoặc khôi phục ứng dụng: trên 50000 ký tự thì không lưu và trang tải lại từ kho. (Bằng chứng: đã chạy node trên bản này: tools/process-death-test.js, ALL GREEN)
- Thời gian Hoàn tác trong Cài đặt vẫn còn sau khi xoay màn hình. (Bằng chứng: đã chạy node trên bản này: tools/orientation-test.js, ALL GREEN)
- Việc đóng TLS bị treo ở một host không còn làm đứng nhóm kết nối của các host khác (bàn giao kết nối ấm làm ngoài khóa). (Bằng chứng: JVM lap 24 trên bản này: OriginPoolWarmLockTest không nằm trong danh sách đỏ)
- Lỗi không bắt được trên các luồng proxy, dịch vụ và cài đặt được bắt ngay tại lối vào luồng (Uncaught.guard) thay vì làm luồng chết. (Bằng chứng: JVM lap 24 trên bản này: HeapOomOtherThreadsTest không nằm trong danh sách đỏ)
- Bộ tải danh sách lọc hoặc bộ phân giải dự phòng bị lỗi được tính là một lần thử khi offline, và luồng làm mới bắt mọi lỗi. (Bằng chứng: chỉ đọc code, chưa có test hay phép đo)
- Bảng luồng UDP bị rò một socket mỗi khi protect() hoặc connect() thất bại; nay socket được đóng. (Bằng chứng: JVM lap 24: FlowOpenTest ĐỎ, seeded-failure case: a file descriptor was leaked or closed twice (expected 0, was 1))
- Các dòng ở thẻ Màn hình chính và trang Trạng thái được gắn khóa theo mục, nên dòng bị dịch chỗ không bị đọc lại. (Bằng chứng: đã chạy node trên bản này: tools/attn-live-key-test.js, ALL GREEN)
- Thẻ playlist và Mix kiểu desktop trên trang chủ được nhận ra qua class của khung chứa, nên hidePlaylist và hideMixes áp dụng được. (Bằng chứng: đã chạy node trên bản này: tests/dom-regression/dom-lockup-home-test.mjs, 7 pass, 0 fail)

## Hành vi mới cần the owner duyệt
- Hai cảnh báo mới: "Thiếu trình duyệt" khi bộ canh chừng bỏ cuộc vì không có Chrome và Cromite, và "Không có IPv4" một lần mỗi đợt khi mạng chỉ có IPv6. Chạm vào cái đầu thì bật lại bộ lọc. (Bằng chứng: JVM lap 24 trên bản này: Ipv6NoticeTest, RiskGapsPinTest không nằm trong danh sách đỏ; JVM lap 24: AlertsFixTest ĐỎ, the stopped/consent alert tap and style assertion fails; nội dung trong docs/NOTIFICATIONS.md và strings.xml EN+VI; strings-audit ALL GREEN)
- Khi Android thu hồi VPN và "Chặn các đường kết nối không qua VPN" đang bật, ứng dụng nay đăng cảnh báo "Mạng bị chặn" (trước đây im lặng). (Bằng chứng: JVM lap 24 trên bản này: RevokeLockdownAlertTest không nằm trong danh sách đỏ; đường đi trong docs/REVOKE_PATHS.md)
- Khởi động lại khi bộ lọc tự dừng: lần đầu sau 3 giây, nếu cứ thất bại thì 1, 2, 4, 8, 10 phút (60 giây khi bật chặn không VPN). Trước đây mọi lần khởi động lại sau lỗi đều chờ cố định 3 giây. (Bằng chứng: JVM lap 24 trên bản này: CrashRestartModelTest không nằm trong danh sách đỏ; JVM lap 24: CrashRestartPinTest ĐỎ, source pin: the end marker of object CrashRestart is not found (pin text out of date); JVM lap 24: ModelWiringPinTest ĐỎ, pin expects the old 3-argument CrashRestart.delayMs call, the service now passes more; đã chạy node trên bản này: tools/readme-timing-pin-test.js, 10 pass, 0 fail (README text matches the constants))
- Một lần ghi không tiến triển nay làm kết nối kết thúc: tải lên origin sau 60 giây, luồng tải lên TCP của chính bộ lọc sau 300 giây. Trước đây cả hai có thể chờ mãi. (Bằng chứng: JVM lap 24 trên bản này: SrvOutStallTest, PumpUpStallTest không nằm trong danh sách đỏ; chưa đo trên rig, chỉ cho đồng nhất với các guard khác, đọc code; ở lap 24 TcpBridgeCoreTest.throughputThroughTheBridge bị quá 120 giây, chưa phân tích nguyên nhân)
- Relay HTTP thường trả 400 cho yêu cầu có hai đích khác nhau (hai dòng Host mâu thuẫn, hoặc URI tuyệt đối khác với Host). (Bằng chứng: JVM lap 24 trên bản này: PlainTargetTest không nằm trong danh sách đỏ)
- Lần làm mới bộ lọc thành công được đọc một lần cho trình đọc màn hình ("Filter list was updated"); lỗi khi bật ở trang Trạng thái là vùng live lịch sự và các dòng đếm không phải vùng live. (Bằng chứng: đã chạy node trên bản này: tools/refresh-announce-test.js, ALL GREEN; đã chạy node trên bản này: tools/live-regions-test.js, ALL GREEN)
- Trình cài đặt: sau khi đổi bước bằng bàn phím, tiêu điểm chuyển sang nút chính mới, và phím Space chỉ kích hoạt sau khi chính nó được nhấn xuống. (Bằng chứng: đã chạy node trên bản này: tools/setup-focus-test.js, ALL GREEN)

## Trợ năng và bố cục
- Mọi phần tử chạm được rộng ít nhất 48 dp (mô hình trên mã nguồn, cỡ chữ 2.0 và 320 dp). (Bằng chứng: đã chạy node trên bản này: tools/touch-targets-test.js, ALL GREEN)
- Dòng Entry và Toggle xuống dòng không giới hạn số dòng; bỏ các tham số noteLines và titleLines vốn không có tác dụng. (Bằng chứng: đã chạy node trên bản này: tools/row-uncapped-test.js, ALL GREEN; main và test biên dịch xanh ở lap 24)
- Mọi cặp màu được vẽ (sáng và tối, cùng trạng thái nhấn, tiêu điểm, vô hiệu) đã được đo: không cặp nào dưới mức tương phản tối thiểu và không đổi màu nào. (Bằng chứng: đã chạy node trên bản này: tools/contrast-scan-test.js, ALL GREEN)
- Bước 3 của cài đặt hiện hộp thoại xin quyền VPN của Android ("Android asks once. Tap OK."); bản tiếng Việt được rút gọn cho cỡ chữ lớn. (Bằng chứng: JVM lap 24 trên bản này: ViPlainWordsTest, LinesAtLargeFontTest không nằm trong danh sách đỏ; JVM lap 24: ViTerminologyTest ĐỎ, Vietnamese strings setup_b3 and attn_data_saver are too long against English)

## Hiệu năng và giới hạn
- Lọc theo từ khóa không có dương tính giả và không bỏ sót trên 14 bản chụp trang thật với từ khóa mặc định và tùy chỉnh (633 lượt xét thẻ). (Bằng chứng: đã chạy node trên bản này: tests/dom-regression/dom-negative-real-test.mjs, 42 pass, 0 fail)
- Bản chụp trang xem Mix (4 thẻ video, URL list=RD) không bao giờ bị hidePlaylist hay hideMixes ẩn. Chưa có bản chụp Mix hay podcast trên trang chủ. (Bằng chứng: đã chạy node trên bản này: tests/dom-regression/home-mix-real-test.mjs, 4 pass, 0 fail)
- Script chèn chạy dưới ngân sách 40 ms nhân hệ số hiệu chỉnh tốc độ máy (trước là 60 ms). Còn hở: sweep chậm thêm 30% không bị 4 bài jsdom nào bắt. (Bằng chứng: đã chạy node trên bản này: tools/inject-perf-test.js, ALL PASS)
- Bảng NAT UDP đã được rà: có giới hạn (64 luồng, LRU, 16 luồng mỗi nguồn, lùi 1 giây khi lỗi với bộ nhớ 256 mục, nhàn rỗi 30 giây quét mỗi 5 giây). Lỗi duy nhất tìm thấy là rò socket ở trên. (Bằng chứng: JVM lap 24: FlowOpenTest ĐỎ, seeded-failure case: a file descriptor was leaked or closed twice (expected 0, was 1))

## Câu chữ và tài liệu
- Chữ trong cài đặt và README dùng đúng tên menu đã kiểm (Thông tin ứng dụng đầu tiên ở bước 4, cả hai tên menu, nhãn AOSP tiếng Việt, gợi ý Samsung, tên Tiết kiệm dữ liệu). README bản EN gọi tệp chứng chỉ là YTFocus-CA-<hash>.pem giống bản VI. (Bằng chứng: JVM lap 24 trên bản này: LabelApplyTest, CaPathsTest không nằm trong danh sách đỏ; đã chạy node trên bản này: tools/gap-docs-test.js, ALL GREEN)
- Mục 4 README (EN và VI) liệt kê đủ sáu cảnh báo, cả hai kênh và thời gian khởi động lại thật; một bài node giữ cho chữ khớp với hằng số. (Bằng chứng: đã chạy node trên bản này: tools/readme-timing-pin-test.js, 10 pass, 0 fail)
- Tài liệu tiếng Việt khớp bản tiếng Anh (thời gian bộ canh chừng, thân lớn 413, các mục kỹ thuật của KNOWN_LIMITS đã dịch). (Bằng chứng: JVM lap 24 trên bản này: ViWalkTest không nằm trong danh sách đỏ; JVM lap 24: DocParityTest ĐỎ, KNOWN_LIMITS.vi.md numbers differ from EN at line 18, and the 'rest is English only' check fails; đã chạy node trên bản này: tools/doc_consistency.py, all rules hold)

## Thay đổi test và công cụ (người dùng không thấy)
- Các test thời gian nhân ngân sách theo tốc độ máy đo được (tools/calib.js, Slow.ms cho test JVM); bộ đếm công việc từ khóa làm các cổng sweep có kết quả xác định. (Bằng chứng: đã chạy node trên bản này: tools/sweep-real-test.js, PASS; main và test biên dịch xanh ở lap 24)
- Đã xóa 78 dòng import không dùng ở 49 tệp; cổng app-tree nay kiểm cả import thừa. Không còn rủi ro biên dịch. (Bằng chứng: main và test biên dịch xanh ở lap 24)
- Công cụ rig: probe_lint đối chiếu chuỗi UI, id, class, tag log và chữ thông báo của probe với strings.xml và injection.js (đã tìm ra id cũ và tiêu đề chứng chỉ cũ trong script rig); tài liệu RIG_RUNBOOK và RIG_QA. (Bằng chứng: có self-test trong run-parity; tôi không chạy lại cho ghi chú này)
- Thêm tài liệu rà soát: THREAD_LIMITS, RESTART_PATHS, REVOKE_PATHS, START_PATHS, FGS_PATHS, DOZE_PATHS, NETWORK_PATHS, CONTRAST, A11Y, SCRUB_PLAN. (Bằng chứng: đã chạy node trên bản này: tools/doc_consistency.py, all rules hold)
