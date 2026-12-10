# data-and-privacy-surface-audit

Nền: z20 (53e443c1eff268281dde1a11434ef99a5c7f0ab8). Pin: `tools/data-privacy-surface-test.js` (40 PASS, 7 mutation), bổ sung cho privacy-sweep-test.js và gap-privacy-test.js (host, Dbg, export, analytics, backup đã có sẵn ở đó). Kotlin không sửa: NOT COMPILED, NOT RUN.
Kết quả: không có lỗi mã chắc (không log URL/từ khóa, không quyền thừa). Một chỗ README thiếu đã được bổ sung: xem "Quyết định đã áp dụng".

## App ra mạng ở đâu (ngoài proxy chuyển tiếp)

| Đường | Máy chủ | Gửi gì | Nguồn |
|---|---|---|---|
| Tải filter list + chữ ký | raw.githubusercontent.com, cdn.jsdelivr.net | GET, không query string; header duy nhất app đặt: If-None-Match (ETag do chính máy chủ cấp) | FilterList.kt |
| Dự phòng | api.github.com (commit mới nhất), rồi jsdelivr theo SHA | GET, không query, không token | FilterSources.kt |
| DNS | 8.8.8.8, 1.1.1.1, rồi DNS của mạng | tên miền, không mã hóa (README đã nói) | YtVpnService.kt |
| Chuyển tiếp trình duyệt | site mà trình duyệt gọi | nội dung trình duyệt, không lưu | proxy |
| DoH | không có client; DohBlock chỉ chặn | | DohBlock.kt |
| Mở trình duyệt/Play | play.google.com chỉ qua Intent ACTION_VIEW | không socket của app | HomeScreen/SetupScreen |

Không có analytics, crash report, Authorization, Cookie, User-Agent đặt tay (pin).

## Log và thông báo

| Mục | Kết quả |
|---|---|
| Log nhắc host/SNI/IP:port/gói trình duyệt | chỉ qua Dbg (chỉ bản debug), đã pin ở gap-privacy-test.js |
| Log thô (Log.x) kèm Throwable | chỉ trong YtVpnService.kt (vòng đời dịch vụ, thông báo, alarm), không có trong proxy/ và inject/ (nơi exception có thể chứa host) |
| Log thô trong proxy/ và inject/ | chỉ 2 dòng Certs.kt: số đếm và tên class |
| Từ khóa, chủ đề, kênh trong log | không có (đã pin ở gap-privacy-test.js) |
| Thông báo (title/text/bigText) | chỉ từ getString(tài nguyên chuỗi); không SubText, Ticker, Toast |

## File trên máy

| Vị trí | Nội dung | Có từ khóa/lịch sử? |
|---|---|---|
| filesDir/datastore/ytfocus_prefs.preferences_pb | cài đặt, từ khóa, chủ đề | CÓ (đúng chỗ, riêng tư, loại khỏi backup) |
| filesDir/datastore/ytfocus_prefs.corrupt-<ms> (tối đa 3) | bản sao file bị hỏng | CÓ, nếu file hỏng chứa từ khóa (xem dưới) |
| filesDir/ca (key.der, cert.der) | CA riêng của máy | không |
| filesDir/filters/* | filter list đã ký, etag, mốc thời gian | không |
| cacheDir/filters-undo | bản filter list trước | không |
| SharedPreferences: watchdog, always-on, ngôn ngữ, cờ setup | cờ, đếm, ngôn ngữ | không (pin: các file đó không nhắc keyword/topic/channel) |
| Lịch sử xem, URL, tiêu đề video | không có file nào | không |

Ghi file chỉ ở FilterList.kt, Certs.kt, Settings.kt (pin). Backup: allowBackup=false và data_extraction_rules loại mọi domain khỏi cloud backup và device transfer.

## Quyền khai báo và dùng (9 quyền, mỗi quyền có nơi dùng trong code)

INTERNET (FilterList, ServerSocket), ACCESS_NETWORK_STATE (ConnectivityManager), FOREGROUND_SERVICE + 2 loại (systemExempted, specialUse), POST_NOTIFICATIONS (Notification.Builder), USE_EXACT_ALARM + SCHEDULE_EXACT_ALARM (maxSdk 32, canScheduleExactAlarms), RECEIVE_BOOT_COMPLETED. Không quyền thừa.

## So với README Privacy

Khớp: filter list, DNS, backup, log, không crash report, quyền. Đã pin thêm: "các yêu cầu không mang từ khóa, cài đặt hay id" đúng (chỉ If-None-Match, là ETag máy chủ cấp, giống nhau cho mọi người dùng cùng phiên bản list).

## Quyết định đã áp dụng

1. Bản sao corrupt: README Privacy (EN và VI, cùng dòng) nói thêm: khi tệp cài đặt hỏng, ứng dụng giữ tối đa 3 bản sao có thể chứa từ khóa. Không đổi mã. RED-first thật: pin README trong tools/data-privacy-surface-test.js chạy trước khi sửa README, FAIL 3 (2 README + file docs), sau khi sửa PASS 40. Số dòng README EN và VI không đổi (DocParityTest so từng dòng; chưa chạy Kotlin test, chỉ chạy các test JS tài liệu: gap-docs, gap-docs-final, gap-docs-final2, gap-privacy, doc_consistency, đều qua).
2. USE_EXACT_ALARM và Google Play: xem docs/EXACT_ALARM_PLAY_POLICY.md (có link nguồn). Tóm tắt: Play chỉ cho quyền này với app báo thức/hẹn giờ/lịch có thông báo sự kiện; watchdog VPN không thuộc hai ví dụ đó, nên trên Play là rủi ro bị từ chối (đọc theo văn bản chính sách, không phải quyết định của Google). Bản phát hành hiện là APK ký trực tiếp (RELEASING.md không có bước đưa lên Play), nên chính sách Play không áp dụng và quyền được cấp lúc cài trên Android 13+. Nếu lên Play: bỏ USE_EXACT_ALARM, giữ SCHEDULE_EXACT_ALARM bỏ giới hạn API 32 (mã đã có canScheduleExactAlarms, nghe đổi quyền, và dự phòng inexact). Chưa làm thay đổi đó.

## Chưa kiểm

Chạy thật; logcat của bản release trên máy thật; header thật Android thêm (User-Agent mặc định); có bản sao corrupt nào trên máy người dùng không.
