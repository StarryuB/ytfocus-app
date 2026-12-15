# YTFocus 1.59 - ghi chú phát hành (DRAFT)

Thay đổi so với bản trước. versionCode 69, versionName 1.59.

## Đã kiểm
- Trang bị bộ lọc ẩn hết vẫn tải thêm. Mốc cuộn-vô-hạn trước đây nằm trong khối bị ẩn, cao 0, nên YouTube không bao giờ xin trang tiếp (0 thẻ hiện, 27 nút ẩn, 18 giây, không request). Bộ lọc giờ không ẩn khối nào chứa mốc và ẩn từng thẻ bên trong; cùng trang đó kéo được 60 → 155 thẻ, 16 → 97 thẻ hiện, qua sáu vòng cuộn. Phần bù trang dựa trên số thẻ hiện chứ không dựa chiều cao trang. (`tools/continuation-sentinel-test.js`)

## Chưa kiểm
- Chưa chạy trên máy trong cây này; chạy rig ngay sau khi build.
