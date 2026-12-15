# strings-xml-audit

Nền: z20 (53e443c1eff268281dde1a11434ef99a5c7f0ab8). Pin: `tools/strings-xml-audit-test.js` (19 PASS, 5 mutation). Chỉ đọc file, không chạy app. Không có lỗi chắc nên không RED-first.

Phạm vi: `values/strings.xml` (195 mục) và `values-vi/strings.xml` (191 mục), gồm string, plurals, string-array. Chỉ có 2 file strings (không có ngôn ngữ khác).

| Kiểm | Kết quả |
|---|---|
| Khóa trùng | không |
| Thiếu bản dịch | không. 4 mục chỉ có ở EN: dạng "one" của 4 plurals (home_cert_expiring, attn_cert_expiring, status_n_more, status_ech); tiếng Việt chỉ có "other", và VI đều có "other" cho 4 plurals đó |
| Khóa chỉ có ở VI | không |
| Không dùng | không (mọi tên được tham chiếu từ mã hoặc XML) |
| %s/%d khớp EN và VI | khớp mọi khóa chung (cùng tập placeholder, kể cả dạng %1$d) |
| Placeholder lẫn kiểu hoặc hai placeholder thường | không |
| Ký tự lạ (điều khiển, NBSP, zero-width, thay thế, hai dấu cách, dấu cách đầu/cuối, nháy đơn chưa escape, & trần) | không |
| Không phải ASCII trong EN | chỉ language_vi và topic_syntax_hint (chữ Việt có chủ đích) |
| Nháy cong “ ” | không có trong EN; 10 chuỗi VI dùng (cùng kiểu docs/GUIDE.md), không phải lỗi |
| VI giống hệt EN | chỉ app_name và language_en (đúng ý) |
| Giá trị EN trùng nhau | cert_title và setup_cert ("Certificate"), vpn_try_again và retry_action ("Try again"), và hai dạng của status_n_more: trùng chữ, không phải lỗi (chưa xét từng chỗ dùng) |

Chưa kiểm: nghĩa và chất lượng bản dịch (chỉ kiểm cấu trúc), hiển thị trên máy, độ dài chuỗi trên màn hình nhỏ ngoài phần thông báo (đã có lane khác), chuỗi trong tài liệu so với strings.xml ngoài NOTIFICATIONS.md (đã có lane riêng).
