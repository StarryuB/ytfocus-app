# Ghi chú phát hành YTFocus 1.0 (BẢN NHÁP)

Các trường ghi TBD được điền từ bản phát hành. Không phát hành khi còn sót TBD.

Build: version TBD, commit TBD, APK sha256 TBD, đóng gói và ký bởi TBD, ngày TBD.
Độ ổn định: chạy 48 giờ liên tục trên máy ảo TBD (giờ bắt đầu và kết thúc, số lần crash, số lần khởi động lại ngoài kế hoạch, số lỗi P1 còn mở). Kết quả test tự động của bản này (số JVM và node): TBD. Đây là kết quả trên máy ảo, không phải kết quả trên điện thoại thật (xem bên dưới).

## Chức năng
Lọc youtube.com trong Chrome (bản thường, Beta, Dev, Canary) và Cromite trên Android: 29 công tắc ẩn thành phần trang, chặn theo từ khóa trên tiêu đề và tên kênh (không phân biệt hoa thường và dấu), và Chủ đề (Chỉ hiện / Ẩn; kênh khớp theo nguyên từ trong tên kênh, nên "TED" cũng ẩn "TED-Ed"). Giao diện tiếng Anh và tiếng Việt, sáng và tối. Danh sách lọc được tải riêng với ứng dụng, xác minh bằng chữ ký, có bản đóng gói sẵn làm dự phòng.

## Thay đổi trong release candidate này
Những gì thay đổi, nói đơn giản:
- Màn hình chính hiện một ghi chú khi không thấy thẻ video trên nhiều trang ("YouTube có thể đã đổi giao diện: không thấy thẻ video trên nhiều trang. Một số video có thể chưa được lọc.").
- Nếu ứng dụng không tạo được chứng chỉ cho một trang, trang đó tải không qua bộ lọc thay vì lỗi.
- Sau 3 lần bắt tay TLS thất bại trong 5 phút cho một máy chủ, bộ lọc để máy chủ đó đi qua không lọc trong 5 phút (rồi 10, 20, 40 và 60 phút nếu lỗi vẫn tiếp diễn), và màn hình chính hiện "Trình duyệt chưa tin. Chạm để sửa."
- Trường hợp "Chặn các đường kết nối không qua VPN": sau 3 lần khởi động lại thất bại, ứng dụng đăng một thông báo mở cài đặt VPN.
- Trang "Trạng thái" đếm số trang hiển thị chưa được lọc và số phản hồi JSON chưa được lọc.
- Header content-security-policy chỉ bị gỡ trên HTML của YouTube mà ứng dụng chèn mã vào.
- DNS: truy vấn của trình duyệt đi tới 8.8.8.8, rồi 1.1.1.1, rồi DNS của chính mạng. Truy vấn IPv6 cho tên YouTube được trả lời "không có địa chỉ", nên YouTube tải qua IPv4. Tải danh sách lọc thất bại được thử lại sau 1 giờ. Kết nối thường không gửi gì trong 30 giây thì bị đóng. Tối đa 128 đường hầm cùng lúc. Nút Dừng gửi lệnh theo cách Android chấp nhận. Bộ chuyển tiếp (relay) không bao giờ chuyển mã xác thực proxy của chính ứng dụng (header X-YTF-Auth) tới trang web.

## Chưa kiểm chứng trên điện thoại thật (A1 đến A7)
Mọi thứ trong bản này được thử trên máy ảo Android 14 (redroid) với Cromite 153 và bằng test tự động. **Chưa mục nào dưới đây được kiểm trên điện thoại vật lý.** Coi từng mục là "chưa kiểm chứng" cho tới khi có kết quả.

