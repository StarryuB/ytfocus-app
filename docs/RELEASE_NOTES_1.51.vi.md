# Ghi chú phát hành YTFocus 1.51 (BẢN NHÁP)

Thay đổi giữa bản trước và bản này. versionCode 61, versionName 1.51.

## Thay đổi
- Mở ứng dụng lần đầu sau khi cài: bộ lọc tự bật ngay trong phiên đó, không phải mở lại lần hai. Màn hình chính trước đây chỉ đọc cờ "đã cài đặt" một lần lúc mở, nên hoàn tất trình hướng dẫn xong thì trạng thái vẫn là chưa xong và nhánh tự bật không chạy. (`FirstOpenSessionTest`)
- Rời khỏi một video bị chặn thì feed lấy lại spacer và dòng "Đã ẩn bởi bộ lọc YTFocus". Cờ chặn còn bật nên các trang feed sau trong cùng tab ẩn card mà không có spacer, feed bị lọc sạch ở lại quá ngắn nên YouTube không tải thêm. (`tools/fill-after-blocked-test.js`)
- Lớp phủ "Video không khả dụng" đi theo đúng trang đã dựng nó: nó tự gỡ khi cùng trang watch đó không còn khớp, cả theo tiêu đề lẫn theo kênh; một kênh hiện ra sau lần xét đầu không còn làm mất chỗ chặn mà tiêu đề vẫn còn đúng; và một kênh chưa từng khớp không còn giữ lớp phủ lại sau khi tiêu đề đã khớp thì thôi khớp. (`tools/watch-overlay-follows-page-test.js`)

## Chưa kiểm trên máy thật
- Cả ba thay đổi trên mới chỉ được kiểm bằng test JVM và node trên cây này.

## Bản dựng
- RC22 được dựng từ 03228dd32ebbbb2f0882faffd5a70e01eb3c084b trên lane/rc19. Tệp `ytf-rc22-03228dd3-release.apk`,
  sha256 `458a15ae1ac85f024e8d9eb8aa4f1ff6d4197bb3fd8ace3ab3a8f0f340543211`, 3.296.689 B, versionCode 61 / versionName 1.51.
