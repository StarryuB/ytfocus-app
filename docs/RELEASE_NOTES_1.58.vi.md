# YTFocus 1.58 - ghi chú phát hành (DRAFT)

Thay đổi so với bản trước. versionCode 68, versionName 1.58.

## Đã kiểm
- Video bị chặn lại hiện "Video không khả dụng" thay vì trang trắng. m.youtube.com bật Trusted Types, nên lệnh innerHTML của icon ném lỗi sau khi trang đã bị ẩn và trước khi overlay được gắn: body còn 121 phần tử, không phần tử nào hiển thị, không có overlay (đo 2026-12-12 bằng Chromium với user agent mobile trên m.youtube.com). Icon giờ dựng bằng createElementNS/setAttribute, trang chỉ bị ẩn sau khi overlay đã vào DOM, và sweep() được bọc try/catch ghi log thay vì âm thầm bỏ mọi bước sau. (`tools/tt-overlay-test.js`)

## Chưa kiểm
- Chưa chạy trên máy trong cây này; chạy rig ngay sau khi build.
