Bản VI của docs/MEDIA_RANGE.md @ 2f370ea7

# Máy chủ media, đường hầm và Range/206 (kiểm 2026-12-08, không có lỗi)

Proxy giải mã máy chủ nào và đi đường hầm với máy chủ nào, byte media thật của YouTube chảy ở đâu, và
các dải byte hoạt động ra sao trên từng đường.

## Bảng máy chủ -> đường đi

Bộ điều phối CONNECT quyết định theo từng máy chủ (ProxyServer.kt:200-220):

| Máy chủ | Đường đi | Lý do |
| --- | --- | --- |
| `youtube.com`, `*.youtube.com` | MITM (giải mã, lọc, chuyển tiếp) | `FilterConfig.isTarget` (FilterConfig.kt:152-158): đúng tên miền hoặc tên miền con, chỉ ASCII, chỉ bảng chữ cái của tên máy chủ |
| `*.googlevideo.com` (luồng video/âm thanh) | đường hầm, mù | không phải tên youtube.com: `isTarget` là false |
| `i.ytimg.com`, `yt3.ggpht.com` (ảnh thu nhỏ) | đường hầm, mù | như trên |
| mọi thứ còn lại | đường hầm, mù | như trên |

Đường hầm là sao chép byte thô sau `200 Connection Established` (ProxyServer.kt:220): TLS chạy
đầu-cuối giữa trình duyệt và máy chủ gốc và proxy không bao giờ phân tích một byte nào. Vì vậy media
YouTube thật - `/videoplayback` trên googlevideo, ảnh thu nhỏ trên ytimg - không bao giờ đi qua bộ chuyển tiếp.
Range, 206, Accept-Ranges và If-Range trên các URL đó chỉ là chuyện giữa trình duyệt và máy chủ gốc; proxy
không thể làm sai. Việc tạm dừng MITM 5 phút sau nhiều lần bắt tay bị từ chối
(ProxyServer.kt:213-218) chỉ áp dụng cho máy chủ youtube.com.

## Range qua bộ chuyển tiếp MITM (máy chủ youtube.com)

Yêu cầu loại media vẫn có thể đến chính youtube.com, và bộ chuyển tiếp xử lý chúng theo kiểu đi thẳng:

- Yêu cầu có Sec-Fetch-Dest là script/style/image/font/audio/video/track không bao giờ bị viết lại
  (`Http1.kt:376 (PASS_THROUGH_DESTS)`, `Http1.kt:405-408 (rewritableKind)`), nên header Range của nó
  được chuyển nguyên văn và Accept-Encoding được giữ thay vì bị thay
  (`Http1.kt:410-414 (upstreamAcceptEncoding)`; đã ghim RelayRangeTest.kt:104, :114).
- Một phản hồi 206 không bao giờ bị coi là tài liệu: `Http1.kt:1117 (partial)` ép isHtml/isJson
  là false, nên không có chèn mã và không có lọc JSON nào đụng vào các byte, và Content-Range/Content-Length
  vẫn đúng (RelayRangeTest.kt:104-130, RelayLimitsTest.kt:1559, :1543). Một 206 nói dối rằng
  mình là text/html vẫn không bị viết lại (RelayRangeTest.kt:158).
- Accept-Ranges không nằm trong SKIP_RESP (`Http1.kt:20-24`): lời quảng bá của máy chủ gốc đến được
  trình duyệt, nên phần tử media biết là tua được (đã ghim
  RelayRangeTest.acceptRangesAdvertisementReachesTheClient).
- Một 416 trượt dải được chuyển thẳng cùng Content-Range của nó (RelayRangeTest.kt:136).
- Media nén br/zstd được chuyển từng byte, header Content-Encoding còn nguyên
  (RelayRangeTest.kt:114).

## If-Range và tua video

Các bộ kiểm chứng chỉ bị bỏ ở nơi bộ chuyển tiếp viết lại: một GET/HEAD tài liệu có thể viết lại bỏ
If-None-Match/If-Modified-Since/If-Match/If-Unmodified-Since/If-Range
(`Http1.kt:83 (CONDITIONAL_REQ)`, `Http1.kt:1032-1043`), và khi If-Range đi thì Range đi theo
- khi đó máy chủ gốc trả 200 với cả trang thay vì một 206 ghép từ một bản đã đổi mà bộ lọc không còn khớp
  (CacheRewriteTest.kt:105). Với yêu cầu media thì không gì bị viết lại, nên If-Range và Range đều đến máy chủ gốc
  và nó quyết định 206 hay 200 theo RFC 9110
  13.1.5 (đã ghim RelayRangeTest.ifRangeAndRangeOnAMediaRequestReachTheOrigin).

Trong thực tế khi tua: phần tử video lấy các dải từ googlevideo (đường hầm, không đụng tới), nên
việc tua video không bị proxy ảnh hưởng trên mọi đường.

## Thân media lớn và ngân sách viết lại

Chỉ các thân có thể viết lại mới được đệm và tính vào BodyBudget. Media đi thẳng và được truyền
không đệm: một khúc media 3 MB đến nguyên vẹn (RelayRangeTest.kt:130), và các đường ngân sách tải lên theo luồng /
thân theo luồng không bao giờ bật cho nó. Các chốt tổng thời gian (TIMEOUT_OUTCOMES.md) vẫn
chặn một luồng media bị kẹt như mọi kết nối khác, nhưng không có ngân sách kích thước nào viết lại hay cắt
byte media.
