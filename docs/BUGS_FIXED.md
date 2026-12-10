# Lỗi thật đã sửa ở YTFocus và Tally (ngày 2026-12-06)

Chỉ liệt kê lỗi của sản phẩm (hành vi sai, treo, tràn bộ nhớ, rò tài nguyên, lọc sai). Mỗi dòng: mô tả một câu và SHA commit sửa.
Cột "Trạng thái": `main` là đã nằm trong origin/main lúc viết; `nhánh` là còn ở nhánh riêng, chưa merge.
Số liệu lấy từ log đỏ/xanh của từng đợt làm việc. Những mục không do đợt kiểm thử chèn lỗi làm: tôi chỉ chép lại từ thông điệp commit, chưa chạy lại.

> Lịch sử, có thể đã cũ (đối chiếu với code ngày 2026-12-08): các SHA của YTFocus đều có trong repo; SHA T1 đến T14 là của Tally, không kiểm ở repo này. Ba số đã đổi sau khi các dòng này được viết: mục 10 "trang trên 8 MB" nay là 6 MiB cho HTML và 4 MiB cho JSON (Http1.kt MAX_REWRITE, MAX_REWRITE_JSON); mục 19 "tối đa 512 flow" nay là 256 (TcpBridge.MAX_FLOWS); mục 20 từng ghi 6 giờ, dòng đã sửa thành 24 giờ (YtIpSet.ttlFloorMs). Các số khác (5 phút, 30 giây, 15 giây, 10 giây, 64 KB) khớp code.

## 1. Proxy và relay HTTP/1.1

| # | Lỗi (trước khi sửa) | SHA | Trạng thái |
|---|---|---|---|
| 1 | Origin lỗi thì trình duyệt thấy kết nối đóng cụt; nay trả trang 502 đầy đủ | 6cb1fd2 | main |
| 2 | Yêu cầu POST bị gửi lại (replay) khi origin lỗi; nay không bao giờ replay request không idempotent | 6cb1fd2 | main |
| 3 | Status line hỏng hoặc body treo không có độ dài bị chuyển tiếp như trang hoàn chỉnh | 6cb1fd2 | main |
| 4 | Đường hầm CONNECT sống vô hạn khi hai phía im lặng; nay đóng sau 5 phút | 35ec9f7 | main |
| 5 | Đọc head request không có timeout; nay 30 giây | 35ec9f7 | main |
| 6 | Body, chunk, gunzip không giới hạn (nguy cơ OOM); nay có trần, Content-Encoding lạ hoặc gzip hỏng đi qua nguyên vẹn | 17ca06a | main |
| 7 | Payload chèn nhầm vào `</head>` giả trong script/style/comment; nay chèn trước `</head>` thật | b6aa884 | main |
| 8 | Client gửi `Expect: 100-continue` bị treo chờ vì không được trả 100 | 4245562 | main |
| 9 | Header obs-fold không được gộp; Content-Length xung đột không bị từ chối; HEAD mất Content-Length của origin | 4245562 | main |
| 10 | 8 kết nối song song, mỗi cái trang HTML gzip 40 MB: `OutOfMemoryError` (heap 512 MB, tăng 488 MB). Nay trang trên 8 MB đi thẳng không chèn, heap tăng 11 MB | 9376907 | main |
| 11 | Body không có độ dài bị đọc hết vào RAM không giới hạn (80 MB tốn 342 MB); nay truyền thẳng (40 MB) | 9376907 | main |
| 12 | Client đóng nửa chừng khi gửi request làm `relay()` ném `EOFException`; nay trả về êm | 9376907 | main |
| 13 | Trình duyệt kết nối rồi im lặng giữa bắt tay TLS giữ một luồng và một socket mãi mãi; nay timeout 15 giây | e942a3c | main |
| 14 | Dòng request không phải HTTP/1.x (ví dụ `PRI * HTTP/2.0` của client h2) bị chuyển lên YouTube; nay trả 400 và không gửi gì cho origin | e942a3c | main |
| 15 | Đọc trả lời CONNECT từ proxy cục bộ trong TcpBridge không có timeout; nay 15 giây | e942a3c | main |
| 16 | Socket origin rảnh được dùng lại dù origin đã đóng; nay hết hạn sau 30 giây và được thăm dò trước khi dùng | 2099899 | main |
| 17 | Payload chèn bị thoát sai: `<` trong JSON nhúng có thể phá thẻ script; `</head>` trong thuộc tính có dấu nháy, title, textarea bị nhận nhầm | 49c8691 | main |
| 18 | Phản hồi qua proxy giữ nguyên Alt-Svc (có thể dẫn trình duyệt sang QUIC, suy luận từ thông điệp commit); nay xoá Alt-Svc | 61ee363 | main |

## 2. VPN, gói tin, TcpBridge

