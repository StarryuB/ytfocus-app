Bản VI của docs/WEBSOCKET_UPGRADE.md @ be859111

# WebSocket / Upgrade qua proxy (kiểm 2026-12-08, không có lỗi)

Một cú bắt tay WebSocket gặp gì trên từng đường, và vì sao chat trực tiếp của YouTube không bị nó làm hỏng.

## Đường MITM (máy chủ youtube.com): một 501 sạch, tức thì

Bộ chuyển tiếp là đường HTTP/1.1 có đệm và không thể chuyển một lần đổi giao thức, nên nó nói thẳng điều đó:

- `Http1.kt:963-965`: một yêu cầu Upgrade (hoặc một CONNECT lồng) bị từ chối trước khi liên lạc với
  máy chủ gốc. Câu trả lời là `Http1.kt:531 (NOT_IMPLEMENTED)`: 501, Content-Length: 0,
  Connection: close. Không treo, không trạng thái nửa mở, không có gì đi lên phía trên.
- Việc nhận ra dựa trên header (`Http1.kt:525-528 (isUpgrade)`): một header `Upgrade` HOẶC một token
  "upgrade" trong Connection. `Upgrade-Insecure-Requests: 1` đúng là KHÔNG phải upgrade
  (đã ghim RelayLimitsTest.kt:1668).
- Ghim: RelayLimitsTest.kt:1663 (501, không gì đi lên), WsUpgradeTimeoutTest.kt:94 (một
  URL ws tên live_chat: 501 + Connection: close + máy chủ gốc không bị liên lạc),
  WsUpgradeTimeoutTest.kt:101 (upgrade chỉ có token trong Connection).
- Chiều ngược lại cũng nghiêm như vậy: máy chủ gốc tự ý trả 101 thì kết nối bị cắt
  và máy khách nhận một 502 sạch (`Http1.kt:1107`; RelayLimitsTest.kt:1525,
  ghim 101 không được mời của RelayFuzzTest). Xem INTERIM_1XX.md để có bảng 1xx đầy đủ.

Hàm dựng WebSocket của trình duyệt gặp 501 thì lỗi nhanh - cùng dạng lỗi như mọi
mạng chặn WebSocket (proxy công ty, đường chỉ có HTTP/2, nơi cần CONNECT mở rộng RFC 8441 và bộ chuyển tiếp
HTTP/1.1 này không bao giờ nói tới). JS của trang có đưa ra phương án dự phòng thì dùng nó.

## Đường hầm (mọi máy chủ khác): không đụng tới

Máy chủ không phải youtube.com đi đường hầm: sau `200 Connection Established` proxy sao chép byte thô
hai chiều (ProxyServer.kt:249-258 tunnel/tunnelInner, Tunnel.run). Phiên TLS - và
mọi cú bắt tay WebSocket bên trong - là đầu-cuối giữa trình duyệt và máy chủ gốc. WebSocket tới
các máy chủ đi đường hầm không thể bị proxy làm hỏng.

## Chat trực tiếp của YouTube có cần WebSocket qua MITM không?

Không. Bằng chứng, kiểm ngày 2026-12-08:

- Một cuộc điều tra bằng devtools trên trang thật (2023, https://qna.habr.com/q/1300508) đã tìm
  kênh WebSocket, SSE và service worker và không thấy cái nào: chat đến qua các lần POST định kỳ
  `https://www.youtube.com/youtubei/v1/live_chat/get_live_chat` với khoảng cách thích ứng theo
  mức độ hoạt động của chat (long polling do máy chủ điều khiển qua timeout của continuation).
- Cả hệ sinh thái bên thứ ba (lớp phủ chat, chatterino-yt, yt-chat-proxy và tương tự) đều poll
  cùng endpoint InnerTube `get_live_chat` bằng POST; không cái nào có đường truyền WebSocket tới youtube.com.

Vậy 501 không bao giờ gặp nhu cầu thật nào của một trang YouTube: chat trực tiếp và phát lại chat trực tiếp là các
POST thường trên đường JSON, mà bộ chuyển tiếp xử lý (và lọc) như mọi lời gọi youtubei. Iframe chat
của trang xem (www.youtube.com/live_chat) là một GET tài liệu, không phải Upgrade. Ghi chú thiết kế của INTERIM_1XX
.md ("YouTube live features are long-polled /youtubei POSTs") vẫn đúng.

Nếu một ngày YouTube đưa ra đường truyền trực tiếp bằng WebSocket trên youtube.com, lỗi sẽ thấy được và
có giới hạn: lỗi hàm dựng ws -> phương án dự phòng của chính trang (vốn đã long poll), không bao giờ kẹt im lặng,
vì việc từ chối là tức thì và kết nối đóng sạch.