| # | Chưa kiểm chứng trên điện thoại thật |
|---|---|
| A1 | Cài chứng chỉ qua Cài đặt Android, gồm cả đường Honor / MagicOS, và Chrome gốc chấp nhận chứng chỉ |
| A2 | Lọc trong Chrome gốc trên thiết bị thật (máy ảo dùng Cromite) |
| A3 | Android 15 trở lên: dịch vụ VPN chạy nền (foreground service) khởi động được, và bộ lọc tự chạy lại sau khi khởi động máy |
| A4 | Mức dùng pin và Doze qua một đêm khi bộ lọc bật |
| A5 | Trang chủ khi đã đăng nhập, trình phát Shorts và chặn ở trang xem video (máy ảo chưa đăng nhập và bị YouTube kiểm tra bot) |
| A6 | VPN luôn bật và "Chặn các đường kết nối không qua VPN": hệ thống có tự khởi động lại bộ lọc sau khi ứng dụng bị tắt hay không (TESTING.md kỳ vọng dịch vụ quay lại trong 90 s, mức cho phép trên bộ hẹn giờ 60 s (nhịp kiểm tra khi bật "Chặn các đường kết nối không qua VPN"), không phải cam kết; chưa kiểm) |
| A7 | Cập nhật đè lên bản cũ mà vẫn giữ từ khóa, chủ đề và chứng chỉ (chỉ kiểm từ v13 lên v16 trên máy ảo) |

