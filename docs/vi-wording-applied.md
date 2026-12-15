# Đã áp dụng từ docs/vi-wording-proposals.md (vi-wording-apply)

Chỉ đổi từ thay thế, không đổi nghĩa, không thêm hay sửa chuỗi trong strings.xml. Số mục theo docs/vi-wording-proposals.md. Mục A5 đã làm ở vi-doc-claims; A3 (chữ "app") đã làm ở vi-app-sweep cùng regex của DocTermsTest.

## Đã đổi

| Mục | File | Trước | Sau | Số chỗ |
|---|---|---|---|---|
| #4 | docs/GUIDE.vi.md | (bấm vào mở cài đặt thông báo) | (chạm để mở cài đặt thông báo) | 1 |
| #14 | docs/GUIDE.vi.md | không bấm được | không chạm được | 1 |
| #12 | docs/GUIDE.vi.md | bộ canh chừng sẽ khởi động lại | watchdog (bộ canh chừng) sẽ khởi động lại | 1 |
| #12 | docs/GUIDE.vi.md | của bộ canh chừng. | của watchdog. | 1 |
| #12 | docs/GUIDE.vi.md | bật lại bộ canh chừng. | bật lại watchdog. | 1 |
| #12 | docs/GUIDE.vi.md | dịch vụ, bộ canh chừng, số liệu | dịch vụ, watchdog, số liệu | 1 |
| #12 | docs/GUIDE.vi.md | (bộ canh chừng) và | (watchdog) và | 1 |
| #13 | docs/GUIDE.vi.md | **Filter list.** | **Danh sách lọc (filter list).** | 1 |
| #7 | docs/GUIDE.vi.md | Game và Drama và câu view (Ẩn) | Game, Drama và câu view (Ẩn) | 1 |
| #9 | docs/GUIDE.vi.md | ngân sách bộ nhớ | hạn mức bộ nhớ | 2 |
| #9 | docs/RELEASE_NOTES_1.0.vi.md | ngân sách bộ nhớ | hạn mức bộ nhớ | 1 |
| #11 | docs/RELEASE_NOTES_1.0.vi.md | Sau 3 lần kết nối an toàn thất bại | Sau 3 lần bắt tay TLS thất bại | 2 |
| #10 | docs/RELEASE_NOTES_1.0.vi.md | nêu tên lớp của chúng | nêu tên class CSS của chúng | 1 |
| #15 | docs/RC_CHECKLIST.vi.md | Cài chứng chỉ qua Settings, | Cài chứng chỉ qua Cài đặt, | 1 |
| #15 | docs/RC_CHECKLIST.vi.md | A5 Home feed đã đăng nhập, trình phát Shorts, trang watch bị chặn | A5 Trang chủ khi đã đăng nhập, trình phát Shorts, trang xem video bị chặn | 1 |

## Cố ý chưa đổi (đổi cấu trúc câu, không phải thay từ: để the owner quyết)

- A1 RELEASE_NOTES_1.0.vi.md exact alarm (tách hai ý), A2 bỏ câu lặp dòng 15, B6 docs/GUIDE.vi.md tách câu biến thể Unicode, B8 tách câu 200 ký tự.

- Giữ: "bấm" cho phím và nút hệ thống (Space, Back, `bấm space` trong kiểm Telex) theo mục C14; "Settings" trong các đường dẫn menu tiếng Anh (Settings > Security ...), vì đó là tên menu trên máy tiếng Anh; C12 chọn "watchdog" theo quy ước giữ thuật ngữ tiếng Anh, lần đầu ghi kèm "(bộ canh chừng)".

Test: DocViWordingTest ghim các thay đổi trên (không còn "bộ canh chừng" ngoài lần định nghĩa đầu, "bấm vào", "không bấm được", "ngân sách", "kết nối an toàn", "tên lớp", "Game và Drama").