| # | Lỗi (trước khi sửa) | SHA | Trạng thái |
|---|---|---|---|
| 19 | Gói IPv4 hỏng hoặc phân mảnh, độ dài UDP sai lọt vào đường xử lý TCP/UDP; số flow TCP không có trần. Nay PacketGuard loại bỏ, tối đa 512 flow | 96f4a5c | main |
| 20 | QUIC qua UDP 443 đi vòng bộ lọc; nay chặn địa chỉ YouTube ít nhất 24 giờ (gia hạn khi có gói bị chặn), UDP của site khác vẫn chuyển tiếp | b88c960, cc5ca91 | main |
| 21 | Dịch vụ foreground kiểu dataSync bị Android 15 giới hạn 6 giờ mỗi 24 giờ; DNS dự phòng; bỏ pool khi mạng mặc định đổi | e9e6c64 | main |
| 22 | Sau khi khởi động lại điện thoại, VPN mất quyền mà người dùng không biết; nay có thông báo bấm để bật lại | 90f5b52 | main |
| 23 | **Race ACK trong TcpBridge**: ACK về trước khi `sndNxt` được cập nhật thì bị bỏ, cửa sổ đóng 200 ms mỗi lần. Tải 32 MB chỉ đạt 7,7 MB sau 30 giây (khoảng 0,25 MB/s); sau sửa 239 MB/s (loopback JVM, cận trên) | 835fbe6 | main |
| 24 | Hàng đợi gửi lên origin không giới hạn: client nhanh và origin chậm làm 4,1 MB nằm trong RAM mỗi flow; nay cửa sổ quảng bá co theo hàng đợi, tối đa 64 KB | 49d65e5 | main |
| 25 | Dữ liệu client gửi sau FIN của chính nó được ACK; nay trả RST và huỷ flow | 49d65e5 | main |
| 26 | Client RST không đóng socket phía origin: luồng worker chờ đọc mãi đến khi origin đóng. Nay `kill()` đóng socket; thêm kiểm tra khi kill chạy trước lúc gán socket. Mở rồi RST 10 vòng x 512 flow: 5120 socket đều đóng | 49d65e5 | main |
| 27 | Sau khi origin đóng, worker ngủ cố định 2 giây; nay đóng ngay khi hai bên đã đóng và ACK (1 ms thay vì 1501 ms) | 49d65e5 | main |
| 28 | Cùng lỗi race với #23 ở đường gửi FIN | 49d65e5 | main |
| 29 | Luồng rảnh của TcpBridge sống 60 giây sau một đợt 512 flow; nay 10 giây (537 luồng còn lại sau 15 giây, nay 25) | 1d13fdd | main (1.21) |

## 3. Bộ lọc nội dung (injection.js, JsonFilter, từ khoá)

| # | Lỗi (trước khi sửa) | SHA | Trạng thái |
|---|---|---|---|
| 30 | Một selector không hợp lệ làm hỏng cả nhóm selector; nay chỉ bỏ selector đó. Danh sách từ khoá không phải mảng bị bỏ qua | 22e65ba | main |
| 31 | So khớp từ chính xác dùng RegExp có thể ném "too large" và biên dịch lại từng từ khoá; thứ tự NFKD gây chi phí bậc hai | df46b93 | main |
| 32 | Gấp dấu làm các từ Hàn, kana, Thái trùng nhau; nay chỉ gấp dấu cho Latin, Hy Lạp, Cyrillic | 172f3b5 | main |
| 33 | Chuỗi dấu rất dài không bị chặn trước NFKC khi phân tích từ khoá | a92b6db | main |
| 34 | Quét cả feed mỗi lần thay đổi: 2000 thẻ mất 23 giây; nay chỉ quét node mới, 1,1 giây (jsdom) | 2243f95 | main |
| 35 | Cả khối Shorts ở trang chủ và tìm kiếm không bị gỡ; nay gỡ cả khối, giữ kệ không phải Shorts | 6c6fa5c | main |
| 36 | Short bị chặn dẫn đến trang "không khả dụng"; nay bỏ qua sang Short kế tiếp | a8650c0 | main |
| 37 | Trang m.youtube.com nhúng ytInitialData dưới dạng chuỗi JS không được lọc; nay giải mã, lọc, mã hoá lại | de2bb0e | main |

## 4. Cài đặt và giao diện

| # | Lỗi (trước khi sửa) | SHA | Trạng thái |
|---|---|---|---|
| 38 | File cài đặt hỏng làm ném lỗi vào collector; nay về mặc định. Ghi SharedPreferences dùng `commit()` để không mất khi bị tắt đột ngột | 58cb9ab | main |
| 39 | Sửa chủ đề đọc rồi ghi ngoài giao dịch nên danh sách cũ có thể ghi đè chủ đề mới; nay nguyên tử trong DataStore | e83230f | main |
| 40 | Thêm chủ đề rồi Back để lại chủ đề "New" trống trùng lặp | dddcd3d | main |
| 41 | Hai bản dịch tiếng Việt sai; thêm kiểm tra tự động | 9f5e87a | main |
| 42 | Nút Back nhỏ hơn 48dp, nút lớn không co theo cỡ chữ, tương phản thấp | 9b9272e | main |
| 43 | **Race cửa sổ TCP trong TcpBridge**: cửa sổ quảng cáo được đọc trước khoá ghi, nên gói mang cửa sổ cũ (gần 0) có thể ghi sau ACK mở lại; client không thấy cửa sổ mở. Nay đọc và ghi dưới một khoá. Mã chưa biên dịch, chưa chạy; nguyên nhân suy từ code | ad22a31 | nhánh |
| 44 | Cùng kiểu với 43 cho số seq/ACK: `sendAck` và gói dữ liệu đọc `rcvNxt` ngoài khoá, nên số ACK cũ có thể ghi sau số ACK mới (client bỏ ACK cũ cùng cập nhật cửa sổ). Nay đọc dưới khoá. Có test hai luồng (chưa chạy) | 09f90c9 | nhánh |

