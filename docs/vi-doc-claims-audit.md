# Đối chiếu các khẳng định kỹ thuật trong tài liệu tiếng Việt

Cây: vi-doc-claims chồng lên vi-largefont 48e4ca07 (z20: fca5ae8f), đối chiếu với code và strings.xml cùng cây (z11 cộng các nhánh VI). Chưa chạy gradle: kết quả là đọc bằng script, không phải kết quả test.

## Đã sửa (tên hoặc chuỗi trích sai, không đổi văn phong)

| File:dòng | Trước | Sau | Nguồn |
|---|---|---|---|
| docs/GUIDE.vi.md:91 | "Phát hiện proxy Wi-Fi: YouTube chưa được lọc" | "...YouTube không được lọc" | values-vi attn_proxy |
| docs/GUIDE.vi.md:115 | thông báo "không đặt được báo thức" | thông báo "Tự bật lại đang tắt" | values-vi alert_noalarm_title |
| RELEASE_NOTES_1.0.vi.md:35 | nút "Get Chrome" | nút "Tải Chrome" | values-vi browser_get (docs/GUIDE.vi.md:80 đã dùng đúng) |
| RELEASE_NOTES_1.0.vi.md:31 | "Chặn kết nối khi không có VPN" | "Chặn các đường kết nối không qua VPN" | cùng tên như docs/GUIDE.vi.md:115 và RELEASE_NOTES dòng 16 |
| RC_CHECKLIST.vi.md:36 | "Ẩn shelf không phù hợp" | "Ẩn mục gợi ý khi tìm" | values-vi t_hideInaptShelves (docs/GUIDE.vi.md:15 cùng nhãn) |
| RC_CHECKLIST.vi.md:45, 64 | "Block connections without VPN" | "Chặn các đường kết nối không qua VPN" | như trên |
| RC_CHECKLIST.vi.md:62 | "VPN permission denied" | "Quyền VPN bị từ chối" | vpn_denied |
| RC_CHECKLIST.vi.md:56 | "filter stopped" | "Bộ lọc YTFocus đã dừng" | alert_stopped_title |
| RC_CHECKLIST.vi.md:44 | "Video unavailable" | "Video không khả dụng" | injection.js:817, 638 (trang giả khi vi) |

Guard mới: DocViUiQuotesTest (6 chuỗi phải là đúng chữ values-vi, và 8 chuỗi sai cũ không được quay lại).

## Đã đối chiếu và đúng

Mọi chuỗi trong dấu ngoặc kép ở ba file VI khác với các chuỗi trên đều khớp một chuỗi values-vi (hoặc là tên tiêu đề của RELEASING.md, tên cài đặt Android, tên gói, ví dụ từ khóa). Số liệu: docs/GUIDE.vi.md và docs/GUIDE.md cùng số (29 công tắc, 21 bật sẵn, 128/64/256, 8 và 32, 64 luồng UDP, 6 và 4 MiB, 16 MiB, 2000 và 100, chủ đề thứ 101); chỉ khác dấu phân cách (20.000 và 20,000). RELEASE_NOTES_1.0.vi.md và bản EN có đúng cùng tập số. Đường dẫn trong backtick và docs/..., tools/... đều tồn tại (một cảnh báo giả: "filters/main/filters.json" là một đoạn URL, không phải đường dẫn).

## Chưa sửa, cần quyết định

1. "Step N of 4" (RC_CHECKLIST.md:73, RC_CHECKLIST.vi.md:65, docs/device-checks.md:273) nói TalkBack đọc "Step N of 4" khi sang bước mới. Trong code KHÔNG có chuỗi hay semantics nào đọc nó: SetupScreen.kt:220-224 chỉ có testTag("wizard_progress") và một liveRegion cho thân bước; không có stateDescription, contentDescription hay string "Step"/"Bước". Chỉ có một comment ở dòng 224 nói vậy. Hai hướng: (a) thêm stateDescription (cần chữ mới trong strings.xml, EN và VI, là việc của the owner); (b) sửa ba file docs thành "thân bước tiếp theo được đọc" và sửa DocClaimsTest.numbersMatchCode (đang ghim "Step N of 4"). Cho đến khi quyết, bước kiểm này sẽ FAIL trên điện thoại thật.
2. RC_CHECKLIST.vi.md chưa được đồng bộ sau khi bản EN được viết lại (rc-checklist-final 62e36f7e (z20: efe4cc9a) và rc-checklist-merge dcfb4fda (z20: 1f32f79d)): EN 101 dòng, đề mục đánh số 1 đến 9 theo thứ tự Freeze, Tests, Version, Filter list (kiểm trước, đăng sau), Build, Install, Phone checks, Publish filter list, Publish APK, If a step fails; VI 88 dòng, đánh số 0 đến 9 theo thứ tự Cổng, Version, Filter list, Build, Ký, Cài trên máy sạch, ... Cụ thể VI dòng 29 và 31 còn nói apksigner và aapt "tác giả chưa chạy"; EN đã ghi là đã chạy trên cùng APK và chỉ đường dẫn thật trên rig-a (/work/ytf/build/android-sdk/build-tools/...). Các số chỉ có ở EN: đường dẫn build-tools 36.0.0 và 35.0.0, "256". Cần một lượt dịch lại bản VI theo bản EN: đó là văn xuôi của the owner, nên chưa làm.

## Resolved (Main decisions, vi-checklist-sync)
1. "Step N of 4": no code speaks it. RC_CHECKLIST.md:73 and docs/device-checks.md:273 now say the next step text is spoken (live region) and the progress bar has no spoken label; DocClaimsTest.numbersMatchCode now guards that no doc claims it and SetupScreen has no such string. The SetupScreen.kt:224 comment was wrong and is corrected (comment only). No new strings.
2. RC_CHECKLIST.vi.md re-translated from the current EN checklist: same 101 lines, same sections 1-9 plus the failure section, same code spans and numbers, apksigner/aapt paths and the 2026-12-08 try included.

## docs-vi-deleted
- RC_CHECKLIST.vi.md:75 "Đã xóa: <tên>" -> "Đã xóa <tên>" (topic_deleted vi = "Đã xóa %1\$s").
- docs/GUIDE.md:41 and docs/GUIDE.vi.md:41: Home note order was wrong. HomeAttention.kt: tier 1 = certificate missing, not trusted, network blocked (an expired certificate counts as tier 1, attnTier); tier 2 in declaration order = no page filtered, layout changed, certificate expiring, battery, Data Saver, Private DNS, notifications off, Wi-Fi proxy. The docs had "certificate expiring or expired" after notifications off. Fixed. Status page order (ECH, filter list, pages filtered, pages without filtering, Secure DNS blocked, filtering skipped) already matched.
- Verified by reading: filter-list check runs on every app open (MainActivity force = true), otherwise at most every 24 h (FilterUpdater.INTERVAL_MS) and 1 h after a failed or rejected try (OFFLINE_RETRY_MS, FilterList.kt:501, 538, 554, 556, 655). docs/GUIDE.md:155 is right.
- New tests: DocViStringsTest (every quoted Vietnamese phrase is a values-vi string, 6 listed exceptions; Đã xóa note; injection.js has the page text), DocHomeOrderTest.
