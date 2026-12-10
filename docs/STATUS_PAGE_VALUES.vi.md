Bản VI của docs/STATUS_PAGE_VALUES.md @ cd7c67a2

# Giá trị trên trang Trạng thái

Mỗi giá trị trên trang Trạng thái đến từ đâu, làm mới khi nào lúc trang đang mở, và xoay màn hình hay tiến trình bị kết thúc thì nó ra sao.

| dòng | nguồn | lúc trang đang mở | xoay màn hình | tiến trình bị kết thúc |
|---|---|---|---|---|
| dòng lỗi khi bật | StateFlow của dịch vụ (isRunning, lastError) | tức thì, collectAsState | giữ nguyên (cùng tiến trình) | bị xóa, tính lại từ trạng thái dịch vụ |
| số trang đã lọc / bỏ qua / DoH bị chặn / ECH / proxy | ảnh chụp InjectEvidence.tracker | chụp lại khi mở, khi tiếp tục và mỗi 5 giây khi bộ lọc đang chạy | chụp lại trên trang được tạo lại | bộ đếm tính theo từng tiến trình, "từ lúc bật": về không và ẩn cho đến khi bộ lọc chạy |
| "N min ago" | đồng hồ produceState trên lastPageAt | nhích mỗi 30 giây | tạo lại từ lastPageAt | lastPageAt mất theo tiến trình, dòng bị ẩn khi bộ lọc tắt |
| VPN luôn bật/chế độ chặn kết nối, bộ canh chừng đã sẵn sàng, số lần ngắt, thông báo | HomeReads.light | mỗi 5 giây, cộng mỗi lần tiếp tục | đọc lại khi tiếp tục | giá trị mặc định của bộ nhớ đệm, rồi lần đọc khi tiếp tục |
| trạng thái và số ngày của chứng chỉ | isCaInstalledOrNull/caDaysLeft khi tiếp tục | khi tiếp tục (đi vào cài đặt hệ thống rồi quay lại luôn kết thúc bằng một lần tiếp tục) | rememberSaveable, quét lại | null cho đến khi lần quét trả lời; dòng ghi "checking" |
| trạng thái danh sách lọc | HomeReads.filtersNow trên IO | chờ xong lúc mở; sau "Try again" kiểm lại mỗi 2 giây cho đến khi có kết quả | đọc lại khi tiếp tục | bộ nhớ đệm trước, rồi lần đọc được chờ; "nothing to report" chờ nó |
| DNS riêng tư, pin, giới hạn nền | HomeReads đọc đầy đủ | khi tiếp tục (đổi chúng đưa ứng dụng xuống nền) | đọc lại khi tiếp tục | bộ nhớ đệm trước, rồi khi tiếp tục |

Các biện pháp chống giá trị cũ-sai mà phép kiểm ghim lại:

- Không dòng bằng chứng nào hiện khi bộ lọc đang tắt (notes() không trả gì), nên ảnh chụp đóng băng từ lần chạy trước không bao giờ hiện ra.
- Các lần đọc khi tiếp tục có chốt thế hệ: một lần đọc cũ hơn mà chậm hơn bị bỏ và không thể lật một
  dòng về giá trị cũ hơn.
- Khung hình đầu tiên khởi tạo từ bộ nhớ đệm HomeReads, nên không có gì đọc trên luồng chính
  và không có gì nhấp nháy; lần đọc đầu tiên được chờ là cổng cho "nothing to report".

Các dòng kiểm (tools/status-page-values.js):

- GREEN V1: dòng lỗi khi bật lấy từ StateFlow của dịch vụ (isRunning, lastError) qua collectAsState, nên cập nhật ngay khi dịch vụ báo, lúc trang đang mở
- GREEN V2: các số đếm được chụp lại khi mở trang, ở mỗi ON_RESUME, và mỗi 5 giây khi bộ lọc đang chạy: một trang đang mở thấy số trang đã lọc nhích lên
- GREEN V3: "N min ago" là đồng hồ produceState nhích mỗi 30 giây (khóa theo lastPageAt), nên số phút tiến lên trên trang đang mở và không bao giờ đứng yên giữa lúc compose
- GREEN V4: VPN luôn bật/chế độ chặn kết nối, trạng thái bộ canh chừng đã sẵn sàng, số lần ngắt và công tắc thông báo được đọc lại mỗi 5 giây khi trang đang mở, cộng mỗi lần tiếp tục
- GREEN V5: dòng chứng chỉ quét lại ở mỗi lần tiếp tục (cài trong cài đặt hệ thống đưa ứng dụng xuống nền, nên khi quay lại là bắt được), dòng được rememberSaveable qua một lần xoay màn hình, và cho đến khi lần quét trả lời thì dòng ghi "checking", không bao giờ đoán một trạng thái
- GREEN V6: trạng thái danh sách lọc được đọc lại trên IO khi mở trang và "nothing to report" chờ lần đọc đầu đó (filtersKnown); sau "Try again" dòng kiểm lại mỗi 2 giây cho đến khi lần làm mới xong hoặc bỏ cuộc, nên dòng không bao giờ hiện một lỗi cũ
- GREEN V7: khi bộ lọc dừng, các dòng bằng chứng ẩn đi (notes() không trả gì khi tắt) thay vì đóng băng trên số đếm của lần chạy trước; ảnh chụp đóng băng phía sau chúng không bao giờ hiện ra
- GREEN V8: các lần đọc khi tiếp tục có chốt thế hệ: một lần đọc cũ hơn mà chậm hơn bị bỏ, nên một dòng không thể lật về giá trị cũ hơn
- GREEN V9: DNS riêng tư, pin và trạng thái nền khởi tạo từ bộ nhớ đệm HomeReads (không đọc trên luồng chính, không nhấp nháy) và làm mới ở ON_RESUME; đổi chúng cần cài đặt hệ thống, nơi đưa ứng dụng xuống nền, nên lần đọc khi tiếp tục luôn bắt được
- GREEN V10: các bộ đếm nằm trong bộ nhớ theo từng tiến trình (nghĩa "từ lúc bật") với một lần đặt lại rõ ràng; sau khi tiến trình bị kết thúc chúng bắt đầu từ không và ẩn cho đến khi bộ lọc chạy lại, nên không số đếm cũ nào sống lại được
