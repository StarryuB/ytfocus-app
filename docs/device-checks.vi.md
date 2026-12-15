# Kiểm trên điện thoại thật (bản tiếng Việt, ngắn)

Dành cho the owner tự chạy trên điện thoại. Mỗi mục: Làm gì, Thấy gì, Đạt, Không đạt. Bản đầy đủ (tiếng Anh, có lệnh adb và tên hàm trong mã) là docs/device-checks.md. Chưa mục nào được chạy trên máy thật. Ghi kết quả vào TESTED-LOG.md: mẫu máy, phiên bản Android, trình duyệt, đạt hay không đạt.

Bản này không có bản tiếng Anh ghép cặp, nên không nằm trong phép so khớp EN-VI. Tên màn hình và nút lấy đúng chữ trong ứng dụng tiếng Việt.

## 0. Chuẩn bị
- Bộ lọc đang bật (Màn hình chính ghi "Bộ lọc đang bật"), chứng chỉ đã cài (hàng Chứng chỉ có dấu tích), trình duyệt là Chrome hoặc Cromite, Wi-Fi bật, màn hình sáng.
- Mục có chữ "cần adb" phải cắm máy vào máy tính. Còn lại chỉ cần cầm điện thoại.
- Bật thông báo cho YTFocus trước khi kiểm thông báo (Android 13 trở lên sẽ hỏi quyền).

## 1. Thông báo: thấy gì thì đạt
Bảy thông báo của ứng dụng. Chữ dưới đây là chữ tiếng Việt trong ứng dụng.

| Khi nào | Tiêu đề | Nội dung | Chạm vào thì |
|---|---|---|---|
| Bộ lọc đang chạy | YTFocus đang lọc YouTube | (không có), có nút "Dừng" | mở Màn hình chính |
| Bộ lọc tự dừng (không do bạn chạm Dừng) | Bộ lọc đã dừng | VPN đã dừng nên YouTube không còn được lọc. Chạm để bật lại. | bật lại bộ lọc |
| Android đặt lại quyền VPN | Bật lại YTFocus | Android đã đặt lại quyền VPN. Chạm để bật lại bộ lọc. | bật lại bộ lọc |
| Không đặt được hẹn giờ khởi động lại | Không tự bật lại | YTFocus không đặt được hẹn giờ khởi động lại nên không tự bật lại bộ lọc được. Hãy mở ứng dụng để xem bộ lọc có đang bật không. | mở Màn hình chính |
| Mạng bị chặn vì "Chặn các đường kết nối không qua VPN" | Mạng bị chặn | YTFocus không bật được và Android chặn kết nối khi không có VPN. Chạm để mở cài đặt VPN và tắt mục chặn. | mở cài đặt VPN của Android |
| Không có Chrome hoặc Cromite | Thiếu trình duyệt | YTFocus cần Chrome hoặc Cromite nhưng không tìm thấy. Bộ lọc đang tắt. Chạm để thử lại. | thử bật bộ lọc lần nữa |
| Mạng chỉ có IPv6 | Không có IPv4 | Mạng này chỉ có IPv6 nên YouTube có thể không tải được khi bật bộ lọc. Hãy đổi sang mạng có IPv4. | mở Màn hình chính |

Quy tắc chung (đọc từ mã): "Bộ lọc đã dừng", "Không tự bật lại" và "Không có IPv4" chỉ hiện một lần cho mỗi lần sự cố, vuốt đi thì không hiện lại. Bật bộ lọc lại hoặc chạm Dừng thì các thông báo cảnh báo tự biến mất. Màn hình khóa chỉ hiện dòng chung của Android, không hiện nội dung. Nếu chứng chỉ không đọc được thì thông báo "Bộ lọc đã dừng" mang chữ "Không đọc được chứng chỉ. Bộ lọc chưa bật."

## 2. Bộ canh chừng bật lại bộ lọc sau khi ứng dụng bị tắt (cần adb)
Làm: bật bộ lọc. Chạy `adb shell am kill com.ytfocus.app`. Không dùng Buộc dừng trong Cài đặt, vì Buộc dừng xóa luôn báo thức của bộ canh chừng. Đợi 2 phút.
Thấy: biểu tượng chìa khóa VPN và thông báo "YTFocus đang lọc YouTube" quay lại.
Đạt: bộ lọc tự bật lại, không cần chạm gì.
Không đạt (Android 12 và 12L): bộ lọc không lên, thấy thông báo "Bộ lọc đã dừng", hoặc log có "watchdog restart failed". Ghi lại phiên bản Android.

