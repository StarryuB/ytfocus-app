# YTFocus

Ứng dụng Android miễn phí (MIT) lọc youtube.com trong trình duyệt trên điện thoại. Ẩn các phần của trang (Shorts, trang chủ, video đề xuất, bình luận và nhiều thứ khác) và gỡ video có tiêu đề hoặc tên kênh khớp từ khóa bạn chọn.

[English](README.md) | Tiếng Việt

| | | | |
|---|---|---|---|
| ![Màn hình chính, tối (giao diện tiếng Anh)](docs/screenshots/dark-home-en.jpg) | ![Chủ đề, tối (giao diện tiếng Anh)](docs/screenshots/dark-topics-en.jpg) | ![Màn hình chính, tiếng Việt](docs/screenshots/light-home-vi.jpg) | ![Ẩn thành phần trang](docs/screenshots/light-elements-vi.jpg) |

Ảnh chụp: máy ảo Android 14, cỡ chữ 1.3. Không phải điện thoại thật. Ảnh chụp trước khi có bảng màu tối kiểu Hex và trang Trạng thái, chưa chụp lại. Một số nhãn trong ảnh cũ hơn chuỗi hiện tại (hàng chứng chỉ, ba tên công tắc trong ảnh tiếng Việt).

## Ứng dụng làm gì

- **Ẩn thành phần trang**: 29 công tắc, 21 bật sẵn, trong 5 nhóm. Trang chủ và tìm kiếm: Ẩn Shorts; Ẩn đề xuất Trang chủ; Ẩn kết quả không liên quan; Ẩn mục gợi ý khi tìm; Ẩn Khám phá và Thịnh hành; Ẩn mục “Thêm từ YouTube”; Ẩn trang Kênh đăng ký; Mở Kênh đăng ký làm Trang chủ. Trang xem: Ẩn thanh bên video; Ẩn video gợi ý; Ẩn màn hình kết thúc; Ẩn thẻ cuối video; Ẩn Mix; Ẩn danh sách phát; Ẩn thông tin video; Ẩn nút thích và chia sẻ; Ẩn tên kênh và nút Đăng ký; Ẩn mô tả video; Tắt tự động phát; Tắt chú thích. Bình luận và trò chuyện: Ẩn bình luận; Ẩn ảnh đại diện bình luận; Lọc từ khóa trong bình luận; Ẩn chat trực tiếp. Bán hàng và quảng bá: Ẩn hàng hóa, vé, ưu đãi; Ẩn mục gây quỹ. Ứng dụng: Ẩn thanh trên cùng; Ẩn thông báo; Chỉ hiện trên trang kênh.
- **Chặn theo từ khóa**: thẻ video biến mất khi tiêu đề hoặc tên kênh khớp. Không phân biệt hoa thường và dấu.
- **Chủ đề**: một chủ đề là danh sách từ khóa và kênh kèm chế độ. *Ẩn* gỡ video khớp. *Chỉ hiện* giữ video khớp và ẩn phần còn lại. Mẫu có sẵn: Lập trình và Học tập (Chỉ hiện), Game, Drama và câu view (Ẩn). Sửa và thêm chủ đề trong Màn hình chính > Chủ đề.
- Giao diện tiếng Anh và tiếng Việt, sáng và tối.

## Hỏi nhanh

- **Ứng dụng có đọc mật khẩu của tôi không?** Chỉ các trang youtube.com bị giải mã. Mọi trang khác trong Chrome hoặc Cromite, kể cả ngân hàng, đi qua dưới dạng đường hầm đã mã hóa: ứng dụng chỉ thấy tên trang và lượng dữ liệu, không thấy nội dung. Với youtube.com, ứng dụng xử lý lưu lượng ngay trên máy bạn, gồm cả cookie YouTube nếu bạn đăng nhập. Ứng dụng không lưu chúng, không ghi chúng vào nhật ký và không gửi chúng đi đâu. Ứng dụng YouTube trên điện thoại không được lọc, chỉ YouTube mở trong Chrome hoặc Cromite.
- **Tắt thế nào?** Mở YTFocus rồi chạm "Tắt bộ lọc" ở Màn hình chính, hoặc chạm "Dừng" trong thông báo "YTFocus đang lọc YouTube". VPN dừng. Nếu bạn đã bật "Chặn các đường kết nối không qua VPN" trong Android, điện thoại không có mạng cho tới khi bạn bật lại bộ lọc hoặc tắt mục chặn đó.
- **Sao biết đang chạy?** Màn hình chính ghi "Bộ lọc đang bật". Sau khi bạn mở YouTube trong Chrome hoặc Cromite, nó còn ghi đã lọc bao nhiêu trang và trang gần nhất cách đây bao lâu.
- **Chứng chỉ dùng được cho trang nào?** Chứng chỉ được tạo để chỉ có hiệu lực cho youtube.com và các tên miền con của nó. Quy tắc này nằm ngay trong chứng chỉ, nên nó không dùng được cho ngân hàng hay trang khác. Khóa riêng của chứng chỉ nằm trong bộ nhớ riêng của ứng dụng và không được sao lưu.

## Cài đặt

1. Cài APK bản phát hành (cần Android 11 trở lên) rồi mở YTFocus. Nếu Android hỏi, cho phép cài từ ứng dụng bạn dùng để mở APK. Trình hướng dẫn có ba bước: cho phép thông báo, cài chứng chỉ, bật bộ lọc.
   - Samsung Galaxy: nếu Android chặn việc cài APK, hãy tắt Tự động chặn (Auto Blocker) tại Cài đặt > Bảo mật và quyền riêng tư > Tự động chặn, rồi cài lại. Thông tin lấy từ trang hỗ trợ của Samsung, chưa thử trên máy Samsung thật.
