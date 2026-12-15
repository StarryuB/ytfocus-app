# Ghi chú phát hành YTFocus 1.0 (BẢN NHÁP)

Đây là bản ra mắt: versionName 1.0, versionCode 78.

Build: version 1.0 (versionCode 78), commit 14b5978f9, APK sha256 95545f6c6990b7058641d8bef1b69eae04e44ebe779f5e7827812391c47de7de, 3306345 byte, sha256 chứng chỉ ddaa4797c51f2385fd70320979ad6e33e682fa73e61dbb98012c121de1a868, đóng gói và ký bởi tools/release.sh trên rig-a, ngày 2026-12-14; dựng hai lần, cả hai lần cùng sha256.
Độ ổn định: bản này chưa có lần chạy 48 giờ trên máy ảo (máy ảo mất đường tạo tunnel ở kernel, xem bảng chưa kiểm bên dưới). Kết quả test tự động của bản này: bộ check node, bộ cổng tài liệu, nhóm fill, bộ JVM chọn lọc và dom-fuzz đều xanh (`tools/postmerge-check.sh`). Đây là kết quả trên máy ảo và trên test, không phải kết quả trên điện thoại thật (xem bên dưới).

## Chức năng
Lọc youtube.com trong Chrome (bản thường, Beta, Dev, Canary) và Cromite trên Android: 29 công tắc ẩn thành phần trang (trong đó 21 cái bật sẵn; tên hiện trên màn hình (Shorts, Thông báo, Khám phá, Chú thích) là tên dùng trong tài liệu này), chặn theo từ khóa trên tiêu đề và tên kênh (không phân biệt hoa thường và dấu; dấu `=` ở đầu nghĩa là đúng-từ với mọi hệ chữ, nên `=game` khớp "game" chứ không khớp "gamer", còn muốn khớp bên trong một từ dài thì gõ từ đó không có dấu `=`), và Chủ đề (Chỉ hiện / Ẩn; kênh khớp theo nguyên từ trong tên kênh, nên "TED" cũng ẩn "TED-Ed"). Giao diện tiếng Anh và tiếng Việt, sáng và tối. Danh sách lọc được tải riêng với ứng dụng, xác minh bằng chữ ký, có bản đóng gói sẵn làm dự phòng.