## 3. Khởi động lại máy và cập nhật
1. Bật bộ lọc, khởi động lại máy, mở khóa một lần, đợi 60 giây. Đạt: Màn hình chính ghi "Bộ lọc đang bật", YouTube được lọc. Không đạt: sau 2 phút vẫn tắt.
2. Chạm "Dừng" rồi khởi động lại máy. Đạt: bộ lọc vẫn tắt và không có thông báo. Không đạt: tự bật.
3. Cài đè APK mới lên bản cũ khi bộ lọc đang bật (cần adb: `adb install -r`). Đạt: trong 60 giây bộ lọc chạy lại, không hiện màn hình xin quyền VPN.
4. Khởi động lại và KHÔNG mở khóa trong 2 phút. Đạt: bộ lọc chỉ lên sau khi mở khóa (đúng thiết kế, ghi lại).

## 4. VPN luôn bật và "Chặn các đường kết nối không qua VPN"
Làm: Cài đặt > Mạng > VPN > bánh răng của YTFocus, bật "VPN luôn bật" và "Chặn các đường kết nối không qua VPN". Gỡ hoặc tắt cả Chrome lẫn Cromite, rồi chạm "Bật bộ lọc".
Thấy: cả điện thoại mất mạng và có thông báo "Mạng bị chặn". Chạm vào thông báo: cài đặt VPN mở ra, tắt mục chặn ở đó.
Đạt: có thông báo và chạm mở đúng cài đặt VPN. Không đạt: mất mạng mà không có thông báo nào.
Thêm: với "VPN luôn bật", dùng `adb shell am kill com.ytfocus.app`, hệ thống phải tự bật lại YTFocus.

## 5. Ứng dụng VPN khác chiếm VPN
Làm: bộ lọc đang bật, mở ứng dụng VPN khác và bật nó. Đợi 10 giây, mở Màn hình chính.
Thấy: thông báo "Bộ lọc đã dừng", Màn hình chính ghi "Bộ lọc đang tắt", trình duyệt vẫn tải được trang (không lọc).
Đạt: không có vòng lặp tự bật lại, thông báo không lặp. Tắt VPN kia, chạm "Bật bộ lọc": bộ lọc chạy, YouTube được lọc, trang khác vẫn tải.
Không đạt: Màn hình chính ghi đang bật mà biểu tượng VPN đã mất, hoặc chạm Bật xong trang không tải.

## 6. Thông báo bị tắt
Làm: tắt thông báo của YTFocus trong cài đặt hệ thống, quay lại ứng dụng khi bộ lọc đang chạy.
Thấy: Màn hình chính hiện dòng "Thông báo đang tắt. Bạn sẽ không biết nếu bộ lọc dừng."
Đạt: dòng đó hiện. Không đạt: không có dấu hiệu nào.

## 7. Chứng chỉ bị gỡ
Làm: Cài đặt > Bảo mật > Mã hóa và thông tin xác thực > Thông tin xác thực người dùng > YTFocus CA > Gỡ. Mở https://m.youtube.com/ trong trình duyệt và tải lại 4 lần, cách nhau 10 giây.
Thấy: sau lần lỗi thứ ba khoảng 1 phút, trang tải được (không lọc), không còn trang lỗi chứng chỉ. Màn hình chính, hàng Chứng chỉ có dấu "!" và ghi "Thiếu chứng chỉ. YouTube sẽ không tải được. Chạm để cài." (sau khi tạm dừng sẽ ghi "Bộ lọc tạm dừng cho YouTube: trình duyệt chưa tin chứng chỉ. Chạm để cài lại.").
Đạt: trang tải được không lọc, ghi chú hiện trong 5 giây mà không cần rời màn hình; 5 phút sau tải lại thì lỗi lại, và chỉ tạm dừng tiếp sau 3 lần lỗi nữa.
Rồi: Màn hình chính > Chứng chỉ > "Cài chứng chỉ trong cài đặt" và cài lại. Đạt: trong 5 phút YouTube được lọc lại, không cần bật lại bộ lọc.
Không đạt: trang lỗi chứng chỉ kéo dài quá 1 phút sau 3 lần tải; cả điện thoại mất mạng.

## 8. Đổi mạng và chế độ máy bay
Làm: mở một video YouTube, rồi (a) tắt Wi-Fi để máy chuyển sang 4G, (b) bật Wi-Fi lại, (c) bật chế độ máy bay 20 giây rồi tắt.
Đạt: (a) và (b) video tiếp tục hoặc phục hồi trong 15 giây, trang vẫn được lọc; (c) Màn hình chính vẫn ghi "Bộ lọc đang bật" và YouTube tải lại trong 20 giây.
Không đạt: treo quá 60 giây, hoặc dịch vụ chết.