## 5. Tally (repo StarryuB/tally, không phải YTFocus)

SHA ở đây là của repo Tally. "main" là đã nằm trong origin/main của Tally (kiểm bằng `merge-base --is-ancestor`); "nhánh" là đã push lên một nhánh riêng, chưa merge.
Bốn mục đầu là lỗi tôi tìm và sửa. Các mục còn lại tôi chỉ đọc thông điệp commit trong git log của Tally, chưa chạy lại.

| # | Lỗi (trước khi sửa) | SHA | Trạng thái |
|---|---|---|---|
| T1 | Resume bị từ chối (agent trả lỗi hoặc không qua kiểm tra trước) làm mất cả agent và các phiên đã resume khác; nay agent khỏe được giữ lại | 012b568 | nhánh |
| T2 | File cài đặt ghi không nguyên tử, mất hoặc cụt dòng khi bị tắt đột ngột; nay ghi nguyên tử và fsync | 5bf3c93 | nhánh |
| T3 | Không bấm Stop được khi đang Resume; nay Stop kết thúc dưới 2 giây, giữ lịch sử và bản nháp | bb04c02 | nhánh |
| T4 | Yêu cầu quyền không có lựa chọn dùng được làm lượt hỏi kẹt trên thẻ không thể trả lời; nay từ chối | 4db0c04 | main |
| T5 | Ghi vào stdin của agent bị kẹt làm treo worker; nay giới hạn thời gian, đồng hồ idle chạy lại sau khi trả lời quyền | 22758b9 | main |
| T6 | Stop phải chờ hết cửa sổ idle khi đang bị chặn ở ghi request; nay ngắt ngay | 73292dc | main |
| T7 | Khung không phải tiến trình (cập nhật phiên khác, phản hồi lạc, JSON trần) làm chạy lại đồng hồ idle; nay chỉ khung tiến trình mới làm | e6ce6bc | main |
| T8 | Khung đến sau kết quả đã huỷ rò sang lượt hỏi kế tiếp; nay bị bỏ | ba19a70 | main |
| T9 | Lượt lỗi hoặc bị huỷ làm mất phiên đã gắn; sau khi agent chết không còn thấy nút Resume. Nay giữ phiên gắn gần nhất | 843d6dc | main |
| T10 | Chữ gõ trong cuộc hội thoại mất phiên bị mất; nay chuyển sang ô nhập mới | 82cea4d | main |
| T11 | pages.json có BOM hoặc dài 0 byte bị coi là hỏng; nay chấp nhận (BOM) hoặc coi như chưa có (0 byte) | 5c33334 | main |
| T12 | Hiển thị markdown deck chạy thời gian bậc hai trên dòng dài; nay tuyến tính | 730db9e | main |
| T13 | Nhấn Enter trên dòng dài quá 1 MB cắt dòng trước khi bộ lọc sự kiện chạy; nay không gửi | 7dee0ec | main |
| T14 | Sửa dòng dài quá 1 MB làm treo giao diện; nay chỉ đọc, vẫn xoá được cả dòng | ac2201e | main |

## Chưa kiểm chứng hoặc chưa làm

- Các mục YTFocus không phải của đợt kiểm thử chèn lỗi (nhóm 3, 4 và mục 16 đến 22) và các mục T5 đến T14 của Tally tôi chỉ đọc thông điệp commit.
- T12, T13, T14: mô tả "trước khi sửa" là suy ra từ tiêu đề commit (chưa đọc diff).
- Con số tốc độ (MB/s) đo trên loopback JVM, không phải tốc độ trên điện thoại. Chưa chạy trên rig.
- Chưa có kiểm tra cho vòng lặp gói tin thật trong `YtVpnService` (cần `VpnService`).
- QUIC: chính sách hiện hành theo mã (UdpPolicy.classify): UDP/53 vào DNS relay; mọi cổng UDP tới địa chỉ đã học là YouTube bị ICMP (sàn 24 giờ, từ 2ed3b4b9); UDP/443 tới địa chỉ chưa biết bị ICMP; UDP/443 tới địa chỉ đã phân giải cho site khác (300 s) và mọi UDP còn lại được chuyển tiếp. Mục 20 ghi bản sửa v1.17. Quyết định cuối cùng thuộc Main.
