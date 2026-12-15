# Mô hình bố cục cho các trang còn lại và thông báo (the premerge work)

Công cụ: `tools/vi-layout-more.py` (chạy ở thư mục gốc repo, cần Pillow có raqm). Đây là MÔ HÌNH, không phải ảnh chụp màn hình thật, và gradle chưa được chạy.
Cỡ chữ, lề, khoảng cách đọc từ `HexTokens.kt`, `Page.kt`, `HexAtoms.kt`. Chuỗi nào nằm trong thành phần nào (bảng ROWS trong tool) đọc từ
`SettingsScreen.kt`, `TopicsUi.kt`, `HomeScreen.kt`. Nếu các file đó đổi thì phải kiểm lại ROWS.

Phạm vi: màn 320 dp, cỡ chữ 1.0 / 1.3 / 2.0, tiếng Anh và tiếng Việt. Số nhiều dùng "other" với 99. `%d` thành 99, `%s` thành tên mẫu.
Mỗi Label trong app có `lines = Int.MAX_VALUE`, nên "vượt giới hạn" dưới đây chỉ nghĩa là trang cao hơn, không có chữ nào bị cắt.
Chỗ duy nhất bị cắt thật là giá trị của Entry (2 dòng, rộng tối đa 140 dp).

## Kết quả ở cỡ chữ 2.0

| Màn | Chuỗi | Dòng (1.0/1.3/2.0) | Nhận xét |
|---|---|---|---|
| Cài đặt | filters_reset_done (vi) | 1/1/3 | Tiêu đề Entry nhường chỗ cho giá trị "Hoàn tác"; cao hơn mức 2 dòng, không bị cắt. |
| Chủ đề | preset_drama "Chỉ hiện: ..." (en, vi) | 1/2/3 | Tên gài thêm tiền tố. Chỉ cao hơn. |
| Chủ đề | topic_deleted (vi) | 1/2/3 | Gồm tên chủ đề do người dùng đặt, nên dài tuỳ ý. |
| Chủ đề | dòng phụ "Chỉ hiện, N từ khóa, N kênh" | 1/2/3 | Đúng mức 3 dòng, không dư. |
| Soạn chủ đề, Từ khóa | kw_warn_glued_bang, kw_warn_exclusion_only (en, vi) | 3/4/6-7 | Cảnh báo theo dòng, cao nhất 7 dòng; không bị cắt. |
| Soạn chủ đề, Từ khóa | kw_warn_double_marker, kw_truncated | 2-3/3/4-5 | Như trên. |
| Soạn chủ đề | topic_syntax_hint | 10/13-14/20-22 | Dài có chủ ý, thu gọn mặc định. |
| Từ khóa | keywords_help | 4-5/6/9-10 | Không giới hạn dòng. |
| Trạng thái | browser_missing | 2/3/4-5 | |
| Trạng thái | status_doh_blocked + status_doh_hint | 4/5/7-8 | Hai đoạn trong một ô; dài nhất trên trang. |
| Tiêu đề trang | language, topics_title, topic_edit_title, status_title | xem `--all` | keywords_title: 2 dòng ở 1.3 và 2.0 (cột tiêu đề hẹp vì có nút Quay lại 48 dp). |

Chạy `python3 tools/vi-layout-more.py --all` để xem cả 136 hàng.

## Thông báo (hệ thống Android vẽ, KHÔNG phải app)

Giả định: chiều rộng chữ khoảng 230 dp trên màn 320 dp, cỡ chữ 14 sp nhân với cỡ chữ hệ thống. Chiều rộng thật khác nhau theo bản Android và hãng máy.
Tiêu đề thông báo chỉ một dòng và bị rút gọn bằng "…". Nội dung (BigTextStyle) xuống dòng tự do.

- Ở 2.0 mọi tiêu đề `alert_*_title` (trừ `alert_consent_title` tiếng Việt "Bật lại YTFocus") dài hơn một dòng, nên sẽ bị rút gọn. `notif_title` (thông báo đang chạy) đã rút gọn từ 1.3.
- Nội dung thông báo cao nhất 9 dòng (`alert_noalarm_text` en, 2.0). Phần nội dung lặp lại ý chính của tiêu đề, nên người dùng vẫn đọc được khi tiêu đề bị rút gọn. Mô hình không đo được điều này, chỉ suy ra từ chữ.
- Nút "Dừng" / "Stop" vừa một dòng.
- Thông báo đang chạy chỉ có tiêu đề và nút, không có nội dung.

## Không có trong app

Không có AlertDialog, Toast hay Snackbar trong mã app (SetupScreen.kt có một chú thích "not a Toast"). Hộp thoại hệ thống (quyền VPN, chứng chỉ, Chrome) do Android vẽ.

## Mô hình không phủ

- Chữ thật do Android và Compose xuống dòng; tool dùng xuống dòng tham lam bằng Pillow, có thể lệch một dòng ở đoạn dài.
- Chiều rộng thông báo (giả định ở trên), kích thước biểu tượng, thông báo trên màn khóa, Wear, và chữ lớn kiểu "kích thước hiển thị".
- Chiều rộng của các ký hiệu ✓ + − › khi máy dùng font dự phòng. Tool đo bằng Inter; nếu thiếu glyph, giá trị có thể rộng hơn.
- Chiều cao theo trục dọc của các trang này (chỉ đo số dòng). Setup và Home đã có trong `tools/vi-layout-model.py`.
- Tên chủ đề do người dùng đặt, bàn phím nhập, chế độ chữ đậm của hệ thống, màn gập.
- Hàng "attn_*" của Trạng thái đã đo trong `tools/vi-largefont-measure.py`.

## Chuỗi hoặc bố cục đã đổi vì phép đo

Không có. Không chuỗi nào bị cắt chữ; mọi chỗ vượt chỉ làm trang cao hơn. Tiêu đề thông báo bị rút gọn ở cỡ chữ lớn là hành vi của hệ thống và nội dung vẫn mang đủ ý.
Nếu the owner muốn tiêu đề ngắn hơn thì đó là quyết định về câu chữ, chưa làm. Vì không đổi mã hay chuỗi nên không thêm test.