## 9. Bật và dừng thật nhanh
Làm: chạm "Dừng" trong thông báo rồi chạm "Bật bộ lọc" trong ứng dụng trong vòng 1 giây, lặp 5 lần.
Đạt: cuối cùng bộ lọc đang chạy, YouTube được lọc, không có thông báo "Bộ lọc đã dừng".
Không đạt: bộ lọc tắt sau lần bật cuối, hoặc hiện cảnh báo.

## 10. Chứng chỉ không đọc được (cần adb, tùy chọn)
Làm: làm hỏng quyền đọc tệp khóa (`adb shell run-as com.ytfocus.app chmod 000 files/ca/key.der`), kết thúc tiến trình ứng dụng, để bộ canh chừng thử lại (hoặc chạm "Bật bộ lọc" sáu lần).
Thấy: sáu lần đầu Màn hình chính ghi "Không đọc được chứng chỉ. Bộ lọc chưa bật." và chưa có thông báo. Lần thứ bảy: một thông báo "Bộ lọc đã dừng" với chữ đó, và bộ canh chừng ngừng thử.
Đạt: thông báo chỉ hiện một lần, vuốt đi thì 15 phút sau vẫn không quay lại. Khôi phục quyền (`chmod 600`), chạm "Bật bộ lọc": bộ lọc chạy và thông báo biến mất.
Không đạt: cảnh báo lặp ở mỗi lần thử, hoặc bộ lọc chạy với chứng chỉ hỏng.

## 11. Gõ tiếng Việt kiểu Telex (bàn phím thật, như Gboard)
Làm: Màn hình chính > "Chặn theo từ khóa". Gõ `tieesng`, chưa bấm dấu cách, bấm Quay lại ngay, mở lại trang.
Đạt: dòng là `tiếng`. Không đạt: dòng trống, `tie` hoặc `tieesng`.
Làm thêm: Chủ đề > một chủ đề > ô Từ khóa, rồi ô Tên và ô Kênh, làm lại tương tự. Gõ `tieesng` và đợi 1 giây: video chưa bị chặn (chưa lưu cho tới khi chốt bằng dấu cách hoặc rời ô). Chốt bằng dấu cách: sau nửa giây video có chữ `tiếng` bị ẩn. Bàn phím không tự viết hoa hay sửa `skibidi` và `=game`.

## 12. TalkBack
Bật TalkBack (Cài đặt > Hỗ trợ tiếp cận). Vuốt phải qua từng mục từ đầu mỗi màn hình và nghe.
- Màn hình chính: mục đầu là tiêu đề hoặc nút chính, không phải một biểu tượng trơ trọi. "Ẩn thành phần trang" đọc cả tên và số, rồi "nút". "VPN luôn bật" và "Ngôn ngữ" đọc cả giá trị. Hàng Trạng thái đọc "N ghi chú".
- Ngôn ngữ: ngôn ngữ đang chọn đọc là "đã chọn".
- Chủ đề: ba ô Tên, Từ khóa, Kênh đọc tên ô trước, rồi "ô soạn thảo". Không đạt nếu chỉ nghe "ô soạn thảo".
- Chạm "Xóa chủ đề": chủ đề bị xóa ngay và nghe "Đã xóa <tên>" cùng nút "Hoàn tác"; sau 5 giây nút biến mất; chạm "Hoàn tác" trước đó thì chủ đề quay lại.
- Dán 2.100 dòng vào trang từ khóa: nghe một lần "Chỉ giữ 2000 dòng đầu, tối đa 256 KiB, mỗi dòng 200 ký tự. Phần còn lại bị cắt khi lưu."
- Từ chối hộp thoại VPN: nghe "Quyền VPN bị từ chối".
- Cài đặt ban đầu (xóa dữ liệu ứng dụng trước): mỗi tiêu đề bước là tiêu đề; xong một bước thì nghe nội dung bước kế tiếp.
Đạt: mọi dòng trên nghe đúng. Không đạt: TalkBack im lặng khi một ghi chú mới hiện ra.

## 13. Cỡ chữ lớn và giao diện tối
- Cỡ chữ 2.0 (và 1.3): Cài đặt > Màn hình > Cỡ chữ, hoặc `adb shell settings put system font_scale 2.0`. Với Màn hình chính, Ngôn ngữ, Chủ đề, trình sửa chủ đề, cài đặt ban đầu, Trạng thái, Chứng chỉ, Ẩn thành phần trang, Từ khóa, cả tiếng Anh lẫn tiếng Việt: tiêu đề không bị cắt bằng "…", không dòng nào thấp hơn khoảng 2 cm, nút chính vẫn kéo tới được. Trả về 1.0 sau khi kiểm.
- Giao diện tối và sáng: chữ xám nhạt vẫn đọc được ở độ sáng tối đa; công tắc tắt nhìn rõ viền và núm; không có gì chỉ dựa vào màu (đã chọn = dấu tích và lời đọc).
Đạt: mọi ý trên đúng ở cả hai chế độ. Không đạt: chữ bị cắt, nút chính không kéo tới được, hoặc trạng thái chỉ khác nhau ở màu.

