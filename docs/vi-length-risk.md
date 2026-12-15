# Rủi ro độ dài chuỗi VI ở cỡ chữ 2.0 (số liệu, không sửa chuỗi)

Cây: vi-string-length trên vi-wording-apply b01d7206 (z20: e958610c). Không đổi chuỗi nào, không đổi test nào. Chưa chạy gradle: đây là mô hình ngắt dòng của tools/vi-largefont-measure.py (Pillow + phông Inter của ứng dụng, ngắt tham lam theo dấu cách, sai số quan sát khoảng một dòng với ghi chú trên 100 ký tự), không phải kết quả LinesAtLargeFontTest. Công cụ mới: tools/vi-length-risk.py (python3 tools/vi-length-risk.py 10; cần Pillow có raqm).

Quy tắc (cột, trần dòng) là của LinesAtLargeFontTest, như docs/vi-largefont-check.md. 101 phép đo VI ở cỡ chữ 2.0 (màn 360dp và 320dp).

## Cách xếp hạng

- "VI lines/cap": số dòng mô hình cần và trần dòng của quy tắc. Không mục nào VI vượt trần.
- "fill": tổng độ dài chữ chia (trần dòng x bề rộng cột). 1.00 là đầy hết chỗ được phép.
- "margin": chữ phải rộng hơn bao nhiêu phần trăm (tối đa quét tới 40) thì cần thêm một dòng và vượt trần. Số nhỏ là rủi ro. 40 nghĩa là từ 40 trở lên.
Xếp theo margin tăng dần, rồi theo fill giảm dần.

## Top 10 rủi ro (VI, cỡ chữ 2.0)

| # | rule | key | col dp | VI lines/cap | EN lines | chars VI/EN | fill | margin (% wider glyphs before +1 line) |
|---|---|---|---|---|---|---|---|---|
| 1 | home_note - | home_private_dns_strict | 328 | 5/5 | 5 | 108/106 | 0.84 | 9 |
| 2 | toggle 320dp | t_ignored_reason | 208 | 4/4 | 3 | 48/41 | 0.88 | 11 |
| 3 | home_note - | home_no_pages_warn | 328 | 5/5 | 5 | 110/110 | 0.85 | 12 |
| 4 | home_note - | home_canary | 328 | 5/5 | 5 | 106/101 | 0.80 | 20 |
| 5 | toggle 360dp | t_ignored_reason | 248 | 4/4 | 3 | 48/41 | 0.74 | 33 |
| 6 | home_note - | home_cert_paused | 266 | 4/5 | 5 | 77/92 | 0.72 | 33 |
| 7 | row_title - | keywords_title | 200 | 2/2 | 2 | 17/16 | 0.66 | 36 |
| 8 | setup_body - | setup_b4 | 328 | 2/3 | 3 | 50/56 | 0.66 | 40 |
| 9 | row_title - | bg_title | 200 | 2/2 | 2 | 17/17 | 0.64 | 40 |
| 10 | attn 226dp | attn_data_saver | 226 | 3/4 | 2 | 37/29 | 0.60 | 40 |

Ý nghĩa:
- #2 và #5 là cùng một chuỗi: t_ignored_reason (lý do công tắc bị bỏ qua, 48 ký tự VI, 41 EN; r25 bỏ "Bị", EN bỏ "because"). Ở 208dp (màn 320dp) margin giờ 11% (trước r25 là 1%: chữ rộng hơn mô hình 1% là thành 5 dòng so với trần 4). Chỗ này test thật chỉ đo ở 248dp (margin 33%). Theo docs/vi-largefont-check.md, test thật đưa chuỗi này vào nhóm công tắc (15sp Medium) còn trên màn hình nó hiện như ghi chú nhỏ hơn, nên mô hình đo hơi quá tay.
- #1, #3, #4 là ghi chú Home ở trần 5 dòng (2.0, 328dp): home_private_dns_strict (margin 9%), home_no_pages_warn (12%), home_canary (20%). EN của home_canary trước r25 ra 6 dòng (trần 5) trong mô hình; r25 bỏ "videos" nên giờ ra 5 dòng bằng VI (đã báo ở docs/vi-largefont-check.md).
- #6 home_cert_paused: 4/5 dòng, margin 33% (r26 rút EN còn 92 ký tự). #7 keywords_title và #9 bg_title: 2/2 dòng trong cột 200dp, nhưng chỉ 17 ký tự, margin 36% và 40%. #8 setup_b4, #10 attn_data_saver: còn dư dòng.
- Không có chuỗi VI dài hơn EN nhiều: tỉ lệ ký tự VI/EN cao nhất (chuỗi EN từ 20 ký tự trở lên) như bảng dưới, trung vị 0.93 (VI ngắn hơn EN ở nửa số chuỗi).

## VI dài hơn EN nhất (ký tự)

| key | VI chars | EN chars | VI/EN |
|---|---|---|---|
| attn_data_saver | 37 | 29 | 1.28 |
| t_hideInapt | 26 | 22 | 1.18 |
| t_ignored_reason | 48 | 41 | 1.17 |
| t_redirectHomeToSubs | 29 | 26 | 1.12 |
| setup_b3 | 29 | 26 | 1.12 |
| keywords_hint | 23 | 21 | 1.10 |
| t_hideMoreFromYouTube | 24 | 22 | 1.09 |
| kw_warn_glued_bang | 110 | 101 | 1.09 |
| setup_b5 | 37 | 34 | 1.09 |
| attn_proxy | 45 | 42 | 1.07 |
73 strings with EN >= 20 chars; median 0.9310344827586207

Các chuỗi dài nhất theo tỉ lệ (attn_data_saver 1.28, t_hideInapt 1.18, t_ignored_reason 1.17): attn_data_saver ở #10 với margin 40, còn lại còn dư dòng trong mô hình.

## Kết luận

- Mô hình: 0 chuỗi VI vượt trần ở 2.0 (360dp và 320dp). Gần biên nhất: home_private_dns_strict (margin 9%), t_ignored_reason ở 320dp (11%, trước r25 là 1%), home_no_pages_warn (12%).
- r25/r26 đã rút các chuỗi sát biên (t_ignored_reason, home_canary EN, home_cert_paused EN, home_no_pages_warn EN). Gần biên nhất còn lại là các ghi chú Home; quyết định về chữ tiếp theo là của the owner.
- Xác nhận chắc chắn chỉ có từ gradle test:LinesAtLargeFontTest.