## Giới hạn đã biết
- Chỉ Chrome (bản thường, Beta, Dev, Canary) và Cromite được lọc. Ứng dụng YouTube thì không. Nếu chưa cài trình duyệt nào trong số này, bộ lọc không bật và màn hình chính hiện "Chưa cài Chrome (bản thường, Beta, Dev, Canary) hay Cromite. Bộ lọc chưa bật." kèm nút "Tải Chrome".
- DNS của trình duyệt đi qua ứng dụng tới 8.8.8.8 rồi 1.1.1.1 bằng DNS thường, không mã hóa (UDP và TCP), cho mọi trang, không chỉ YouTube; nếu cả hai đều lỗi, ứng dụng dùng DNS của mạng. Máy chủ vừa trả lời gần nhất được thử trước ở truy vấn kế tiếp. Truy vấn IPv6 cho tên miền YouTube được trả lời "không có địa chỉ" để YouTube tải qua IPv4. Chưa đo trên điện thoại thật có IPv6.
- Danh sách lọc đóng gói trong bản này là phiên bản 15. Danh sách tải về chỉ được chấp nhận khi có chữ ký ECDSA P-256 hợp lệ trên đúng từng byte, và bản cache được kiểm lại mỗi lần khởi động; bản đóng gói không được kiểm chữ ký, vì nó nằm trong APK đã ký. Danh sách đã xuất bản hiện là v3 (đã ký, 2026-12-05); bản đóng gói v15 chưa được xuất bản. Ứng dụng chỉ dùng danh sách tải về khi phiên bản của nó cao hơn bản đóng gói, nên v3 không thay thế được. Nếu một danh sách xuất bản chưa được ký, ứng dụng bỏ qua nó và giữ danh sách đóng gói: lọc vẫn hoạt động, chỉ bản cập nhật xuất bản bị ảnh hưởng.
- Khóa riêng của chứng chỉ là một tệp trong bộ nhớ riêng của ứng dụng, không nằm trong Android Keystore. Chứng chỉ bị giới hạn ở youtube.com bằng Name Constraints (kiểm bằng OpenSSL ngày 2026-12-04, xem docs/TESTED-LOG.md; kết quả lệnh không lưu trong repo và chưa kiểm lại). Đã biết và chấp nhận.
- Không có PIN: nút Dừng tắt bộ lọc chỉ bằng một lần chạm. Trẻ em cầm được điện thoại có thể tắt bộ lọc, xóa chứng chỉ, hoặc dùng trình duyệt khác.
- Ứng dụng giữ một báo thức chính xác (exact alarm) để tự khởi động lại: mỗi 5 phút khi bộ lọc đang chạy, mỗi 60 giây khi bộ lọc đang tắt hoặc khi bật "Chặn các đường kết nối không qua VPN". Loại này bị Google Play hạn chế. Bản này dành để sideload, không dành cho Google Play.
- Pin bị hạn chế: nếu mức dùng pin của YTFocus đặt là Hạn chế (Restricted), hệ thống có thể dừng bộ lọc và chặn bộ canh chừng khởi động lại; màn hình chính hiện "Giới hạn pin có thể dừng bộ lọc." kèm thao tác để cho phép pin không hạn chế.
- Trình tiết kiệm dữ liệu có thể chặn kết nối của ứng dụng khi YTFocus chưa nằm trong danh sách ngoại lệ; màn hình chính hiện "Trình tiết kiệm dữ liệu có thể chặn YTFocus." kèm thao tác để cho phép dữ liệu không hạn chế.
- Hồ sơ công việc: bộ lọc chỉ phủ hồ sơ nơi nó được cài; ứng dụng trong hồ sơ công việc không bị lọc bởi bản cài ở hồ sơ cá nhân (Android chạy một VPN cho mỗi hồ sơ).
- Trang mà YouTube trả về bằng kiểu nén không được hỗ trợ, bị hỏng, vượt giới hạn kích thước (6 MiB với HTML, 4 MiB với JSON), dùng hết hạn mức bộ nhớ, hoặc có dữ liệu trang mà bộ lọc không sửa được sẽ tải không qua bộ lọc. Trang "Trạng thái" của màn hình chính đếm chúng: "Trang hiển thị chưa được lọc: N" cho cả trang, "Phản hồi chưa được lọc: N" cho các phản hồi JSON.
- QUIC tới địa chỉ YouTube bị chặn (24 giờ mỗi địa chỉ) để trình duyệt quay về TCP mà bộ lọc đọc được; UDP của các trang khác vẫn được chuyển tiếp. Chỉ có test tự động, chưa đo trên điện thoại.
- Content-Security-Policy: proxy chỉ gỡ header này trên HTML của YouTube mà nó chèn mã vào, không gỡ trên các phản hồi khác. Đây là gỡ có phạm vi, không phải nonce.
- 29 công tắc chỉ được kiểm bằng test jsdom và JVM. Mỗi công tắc có luật CSS đều được kiểm từ cờ tới class tới display:none (tools/toggle-effect-test.js) trên một phần tử dựng tay, nên phép kiểm đó không chứng minh YouTube còn dùng phần tử ấy. Bốn công tắc không có test nào nêu tên class CSS của chúng (Shorts, Thông báo, Khám phá, Chú thích), theo lệnh grep đứng sau bảng toggle-status; đó không phải bằng chứng rằng không có test nào bao phủ chúng. "Thêm từ YouTube" chỉ có trên bản máy tính và chưa được kiểm chứng. Công tắc "Kết quả không liên quan" bật theo mặc định; công tắc "Ẩn mục gợi ý khi tìm" tắt theo mặc định. Xem docs/toggle-status.md.
- Giao diện tối: chưa kiểm bằng ảnh chụp trên phiên bản này. Ảnh chụp tối gần nhất là của ứng dụng 1.16.
- Nếu chứng chỉ bị xóa hoặc dữ liệu ứng dụng bị xóa, YouTube hiện lỗi chứng chỉ cho tới khi cài lại chứng chỉ (xem các bước cài trong README). Sau 3 lần bắt tay TLS thất bại trong 5 phút cho một máy chủ, bộ lọc cho máy chủ đó đi qua mà không lọc trong 5 phút (rồi 10, 20, 40 và 60 phút nếu lỗi vẫn tiếp diễn).

## Cài đặt
Xem README. Tóm tắt: cài APK, mở ứng dụng, cài chứng chỉ từ Cài đặt, chấp nhận hộp thoại VPN, đặt mức dùng pin là Không hạn chế, tắt DNS bảo mật (Secure DNS) trong trình duyệt. Samsung Galaxy: nếu Android chặn việc cài APK, tắt Tự động chặn (Auto Blocker) tại Cài đặt > Bảo mật và quyền riêng tư > Tự động chặn rồi cài lại (theo trang hỗ trợ của Samsung, chưa thử trên máy Samsung thật).
