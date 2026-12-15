# YTFocus 1.61 ghi chú phát hành (DRAFT)

Thay đổi giữa bản trước và bản này. versionCode 71, versionName 1.61.

## Đã kiểm
- Trang tìm kiếm bị lọc không còn bị trắng và bộ lọc không tự ngừng kéo. Trước đây có hai giới hạn kết thúc trang: tầng JSON cắt token continuation sau 5 lượt bị lọc sạch (20 lượt với chế độ chỉ-hiện), nên YouTube kết thúc danh sách; và phần đệm DOM ngừng nudge sau 6 lần / 20 lần mỗi trang. Cả hai đã bỏ: token continuation luôn được giữ, ở cả hai dạng và mọi vị trí, nên trang mà mọi lượt đều bị chặn vẫn tiếp tục phân trang cho tới khi có card không bị chặn; vòng nudge chỉ dừng khi có card không bị chặn hiện ra. (`tools/fill-cap-test.js` 215 nudge / 433 card, `tools/fill-refill-test.js`, `tools/fill-budget-test.js` 9/9, `EmptyStreakBoundaryTest` 5/5, `RealContinuationTest`)

## Chưa kiểm
- Số đo trên thiết bị cho một query bị chặn toàn bộ và một query lẫn lộn sẽ có sau khi build; ghi trong STATUS.md.
