# YTFocus 1.56 - ghi chú phát hành (DRAFT)

Thay đổi so với bản trước. versionCode 66, versionName 1.56.

## Thay đổi
- Spacer của feed (#ytf-fill) không còn phình vô hạn. Chiều cao cũ là `need - h`, mà khi `scrollHeight` đọc ra 0 (layout
  chưa sẵn) thì `h` âm, nên mỗi lượt lại cộng thêm 1,5 màn hình; test đo được 2700 px trong khi mức trần là 1350 px. Giờ là
  `min(need - h, need)`: chỉ nâng trang lên tới 1,5 màn hình, không hơn. Vẫn một phần tử, vẫn không nhận chạm, vẫn gỡ ngay
  khi không còn gì bị ẩn, nudge vẫn giới hạn 6 lượt mỗi vòng và 20 lượt mỗi trang, cuộn thật nạp lại hạn mức.
  (`tools/fill-budget-test.js`)
- docs/KNOWN_LIMITS.md ghi hai ngoại lệ cố ý của quy tắc "ẩn thì không được giữ chỗ": spacer ở trên, và luật
  `visibility: hidden` của Shorts - trạng thái chuyển tiếp trên trình phát toàn màn hình, không phải một dòng trong danh sách.

## Chưa kiểm chứng
- Bản này chưa chạy trên điện thoại.
