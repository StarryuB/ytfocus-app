# YTFocus 1.65 ghi chú phát hành (DRAFT)

Thay đổi giữa bản trước và bản này. versionCode 75, versionName 1.65.

## Đã kiểm
- Không còn giới hạn nào do ứng dụng đặt để kết thúc trang bị lọc: card sống ở lượt sạch thứ 6 (hide-only) hay trang 21 (Show-only) vẫn tới được. Vòng kéo chỉ dừng khi có card hiển thị, khi trang không còn sentinel continuation, khi YouTube tự báo hết kết quả, hoặc chốt an toàn 60 giây. (`LateSurvivorTest`, `tools/fill-end-test.js` 5/5)
- Cắt continuation của 1.64 không có trong bản này: không còn gì do ứng dụng làm kết thúc một trang đã bị lọc, nên dòng của 1.64 về việc thả token sau 3 lượt sạch (hide-only) hay 20 lượt (Show-only) không còn đúng với 1.65. (`LateSurvivorTest`, `RealContinuationTest`)
- Phần đệm cuộn trang xuống đáy trước khi phát sự kiện scroll, nên sentinel continuation thật sự vào viewport. Trên rig 2026-12-12 với bản trước: "cooking" có spacer 666 px, sentinel có trong DOM, trang 770 px / viewport 513 px, 34 s nudge mà không có continuation nào; sự kiện scroll tổng hợp không di chuyển viewport. (`tools/fill-end-test.js`)
- Trang kết quả không có card nào hiển thị vẫn tiếp tục kéo continuation, bất kể tầng nào đã bỏ card: phần đệm giờ chạy khi không có card hiển thị (kể cả khi tầng JSON đã cắt hết và DOM không còn node bị ẩn nào), dừng khi có card hiển thị đầu tiên hoặc khi YouTube tự báo hết kết quả, và dừng sau 60 giây nếu không có cả hai, ghi log `[ytf] fill stop`. Trên rig 2026-12-12 trước bản này: "cooking" 0 card / 0 hiển thị / trắng sau 25 s và 2 lần swipe; "neovim setup" 3 -> 12 card sau 2 lần swipe, nên continuation vẫn chạy. (`tools/fill-end-test.js`)
- Trang tìm kiếm bị lọc không còn bị trắng và bộ lọc không tự ngừng kéo. Trước đây có hai giới hạn kết thúc trang: tầng JSON cắt token continuation sau 5 lượt bị lọc sạch (20 lượt với chế độ chỉ-hiện), nên YouTube kết thúc danh sách; và phần đệm DOM ngừng nudge sau 6 lần / 20 lần mỗi trang. Cả hai đã bỏ: token continuation luôn được giữ, ở cả hai dạng và mọi vị trí, nên trang mà mọi lượt đều bị chặn vẫn tiếp tục phân trang cho tới khi có card không bị chặn; vòng nudge chỉ dừng khi có card không bị chặn hiện ra. (`tools/fill-cap-test.js` 215 nudge / 433 card, `tools/fill-refill-test.js`, `tools/fill-budget-test.js` 9/9, `EmptyStreakBoundaryTest` 5/5, `RealContinuationTest`)

## Chưa kiểm
- Số đo trên thiết bị cho một query bị chặn toàn bộ và một query lẫn lộn sẽ có sau khi build; ghi trong STATUS.md.
