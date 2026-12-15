# YTFocus 1.57 - ghi chú phát hành (DRAFT)

Thay đổi so với bản trước. versionCode 67, versionName 1.57.

## Đã kiểm
- Truy vấn tìm kiếm bị chặn không còn kéo cả trang theo. Ở biến thể m.youtube.com nơi phần tử khớp danh sách kết quả duy nhất lại bọc cả trang (thanh trên, thanh dưới), ẩn nó để lại trang trắng: mất ô tìm kiếm, mất thanh dưới (rig 2026-12-12: "asmr" trắng, "guitar" cùng bản vẫn còn hai thanh). Luật giờ lấy phần tử đầu tiên không chứa khung trang, không có thì ẩn từng thẻ kết quả. (`tools/search-qb-chrome-test.js`)

## Chưa kiểm
- Chưa chạy trên máy trong cây này; chạy rig ngay sau khi build.
