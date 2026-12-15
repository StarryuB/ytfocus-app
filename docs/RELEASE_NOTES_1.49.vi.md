# Ghi chú phát hành YTFocus 1.49 (BẢN NHÁP)

Thay đổi giữa bản trước và bản này. versionCode 59, versionName 1.49.

## Thay đổi
- Mở ứng dụng lần đầu sau khi cài: bộ lọc tự bật ngay trong phiên đó, không phải mở lại lần hai. Màn hình chính trước đây chỉ đọc cờ "đã cài đặt" một lần lúc mở, nên hoàn tất trình hướng dẫn xong thì trạng thái vẫn là chưa xong và nhánh tự bật không chạy. (`FirstOpenSessionTest`)
- Rời khỏi một video bị chặn thì feed lấy lại spacer và dòng "Đã ẩn bởi bộ lọc YTFocus". Cờ chặn còn bật nên các trang feed sau trong cùng tab ẩn card mà không có spacer, feed bị lọc sạch ở lại quá ngắn nên YouTube không tải thêm. (`tools/fill-after-blocked-test.js`)
- Lớp phủ "Video không khả dụng" đi theo đúng trang đã dựng nó. Khi cùng một trang watch không còn khớp (text kênh của video trước còn trong DOM), lớp phủ tự gỡ thay vì che trang cho tới khi tải lại trang. (`tools/watch-overlay-follows-page-test.js`)

## Chưa kiểm trên máy thật
- Cả ba thay đổi trên mới chỉ được kiểm bằng test JVM và node trên cây này.

## Bản dựng
- RC20 dựng từ 0da50196 trên lane/rc19 (versionCode 59, versionName 1.49): sha256 của tệp APK là `cda145169ecd5c914fc373c6a23a28fd018882321b75f6510dedd67a6ca08019`, 3.296.165 byte, ký bằng keystore phát hành (chứng chỉ SHA-256 `ddaa4797c51f2385fd70320979ad6e33e682fa73e61dbb98012c121de1a86818`), debuggable 0, có `assets/filters.json`. Bộ test JVM đầy đủ trên commit đó: 4618 test, 0 hỏng, 16 bỏ qua; kiểm tra node OK 326.