2. **Chứng chỉ.** Lần đầu chạy, YTFocus tạo chứng chỉ riêng trên máy bạn và lưu `YTFocus-CA-<hash>.pem` vào Tải xuống. Chứng chỉ là một tệp nhỏ báo cho trình duyệt tin YTFocus khi mở youtube.com; thiếu nó, trình duyệt từ chối các trang YTFocus lọc. Android bắt buộc bạn tự cài, một lần. Trong ứng dụng, chạm Chứng chỉ > Cài chứng chỉ trong cài đặt: trên Android 11 trở lên nút mở Cài đặt bảo mật của Android, trên Android 10 trở xuống nút mở trình cài:
   - Android 14 trở lên: Cài đặt > Bảo mật và quyền riêng tư > Các chế độ khác về bảo mật và quyền riêng tư (hoặc Chế độ cài đặt bảo mật khác) > Mã hóa và thông tin xác thực > Cài đặt chứng chỉ > Chứng chỉ CA > Vẫn cài đặt > `YTFocus-CA-<hash>.pem`. Android 11 đến 13: Mã hóa và thông tin xác thực > Cài đặt chứng chỉ > Chứng chỉ CA > Vẫn cài đặt > `YTFocus-CA-<hash>.pem`.
   - Honor / MagicOS (theo chữ trong ứng dụng, chưa thử trên máy Honor thật): Cài đặt > Bảo mật > Cài đặt khác > Mã hóa và thông tin xác thực > Cài đặt từ bộ nhớ > Chứng chỉ CA, rồi chọn `YTFocus-CA-<hash>.pem`.
   - Nếu không thấy hoặc không chạm được "Cài đặt chứng chỉ", quản trị viên của thiết bị (cơ quan hoặc trường học) có thể đã chặn. Hãy hỏi họ.
   - Cromite bỏ qua chứng chỉ người dùng nếu mục “allow-user-certificates” chưa bật (chrome://flags, tìm “user certificate”). Bật mục đó rồi khởi động lại Cromite. Vẫn lỗi? Tắt “Sử dụng DNS bảo mật” trong Quyền riêng tư và bảo mật.
   - Nếu Android yêu cầu khóa màn hình, hãy đặt trước. Nếu danh sách loại không có "Chứng chỉ CA", hãy chọn loại chứng chỉ CA.
   - Chứng chỉ chỉ có hiệu lực cho youtube.com và các tên miền con. Giới hạn này (Name Constraints) nằm sẵn trong chứng chỉ; kiểm bằng OpenSSL ngày 2026-12-04, kết quả không được lưu và chưa kiểm lại. Các trang khác không bị giải mã.
3. **VPN.** Bật bộ lọc và chấp nhận hộp thoại VPN của Android (hỏi một lần). VPN chỉ chạy trên máy: nó đưa lưu lượng của trình duyệt vào một bộ lọc nhỏ trong ứng dụng (proxy cục bộ). Sau đó mở YouTube trong Chrome hoặc Cromite.
4. **Pin.** Đặt mức dùng pin của ứng dụng là Không hạn chế để Android không tắt ứng dụng. Nút mở trang thông tin ứng dụng: chọn mục pin (từ Android 14 trở lên là mục mức dùng pin của ứng dụng), rồi Không hạn chế. Nếu trang đó không mở, nút mở danh sách Tối ưu hóa pin, nơi chọn Không được tối ưu hóa. Một số máy (Honor, Xiaomi và hãng khác) có thêm một cài đặt của hãng, thường tên là Tự khởi động, Khởi chạy ứng dụng hoặc Ứng dụng được bảo vệ. Nếu bộ lọc cứ bị tắt, hãy cho phép YTFocus ở đó nữa (chưa thử trên máy Honor hay Xiaomi). Nếu ứng dụng vẫn bị tắt, bộ canh chừng (watchdog), một bộ hẹn giờ trong ứng dụng, sẽ khởi động lại bộ lọc đang chạy ở lần kiểm tra kế tiếp, chậm nhất 5 phút sau. Khi bật "Chặn các đường kết nối không qua VPN", chậm nhất 1 phút. Ở lần đầu dịch vụ tự kết thúc, và khi bạn vuốt ứng dụng khỏi màn hình đa nhiệm, bộ lọc chạy lại sau vài giây. Nếu việc khởi động lại cứ thất bại, hoặc dịch vụ cứ tự kết thúc lặp lại, khoảng cách tăng từ 1 phút lên 2, 4, 8 rồi 10 phút (mỗi phút khi bật "Chặn các đường kết nối không qua VPN"). Sau khi khởi động lại máy hoặc cập nhật ứng dụng, nếu bộ lọc đang bật thì nó tự chạy lại sau khoảng 20 giây. Cảnh báo và thông báo nằm trong các kênh "Cảnh báo YTFocus" và "Thông báo YTFocus": "Bộ lọc đã dừng" khi VPN tự dừng; "Không tự bật lại" khi không đặt được hẹn giờ khởi động lại; "Bật lại YTFocus" khi Android đã đặt lại quyền VPN; "Mạng bị chặn" khi bộ lọc không bật được và Android chặn kết nối khi không có VPN; "Thiếu trình duyệt" khi chưa cài Chrome hay Cromite; "Không có IPv4" khi mạng chỉ có IPv6; "Bộ lọc cần chứng chỉ" khi chứng chỉ mới đã thay chứng chỉ cũ mà trình duyệt chưa tin. Chạm vào cảnh báo để mở ứng dụng; riêng "Mạng bị chặn" mở cài đặt VPN.
5. **DNS bảo mật.** DNS bảo mật là cách trình duyệt tự tra tên miền có mã hóa, và nó bỏ qua bộ lọc. Tắt DNS bảo mật trong trình duyệt (Chrome / Cromite: Cài đặt > Quyền riêng tư và bảo mật > Sử dụng DNS bảo mật), và đặt DNS riêng tư của Android là Tắt hoặc Tự động. Nếu không, trang có thể lỗi `ERR_NAME_NOT_RESOLVED`.

Gỡ: tắt bộ lọc, xóa "YTFocus CA" trong Mã hóa và thông tin xác thực > Thông tin xác thực người dùng, rồi gỡ ứng dụng. Android giữ chứng chỉ đã cài cho đến khi bạn xóa, nên đừng bỏ qua bước đó. Tắt bộ lọc thì VPN dừng; gỡ ứng dụng thì mục VPN bị xóa.

## Cách dùng

**Ẩn thành phần trang**: Màn hình chính > Ẩn thành phần trang. Mỗi công tắc có hiệu lực ngay và được nhớ.

**Trạng thái**: Màn hình chính hiện tối đa hai ghi chú, và chỉ cho điều cần chú ý. Ghi chú về điều làm bộ lọc ngừng hoạt động đứng trước: thiếu chứng chỉ, trình duyệt chưa tin chứng chỉ, mạng bị chặn khi bộ lọc tắt, và chứng chỉ đã hết hạn. Mục cuối được đẩy lên nhóm này từ nhóm bên dưới. Sau đó là điều có thể làm bộ lọc yếu đi, theo thứ tự: chưa lọc trang YouTube nào, bố cục YouTube có thể đã đổi, chứng chỉ sắp hết hạn hoặc đã hết hạn, giới hạn pin. Tiếp đến là Trình tiết kiệm dữ liệu, DNS riêng tư dùng tên máy chủ, thông báo đang tắt (chạm để mở cài đặt thông báo), phát hiện proxy Wi-Fi. Cuối cùng là danh sách lọc chưa cập nhật được (bị từ chối hoặc 14 ngày chưa làm mới; chạm để thử lại). Nếu không đủ chỗ, hàng Trạng thái kèm số lượng ("thêm N") mở trang Trạng thái. Trang này liệt kê tất cả các ghi chú. Sau đó là thông tin thuần: số kết nối dùng ECH nên không được lọc (ECH là kiểu mã hóa che tên trang; xem mục Giới hạn). Còn lại: số trang đã lọc, trang hiển thị chưa được lọc, DNS bảo mật bị chặn, bỏ qua lọc. Trang làm mới mỗi 5 giây khi bộ lọc chạy. Trang Chứng chỉ hiện trạng thái và ngày hết hạn.

**Đặt lại danh sách lọc**: Màn hình chính > Ngôn ngữ > Đặt lại danh sách lọc xóa danh sách đã tải và quay về danh sách đóng gói trong ứng dụng. Danh sách đó được dùng cho tới lần kiểm tra kế tiếp (mở ứng dụng là kiểm tra ngay), rồi danh sách đã đăng mới hơn sẽ được tải lại. Hoàn tác hiện trong 5 giây, chỉ khi có danh sách đã tải để xóa.

**Bàn phím**: với bàn phím rời, Tab và Shift+Tab chuyển giữa các ô nhập, Space bấm hàng, nút hoặc công tắc đang chọn, và Esc trước hết thoát khỏi ô nhập, rồi mới quay lại.

**Chặn theo từ khóa**: Màn hình chính > Chặn theo từ khóa. Mỗi dòng một quy tắc.

| Dòng | Khớp |
|---|---|
| `minecraft` | tiêu đề hoặc tên kênh có chứa từ đó |
| `=game` | chỉ nguyên từ "game", không phải "gamer" |
| `^top 10` | tiêu đề hoặc tên kênh bắt đầu bằng cụm đó |

Không phân biệt hoa thường và dấu, nên `nhac` và `nhạc` là một. Biến thể độ rộng và kiểu chữ (chữ toàn chiều rộng, chữ trong vòng tròn hoặc in đậm toán học, chữ ghép) cũng được gộp. Ngoài ra, đ tính là d, ß là ss, ς cuối từ là σ, và ký tự định dạng vô hình bị bỏ. Tìm kiếm có chứa từ bị chặn sẽ hiện thông báo "Kết quả đã bị ẩn" thay vì trang trống. Mở thẳng liên kết video bị chặn sẽ hiện trang kiểu "Video không khả dụng". Chữ của thông báo theo ngôn ngữ của trang YouTube.

**Ghi chú trên trang**: khi bộ lọc đã ẩn hết mọi video cho tới lúc này và còn video đang tải thêm, một dòng nhỏ `Filtering…` hiện ở cuối trang YouTube (tiếng Việt `Đang lọc…`). Nếu mọi video của danh sách Trang chủ, Kênh đăng ký hoặc video liên quan ở trang xem vẫn bị ẩn khoảng 3 giây, danh sách hiện một dòng `Hidden by YTFocus filter` (tiếng Việt `Đã ẩn bởi bộ lọc YTFocus`). Cả hai dòng đều không hiện khi thông báo "Kết quả đã bị ẩn" đang hiện.

**Chủ đề**: Màn hình chính > Chủ đề. Chọn mẫu có sẵn hoặc Thêm chủ đề, nhập từ khóa (cùng cú pháp) và kênh (khớp nguyên từ trên tên kênh: "TED" cũng khớp "TED-Ed" và "TED Talks"), chọn Chỉ hiện hoặc Ẩn. Khi có chủ đề Chỉ hiện đang bật, video chỉ được giữ nếu khớp một chủ đề. Ẩn được ưu tiên hơn Chỉ hiện. Chủ đề Chỉ hiện bị bỏ qua ở trang kênh, trừ khi bật "Chỉ hiện trên trang kênh". Xóa chủ đề gỡ chủ đề ngay và hiện Hoàn tác trong 5 giây (lâu hơn nếu thời gian chờ trợ năng của Android đặt dài hơn).

**Nơi chủ đề Chỉ hiện không áp dụng**: trong Thư viện, Lịch sử và danh sách phát của chính bạn (mọi trang danh sách phát, kể cả danh sách mở từ một kênh). Ở trang kênh cũng vậy, trừ khi bật công tắc nói trên. Khi bạn cuộn cũng vậy: phần tải thêm của Thư viện, Lịch sử hoặc trang kênh theo quy tắc của trang bạn đang cuộn. Một lượt tìm kiếm, hay danh sách cạnh video, bắt đầu từ trang kênh hoặc Thư viện là một trang mới và được lọc như bình thường. Chủ đề Ẩn, từ khóa, Shorts và các công tắc khác không bao giờ bị bỏ qua.

**Mẫu có sẵn**: các mẫu có sẵn chia game theo một quy tắc: làm hoặc lập trình game thuộc **Lập trình**, chơi hoặc xem game thuộc **Game**. Mẫu Game loại trừ các từ về làm game (dev, devlog, engine, unity, unreal, godot, code, coding, programming, python, "lam", jam, tutorial và nhiều từ khác). Vì vậy khi bật cả Chỉ hiện Lập trình và Ẩn Game, tiêu đề về làm game vẫn hiện. Ẩn được ưu tiên hơn Chỉ hiện. Chữ "Blender" đứng riêng không khớp Lập trình; hãy thêm nó làm từ khóa của bạn nếu muốn (mẫu chỉ có "geometry nodes" cho việc dùng Blender, còn "blueprint" là cho Unreal).

Trong danh sách từ khóa của chủ đề có thể thêm loại trừ sau một dấu cách:

| Dòng | Ý nghĩa |
|---|---|
| `=game !nba` | nguyên từ "game", trừ khi tiêu đề có "nba" |
| `game !=nba` | "game", trừ khi "nba" xuất hiện như nguyên từ |

## Khi có sự cố

Mỗi dòng là một thông báo hoặc dòng bạn thấy trong ứng dụng, và việc cần chạm.

1. **Trang chưa được lọc.** Màn hình chính báo "Đang bật, chưa lọc gì" (hoặc "Bộ lọc cần chứng chỉ" kèm dấu "!"). Kiểm tra dòng "Chứng chỉ" ("Chưa lọc trang nào. Chạm để kiểm tra."): dấu "!" nghĩa là chưa cài hoặc trình duyệt chưa tin. Chạm vào và cài chứng chỉ. Rồi mở YouTube trong Chrome hoặc Cromite (trình duyệt khác không được lọc).
2. **Trang không tải.** Màn hình chính báo "DNS riêng tư đang dùng tên máy chủ." Đặt DNS riêng tư của Android về Tự động. Nếu bộ lọc chưa bật, màn hình chính báo "Quyền VPN bị từ chối": chạm "Bật bộ lọc" và chọn OK ở hộp thoại của Android.
3. **"Bộ lọc tạm dừng cho YouTube: trình duyệt chưa tin chứng chỉ."** Chạm dòng đó và cài lại chứng chỉ (Màn hình chính > hàng Chứng chỉ, rồi nút "Cài chứng chỉ trong cài đặt" từ Android 11). Trang Chứng chỉ hiện "Bộ lọc tạm dừng cho YouTube: trình duyệt chưa tin chứng chỉ. Chạm để cài lại."; trên Màn hình chính dòng này ghi "Trình duyệt chưa tin. Chạm để sửa."
4. **Cảnh báo dưới nút hoặc dòng "Trạng thái".** Màn hình chính hiện tối đa hai ghi chú; hàng "Trạng thái" liệt kê tất cả. "YouTube có thể đã đổi giao diện" nghĩa là một số video có thể chưa được lọc cho tới khi cập nhật ứng dụng. "Thông báo đang tắt" nghĩa là không có cảnh báo nếu bộ lọc dừng. Các cảnh báo khác cũng mất: quyền VPN bị đặt lại, hẹn giờ tự bật lại đang tắt, mạng bị chặn, thiếu trình duyệt và mạng không có IPv4.
5. **Chứng chỉ.** "Thiếu chứng chỉ. YouTube sẽ không tải được. Chạm để cài." hoặc "Chứng chỉ hết hạn sau N ngày. Khi đó YTFocus tạo chứng chỉ mới và bạn cần cài lại.": Màn hình chính > Chứng chỉ > Cài chứng chỉ trong cài đặt, rồi làm theo các bước hiện ra (Android 11 trở lên: Mã hóa và thông tin xác thực > Cài đặt chứng chỉ > Chứng chỉ CA > Vẫn cài đặt, tệp YTFocus-CA-....pem trong Tải xuống). Nếu được hỏi, đặt khóa màn hình trước. Nếu thấy "Không mở được trình cài chứng chỉ", tự vào Cài đặt > Bảo mật và tìm Cài đặt chứng chỉ.
6. **Mất mạng khi bộ lọc tắt.** Màn hình chính > "VPN luôn bật" hiện "Mạng bị chặn khi bộ lọc tắt." Chạm dòng đó rồi tắt công tắc "Chặn các đường kết nối không qua VPN" trong cài đặt VPN của Android. Hoặc chạm "Bật bộ lọc".
7. **"Chưa cài trình duyệt nào YTFocus lọc được, hoặc đã tắt hết. Bộ lọc chưa bật."** Chạm "Tải Chrome" dưới thông báo và cài, hoặc mở dòng Trình duyệt ở màn hình chính và bật trình duyệt bạn dùng, rồi chạm "Bật bộ lọc".
8. **Mất cài đặt và chứng chỉ sau khi cập nhật.** Cập nhật cùng khóa ký sẽ giữ cài đặt và chứng chỉ (chưa kiểm trên máy, xem mục "Boot and update" của docs/device-checks.md). Nếu Android từ chối cập nhật (khác khóa ký) và bạn phải gỡ ứng dụng trước, cài đặt và chứng chỉ bị xóa cùng ứng dụng (ứng dụng không sao lưu). Sau khi cài lại, cài chứng chỉ lần nữa (trình hướng dẫn hoặc Màn hình chính > hàng Chứng chỉ) và bật lại các công tắc.

## Giới hạn (điều đã và chưa kiểm chứng)

Danh sách ngắn các giới hạn đã biết: [docs/KNOWN_LIMITS.vi.md](docs/KNOWN_LIMITS.vi.md) (English: [docs/KNOWN_LIMITS.md](docs/KNOWN_LIMITS.md)).

**Trình duyệt được hỗ trợ.** Chrome (`com.android.chrome`), Chrome Beta (`com.chrome.beta`), Chrome Dev (`com.chrome.dev`), Chrome Canary (`com.chrome.canary`), Cromite (`org.cromite.cromite`), Brave (`com.brave.browser`), Edge (`com.microsoft.emmx`), Vivaldi (`com.vivaldi.browser`), Samsung Internet (`com.sec.android.app.sbrowser`), Opera (`com.opera.browser`), Firefox (`org.mozilla.firefox`), Firefox Beta (`org.mozilla.firefox_beta`) và Firefox Nightly (`org.mozilla.fenix`). Ứng dụng YouTube không bị lọc. Dòng **Trình duyệt** ở màn hình chính liệt kê những trình duyệt đã cài trên máy, mỗi cái một công tắc, và tất cả bật sẵn: chỉ những trình duyệt bạn bật mới được lọc, còn cái bạn tắt thì kết nối thẳng, không qua VPN. Công tắc cuối cùng không tắt được, vì bộ lọc không phủ trình duyệt nào thì lọc được gì. Firefox dùng kho chứng chỉ riêng, nên chỉ tin chứng chỉ YTFocus sau khi bạn đặt `security.enterprise_roots.enabled` thành true trong `about:config` (Firefox Beta hoặc Nightly: bản thường không có `about:config`); các trình duyệt nhân Chromium đọc kho của Android nên không cần thêm gì. Samsung Internet chỉ phát hành qua Play và Galaxy Store, nên chỉ thử được trên máy có một trong hai. Cài, gỡ, bật hoặc tắt một trình duyệt, hoặc gạt một công tắc, khi bộ lọc đang bật sẽ khởi động lại bộ lọc sau khoảng 8 giây, hoặc tới khoảng một phút nếu bộ lọc vừa được dựng lại trong phút trước (đọc từ mã, chưa chạy). Nếu chưa cài trình duyệt nào hoặc đã tắt hết, bộ lọc không khởi động và màn hình chính báo "Chưa cài trình duyệt nào YTFocus lọc được, hoặc đã tắt hết. Bộ lọc chưa bật." kèm nút "Tải Chrome".

**Hồ sơ công việc và các hồ sơ khác.** Bộ lọc chỉ phủ người dùng hoặc hồ sơ mà nó được cài vào. Ứng dụng trong hồ sơ công việc, người dùng Android thứ hai, Không gian riêng tư hoặc bản nhân đôi ứng dụng không được lọc, vì Android chạy một VPN cho mỗi người dùng hoặc hồ sơ. Đây là giới hạn đã quyết định; chưa có kiểm tra trên máy.

**Ẩn danh.** Các tab ẩn danh được lọc như tab thường: bộ lọc hoạt động ở mức mạng của gói trình duyệt và không biết một tab có đang ẩn danh hay không. Chưa kiểm tra trên điện thoại thật.

**DNS bảo mật trong trình duyệt.** Các yêu cầu DNS-over-HTTPS bị chặn, và Màn hình chính > Trạng thái đếm chúng ("DNS bảo mật bị chặn: N"). Nếu trình duyệt đặt nhà cung cấp DNS bảo mật riêng, hãy tắt hoặc chọn "Sử dụng nhà cung cấp dịch vụ hiện tại của bạn".

**Proxy Wi-Fi.** Khi mạng Wi-Fi hoặc hệ thống đặt proxy HTTP, trình duyệt gửi YouTube qua proxy đó và YouTube không được lọc. Màn hình chính chỉ báo "Phát hiện proxy Wi-Fi: YouTube không được lọc" sau khi trình duyệt đã thử mở một trang YouTube theo cách đó: ứng dụng theo dõi yêu cầu này chứ không đọc cài đặt proxy.

**DNS.** Khi bộ lọc bật, các truy vấn DNS của trình duyệt đi tới ứng dụng, ứng dụng chuyển tiếp chúng bằng DNS thường, không mã hóa (cổng 53, UDP và TCP), tới Google DNS (8.8.8.8), rồi 1.1.1.1 làm dự phòng, và cuối cùng là các máy chủ DNS của mạng hiện tại. Máy chủ vừa trả lời gần nhất được thử trước ở truy vấn kế tiếp, nên thứ tự đó là điểm bắt đầu của mỗi lượt tra cứu, không phải thứ tự cố định. Việc này áp dụng cho mọi trang của trình duyệt, không chỉ YouTube. Mạng chặn hai địa chỉ đó sẽ làm trang chậm hoặc không tải. Khi DNS riêng tư của Android ở chế độ tên máy chủ, màn hình chính có ghi chú; nếu trang không tải, đặt DNS riêng tư về Tự động.

**Danh sách lọc (filter list).** Danh sách đóng gói trong bản này là filters.json phiên bản 15. Danh sách tải về chỉ được dùng khi có chữ ký số ECDSA P-256 hợp lệ trên đúng từng byte, và bản cache được kiểm lại mỗi lần khởi động; bản đóng gói không được kiểm chữ ký, vì nó nằm trong APK đã ký. Nếu danh sách xuất bản chưa được ký, ứng dụng bỏ qua nó và giữ danh sách đóng gói: lọc vẫn hoạt động, chỉ bản cập nhật xuất bản bị ảnh hưởng.

**Giới hạn kích thước.** Ô từ khóa tối đa 2000 dòng × 200 ký tự, và không quá 256 KiB văn bản mỗi ô (ô bị cắt khi lưu và cảnh báo hiện ra; một danh sách biên dịch không chứa được hơn); chủ đề lưu tối đa 100 chủ đề, mỗi chủ đề 2000 từ khóa và 2000 kênh, mỗi mục 200 ký tự (dữ liệu dài hơn bị cắt khi đọc, và sửa danh sách chủ đề sẽ ghi bản đã cắt trở lại). Mỗi danh sách đã biên dịch gửi cho trang (từ khóa gồm Ẩn chủ đề, kênh bị ẩn, từ khóa hiện, kênh hiện) tối đa 20.000 dòng và 256 KiB văn bản; dòng thừa bị bỏ. Bộ lọc sâu quá 200 cấp JSON được để nguyên không lọc. Khi danh sách chủ đề đã lưu không đọc được, "Thêm chủ đề" và các mẫu có sẵn không làm gì (không có thông báo; danh sách không đọc được sẽ được giữ nguyên, không bị ghi đè). Khi đã đủ 100 chủ đề, hàng Thêm chủ đề và các mẫu có sẵn bị ẩn (chủ đề thứ 101 bị từ chối, không được ghi), và Hoàn tác không hiện khi danh sách đầy.

**Giới hạn kết nối.** Bộ chuyển tiếp (relay) xử lý tối đa 128 đường hầm thường (trang không phải YouTube) và 64 phiên YouTube đã lọc cùng lúc, với nhóm tối đa 256 luồng xử lý; kết nối thêm bị đóng thay vì tạo luồng mới. Tra cứu DNS dùng 8 luồng và hàng đợi 32; truy vấn đã chờ quá 5 giây bị bỏ (trình duyệt đã gửi lại). Trang đang lọc được tính vào một hạn mức bộ nhớ chung (gấp 8 lần kích thước với HTML, gấp 12 lần với JSON); câu trả lời chia khối (chunked) trên 16 MiB tải không lọc. Yêu cầu mà relay không xác định được độ dài (hai dòng Content-Length mâu thuẫn, hoặc giá trị có dấu hay không phải số; dòng yêu cầu không phải HTTP/1.x) được trả lời 400 và đóng kết nối. Một lần ghi không tiến triển được thì kết nối của nó bị kết thúc (đọc từ code, chưa chạy): 120 giây về phía trình duyệt trong phiên đã lọc, 60 giây về phía YouTube với một yêu cầu, 300 giây trong đường hầm thường và trong các luồng TCP của chính bộ lọc, 30 giây với câu trả lời HTTP thường. Câu trả lời trong phiên đã lọc mà được chuyển tiếp nguyên bản (script, stylesheet, ảnh) bị cắt sau tổng cộng 120 giây, dù đến chậm đến đâu (đọc từ code, chưa chạy). Lý do một kết nối hoặc đường hầm kết thúc chỉ được ghi trong log gỡ lỗi của bản debug, không hiện trong ứng dụng.

**Khóa chứng chỉ.** Khóa riêng của chứng chỉ nằm trong một tệp thường ở bộ nhớ riêng của ứng dụng (`files/ca/key.der`). Nó không nằm trong Android Keystore vì ứng dụng phải ký chứng chỉ mới cho từng máy chủ. Sao lưu đang tắt (`allowBackup="false"`), nên đọc khóa cần máy đã root hoặc cách khác vào bộ nhớ của ứng dụng. Chứng chỉ bị giới hạn ở youtube.com và các tên miền con bằng phần mở rộng Name Constraints loại bắt buộc (kiểm bằng OpenSSL ngày 2026-12-04, xem docs/TESTED-LOG.md; kết quả lệnh không được lưu trong repo và lệnh chưa được chạy lại), nên nếu khóa bị lấy thì chỉ dùng được cho youtube.com. Đây là rủi ro đã biết và chấp nhận.

**Trang tải mà không được lọc.** Nếu một trang YouTube không thể viết lại (nén không hỗ trợ như br hoặc zstd, nội dung hỏng, trang HTML quá 6 MiB hoặc phản hồi JSON quá 4 MiB, hết hạn mức bộ nhớ, hoặc dữ liệu trang mà bộ lọc không sửa được) thì nó tải nguyên trạng. Trang "Trạng thái" của màn hình chính đếm các trường hợp này: "Trang hiển thị chưa được lọc: N" cho cả trang, "Phản hồi chưa được lọc: N" cho các phản hồi JSON mà YouTube gửi khi bạn duyệt. Chỉ đếm trang cấp cao nhất, không đếm các yêu cầu phụ. Việc này hiếm, vì proxy yêu cầu YouTube gửi gzip hoặc trang không nén.

**Giao diện tối và tiếng Việt.** Chưa kiểm trên phiên bản hiện tại. Ảnh chụp giao diện tối gần nhất là của một phiên bản cũ hơn, và không có nhật ký ảnh chụp nào cho các màn tiếng Việt ở cỡ chữ 1.3 và 2.0. Trình hướng dẫn cài đặt đã được chạy hết bằng tiếng Anh và tiếng Việt trên máy ảo. Test bố cục cho các màn này có trong mã (ScreensFs2*Test) nhưng chưa được chạy.

**Pin bị hạn chế.** Nếu bạn đặt mức dùng pin của Android cho YTFocus là Hạn chế, hệ thống có thể dừng bộ lọc và chặn lần khởi động lại của bộ canh chừng. Màn hình chính hiện một ghi chú kèm nút cho phép dùng pin không hạn chế.

**Trình tiết kiệm dữ liệu.** Khi Trình tiết kiệm dữ liệu bật và YTFocus chưa nằm trong danh sách ngoại lệ, nó có thể chặn kết nối của ứng dụng. Màn hình chính hiện một ghi chú kèm nút mở trang dữ liệu của ứng dụng. Trên Pixel, bật “Sử dụng dữ liệu không hạn chế” (Android 15: “Sử dụng dữ liệu di động không bị hạn chế”). Trên Samsung, cho phép YTFocus trong “Allowed to use data while Data saver is on” (hoặc tùy chọn cho phép dùng dữ liệu khi Trình tiết kiệm dữ liệu đang bật, ở trang Mobile data của ứng dụng). Tên lấy từ trang của Android và Samsung, chưa thử trên máy thật.

**DoH.** Bộ chuyển tiếp trả NXDOMAIN (tên không tồn tại) cho các tên máy chủ DNS-over-HTTPS nổi tiếng và đặt lại TCP 443 tới các địa chỉ DoH nổi tiếng, nên trình duyệt tiếp tục dùng DNS thường của ứng dụng. Máy chủ DNS riêng tư nghiêm ngặt được miễn. Chưa kiểm trên máy.

**Buộc dừng.** Sau khi hệ thống buộc dừng ứng dụng, mở ứng dụng một lần sẽ bật lại bộ canh chừng. Chưa kiểm trên máy.

**Chặn các đường kết nối không qua VPN.** Nếu cài đặt Android đó đang bật (Cài đặt > Mạng > VPN > YTFocus) và bộ lọc không khởi động được, điện thoại không có mạng cho tới khi tắt chặn ở đó. Sau 3 lần khởi động lại thất bại, YTFocus đăng một thông báo mở cài đặt VPN (tách khỏi thông báo "Không tự bật lại"). Nếu ứng dụng đã bị buộc dừng, hãy tự mở cài đặt VPN.

**Chưa kiểm chứng trên điện thoại thật.** Mọi thứ được thử trên máy ảo Android 14 (redroid) với Cromite 153, bằng test JVM và jsdom. Chưa có gì được kiểm trên điện thoại thật:

- bước cài chứng chỉ thủ công qua Cài đặt, gồm các bước cho Honor / MagicOS;
- Chrome gốc với chứng chỉ do người dùng cài (Cromite và Chrome có thể khác nhau);
- mức dùng pin, Doze (chế độ ngủ tiết kiệm pin của Android), Android 15 trở lên;
- VPN luôn bật tự khởi động lại bộ lọc sau khi ứng dụng bị tắt;
- cập nhật đè lên bản cũ mà vẫn giữ từ khóa, chủ đề và chứng chỉ (chỉ kiểm từ v13 lên v16 trên máy ảo);
- QUIC bị từ chối với địa chỉ YouTube và địa chỉ trình duyệt chưa từng phân giải cho trang khác, UDP khác vẫn được chuyển tiếp (chỉ có test JVM);
- trang chủ khi đã đăng nhập, trình phát Shorts và chặn ở trang xem video (máy ảo chưa đăng nhập và YouTube hiện kiểm tra bot với nó).

### Giới hạn đã biết

Đọc từ mã nguồn, chưa kiểm trên máy thật trừ khi có ghi.

- Chỉ những trình duyệt bạn bật mới được lọc, và ứng dụng YouTube thì không bao giờ. Brave, Edge, Vivaldi, Samsung Internet, Opera và Firefox có trong danh sách chọn, nhưng chỉ những cái ghi ở mục "Chưa kiểm chứng trên điện thoại thật" bên dưới mới được chạy trên rig x86_64.
- Trang chỉ được lọc khi markup của YouTube còn khớp các selector. Khi YouTube đổi giao diện, một số video có thể còn hiện cho tới khi cập nhật ứng dụng. Màn hình chính báo khi nhiều trang không thấy thẻ video.
- Script trong trang theo dõi nút được thêm, thay đổi văn bản, và thay đổi `aria-label`, `title`, `href` và `class`. Nó không lưu giá trị cũ, và các thay đổi thuộc tính khác không được theo dõi.
- Script trong trang tự xóa thẻ `<script>` của nó ngay khi chạy, nên từ khóa không còn nằm trong trang. Việc này chỉ có kiểm thử jsdom, chưa kiểm trên trình duyệt thật.
- Chỉ youtube.com và các tên miền con của nó được lọc. youtube-nocookie.com, video nhúng trên trang khác, googlevideo.com và ytimg.com không được giải mã hay lọc.
- Luồng nào được lọc chỉ do tên trong bắt tay TLS (SNI) quyết định. Ứng dụng khách gửi SNI khác, dùng ECH (dạng mã hóa của tên đó) hoặc giấu tên bằng domain fronting thì không được lọc. Chrome có thể dùng ECH (mặc định bật từ Chrome 117), nên bộ lọc xóa khóa ECH khỏi câu trả lời DNS và thường trình duyệt không có khóa để dùng.
- Khi DNS riêng tư ở chế độ nghiêm ngặt (tên máy chủ), Android phân giải tên không qua ứng dụng, nên ứng dụng không gỡ được khóa ECH khỏi câu trả lời DNS và ECH vẫn có thể được dùng. Trang Trạng thái đếm các kết nối đó ("N kết nối dùng ECH nên không được lọc.").
- Định tuyến UDP (QUIC, giao thức web chạy trên UDP) coi các tên youtube.com, googlevideo.com, ytimg.com, ggpht.com, youtube-nocookie.com và youtu.be là YouTube. Ứng dụng phát YouTube từ máy chủ khác thì không được nhận ra ở đó.
- Kết nối TLS có SNI là địa chỉ IP thay vì tên không được nhận là YouTube và không được lọc.
- UDP 443 (QUIC, HTTP/3) bị từ chối để trình duyệt chuyển sang TCP khi địa chỉ là của YouTube, hoặc khi trình duyệt chưa từng phân giải địa chỉ đó cho trang khác (có thể là YouTube). UDP khác được chuyển tiếp, kể cả QUIC hoặc DNS-over-HTTPS qua HTTP/3 tới các địa chỉ trình duyệt đã phân giải cho trang khác, nên không bị chặn. Địa chỉ YouTube cũng bị từ chối trên các cổng UDP khác 443.
- Tối đa 64 luồng UDP được theo dõi cùng lúc. Khi bảng đầy, luồng lâu không dùng nhất bị bỏ. Một ứng dụng (cổng nguồn) giữ tối đa 16; luồng cũ nhất của nó bị bỏ trước.
- IPv6 chỉ được đưa vào bộ lọc để bị từ chối ngay, nên trình duyệt dùng IPv4. Việc này bật khi mạng có IPv4.
- Chủ đề thứ 101 bị từ chối: Thêm chủ đề và các mẫu có sẵn không làm gì khi danh sách đã đầy, không có thông báo.
- Mục kênh luôn khớp nguyên từ trong tên kênh. Dấu `^` hoặc `=` ở đầu bị bỏ, nên `^` không có nghĩa "bắt đầu bằng" ở đó. `TED` khớp "TED-Ed" nhưng không khớp "TEDx". `@handle` chỉ khớp nếu chữ kênh trên thẻ có chứa `@handle`, không khớp tên hiển thị.
- Nếu kho cài đặt lỗi khi bộ lọc đang chạy, bộ lọc giữ cài đặt tốt gần nhất và thử lại, chờ 250 ms, rồi gấp đôi sau mỗi lần, tối đa 30 giây. Cài đặt không đọc được lúc dịch vụ khởi động dùng giá trị mặc định.
- Chiếu lên TV hoặc Chromecast có thể không tìm thấy thiết bị khi bộ lọc đang chạy (tìm kiếm thiết bị trong mạng nội bộ bị chặn); nhập mã TV vẫn dùng được.

Xem [TESTING.md](TESTING.md) để biết từng kết quả và ngày.

## Quyền riêng tư

Ứng dụng gửi gì ra ngoài, đọc từ mã nguồn. Không có tài khoản, không phân tích sử dụng, không quảng cáo và không báo cáo lỗi.

- **Cập nhật danh sách lọc.** Mỗi lần bạn mở ứng dụng, và ngoài ra tối đa mỗi 24 giờ một lần (1 giờ sau một lần thử thất bại), ứng dụng kiểm tra danh sách mới và tải `filters.json` và chữ ký của nó từ raw.githubusercontent.com hoặc cdn.jsdelivr.net (kho StarryuB/ytfocus-filters). Nếu cả hai thất bại hoặc bị từ chối, ứng dụng hỏi api.github.com về commit mới nhất và thử một URL cdn.jsdelivr.net gắn cố định theo commit. Các yêu cầu này không mang từ khóa, cài đặt hay mã định danh nào của ứng dụng. Máy chủ vẫn thấy địa chỉ IP của bạn và các header chuẩn mà Android thêm vào; mã không đặt User-Agent, nên Android dùng mặc định (có thể gồm tên máy và phiên bản Android; chưa kiểm trên máy).
- **DNS.** Truy vấn đi tới 8.8.8.8 và 1.1.1.1, rồi tới các máy chủ DNS của mạng hiện tại (xem Giới hạn). Chúng không được mã hóa.
- **Lưu lượng trình duyệt.** Đi qua proxy trong ứng dụng rồi tới trang mà trình duyệt yêu cầu. Ứng dụng không lưu và không gửi đi nơi khác.
- **Cài đặt, từ khóa và chủ đề** nằm trong bộ nhớ riêng của ứng dụng trên máy. Ứng dụng không tải thứ nào lên. Nếu tệp cài đặt bị hỏng, ứng dụng bắt đầu lại từ mặc định và giữ tối đa 3 bản sao của tệp hỏng trong cùng bộ nhớ riêng; chúng có thể chứa từ khóa của bạn. Ứng dụng cũng giữ một bản sao của tệp cài đặt đọc được gần nhất (`ytfocus_prefs.bak`, làm mới mỗi lần mở ứng dụng) và khôi phục từ đó khi tệp bị hỏng; bản này cũng có thể chứa từ khóa của bạn. Một ngoại lệ trong trình duyệt: công tắc, từ khóa và chủ đề của bạn được ghi vào mọi trang youtube.com mà bộ lọc xử lý, trong một đoạn script tự xóa ngay khi bắt đầu chạy. Các script khác trên trang đó, kể cả của chính YouTube, chạy cùng trang và có thể đọc chúng trước lúc đó, hoặc bằng cách tải lại một trang YouTube rồi đọc nội dung. Điều này chưa được thử trên trình duyệt thật.
- **Trang YouTube nhận ra được gì.** Trang YouTube có thể nhận ra YTFocus đang chạy và thấy công tắc nào đang bật. Sau khi bộ lọc chạy xong, trang không đọc được từ khóa hay kênh của bạn từ nội dung trang. Trang đọc được số mục mà bộ lọc đã gỡ khỏi dữ liệu trang (con số `ytfRemoved` ở cấp cao nhất của `ytInitialData`), và vẫn biết thẻ nào đã bị một quy tắc ẩn, và bằng cách thử các thẻ giả giống thật, nó có thể kiểm tra các từ đoán với từ khóa của bạn.
- **Sao lưu.** Tắt: `allowBackup="false"`, và quy tắc trích xuất dữ liệu loại trừ mọi tệp, cơ sở dữ liệu và tùy chọn khỏi sao lưu đám mây và chuyển máy.
- **Nhật ký.** Ứng dụng chỉ ghi vào logcat của Android, không ghi ra tệp. Các dòng nêu tên miền, tên máy chủ (SNI), IP:cổng đích, tên gói của trình duyệt hoặc đường dẫn yêu cầu (không có query) (nhật ký kết nối TCP, nhật ký thời gian của proxy, bước kiểm tra trình duyệt) chỉ do bản gỡ lỗi ghi; bản phát hành không ghi dòng nào trong số đó. Các dòng còn lại của bản phát hành không chứa tên miền, URL, từ khóa, chủ đề hay tên kênh (khởi động và dừng dịch vụ, bộ canh chừng, số liệu trạng thái chứng chỉ, nội dung ngoại lệ). Các thông điệp của proxy, một số có tên miền hoặc nội dung ngoại lệ, đi qua một bộ ghi duy nhất chỉ ghi ra logcat ở bản gỡ lỗi, nên bản phát hành không in dòng nào trong số đó.
- **Báo cáo lỗi.** Không có. Không có thư viện báo cáo lỗi và không có bộ xử lý ngoại lệ chưa bắt. Các receiver của bộ canh chừng và một vài callback của dịch vụ chạy trong một lớp try/catch (Uncaught.guard) ghi lỗi vào nhật ký rồi tiếp tục; đó không phải bộ xử lý mặc định.
- **Quyền.** INTERNET (danh sách lọc, chuyển tiếp lưu lượng trình duyệt và DNS), trạng thái mạng, dịch vụ nền, thông báo, báo thức chính xác (bộ canh chừng) và khởi động xong. Dịch vụ nền còn khai báo loại hệ thống miễn trừ và loại mục đích đặc biệt. Báo thức chính xác dùng USE_EXACT_ALARM; SCHEDULE_EXACT_ALARM chỉ được khai báo tới API 32. Không có vị trí, danh bạ, bộ nhớ, máy ảnh hay micro.

## Cách hoạt động

`VpnService` (tính năng VPN có sẵn của Android) cục bộ chỉ đưa lưu lượng của các trình duyệt được hỗ trợ vào ứng dụng. Một proxy nhỏ trong ứng dụng giải mã `*.youtube.com` bằng chứng chỉ riêng của máy và chèn CSS, JavaScript để áp dụng công tắc và từ khóa của bạn. Nó thấy được: mọi thứ trong lưu lượng youtube.com sau khi giải mã, gồm cả các lượt tìm kiếm và, nếu bạn đăng nhập, cookie và yêu cầu của tài khoản. Các trang khác trong Chrome hoặc Cromite, kể cả ngân hàng, đi qua dưới dạng đường hầm đã mã hóa: ứng dụng chỉ thấy tên trang và lượng dữ liệu, không thấy nội dung. Ứng dụng và trình duyệt khác không bị đưa vào ứng dụng. Mọi trang khác, kể cả luồng video `googlevideo.com`, đi qua nguyên vẹn. Proxy nghe ở `127.0.0.1:8964` và yêu cầu mã ngẫu nhiên theo từng tiến trình (header `X-YTF-Auth`, proxy không bao giờ chuyển nó tới trang nào), nên ứng dụng khác không dùng được.

## Build từ mã nguồn

Cần JDK 17 trở lên, Android SDK có nền tảng 36 và Gradle 8.14.3 (plugin Android Gradle là 8.11.1 và cần ít nhất Gradle 8.13). Kho mã không có Gradle wrapper nên không có `./gradlew`: hãy tự cài Gradle và chạy `gradle`. Cài nền tảng SDK bằng `sdkmanager "platforms;android-36"` (hoặc từ Android Studio), rồi chỉ cho bản build đường dẫn SDK bằng `sdk.dir=/path/to/Android/sdk` trong tệp `local.properties` ở thư mục dự án, hoặc bằng biến môi trường `ANDROID_HOME`.

```
gradle assembleDebug
gradle testDebugUnitTest --rerun-tasks --no-build-cache
```

Bản phát hành phải ký bằng khóa của bạn. Đổi khóa ký thì Android không cập nhật đè lên bản cài cũ.

## Giấy phép

MIT. Giao diện chuyển thể từ Hex (MIT, github.com/anomalyco/hex); ghi công trong `app/src/main/assets/licenses/`. Phông Inter: SIL OFL 1.1. Thư viện (Bouncy Castle, SLF4J và các thư viện Apache-2.0): `third-party.txt` trong cùng thư mục.