## 14. Xoay màn hình và đổi ngôn ngữ giữa chừng
Đạt khi: gõ `abc` ở trang từ khóa rồi xoay ngang, vẫn ở trang đó, vẫn có `abc`; trong trình sửa chủ đề xoay thì giữ nguyên trang và chữ đã gõ; chạm "Xóa chủ đề" rồi xoay trong 5 giây thì "Đã xóa <tên>" và "Hoàn tác" vẫn còn; ở cài đặt ban đầu bước 1 chạm "Để sau" rồi xoay thì ở bước 2; đổi cỡ chữ hoặc ngôn ngữ thì ở lại đúng trang và chữ đổi ngôn ngữ. Không đạt: quay về Màn hình chính hoặc mất chữ đã gõ.

## 15. Đặt lại danh sách lọc và Hoàn tác (cần adb, bản debug)
Mốc mã: bc27861d (SettingsScreen.kt, FilterList.kt, MainActivity.kt). Đọc từ mã, chưa chạy trên điện thoại. Thư mục danh sách đã tải là `files/filters`, bản sao để Hoàn tác là `cache/filters-undo`; xem bằng `adb shell run-as com.ytfocus.app ls files/filters cache/filters-undo`.
Mục 1 và 2 cần điện thoại đã lưu một danh sách (`files/filters` có `filters.json` và `filters.sig`). Máy chỉ lưu khi danh sách đã đăng có số phiên bản cao hơn danh sách đóng gói và chữ ký đúng; nếu đã đăng là phiên bản 3 còn đóng gói là 13 thì chỉ có dấu kiểm tra. Chưa có danh sách đã lưu thì chỉ làm mục 3 và 4.
1. Màn hình chính > Ngôn ngữ > Đặt lại danh sách lọc. Đạt: hiện hàng "Đã đặt lại danh sách lọc" kèm "Hoàn tác", `files/filters` biến mất, `cache/filters-undo` có bản sao. Chạm "Hoàn tác" trong 5 giây (lâu hơn nếu máy đặt "Thời gian để thực hiện"): hàng biến mất, `files/filters` có lại `filters.json` và `filters.sig`, tiêu điểm về hàng Đặt lại, `cache/filters-undo` mất.
2. Đặt lại lần nữa, không chạm Hoàn tác. Đạt: sau 5 giây hàng biến mất, `cache/filters-undo` mất, không hoàn tác được nữa. Xoay máy trong 5 giây đầu: hàng vẫn còn và vẫn hết hạn đúng lúc.
3. Ngay sau một lần Đặt lại, trước khi ứng dụng kiểm tra danh sách (không mở trình duyệt, không mở lại ứng dụng), chạm Đặt lại lần nữa. Đạt: không hiện hàng "Đã đặt lại danh sách lọc"; hàng Hoàn tác của lần đầu (nếu còn) cũng biến mất, vì lần hai xóa bản sao trước rồi không còn gì để chép. `files/filters` không tồn tại. Nếu giữa chừng có lần kiểm tra danh sách thì thư mục có dấu kiểm tra và hàng sẽ hiện: không phải lỗi.
4. Sau khi Đặt lại, danh sách đóng gói được dùng cho tới lần kiểm tra kế. Đặt lại, vuốt ứng dụng khỏi danh sách gần đây rồi mở lại (đừng dùng `am force-stop`, nó tắt bộ lọc). Ứng dụng kiểm tra ngay. Đạt: `files/filters` có lại, kèm dấu kiểm tra; chỉ có thêm `filters.json` và `filters.sig` khi danh sách đã đăng có phiên bản cao hơn danh sách đóng gói.
Không đạt: Đặt lại xóa danh sách mà không Hoàn tác được dù `files/filters` có danh sách; Hoàn tác trả về thư mục cũ hơn hoặc rỗng; hàng còn sau khi hết 5 giây; Đặt lại khi chưa lưu gì mà vẫn hiện "Đã đặt lại danh sách lọc" với Hoàn tác không khôi phục gì; một lần tải đang chạy đưa danh sách đã xóa trở lại sau Đặt lại.
