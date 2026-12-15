# Ghi chú phát hành YTFocus 1.52 (BẢN NHÁP)

Thay đổi giữa bản trước và bản này. versionCode 62, versionName 1.52.

## Thay đổi
- Trạng thái của lớp phủ "Video không khả dụng" chỉ được ghi một lần, lúc lớp phủ chuyển từ tắt sang bật, và không bị ghi lại khi lớp phủ đang bật. Trước đây một vòng quét hay một thay đổi trang mà vẫn còn khớp sẽ gọi lại hàm dựng lớp phủ, và lúc đó tiêu đề trang đã là chữ "Video không khả dụng" do chính lớp phủ ghi, nên lần dựng lại ghi nhầm chữ đó thành tiêu đề của trang và làm mất bên đã thật sự khớp. Lớp phủ vì thế bị gỡ khỏi một trang mà tiêu đề thật vẫn còn khớp, chỉ còn bên kênh quyết định. Nay quyết định giữ hay gỡ chỉ đọc trạng thái đã ghi lại lúc dựng, và lần dựng lại thoát ra sớm, không sửa trạng thái đó. (`tools/watch-overlay-follows-page-test.js`)

## Chưa kiểm trên máy thật
- Thay đổi mới chỉ được kiểm bằng test node chạy chính script chèn trong jsdom, cùng bộ test JVM trên cây này.

## Bản dựng
- RC23 được dựng từ 862728272a31ca6b120891508b3253e454fa8487 trên lane/rc19. Tệp `ytf-rc23-86272827-release.apk`,
  sha256 `e2d4c948dc388ce265e9f82251ea7341097dc360cea3c644a1a3279e1a4b538d`, 3.296.905 B, versionCode 62 / versionName 1.52.
