# Kiểm tra strings.xml tiếng Việt so với tiếng Anh

Chỉ đọc. Không chữ VI nào bị đổi. Cây: vi-strings-audit chồng lên fca4d569 (z20: e591c033). Máy dò là script đọc values/strings.xml và values-vi/strings.xml (172 chuỗi mỗi bên, 9 plurals mỗi bên). Chưa chạy gradle.

## Kết quả

| Kiểm tra | Kết quả |
|---|---|
| Key thiếu trong VI | không có |
| Key thừa trong VI | không có |
| Placeholder %s %d %1$d lệch (string) | không có |
| Placeholder lệch trong plurals | không có (9/9 khớp theo bộ placeholder) |
| Thẻ markup hoặc số \n lệch | không có |
| Chuỗi VI trùng EN chưa dịch | chỉ app_name, language_en, language_vi, topic_counts (chủ ý, StringsParityTest cho phép) |
| "app" thay vì "ứng dụng" (string và plurals) | không có (ViTerminologyTest cũng ghim) |
| "bấm" thay vì "chạm" | 1 chỗ, xem dưới |
| Nút hoặc dòng ngắn quá dài | không có chuỗi nào dài quá 1,5 lần EN khi EN <= 30 ký tự |

## Cần the owner xem

1. cert_admin_hint: "Nếu thiếu hoặc không bấm được “Cài đặt chứng chỉ”, ..." dùng "bấm" cho thao tác chạm màn hình. Quy ước là "Chạm": "không chạm được". docs/GUIDE.vi.md dòng 27 có cùng câu (đã đối chiếu: README ghi "không bấm được"). Nếu đổi chuỗi thì phải đổi docs/GUIDE.vi.md theo, vì DocTermsTest ghim hint của Cromite nhưng không ghim câu này; hai bên nên giống nhau.
2. Plurals tiếng Việt: topic_n_keywords, topic_n_channels, home_pages_filtered, minutes_ago, status_json_skipped có thêm item quantity="one" trong values-vi. Tiếng Việt chỉ dùng "other", nên item "one" không bao giờ được chọn. Vô hại. Gỡ hay giữ là việc dọn dẹp, không ảnh hưởng người dùng.
3. Các chuỗi VI dài nhất trong nhóm EN ngắn, để biết khi chữ cỡ 2.0: t_redirectHomeToSubs (29 ký tự, EN 26), setup_b3 (29, EN 26), t_hideInapt (26, EN 22), t_hideExplore (25), status_doh_blocked (25), t_showOnChannels (24), t_hideMoreFromYouTube (24). Các chuỗi này là nhãn công tắc hoặc dòng thân, có xuống dòng, không phải nút một dòng. Nút dài nhất: setup_allow_unrestricted "Cho phép không hạn chế" (22 ký tự, EN 18), alert_stopped_title (22, EN 22). Tôi chưa đối chiếu với LinesAtLargeFontTest (test có tham chiếu values-vi nhưng tôi không đọc ngưỡng của nó), nên không khẳng định chuỗi nào vượt hay không vượt ở cỡ chữ 2.0.
4. Chuỗi VI dài hơn EN nhiều nhất (chênh ký tự, EN <= 40): setup_b4 (+7), attn_data_saver (+7), blocks_group_comments (+6), setup_t4 (+6). Không vấn đề; liệt kê để biết.

## Guard test

StringsParityTest đã có: sameKeys, samePlaceholders (chỉ <string>), noEmptyValues, sameLineBreaksInStepLists, viIsActuallyTranslated. Thiếu: plurals. Thêm PluralsParityTest (3 test: cùng tên plural, cùng bộ placeholder cho từng plural, VI luôn có item "other" và không item rỗng). Theo đọc, cả 3 xanh trên cây này. Không thêm guard cho "bấm" vì sẽ đỏ ngay ở cert_admin_hint (chữ VI là của the owner).
