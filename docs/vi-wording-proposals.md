# Đề xuất sửa lời tiếng Việt

> Một phần đã áp dụng: xem docs/vi-wording-applied.md. Số dòng và cột "Hiện tại" bên dưới là của lúc viết (lịch sử).

Đây là đề xuất để the owner quyết. Không câu nào dưới đây đã được sửa trong docs/GUIDE.vi.md, docs/RELEASE_NOTES_1.0.vi.md hay docs/RC_CHECKLIST.vi.md. Quy ước giữ nguyên: thuật ngữ kỹ thuật giữ tiếng Anh (exact alarm, watchdog, proxy, relay, SNI, filter list), "Chạm" thay "Bấm" cho thao tác trên màn hình, "ứng dụng" thay "app" trong văn xuôi.

Số dòng theo cây doc-red-fix 5db2fdfe (z20: dc7eb064). Cột "Test ghim" nói câu nào có test đọc nguyên văn, để biết sửa thì phải sửa test theo.

## A. Đáng sửa nhất

| # | Vị trí | Hiện tại | Vấn đề | Đề xuất |
|---|---|---|---|---|
| 1 | RELEASE_NOTES_1.0.vi.md:40 | Ứng dụng giữ một exact alarm mỗi 60 giây để tự khởi động lại, loại này bị Google Play hạn chế. | "giữ" dịch máy từ "holds"; hai ý dính vào nhau | YTFocus đặt một exact alarm mỗi 60 giây để tự khởi động lại. Google Play hạn chế loại báo thức này, nên bản này chỉ để sideload. |
| 2 | RELEASE_NOTES_1.0.vi.md:49 | ...bộ lọc để YouTube đi qua không lọc trong 5 phút và màn hình chính hiện "Trình duyệt chưa tin. Chạm để sửa." | Câu thứ hai lặp nguyên dòng 15; "để ... đi qua không lọc" khó đọc | Bỏ câu thứ hai (đã có ở dòng 15), hoặc đổi thành: ...bộ lọc cho YouTube đi qua mà không lọc trong 5 phút. |
| 3 | docs/GUIDE.vi.md (12 chỗ: 31, 32 hai lần, 35, 43, 77, 101, 109, 111, 132, 153, 164) | "...proxy trong app.", "...để Android không tắt app.", "...gỡ app." | Vẫn còn chữ "app" trong văn xuôi. DocTermsTest.viProseSaysUngDungNotApp không bắt được vì regex bỏ qua "app" đứng trước dấu chấm | Thay bằng "ứng dụng". Nếu đồng ý, sửa luôn regex test thành (?![/\w-]) bỏ chữ "." khỏi lookahead (cần lọc lại các "app.xyz" trong backtick, đã được loại trừ vì nằm trong `...`). |
| 4 | docs/GUIDE.vi.md:41 | thông báo đang tắt (bấm vào mở cài đặt thông báo) | "Bấm" trái quy ước "Chạm" | thông báo đang tắt (chạm để mở cài đặt thông báo) |
| 5 | RC_CHECKLIST.vi.md:56, 62, 65 | cảnh báo "filter stopped"; ghi chú "VPN permission denied"; "Step N of 4" | Đây là chữ trên giao diện, mà giao diện tiếng Việt hiện chữ Việt (values-vi: alert_stopped_title = "Bộ lọc YTFocus đã dừng", vpn_denied = "Quyền VPN bị từ chối"). Người kiểm bằng giao diện tiếng Việt sẽ không thấy chữ tiếng Anh | cảnh báo "Bộ lọc YTFocus đã dừng"; ghi chú "Quyền VPN bị từ chối"; với "Step N of 4" lấy đúng chuỗi trong values-vi (chưa tra key, cần tra trước khi sửa) |

## B. Nặng hoặc dài, nên tách câu

