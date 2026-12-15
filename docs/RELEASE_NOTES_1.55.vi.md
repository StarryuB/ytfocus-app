# YTFocus 1.55 - ghi chú phát hành (DRAFT)

Thay đổi so với bản trước. versionCode 65, versionName 1.55.

## Thay đổi
- Ba công tắc trước đây không ẩn gì trên trang mobile giờ ẩn đúng phần tử trang thật sự có. Đo trên capture đã commit và
  trên trang thật (2026-12-12): cột liên quan trên mobile là `ytm-single-column-watch-next-results-renderer` (hideSidebar
  trước chỉ có selector desktop), chỗ mô tả là `ytm-crawler-description`, và host của panel playlist là `panel-container`,
  con trực tiếp của `ytm-app`. Cả ba giờ đều bị ẩn, đếm trước và sau: cột 1 -> 0, mô tả 1 -> 0, panel 1 -> 0.
  hideSidebar và hideRecommended không còn chiếm cùng một phần tử: chỉ bật hideRecommended thì chỉ danh sách bên trong bị
  ẩn, cột vẫn hiện. (`tools/toggle-real-hidden-test.js`)
- disableAnnotations không còn gì để làm trên YouTube hiện nay: annotation bị bỏ từ 2019, và 0/3 selector của nó xuất hiện
  trong mọi capture đã commit lẫn trên các trang thật đã đo. Nó vẫn nằm trong giao diện vì Unhook có, và
  `docs/toggle-status.md` giờ ghi rõ không được tính nó là công tắc đang hoạt động.

## Chưa kiểm chứng
- Bản này chưa chạy trên điện thoại. Các con số đến từ capture đã commit và trang thật, không phải từ máy.
