# YTFocus 1.54 - ghi chú phát hành (DRAFT)

Thay đổi so với bản trước. versionCode 64, versionName 1.54.

## Thay đổi
- Công tắc ẩn mix giờ ẩn đúng card mix mà trang mobile vẽ ra. Trên trang kết quả tìm kiếm `m.youtube.com` (không đăng nhập),
  một mix là `ytm-compact-radio-renderer` (1 phần tử, chữ trên card "50+ Mix - lofi hip hop radio", 3 link có `list=RD`),
  còn luật cũ chỉ ghi `ytd-radio-renderer`, `ytd-compact-radio-renderer` và `ytm-radio-renderer` nên công tắc không ẩn gì.
  `filters/filters.json` và `app/src/main/assets/injection.css` giờ ghi thêm tag đó. (`tools/css-sync-test.js`,
  `tools/selector-coverage-pin-test.js`)
- Bản rà selector đứng sau bản sửa nằm ở `docs/SELECTOR_LIVE_VERIFICATION.md`: 39/69 chuỗi selector đã thấy trên trang thật,
  30 chuỗi chưa thấy, không xoá chuỗi nào. (`tools/selector-coverage-pin-test.js`)

## Chưa kiểm chứng
- Tất cả ở trên là bằng chứng mã nguồn và trang thật. Bản này chưa chạy trên điện thoại.