## Đã sửa từ 1.66
Những gì thay đổi, nói đơn giản:
- Bộ lọc không còn chết ở trang tìm kiếm: m.youtube.com bật Trusted Types, và lệnh ghi `innerHTML` trong script ném lỗi trước khi phần lọc còn lại chạy. Giờ node được dựng bằng createElementNS/setAttribute, và một lượt quét lỗi được bắt và ghi log thay vì dừng im lặng. (1.58)
- Từ khoá khớp cả tên kênh trên trang kênh, nơi tiêu đề của thẻ chính là tên kênh.
- Thẻ quảng cáo trong kết quả tìm kiếm cũng bị chấm theo luật từ khoá, không còn được bỏ qua.
- Cột sidebar của trang xem trên mobile (`ytm-single-column-watch-next-results-renderer`) được công tắc sidebar ẩn lại.
- Panel Up next nằm ngoài màn hình kết thúc được công tắc màn hình kết thúc ẩn.
- Wizard không còn kẹt ở bước VPN: khi hộp thoại VPN bị từ chối, màn hình hiện một dòng rõ ràng và đường đi tiếp.
- Cờ bỏ qua không mất khi thoát ứng dụng, nên bước chứng chỉ đã bỏ qua vẫn giữ trạng thái bỏ qua.
- Short bị chặn được ẩn trước 2,5 giây rồi mới bỏ qua, không còn hiện ra một nhịp.
- Short đáng bị chặn vì kênh của nó giờ được bỏ qua. Tên kênh tới reel chậm hơn tiêu đề khoảng 150 ms, nên kênh của reel được đọc ba cách (chữ trong thẻ a, aria-label hoặc title, handle trong href) và reel đã có tiêu đề mà chưa có tên kênh được giữ tới 300 ms. Sau khi sửa, 0 trong 9 mẫu còn nằm trên màn hình, bị bỏ qua sau 464 ms, và Short của kênh được phép không bị ẩn. (`tools/shorts-skip-test.js`)
- Trang kênh mà mọi video đều bị lọc vẫn cuộn được và vẫn tải tiếp. Trang kênh liệt kê video bằng đúng mẫu thẻ của feed trang chủ nhưng không có sentinel continuation trong DOM, nên vòng lặp đệm không đặt được spacer: trang trắng ở scrollRange 0 và YouTube không gửi lô tiếp (808/808 thẻ bị ẩn trên /@MrBeast/videos). Phép kiểm sentinel giờ chỉ bỏ qua trang kênh (/@handle, /c/, /channel/, /user/) và ứng dụng không vẽ chữ nào ở đó. Sau khi sửa, cùng trang đó có spacer bật, scrollRange 458, chiều cao tài liệu 1373 px, và feed từ 570 lên 808 thẻ. Tìm kiếm và trang chủ không đổi: tìm "music" 301 đến 324 thẻ mỗi lần chạy, 0 bỏ sót, 0 chưa chấm, 0 nháy. (đo trên trang thật bằng Chromium 154 ở m.youtube.com; được ghim bởi `tools/channel-page-fill-test.js`)
- Việc xử lý khi cuộn giảm 93-95% trên các trang đã đo, nên danh sách dài vẫn mượt.
- Bộ lọc JSON nhanh hơn: 10,07 ms xuống 3,26 ms ở p95 trên phản hồi youtubei 202 KB, đầu ra giống từng byte (144/144).
- Mọi bề mặt Shorts mà bộ lọc tìm thấy đều bị ẩn: 251 bề mặt trên 32 trong 62 trang đã chụp, không còn cái nào hiện, và 39 cụm ở trang Shorts của kênh. (`tools/shorts-sweep-test.js`)
- Mọi phần tử màn hình kết thúc và thẻ kết thúc đều bị ẩn: 111 phần tử màn hình kết thúc và 28 thẻ kết thúc trên 62 bản chụp, không còn cái nào hiện, và tắt công tắc thì chúng hiện lại. (`tools/endscreen-sweep-test.js`)
- Luật kệ và quảng cáo phủ đúng phạm vi của chúng: 107 phần tử trong phạm vi trên 21 trong 62 trang đã chụp, 102 bị luật ẩn và 4 đã bị YouTube ẩn, 0 khớp ngoài phạm vi. (`tools/inapt-sweep-test.js`)
- Chi phí khởi động đo trên máy: 69-94 ms từ lúc tiến trình bắt đầu tới khung hình đầu tiên, và 154-241 ms cho ActivityTaskManager Displayed, với Filters.init tốn 5-10 ms. Đây là số đo ghi trong chú thích của `app/src/test/java/com/ytfocus/app/ui/StartupMainThreadPinTest.kt`; test đó ghim hình dạng đường khởi động chứ không phải thời gian, nên không có kiểm tự động nào ràng buộc các số này.
- Khởi động lại máy hay cài đè bản mới vẫn bật lại bộ lọc khi người dùng đã bật lần cuối, không chỉ khi cờ armed còn: cổng đọc một cờ đồng bộ mà chỉ hai thao tác Bật bộ lọc và Dừng đổi.
- Thời gian chờ dựng lại tunnel đếm bằng đồng hồ đơn điệu và bị chặn trên ở 60 giây, nên đổi giờ hệ thống lùi lại không còn làm tunnel không dựng lại.
- Tạm dừng vì chứng chỉ tự hết trong 10 giây một khi kho chứng chỉ của Android đã có CA.

## Các thay đổi cũ vẫn có trong bản này
- Màn hình chính hiện một ghi chú khi không thấy thẻ video trên nhiều trang ("YouTube có thể đã đổi giao diện: không thấy thẻ video trên nhiều trang. Một số video có thể chưa được lọc.").
- Nếu ứng dụng không tạo được chứng chỉ cho một trang, trang đó tải không qua bộ lọc thay vì lỗi.
- Sau 3 lần bắt tay TLS thất bại trong 5 phút cho một máy chủ, bộ lọc để máy chủ đó đi qua không lọc trong 5 phút (rồi 10, 20, 40 và 60 phút nếu lỗi vẫn tiếp diễn), và màn hình chính hiện "Trình duyệt chưa tin. Chạm để sửa."
- Trường hợp "Chặn các đường kết nối không qua VPN": sau 3 lần khởi động lại thất bại, ứng dụng đăng một thông báo mở cài đặt VPN.
- Trang "Trạng thái" đếm số trang hiển thị chưa được lọc và số phản hồi JSON chưa được lọc.
- Header content-security-policy chỉ bị gỡ trên HTML của YouTube mà ứng dụng chèn mã vào.
- DNS: truy vấn của trình duyệt đi tới 8.8.8.8, rồi 1.1.1.1, rồi DNS của chính mạng. Truy vấn IPv6 cho tên YouTube được trả lời "không có địa chỉ", nên YouTube tải qua IPv4. Tải danh sách lọc thất bại được thử lại sau 1 giờ. Kết nối thường không gửi gì trong 30 giây thì bị đóng. Tối đa 128 đường hầm cùng lúc. Nút Dừng gửi lệnh theo cách Android chấp nhận. Bộ chuyển tiếp (relay) không bao giờ chuyển mã xác thực proxy của chính ứng dụng (header X-YTF-Auth) tới trang web.

