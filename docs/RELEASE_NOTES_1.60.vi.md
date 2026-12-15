# YTFocus 1.60 - ghi chú phát hành (DRAFT)

Thay đổi so với bản trước. versionCode 70, versionName 1.60.

## Đã kiểm
- Thẻ bị chặn được ẩn trước khi kịp hiện. Thẻ có tiêu đề tới sau khi thẻ vào DOM trước đây bị xét trễ một frame (lượt rAF), nên có thể hiện một lần rồi biến mất: 100% thẻ bị ẩn có khoảng 1 frame (2-35 ms) giữa lúc vào DOM và lúc bị ẩn, 51-128 thẻ mỗi query trên m-search (2026-12-12). Giờ observer xét chính thẻ chứa nút vừa đổi ngay trong callback của nó, callback này chạy trước lần vẽ kế tiếp. Cùng hai query, mỗi query hai lượt: mọi thẻ bị ẩn đều bị ẩn ngay trong frame nó vào DOM, 0 thẻ trễ một frame (106/106 và 125/129 với "tingles", 8/8 và 9/9 với "rain sounds"). Phần giữ 300 ms cho thẻ chưa có tiêu đề đã bỏ: chưa lượt đo nào chạy tới nó. (`tools/kw-hide-before-paint-test.js`)

## Chưa kiểm
- Đo trong harness Chromium chèn vào HTML trả về, chưa đo trên máy. Chạy rig ngay sau khi build; bộ lọc chủ đề trên rig cắt thẻ ở tầng dữ liệu nên đường ẩn trong DOM không phát huy ở đó.
