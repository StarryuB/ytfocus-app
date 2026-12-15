# Chữ mà TalkBack đọc (EN và VI)

Chỉ thêm tài liệu và một test ghim. Không đổi chữ nào. Cây: a11y-talkback-text trên z15 6eade2d1. Chưa chạy gradle và chưa nghe TalkBack thật trên máy: cột "TalkBack đọc" là dự đoán từ cách Compose và TalkBack xử lý ký tự, không phải kết quả đã nghe.

## Cái gì được đọc

- Live region (Polite): các dòng trạng thái và ghi chú trong CertScreen, HomeScreen, SetupScreen, TopicsUi (thẻ "Đã xóa"), SettingsScreen (thẻ hoàn tác). Chữ đọc là chính chuỗi hiện trên màn hình.
- stateDescription: Toggle bị bỏ qua đọc t_ignored_reason; Entry đọc state (Installed, Needs attention, Checking, Added, Add, expanded, collapsed).
- contentDescription: Toggle của chủ đề đọc topic_on_named ("Turn on topic %1$s" / "Bật chủ đề %1$s") thay cho chữ gộp.
- Ký tự trang trí không được đọc: Entry lọc giá trị chỉ còn chữ và số (›, ✓, +, !, … bị bỏ, trạng thái đọc qua state hoặc vai radio), dấu "!" ở dòng trạng thái bị xóa semantics, ảnh dấu tích có contentDescription null.

## Đã kiểm và ghim bằng test (A11yTalkBackTextTest)

| Kiểm | Kết quả hiện tại |
|---|---|
| Không chuỗi EN/VI nào có "->", mũi tên, "…" hay "..." | 0 chuỗi |
| Dấu "/" chỉ có trong cert_cromite_hint (chrome://flags), EN và VI giống nhau | đúng |
| Không có số dính liền chữ (sau khi bỏ %d, %s và "\n") | 0 chuỗi |
| Mọi Entry có giá trị chỉ là ký hiệu (✓ + ! …) có state hoặc vai radio, trừ hàng "Thêm chủ đề" (tiêu đề đã nói "Add topic") | 9 chỗ, đều đạt |

## Chuỗi đổi chữ người dùng thấy: chỉ liệt kê, chưa sửa

TalkBack đọc: dự đoán, chưa nghe. Quyết định chữ là của the owner.

| Chuỗi | TalkBack đọc (dự đoán) | Đề xuất |
|---|---|---|
| cert_cromite_hint (EN, VI) | "chrome://flags" đọc từng ký hiệu: "chrome hai chấm gạch chéo gạch chéo flags" | Giữ nguyên nếu người dùng cần gõ địa chỉ này; không có cách nói gọn hơn mà vẫn chính xác |
| keywords_hint (placeholder), keywords_help, topic_syntax_hint, kw_warn_* | "=", "^", "!" có thể đọc là "bằng/equals", "caret", "chấm than" hoặc bị bỏ, tùy mức đọc dấu của người dùng | Thêm một câu chữ cạnh ví dụ, ví dụ "dấu bằng", "dấu mũ", "dấu chấm than" (cần quyết định chữ) |
| setup_cert_steps, setup_cert_steps_14, ca_steps_honor (EN, VI) | Các bước ngăn bằng xuống dòng; có thể đọc liền một mạch. "&" đọc "and/và". Tên tệp YTFocus-CA-<hash>.pem đọc từng ký tự và "dot pem" | Giữ; nếu muốn dễ nghe hơn, tách mỗi bước thành một dòng riêng có chấm hết câu |
| status_ech (EN, VI) | "ECH" đọc thành chữ hoặc "ech" | Viết "Encrypted Client Hello (ECH)" một lần, hoặc thôi nhắc ECH ở dòng trạng thái |
| status_doh_blocked, status_doh_hint, home_private_dns_strict | "DoH" không có trong chuỗi, còn "DNS" và "VPN" đọc từng chữ (chấp nhận được) | Không cần đổi |
| cert_expires (cả hai ngôn ngữ) | Ngày lấy từ DateFormat.MEDIUM, VI ra dạng "8 thg 12, 2026": "thg" là viết tắt, TTS có thể đánh vần | Dùng DateFormat.LONG ("8 tháng 12, 2026") nếu muốn tránh viết tắt. Đây là đổi code, không đổi chuỗi |
| kw_warn_glued_bang, kw_warn_exclusion_only (EN) | "e.g." đọc "e g" hoặc "for example" tùy giọng | Đổi "e.g." thành "for example" |
| setup_b3 | "OK" đọc "ô kê", chấp nhận được | Không cần đổi |

## Đã thấy ổn

Số nhiều (%d day/days, %d phút trước) đọc đúng; "Only: %1$d" và "Chỉ hiện: %1$d" đọc cả chữ và số vì bộ lọc giữ chữ có dấu; trạng thái trong Entry (19, Off, English, Installed) đọc đúng thứ tự tiêu đề rồi giá trị.