## Sau khi khởi động lại máy
Khi Android còn giữ quyền VPN, ứng dụng tự bật lại bộ lọc sau khi khởi động lại máy. Một số hãng điện thoại xoá quyền VPN khi khởi động lại: khi đó ứng dụng đăng thông báo "Android reset the VPN permission. Tap to turn the filter back on." và bấm một lần là bật lại. Đây là hành vi của nền tảng, không phải lỗi của ứng dụng.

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
| A8 | Chrome bản thường chạy trên máy ảo: mới chỉ dùng Cromite, nên cách Chrome xử lý đúng những trang đó vẫn chưa đo |
| A9 | hideChat và hideNotifications: chưa có trang đã đăng nhập nào có live chat hay nút thông báo được ghi lại, nên cả hai công tắc chưa được kiểm |

## Giới hạn đã biết
- Chỉ Chrome (bản thường, Beta, Dev, Canary) và Cromite được lọc. Ứng dụng YouTube thì không. Nếu chưa cài trình duyệt nào trong số này, bộ lọc không bật và màn hình chính hiện "Chưa cài Chrome (bản thường, Beta, Dev, Canary) hay Cromite. Bộ lọc chưa bật." kèm nút "Tải Chrome".
- DNS của trình duyệt đi qua ứng dụng tới 8.8.8.8 rồi 1.1.1.1 bằng DNS thường, không mã hóa (UDP và TCP), cho mọi trang, không chỉ YouTube; nếu cả hai đều lỗi, ứng dụng dùng DNS của mạng. Máy chủ vừa trả lời gần nhất được thử trước ở truy vấn kế tiếp. Truy vấn IPv6 cho tên miền YouTube được trả lời "không có địa chỉ" để YouTube tải qua IPv4. Chưa đo trên điện thoại thật có IPv6.
- Danh sách lọc đóng gói trong bản này là phiên bản 17. Danh sách tải về chỉ được chấp nhận khi có chữ ký ECDSA P-256 hợp lệ trên đúng từng byte, và bản cache được kiểm lại mỗi lần khởi động; bản đóng gói không được kiểm chữ ký, vì nó nằm trong APK đã ký. Danh sách đã xuất bản trên StarryuB/ytfocus-filters hiện là phiên bản 3; bản 17 sẽ được xuất bản lại cùng lần phát hành 1.0 này. Ứng dụng chỉ dùng danh sách tải về khi phiên bản của nó cao hơn bản đóng gói, nên v3 không thay thế được. Nếu một danh sách xuất bản chưa được ký, ứng dụng bỏ qua nó và giữ danh sách đóng gói: lọc vẫn hoạt động, chỉ bản cập nhật xuất bản bị ảnh hưởng.
- Khóa riêng của chứng chỉ là một tệp trong bộ nhớ riêng của ứng dụng, không nằm trong Android Keystore. Chứng chỉ bị giới hạn ở youtube.com bằng Name Constraints (kiểm bằng OpenSSL ngày 2026-12-04, xem docs/TESTED-LOG.md; kết quả lệnh không lưu trong repo và chưa kiểm lại). Đã biết và chấp nhận.
- Không có PIN: nút Dừng tắt bộ lọc chỉ bằng một lần chạm. Trẻ em cầm được điện thoại có thể tắt bộ lọc, xóa chứng chỉ, hoặc dùng trình duyệt khác.
- Ứng dụng giữ một báo thức chính xác (exact alarm) để tự khởi động lại: mỗi 5 phút khi bộ lọc đang chạy, mỗi 60 giây khi bộ lọc đang tắt hoặc khi bật "Chặn các đường kết nối không qua VPN". Loại này bị Google Play hạn chế. Bản này dành để sideload, không dành cho Google Play.
- Pin bị hạn chế: nếu mức dùng pin của YTFocus đặt là Hạn chế (Restricted), hệ thống có thể dừng bộ lọc và chặn bộ canh chừng khởi động lại; màn hình chính hiện "Giới hạn pin có thể dừng bộ lọc." kèm thao tác để cho phép pin không hạn chế.
- Trình tiết kiệm dữ liệu có thể chặn kết nối của ứng dụng khi YTFocus chưa nằm trong danh sách ngoại lệ; màn hình chính hiện "Trình tiết kiệm dữ liệu có thể chặn YTFocus." kèm thao tác để cho phép dữ liệu không hạn chế.
- Hồ sơ công việc: bộ lọc chỉ phủ hồ sơ nơi nó được cài; ứng dụng trong hồ sơ công việc không bị lọc bởi bản cài ở hồ sơ cá nhân (Android chạy một VPN cho mỗi hồ sơ).
- Trang mà YouTube trả về bằng kiểu nén không được hỗ trợ, bị hỏng, vượt giới hạn kích thước (6 MiB với HTML, 4 MiB với JSON), dùng hết hạn mức bộ nhớ, hoặc có dữ liệu trang mà bộ lọc không sửa được sẽ tải không qua bộ lọc. Trang "Trạng thái" của màn hình chính đếm chúng: "Trang hiển thị chưa được lọc: N" cho cả trang, "Phản hồi chưa được lọc: N" cho các phản hồi JSON.
- QUIC tới địa chỉ YouTube bị chặn (24 giờ mỗi địa chỉ) để trình duyệt quay về TCP mà bộ lọc đọc được; UDP của các trang khác vẫn được chuyển tiếp. Chỉ có test tự động, chưa đo trên điện thoại.
- Content-Security-Policy: proxy chỉ gỡ header này trên HTML của YouTube mà nó chèn mã vào, không gỡ trên các phản hồi khác. Đây là gỡ có phạm vi, không phải nonce.
- 29 công tắc chỉ được kiểm bằng test jsdom và JVM. Mỗi công tắc có luật CSS đều được kiểm từ cờ tới class tới display:none (tools/toggle-effect-test.js) trên một phần tử dựng tay, nên phép kiểm đó không chứng minh YouTube còn dùng phần tử ấy. Một công tắc không có test nào nêu tên class CSS của nó (Thông báo), theo lệnh grep đứng sau bảng toggle-status; đó không phải bằng chứng rằng không có test nào bao phủ nó. Chú thích đã có bản quét ngày 2026-12-14 (tools/watchmeta-sweep-test.js). "Thêm từ YouTube" chỉ có trên bản máy tính và chưa được kiểm chứng. Công tắc "Kết quả không liên quan" bật theo mặc định; công tắc "Ẩn mục gợi ý khi tìm" tắt theo mặc định. Xem docs/toggle-status.md.
- Giao diện tối: chưa kiểm bằng ảnh chụp trên phiên bản này. Ảnh chụp tối gần nhất là của ứng dụng 1.16.
- Nếu chứng chỉ bị xóa hoặc dữ liệu ứng dụng bị xóa, YouTube hiện lỗi chứng chỉ cho tới khi cài lại chứng chỉ (xem các bước cài trong README). Sau 3 lần bắt tay TLS thất bại trong 5 phút cho một máy chủ, bộ lọc cho máy chủ đó đi qua mà không lọc trong 5 phút (rồi 10, 20, 40 và 60 phút nếu lỗi vẫn tiếp diễn).
- Gỡ ứng dụng không xoá chứng chỉ mà nó đã cài. CA của YTFocus vẫn nằm trong danh sách chứng chỉ người dùng (Cài đặt > Bảo mật > Mã hoá và thông tin xác thực > Chứng chỉ người dùng) sau khi ứng dụng đã bị gỡ: đo trên máy, trước khi gỡ 1 chứng chỉ và sau khi gỡ vẫn 1 chứng chỉ đó, danh sách không đổi. Muốn bỏ thì xoá tay ở đó.

## Cài đặt
Xem README. Tóm tắt: cài APK, mở ứng dụng, cài chứng chỉ từ Cài đặt, chấp nhận hộp thoại VPN, đặt mức dùng pin là Không hạn chế, tắt DNS bảo mật (Secure DNS) trong trình duyệt. Samsung Galaxy: nếu Android chặn việc cài APK, tắt Tự động chặn (Auto Blocker) tại Cài đặt > Bảo mật và quyền riêng tư > Tự động chặn rồi cài lại (theo trang hỗ trợ của Samsung, chưa thử trên máy Samsung thật).

Sau khi cài chứng chỉ, phải đóng hẳn trình duyệt rồi mở lại trước khi thử: trình duyệt đọc kho chứng chỉ tin cậy lúc khởi động, nên trang mở ngay sau khi cài vẫn tải mà chưa bị lọc (trang không có `ytf-css`) và cùng trang đó được lọc sau khi mở lại. Đo trên Cromite với m.youtube.com/results?search_query=french: lần đầu css 0, sau khi mở lại css 1. Đây là hành vi của trình duyệt, không phải lỗi của ứng dụng.
