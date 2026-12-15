# Ghi chú phát hành YTFocus 1.50 (BẢN NHÁP)

Thay đổi giữa bản trước và bản này. versionCode 60, versionName 1.50.

## Thay đổi
- Mở ứng dụng lần đầu sau khi cài: bộ lọc tự bật ngay trong phiên đó, không phải mở lại lần hai. Màn hình chính trước đây chỉ đọc cờ "đã cài đặt" một lần lúc mở, nên hoàn tất trình hướng dẫn xong thì trạng thái vẫn là chưa xong và nhánh tự bật không chạy. (`FirstOpenSessionTest`)
- Rời khỏi một video bị chặn thì feed lấy lại spacer và dòng "Đã ẩn bởi bộ lọc YTFocus". Cờ chặn còn bật nên các trang feed sau trong cùng tab ẩn card mà không có spacer, feed bị lọc sạch ở lại quá ngắn nên YouTube không tải thêm. (`tools/fill-after-blocked-test.js`)
- Lớp phủ "Video không khả dụng" đi theo đúng trang đã dựng nó. Nó tự gỡ khi cùng trang watch đó không còn khớp, cả theo tiêu đề lẫn theo kênh, và một kênh hiện ra sau lần xét đầu không còn làm mất một chỗ chặn mà tiêu đề vẫn còn đúng. (`tools/watch-overlay-follows-page-test.js`)

## Chưa kiểm trên máy thật
- Cả ba thay đổi trên mới chỉ được kiểm bằng test JVM và node trên cây này.

## Bản dựng
- RC21 dựng từ 21a53fc7 trên lane/rc19 (versionCode 60, versionName 1.50): sha256 của tệp APK là `6d4fbe55d5cee5ab45f8e06e0f34bc710769827f7bdf546a915ef4a945c36211`, 3.296.441 byte, ký bằng keystore phát hành (chứng chỉ SHA-256 `ddaa4797c51f2385fd70320979ad6e33e682fa73e61dbb98012c121de1a86818`), debuggable 0, có `assets/filters.json`. Bộ test JVM đầy đủ trên commit đó: 4618 test, 0 hỏng, 16 bỏ qua; kiểm tra node OK 326.
