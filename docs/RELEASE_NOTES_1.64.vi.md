# YTFocus 1.64 ghi chú phát hành (DRAFT)

Thay đổi giữa bản trước và bản này. versionCode 74, versionName 1.64.

## Đã kiểm
- Trang kết quả bị lọc kết thúc theo cách của YouTube: sau lượt cuối cùng liên tiếp không có card nào (3 với hide-only, 20 với Show-only) thì thả continuation để YouTube tự vẽ No results; có card sống thì đếm lại từ đầu. (`EmptyStreakBoundaryTest`, `RealContinuationTest`)
- Phần đệm cuộn trang xuống đáy trước khi phát sự kiện scroll, nên sentinel continuation thật sự vào viewport. Trên rig 2026-12-12 với bản trước: "cooking" có spacer 666 px, sentinel có trong DOM, trang 770 px / viewport 513 px, 34 s nudge mà không có continuation nào; sự kiện scroll tổng hợp không di chuyển viewport. (`tools/fill-end-test.js`)
- Trang kết quả không có card nào hiển thị vẫn tiếp tục kéo continuation, bất kể tầng nào đã bỏ card: phần đệm giờ chạy khi không có card hiển thị (kể cả khi tầng JSON đã cắt hết và DOM không còn node bị ẩn nào), dừng khi có card hiển thị đầu tiên hoặc khi YouTube tự báo hết kết quả, và dừng sau 60 giây nếu không có cả hai, ghi log `[ytf] fill stop`. Trên rig 2026-12-12 trước bản này: "cooking" 0 card / 0 hiển thị / trắng sau 25 s và 2 lần swipe; "neovim setup" 3 -> 12 card sau 2 lần swipe, nên continuation vẫn chạy. (`tools/fill-end-test.js`)
- Trang tìm kiếm bị lọc không còn bị trắng và bộ lọc không tự ngừng kéo. Trước đây có hai giới hạn kết thúc trang: tầng JSON cắt token continuation sau 5 lượt bị lọc sạch (20 lượt với chế độ chỉ-hiện), nên YouTube kết thúc danh sách; và phần đệm DOM ngừng nudge sau 6 lần / 20 lần mỗi trang. Cả hai đã bỏ: token continuation luôn được giữ, ở cả hai dạng và mọi vị trí, nên trang mà mọi lượt đều bị chặn vẫn tiếp tục phân trang cho tới khi có card không bị chặn; vòng nudge chỉ dừng khi có card không bị chặn hiện ra. (`tools/fill-cap-test.js` 215 nudge / 433 card, `tools/fill-refill-test.js`, `tools/fill-budget-test.js` 9/9, `EmptyStreakBoundaryTest` 5/5, `RealContinuationTest`)

## Chưa kiểm
- Số đo trên thiết bị cho một query bị chặn toàn bộ và một query lẫn lộn sẽ có sau khi build; ghi trong STATUS.md.
