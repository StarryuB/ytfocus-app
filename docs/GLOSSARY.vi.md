# Bảng thuật ngữ EN sang VI

Một từ tiếng Anh, một từ tiếng Việt, dùng giống nhau trong ứng dụng và tài liệu. Cột "Nguồn" là nơi từ tiếng Việt đó xuất hiện đúng chữ (app/src/main/res/values-vi/strings.xml hoặc một tài liệu). Cột cuối giải thích bằng một dòng cho học sinh lớp 11. Bảng này không có bản tiếng Anh ghép cặp, nên không nằm trong phép so khớp EN-VI.

| Tiếng Anh | Tiếng Việt | Nguồn | Nghĩa trong một dòng |
|---|---|---|---|
| Filter | Bộ lọc | strings.xml | Phần của YTFocus lọc YouTube trong trình duyệt; bật hoặc tắt bằng một nút. |
| Filter list | Danh sách lọc | strings.xml | Danh sách luật mà bộ lọc dùng để nhận ra thứ cần ẩn; khác với "bộ lọc", là cả dịch vụ. |
| Home | Màn hình chính | docs/GUIDE.vi.md | Màn hình đầu tiên khi mở YTFocus, có nút bật bộ lọc. |
| Topic | Chủ đề | strings.xml | Một nhóm từ khóa và kênh để chỉ hiện hoặc ẩn video, ví dụ "Học tập". |
| Keyword | Từ khóa | strings.xml | Một từ hoặc cụm từ; video có tiêu đề hoặc tên kênh khớp sẽ bị ẩn hoặc được giữ. |
| Channel | Kênh | strings.xml | Tài khoản đăng video trên YouTube. |
| Preset | Mẫu có sẵn | strings.xml | Một chủ đề làm sẵn, thêm bằng một lần chạm. |
| Show only | Chỉ hiện | strings.xml | Chế độ chủ đề chỉ giữ video khớp, ẩn phần còn lại. |
| Hide | Ẩn | strings.xml | Làm một thứ không hiện nữa. |
| Hide page elements | Ẩn thành phần trang | strings.xml | Nhóm công tắc ẩn từng phần của trang YouTube, như Shorts hay bình luận. |
| Block by keyword | Chặn theo từ khóa | strings.xml | Trang để gõ danh sách từ khóa bị chặn. |
| Undo | Hoàn tác | strings.xml | Nút lấy lại việc vừa làm, ví dụ chủ đề vừa xóa (có 5 giây). |
| Certificate | Chứng chỉ | strings.xml | Một tệp nhỏ cho trình duyệt tin YTFocus khi nó đọc trang YouTube; chỉ lưu trên máy bạn. |
| CA certificate | Chứng chỉ CA | strings.xml | Tên loại chứng chỉ mà Android hỏi khi bạn cài; CA là cơ quan cấp chứng chỉ. |
| Install certificate | Cài chứng chỉ | strings.xml | Nút mở trình cài của Android để bạn cài chứng chỉ. |
| User credentials | Thông tin xác thực người dùng | strings.xml | Mục trong cài đặt Android nơi xem và gỡ chứng chỉ bạn đã cài. |
| Watchdog | bộ canh chừng | docs/GUIDE.vi.md | Bộ hẹn giờ trong ứng dụng, tự bật lại bộ lọc nếu nó bị tắt ngoài ý muốn. |
| Data Saver | Trình tiết kiệm dữ liệu | strings.xml | Cài đặt của Android hạn chế dữ liệu nền, có thể chặn YTFocus. |
| Private DNS | DNS riêng tư | strings.xml | Cài đặt của Android (không phải của trình duyệt) để tra tên miền có mã hóa. |
| Secure DNS | DNS bảo mật | strings.xml | Cài đặt của trình duyệt để tra tên miền có mã hóa; nên tắt hoặc để Tự động. |
| Always-on VPN | VPN luôn bật | strings.xml | Cài đặt của Android: hệ thống tự bật lại VPN của ứng dụng. |
| Block connections without VPN | Chặn các đường kết nối không qua VPN | docs/GUIDE.vi.md | Cài đặt của Android: không có mạng nếu VPN chưa chạy. |
| Unrestricted (battery) | Không hạn chế | strings.xml | Mức pin cho phép YTFocus chạy nền, để Android không tắt nó. |
| Background limits | Giới hạn chạy nền | strings.xml | Tên mục nói về các giới hạn pin và nền của Android. |
| Status | Trạng thái | strings.xml | Trang liệt kê mọi ghi chú và số đếm của bộ lọc. |
| Alerts (channel) | Cảnh báo YTFocus | strings.xml | Nhóm thông báo của YTFocus cho việc cần bạn chú ý, như bộ lọc đã dừng. |
| Not now | Để sau | strings.xml | Nút bỏ qua một bước cài đặt ban đầu. |
| Setup wizard | trình hướng dẫn | docs/GUIDE.vi.md | Bốn bước cài đặt ban đầu của YTFocus. |
| Relay | Bộ chuyển tiếp (relay) | docs/RELEASE_NOTES_1.0.vi.md | Phần trong ứng dụng nhận kết nối của trình duyệt và chuyển lên YouTube. |
| Tunnel | đường hầm | docs/GUIDE.vi.md | Một kết nối đi qua bộ chuyển tiếp mà không bị đọc nội dung, như trang không phải YouTube. |
| ECH | ECH | strings.xml | Cách một số trang giấu tên máy chủ; bộ lọc không lọc được kết nối dùng ECH. |
| Proxy | proxy | strings.xml | Máy trung gian; "proxy Wi-Fi" là proxy do mạng Wi-Fi đặt, làm YouTube không được lọc. |
| Emulator | máy ảo | docs/GUIDE.vi.md | Điện thoại chạy trong máy tính, dùng để thử; không thay được điện thoại thật. |
| Tap | Chạm | strings.xml | Đặt ngón tay lên một nút hoặc dòng (không dùng "bấm" cho màn hình cảm ứng). |
| App | ứng dụng | strings.xml | Chương trình trên điện thoại; không viết "app" trong tài liệu tiếng Việt. |
| Browser | trình duyệt | docs/GUIDE.vi.md | Chrome hoặc Cromite, nơi bạn xem YouTube. |
| Start filter | Bật bộ lọc | strings.xml | Nút ở Màn hình chính để bật bộ lọc; trong tài liệu chạm "Bật bộ lọc", không viết Start. |
| Stop (button) | Dừng | strings.xml | Nút trong thông báo "YTFocus đang lọc YouTube" để dừng bộ lọc; trong tài liệu chạm "Dừng", không viết Stop. |
| Filter is on | Bộ lọc đang bật | strings.xml | Chữ Màn hình chính hiện khi bộ lọc chạy; không viết running. |
| Filter is off | Bộ lọc đang tắt | strings.xml | Chữ Màn hình chính hiện khi bộ lọc tắt; không viết stopped. |
| Filter stopped | Bộ lọc đã dừng | strings.xml | Tiêu đề cảnh báo khi bộ lọc tự dừng. |
| Home (YouTube) | Trang chủ | strings.xml | Trang chủ của YouTube (có bảng tin); khác với Màn hình chính của YTFocus. |
| Force stop | Buộc dừng | docs/GUIDE.vi.md | Mục của Android làm ứng dụng dừng hẳn và xóa hẹn giờ của nó; không viết force-stop. |
| Kill (process) | kết thúc tiến trình | docs/PHONE_CHECKLIST.vi.md | Dùng khi thử bằng lệnh `kill -9`; không viết kill. |
| Reboot | khởi động lại máy | docs/device-checks.vi.md | Tắt rồi bật lại điện thoại; không viết reboot. |
| Restart | khởi động lại | strings.xml | Chạy lại bộ lọc hoặc dịch vụ; không viết restart. |
| Alarm (restart timer) | hẹn giờ | strings.xml | Bộ hẹn giờ của ứng dụng để tự bật lại bộ lọc; không viết alarm. |
| Exact alarm | báo thức chính xác | docs/GUIDE.vi.md | Quyền của Android cho hẹn giờ đúng giờ mà bộ canh chừng cần. |
| Alarms and reminders | Báo thức và lời nhắc | docs/PHONE_CHECKLIST.vi.md | Tên mục quyền này trong cài đặt Android; chưa kiểm tên tiếng Việt trên máy. |
| Lockdown | chế độ chặn kết nối | docs/PHONE_CHECKLIST.vi.md | Cách gọi ngắn của cài đặt Android "Chặn các đường kết nối không qua VPN"; không viết lockdown. |
| Revoke (VPN permission) | đặt lại quyền VPN | strings.xml | Android lấy lại quyền VPN khi ứng dụng VPN khác chiếm; không viết revoke. |
| VPN consent | màn hình xin quyền VPN | docs/PHONE_CHECKLIST.vi.md | Hộp thoại của Android hỏi một lần khi bật bộ lọc; không viết consent. |
| Airplane mode | Chế độ máy bay | docs/PHONE_CHECKLIST.vi.md | Cài đặt tắt mọi kết nối không dây; tên tiếng Việt chưa kiểm trên máy. |
| App store | cửa hàng ứng dụng | docs/PHONE_CHECKLIST.vi.md | Nơi cập nhật Chrome, như Google Play. |
| Network blocked (alert) | Mạng bị chặn | strings.xml | Tiêu đề cảnh báo khi Android chặn kết nối vì bộ lọc không bật được; không viết lockdown. |
| Auto-restart | tự bật lại | strings.xml | Việc ứng dụng tự bật lại bộ lọc bằng hẹn giờ; cảnh báo "Không tự bật lại" báo việc này đang tắt. |
| Subscriptions (YouTube) | Kênh đăng ký | strings.xml | Trang của YouTube liệt kê các kênh bạn đã đăng ký. |

Cách dùng: viết đúng chữ ở cột "Tiếng Việt". Muốn thêm hoặc đổi một từ thì sửa chuỗi trong values-vi/strings.xml hoặc tài liệu trước, rồi sửa dòng ở đây cho khớp.
