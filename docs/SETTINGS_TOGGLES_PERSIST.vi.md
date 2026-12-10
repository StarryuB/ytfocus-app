Bản VI của docs/SETTINGS_TOGGLES_PERSIST.md @ 9ba1e2a7

# Công tắc trong Cài đặt: thứ tự ghi, lưu bền, hiệu lực, giá trị mặc định

Mỗi công tắc trên trang Chặn, bốn câu hỏi:

1. Thứ tự ghi: trạng thái công tắc là flow của DataStore, không phải bản sao cục bộ. Một lần chạm khởi chạy
   Settings.setToggle (một lần sửa có chốt; khóa lạ bị từ chối) và công tắc chỉ lật khi
   giá trị đã lưu quay về. Ghi trước, giao diện sau.
2. Tiến trình bị kết thúc: giá trị nằm trong DataStore; dịch vụ đọc lại flow cấu hình nghiêm ngặt ở
   mỗi lần bật trước khi lọc, và trang thu thập lại khi mở.
3. Hiệu lực: dịch vụ theo flow cấu hình khi đang chạy; mỗi thay đổi tăng
   phiên bản payload, nên lần tải trang YouTube kế tiếp dùng các công tắc mới. Không cần khởi động lại, và
   không có gì phải công bố theo từng công tắc. Một trang đã tải xong giữ script cũ cho đến khi
   tải lại, vì việc chèn mã xảy ra lúc tải trang. Một lần đọc kho lưu lỗi thì giữ cấu hình tốt
   cuối cùng thay vì nới lỏng bộ lọc về mặc định.
4. Mặc định: giao diện bắt đầu từ Config() và một khóa thiếu trong kho rơi về cùng
   giá trị mặc định của Config(), nên khung hình đầu không thể lệch với mã.

| công tắc | mặc định |
|---|---|
| hideHome | bật |
| hideSidebar | bật |
| hideRecommended | bật |
| hideChat | bật |
| hidePlaylist | bật |
| hideFundraiser | bật |
| hideEndscreen | bật |
| hideEndcards | bật |
| hideShorts | bật |
| hideComments | bật |
| hideMixes | bật |
| hideMerch | bật |
| hideVideoInfo | bật |
| hideHeader | bật |
| hideNotifications | bật |
| hideInapt | bật |
| hideExplore | bật |
| hideMoreFromYouTube | bật |
| hideSubscriptions | bật |
| hideInaptShelves | tắt |
| hideActionBar | tắt |
| hideChannelBar | tắt |
| hideDescription | tắt |
| hideCommentAvatars | tắt |
| redirectHomeToSubs | tắt |
| disableAutoplay | bật |
| disableAnnotations | bật |
| filterComments | tắt |
| showOnChannels | tắt |

Một cặp phụ thuộc: khi redirectHomeToSubs bật, hideSubscriptions bị vô hiệu kèm
lý do hiển thị (chuyển hướng dẫn tới Đăng ký); giá trị đã lưu không bị đụng và quay
lại khi chuyển hướng tắt. Công tắc bật chủ đề và danh sách từ khóa đi cùng
flow (Topics.compile gộp chúng vào Config), nên chúng theo mọi câu trả lời ở trên.

Các dòng kiểm (tools/settings-toggles-persist.js):

- GREEN T1: ghi trước, giao diện theo sau: trạng thái công tắc là flow của DataStore (collectAsState), và một lần chạm chỉ khởi chạy Settings.setToggle; công tắc lật khi giá trị đã lưu quay về, không lật lạc quan
- GREEN T2: 29 công tắc, một bộ ở mọi nơi: các nhóm trang, nhãn, danh sách trường của kho, ánh xạ valueOf/with và giá trị mặc định của Config đều gọi cùng các trường, nên không công tắc nào được hiện mà không được lưu, hay được lưu mà không được hiện
- GREEN T3: sống sót khi tiến trình bị kết thúc: lần ghi là một lần sửa DataStore có chốt (khóa rác bị từ chối), và dịch vụ đọc lại flow cấu hình nghiêm ngặt ở mỗi lần bật (ngân sách 2 giây) trước khi lọc
- GREEN T4: không cần khởi động lại: dịch vụ theo flow cấu hình và FilterConfig.update tăng phiên bản payload ở mỗi thay đổi, nên lần tải trang kế tiếp lọc theo các công tắc mới; một trang YouTube đã tải xong giữ script cũ cho đến khi tải lại (việc chèn mã tính theo từng lần tải trang). Một lần đọc kho lỗi thì giữ cấu hình tốt cuối cùng, không bao giờ về một mặc định đã nới lỏng
- GREEN T5: mặc định khớp ở lần mở đầu: giao diện bắt đầu từ Config(), và một khóa thiếu trong kho rơi về cùng giá trị mặc định của Config() (21 bật, 8 tắt), nên khung hình đầu không bao giờ lệch với mặc định trong mã
- GREEN T6: hideSubscriptions bị vô hiệu kèm lý do nêu rõ khi redirectHomeToSubs bật (và hàng chuyển hướng có ghi chú); giá trị đã lưu không đổi, nên tắt chuyển hướng thì lựa chọn của người dùng được khôi phục
