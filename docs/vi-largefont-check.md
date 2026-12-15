# VI ở cỡ chữ 2.0 và màn hình hẹp: đối chiếu với LinesAtLargeFontTest

Ghi chú (largefont-real): mô hình dưới đây đo thân bước cài đặt ở 13sp, 328dp. Thực tế là 15sp, cột 328/288dp; xem docs/largefont-real.md. Số liệu bên dưới là của mô hình cũ.

Chỉ thêm tài liệu và công cụ đo. Không đổi chữ nào, không đổi test nào. Cây: vi-largefont chồng vi-strings-audit 13cdc146 (z20: fcb440a7). Chưa chạy gradle: LinesAtLargeFontTest cần Robolectric native graphics, nên con số dưới đây là mô hình của tôi, không phải kết quả của test.

## Cách đo

tools/vi-largefont-measure.py (cần Pillow có raqm) dựng lại từng quy tắc của test: cỡ chữ, trọng lượng, độ rộng cột, trần dòng, cỡ chữ 1.0/1.3/2.0, rồi đếm dòng bằng chính phông Inter của ứng dụng (app/src/main/res/font/inter_variable.ttf). 362 phép đo cho EN và VI, màn 360dp và 320dp.

Quy tắc lấy từ test:
- Công tắc (t_*): 15sp Medium, cột 248dp (màn 360dp) hoặc 208dp (320dp), trần 4 dòng, ở 1.3 và 2.0. Test thật chỉ kiểm 248dp; 208dp tôi thêm.
- Thân bước cài đặt (setup_b1..b5): 13sp, rộng 328dp, trần 3 dòng ở 1.0 và 2.0.
- Ghi chú Home (home_*): 13sp, rộng 328dp (266dp cho home_cert_*), trần 3 dòng ở 1.0 và 5 ở 2.0.
- Ghi chú Attention (attn_*): 13sp, 2.0, rộng 266dp và 226dp, trần 4 dòng (attn_proxy không trần).
- Dòng trạng thái (vpn_running, vpn_stopped, vpn_cert_needed, vpn_on_idle): 14sp, 1.3 và 2.0, rộng 296dp và 268dp, trần 2 dòng.
- Tiêu đề hàng Home (setup_cert, always_on_title, bg_title, topics_title, blocks_title, keywords_title): 15sp Medium, 2.0, rộng 200dp, trần 2 dòng.

Nút cài đặt (BigButton, HexAtoms.kt:162): BasicText không có maxLines, chiều cao là heightIn(min), nên nút xuống dòng và cao hơn chứ không bị cắt. Nút bước 4 trước đây "Cho phép không hạn chế" (22 ký tự), nay "Mở cài đặt pin" (14 ký tự), EN "Open battery settings" (21 ký tự); nút xuống dòng, không bị cắt.

## Kết quả

- Chữ VI: KHÔNG mục nào vượt trần dòng theo mô hình, ở cả 360dp và 320dp, 1.3 và 2.0.
- Mục VI đang đúng bằng trần (không còn dòng dư) ở 2.0: keywords_title (2/2 trong 200dp), bg_title (2/2), home_private_dns_strict (5/5), home_no_pages_warn (5/5), home_canary (5/5), vpn_cert_needed và vpn_on_idle (2/2 trong 268dp), t_ignored_reason (4/4 ở cả 248dp và 208dp).
- Nhạy với sai số: nếu chữ rộng hơn mô hình 3%, chỉ t_ignored_reason (VI, 208dp) lên 5 dòng. Mục này là lý do công tắc bị bỏ qua (Toggle disabledReason, HomeScreen.kt:337), test thật đưa nó vào nhóm công tắc nên đo như tiêu đề 15sp Medium; ở thực tế nó hiện như ghi chú nhỏ hơn, nên rộng hơn ở mô hình là phía an toàn. Ở 248dp (màn 360dp, cột test thật kiểm) nó đang 4/4.
- Không có mục nào VI cần nhiều dòng hơn EN tại cùng quy tắc mà vượt trần.
- Một mục EN, không phải VI: home_canary (EN) ra 6 dòng so với trần 5 trong mô hình ở 2.0, 328dp. Mô hình dùng trục opsz 14 (giá trị mặc định của phông); với opsz 20 hoặc 32 thì ra 5. LAP 19 không báo LinesAtLargeFontTest đỏ, nên có thể test thật đo ra 5; con số này nằm sát biên và chỉ xác nhận được khi chạy test. Nếu test thật đỏ ở homeNotesAndSetupBodyFitTheirLines, đây là mục đầu tiên cần xem (chữ EN thuộc về the owner).

## Còn lại không đo được

Compose ngắt dòng bằng bộ ngắt của Android (có thể ngắt theo âm tiết ở từ dài), mô hình ngắt tham lam theo dấu cách. Sai số đã quan sát: khoảng một dòng với ghi chú dài trên 100 ký tự. Chỉ gradle test:LinesAtLargeFontTest mới trả lời chắc chắn.