| # | Vị trí | Hiện tại (rút gọn) | Đề xuất |
|---|---|---|---|
| 6 | docs/GUIDE.vi.md:55 | Biến thể độ rộng và kiểu chữ (chữ toàn chiều rộng, chữ trong vòng tròn hoặc in đậm toán học, chữ ghép) cũng được gộp, đ tính là d, ß là ss, ς cuối từ là σ, và ký tự định dạng vô hình bị bỏ. | Các biến thể Unicode cũng được gộp: chữ toàn chiều rộng, chữ trong vòng tròn, chữ in đậm kiểu toán học, chữ ghép. Ngoài ra đ tính là d, ß là ss, ς cuối từ là σ, và ký tự định dạng vô hình bị bỏ. |
| 7 | docs/GUIDE.vi.md:17 | Game và Drama và câu view (Ẩn) | Game, Drama và câu view (Ẩn) (hai chữ "và" liền nhau, nghe như một mục) |
| 8 | docs/GUIDE.vi.md:97 | ...mỗi mục 200 ký tự (dữ liệu dài hơn bị cắt khi đọc, và sửa danh sách chủ đề sẽ ghi bản đã cắt trở lại). | ...mỗi mục 200 ký tự. Dữ liệu dài hơn bị cắt khi đọc; nếu bạn sửa danh sách chủ đề, bản đã cắt được ghi lại. |
| 9 | RELEASE_NOTES_1.0.vi.md:44 | ...hết ngân sách bộ nhớ, hoặc có dữ liệu bộ lọc không sửa được | ...vượt hạn mức bộ nhớ, hoặc có dữ liệu mà bộ lọc không sửa được ("ngân sách" là dịch từ "budget"; docs/GUIDE.vi.md:99 và :103 cùng chữ) |
| 10 | RELEASE_NOTES_1.0.vi.md:47 | Tám công tắc không có test nào nêu tên lớp của chúng | Tám công tắc chưa có test nào nhắc đến class CSS của chúng ("lớp" dễ hiểu thành lớp học hoặc tầng) |
| 11 | RELEASE_NOTES_1.0.vi.md:15 | Sau 3 lần kết nối an toàn thất bại | Sau 3 lần bắt tay TLS thất bại ("kết nối an toàn" là cách gọi chung, docs/GUIDE.vi.md dùng "bắt tay TLS" ở dòng 136) |

## C. Thuật ngữ không nhất quán

| # | Vị trí | Hiện tại | Đề xuất |
|---|---|---|---|
| 12 | docs/GUIDE.vi.md:32, 107, 113 và RELEASE_NOTES_1.0.vi.md:41 | "bộ canh chừng" (README) và "watchdog" (RELEASE_NOTES) cho cùng một thứ | Chọn một. Theo quy ước giữ thuật ngữ tiếng Anh: "watchdog" ở mọi nơi, lần đầu ghi "watchdog (bộ canh chừng)". |
| 13 | docs/GUIDE.vi.md:95 | **Filter list.** Danh sách đóng gói... | **Danh sách lọc (filter list).** để tiêu đề cùng kiểu với các tiêu đề tiếng Việt khác |
| 14 | docs/GUIDE.vi.md:27, RC_CHECKLIST.vi.md:73 | không bấm được; bấm Back ngay | Màn hình: "không chạm được". Nút Back hệ thống và phím Space: "bấm" chấp nhận được, nên giữ. |
| 15 | RC_CHECKLIST.vi.md:40, 44 | Cài chứng chỉ qua Settings; Home feed đã đăng nhập, trình phát Shorts, trang watch bị chặn | Giữ "Settings" (tên menu trên máy tiếng Anh) hoặc đổi thành "Cài đặt" (khớp docs/GUIDE.vi.md:25). Đề xuất: "Cài đặt". "Home feed" và "trang watch" là chữ trong YouTube: "trang chủ khi đã đăng nhập", "trang xem video" (khớp docs/GUIDE.vi.md:125). |

## D. Không cần sửa (đã xem)

Các câu dài ở docs/GUIDE.vi.md:32, 41, 59, 61, 93, 97, 99, 158 là dài vì nhiều ý, không phải dịch máy; thuật ngữ (SNI, Name Constraints, chunked, exact alarm trong ngoặc) đúng quy ước. Dòng 1 và 2 của RC_CHECKLIST.vi.md ("điều phối viên", "Roles") nhất quán với RELEASING.md.

## Test ghim câu nào

DocTermsTest chỉ ghim: không còn "app" (regex ở mục A3), các nhãn cũ ("không dùng VPN" ngoài tên của Android, "màn Chứng chỉ"...), và "Chứng chỉ > Cài chứng chỉ trong cài đặt". DocTogglesTest ghim "29 công tắc, 21 bật sẵn" và cert_cromite_hint. DocConstantsTest ghim "bộ hẹn giờ 60 s" và "90 s" ở RC_CHECKLIST.vi.md và RELEASE_NOTES_1.0.vi.md (mục A1 giữ nguyên chuỗi này: dòng 31 của RELEASE_NOTES, không phải dòng 40). Các đề xuất trên không chạm chuỗi nào trong số đó, trừ A3 cần sửa regex.
