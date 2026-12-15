# Đề xuất chữ cần the owner quyết

Chỉ thêm tài liệu. Không đổi chuỗi nào, không đổi file nào khác. Mọi mục dưới đây chờ quyết định của the owner về chữ.

Cột "320dp" ở mục B là mô hình đo riêng bằng phông Inter của ứng dụng (cùng file inter_variable.ttf), cỡ chữ HexTokens.NoteSp = 13 sp, trọng lượng thường, lề trang 16 dp mỗi bên (PageScaffold) cộng lề chữ 16 dp mỗi bên (cả ba chuỗi đều nằm trong khối có padding horizontal 16 dp). Cột chữ vì vậy rộng 256 dp ở màn 320 dp và 296 dp ở màn 360 dp. Cả ba nhãn đặt lines = Int.MAX_VALUE (không cắt, không dấu …), nên thêm dòng chỉ làm khối cao hơn trong trang cuộn. Gradle chưa chạy, chưa có số của test thật; sai số của mô hình khoảng một dòng. Mục A là tài liệu markdown, không có độ rộng màn hình.

## A. Cấu trúc câu trong tài liệu tiếng Việt

| # | Vị trí | Chuỗi hiện tại | Đề xuất | Lý do | 320dp |
|---|---|---|---|---|---|
| A1 | docs/RELEASE_NOTES_1.0.vi.md:40 | Ứng dụng giữ một exact alarm mỗi 60 giây để tự khởi động lại, loại này bị Google Play hạn chế. | YTFocus đặt một exact alarm mỗi 60 giây để tự khởi động lại. Google Play hạn chế loại báo thức này, nên bản này chỉ để sideload. | "giữ" dịch máy từ "holds"; hai ý dính vào một câu | Không áp dụng (tài liệu). Test: giữ "mỗi 60 giây" nên DocClaimsTest (dòng 62) vẫn đạt |
| A2 | docs/RELEASE_NOTES_1.0.vi.md:49 | ...bộ lọc để YouTube đi qua không lọc trong 5 phút và màn hình chính hiện "Trình duyệt chưa tin. Chạm để sửa." | Bỏ câu thứ hai (đã có ở dòng 15), hoặc: ...bộ lọc cho YouTube đi qua mà không lọc trong 5 phút. | Câu thứ hai lặp dòng 15; "để ... đi qua không lọc" khó đọc | Không áp dụng (tài liệu) |
| A3 | docs/GUIDE.vi.md:55 | Biến thể độ rộng và kiểu chữ (chữ toàn chiều rộng, chữ trong vòng tròn hoặc in đậm toán học, chữ ghép) cũng được gộp, đ tính là d, ß là ss, ς cuối từ là σ, và ký tự định dạng vô hình bị bỏ. | Các biến thể Unicode cũng được gộp: chữ toàn chiều rộng, chữ trong vòng tròn, chữ in đậm kiểu toán học, chữ ghép. Ngoài ra đ tính là d, ß là ss, ς cuối từ là σ, và ký tự định dạng vô hình bị bỏ. | Một câu quá dài, nhiều ý | Không áp dụng (tài liệu) |
| A4 | docs/GUIDE.vi.md:97 | ...mỗi mục 200 ký tự (dữ liệu dài hơn bị cắt khi đọc, và sửa danh sách chủ đề sẽ ghi bản đã cắt trở lại). | ...mỗi mục 200 ký tự. Dữ liệu dài hơn bị cắt khi đọc; nếu bạn sửa danh sách chủ đề, bản đã cắt được ghi lại. | Câu 200 ký tự có ngoặc dài | Không áp dụng (tài liệu) |

Nguồn của A1 đến A4: docs/vi-wording-proposals.md, mục 1, 2, 6, 8.

A1 đã đóng: câu cũ ở RELEASE_NOTES_1.0.vi.md dòng 40 đã được viết lại khi đọc ghi chú phát hành (nay nói 5 phút khi bộ lọc chạy, 60 giây khi tắt hoặc khi bật "Chặn kết nối không dùng VPN", và "báo thức chính xác (exact alarm)"), nên đề xuất cũ không còn khớp.
A2 đã áp, bản gọn: dòng 49 của RELEASE_NOTES_1.0.vi.md nay kết thúc ở "...bộ lọc cho YouTube đi qua mà không lọc trong 5 phút."; câu "Trình duyệt chưa tin. Chạm để sửa." chỉ còn ở dòng 15.

Kiểm test (đọc code, chưa chạy gradle): DocViStringsTest chỉ đọc cụm nằm trong dấu nháy kép có chữ tiếng Việt có dấu và đòi nó là chuỗi values-vi. A1, A3, A4 không có dấu nháy kép nên test không đọc. A2 phương án bỏ câu thứ hai chỉ bỏ một cụm nháy kép đã có ở dòng 15, không làm test đỏ; phương án viết lại không có nháy kép. DocClaimsTest chỉ đọc "mỗi 60 giây" trong notesVi (A1 giữ nguyên cụm này). Không test nào trong ui/Doc*Test.kt chứa nguyên văn các câu A1 đến A4 (grep từng cụm: không có kết quả). Rủi ro còn lại là các test từ-vựng (DocTermsTest, DocViWordingTest) đọc theo danh sách từ cấm; chữ đề xuất không có "app", "bấm vào", "ngân sách" nên không chạm.

## B. Chữ TalkBack đọc (EN và VI)

Cách TalkBack đọc là dự đoán, chưa nghe trên máy thật.

| # | Chuỗi | Hiện tại | Đề xuất | Lý do | 320dp |
|---|---|---|---|---|---|
| B1 | keywords_help, topic_syntax_hint, kw_warn_glued_bang, kw_warn_exclusion_only, kw_warn_double_marker (EN và VI) | Ví dụ keywords_help VI: "...=từ chỉ khớp đúng từ đó. ^từ khớp tiêu đề..." và kw_warn_glued_bang VI: "cần dấu cách trước “!” để tạo ngoại lệ" | Gọi tên ký hiệu bằng chữ cạnh ví dụ: "Dấu bằng: =từ chỉ khớp...", "Dấu mũ: ^từ khớp...", "trước dấu chấm than để tạo ngoại lệ" | "=", "^", "!" có thể bị đọc thành tên ký hiệu hoặc bị bỏ, tùy mức đọc dấu của người dùng | keywords_help VI +18 ký tự, ở 320 dp: 4 lên 5 dòng (1.0), 6 giữ 6 (1.3), 9 lên 10 (2.0); ở 360 dp: 4 giữ 4, 5 giữ 5, 8 lên 9. kw_warn_glued_bang VI +20 ký tự, 320 dp: 3 lên 4, 4 lên 5, 6 lên 7; 360 dp: 3 giữ 3, 3 lên 4, 5 lên 6. keywords_help EN (thêm "Equals sign:" và "Caret:") +26 ký tự, 320 dp: 5 lên 6, 6 lên 7, 10 lên 11. Các chuỗi kw_warn_exclusion_only và kw_warn_double_marker chưa đo (chưa có chữ đề xuất) |
| B2 | setup_cert_steps, setup_cert_steps_14, ca_steps_honor (EN và VI) | "1. Mã hóa và thông tin xác thực\n2. Cài đặt chứng chỉ, Chứng chỉ CA\n3. Vẫn cài đặt, %1$s (trong Tải xuống)" | Cuối mỗi bước thêm dấu chấm: "1. Mã hóa và thông tin xác thực.\n2. ... .\n3. ... ." | Các bước ngăn bằng xuống dòng có thể đọc liền một mạch; dấu chấm tạo chỗ ngắt. Tên tệp YTFocus-CA-<hash>.pem vẫn đọc từng ký tự, không sửa được bằng chữ | +1 ký tự mỗi bước, mỗi bước đã nằm một dòng riêng: không thêm dòng, trừ khi bước đang vừa khít cột (chưa đo) |
| B3 | status_ech (EN và VI) | "%d kết nối dùng ECH nên không được lọc." | "%d kết nối dùng ECH (Encrypted Client Hello) nên không được lọc." hoặc bỏ nhắc ECH | "ECH" đọc thành chữ hoặc "ech" | status_ech (số nhiều) VI +25 ký tự, 320 dp: 1 lên 2 (1.0), 2 lên 3 (1.3), 2 lên 4 (2.0); 360 dp: 1 lên 2, 2 giữ 2, 2 lên 3. EN +25 ký tự, 320 dp: 2 giữ 2, 2 lên 3, 3 lên 4; 360 dp: 1 lên 2, 2 lên 3, 3 lên 4. Tăng nhiều nhất trong nhóm B |
| B4 | kw_warn_glued_bang, kw_warn_exclusion_only (chỉ EN) | "...put a space before \"!\" to make an exclusion, e.g. remix !=word." | Đổi "e.g." thành "for example" | "e.g." đọc "e g" hoặc "for example" tùy giọng | EN +7 ký tự mỗi chuỗi, 320 dp: kw_warn_glued_bang 3, 4, 6 dòng không đổi (1.0, 1.3, 2.0); kw_warn_exclusion_only 3 và 4 không đổi, 7 lên 8 ở 2.0; 360 dp: kw_warn_glued_bang 3 lên 3, 3 lên 4 ở 1.3, 5 giữ 5 |
| B5 | cert_expires (EN và VI) | Ngày dùng DateFormat.MEDIUM: VI ra "8 thg 12, 2026" | DateFormat.LONG: "8 tháng 12, 2026" | "thg" là viết tắt, TTS có thể đánh vần | Đã làm trong code (không đổi chuỗi), commit 85cbb945 (z20: c900a98f). Dòng ngày dài thêm 3 ký tự ở VI, dòng đứng riêng cột đầy đủ, chưa đo |

Không cần đổi: DNS, VPN, OK, số nhiều (đọc chấp nhận được).

## C. Đã áp dụng (the owner quyết)

| Mục | Thay đổi | Chỗ |
|---|---|---|
| Chạm thay bấm | "không bấm được" thành "không chạm được" | app/src/main/res/values-vi/strings.xml, chuỗi cert_admin_hint (khớp docs/GUIDE.vi.md) |
| Câu vướng | "không đọc được được giữ nguyên" thành "không đọc được sẽ được giữ nguyên" | docs/GUIDE.vi.md:97 |
| Chạm thay bấm | "không bấm gì" thành "không chạm gì" | docs/RC_CHECKLIST.vi.md:82 |
| Giữ nguyên | "bấm" cho phím hệ thống (Space, Back) | docs/GUIDE.vi.md:45, docs/RC_CHECKLIST.vi.md:80-82 |

Ghim bằng DocViApplyTest. Mục A và B ở trên vẫn chờ quyết định.

## D. values-vi read-through (items 3 and 4 open, 1 and 2 kept, 5 applied)

Read-through of every string in values-vi against values (z20 base). Each item is a judgment call or needs a check on a real device, so none was changed. Checks that came back clean: one word for each concept in the tone-mark, certificate, filter, app and Data Saver tests; "bạn" used throughout; no "Nhấn" or "Bấm" (the app says "Chạm"); no trailing spaces; no three-dot text; all plurals have "other".

The length limits stay: a short VI string may be at most 1.3 times its EN string when it is over 24 characters, and 1.4 times when it is over 20.

| key | now | proposal | reason |
|---|---|---|---|
| status_doh_hint | chọn "Automatic" | kept in English | It is the real label of the browser setting, so the sentence quotes it as shown on screen. |
| cert_install_failed | search for "Install from device storage" on Samsung | kept in English | It is the real label in Samsung settings, quoted as shown on screen. |
| t_hideChat | Ẩn chat trực tiếp | Ẩn trò chuyện trực tiếp | blocks_group_comments says "Bình luận và trò chuyện", so the same thing has two names. The proposal is 22 characters against 14 in EN (1.57), over the 1.4 limit, so it needs the limit to move or a shorter wording such as "Ẩn trò chuyện". |
| t_hideHome | Ẩn bảng tin | keep, or "Ẩn luồng Trang chủ" | The group title and the Open Subscriptions as Home toggle say "Trang chủ", the toggle says "bảng tin". The meaning is clear, so this is only a naming choice. |
| setup_b2 | Chỉ để lọc youtube.com. | Để YTFocus chỉ lọc youtube.com. | Applied. The old line had no subject. 31 characters against 37 in EN. |

## E. Tiêu đề thông báo ở cỡ chữ 2.0

Chưa đổi chuỗi nào. Mọi mục dưới đây chờ the owner quyết định về chữ. Gradle chưa chạy; số là từ mô hình `tools/vi-layout-more.py` (phông Inter 500, 14 sp nhân cỡ chữ). Chiều rộng chữ của thông báo là GIẢ ĐỊNH 230 dp trên màn 320 dp: Android vẽ thông báo, không phải app, và chiều rộng thật khác theo bản Android và hãng máy.

Đọc code (WatchdogRestart.post, YtVpnService dòng 960 và 983, dòng 473):
- Mọi cảnh báo (id 2 đến 7) đặt `setContentTitle` + `setContentText` và luôn dùng `BigTextStyle` với đúng chuỗi nội dung (`alertNeedsBig(text) = text.isNotEmpty()`, YtVpnService đặt BigText trực tiếp). Vậy khi người dùng mở rộng, nội dung được đưa nguyên văn. Mô hình không đọc được giới hạn số dòng của Android cho BigText (không có trong code); ở 2.0 nội dung dài nhất là 9 dòng (EN, alert_noalarm_text) ở chiều rộng giả định. Chưa kiểm trên máy thật.
- Thông báo đang chạy (notif_title) chỉ có tiêu đề và nút "Dừng", không có nội dung, nên không có BigText để dự phòng. Tiêu đề bị cắt từ 1.3 ("YTFocus is filtering You…"). Phần bị cắt là "YouTube", phần đầu vẫn là tên app và trạng thái, nên đọc được. Không cần đổi.
- Tên app đã hiện ở dòng đầu của mọi thông báo (do hệ thống), nên "YTFocus" trong tiêu đề không phải là thông tin duy nhất. Màn khóa: id 2 đến 7 dùng VISIBILITY_PRIVATE, id 1 dùng SECRET, nên tiêu đề không được dựa vào ở màn khóa.
- `ca_failed` đi cùng tiêu đề "alert_stopped_title" (id 2). Nội dung "Không đọc được chứng chỉ. Bộ lọc chưa bật." không nói "Chạm", dù chạm mở màn chứng chỉ. Chỉ ghi nhận, không đề xuất.

Phần quan trọng nằm cuối tiêu đề thì bị cắt trước. Ở 2.0 còn thấy khoảng 15 ký tự:

| Chuỗi | Hiện tại | Ở 2.0 còn thấy | Mất gì | Đề xuất EN | Đề xuất VI | Rộng ở 2.0 (dp, giả định 230) |
|---|---|---|---|---|---|---|
| alert_stopped_title | YTFocus filter stopped / Bộ lọc YTFocus đã dừng | "YTFocus filter …" / "Bộ lọc YTFocu…" | trạng thái "stopped" / "đã dừng" | Filter stopped | Bộ lọc đã dừng | 185 / 200 |
| alert_noalarm_title | Auto-restart is off / Tự bật lại đang tắt | "Auto-restart is …" / "Tự bật lại đang …" | "off" / "tắt" | No auto-restart | Không tự bật lại | 206 / 210 |
| alert_browser_title | No supported browser / Thiếu trình duyệt hỗ trợ | "No supported …" / "Thiếu trình duy…" | danh từ "browser" / một phần "trình duyệt" | Browser missing | Thiếu trình duyệt | 222 / 227 (sát giới hạn) |
| alert_ipv6_title | No IPv4 on this network / Mạng này không có IPv4 | "No IPv4 on this…" / "Mạng này khô…" | VI mất "không có IPv4" | No IPv4 | Không có IPv4 | 106 / 195 |
| alert_lockdown_title | Network is blocked / Mạng đang bị chặn | "Network is blo…" / "Mạng đang bị …" | "blocked" / "chặn" | Network blocked | Mạng bị chặn | 228 (sát giới hạn) / 181 |
| alert_consent_title | Turn YTFocus back on / Bật lại YTFocus | "Turn YTFocus …" / đủ | EN mất "back on" (động từ "Turn" vẫn thấy) | Giữ nguyên | Giữ nguyên | |
| notif_title | YTFocus is filtering YouTube / YTFocus đang lọc YouTube | "YTFocus is filt…" | "YouTube" | Giữ nguyên | Giữ nguyên | |

Quy tắc đề xuất: đặt trạng thái hoặc hành động trước, bỏ tên app khỏi tiêu đề (hệ thống đã hiện nó), giữ tiêu đề dưới khoảng 200 dp ở 2.0. Với tiêu đề mới, thông tin chính vẫn thấy được ngay cả khi bị cắt.

Nếu đổi, các chỗ phải đổi theo (đọc bằng grep, chưa chạy test):
- app/src/main/res/values/strings.xml và values-vi/strings.xml (6 chuỗi).
- docs/GUIDE.vi.md trích alert_noalarm_title (DocViUiQuotesTest dòng 16), docs/RC_CHECKLIST.vi.md trích alert_stopped_title (dòng 18), và bản EN tương ứng nếu có. Phải dùng cùng cụm chữ.
- NotifTextPinTest: độ dài tiêu đề 5..32 và tối đa 40 (các đề xuất đều thỏa); docs/NOTIFICATIONS.md dòng 52 ghi "dài nhất 28 ký tự EN, 24 VI" cần cập nhật.
- Ghim: NotifL10nTest chỉ kiểm tiêu đề có đủ ở hai ngôn ngữ.

## F. Đọc lại docs/GUIDE.vi.md như người Việt

Chỉ thêm tài liệu, không sửa docs/GUIDE.vi.md hay chuỗi nào. Đọc toàn bộ 181 dòng của docs/GUIDE.vi.md trên nền chuỗi z20. Chưa có nhánh z21 hay bản ghép r48/r49 trên origin, nên số dòng có thể lệch sau premerge; mỗi mục ghi kèm đoạn chữ để tìm lại. Chưa chạy gradle.

Điều đã ổn: thuật ngữ khớp bảng đã chốt (bộ lọc, chứng chỉ, chủ đề, Chạm, ứng dụng, watchdog (bộ canh chừng) ở lần dùng đầu, Trình tiết kiệm dữ liệu, Chặn kết nối không dùng VPN, Sử dụng DNS bảo mật, Thông tin xác thực người dùng). Không còn "bấm" ngoài phím hệ thống, không còn "app". Mục A1 đến A4 ở trên vẫn chờ, không lặp lại ở đây.

Về việc sửa: DocParityTest so docs/GUIDE.vi.md với docs/GUIDE.md theo loại dòng, số và đoạn trong dấu backtick. Các đề xuất dưới đây chỉ đổi lời tiếng Việt, không đổi số, dấu backtick hay cụm trong dấu nháy kép, nên không cần đổi bản EN. Chưa chạy test.

### Nên sửa (người đọc dễ vấp)

| # | Dòng, đoạn | Hiện tại | Đề xuất | Lý do |
|---|---|---|---|---|
| E1 | 33, bước 5 | "đặt DNS riêng của hệ thống là Tắt hoặc Tự động" | "đặt DNS riêng tư của Android là Tắt hoặc Tự động" | Mọi chỗ khác (dòng 41, 75, 95, 139) dùng "DNS riêng tư"; "DNS riêng" dễ hiểu là DNS tự đặt. EN dùng "Private DNS". |
| E2 | 32, bước 4 "Pin" | Một câu gần 200 chữ, ba tầng ngoặc ("chậm nhất 5 phút sau (chậm nhất 1 phút khi bật ...; vài giây ở lần đầu ..., và khi ...)") | Tách thành các câu: "Nếu ứng dụng vẫn bị tắt, watchdog (bộ canh chừng) sẽ khởi động lại bộ lọc đang chạy ở lần kiểm tra kế tiếp, chậm nhất 5 phút sau. Khi bật "Chặn kết nối không dùng VPN", chậm nhất 1 phút. Nếu dịch vụ tự kết thúc lần đầu hoặc bạn vuốt ứng dụng khỏi màn hình đa nhiệm, bộ lọc chạy lại sau vài giây. Nếu việc khởi động lại cứ thất bại hoặc dịch vụ cứ tự kết thúc, khoảng cách tăng dần tới 10 phút (mỗi phút khi bật "Chặn kết nối không dùng VPN")." | Mệnh đề lồng nhau khiến người đọc mất chủ ngữ. Số liệu giữ nguyên (5 phút, 1 phút, vài giây, 10 phút). |
| E3 | 24, bước 2 | "Android bắt buộc bạn tự cài, một lần (Chứng chỉ > Cài chứng chỉ trong cài đặt mở trình cài):" | "Android bắt buộc bạn tự cài, một lần. Trong ứng dụng, chạm Chứng chỉ > Cài chứng chỉ trong cài đặt để mở trình cài:" | Dấu ngoặc làm câu cụt; "Chứng chỉ > ..." đang là đường dẫn trong YTFocus nhưng đọc như tên mục Android. EN có cùng cấu trúc; chỉ sửa VI. |
| E4 | 23 | "tắt Tự động chặn (Auto Blocker) (Cài đặt > Bảo mật và quyền riêng tư > Tự động chặn), rồi cài lại." | "tắt Tự động chặn (Auto Blocker) tại Cài đặt > Bảo mật và quyền riêng tư > Tự động chặn, rồi cài lại." | Hai ngoặc liền nhau. |
| E5 | 57 và 61 | "Ẩn thắng Chỉ hiện." (57), "Ẩn được kiểm trước Chỉ hiện." (61) | Cả hai: "Ẩn được ưu tiên hơn Chỉ hiện." | "thắng" là dịch sát "wins"; hai nơi dùng hai cách nói cho cùng một quy tắc. |
| E6 | 59 | "Điều này vẫn đúng khi bạn cuộn: tải thêm trang Thư viện hoặc Lịch sử, hay thêm trang kênh, theo đúng trang bạn đang cuộn." | "Khi bạn cuộn cũng vậy: phần tải thêm của Thư viện, Lịch sử hoặc trang kênh theo quy tắc của trang bạn đang cuộn." | Câu gốc thiếu chủ ngữ ở vế sau, khó hiểu "theo đúng trang". |
| E7 | 103 | "nên giới hạn được việc dùng khóa nếu bị lấy" và "output lệnh không được lưu" | "nên nếu khóa bị lấy thì chỉ dùng được cho youtube.com" và "kết quả lệnh không được lưu" | "giới hạn được việc dùng" gượng; "output" là tiếng Anh. |
| E8 | 135 | "Nó không giữ giá trị cũ (không ghi giá trị cũ)" | "Nó không lưu giá trị cũ" | Hai vế lặp cùng ý. |
| E9 | 147 | "nghỉ 250 ms rồi gấp đôi tới 30 giây" | "chờ 250 ms, rồi gấp đôi sau mỗi lần, tối đa 30 giây" | "nghỉ" lạ trong ngữ cảnh thử lại; "tới" mơ hồ (giá trị cuối hay thời gian). |

### Nhỏ, nên cân nhắc

| # | Dòng, đoạn | Hiện tại | Đề xuất | Lý do |
|---|---|---|---|---|
| E10 | 9 và 11 | Chú thích ảnh "Màn hình chính, tối", "Chủ đề, tối" (hai ảnh có tên tệp -en) | "Màn hình chính, tối (giao diện tiếng Anh)", "Chủ đề, tối (giao diện tiếng Anh)" | Người đọc tiếng Việt thấy chữ Anh trong ảnh mà chú thích không nói. Phụ thuộc vào ảnh thật; chưa mở ảnh kiểm. |
| E11 | 11 | "bảng màu tối giống Hex" | "bảng màu tối kiểu Hex" | "giống Hex" nghe như so với thứ khác; Hex là tên bộ giao diện. |
| E12 | 99 | "2000 dòng x 200 ký tự" | "2000 dòng × 200 ký tự" | Dấu nhân. Dòng này có thể có trong EN và trong test; đổi cả hai nếu có. |
| E13 | 101, 113 | "Relay", "câu trả lời chunked" | Lần đầu: "bộ chuyển tiếp (relay)", "câu trả lời chia khối (chunked)" | Từ kỹ thuật tiếng Anh chưa giải nghĩa; ở dòng 101 đã có "luồng", "đường hầm" tiếng Việt. |
| E14 | 97 | "máy bỏ qua nó" | "ứng dụng bỏ qua nó" | "máy" ở đây là ứng dụng; các chỗ khác nói "ứng dụng". |
| E15 | 29 | "Nếu không thấy "Chứng chỉ CA", chọn loại chứng chỉ CA." | "Nếu không thấy "Chứng chỉ CA" trong danh sách loại, hãy chọn loại chứng chỉ CA hoặc Cơ quan chứng nhận." | Câu hiện lặp lại chính nó. EN nói "CA / Certificate authority"; tên tiếng Việt của mục này trên máy thật chưa kiểm, nên cụm "Cơ quan chứng nhận" là đoán, KHÔNG dùng khi chưa xác nhận. |
| E16 | 22 và 24 đến 33 | Bốn bước trình hướng dẫn nhưng danh sách đánh số 1 đến 5 (bước 5 DNS không nằm trong trình hướng dẫn) | Giữ; chỉ ghi nhận | Người đọc có thể tưởng 5 bước là 5 màn hình. Có thể thêm "Hai việc cuối nằm ngoài trình hướng dẫn" nếu muốn; không bắt buộc. |
| E17 | Dấu nháy | Dòng 15 và 28 dùng “ ”, các dòng khác dùng " " | Giữ nguyên | DocViStringsTest đọc nháy kép thẳng; đổi dấu có thể làm test không còn quét cụm đó. Ghi nhận, không đề xuất. |

Không đổi: các đoạn chứa tên mục của Samsung và Pixel bằng tiếng Anh (dòng 111), vì đó là chữ trên máy.

## F. Quét thống nhất values-vi/strings.xml

Chỉ báo, không đổi chuỗi nào. Đọc cả 211 dòng values-vi/strings.xml, đối chiếu docs/GUIDE.vi.md và bản EN. Gradle chưa chạy. Mọi đề xuất chờ the owner (hoặc Main theo ủy quyền); "pin" là test hoặc tài liệu trích đúng chữ nên phải đổi cùng.

Ảnh README "-en": đã mở `docs/screenshots/dark-home-en.jpg` và `dark-topics-en.jpg`. Cả hai hiện chữ tiếng Anh ("Filter is off", "Turn filter on", "Hide page elements", "Block by keyword", "Topics", "Presets", "Programming", "Show only", "Add topic"). Chú thích "(giao diện tiếng Anh)" ở lượt trước đúng. Ảnh cũ: màn chính còn hàng "HTTPS certificate" và "Topics 0", khác bản hiện tại; README đã ghi ảnh chụp trước các thay đổi.

### F1. Cần quyết (hai nghĩa cho "bộ lọc")

| # | Chuỗi | Hiện tại | Đề xuất | Lý do và pin |
|---|---|---|---|---|
| F1a | reset_filters | Đặt lại bộ lọc | Đặt lại danh sách lọc | "bộ lọc" khắp app là cả dịch vụ lọc (Bật bộ lọc, Bộ lọc đang bật). Nút này xóa danh sách lọc đã tải (README dòng 50 nói vậy). EN cũng mơ hồ ("Reset filters"), nên đổi cả EN nếu muốn khớp. Pin: docs/GUIDE.vi.md dòng 50 (đầu đề đậm và đường dẫn), docs/RC_CHECKLIST.vi.md nếu có. |
| F1b | filters_reset_done | Đã đặt lại bộ lọc | Đã đặt lại danh sách lọc | Như trên. |
| F1c | filters_updated | Đã cập nhật bộ lọc | Đã cập nhật danh sách lọc | Như trên; màn có tiêu đề "Danh sách lọc" (filters_title). |
| F1d | status_json_skipped | Bỏ qua lọc: %1$d phản hồi | Phản hồi chưa được lọc: %1$d | "Bỏ qua lọc" nghe như hành động; cùng kiểu với status_page_skipped "Trang hiển thị chưa được lọc: %1$d". Pin: docs/GUIDE.vi.md dòng 105 trích nguyên, docs/RELEASE_NOTES_1.0.vi.md dòng 44 (nếu trích), StatusSkippedTest (chỉ chú thích). |

### F2. Nhỏ, nên cân nhắc

| # | Chuỗi | Hiện tại | Đề xuất | Lý do |
|---|---|---|---|---|
| F2a | t_ignored_reason | Bỏ qua vì Mở Kênh đăng ký làm Trang chủ đang bật | Bỏ qua vì “Mở Kênh đăng ký làm Trang chủ” đang bật | Tên công tắc nằm giữa câu, không dấu nháy, người đọc khó thấy đâu là tên. EN cũng không nháy; chỉ cần đổi VI. |
| F2b | topic_syntax_hint | "^ để khớp đầu tiêu đề" | "^ để khớp phần đầu tiêu đề hoặc tên kênh" | keywords_help và README nói "tiêu đề hoặc tên kênh bắt đầu bằng"; chuỗi này bỏ "tên kênh". Chưa đối chiếu EN. Chuỗi dài, sẽ thêm khoảng 1 dòng ở font 2.0. |
| F2c | home_private_dns_strict | "...Nếu trang không tải, đặt DNS riêng tư về Tự động." | "...hãy đặt DNS riêng tư về Tự động." | Các câu chỉ dẫn khác trong app có "hãy" (alert_noalarm_text, alert_ipv6_text, kw_warn_exclusion_only, setup_cert_steps). README dòng 95 và 75 có câu tương tự. Pin: ViWalkApplyTest dòng 15 đọc status_doh_hint (không phải chuỗi này). |
| F2d | stop_vpn | Dừng | Tắt | Nút "Tắt bộ lọc" (stop_filter) và nút trong thông báo làm cùng việc. Phân biệt "dừng" (tự dừng, cảnh báo) với "tắt" (người dùng bấm tắt) cũng hợp lý nên không bắt buộc. Nút thông báo vẫn một dòng ở 2.0. |

### F3. Đã kiểm, không đổi

- Xưng hô: mọi chỗ gọi người dùng là "bạn" ("Để bạn biết khi bộ lọc dừng", "Bạn sẽ không biết nếu bộ lọc dừng", "máy bạn"); không có "tôi", "mình", "quý khách". Chỉ dẫn dùng "Chạm" và "hãy"; không còn "bấm".
- Từ: chứng chỉ (không lẫn "giấy chứng nhận"), chủ đề, từ khóa, kênh, ứng dụng (không "app"), trình duyệt, cảnh báo/thông báo. Không có "nhật ký" trong chuỗi giao diện (chỉ README, mục Quyền riêng tư).
- status_doh_hint giữ “Automatic” bằng tiếng Anh có chủ ý (ViWalkApplyTest B1, theo trình đơn Chrome); không phải lỗi.
- Câu trần không dấu chấm cuối (vpn_denied, vpn_failed, attn_proxy, t_ignored_reason, a11y_*) trùng với EN, là nhãn ngắn. Giữ.
- Dấu nháy trong strings.xml đều là “ ” (không lẫn nháy thẳng). docs/GUIDE.vi.md lẫn hai kiểu (dòng 15, 28, 111 dùng “ ”, các dòng khác dùng " "); DocViStringsTest đọc nháy thẳng, nên không đề xuất đổi.
- "Ẩn chat trực tiếp" (t_hideChat) khác "trò chuyện" ở tên nhóm (blocks_group_comments): "Chat trực tiếp" là chữ YouTube tiếng Việt dùng, tên nhóm là chữ chung. Giữ.
- "máy" (strings, "trên máy này") và "điện thoại" (README dòng 3): cả hai đúng, không đổi.
- Chữ hoa đầu câu: mọi câu đủ ý đều viết hoa; chữ thường chỉ ở a11y_expanded/a11y_collapsed (đọc kèm tên) và sau dấu phẩy/hai chấm. Tên công tắc có chữ hoa giữa câu ("Trang chủ", "Kênh đăng ký") là tên riêng của mục, xem F2a.
- README so với strings: các tên màn hình và nút README trích (Chặn theo từ khóa, Ẩn thành phần trang, Cảnh báo YTFocus, Chặn kết nối không dùng VPN, Thông tin xác thực người dùng, Trình tiết kiệm dữ liệu, thêm N) khớp strings.xml.

## G. Đọc lại values-vi/strings.xml lần hai

Đọc lại cả 177 chuỗi (không tính plurals) cạnh bản EN như người dùng mới. Gradle chưa chạy; kiểm bằng đọc và script đếm ký tự. Chỉ G1 được áp (có test). G2 chờ the owner.

Đo: so độ dài VI với EN cùng khóa, cờ trên 130% với chuỗi EN từ 20 ký tự: chỉ setup_b3 (26 thành 45, đã chốt và có test, tối đa 50) và attn_data_saver (29 thành 44, tên cài đặt "Trình tiết kiệm dữ liệu" đã chốt). Dấu chấm cuối: không chuỗi nào có chấm cuối khác EN. Thiếu khóa VI: không.

### G1. Đã áp

| # | Chuỗi | Cũ | Mới | Lý do |
|---|---|---|---|---|
| G1a | attn_cert_expired | Chứng chỉ hết hạn. Chạm để sửa. | Chứng chỉ đã hết hạn. Chạm để sửa. | "Chứng chỉ hết hạn" đọc được cả là "sắp hết hạn"; home_cert_expiring dùng "hết hạn sau N ngày" cho chuyện sắp tới. Nay khớp home_cert_expired ("Chứng chỉ đã hết hạn."). 36 ký tự, dưới giới hạn 45. |

### G2. Chờ quyết

| # | Chuỗi | Hiện tại | Đề xuất | Lý do |
|---|---|---|---|---|
| G2a | alert_lockdown_text | ...Android chặn kết nối khi không có VPN... | ...Android chặn kết nối không dùng VPN... | Tên mục là "Chặn kết nối không dùng VPN" ở README và ghi chú phát hành; chuỗi dùng cách nói khác cho cùng ý. Cần sửa DocTermsTest và docs/NOTIFICATIONS.md dòng 23 cùng lúc. |
| G2b | setup_b4 | ...để Android không tắt. | ...để Android không tắt ứng dụng. | "tắt" thiếu tân ngữ. Dài thêm 10 ký tự, trên mức đã đo; chưa quyết cùng đề xuất rút gọn EN setup_b4. |
| G2c | topic_syntax_hint | ^ để khớp đầu tiêu đề | ^ để khớp phần đầu tiêu đề hoặc tên kênh | Là F2b, chưa áp. keywords_help có "tiêu đề hoặc tên kênh". |
| G2d | cert_install_failed, setup_cert_steps_14 | "Cài đặt chứng chỉ" | giữ | "Cài đặt" vừa là Settings vừa là Install. Đây là nhãn Android tiếng Việt thật nên giữ; chỉ ghi lại là chỗ dễ đọc nhầm. |
| G2e | t_hideChat, t_hideHome | giữ B8, B10 | giữ | Vẫn chờ the owner như ở vi-walk. |

### G3. Đã chọn (the owner giao chọn)

- G2a giữ nguyên ("khi không có VPN" trong alert_lockdown_text).
- G2b đã chọn và đã áp, bản 53 ký tự: setup_b4 VI "Đặt YTFocus là Không hạn chế để Android không tự tắt." (cũ "...không tắt."). Bản "để Android không tự tắt ứng dụng" (62 ký tự) ra 4 dòng ở cỡ chữ 2.0 trên màn 320 dp (mô hình Inter, 15 sp, cột 288 dp), quá mức 3 của LinesAtLargeFontTest, nên không dùng. Vẫn vừa 3 dòng ở 2.0 trên cả 320 và 360 dp. Pin đã sửa: ViPlainWordsTest, DocEnApplyTest.
- G2c đã chọn và đã áp: topic_syntax_hint VI nay là "^ để khớp đầu tiêu đề hoặc tên kênh". EN giữ nguyên.
- G2d, G2e giữ.

## H. Đọc docs/GUIDE.vi.md lần cuối (như học sinh 16 tuổi)

Chỉ thêm tài liệu, không sửa docs/GUIDE.vi.md. Lý do: chưa có bản README ghép (z21, r64) trên origin, nên dòng sẽ lệch sau khi ghép; mỗi mục ghi kèm đoạn chữ để tìm lại. Đọc bản trên nhánh hiện tại (182 dòng). Gradle chưa chạy. Đếm "câu" bằng script: cắt ở dấu chấm, hai chấm, chấm phẩy; bỏ đoạn trong backtick và bảng.

Đã ổn: các mục E1 đến E15 đã áp (bước 1 đến 6 ngắn, một việc mỗi bước, tên nút lấy đúng chữ trong ứng dụng). Không có từ chưa giải thích ở phần cài đặt: "watchdog (bộ canh chừng)", "relay" và "chunked" có giải nghĩa ở lần dùng đầu.

### Phần người dùng đọc để cài và dùng (nên sửa khi README đã ghép)

| # | Dòng, đoạn | Số chữ | Đề xuất | Lý do |
|---|---|---|---|---|
| H1 | 41, "Sau đó là điều có thể làm bộ lọc yếu đi, theo thứ tự: ..." | 61 | Tách thành danh sách gạch đầu dòng theo đúng thứ tự: chưa lọc trang YouTube nào; bố cục YouTube có thể đã đổi; chứng chỉ sắp hết hạn; giới hạn pin; Trình tiết kiệm dữ liệu; DNS riêng tư dùng tên máy chủ; thông báo đang tắt; phát hiện proxy Wi-Fi | Chuỗi tám mục trong một câu; học sinh khó biết mục nào đứng trước. Cần giữ đúng thứ tự (DocHomeOrderTest đọc câu "chứng chỉ sắp hết hạn, giới hạn pin, Trình tiết kiệm dữ liệu"), nên nếu tách phải sửa pin đó cùng lúc. |
| H2 | 41, "Trang này liệt kê tất cả, rồi đến thông tin thuần: ..." | 57 | Tách ở dấu hai chấm thành hai câu: "Trang này liệt kê tất cả các ghi chú. Sau đó là thông tin thuần: ..." | Câu dài nhất của phần Trạng thái; vế "(bị từ chối hoặc 14 ngày chưa làm mới; chạm để thử lại)" nằm trong ngoặc. |
| H3 | 79, mục 6 "Mất mạng khi bộ lọc tắt" | 45 | "Chạm dòng đó. Rồi tắt công tắc "Chặn kết nối không dùng VPN" trong cài đặt VPN của Android, hoặc chạm "Bật bộ lọc"." | Hai việc trong một câu; nên là hai bước. |
| H4 | 55 và 59 và 61 | 46, 44, 44 | 55: tách ở "cũng được gộp" thành câu mới "Các ký tự sau cũng được coi là một: đ là d, ß là ss, ς cuối từ là σ, và ký tự định dạng vô hình bị bỏ."; 59 và 61 giữ (liệt kê kỹ thuật, có ví dụ) | Chỉ dòng 55 làm người đọc ngợp: toàn từ lạ (chữ toàn chiều rộng, chữ ghép). |
| H5 | 25, đường dẫn Android 14 | 52 | Giữ | Là một đường dẫn menu liền mạch; tách sẽ khó theo dõi. |

### Phần tham khảo kỹ thuật (giữ nguyên)

Các câu trên 35 chữ ở dòng 95, 97, 99, 101, 103, 105, 113, 117, 139, 155, 160 là mô tả kỹ thuật (DNS, chữ ký, giới hạn kết nối, nhật ký). Không đề xuất sửa: người đọc phần này là người đọc mã; mỗi câu đã có số hoặc tên cụ thể, và tách ra không làm dễ hiểu hơn. Nếu the owner muốn bản gọn cho học sinh: dòng 105 (57 chữ) và 117 (40 chữ) là hai câu có thể tách ở dấu phẩy.

### H6. Đã áp trên README ghép r64 (bản Main gửi)

H1 đến H4 đã áp lên docs/GUIDE.vi.md ghép, chỉ tách câu trong cùng một dòng, nên số dòng, số và đoạn backtick giữ nguyên so với docs/GUIDE.md (EN không đổi). Khác với H1 ở trên: không tách thành gạch đầu dòng (đổi số dòng, phải sửa cả EN); tách bằng "Tiếp đến là" và pin DocHomeOrderTest nay kiểm thứ tự sáu ghi chú bằng vị trí trong câu. Thêm hai chỗ mới của bản ghép: bước 4 Pin (câu 54 chữ về lần khởi động lại, tách thành ba câu: 5 phút, 1 phút khi bật "Chặn kết nối không dùng VPN", vài giây) và dòng Trạng thái ("nó được đẩy lên nhóm này..." thành câu riêng "Mục cuối được đẩy lên nhóm này từ nhóm bên dưới."). Cũng áp sửa "filters.json version 13" thành "phiên bản 13" của đợt quét từ ngữ. Còn giữ: dòng 25 (đường dẫn menu), 59, 61, và các đoạn tham khảo kỹ thuật.

## I. Đọc chuỗi lỗi, cảnh báo, ghi chú trạng thái (như học sinh lớp 11)

Đã đọc 50 chuỗi VI có tên alert_*, attn_*, status_*, setup_* (kể cả các dạng số nhiều). Hỏi từng chuỗi: chuyện gì xảy ra, bước tiếp theo là gì, có từ kỹ thuật nào chưa giải thích (đối chiếu docs/GLOSSARY.vi.md).

Kết quả: không có chuỗi nào sai rõ ràng hoặc khó hiểu, nên không sửa chuỗi nào. Mọi thông báo alert_*_text đều có việc cần làm ("Chạm để..." hoặc "Hãy..."). Các ghi chú attn_* và status_* là dòng trạng thái ngắn, người dùng đọc cạnh nhãn của hàng đó nên không cần câu hướng dẫn riêng.

### Ý kiến, không áp (the owner quyết)

| # | Chuỗi | Hiện tại | Đề xuất có thể | Vì sao không áp |
|---|---|---|---|---|
| I1 | attn_proxy | Phát hiện proxy Wi-Fi: YouTube không được lọc | Wi-Fi này dùng proxy nên YouTube không được lọc. Hãy đổi mạng. | "proxy" chưa giải thích và không có bước tiếp theo, nhưng câu này được trích nguyên văn trong docs/GUIDE.vi.md và docs; đổi phải sửa cả EN, README và các test ghim. Giữ, vì đã có đoạn "Proxy Wi-Fi" trong README giải thích. |
| I2 | status_ech | %d kết nối dùng ECH nên không được lọc. | thêm một câu giải thích ECH | Dòng trạng thái kỹ thuật cho người muốn biết chi tiết; ECH đã có trong GLOSSARY. Giữ. |
| I3 | attn_lockdown, attn_battery | không có bước tiếp theo | Giữ | Chạm dòng đó mở đúng cài đặt; README mục 6 và RC_CHECKLIST mô tả. |

Không có lựa chọn từ nào mới ngoài các mục trên; các từ dùng trong nhóm chuỗi này đều đã có trong GLOSSARY.
Test: ViErrorMessagesTest ghim cho cả 50 chuỗi: tiêu đề alert <= 5 chữ, alert_*_text <= 32 chữ và có "Chạm" hoặc "Hãy", attn_* và status_* <= 22 chữ, không có "bấm" hay "app", và mọi từ viết tắt tiếng Anh nằm trong danh sách đã duyệt (VPN, IPv4, IPv6, DNS, ECH, OK, CA, Wi-Fi, tên ứng dụng và trình duyệt).

## J. Trình hướng dẫn cài đặt: so chuỗi giao diện với tài liệu

Đi theo thứ tự người dùng gặp: màn 1 Cho phép thông báo (nút "Cho phép", "Để sau"), màn 2 Cài chứng chỉ (nút "Mở cài đặt", "Để sau"), màn 3 Bật bộ lọc (nút "Bật", khi bị từ chối có "Thử lại" và "Mở cài đặt VPN"), màn 4 Giữ ứng dụng chạy nền (nút "Mở cài đặt pin", "Để sau"), màn 5 Xong rồi (nút "Xong"). Thanh tiến độ có 4 vạch (màn 5 không tính).

So với docs/GUIDE.vi.md (mục Cài đặt), RC_CHECKLIST.vi.md và device-checks.vi.md:
- Số bước: README nói "bốn bước", RC_CHECKLIST nói thanh tiến độ 4 bước. Khớp. Giao diện không có chữ "Bước N / M" (không có chuỗi nào như vậy), và RC_CHECKLIST đã ghi rõ điều đó. Không có tài liệu nào hứa một dòng như thế.
- Thứ tự: README liệt kê "cho phép thông báo, cài chứng chỉ, bật bộ lọc, giữ ứng dụng chạy"; khớp tiêu đề màn 1 đến 4 (màn 4 tiêu đề đầy đủ là "Giữ ứng dụng chạy nền", README rút gọn). Các mục đánh số 2 Chứng chỉ, 3 VPN, 4 Pin cũng đúng thứ tự màn 2, 3, 4. Mục 5 DNS bảo mật không có màn trong trình hướng dẫn, đúng.
- Tên nút: README ghi đường dẫn "Chứng chỉ > Cài chứng chỉ trong cài đặt" (hàng ở Màn hình chính), khớp setup_cert và cert_install_settings. "Không hạn chế" khớp setup_b4.

Không có chỗ nào sai, nên không sửa tài liệu hay chuỗi.

### Chỉ ghi nhận, không áp

| # | Chỗ | Ghi nhận | Vì sao không áp |
|---|---|---|---|
| J1 | README mục 3 và 4 | Không nêu tên nút trong trình hướng dẫn ("Bật", "Mở cài đặt pin"); README mô tả bằng việc ("Bật bộ lọc", "Nút mở trang thông tin ứng dụng"). | Thiếu chứ không sai. Thêm tên nút phải sửa README EN cùng dòng để giữ parity. the owner quyết. |
| J2 | docs/GUIDE.vi.md dòng 45, docs/device-checks.vi.md (các dòng 18 đến 101) | Vẫn dùng "bấm" ("bấm Dừng", "bấm Bật bộ lọc"), trong khi GLOSSARY chọn "Chạm". | Ngoài phạm vi màn Setup, và nhiều test ghim chữ trong các dòng đó. the owner quyết có đổi hàng loạt không. |

Test: ViSetupFlowDocTest ghim thứ tự 4 bước README với setup_t1 đến t4, thứ tự các mục 2, 3, 4, đường dẫn "Chứng chỉ > Cài chứng chỉ trong cài đặt", số bước (4, không có "Bước N"), và tên 6 nút.

## K. Chuỗi TalkBack đọc ra (bản VI)

Đã đọc to từng chuỗi được đọc qua stateDescription, contentDescription, tên hàng và lý do bị tắt: setup_step_of ("Bước %1$d trên %2$d", từ d66d9f25), a11y_expanded và a11y_collapsed, topic_on_named, topic_on_disabled, t_ignored_reason, preset_state_added và preset_state_add, cert_state_ok, cert_state_attention và cert_state_checking, always_on_on và always_on_off, topic_counts, topic_n_keywords, topic_n_channels, minutes_ago. Tất cả ngắn, không có dấu "/" hay chữ viết tắt, số nhiều không đổi dạng (tiếng Việt không chia số ít, nhiều) và dùng đúng từ trong GLOSSARY. Không có chuỗi nào đọc sai hay khó nghe, nên không sửa chuỗi.

Tài liệu phải sửa theo vì d66d9f25 thêm chuỗi "Bước N trên 4" thật: RC_CHECKLIST.md dòng 73, device-checks.md dòng 273 và RC_CHECKLIST.vi.md dòng 73 trước đó nói "không có câu nào dạng Step N of 4". Đã đổi thành "đọc Bước N trên 4 (ví dụ Bước 2 trên 4)", EN và VI cùng số (parity), và ViSetupFlowDocTest đổi theo (trước đó ghim "không có Bước").

### Chỉ ghi nhận, không áp

| # | Chuỗi | Hiện tại | Có thể | Vì sao không áp |
|---|---|---|---|---|
| K1 | setup_step_of | Bước %1$d trên %2$d | Bước %1$d trong %2$d | "trên" đọc như phân số ("một trên bốn"), hiểu được; "trong" tự nhiên hơn một chút. Không sai, giữ. the owner quyết. |
| K2 | keywords_hint | skibidi, =game, ^đánh giá (gợi ý ô nhập) | không đổi | TalkBack đọc "=" và "^" thành tên ký tự; đây là ví dụ cú pháp, đúng ý. Giữ. |

Test: ViA11ySpokenTest ghim 17 chuỗi: setup_step_of đúng dạng và đúng thứ tự tham số trong SetupScreen, mỗi chuỗi <= 12 chữ, không có ký tự đọc dở (/ & ~ ≈ → > < | * _ ^ …), không có "bấm", "app", viết tắt, không dùng các từ GLOSSARY đã thay (khoá, chứng nhận, chủ điểm).

## L. docs/GUIDE.vi.md cho người mới (học sinh lớp 11, chưa biết VPN hay chứng chỉ)

Chỉ báo thiếu và đề xuất đoạn văn, không sửa README (mỗi đoạn mới cần bản EN cùng dòng để giữ parity). Mọi khẳng định bên dưới có nguồn: dòng docs/GUIDE.vi.md (bản có H1 đến H4) hoặc mã nguồn, ghi rõ trong cột cuối. Chỗ không có nguồn thì ghi "chưa có nguồn" và không đề xuất câu khẳng định.

### 20 câu hỏi và README.vi trả lời được câu nào

Số dòng trong bảng này là của docs/GUIDE.vi.md trước khi thêm mục "Hỏi nhanh" (mục đó thêm 7 dòng từ dòng 20, nên các dòng từ 20 trở đi nay lớn hơn 7). Các đề xuất L-P1 đến L-P4 đã được viết thành mục "Hỏi nhanh" (bốn câu: mật khẩu, tắt, biết đang chạy, chứng chỉ).

| # | Câu hỏi của người mới | README.vi trả lời? | Dòng và trích | Nguồn / ghi chú |
|---|---|---|---|---|
| 1 | Cái này là gì, có mất tiền không? | Có | 3: "Ứng dụng Android miễn phí (MIT) lọc youtube.com trong trình duyệt" | MIT: LICENSE, README 177. |
| 2 | Có dùng được cho ứng dụng YouTube không? | Một phần (nằm sâu) | 87: "Ứng dụng YouTube không bị lọc." | Dòng 3 chỉ nói "trong trình duyệt"; người mới đọc dòng 3 chưa chắc hiểu. Thiếu ở đầu trang. |
| 3 | Có an toàn không? | Một phần | 153 đến 163 mục Quyền riêng tư; 167 | Có đủ dữ kiện nhưng nằm cuối, dùng chữ kỹ thuật. Thiếu một đoạn tóm tắt bằng lời thường ở gần đầu. |
| 4 | Có đọc mật khẩu của tôi không? | THIẾU (không có chữ "mật khẩu" nào) | 167: "nếu bạn đăng nhập, cookie và yêu cầu của tài khoản" | Chỉ nói cookie của youtube.com, không trả lời thẳng. Mã: chỉ máy chủ youtube.com và *.youtube.com bị giải mã (FilterConfig.kt:152 đến 157, ProxyServer.kt:200); không có đoạn mã nào lưu hay ghi cookie (tìm "Cookie" trong app/src/main: chỉ có chú thích). Chưa có nguồn cho việc trang đăng nhập Google nằm ở miền nào: không đề xuất câu về điều đó. |
| 5 | Có thấy trang ngân hàng, tin nhắn của tôi không? | Có | 167: "Các trang khác trong Chrome hoặc Cromite, kể cả ngân hàng, đi qua dưới dạng đường hầm đã mã hóa: ứng dụng chỉ thấy tên trang và lượng dữ liệu, không thấy nội dung." | Nằm giữa đoạn dài, ở mục "Cách hoạt động" gần cuối. |
| 6 | Dữ liệu của tôi có gửi cho ai không? | Có | 153: "Không có tài khoản, không phân tích sử dụng, không quảng cáo và không báo cáo lỗi."; 155; 157: "Ứng dụng không lưu và không gửi đi nơi khác" | Đầy đủ nhưng cuối trang. |
| 7 | Tại sao cần chứng chỉ? | Có | 24: "Chứng chỉ là một tệp nhỏ báo cho trình duyệt tin YTFocus khi mở youtube.com; thiếu nó, trình duyệt từ chối các trang YTFocus lọc." | Rõ. |
| 8 | Chứng chỉ có nguy hiểm không, dùng cho trang khác được không? | Một phần | 30: "Chứng chỉ chỉ có hiệu lực cho youtube.com và các tên miền con"; 103 | Mã: CA_PERMITTED_DNS = "youtube.com" (Certs.kt:46). Dòng 30 dùng "Name Constraints" và "OpenSSL" chưa giải thích; dòng 103 nói rủi ro đã biết nhưng bằng chữ kỹ thuật. |
| 9 | Làm sao tắt tạm? | THIẾU | 35 chỉ có "Tắt bộ lọc thì VPN dừng" trong mục gỡ | Mã: nút "Tắt bộ lọc" trên Màn hình chính (HomeScreen.kt:249, stop_filter) và nút "Dừng" trong thông báo "YTFocus đang lọc YouTube" (YtVpnService.kt:477, 478). README không nói ở đâu và không có chữ "Dừng". |
| 10 | Gỡ hẳn thế nào? | Có | 35: "tắt bộ lọc, xóa "YTFocus CA" ... rồi gỡ ứng dụng." | Rõ. |
| 11 | Sao biết nó đang chạy? | THIẾU | 74 chỉ nhắc "Đang bật, chưa lọc gì" khi có sự cố | Mã: Màn hình chính ghi "Bộ lọc đang bật" (vpn_running, HomeScreen.kt:202) và "Đã lọc N trang từ lúc bật. Trang gần nhất: ..." (home_pages_filtered). Hai câu đó không có trong README. |
| 12 | Có làm máy chậm hay hao pin không? | THIẾU | 123 chỉ nói chưa kiểm "mức dùng pin, Doze" | Chưa có số đo trong repo để trích: không đề xuất con số. Chỉ có thể nói "chưa đo". |
| 13 | Tắt rồi mà mất mạng thì sao? | Có | 79: "Mất mạng khi bộ lọc tắt." | Chỉ xảy ra khi bật "Chặn kết nối không dùng VPN" của Android; dòng 79 ghi rõ. |
| 14 | Dùng với Firefox, Samsung Internet, Brave được không? | Có | 87: "Chỉ lọc Chrome và Cromite: Samsung Internet, Brave, Edge, Firefox, Opera, Vivaldi và mọi trình duyệt khác kết nối thẳng, không qua VPN." | Rõ nhưng ở mục Giới hạn. |
| 15 | Dùng trên máy trường hoặc cơ quan được không? | Một phần | 27: "quản trị viên của thiết bị (cơ quan hoặc trường học) có thể đã chặn. Hãy hỏi họ." | Chỉ nói về bước cài chứng chỉ. |
| 16 | Có cần root không? | THIẾU (không có câu nói thẳng) | 103 chỉ nhắc "máy đã root" như cách tấn công | Suy ra từ các bước cài (dòng 22 đến 33, chỉ dùng Cài đặt thường), không có dòng nào khẳng định. the owner quyết có thêm không. |
| 17 | Có chặn quảng cáo không? | THIẾU | 3 liệt kê cái được ẩn, không nói "không phải chặn quảng cáo" | Chưa có nguồn: không đề xuất câu. |
| 18 | YouTube đổi giao diện thì sao? | Có | 134: "Khi YouTube đổi giao diện, một số video có thể còn hiện cho tới khi cập nhật ứng dụng. Màn hình chính báo khi nhiều trang không thấy thẻ video." | Rõ. |
| 19 | Phải tạo tài khoản không? | Có | 153: "Không có tài khoản" | Rõ. |
| 20 | Dùng cái này có bị YouTube khóa tài khoản hoặc vi phạm điều khoản không? | THIẾU | không có | Không có nguồn trong mã hay tài liệu; không đề xuất câu khẳng định. the owner quyết có ghi "chưa kiểm" hay không. |


Tổng (đếm chặt): Có 9 (câu 1, 5, 6, 7, 10, 13, 14, 18, 19), Một phần 4 (câu 2, 3, 8, 15), THIẾU 7 (câu 4, 9, 11, 12, 16, 17, 20).

### Đề xuất đoạn văn (chưa áp, cần bản EN cùng lúc)

Chỉ những câu có nguồn. Vị trí gợi ý: một mục ngắn "Hỏi nhanh" ngay sau mục "Ứng dụng làm gì", để người mới thấy trước khi cài.

**L-P1 (câu 4, 5, 2).** "Ứng dụng này có đọc mật khẩu của tôi không? Ứng dụng chỉ giải mã các trang youtube.com. Mọi trang khác trong Chrome hoặc Cromite, kể cả ngân hàng, đi qua dưới dạng đã mã hóa và ứng dụng không đọc được nội dung. Với youtube.com, nếu bạn đăng nhập thì cookie của YouTube đi qua ứng dụng trên máy bạn, và ứng dụng không lưu hay gửi chúng đi đâu. Ứng dụng YouTube trên điện thoại không bị lọc, chỉ YouTube mở trong Chrome hoặc Cromite." (Nguồn: dòng 167, 157, 87; mã FilterConfig.kt:152.)

**L-P2 (câu 9).** "Tắt thế nào? Mở YTFocus rồi chạm "Tắt bộ lọc" ở Màn hình chính, hoặc chạm "Dừng" trong thông báo "YTFocus đang lọc YouTube". VPN dừng ngay. Nếu bạn đã bật "Chặn kết nối không dùng VPN" của Android, điện thoại sẽ mất mạng cho tới khi bạn bật lại bộ lọc hoặc tắt mục chặn đó." (Nguồn: dòng 35, 79; HomeScreen.kt:249; YtVpnService.kt:477, 478.)

**L-P3 (câu 11).** "Sao biết đang chạy? Màn hình chính ghi "Bộ lọc đang bật". Sau khi bạn mở YouTube trong Chrome hoặc Cromite, nó ghi "Đã lọc N trang từ lúc bật" và trang gần nhất." (Nguồn: vpn_running, home_pages_filtered trong strings.xml.)

**L-P4 (câu 3, 8).** "Chứng chỉ chỉ dùng được cho youtube.com và các tên miền con của nó, không dùng được cho ngân hàng hay trang khác. Khóa của chứng chỉ nằm trong bộ nhớ riêng của ứng dụng và không được sao lưu." (Nguồn: dòng 30, 103; Certs.kt:46.) Không dùng chữ "Name Constraints" ở đoạn này.

Không đề xuất đoạn cho câu 12, 16, 17, 20 vì chưa có nguồn. Cần the owner quyết: có thêm "chưa đo mức hao pin và độ chậm" (câu 12), "không cần root" (câu 16, suy ra từ các bước cài), và có nói gì về điều khoản YouTube (câu 20) hay không.

Test: ViNewcomerReadmeTest ghim bảng đủ 20 dòng, các trích dẫn (docs/GUIDE.vi.md còn đúng các câu ở dòng 3, 24, 30, 35, 79, 87, 134, 153, 157, 167 và bảng còn trích chúng), và các dữ kiện mã dùng làm nguồn (isTarget chỉ youtube.com, nút Tắt bộ lọc và Dừng, chuỗi vpn_running, home_pages_filtered).


## T. Bốn chuỗi VI vượt trần ở cỡ chữ 2.0: đề xuất chữ ngắn hơn và dòng knownOver (chưa áp)

Chỉ đề xuất, không đổi strings.xml (chữ là quyết định của the owner). Nền z21 (37992e25). Chưa chạy gradle: số dòng là mô hình của tools/vi-largefont-measure.py (Pillow, phông Inter, ngắt tham lam), do tools/vi-over-ceiling.py in ra; tools/vi-over-ceiling-test.js kiểm bảng dưới khớp output của tool, cột "hiện tại" khớp values-vi, và các từ glossary còn nguyên. Cỡ chữ 2.0; trần là trần chính sách của LinesAtLargeFontTest (3 dòng thân cài đặt, 5 dòng ghi chú Home); vượt trần chỉ làm trang cao hơn, không cắt chữ.

### T1. Bảng (đo trước và sau)

| # | key | hiện tại | đề xuất | ký tự (nay/đề xuất) | 360dp: dòng nay → đề xuất / trần | 320dp: dòng nay → đề xuất / trần | dư 320dp (% chữ rộng thêm) |
|---|---|---|---|---|---|---|---|
| T1 | setup_b4 | `Đặt YTFocus là Không hạn chế để Android không tự tắt.` | `Đặt YTFocus là Không hạn chế để Android không tắt.` | 53/50 | 3 → 3 / 3 | 4 → 3 / 3 | 11 |
| T2 | home_private_dns_strict | `DNS riêng tư đang dùng tên máy chủ. YTFocus cho nó đi qua. Nếu trang không tải, hãy đặt DNS riêng tư về Tự động.` | `DNS riêng tư đang dùng tên máy chủ. Nếu trang không tải, hãy đặt DNS riêng tư về Tự động.` | 112/89 | 6 → 5 / 5 | 7 → 5 / 5 | 4 |
| T3 | home_no_pages_warn | `Chưa lọc trang YouTube nào. Nếu trang chưa được lọc, hãy kiểm tra xem chứng chỉ đã cài chưa (trang Chứng chỉ).` | `Chưa lọc trang YouTube nào. Nếu trang chưa lọc, hãy kiểm tra chứng chỉ ở trang Chứng chỉ.` | 110/89 | 5 → 4 / 5 | 7 → 5 / 5 | 9 |
| T4 | home_canary | `YouTube có thể đã đổi giao diện: không thấy thẻ video trên nhiều trang. Một số video có thể chưa được lọc.` | `YouTube có thể đã đổi giao diện: không thấy thẻ video ở nhiều trang. Một số có thể chưa lọc.` | 106/92 | 5 → 4 / 5 | 6 → 5 / 5 | 3 |

Cả bốn đề xuất xuống bằng hoặc dưới trần ở 360dp và 320dp. "Dư" là chữ phải rộng thêm bao nhiêu phần trăm (quét tới 40) thì cần thêm một dòng: T4 chỉ dư 3% và T2 dư 4%, nên nằm trong sai số một dòng của mô hình; T1 (11%) và T3 (9%) chắc hơn.

### T2. Những gì mỗi đề xuất đổi (so nghĩa, thuật ngữ)

- T1 setup_b4: bỏ "tự" ("không tự tắt" thành "không tắt"). Nghĩa gần như giữ nguyên; thuật ngữ giữ ("Không hạn chế", "YTFocus"). Đây là chữ cũ trước G2b: docs/vi-proposals.md mục G (G2b) ghi the owner đã chọn thêm "tự" (53 ký tự), nên T1 là quay lại bản cũ, the owner quyết. Nếu giữ "tự" thì dùng dòng knownOver ở T4.
- T2 home_private_dns_strict: bỏ câu "YTFocus cho nó đi qua." Mất thông tin "ứng dụng đã cho DNS riêng tư đi qua" (người dùng không còn thấy lời trấn an đó); các chữ docs/GUIDE.vi.md:82 trích ("DNS riêng tư đang dùng tên máy chủ.") và đoạn cuối mà ViApplyFStringsTest.kt:25 đòi ("Nếu trang không tải, hãy đặt DNS riêng tư về Tự động.") vẫn đúng. Chưa tìm được cách ngắn hơn mà giữ cả câu bỏ đó và xuống 5 dòng ở 320dp: các bản thử giữ "YTFocus cho qua" vẫn ra 6 dòng ở 320dp.
- T3 home_no_pages_warn: "Nếu trang chưa được lọc" thành "Nếu trang chưa lọc"; "kiểm tra xem chứng chỉ đã cài chưa (trang Chứng chỉ)" thành "kiểm tra chứng chỉ ở trang Chứng chỉ". Mất ý "đã cài hay chưa" (người đọc vẫn mở trang Chứng chỉ sẽ thấy trạng thái). Thuật ngữ "chứng chỉ", "Chứng chỉ", "trang" giữ nguyên. Không thấy test nào pin nguyên văn chuỗi này.
- T4 home_canary: "trên nhiều trang" thành "ở nhiều trang"; "Một số video có thể chưa được lọc" thành "Một số có thể chưa lọc". Nghĩa giữ. Chuỗi này được trích nguyên văn ở docs/RELEASE_NOTES_1.0.vi.md dòng 13, nên phải đổi cả dòng đó (docs/GUIDE.vi.md:141 chỉ nói chung, không trích). EN không đổi.
- Các bản thử khác đã loại vì vẫn vượt trần ở 320dp: bỏ "xem" mà giữ "đã cài chưa" (T3), bỏ "video" mà giữ "được lọc" (T4), giữ "YTFocus cho qua" (T2).

### T3. setup_b4@vi: kết luận từ đo chữ

- Chuỗi hiện tại dài 1577 px ở cỡ chữ 2.0 (Inter 15 sp, hệ số 2 px/dp). Cột thân cài đặt rộng 656 px ở 360dp và 576 px ở 320dp. Ba dòng ở 320dp là 1728 px chỗ, tức dùng 91%, nhưng ngắt tham lam theo từ ra 4 dòng. Ở 360dp ra 3 dòng.
- Phông thật của ứng dụng và của LinesAtLargeFontTest đều là Inter (Theme.kt: val inter, test dùng fontFamily = inter), không phải Roboto. Roboto không có trong máy đo; Noto Sans (có trong máy đo) là phông thay thế gần nhất: 4 dòng ở 320dp và 3 dòng ở 360dp, trùng với kết quả Inter. EN "Set YTFocus to Unrestricted so Android does not stop it." (56 ký tự, 1597 px) cũng 4 dòng ở cả hai màn trong mô hình, và đã nằm trong knownOver.
- Kết luận: theo mô hình, setup_b4@vi vượt trần (4/3) ở 320dp và vừa (3/3) ở 360dp. Mục G2b của docs/vi-proposals.md ghi chính chuỗi này "vẫn vừa 3 dòng ở 2.0 trên cả 320 và 360 dp" (cùng cột 288dp, Inter, 15 sp); tool hiện tại cho 4 dòng ở 320dp với cùng các thông số. Tôi không tái hiện được con số cũ (có thể khác phiên bản tool hoặc khác chữ lúc đo). Compose thật chưa chạy nên chưa biết chắc: mô hình sai khoảng một dòng.
- Nghĩa là test thật (LinesAtLargeFontTest.homeNotesAndSetupBodyFitTheirLines) nhiều khả năng đỏ ở setup_b4 (vi) khi gradle mở, vì knownOver chỉ có "setup_b4@en".

### T4. Dòng knownOver đề xuất (LinesAtLargeFontTest.kt:133-134; the owner quyết, tôi không sửa test)

Trạng thái hiện tại trong test:
`"setup_b4@en", "home_canary@en", "home_canary@vi", "home_no_pages_warn@en", "home_no_pages_warn@vi", "home_private_dns_strict@en", "home_private_dns_strict@vi"`

- Phương án A, không đổi chữ VI nào: thêm `"setup_b4@vi"`: `"setup_b4@en", "setup_b4@vi", "home_canary@en", "home_canary@vi", "home_no_pages_warn@en", "home_no_pages_warn@vi", "home_private_dns_strict@en", "home_private_dns_strict@vi"`. Nếu gradle đo setup_b4 VI vừa 3 dòng thì test sẽ báo "knownOver entries that now fit" và dòng đó phải gỡ lại (test tự bắt, không lặng lẽ sai).
- Phương án B, áp cả T1 đến T4: `"setup_b4@en", "home_canary@en", "home_no_pages_warn@en", "home_private_dns_strict@en"` (bốn bản EN không đổi nên vẫn vượt; tất cả mục @vi được gỡ vì chữ mới vừa trần). Phải đổi pin: DocEnApplyTest.kt:25, ViGApplyTest.kt:20, ViPlainWordsTest.kt:23 (setup_b4); docs/RELEASE_NOTES_1.0.vi.md:13 (home_canary); và dòng 190 của docs/vi-proposals.md (G2b) đã ghi chữ cũ.
- Phương án C, áp một phần: quy tắc chung là mục "@vi" ở lại trong knownOver khi và chỉ khi chuỗi VI đó không đổi.
- Lưu ý: dư của T2 (4%) và T4 (3%) nhỏ; nếu Compose thật ra 6 dòng ở một trong hai thì mục đó phải ở lại trong knownOver dù đã áp.


## U. Kiểm dấu, chuẩn Unicode và giọng văn của values-vi

Đo bằng `python3 tools/vi-diacritics-audit.py` trên 192 mục (chuỗi và các dạng số nhiều). Không đổi strings.xml. `node tools/vi-diacritics-test.js` ghim kết quả và so bảng này với đầu ra của script.

| # | Kiểm | Kết quả | Ghi chú |
|---|---|---|---|
| U1 | NFC (cả tệp và từng chuỗi) | 0 chuỗi không NFC trên 199; tệp NFC: True |  |
| U2 | Ký tự tổ hợp rời | 0 chuỗi |  |
| U3 | Khoảng trắng đôi, đầu và cuối chuỗi, NBSP, ký tự rộng bằng 0, tab | 0 chuỗi |  |
| U4 | Ba chấm thay …, dấu gạch dài | 0 chuỗi |  |
| U5 | Nháy thẳng lẫn nháy cong | nháy thẳng 0 chuỗi; nháy cong “ ” 11 chuỗi, lệch cặp 0; nháy đơn cong 0 | Tất cả dùng “ ”. |
| U6 | Dấu thanh ở âm tiết mở (hòa/hoà, thủy/thuỷ) | kiểu mới (dấu trên nguyên âm đầu): hóa 5, khóa 13, tùy 1, xóa 3; kiểu cũ: 0 | Quỹ và quý không tính: qu là phụ âm. |
| U7 | Chuỗi bắt đầu bằng chữ thường | 4: keywords_hint, a11y_expanded, a11y_collapsed, status_n_more#other | Không phải câu: ví dụ gõ (keywords_hint), mô tả trạng thái đọc sau nhãn (a11y_expanded, a11y_collapsed), cụm đi sau số (thêm %d). |
| U8 | Chữ thường sau dấu kết câu | 0 chuỗi |  |
| U9 | Xưng hô và từ cuối câu (tao/mày, anh/chị/em, mình, tôi, nhé, ạ) | chỉ có: bạn 4 | bạn ở 4 chuỗi: cert_body, setup_b1, home_notifications_off, home_cert_expiring#other. |
| U10 | Viết hoa tên riêng và viết tắt | YTFocus: YTFocus 17; Wi-Fi: Wi-Fi 1; Android: Android 5; VPN: VPN 9; DNS: DNS 5 | youtube và chrome viết thường chỉ ở tên miền (youtube.com) và chrome://flags. |
| U11 | Chỗ giữ chỗ (%1$d, %2$s) giống bản EN | 0 chuỗi lệch |  |

Kết luận: không có lỗi chắc chắn nào, nên không có bước đỏ trước. Kiểu dấu thanh đang dùng là kiểu mới (hóa, khóa, xóa, tùy) và không có ngoại lệ kiểu cũ. Chữ “bạn” là cách xưng hô duy nhất.

Đề xuất (đều là quy ước, không sửa chữ):

| # | Đề xuất | Lý do |
|---|---|---|
| U-a | Giữ kiểu dấu mới (hóa, khóa, xóa, thủy nếu có) cho mọi chuỗi mới. | Toàn bộ 192 mục đang theo kiểu này. Chuỗi mới theo cùng kiểu thì test pin vẫn xanh. |
| U-b | Chuỗi mới dùng nháy cong “ ” và ký tự …, không dùng nháy thẳng hay ba chấm. | Hiện không có ngoại lệ. Test pin sẽ đỏ nếu có. |
| U-c | Chỉ xưng “bạn”, không dùng tôi, mình, anh, chị, nhé, ạ. | Hiện chỉ có “bạn”. |

## V. Rà thuật ngữ và trích dẫn trong tài liệu VI

Đo bằng `python3 tools/vi-doc-quotes.py` trên docs/GUIDE.vi.md, RELEASE_NOTES_1.0.vi.md, RELEASE_NOTES_1.39.vi.md, KNOWN_LIMITS.vi.md và RC_CHECKLIST.vi.md. `node tools/vi-doc-quotes-test.js` ghim kết quả và so bảng này với đầu ra của script.

Đã sửa (lỗi chắc chắn, bước đỏ trước d6521b48): RELEASE_NOTES_1.39.vi.md dòng 26 và 27 trích ba tên cảnh báo sai chuỗi trong values-vi: "Thiếu trình duyệt hỗ trợ" thành "Thiếu trình duyệt", "Mạng này không có IPv4" thành "Không có IPv4", "Mạng đang bị chặn" thành "Mạng bị chặn". Sửa cả tools/release-notes-gen.py (nguồn sinh tài liệu), bản EN không đổi, số dòng không đổi (56).

| # | Kiểm | Kết quả |
|---|---|---|
| V1 | Trích dẫn tên giao diện lệch chuỗi values-vi (so từng cặp EN-VI cùng dòng) | 0:  |
| V2 | Trích dẫn gần giống nhưng không đúng chuỗi nào (độ giống từ 0,85, bỏ ngoại lệ) | 0:  |
| V3 | Câu dài hơn 40 từ (không tính bảng, mã và phần trích) | 53: docs/GUIDE.vi.md 16, RELEASE_NOTES_1.0.vi.md 15, RELEASE_NOTES_1.39.vi.md 1, KNOWN_LIMITS.vi.md 15, RC_CHECKLIST.vi.md 6 |
| V4 | “bấm” ngoài mã và phần trích (bảng thuật ngữ: Chạm) | docs/GUIDE.vi.md 1, KNOWN_LIMITS.vi.md 1, RC_CHECKLIST.vi.md 2 |
| V5 | “app” viết nguyên trong văn VI (bảng thuật ngữ: ứng dụng) | RELEASE_NOTES_1.39.vi.md 1 |
| V6 | “relay” không kèm “Bộ chuyển tiếp” (bảng thuật ngữ: Bộ chuyển tiếp (relay)) | docs/GUIDE.vi.md 2, RELEASE_NOTES_1.0.vi.md 1, RELEASE_NOTES_1.39.vi.md 1, KNOWN_LIMITS.vi.md 2 |

Ghi chú: V1 đếm sau khi sửa nên phải là 0 khi test xanh; bảng trên là kết quả hiện tại. Test Kotlin DocViStringsTest chỉ quét docs/GUIDE.vi.md, RELEASE_NOTES_1.0.vi.md và RC_CHECKLIST.vi.md nên không bắt được lỗi ở RELEASE_NOTES_1.39.vi.md; script này quét cả năm tệp. Trích "Kết quả không liên quan" (RELEASE_NOTES_1.0.vi.md dòng 47) khác tên công tắc thật "Ẩn kết quả không liên quan" nhưng nằm trong danh sách ngoại lệ có chủ ý của test; EN cũng viết "Unrelated results", nên đổi cả hai là quyết định của the owner (V-d).

Không có xung đột "bộ lọc" và "danh sách lọc" chắc chắn. Một chỗ cần xem: RELEASE_NOTES_1.39.vi.md dòng 31 viết "Lần làm mới bộ lọc" cho việc tải lại danh sách (thông báo đọc là "Filters updated").

Đề xuất (không đổi tài liệu, chữ là quyết định của the owner):

| # | Trước | Sau | Lý do |
|---|---|---|---|
| V-a | docs/GUIDE.vi.md 96: "ứng dụng trong hồ sơ công việc không được lọc bởi YTFocus cài ở hồ sơ cá nhân" | "YTFocus cài ở hồ sơ cá nhân không lọc được ứng dụng trong hồ sơ công việc" | Câu bị động "được lọc bởi" là dịch sát cấu trúc tiếng Anh; câu chủ động ngắn hơn và rõ ai làm gì. |
| V-b | KNOWN_LIMITS.vi.md 19: "Nếu hệ thống giết tiến trình của app sau khi bấm Bắt đầu lần đầu" | "Nếu hệ thống tắt tiến trình của ứng dụng sau lần chạm Bắt đầu đầu tiên" | "giết" dịch sát "kill", "app" trái bảng thuật ngữ, "bấm" trái bảng thuật ngữ (Chạm). Tiêu đề mục "Tiến trình bị giết" đổi theo thành "Tiến trình bị tắt". |
| V-c | RELEASE_NOTES_1.39.vi.md 31: "Lần làm mới bộ lọc thành công ... là vùng live lịch sự" | "Lần làm mới danh sách lọc thành công ... được đọc ở mức không ngắt lời (polite)" | "vùng live lịch sự" dịch sát "polite live region", khó hiểu với người đọc VI; "bộ lọc" sai khái niệm, đây là danh sách lọc. |
| V-d | RELEASE_NOTES_1.0.vi.md 47 và EN: "Kết quả không liên quan" / "Unrelated results" | "Ẩn kết quả không liên quan" / "Hide unrelated results" | Khớp tên công tắc thật; cần bỏ mục ngoại lệ trong DocViStringsTest.kt. |
| V-e | "bấm" trong 8 chỗ, "app" trong 2, "Relay" không kèm "Bộ chuyển tiếp" trong 6 | "chạm" (nút, dòng) hoặc "nhấn" (phím); "ứng dụng"; "Bộ chuyển tiếp (relay)" ở lần đầu mỗi tệp | Theo bảng thuật ngữ. Phím Space và Tab là bàn phím, nên "nhấn" hợp hơn "chạm". |

Câu dài trên 40 từ (V3) không đề xuất tách hàng loạt: phần lớn là mục kỹ thuật một dòng; nếu muốn, bắt đầu từ docs/GUIDE.vi.md dòng 39, 102 và 108.

## W. Rà thuật ngữ, dấu câu, số nhiều, đơn vị trong chuỗi app (values-vi)

Đo bằng `python3 tools/vi-app-terms.py` trên values-vi/strings.xml (192 mục). Không đổi chuỗi nào. `node tools/vi-app-terms-test.js` ghim các luật cứng (không có “bấm”, “nhấn”, “nhấp”, “app”, “relay”, “giết”, “...”, nháy thẳng) và so bảng đếm hiện trạng dưới đây với đầu ra của script.

| # | Kiểm | Kết quả |
|---|---|---|
| W1 | “bấm/nhấn/nhấp”, “app”, “relay”, “giết” trong chuỗi VI (bảng thuật ngữ: Chạm, ứng dụng, Bộ chuyển tiếp) | bấm/nhấn/nhấp 0; app 0; relay 0; giết 0 |
| W2 | Chạm: chuỗi EN có “Tap” mà VI không có “Chạm” / VI có “Chạm” mà EN không có “Tap” | 12 chuỗi EN có Tap, 12 chuỗi VI có Chạm; thiếu 0; thừa 0 |
| W3 | Dấu hiệu dịch sát: “bởi” / “thực hiện” / “sự …” / “nó” | bởi 0, thực hiện 0, sự 0, nó 1: home_private_dns_strict |
| W4 | Câu bị động “được” (tự nhiên khi nói về việc lọc, không phải “bởi”) | 23 chuỗi |
| W5 | Dấu câu: “...” và “…”, nháy thẳng, nháy cong “ ” (EN dùng \" ở N chuỗi), ngoặc đơn | “...” 0, “…” 0, nháy thẳng 0, nháy cong 11 chuỗi VI / EN có nháy ở 9 chuỗi; ngoặc đơn 6: browser_missing, cert_cromite_hint, home_no_pages_warn, setup_cert_steps, setup_cert_steps_14, setup_skip_cert |
| W6 | Số nhiều: nhóm có plurals ở EN và VI; mục “one” của VI; chỗ giữ chỗ lệch EN | EN 9 nhóm, VI 9 nhóm; VI có mục one ở 5 mục (tiếng Việt không phân số ít, nhóm chỉ có other là đúng); chỗ giữ chỗ lệch 0 |
| W7 | Đơn vị đi sau số: phút, giây, giờ, ngày, MB, MiB, KB; viết tắt (s, h, min) | phút 2; ngày 2; viết tắt 0 |
| W8 | Một khái niệm một từ: “bộ lọc” (dịch vụ) và “danh sách lọc” (danh sách); chuỗi EN nói về danh sách mà VI dùng “bộ lọc” | bộ lọc 13 chuỗi, danh sách lọc 3 chuỗi; lệch 0 |
| W9 | Dừng và tắt cho bộ lọc: số chuỗi có “dừng” / “tắt” | dừng 10, tắt 17 (xem W-b) |
| W10 | Độ dài so trần: dòng bảng vi-length-risk, mục vi-over-ceiling (T1-T4 chưa quyết) | 10 dòng rủi ro, 4 mục vượt trần |

Kết luận: không có chuỗi nào chắc chắn sai chính tả hoặc dấu, nên không có bước đỏ trước và không sửa chuỗi. Chuỗi app đã theo bảng thuật ngữ ở mọi chỗ đo được: mọi “Tap” của EN là “Chạm” ở VI và ngược lại, không có “bởi”, “thực hiện”, “sự”, không có đơn vị viết tắt, “danh sách lọc” đúng ở mọi chuỗi nói về danh sách. Lỗi thuật ngữ nằm ở tài liệu VI (mục V), không nằm ở app.

Điểm để the owner xem (chữ là quyết định của the owner, không có cái nào bắt buộc):

| # | Chuỗi | Quan sát | Đề xuất |
|---|---|---|---|
| W-a | home_private_dns_strict: "YTFocus cho nó đi qua" | Đại từ “nó” duy nhất trong app, chỉ DNS riêng tư. Tự nhiên trong tiếng Việt nói, hơi lỏng trong văn viết. Chuỗi này đang vượt trần (T2). | Nếu the owner chọn T2, sửa luôn câu này; nếu không, giữ nguyên. |
| W-b | stop_vpn "Dừng", alert_stopped_title "Bộ lọc đã dừng", vpn_stopped "Bộ lọc đang tắt", stop_filter "Tắt bộ lọc" | Hai động từ cho cùng một bộ lọc: “tắt” cho trạng thái và công tắc (người dùng làm), “dừng” cho việc hệ thống dừng hoặc nút Dừng. Phân công này đang nhất quán (EN: Stop, stopped, off, turn off). | Giữ. Chỉ cần ghi vào bảng thuật ngữ nếu the owner muốn: tắt = người dùng chủ động, dừng = tự dừng. |
| W-c | Cài đặt, Cài đặt chứng chỉ, Cài lại, cert_install_settings | “Cài đặt” vừa là Settings (danh từ), vừa là Install (động từ) trong “Cài đặt chứng chỉ”. Cả hai khớp nhãn tiếng Việt của Android, người dùng sẽ thấy đúng chữ đó trên máy. | Giữ. Không đổi vì phải khớp Android. |
| W-d | Ngoặc đơn ở browser_missing, cert_cromite_hint, home_no_pages_warn, setup_cert_steps, setup_cert_steps_14 | Dùng cho tên menu hoặc ví dụ ngắn, không lồng nhau, giống EN. | Giữ. |

Số nhiều: tiếng Việt không có dạng số ít, nên các nhóm chỉ có “other” (home_cert_expiring, attn_cert_expiring, status_n_more, status_ech) là đúng; các nhóm có “one” (5 mục) đều viết giống “other”. Đơn vị chỉ có “phút” và “ngày”, luôn đứng sau số và viết đầy đủ.

## X. So nghĩa từng cặp EN/VI của chuỗi app

Bảng 195 cặp với kết luận từng cặp: docs/vi-en-parity-pairs.md (tạo bằng `python3 tools/vi-en-parity.py --pairs`). Không đổi chuỗi nào. `node tools/vi-en-parity-test.js` ghim: không có lệch nghĩa chắc chắn, tệp cặp đúng bằng đầu ra của script, bảng dưới đây đúng bằng đầu ra của script.

| # | Kiểm | Kết quả |
|---|---|---|
| X1 | Cặp EN/VI đã so (VI có, EN có cùng khóa) | 199 cặp; EN có thêm 4 mục số ít mà VI không cần (home_cert_expiring#one, attn_cert_expiring#one, status_n_more#one, status_ech#one) |
| X2 | Lệch nghĩa chắc chắn: số khác, đối tượng đổi, động từ nút ngược, số bước khác, VI thiếu tên trích | 0 |
| X3 | Cặp quét thấy khác về phủ định, điều kiện, may/will, đối tượng (đã đọc từng cặp) | 25 cặp; kết luận khớp 24, lệch 1 |
| X4 | Cặp lệch nhẹ hoặc lệch mức chắc chắn (xem mục X-a đến X-c) | 5: cert_body, blocks_group_promos, alert_stopped_title, alert_ipv6_title, status_page_skipped |
| X5 | Chuỗi nhiều bước (setup_cert_steps, setup_cert_steps_14, ca_steps_honor, cert_remove): số bước và thứ tự tên menu | khớp, số bước EN=VI ở cả 3 chuỗi đánh số |

Kết luận: không có lệch nghĩa chắc chắn (không đảo phủ định, không khác số, không đổi đối tượng, không ngược động từ nút, thứ tự và số bước menu giống EN), nên không có bước đỏ trước và không vá chuỗi. Đã đọc từng cặp bằng tay. 26 cặp mà script thấy khác về phủ định, điều kiện hoặc đối tượng đều chỉ khác cách nói (ví dụ “Not now” là “Để sau”, “No supported browser” là “Thiếu trình duyệt”). 6 cặp lệch nhẹ hoặc lệch mức chắc chắn, để the owner quyết:

| # | Khóa | EN | VI hiện tại | Đề xuất | Lý do |
|---|---|---|---|---|---|
| X-a | attn_data_saver | Data Saver may block YTFocus. | Trình tiết kiệm dữ liệu chặn YTFocus. | Trình tiết kiệm dữ liệu có thể chặn YTFocus. | EN nói “may” (có thể), VI khẳng định. Bản rút gọn là cố ý (DocEnApplyTest và ViTerminologyTest ghim, đã rút để đủ chỗ); thêm “có thể” tốn 8 ký tự nên phải đo lại độ dài ở cột ghi chú trước khi đổi. |
| X-b | cert_body | Lets YTFocus filter youtube.com. Stays on your phone. | Để YTFocus lọc youtube.com. Chỉ lưu trên máy bạn. | Giữ. | VI thêm “Chỉ”, mạnh hơn EN nhưng đúng với thực tế (chứng chỉ không rời máy). |
| X-c | blocks_group_promos | Merch and promos | Bán hàng và quảng bá | Giữ, hoặc “Hàng hóa và quảng bá” cho khớp t_hideMerch (“Ẩn hàng hóa, vé, ưu đãi”). | Hai chuỗi cùng nói về merch nhưng dùng hai từ. |
| X-d | alert_stopped_title, alert_ipv6_title | YTFocus filter stopped; No IPv4 on this network | Bộ lọc đã dừng; Không có IPv4 | Giữ. | VI bỏ “YTFocus” và “on this network”; nội dung thông báo ngay sau đã nói rõ, và tiêu đề thông báo Android đã hiện tên ứng dụng. |
| X-e | status_page_skipped | Pages shown without filtering: N | Trang hiển thị chưa được lọc: N | Giữ. | “chưa” hơi nhẹ hơn “without”; hai chuỗi trên cùng màn hình Trạng thái đều dùng “chưa được lọc” (status_json_skipped) nên nhất quán. |

Ghi chú: status_doh_hint giữ “Automatic” bằng tiếng Anh có chủ ý (ViWalkApplyTest: tên mục trong Chrome tiếng Việt). Các chuỗi chỉ khác ở câu chữ (ví dụ setup_b3 thêm “về VPN trên máy”, setup_t4 thêm “nền”) không đổi nghĩa và không cần sửa.

## Y. Hành trình lần đầu chỉ bằng chữ trong app

Đi theo mã thật: MainActivity.screenFor chọn màn “setup” khi chưa xong; SetupFlow.stepFor chọn bước 1 thông báo (chỉ Android 13 trở lên), 2 chứng chỉ, 3 bật bộ lọc, 4 chạy nền (bỏ qua được), 5 xong; sau đó là Home. `python3 tools/first-run-journey.py` liệt kê chuỗi của từng màn (đã kiểm từng khóa có trong values, values-vi và có trong mã) và thuật ngữ kỹ thuật trong đó. `node tools/first-run-journey-test.js` ghim kiểm đó và hai bảng (VI ở đây, EN trong docs/en-proposals.md). Không đổi chuỗi nào.

| # | Màn hình | Chuỗi | Thuật ngữ chưa giải thích | Có giải thích một phần |
|---|---|---|---|---|
| Y1 | Mở app lần đầu | 0 | không |  |
| Y2 | Setup 1: thông báo | 5 | không |  |
| Y3 | Setup 2: chứng chỉ | 10 | CA | chứng chỉ / certificate (có lý do, chưa nói chứng chỉ là gì) |
| Y4 | Setup 3: bật bộ lọc | 10 | VPN, chứng chỉ / certificate, Cromite, Beta, Dev, Canary |  |
| Y5 | Setup 4: chạy nền | 4 | Không hạn chế / Unrestricted |  |
| Y6 | Setup 5: xong | 3 | Cromite |  |
| Y7 | Home: nút và trạng thái | 16 | VPN, chứng chỉ / certificate |  |
| Y8 | Home: ghi chú (tối đa 2) | 14 | chứng chỉ / certificate, DNS, proxy, Trình tiết kiệm dữ liệu / Data Saver, tên máy chủ / hostname |  |
| Y9 | Trang Chứng chỉ | 9 | CA, DNS, Cromite | chứng chỉ / certificate (có lý do, chưa nói chứng chỉ là gì) |
| Y10 | Trang Trạng thái | 6 | ECH, DNS |  |
| Y11 | Thông báo hệ thống (lỗi) | 12 | VPN, IPv4/IPv6, Cromite |  |

Người chưa biết gì về VPN hay chứng chỉ sẽ vấp ở các chỗ sau (đã đọc mã SetupBody, HomeAttention, StopAlert):

| # | Màn | Vấn đề | Đề xuất (chữ là quyết định của the owner) |
|---|---|---|---|
| Y-a | Y1, Y2 | Không có màn chào. Chữ đầu tiên người dùng thấy là “Cho phép thông báo / Để bạn biết khi bộ lọc dừng.” Từ “bộ lọc” chưa được nói là gì, và không chỗ nào trong Setup nói YTFocus làm gì. | Thêm một câu vào bước 1, ví dụ “YTFocus ẩn video và trang bạn không muốn thấy khi xem YouTube trong Chrome hoặc Cromite.” (chuỗi mới, cần đo độ dài ở bước Setup). |
| Y-b | Y3 | “Cài chứng chỉ” chỉ có lý do (“Để YTFocus chỉ lọc youtube.com.”), chưa nói chứng chỉ là gì. Ở Android 11 trở lên, các bước menu nằm ở cỡ chữ ghi chú dưới nút, và câu “Nếu thiếu hoặc không chạm được ... quản trị viên ... có thể đã chặn” (cert_admin_hint) hiện TRƯỚC các bước, nên người mới đọc lời xử lý sự cố trước khi đọc cách làm. | Đổi thứ tự trong SetupBody: các bước (setup_cert_steps) trước, cert_admin_hint sau. Thêm “Android sẽ hiện cảnh báo; đó là bình thường” nếu máy thật xác nhận có cảnh báo (cần kiểm trên máy, chưa kiểm). |
| Y-c | Y3 | Các bước là tên menu nối bằng dấu phẩy (“Cài đặt chứng chỉ, Chứng chỉ CA”), không có động từ, nên không rõ chạm gì trước. “CA” chỉ là tên nhãn của Android, chưa giải thích. Tên tệp %1$s chưa nói là tệp YTFocus vừa lưu. | Thêm động từ “Chạm” trước mỗi mục menu và “tệp YTFocus vừa lưu” cho %1$s; không cần giải thích CA vì người dùng chỉ cần khớp nhãn. |
| Y-d | Y4 | setup_b3 (VI) nhắc “VPN” mà không nói là gì; bản EN không nhắc “VPN” (“Android asks once. Tap OK.”), nên người dùng EN thấy hộp thoại VPN của Android mà không được báo trước. Ghi chú phát hành 1.39 dòng 38 viết “Setup step 3 explains what a VPN is”, nhưng chuỗi hiện tại (ghim ở ViPlainWordsTest, tối đa 50 ký tự) không giải thích VPN. | Sửa câu trong ghi chú cho đúng (“nêu” thay vì “giải thích”), hoặc thêm một mệnh đề ngắn vào b3 (cả VI và EN): “Android sẽ hỏi về VPN: đó là cách YTFocus lọc trong máy, không gửi dữ liệu đi đâu.” Câu cuối chỉ viết nếu đúng với mã; chưa kiểm. |
| Y-e | Y4 | Lỗi ở bước 3 không đủ lối ra: ca_failed (“Không đọc được chứng chỉ”) không có nút ở Setup (Home có nút mở trang Chứng chỉ); vpn_failed không có gợi ý thử lại (Home có RETRY). Chỉ browser_missing có nút “Tải Chrome”. browser_missing còn liệt kê “bản thường, Beta, Dev, Canary”. | Thêm cùng hành động như Home: ca_failed mở trang Chứng chỉ, vpn_failed nói “Chạm Bật để thử lại” (SetupBody, không phải strings). Rút danh sách bản Chrome nếu cần chỗ. |
| Y-f | Y5 | “Đặt YTFocus là Không hạn chế” nhưng nút “Mở cài đặt pin” mở trang thông tin ứng dụng, người dùng phải tự tìm Pin rồi Không hạn chế (README nêu đường đi, màn hình thì không). | Thêm đường đi như README dòng 39: “chọn Pin (Android 14 trở lên: Mức dùng pin của ứng dụng), rồi Không hạn chế.” |
| Y-g | Y6 | “Mở YouTube trong Chrome hoặc Cromite.” không nói ứng dụng YouTube không được lọc (README dòng 140 nói). Người xem bằng ứng dụng YouTube sẽ thấy bộ lọc không làm gì và không có chỉ dẫn. “Cromite” là tên riêng chưa giải thích. | Thêm “Ứng dụng YouTube không được lọc.” và viết “trình duyệt Chrome (hoặc Cromite)”. |
| Y-h | Y7 | Dòng “VPN luôn bật / Đang bật” trên Home dùng thuật ngữ mà người mới chưa gặp; chữ cho biết trạng thái nhưng không nói dòng này để làm gì. | Giữ, vì khớp nhãn Android. Chỉ thêm giải thích nếu the owner muốn Home dài hơn. |
| Y-i | Y8 | Ghi chú Home không có động từ chỉ đường: attn_data_saver, attn_battery, attn_proxy chỉ nêu điều kiện; home_private_dns_strict nói “đặt DNS riêng tư về Tự động” nhưng không nói đường vào (khác nhau theo máy). | Giữ (đường đi khác theo máy, README nêu). Nếu muốn, thêm “Chạm để mở cài đặt” cho attn_data_saver và attn_battery vì Home đã mở được các trang đó. |
| Y-j | Y10 | status_ech (“N kết nối dùng ECH nên không được lọc.”) và “DNS bảo mật” nằm ở trang Trạng thái, trang dành cho người đã dùng, và ECH không có giải thích hay việc để làm. | Giữ, đây là trang kỹ thuật; README dòng 146 giải thích ECH. |
| Y-k | Y11 | alert_lockdown_text nói “tắt mục chặn” mà không gọi tên mục (“Chặn kết nối không dùng VPN”, README nêu). alert_ipv6_text bảo “đổi sang mạng có IPv4” nhưng người dùng thường không biết mạng nào có IPv4. | Gọi tên mục trong thông báo nếu còn chỗ; với IPv6, thêm “thử Wi-Fi khác hoặc dữ liệu di động”. |

Các chuỗi còn lại đủ cho người mới: nút bước 1 “Cho phép” và “Để sau”, nút bước 3 “Bật” cùng tiêu đề “Bật bộ lọc”, nút “Xong”, và các thông báo alert_stopped, alert_consent, alert_noalarm đều có việc để làm (“Chạm để bật lại”, “Hãy mở ứng dụng”).

## Z. Câu tài liệu nói quá so với chuỗi/mã thật

Quét RELEASE_NOTES_1.39, RELEASE_NOTES_1.0, README, KNOWN_LIMITS tìm câu kiểu giải thích/hiện/cảnh báo/hướng dẫn, kiểm từng câu với chuỗi hoặc mã. Công cụ: tools/doc-overclaims.py --table / --wrong.

| Câu | Nơi thật | Đúng? |
|---|---|---|
| 1.39:38 Setup step 3 explains what a VPN is | strings.xml setup_b3 (EN 'Android asks once. Tap OK.') | lech |
| 1.0:15,49 After 3 failed TLS handshakes ... unfiltered for 5 minutes | proxy/MitmFailPolicy.kt (per host; 5,10,20,40,60 min) | lech |
| README:31 Install certificate in settings opens the installer | ui/CertScreen.kt (Android 11+: exports PEM, opens Security settings) | long, de xuat |
| README:145 Chrome and Cromite do not do this (ECH) | no source in repo | chua kiem duoc |
| 1.0:12-13 / README:41 action to allow unrestricted battery/data use | HomeScreen attn_battery / attn_data_saver (opens settings) | dung, long |
| Home notes (canary, cert untrusted, always-on, proxy) | HomeScreen.kt attn rows | dung |
| Undo for Reset filters / Delete topic (5 s) | TopicsUi.kt TopicUndo.WINDOW_MS | dung |
| Search 'Results hidden' / 'Video unavailable' notices | assets/injection.js | dung |
| Get Chrome button when browser is missing | HomeScreen / SetupScreen browser_missing | dung |

Đã vá (lệch chắc chắn): RELEASE_NOTES_1.39 dòng 38 (EN+VI) và RELEASE_NOTES_1.0 dòng 15, 49 (EN+VI). Không đổi chuỗi ứng dụng.

Chưa vá, chờ the owner: (Z-a) README dòng 31 'Cài chứng chỉ trong cài đặt mở trình cài': trên Android 11+ nút chỉ lưu PEM và mở Cài đặt bảo mật, trình cài thật chỉ dùng ở Android 10 trở xuống; đề xuất 'mở Cài đặt bảo mật (trình cài ở Android 10 trở xuống)'. docs/GUIDE.vi.md đã đóng băng, bản VI phải suy ra từ z21; có test ghim (ViReadmeEdApplyTest, DocParityTest). (Z-b) README dòng 145 'Chrome và Cromite không làm vậy' (ECH): không có nguồn trong repo, có thể đã cũ.

## AA. Câu doc về hành vi Android/Chrome từ nguồn ngoài

Đọc nguồn ngày 2026-12-08 (chỉ đọc). Công cụ: tools/doc-external-claims.py --table / --wrong. Cột: câu | nguồn | trích | ngày đọc | kết luận.

| Câu | Nguồn | Trích | Ngày | Kết luận |
|---|---|---|---|---|
| README:31 'Install certificate in settings opens the installer' (Android 11+) | https://issuetracker.google.com/issues/151858120; https://httptoolkit.com/blog/android-11-trust-ca-certificates/; https://commonsware.com/R/pages/chap-security-004.html | "Can't install CA certificates. CA certificates can put your privacy at risk and must be installed in Settings." (Google issue, 18 Mar 2020); "in Android 11 ... impossible for any app ... to prompt to install a CA certificate" (HTTP Toolkit) | 2026-12-08 | lech: da va (EN) |
| README:145 'Chrome and Cromite do not do this' (ECH) | https://chromestatus.com/feature/6196703843581952; https://chromium.googlesource.com/chromium/src/+/d7b0a766146de2f43d2bfc721cf217f7d7784703 | TLS Encrypted Client Hello (ECH): Status Enabled by default (Chrome 117); commit 'Enable ECH by default' | 2026-12-08 | lech: da va (EN) |
| BROWSERS:7 'ECH in Chrome: not verified from a primary source' | https://chromestatus.com/feature/6196703843581952 | Enabled by default (Chrome 117) | 2026-12-08 | cu: da cap nhat |
| README:30 Samsung Auto Blocker path Settings > Security and privacy > Auto Blocker | https://www.samsung.com/us/support/answer/ANS10003636/ | "Open the Settings menu. Then ... select Security and privacy. Tap Auto Blocker." | 2026-12-08 | dung, giu |
| README:32 Settings > Security & privacy > More security settings > Encryption & credentials > Install a certificate | https://support.google.com/pixelphone/answer/2844832 | "Tap Security & privacy More security settings Encryption & credentials. Tap Install a certificate" (page lists only Wi-Fi certificate; 'CA certificate' + 'Install anyway' not on this page) | 2026-12-08 | dung phan duong dan; 'CA certificate' chua co nguon chinh thuc, giu |
| README:40 Chrome Settings > Privacy and security > Use secure DNS | https://support.google.com/chrome/answer/10468685 | "More > Settings > Privacy and security" then "Under Security, tap Use secure DNS" | 2026-12-08 | dung, giu |
| README:118 Pixel 'Unrestricted data usage' ('Unrestricted mobile data usage' on Android 15) | https://support.google.com/pixelphone/answer/7055392 | "Network & internet > Data Saver > Unrestricted data" (menu name; per-app toggle label not on page) | 2026-12-08 | chua bac, de xuat lam mem |
| README:35 / BROWSERS:22 Cromite flag allow-user-certificates | https://github.com/bromite/bromite/pull/1110 (as cited in BROWSERS.md) | not re-read here | 2026-12-08 | giu, nguon da ghi trong BROWSERS |

Đã vá bản EN (nguồn bác bỏ): README dòng 31 (nút cài chứng chỉ: Android 11+ mở Cài đặt bảo mật, trình cài chỉ Android 10 trở xuống) và dòng 145 (Chrome bật ECH mặc định từ Chrome 117, nên câu 'Chrome và Cromite không làm vậy' sai). BROWSERS.md dòng 7 cập nhật ECH. Không có nguồn chính thức trên developer.android.com cho hạn chế Android 11; nguồn là Google Issue Tracker và hai bài thứ cấp.

docs/GUIDE.vi.md KHÔNG sửa (đóng băng). Đề xuất VI, cần suy từ z21: dòng 31 '(Chứng chỉ > Cài chứng chỉ trong cài đặt mở Cài đặt bảo mật của Android trên Android 11 trở lên, và trình cài trên Android 10 trở xuống)'; dòng 145 'Chrome có thể dùng ECH (mặc định bật từ Chrome 117), nên bộ lọc xóa khóa ECH khỏi câu trả lời DNS và thường trình duyệt không có khóa để dùng.' Hiện EN và VI lệch ở hai dòng này.

Chưa vá, chờ the owner: (AA-a) README dòng 118 'Unrestricted data usage' (Pixel): trang Google ghi menu 'Unrestricted data'; đề xuất làm mềm hoặc bỏ tên chính xác. (AA-b) Cromite và ECH: issue Cromite #1358, #2965 (mở) cho thấy ECH gắn với DoH; chưa đủ để viết gì về Cromite nên câu mới chỉ nói Chrome.

AA đã áp vào docs/GUIDE.vi.md (dòng 31 và 145, giữ 189 dòng, khớp EN). AA-a: tìm thêm nguồn ngày 2026-12-08; chỉ có trang Google Pixel https://support.google.com/pixelphone/answer/7055392 ("Network & internet > Data Saver > Unrestricted data") và một blog bên thứ ba (totaltech.blog) nhắc nhãn "Unrestricted data usage" trong "Mobile data & Wi-Fi" của App info. Không có nguồn Android chính thức cho nhãn "Unrestricted data usage" hay "Unrestricted mobile data usage" (Android 15), nên không vá; đề xuất làm mềm README dòng 118 thành "bật Unrestricted data (tên có thể khác theo máy)", chờ the owner.

AB. E3 và E4 trong chuỗi z21: ViReadmeEdApplyTest.e3e4CertAndSamsung đỏ vì docs/GUIDE.vi.md (giống z21) chưa áp E3/E4 (đã áp ở chuỗi a94c597b). Câu E3 gốc "...để mở trình cài:" lỗi thời sau mục AA (nút mở Cài đặt bảo mật trên Android 11+). Đã đổi test và docs/GUIDE.vi.md dòng 31 sang: "Android bắt buộc bạn tự cài, một lần. Trong ứng dụng, chạm Chứng chỉ > Cài chứng chỉ trong cài đặt: trên Android 11 trở lên nút mở Cài đặt bảo mật của Android, trên Android 10 trở xuống nút mở trình cài:" (cấu trúc E3, nội dung theo AA). E4 áp nguyên (dòng 30). Test cũ không nới: thêm not("để mở trình cài:").

## AC. Duyệt EN/VI từng dòng: README, KNOWN_LIMITS, RELEASE_NOTES_1.0, RC_CHECKLIST

Công cụ: tools/doc-audit.py (--flags, --table, --wrong). Mỗi cặp dòng được so: loại dòng, số (chuẩn hóa 1,000 và 1.000), mã trong dấu huyền, số tên trích, phủ định, từ chỉ mức (có thể, thường, luôn, chỉ, không bao giờ, tối đa), đối tượng (Chrome, Android, ...). Mọi dòng bị đánh dấu đã được đọc cả hai bản. Dòng không bị đánh dấu không được đọc từng chữ. Kết quả: không có chỗ VI sai ý EN chắc chắn trong bốn cặp; các dòng lệch máy móc nằm ở bảng dưới, mỗi dòng kèm lý do.

| Dòng | Máy báo | Lý do (đã đọc) |
|---|---|---|
| docs/GUIDE.md:15 | trích: EN 0 VI 1 | VI viết “Thêm từ YouTube” trong ngoặc kép cong, EN không có ngoặc |
| docs/GUIDE.md:62 | trích: EN 2 VI 1 | EN hai chuỗi trích, VI gộp thành một (thông báo kết quả đã ẩn viết thường) |
| docs/GUIDE.md:84 | trích: EN 3 VI 4 | VI thêm ngoặc kép quanh tên hàng Trạng thái |
| docs/GUIDE.md:106 | số: EN ['100', '200', '200', '200', '2000', '2000', '2000', '20000', '256'] VI ['100', '101', '200', '200', '200', '2000', '2000', '2000', '20000', '256'] | VI đếm số 101 trong 'Chủ đề thứ 101'; EN viết '101st' (cùng ý) |
| docs/GUIDE.md:118 | trích: EN 4 VI 3 | EN bốn tên trích, VI ba: tên Samsung thứ hai được dịch thay vì trích (đề xuất AC-a) |
| docs/GUIDE.md:152 | số: EN [] VI ['101'] | EN '101st', VI 'thứ 101' |
| docs/KNOWN_LIMITS.md:14 | số: EN ['000', '1000'] VI ['1000'] | 1,000,000 và 1.000.000 là cùng một số |
| docs/KNOWN_LIMITS.md:17 | số: EN ['128', '24', '256', '32', '32', '64', '96'] VI ['128', '24', '256', '32', '32', '64', '65', '96'] | VI nêu 65 (=64+1), EN viết '65th' bằng chữ |
| docs/KNOWN_LIMITS.md:52 | trích: EN 0 VI 1 | VI thêm một chuỗi trích |
| docs/RELEASE_NOTES_1.0.md:17 | trích: EN 0 VI 1 | VI đặt tên hàng Trạng thái trong ngoặc kép |
| docs/RELEASE_NOTES_1.0.md:47 | trích: EN 2 VI 3 | VI thêm tên công tắc 'Kết quả không liên quan' trong ngoặc; bỏ tên mã hideInaptShelves (đề xuất AC-b) |
| docs/RELEASE_NOTES_1.0.md:49 | trích: EN 1 VI 0 | VI bỏ câu 'Home shows Not trusted by the browser': đã duyệt A2, còn ở dòng 15 |
| docs/RC_CHECKLIST.md:9 | mã: EN ['git status --short', "grep -n '\\[' "] VI ['git status --short', "grep -n '\\['"] | khác nhau chỉ ở dấu cách trong mã |
| docs/RC_CHECKLIST.md:12 | mã: EN ['--rerun-tasks --no-build-cache', 'BUILD SUCCESSFUL', 'FULLDONE', 'JVM <tests> 0 0', 'bash tools/run-full-tests.sh'] VI ['--rerun-tasks --no-build-cache | VI dịch chỗ giữ chỗ <tests> thành <số test> |
| docs/RC_CHECKLIST.md:39 | trích: EN 0 VI 1 | VI thêm tên công tắc trong ngoặc kép |
| docs/RC_CHECKLIST.md:72 | trích: EN 1 VI 2 | VI nêu đúng tên ghi chú trong ngoặc kép; EN không |

Đề xuất cho the owner, không vá (ý hoặc văn phong):

- AC-a. README dòng 118 (Samsung): EN trích hai tên 'Allowed to use data while Data saver is on' và 'Allow app while Data saver on'; VI trích tên thứ nhất bằng tiếng Anh và dịch tên thứ hai thành lời. Đề nghị trích cả hai bằng tiếng Anh như EN, hoặc dịch cả hai.
- AC-b. RELEASE_NOTES_1.0.vi.md dòng 47: EN nêu tên mã (hideInaptShelves) cạnh công tắc tìm kiếm; VI chỉ nêu tên giao diện. Bị ghim bởi ViReleaseNotesReadApplyTest (toggleNamesAreTheUiNames), nên chỉ sửa khi the owner muốn.
- AC-c. KNOWN_LIMITS.vi.md có thêm một dòng giới thiệu (dòng 22, 'Các phần kỹ thuật phía sau danh sách này...') mà KNOWN_LIMITS.md không có, nên VI dài hơn EN một dòng (63 so với 62). DocParityTest chỉ so hai bản đến dòng 21 (phần sau là bản dịch), nên đây là chủ ý; chỉ ghi lại để the owner biết.
- AC-d. KNOWN_LIMITS.md dòng 58 và KNOWN_LIMITS.vi.md dòng 58 đều chứa chữ 'EN:' và 'VI:' (một khối hai ngôn ngữ nằm trong cả hai tài liệu), nên người đọc EN thấy tiếng Việt và ngược lại. Đề xuất mỗi bản chỉ giữ ngôn ngữ của nó.
- AC-e. README dòng 48 (Trạng thái): EN nhóm hai có 'certificate expiring or expired'; VI nêu 'chứng chỉ sắp hết hạn' và giải thích riêng 'mục cuối được đẩy lên nhóm này'. Cùng ý; bị ghim bởi DocHomeOrderTest và ViReadmeHApplyTest.
- AC-f. README dòng 31: VI dùng hai câu (cấu trúc E3), EN dùng ngoặc đơn. Cùng ý, khác cấu trúc.
- AC-g (quan trọng). ViReadmeEdApplyTest còn đỏ theo đọc code ở E1, E2, E5, E6 đến E9, E15 (không chỉ E3, E4): docs/GUIDE.vi.md của chuỗi z21 chưa áp các sửa chữ đó (ví dụ docs/GUIDE.vi.md dòng 40 vẫn là 'DNS riêng của hệ thống' trong khi mọi chỗ khác và EN dùng 'DNS riêng tư'/'Private DNS'; dòng 64 vẫn là 'Ẩn thắng Chỉ hiện'). Chúng là sửa chữ đã được the owner duyệt, ghim bằng test, và chưa áp được bằng cherry-pick vì a94c597b nằm trên chuỗi README cũ (182 dòng). Cần một việc riêng: áp E1, E2, E5-E9, E15 lên docs/GUIDE.vi.md hiện tại.

AD. Áp E1, E2, E5 đến E9, E15 lên docs/GUIDE.vi.md (189 dòng, khớp EN). Tất cả theo đúng chữ the owner đã duyệt trong mục E, trừ hai chỗ theo EN hiện tại:
- E2 (bước 4 Pin): bản duyệt viết "khoảng cách tăng dần tới 10 phút", bỏ các số 1, 2, 4, 8. EN hiện nêu "grow from 1 to 2, 4, 8 and then 10 minutes" và DocParityTest, readme-timing-pin ghim các số đó, nên VI giữ "khoảng cách tăng từ 1 phút lên 2, 4, 8 rồi 10 phút (mỗi phút khi bật \"Chặn kết nối không dùng VPN\")". ViReadmeEdApplyTest.e2 đổi theo (thêm not("tăng dần tới 10 phút")).
- Ghim cũ "tối đa 5 phút sau (tối đa 1 phút khi bật" (DocParityTest.watchdogTimes, doc-sim.py, readme-timing-pin-test.js) đổi sang "chậm nhất 5 phút sau. Khi bật \"Chặn kết nối không dùng VPN\", chậm nhất 1 phút". Số vẫn do Watchdog.kt quyết định (readme-timing-pin xanh 10/10).
- E15: chữ theo test đã duyệt ("Nếu danh sách loại không có \"Chứng chỉ CA\", hãy chọn loại chứng chỉ CA."), không dùng "Cơ quan chứng nhận" (chưa xác nhận trên máy thật). EN nói "CA / Certificate authority"; VI không nêu vế sau.
- E1: DNS riêng tư của Android. E5: hai nơi cùng "Ẩn được ưu tiên hơn Chỉ hiện." E6, E7, E8, E9 đúng như bảng E.
Số câu dài hơn 40 từ trong docs/GUIDE.vi.md giảm 17 xuống 15 (dòng V3 cập nhật).

AE. Tên nút, nhãn, thông báo trong tài liệu so với strings.xml (tools/strings-quotes.py, kiểm bằng tools/strings-quotes-test.js).
Phạm vi: 5 cặp tài liệu (README, RELEASE_NOTES_1.0, RELEASE_NOTES_1.39, KNOWN_LIMITS, RC_CHECKLIST). Bản VI so với values-vi, bản EN so với values; thông báo trong trang YouTube lấy từ app/src/main/assets/injection.js (cặp vi ? 'A' : 'B'). Một trích dẫn gần giống một chuỗi (độ giống từ 0,88 sau khi bỏ dấu và hoa thường, hoặc đúng đầu hoặc cuối chuỗi theo từ, hoặc cùng các từ khác thứ tự) thì phải trùng từng ký tự: dấu, hoa thường, ngoặc bên trong, không thêm dấu chấm, chỉ dấu cách thường. Giữ chỗ N, số hoặc <tên>; (s) là s số nhiều. Còn kiểm ngoặc cân và chỉ dùng "..." hoặc “...”.
Kết quả: 1 lỗi thật, 0 lỗi ở bản VI. docs/RC_CHECKLIST.md:64 viết "filter stopped", chuỗi EN là "YTFocus filter stopped" (alert_stopped_title); bản VI "Bộ lọc đã dừng" đã đúng. Đã sửa EN.
vi-doc-quotes.py bỏ sót (thử bằng đột biến trên 26 ca, 15 ca không bắt được):
- Không kiểm tài liệu EN (chỉ dùng EN để tìm khóa): sai hoa thường, thêm chữ, đổi chữ trong docs/GUIDE.md và các tài liệu EN đều qua.
- norm() gộp khoảng trắng và bỏ dấu chấm, dấu hai chấm cuối: thêm dấu chấm, hai dấu cách, dấu cách không ngắt (NBSP) đều qua.
- Chỉ so khi VI và EN cùng dòng có cùng số trích; lệch số thì cả dòng bị bỏ qua.
- Ngoặc ‘…’, «…», thiếu ngoặc đóng không bị bắt.
- Thông báo trong injection.js (ví dụ "Video không khả dụng") không có nguồn nên phải để trong danh sách ngoại lệ.
Giữ nguyên vi-doc-quotes.py (còn dùng cho bảng V). Danh sách ngoại lệ của strings-quotes.py chỉ gồm chữ của Android, Cromite, Samsung, tên chung ("starts with") và ba tên công tắc chờ the owner:
- AE-a: "Kết quả không liên quan" (VI) và "Unrelated results" (EN) bỏ chữ Ẩn/Hide của chuỗi t_hideInapt ("Ẩn kết quả không liên quan", "Hide unrelated results"); EN "More from YouTube" bỏ "Hide" của t_hideMoreFromYouTube (VI “Thêm từ YouTube” đã đúng chuỗi). Đề xuất: giữ, vì đó là tên công tắc nói theo kiểu danh từ, hoặc đổi cả hai bản sang tên đầy đủ.
- AE-b (the owner duyệt, đã áp; kiểm bằng tools/readme-quotes-test.js): docs/GUIDE.vi.md:62 viết "thông báo kết quả đã ẩn" không trích, còn thông báo thật là "Kết quả đã bị ẩn" (injection.js:595); EN trích "Results hidden". Đề xuất: VI trích "Kết quả đã bị ẩn".
Chưa phủ: tên không đặt trong ngoặc (đường dẫn Màn hình chính > Chứng chỉ > Cài chứng chỉ, tên in đậm) và chuỗi chỉ gần giống dưới 0,88 mà không trùng đầu hoặc cuối. Số trích EN và VI lệch ở 9 dòng được in ra ở dạng INFO; doc-audit (mục AC) đã giải thích từng dòng.

AF. Vá các đột biến còn bỏ sót của kiểm trích dẫn (tools/strings-quotes.py, tools/vi-doc-quotes.py --wrong).
strings-quotes-test.js chạy 18 kiểu đột biến trên 5 trích mỗi ngôn ngữ (VI và EN): bỏ dấu, đổi hoa thường, thêm dấu chấm, thêm chữ, bỏ từ cuối, hai dấu cách, NBSP, dấu tổ hợp (NFD), đảo từ, đổi chữ, ‘…’, «…», thiếu ngoặc đóng, “…" lẫn kiểu, "…”, '…' (nháy đơn ASCII), „…“, `…` (dấu nháy ngược). Bốn kiểu cuối từng bị bỏ sót ở '…' và `…`; nay bắt được: văn bản giống chuỗi app đặt trong nháy đơn ASCII hoặc trong dấu nháy ngược bị báo. Ví dụ mã (`=game !nba`, `<script>`) không bị báo vì có ký tự = ! ^ < > @.
vi-doc-quotes.py --wrong nay gọi cả kiểm nghiêm ngặt, nên mọi đột biến bắt được ở một nơi cũng bắt được ở nơi kia. Không có dương tính giả trên tài liệu hiện tại (0 lỗi, 8 dòng INFO).
Còn không bắt được: tên bỏ hẳn ngoặc (không còn dấu hiệu nào để biết đó là tên giao diện) và chuỗi sai nhiều đến mức dưới 0,88 và không trùng đầu hoặc cuối.

## D2. Mẫu 40 chuỗi VI quan trọng: đối chiếu với EN (từ aa0b0637; đổi tên mục khi hợp nhất vì mục D đã có)

Chỉ đề xuất. Không đổi chuỗi nào. Mọi mục có chữ đề xuất chờ quyết định của the owner. Đã đối chiếu từng chuỗi với bản EN cùng khóa trong values/strings.xml và values-vi/strings.xml, theo bốn mặt: nghĩa, thuật ngữ, xưng hô, dấu câu. Chưa có người bản ngữ đọc lại và chưa xem trên máy thật. Cụm đề xuất đặt trong dấu huyền để không bị DocViStringsTest đọc như chuỗi hiện có. Nhãn hệ thống Android (Cài đặt chứng chỉ, Mã hóa và thông tin xác thực) chưa đối chiếu với máy tiếng Việt thật.

Kết quả: OK là khớp EN ở cả bốn mặt. Sửa là có đề xuất. Hỏi là cần the owner xem nhãn trên máy thật.

| # | Khóa | Kết quả | Ghi chú và đề xuất |
|---|---|---|---|
| D1 | cert_body | OK | Nghĩa khớp. Xưng hô: `bạn` xuất hiện đúng 3 chỗ (cert_body, setup_b1, home_notifications_off), phần còn lại bỏ chủ ngữ. Nhất quán. |
| D2 | cert_install | OK | `Cài` là nút của ứng dụng. |
| D3 | cert_install_settings | OK | `cài đặt` viết thường ở đây là Settings. Xem T2. |
| D4 | cert_admin_hint | OK | `Cài đặt chứng chỉ` là nhãn hệ thống, khớp EN `Install a certificate`. `không chạm được` đã áp dụng (mục C). |
| D5 | cert_cromite_hint | Sửa | Hai nhãn trình duyệt để nguyên tiếng Anh (`allow-user-certificates`, `user certificate`) là đúng vì là cờ chrome://flags. Câu `Bật mục đó rồi khởi động lại Cromite` thiếu `hãy` trong khi các lời khuyên khác có. Xem T6. |
| D6 | cert_install_failed | Hỏi | `Install from device storage` để tiếng Anh, nhưng ca_steps_honor dịch cùng nhãn là `Cài đặt từ bộ nhớ`. Một nhãn, hai dạng. Đề xuất đối chiếu nhãn Samsung tiếng Việt trên máy thật rồi dùng một dạng. |
| D7 | cert_remove | Sửa | Bốn chữ `rồi` liên tiếp, đọc nặng. Đề xuất: `Để gỡ, vào Mã hóa và thông tin xác thực, chọn Thông tin xác thực người dùng, chọn YTFocus CA, rồi chạm Gỡ.` Thêm động từ vào/chọn/chạm mà EN không có, nên cần the owner gật. |
| D8 | cert_expires | OK | Ngày đã nói ở B5. |
| D9 | cert_export_failed | OK | `Thử lại.` là lệnh ngắn không `hãy`, nhất quán với nút. |
| D10 | home_cert_missing | OK | `không tải được` là load. |
| D11 | home_cert_paused | OK | `tạm dừng` là pause, khác `đã dừng` (stopped). Đúng ý EN. |
| D12 | attn_cert_untrusted | Sửa | EN `Not trusted by the browser` có chủ thể, VI `Trình duyệt chưa tin.` thiếu tân ngữ. Đề xuất `Trình duyệt chưa tin chứng chỉ. Chạm để sửa.` (dài thêm 10 ký tự, cần kiểm dòng 320dp). A2 ở mục A cũng trích câu này. |
| D13 | ca_failed | Sửa | EN `did not start`, VI `chưa bật`. `chưa` hàm ý sắp có, còn đây là đã thất bại. Xem T1. |
| D14 | ca_steps_honor | OK | Dấu chấm cuối bước ở B2. `Cài đặt từ bộ nhớ` xem D6. |
| D15 | vpn_running | OK | |
| D16 | vpn_stopped | OK | `đang tắt` khớp EN `is off`. |
| D17 | vpn_failed | Sửa | EN `Could not start`, VI `khởi động`. alert_lockdown_text cũng EN `cannot start` nhưng VI `không bật được`. Xem T3. |
| D18 | vpn_on_idle | OK | `chưa lọc gì` đúng nghĩa chờ. |
| D19 | stop_vpn | OK | |
| D20 | stop_in_vpn_settings | OK | |
| D21 | alert_stopped_title | OK | |
| D22 | alert_stopped_text | OK | |
| D23 | alert_browser_title | OK | `Thiếu` khớp `No`. |
| D24 | alert_browser_text | OK | `đang tắt` khớp. |
| D25 | alert_consent_text | OK | |
| D26 | alert_noalarm_title | Sửa | `Tự bật lại đang tắt` đọc như tính năng bị tắt (đúng EN) nhưng khó đọc. Giữ nghĩa: `Tự bật lại đã tắt`. Chữ nhỏ. |
| D27 | alert_noalarm_text | Sửa | Một khái niệm hai từ: `hẹn giờ khởi động lại` và `tự bật lại`. Đề xuất `hẹn giờ bật lại`. Xem T4. |
| D28 | alert_ipv6_text | OK | `Hãy đổi sang mạng có IPv4.` |
| D29 | alert_lockdown_text | Sửa | `không bật được`, xem T3. |
| D30 | home_no_pages_warn | Sửa | `trang YouTube nào` khác attn_no_pages `trang nào`. Xem T5. |
| D31 | home_canary | Sửa | EN `stay unfiltered` (vẫn không lọc), VI `chưa được lọc` hàm ý sẽ được lọc. Đề xuất `không được lọc`. Xem T1. |
| D32 | home_private_dns_strict | Sửa | `đặt DNS riêng tư về Tự động` thiếu `hãy` (xem T6). `Tự động` là nhãn Android Private DNS. |
| D33 | home_notifications_off | OK | Dùng `Bạn`, `dừng`. EN `stops`. |
| D34 | attn_no_pages | OK | |
| D35 | attn_proxy | OK | `không được lọc` đúng nghĩa không bao giờ lọc. |
| D36 | attn_battery | Hỏi | `Giới hạn pin` còn setup_b4 dùng `Không hạn chế`. Xem T7. |
| D37 | attn_data_saver | OK | `Trình tiết kiệm dữ liệu` là nhãn Android. |
| D38 | status_doh_hint | Hỏi | `Automatic` để tiếng Anh, home_private_dns_strict dịch `Tự động`. Hai nhãn khác nhau (Chrome và Android) nhưng cùng một chữ. Xem T8. |
| D39 | status_page_skipped | Sửa | EN `shown without filtering`, VI `chưa được lọc`. Trang bị bỏ qua sẽ không được lọc lại. Đề xuất `Trang hiển thị không được lọc: %1$d`. |
| D40 | browser_missing | Sửa | `hay` dùng trong câu phủ định, đọc như câu hỏi. Đề xuất `Chưa cài Chrome (bản thường, Beta, Dev, Canary) hoặc Cromite.` `chưa bật` cuối câu xem T1. |

### Bảng mâu thuẫn thuật ngữ

| # | Khái niệm | Các dạng đang dùng (khóa) | Đề xuất một dạng | Chuỗi bị ảnh hưởng |
|---|---|---|---|---|
| T1 | chưa và không cho điều không xảy ra | `chưa bật` (ca_failed, browser_missing) khi EN là đã thất bại. `chưa được lọc` (home_canary, status_page_skipped) khi EN là vẫn không lọc. `không được lọc` (attn_proxy) | `chưa` chỉ cho điều đang chờ (attn_no_pages, vpn_on_idle, attn_filters_failed). Điều đã thất bại hoặc cố ý bỏ qua dùng `không`: `Bộ lọc không bật` hoặc `không khởi động` | ca_failed, browser_missing, home_canary, status_page_skipped |
| T2 | Cài, Cài đặt | `Cài` là nút ứng dụng. `Cài đặt` là Settings và là nhãn `Cài đặt chứng chỉ` của Android. `cài đặt` thường trong `cài đặt VPN` | Giữ quy ước hiện tại: `Cài` là động từ của ứng dụng, `Cài đặt` chỉ cho Settings hoặc nhãn hệ thống. Chữ hoa khi là ứng dụng Cài đặt, chữ thường trong cụm `cài đặt VPN`. Không đổi | cert_install, cert_install_settings, cert_install_failed, setup_vpn_settings |
| T3 | start | `khởi động` (vpn_failed) và `bật` (alert_lockdown_text, ca_failed) đều là EN `start` | `không khởi động được` cho EN `cannot start`. `bật` giữ cho EN `turn on` | vpn_failed, alert_lockdown_text, ca_failed, browser_missing |
| T4 | restart, bật lại | `khởi động lại` và `bật lại` trong cùng chuỗi alert_noalarm_text. Cromite cũng `khởi động lại` (khởi động lại ứng dụng, đúng) | Với bộ lọc dùng `bật lại`. `khởi động lại` chỉ cho khởi động lại ứng dụng khác | alert_noalarm_text, alert_stopped_text, alert_consent_text, cert_cromite_hint |
| T5 | trang | `trang YouTube nào` (home_no_pages_warn), `trang nào` (attn_no_pages), `Trang hiển thị` (status_page_skipped) | Một cụm `trang YouTube` ở dòng đủ chỗ (home), `trang` ở dòng ngắn (attn). Chữ hoa chỉ đầu câu. Chấp nhận, không đổi | home_no_pages_warn, attn_no_pages, status_page_skipped |
| T6 | hãy | Lời khuyên có `Hãy` (alert_noalarm_text, alert_ipv6_text, home_no_pages_warn, status_doh_hint, ca_steps_honor, kw_warn_exclusion_only). Lời khuyên không có (home_private_dns_strict, cert_cromite_hint) | Một quy tắc: câu khuyên sau `Nếu` hoặc đứng riêng thì có `hãy`. Nút và lệnh ngắn (`Chạm để`, `Thử lại.`) không có | home_private_dns_strict, cert_cromite_hint |
| T7 | restrict | `Giới hạn pin` (attn_battery) và `Không hạn chế` (setup_b4) cùng chỉ mục Android | Dùng một gốc `hạn chế` nếu nhãn Android tiếng Việt là `Hạn chế`. Cần xem máy thật | attn_battery, setup_b4, setup_allow_unrestricted |
| T8 | nhãn tiếng Anh trong câu VI | `Automatic` (status_doh_hint), `Install from device storage` (cert_install_failed), nhưng cùng nhãn dịch ở home_private_dns_strict (`Tự động`) và ca_steps_honor (`Cài đặt từ bộ nhớ`) | Mỗi nhãn một dạng. Nhãn Chrome và Samsung cần xem trên máy tiếng Việt thật trước khi chọn | status_doh_hint, cert_install_failed |
| T9 | DNS bảo mật, DNS riêng tư | `DNS bảo mật` (Chrome, Use secure DNS) và `DNS riêng tư` (Android, Private DNS) | Không phải mâu thuẫn: EN cũng tách hai nhãn. Giữ | status_doh_hint, status_doh_blocked, home_private_dns_strict, cert_cromite_hint |
| T10 | chặn | `chặn` cho Android block (alert_lockdown), Data Saver (attn_data_saver), quản trị viên (cert_admin_hint), DoH (status_doh_blocked) | Cùng một từ cho cùng một chữ `block` ở EN. Giữ | alert_lockdown_*, attn_lockdown, attn_data_saver, cert_admin_hint |
| T11 | dừng, tắt | `đã dừng` (hệ thống dừng), `tạm dừng` (pause), `đang tắt` (người dùng tắt) | Khớp EN stopped, paused, off. Giữ | alert_stopped_*, home_cert_paused, vpn_stopped |
| T12 | Chứng chỉ | `chứng chỉ` ở mọi chuỗi (23 chỗ), `Chứng chỉ CA`, `chứng chỉ người dùng` | Nhất quán. Giữ | cert_*, setup_cert_*, ca_* |

Không mâu thuẫn: `Chạm` cho tap (12 chuỗi, không có `Nhấn` hay `Bấm` cho chạm), `máy` cho thiết bị (không có `điện thoại`), `bộ lọc` cho filter.

Tóm tắt: 40 chuỗi, 24 OK, 13 Sửa (D5, D7, D12, D13, D17, D26, D27, D29, D30, D31, D32, D39, D40), 3 Hỏi (D6, D36, D38). Số đếm là đọc tay, không phải kết quả công cụ. Không có lỗi nghĩa nặng. Chưa kiểm: người bản ngữ, nhãn Android, Samsung và Chrome tiếng Việt trên máy thật, độ dài dòng ở 320dp cho các đề xuất dài hơn.
AG. Đường dẫn trong ứng dụng không đặt trong ngoặc (tools/strings-quotes.py, hàm crumbs).
Đường dẫn bắt đầu bằng "Home >" (VI "Màn hình chính >") phải gồm các bước đúng từng chữ với chuỗi app (ví dụ Chứng chỉ > Cài chứng chỉ, Ngôn ngữ > Đặt lại danh sách lọc). Một bước kết thúc bằng dấu câu hoặc lời văn (trong cài đặt, mở, xóa, đếm, "hàng", "row") thì đường dẫn dừng ở đó. Đường dẫn của Android (Cài đặt > Bảo mật > ...) không kiểm, vì chuỗi nằm ngoài ứng dụng.
Kết quả: 0 lỗi trên 10 đường dẫn VI và 11 đường dẫn EN. strings-quotes-test.js làm hỏng từng bước của 7 đường dẫn mỗi ngôn ngữ (hoa thường, sai chữ, thêm chữ, bỏ dấu, tên khác) và đòi bắt được cả 5 kiểu.
docs/GUIDE.vi.md:31 viết "chạm Chứng chỉ > Cài chứng chỉ" không có "Màn hình chính" ở đầu nên không được kiểm (EN dòng 31 có "Home >"); đề xuất AG-a: thêm "Màn hình chính >" cho giống EN. the owner quyết, chưa sửa.
## G. Từ khóa ngắn trong ô từ khóa (chỉ đề xuất)
Đo trên 863 tiêu đề tiếng Việt thật (tests/dom-regression/corpus/vi-titles-20261207.tsv, kết quả: tests/dom-regression/vi-keyword-real-corpus-results.txt). Từ khóa thường (không có `=`) khớp theo chuỗi con, nên từ ngắn ẩn rất nhiều: `ai` ẩn 205/863 (24%, vì "hai", "mai", "bài", "đại"...) trong khi `=ai` chỉ ẩn 7; `đ` ẩn 568/863 (66%) trong khi `=đ` ẩn 3. Ứng dụng không cảnh báo (kiểm tra ở filters-publish-check chỉ áp cho list đăng, không cho ô của người dùng).
Đề xuất: khi người dùng thêm từ khóa thường dưới 3 chữ (đếm sau khi bỏ dấu), hiện một dòng gợi ý "Từ này ngắn nên sẽ khớp cả trong từ khác. Dùng =ai để chỉ khớp nguyên từ." Cần chuỗi mới EN và VI, nên là quyết định của the owner. Không tự thêm. Tiêu chuẩn đang dùng ở cổng list: thường tối thiểu 3 ký tự, `=` hoặc `^` tối thiểu 2.

## H. Preset "drama" `=reaction` and "code" `=react` keep or hide the wrong videos (chỉ đề xuất)
Đo bằng tests/dom-regression/preset-real-corpus-measure.cjs trên 1928 tiêu đề thật EN+VI (kết quả tests/dom-regression/preset-real-corpus-results.txt). Corpus lấy từ kết quả tìm kiếm theo 40 truy vấn, nên tỷ lệ khớp cao hơn thực tế; số tuyệt đối chỉ để so sánh. Preset: code (hiện) 317 (16.4%), study (hiện) 440 (22.8%), games (ẩn) 328 (17.0%), drama (ẩn) 199 (10.3%). Ẩn tổng 520, hiện-riêng 637.
Ẩn nhầm theo cảm tính (preset ẩn, nặng hơn): "Cơ Chế Phản Ứng (Intro to reaction mechanism)" (hóa học), "MIRROR/SILVER PLATING reaction | Why not use AgNO3?", "Trump's reaction to F-16 ... Iran" (tin tức), "International community's reaction to the news of Danthy's passing", "Chris Isaak - Wicked Game - Reaction Compilation" (nhạc, dính `=game`), "This is the craziest La Liga game ever" và "Youri Tielemans' First Game For United! | PSG v Man Utd | Highlights" (bóng đá, dính `=game`), "Exhausted worker who had a meltdown over viral prank receives 250k" (tin).
Giữ nhầm (preset hiện-riêng, nhẹ hơn): "[Chemistry 9-11-12] Does CuSO4 react with NaCl?" và "Brits React to ... National Anthem" (dính `=react`), "Top 10 Game Sinh Tồn ... Dành Cho Android" và "How to Download The Isle Mobile ... Android" (dính `android`; loại trừ hiện có chỉ !phone !dien thoai !review).
Đề xuất (đổi list và Presets.kt, cần the owner quyết): drama thêm `!hoa hoc !chemistry !mechanism !news !highlights` vào `=reaction`; games thêm `!highlights !la liga` vào `=game`; code thêm `!game !chemistry` vào `=react`, `!game` vào `android`. Mỗi thay đổi phải sửa filters.json, Presets.kt, tools/preset-excl-test.js và baseline.

## I. Từ khóa preset khớp tên kênh (chỉ đề xuất; hành vi hiện tại đã có test pin)
Thẻ bị ẩn khi từ khóa khớp tiêu đề HOẶC tên kênh (injection.js, dòng khoảng 317 và 730). Đo trên 2038 thẻ thật, 1249 kênh (tests/dom-regression/channel-name-keyword-corpus-test.cjs, danh sách đầy đủ trong results.txt). Số thẻ chỉ khớp qua tên kênh: code 3, study 19, games 31, drama 12 (các số này được pin).
Nhầm đáng chú ý theo cảm tính: games `=fifa` ẩn mọi video của kênh "FIFA" (highlights U-17 World Cup); games `gaming` ẩn video bóng đá của "DSR GAMING"; drama `=soc` ẩn kênh game "Sóc AOV"; drama `boc phot` ẩn kênh tài chính "Bóc Phốt Tài Chính"; study `on thi` khớp qua ranh giới từ trong "Mr.Skeleton Thí Nghiệm" (skeleTON THI); study `=hoc` giữ kênh nấu ăn "Dạy nấu ăn Học làm bánh", "Tiểu Học Muội" (chuyện phiếm), "Trường học thân thiện"; code `python` giữ kênh Minecraft "PythonMC", `=dev` giữ "Dev Gaming".
Hai bẫy khi người dùng gõ tên kênh: `=vevo` KHÔNG khớp "OneRepublicVEVO" (không có ranh giới từ; dùng `vevo` thường), `=vtv` KHÔNG khớp "VTV24" (dùng `=vtv24` hoặc `vtv`, nhưng `vtv` cũng khớp mọi kênh VTV). Danh sách kênh ẩn (hideChannels) luôn là toàn từ.
Đề xuất (cần the owner quyết, mỗi thay đổi sửa filters.json, Presets.kt, preset-excl-test, baseline): bỏ `=fifa` và `gaming` khỏi games hoặc đưa vào dạng chỉ tiêu đề (cần cú pháp mới, nên chưa làm); đổi `on thi` thành `=on thi`.

## J. Chủ đề tự gõ: từ khóa có dấu khớp cả từ không dấu khác nghĩa (chỉ đề xuất; hành vi hiện tại có test pin)
Đo bằng tests/dom-regression/topic-editor-walkthrough-test.cjs: 5 chủ đề tiếng Việt như người dùng gõ (học, game, nhạc, tin tức, nấu ăn), chạy qua code thật cardBlocked của injection.js trên 863 thẻ vi (kết quả: topic-editor-walkthrough-results.txt). Mọi điều README nói về Chủ đề đều đúng trong code: "Hide wins over Show only", chỉ giữ video khớp một chủ đề Show-only, bỏ qua trên trang kênh và Thư viện, kênh "TED" khớp "TED-Ed" và "TED Talks".
Mỗi chủ đề riêng lẻ (ẩn N thẻ / giữ N thẻ khi Show-only): học 118, game 109, nhạc 132, tin tức 53, nấu ăn 156. Chủ đề chạm nhau: nấu ăn và tin tức 18 thẻ, nấu ăn và học 12, học và tin tức 4... Kịch bản A (học, nhạc, nấu ăn là Show-only; game, tin tức là Hide): còn 360/863 thẻ, 28 thẻ khớp cả Show lẫn Hide và Hide thắng (ví dụ "Ôn thi đại học" của kênh VTV24 bị ẩn vì kênh VTV24 nằm trong chủ đề tin tức).
Vấn đề thật: tìm không phân biệt dấu, nên `phở` thành `pho` và khớp cả "bóc phốt", "phone", "photo", "phố". Chủ đề nấu ăn có `phở` khớp 131 thẻ, chỉ 40 thẻ có chữ "phở" thật (`=phở` còn 61). Tương tự `mv` khớp "FMVP", `official` khớp mọi kênh "... Official" (24 thẻ), `ai` khớp 244 thẻ. Đây là quyết định thiết kế (khớp không dấu, ghi trong README) nên không sửa.
Đề xuất cho the owner: khi từ khóa gõ có dấu và bỏ dấu ra thì trùng một chuỗi khác nghĩa phổ biến (phở/phốt), cho phép chế độ "khớp đúng dấu" bằng một tiền tố mới (ví dụ `~phở`). Cần đổi JsonFilter.kt, injection.js, chuỗi giao diện và test; cú pháp mới là quyết định sản phẩm.
## Tiêu đề thông báo bị cắt ở chữ 2.0 (đề xuất, chưa áp)

Nguồn: docs/NOTIFICATION_TEXT_LIMITS.md (ước lượng bằng Pillow, chưa chạy trên máy). Ở chữ 2.0, tiêu đề thu gọn mất từ cuối ở 12 trong 24 trường hợp (7 ở 320 dp, 5 ở 360 dp; 11 là tiếng Anh, 1 là tiếng Việt: "Thiếu trình duyệt" ở 320 dp). Các cảnh báo dài đặt hành động ở câu cuối, mà bản mở rộng ở chữ 2.0 có thể cắt.

Đề xuất cho the owner quyết (không đổi chuỗi nào):
- Tiêu đề ngắn hơn (bản EN xem docs/en-proposals.md): "Filter stopped", "Restart is off", "No browser", "No IPv4 here". VI: "Thiếu trình duyệt" có thể thành "Thiếu trình duyệt" giữ nguyên (chỉ bị cắt ở 320 dp và chữ 2.0), hoặc "Không có trình duyệt" dài hơn nên không đề xuất.
- Đưa hành động lên câu đầu ở alert_noalarm_text, alert_lockdown_text, alert_ipv6_text, alert_browser_text (ví dụ lockdown: "Chạm để mở cài đặt VPN và tắt mục chặn. YTFocus không bật được vì Android chặn kết nối khi không có VPN."). Văn bản mới cần bản EN cùng lúc và các test ghim văn bản cũ phải đổi cùng.


## Chạm không có phản hồi (trạng thái rỗng và lỗi, đề xuất, chưa áp)

Nguồn: docs/EMPTY_ERROR_STATES.md. Ba chỗ chạm mà không có gì xảy ra và không có chữ báo. Không đổi chuỗi nào.
- Chủ đề, "Thêm chủ đề" hoặc một mẫu khi danh sách đã lưu không đọc được: "Không đọc được danh sách chủ đề. Chưa có gì bị đổi."
- Chủ đề, "Thêm chủ đề" khi đã có 100 chủ đề: "Đã đủ 100 chủ đề."
- Ghi cài đặt hoặc từ khóa bị lỗi: "Không lưu được. Hãy thử lại."
- Trang Ngôn ngữ, "Đặt lại danh sách lọc" khi chưa có gì trong bộ nhớ: hiện dòng "Đã đặt lại danh sách lọc" có sẵn, không có Hoàn tác (không cần chuỗi mới).

## K. Drama `=soc` ẩn kênh game "Sóc AOV" (chỉ đề xuất, KHÔNG sửa filters.json; số đo bằng node, không phải điện thoại)
Đo bằng tests/dom-regression/preset-channel-overmatch.cjs (code thật norm+anyKw, corpus 2038 thẻ, khớp tiêu đề + kênh). Mục `=soc !=trang !=cham !=nau !=bay !=nhiet !=nang` (preset drama, bản bundled v13):

| Biến thể | Thẻ trúng cả preset drama | Thẻ chỉ trúng nhờ mục soc | Trong đó chỉ do tên kênh (tiêu đề không có soc) | Drama thật bị bỏ sót (vs hiện tại) |
|---|---|---|---|---|
| A. hiện tại | 216 | 5 | 5 (cả 5 là kênh "Sóc AOV", video Arena of Valor) | 0 |
| B. bỏ `=soc` | 211 | 0 | 0 | 0 trong corpus (corpus KHÔNG có tiêu đề nào có từ "soc"/"sốc"; ngoài corpus chưa đo được) |
| C. thêm `!aov !game` | 211 | 0 | 0 | 0 trong corpus |
| D. thêm `!aov !game !lien !quan !mobile !arena` | 211 | 0 | 0 | 0 trong corpus |

Kiểm tay biến thể C: "SỐC: chồng bỏ vợ..." và "Phản ứng sốc khi xem" vẫn bị ẩn; kênh "Sóc AOV", "Sóc Game", "Sóc nâu ngoài vườn" không bị ẩn; kênh "Sóc TV" vẫn bị ẩn (mọi video của kênh tên Sóc ...). 
Giới hạn của số đo: corpus thiên về kết quả tìm kiếm và không có tiêu đề "sốc" nào, nên "bỏ sót drama thật" chỉ là 0 trên mẫu này, không chứng minh được B an toàn.
Đề xuất (cần the owner quyết; sửa list thì phải sửa filters.json, Presets.kt, preset-excl-test.js, baseline, rồi coordinator bump version): chọn C (giữ từ "sốc" trong tiêu đề, loại kênh game), vì "sốc" là chữ câu view phổ biến ở drama/phản ứng. B đơn giản hơn nhưng mất cả "sốc" thật. Cả hai đều không sửa được mọi kênh tên "Sóc ...": muốn vậy cần khớp riêng tiêu đề (tính năng mới, không đề xuất ở đây).

### Quét `=từ` trúng tên kênh mà tiêu đề không trúng (4 preset, 2038 thẻ)
14 mục whole-word có thẻ chỉ trúng nhờ tên kênh; 9 mục có từ gốc <= 5 ký tự. Số thẻ chỉ-kênh: study `=hoc ...` 15 (Cùng Học Lập Trình, Lớp Học Vật Lí...), code `=code ...` 11 (Bro Code, Code with fazi), code `=dev` 8 (Ông Dev, Dev Gaming), study `=math` 8 (Andy Math), games `=game ...` 8 (Trải Nghiệm Game, SA Game), code `=coding !morse` 5, drama `=drama` 5 (Ổ Drama, k-Drama with siki), drama `=soc ...` 5 (Sóc AOV), games `=games` 4 (Neko Games), games `=fifa ...` 3 (FIFA), drama `=reaction !=time` 2 (JayGray Reaction), code `=programmer` 1, `=programmers` 1, study `=lessons` 1.
Phần lớn là hành vi mong muốn (kênh tên "Code", "Math", "Game" thì cả kênh thuộc chủ đề). Đáng nghi theo cảm tính chỉ: `=soc`, `=fifa` (đã nêu ở mục I), `=dev` ("Dev Gaming" thuộc games, "Ông Dev" chưa rõ), `=drama` với kênh "Drama essence" (video không chắc là drama).

### K2. Recall thật hơn cho `=soc`: 40 tiêu đề TỔNG HỢP (không phải corpus thật)
Corpus thật không có tiêu đề nào chứa từ "soc"/"sốc" nguyên từ (đã grep), nên tôi viết tay 40 tiêu đề kiểu YouTube VN: 20 drama có "sốc" (nên ẩn) và 20 không liên quan (sóc con vật, sốc nhiệt/phản vệ/điện, SOC analyst, SoC chip, Sóc Trăng, Sóc Sơn). Đây là dữ liệu tổng hợp do tôi viết, chỉ so sánh các biến thể, không phải tỷ lệ thật. Chạy: node tests/dom-regression/soc-entry-recall-test.cjs.

| Biến thể | Drama bị ẩn bởi mục /20 | Drama bị ẩn bởi cả preset /20 | Không liên quan bị ẩn bởi mục /20 |
|---|---|---|---|
| A. hiện tại | 17 | 17 | 11 |
| B. bỏ `=soc` | 0 | 2 | 0 |
| C. +`!aov !game` | 17 | 17 | 11 |
| D. +`!aov !game !lien !quan !mobile !arena` | 17 | 17 | 11 |

Kết luận từ số tổng hợp:
1. B làm mất gần hết recall: 17 -> 2 trên cả preset (các preset khác chỉ cứu 2). Không nên chọn B.
2. C và D bằng A trên bộ này (chúng chỉ sửa kênh game, bộ tổng hợp không có kênh game). C vẫn đúng cho Sóc AOV (mục K).
3. Vấn đề lớn hơn là tiêu đề, không phải kênh: mục hiện tại ẩn 11/20 tiêu đề không liên quan: sóc con vật ("nuôi sóc cảnh", "sóc chuột", "Cho sóc ăn"), "Sóc Sơn", "SOC analyst", "SoC", "sốc phản vệ", "sốc điện". Nó chỉ chừa lại được "sóc nâu", "sốc nhiệt", "sóc bay", "Sóc Trăng" nhờ các `!=` sẵn có. Ngoài corpus, tức là trên phone thật, `=soc` là mục over-match nhiều nhất của preset drama theo bộ này.
4. Mục BỎ SÓT 3/20 drama vì `!=nang`: "sốc nặng" (rất phổ biến) bị loại do "nặng" gấp thành "nang" (tìm không phân biệt dấu). `!=nang` chắc chỉ nhằm "nắng" (sốc nắng). Không tách được "nặng" và "nắng" khi không phân biệt dấu.
Đề xuất (the owner quyết): giữ C cho Sóc AOV; thêm loại `!phan ve !dien !analyst !chuot !canh !son` (vi: phản vệ, điện, sóc chuột, sóc cảnh, Sóc Sơn) để cắt 6-7/11 over-match; thay `!=nang` bằng `!sốc nắng` kiểu cụm nếu thêm được chế độ khớp đúng dấu (mục J), nếu không thì chấp nhận mất "sốc nặng" hoặc bỏ `!=nang`. Mọi thay đổi list đều đi kèm filters.json, Presets.kt, preset-excl-test.js, baseline, version bump bởi coordinator. Chưa thử các loại trừ đề xuất này, chỉ là đề xuất.

### K3. Đánh giá loại trừ đề xuất cho `=soc` (chỉ đề xuất, không đổi filters.json)
Script: tests/dom-regression/soc-exclusions-eval-test.cjs (node, không phải phone). Dữ liệu: 40 tiêu đề TỔNG HỢP của K2 + 4 tiêu đề "sốc nắng" TỔNG HỢP + corpus thật 2038 thẻ. Cột 4 là thẻ corpus thật chỉ trúng nhờ mục soc.

| Biến thể | Drama còn bị ẩn /20 | Không liên quan bị ẩn nhầm /20 | "sốc nắng" bị ẩn /4 | Thẻ corpus thật qua mục soc |
|---|---|---|---|---|
| A hiện tại | 17 | 11 | 0 | 5 (Sóc AOV) |
| C `!aov !game` | 17 | 11 | 0 | 0 |
| C + `!phan ve !dien !analyst !chuot !canh !son` (đề xuất gốc, khớp chuỗi con) | 14 | 4 | 0 | 0 |
| C + `!phan ve !soc dien !=analyst !soc chuot !soc canh !=son !=snapdragon !=chip` (cụm/nguyên từ) | 17 | 4 | 0 | 0 |
| bản cụm ở trên, BỎ `!=nang` | 20 | 4 | 4 | 0 |
| bản gốc, bỏ `!=nang` | 17 | 4 | 3 | 0 |
| bản gốc, `!=nang` -> `!=nang nong` | 17 | 4 | 2 | 0 |

Đọc số:
1. Đề xuất gốc dùng `!dien !son !canh` kiểu chuỗi con làm mất thêm 3 drama thật ("diễn viên", "điện thoại", "Đời Sống"... vì "son" nằm trong "song"). Không dùng. Bản cụm/nguyên từ cắt false hide 11 -> 4 mà không mất drama nào so với C.
2. Còn 4 nhầm: 3 tiêu đề con sóc ("Đảo sóc Nhật Bản", "Cho sóc ăn", "Sóc chạy bánh xe") và "cài SoC mạch điện tử". Muốn loại cần thêm từ theo từng tiêu đề, không có quy luật chung; đề nghị chấp nhận.
3. `!=nang`: giữ thì mất 3/20 drama ("sốc nặng"), bỏ thì 4/4 "sốc nắng" bị ẩn (drama 20/20). `!=nang nong` thử cho 2/4 sốc nắng bị ẩn, mất 0 vs 17 drama, không tốt hơn bỏ hẳn nhiều. Do tìm không phân biệt dấu nên không thể có cả hai; đây là lựa chọn của the owner: "sốc nặng" (drama phổ biến) hay "sốc nắng" (y tế, ít gặp hơn trong drama preset). Tôi nghiêng về bỏ `!=nang`, nhưng đó là phán đoán, chưa có tỷ lệ thật.
Đề xuất cuối (the owner quyết): `=soc !=trang !=cham !=nau !=bay !=nhiet !aov !game !phan ve !soc dien !=analyst !soc chuot !soc canh !=son !=snapdragon !=chip` (đã bỏ `!=nang`). Chưa chạy trên phone/Kotlin. Mọi đổi list: filters.json, Presets.kt, preset-excl-test.js, baseline, version bump bởi coordinator.

### K4. Audit chuỗi con của 3 preset còn lại (code, study, games). Chỉ đề xuất, không đổi filters.json
Script: tests/dom-regression/preset-substring-audit-test.cjs (node, không phải phone). Dữ liệu: corpus thật 2038 thẻ + 57 tiêu đề TỔNG HỢP do tôi viết (30 nên ẩn, 27 nên giữ; nhãn là phán đoán của tôi, không phải ground truth). Có 166 mục (head thường + từng `!` kiểu chuỗi con); 156 mục không có nghi vấn nào trên corpus.
Phạm vi "plain <=4 ký tự": chỉ có `pubg` (không có lỗi trên corpus). Mục ngắn nguy hiểm thực sự là `on thi` (5 ký tự), nên đưa vào bảng.

Bảng mục tệ nhất (số corpus = thẻ trúng chuỗi con mà bản nguyên-từ không trúng; "đúng" = tôi đọc tiêu đề và thấy trúng đúng nghĩa):
| # | preset | mục | bằng chứng | kết luận |
|---|---|---|---|---|
| 1 | study | `on thi` | corpus 15 thẻ, 3 sai: "Skeleton Thí Nghiệm" (skele**ton thi**), "Món Thịt Chưng Tôm", và tiêu đề tiếng Anh "technique **on this** pass". Tổng hợp: "món thịt kho", "Con thiên nga", "Sơn Thị Hoa" đều ẩn nhầm | SAI thật. Sửa: `=on thi` (corpus 15->12, ba thẻ mất đều là sai; tổng hợp ẩn nhầm 4->0, ôn thi thật vẫn trúng) |
| 2 | study | `hoc toan` | corpus 1 thẻ, sai: ghép qua ranh giới "#toanhoc" + " toan thu vi" | SAI thật (1 thẻ). Sửa: `=hoc toan` (1->0). Không sửa được "giáo dục học toàn diện" vì "toàn" gấp thành "toan" |
| 3 | code | `algorithm` | corpus 30 thẻ trúng chuỗi con (phần lớn là "algorithms" số nhiều, ĐÚNG); sai theo nghĩa: "Instagram algorithm", "Algorithmic trading" (tổng hợp) | Không sửa bằng nguyên-từ (mất "algorithms"); đây là nghĩa khác, không phải lỗi chuỗi con |
| 4 | games | `gaming` | corpus 6 thẻ trúng chuỗi con (tên kênh dạng "...Gaming"), phần lớn đúng; đã nêu ở mục I (DSR GAMING) | giữ, đã ghi nhận |
| 5 | study | `lecture` | corpus 4 chuỗi con ("lectures", kênh), đúng | giữ |
| 6 | games | `genshin` | 3 chuỗi con ("#genshinimpact"), đúng | giữ |
| 7 | study | `physics` | 2 ("astrophysics" ở MIT), tạm chấp nhận | giữ |
| 8 | code | `programming`, `algorithms`, `python !...` | mỗi mục 1 thẻ chuỗi con ("cppprogramming" đúng; "A New Beginning | Minecraft" trúng `python` qua tên kênh/hashtag, đáng nghi 1 thẻ) | giữ |
| 9 | games | `walkthrough !apartment !house !home !room !tour !hotel !code` | `!house`/`!home`/`!room`/`!code` là chuỗi con: "Lighthouse", "Homeworld", "Backrooms", "codex"/"decoded" bị loại. Entry riêng ẩn nên-ẩn 1->6 trên bộ tổng hợp khi đổi sang `!=house !=home !=room !=code` | SAI thật theo tổng hợp. Sửa: đổi `!x` thành `!=x` |
| 10 | code | `=code !conduct !dress !promo ...` | `!dress` loại "address", `!promo` loại "Promoting". Entry riêng 2->4 trên bộ tổng hợp khi đổi `!=dress !=promo` | SAI thật theo tổng hợp. Sửa: `!=dress !=promo` (các `!` còn lại: 0 thay đổi) |
| 11 | games | `=fifa !world !cup !wc` | `!world` loại "Worldwide". Entry riêng 1->2 khi `!=world` | sửa: `!=world` |
| 12 | code | `=react !cua` | `!cua` loại mọi tiêu đề có "của" ("Học React của Khoa Phạm"). Đổi sang `!=cua` KHÔNG sửa (vẫn là từ nguyên) | không sửa được bằng nguyên-từ; cần chọn cụm khác (ví dụ `!phan ung cua`). Corpus: 68 thẻ trúng mục này |
| 13 | code | `android !phone !dien thoai !review` | "phone book", "điện thoại" và "code review" bị loại; nguyên-từ không đổi gì | không sửa được bằng nguyên-từ; đây là lựa chọn loại trừ (mục dành cho review điện thoại) |
| 14 | code | `unreal engine !trailer` | "trailer scene sequencer" bị loại; nguyên-từ không đổi gì | như trên |
| 15 | code | `=coding !morse`, `=java !minecraft ...`, `software !vlog`, `=hoc !vlog ...` | không thấy lỗi chuỗi con trên corpus/tổng hợp | giữ |

Đo trước/sau khi áp dụng đề xuất "targeted" (`on thi`->`=on thi`, `hoc toan`->`=hoc toan`, và `!cua !code !home !house !room !world !dress !promo !phone !review !trailer` -> `!=x`):
- 57 tiêu đề tổng hợp, cả 3 preset: nên-ẩn đã ẩn 27/30 -> 30/30 (3 tiêu đề không còn bị loại nhầm: "address", "Promoting", "Worldwide"); nên-giữ bị ẩn 9/27 -> 5/27 (hết "món thịt" x2, "thiên nga", "Sơn Thị Hoa").
- corpus 2038: preset hit 1009 -> 1005; 4 thẻ không còn bị ẩn, cả 4 là false hide đã xác định ở mục 1 và 2; 0 thẻ mới bị ẩn.
- Đổi toàn bộ `!x` thành `!=x` (bản "blanket") cho kết quả giống targeted trên cả hai bộ dữ liệu.
- Còn 5 tiêu đề nên-giữ vẫn bị ẩn: Instagram algorithm, Algorithmic trading, "học toàn diện", và hai tiêu đề lấy ở mục khác (Minecraft Java edition, "Learning English") do các mục khác; không phải lỗi chuỗi con.
Giới hạn: bộ 57 là do tôi viết, nên số "27->30" chứng minh cơ chế, không phải tỷ lệ thật; nhãn là phán đoán. Đề xuất cần the owner quyết; sửa list thì phải sửa filters.json, Presets.kt, preset-excl-test.js, baseline, version bump bởi coordinator.

## Giới hạn chủ đề (Add topic ở 100)

Từ docs/ADD_TOPIC_SILENT_LIMIT.md. Có hai cách sửa chạm im lặng không cần chuỗi mới (ẩn các hàng ở 100, hoặc một hàng không bấm được hiện "100"). Đây là các dòng chữ làm cho rõ hơn. Chưa đổi gì.

| chỗ | hiện tại | đề xuất | lý do |
Đã đối chiếu và ĐÚNG (có bằng chứng):
- `filters_reset_done` "Filters reset" / "Đã đặt lại danh sách lọc", `reset_filters`, `filters_updated`: thao tác này xóa danh sách đã tải và quay về danh sách đóng gói (docs/GUIDE.md dòng 50, `resetKeepingCopy` trong FilterList.kt), nên "danh sách lọc" đúng, và khớp `filters_title` "Danh sách lọc". "Bộ lọc" chỉ dùng cho dịch vụ (`alert_stopped_title`, `notif_channel_*`, `attn_*`): nhất quán.
- `setup_b3`: VI thêm "về VPN trên máy"; không sai nghĩa. `Chạm OK` đúng thuật ngữ.
- `setup_b4`, `setup_allow_unrestricted`, `alert_lockdown_*`, `alert_ipv6_*`, `cert_remove`, `cert_admin_hint`, `cert_cromite_hint` (nghĩa; phần dấu ” đã ở đề xuất riêng), `topic_syntax_hint`: đúng nghĩa. `^` ở topic_syntax_hint VI nói "tiêu đề hoặc tên kênh": khớp bảng docs/GUIDE.vi.md dòng 60 (ô từ khóa); chỉ mục kênh bỏ `^` (README dòng 155), không liên quan chuỗi này.
- Chuỗi lỗi chủ đề và từ khóa (`kw_warn_glued_bang`, `kw_warn_exclusion_only`, `kw_warn_double_marker`, `kw_truncated`, `topic_on_disabled`, `topic_deleted`): không đổi so với z15, đọc lại thấy đúng nghĩa; "ngoại lệ" dùng nhất quán cho "exclusion" trong các `kw_warn_*`.
- Thiếu `#one` trong VI (`home_cert_expiring`, `attn_cert_expiring`, `status_n_more`, `status_ech`): đúng, tiếng Việt chỉ có `other`.

Sai nghĩa có bằng chứng (1):
| # | Khóa | EN | VI hiện tại | Vấn đề | Đề xuất |
|---|---|---|---|---|---|
| 1 | `attn_data_saver` | Data Saver may block YTFocus. | Trình tiết kiệm dữ liệu chặn YTFocus. | Mất "may": VI khẳng định chặn. docs/GUIDE.md / docs/GUIDE.vi.md dòng 120 nói "có thể chặn", và `attn_battery` cùng cặp dùng "có thể dừng". | Trình tiết kiệm dữ liệu có thể chặn YTFocus. |

Lệch nhẹ (liệt kê để the owner chọn; chưa coi là sai):
| # | Khóa | Vấn đề | Đề xuất |
|---|---|---|---|
| Chủ đề, dưới hàng Thêm khi đủ 100 | chạm không có gì | "Giới hạn là 100 chủ đề." (chỉ với phương án 2, hoặc kèm phương án 1) | Phương án 1 ẩn hàng và không nói gì; dòng này giải thích lý do. |
| Chủ đề, Mẫu có sẵn khi đủ 100 | chạm không có gì (kho từ chối) | cùng dòng, hoặc ẩn mục | Chưa có trong danh sách trước; chạm mẫu cũng im lặng. |
## AH. Bảy chuỗi dài chưa có trong mô hình đo (đo ở chữ 1.3 và 2.0, màn 320 và 360 dp; chỉ đo, chưa đổi chuỗi nào)

Công cụ: tools/vi-eleven-strings-wrap.py (ước lượng bằng Pillow, đọc từ mã, chưa chạy trên máy). Cả bảy chuỗi là Label với lines = Int.MAX_VALUE, nên ứng dụng không cắt chữ nào, chỉ cao thêm.

- topic_syntax_hint 21 dòng ở 320 dp, chữ 2.0 (EN 22). keywords_help 9 dòng. home_private_dns_strict, home_no_pages_warn 7 dòng, home_canary 6, status_doh_hint 8, cert_cromite_hint 12 (EN 11).
- Không có dòng nào dài hơn EN quá 1 dòng ở 320 dp. Ở 360 dp, chữ 2.0: keywords_help và cert_cromite_hint có dòng cuối chỉ một từ ngắn ("đó.", "mật.").
- cert_cromite_hint ở 320 dp, chữ 2.0: “allow-user-certificates” rộng hơn cột 288 dp nên bị ngắt giữa từ (công cụ chưa mô phỏng ngắt sau dấu gạch nối của Compose, nên con số 12 dòng có thể sai 1). Đây là nơi QA thấy dấu ” rơi xuống đầu dòng.
- alert_* là thông báo hệ thống, không nằm trong bảng này.
## AI. Thông báo hệ thống alert_*: bị cắt ở dạng thu gọn? (chỉ liệt kê, đọc từ mã, chưa chạy máy)

Mã: WatchdogRestart.post đặt setContentText và, vì alertNeedsBig(text) đúng với mọi chữ không rỗng, thêm BigTextStyle. Thu gọn: Android chỉ cho 1 dòng và thêm dấu ba chấm. Mở rộng: hiện cả chữ. Công cụ: tools/vi-notification-lines.py (ước lượng, cột chữ giả định 264 dp ở màn 320 dp vì cột do hệ thống quyết, không nằm trong mã ứng dụng).

- Cả 8 chuỗi (alert_stopped_text, alert_noalarm_text, alert_lockdown_text, alert_browser_text, alert_ipv6_text, alert_consent_text, ca_failed, home_cert_paused) bị cắt ở dạng thu gọn, ở mọi cỡ chữ 1.0, 1.3, 2.0, cả VI lẫn EN.
- Dòng thu gọn thấy được (VI, 320 dp, chữ 1.0): "VPN đã dừng nên YouTube không còn", "YTFocus không đặt được hẹn giờ khởi", "YTFocus không bật được và Android", "YTFocus cần Chrome hoặc Cromite", "Mạng này chỉ có IPv6 nên YouTube có", "Android đã đặt lại quyền VPN. Chạm để". Ở chữ 2.0 chỉ còn 2 đến 4 từ ("YTFocus cần", "Mạng này chỉ có").
- Phần đọc được khi thu gọn luôn có đủ sự việc chính ở tiêu đề (alert_*_title) cộng đầu câu; phần "Chạm để ..." (hành động) nằm cuối nên mất khi thu gọn. Muốn xem phải mở rộng (vuốt xuống).
- Mở rộng (BigText), VI 320 dp: 2 đến 4 dòng ở 1.0, 4 đến 5 ở 1.3, 6 đến 7 ở 2.0 (alert_noalarm_text, alert_lockdown_text dài nhất, 7 dòng). Giới hạn dòng của BigText do hệ thống quyết, chưa kiểm được; 7 dòng có thể bị cắt trên máy chật.
- Không đề xuất đổi chữ ở đây (quyết định của the owner).


## Đặt lại danh sách lọc và Hoàn tác: hai chỗ im lặng

Từ docs/SETTINGS_TAIL_AUDIT.md. Chưa đổi gì.

| chỗ | hiện tại | đề xuất | lý do |
|---|---|---|---|
| Trang Ngôn ngữ, Đặt lại danh sách lọc khi không xóa được thư mục lưu | chạm không thấy gì (danh sách đang dùng giữ nguyên) | "Không đặt lại được danh sách lọc." | Hàng "Filters reset" không còn hiện, nên chạm là im lặng. |
| Trang Ngôn ngữ, Hoàn tác khi bản sao đã mất (hệ thống dọn thư mục tạm sau khi đóng ứng dụng) | hàng Hoàn tác đóng lại, không khôi phục gì | "Không hoàn tác được. Danh sách lọc sẽ tải lại." | Cũng im lặng. |
## AJ. Bốn chuỗi VI dài hơn EN quá 40% (ViTerminologyTest đỏ thật; chỉ đề xuất, chưa đổi chuỗi nào)

Hai test: narrowRowsStayWithinThirtyPercentOfEnglish (hàng hẹp: VI trên 24 ký tự không được dài hơn EN quá 30%) và viNeverMoreThan40PercentLongerThanEn (VI trên 20 ký tự không được dài hơn EN quá 40%). Đỏ vì chuỗi mới trong bản này, không phải do tài liệu. Số trong ngoặc là ký tự VI / EN.

| Khóa | VI hiện tại | EN | Đề xuất (ký tự) | Ghi chú |
|---|---|---|---|---|
| reset_filters | Đặt lại danh sách lọc (21/13) | Reset filters | Đặt lại danh sách (17) | Giữ "danh sách lọc" ở tiêu đề Danh sách lọc (filterVersusFilterList); hàng này nằm ngay dưới tiêu đề |
| filters_reset_done | Đã đặt lại danh sách lọc (24/13) | Filters reset | Đã đặt lại danh sách (20) hoặc Đã đặt lại (10) | Chữ đọc to (live region) |
| filters_updated | Đã cập nhật danh sách lọc (25/15) | Filters updated | Đã cập nhật danh sách (21) | Chữ đọc to |
| setup_b3 | Android hỏi một lần về VPN trên máy. Chạm OK. (45/26) | Android asks once. Tap OK. | Android hỏi một lần. Chạm OK. (29) | Bản cũ (z15) là 29 ký tự; "về VPN trên máy" thêm 16 ký tự nên vượt 40% |

Tác động số dòng (mô hình hiệu chỉnh, 320 dp): ở chữ 2.0 bốn chuỗi này đều thành 2 dòng (setup_b3 thành 3). Với chữ đề xuất: reset_filters, filters_reset_done, filters_updated còn 1 dòng ở 2.0 theo mô hình; setup_b3 còn 2.

Quyết định của the owner: giữ danh sách lọc đầy đủ (test phải nới) hay rút ngắn như đề xuất. Chưa áp dụng gì.

## AJ2 - cập nhật số dòng của AJ bằng model đã sửa (chỉ số liệu, không đề xuất chữ mới)

Thay thế số dòng trong AJ khi model ngắt dòng đã sửa (không ngắt sau gạch nối trong từ, không ngắt trước ”, ngắt khẩn cấp khi từ rộng hơn cột). Khi merge giữ cả AJ và AJ2; số trong AJ2 là số mới. Tính bằng script, chưa chạy Gradle. Chuỗi hiện tại, 15 sp.

| Khóa | 320 dp / 1.3 | 360 dp / 1.3 | 320 dp / 2.0 | 360 dp / 2.0 |
|---|---|---|---|---|
| reset_filters | 1 | 1 | 2 | 1 |
| filters_reset_done | 1 | 1 | 2 | 2 |
| filters_updated | 2 | 1 | 2 | 2 |
| setup_b3 | 2 | 2 | 3 | 2 |

Số dòng của 4 chuỗi này không đổi so với model cũ. Model mới chỉ đổi 3 hàng, đều ở 360 dp / 1.3: cert_cromite_hint (vi), cert_install_failed (vi), status_doh_hint (vi); cờ QUOTE biến mất ở cả 3.

### cert_cromite_hint: nguyên nhân thật của ” mồ côi ở 2.0 / 320 dp

Từ “allow-user-certificates” (kèm ”) rộng hơn cột 287 dp khoảng 1 dp (0,4%), nên bộ ngắt dòng cắt khẩn cấp trước ký tự cuối và ” rơi xuống đầu dòng 4. U+2060 và NBSP không sửa được. Bỏ cặp dấu ngoặc kép thì còn dư khoảng 11 dp. Ở 1.3 / 320, 1.3 / 360 và 2.0 / 360 chuỗi này ngắt đúng. Số đo này nhạy: sai 0,5% là kết quả đảo. Quyết định (bỏ dấu ngoặc hoặc giữ) thuộc về the owner.
## AL. Rà chính tả, dấu thanh, dấu câu, giọng và thuật ngữ của 181 chuỗi + 9 plurals VI (chỉ liệt kê và đề xuất, chưa đổi chuỗi nào; sửa chuỗi là quyết định của the owner)

Đọc toàn bộ values-vi/strings.xml. Tools/vi-diacritics-audit.py không báo lỗi dấu thanh, và đọc tay không thấy lỗi chính tả hay dấu thanh sai trong 190 mục. Dấu ngoặc kép: tất cả chuỗi VI dùng “ ” cong, không có " hay ' thẳng. Phần dưới là các chỗ không nhất quán. Test tools/vi-spelling-tone-test.js khóa danh sách hiện tại (tools/vi-spelling-tone.pin), đỏ khi có chỗ mới hoặc khi một chỗ đã được sửa (lúc đó cập nhật pin và mục này).

| # | Khóa | Vấn đề | Đề xuất (chờ the owner) |
|---|---|---|---|
| 1 | status_doh_hint | Còn chữ Anh “Automatic”; home_private_dns_strict cùng ý dùng “Tự động” | “…hoặc chọn “Tự động”.” Nếu nhãn thật trong Chrome/Cromite tiếng Việt khác, dùng nhãn đó (chưa kiểm trên máy) |
| 2 | cert_install_failed | Còn chữ Anh “Install from device storage”; ca_steps_honor (Honor) dùng nhãn VI “Cài đặt từ bộ nhớ” | Dùng nhãn VI của Samsung (có thể “Cài đặt từ bộ nhớ thiết bị”, chưa kiểm trên máy). Nếu muốn giữ nhãn Anh vì Samsung hiện nhãn Anh, ghi rõ lý do |
| 3 | cert_cromite_hint | “allow-user-certificates”, “chrome://flags”, “user certificate” là nhãn Anh thật của Cromite. Giữ nguyên là hợp lý | Không đổi. Quyết định dấu ngoặc: xem AJ2 |
| 4 | t_hideChat | “chat trực tiếp” còn blocks_group_comments dùng “trò chuyện” | “Ẩn trò chuyện trực tiếp” (dài hơn 4 ký tự; kiểm độ dài ở 320 dp trước) hoặc đổi nhóm thành “Bình luận và chat” |
| 5 | attn_proxy | Không có dấu chấm cuối, trong khi mọi chuỗi attn_* khác có | Thêm “.” cuối |
| 6 | t_ignored_reason | Không có dấu chấm cuối (cạnh t_redirectNote có) | Thêm “.” cuối |
| 7 | vpn_denied, vpn_failed | Câu thông báo không có dấu chấm cuối, trong khi vpn_cert_needed, vpn_on_idle cũng không (là nhãn trạng thái) | Quyết định chung: nhãn trạng thái ngắn không chấm, câu có chủ vị thì có chấm. Nếu theo đó: thêm “.” cho hai chuỗi này |
| 8 | Xưng hô | “bạn” chỉ ở 4 chỗ (cert_body, setup_b1, home_cert_expiring, home_notifications_off); 150+ chuỗi còn lại không xưng hô | Giữ: không xưng hô là mặc định, “bạn” chỉ khi cần chủ ngữ. Nếu muốn thống nhất hơn thì bỏ “bạn” ở cert_body (“Chỉ lưu trên máy.”) |
| 9 | “Hãy” | 9 chuỗi dùng “Hãy”, các lời nhắc khác dùng động từ trần (“Chạm để…”, “Thử lại”) | Giữ “Hãy” cho lời khuyên dài, động từ trần cho nút/nhãn. Không cần sửa |
| 10 | notif_channel_info_desc | “tự bật lại đang tắt” đọc khó | “Nhắc việc như bật lại YTFocus, tự bật lại không hoạt động hoặc mạng không có IPv4.” (đối chiếu EN: auto-restart being off) |
| 11 | Đường dẫn cài đặt | setup_cert_steps, setup_cert_steps_14, ca_steps_honor nối bằng dấu phẩy; cert_remove nối bằng “, rồi” | cert_remove đổi sang dấu phẩy cho cùng kiểu, hoặc đổi cả hai nhóm sang “>” |
| 12 | “Cài đặt” và “cài đặt” | “Cài đặt chứng chỉ” là nhãn (Install a certificate) nhưng cũng giống động từ “cài đặt”; nút của app dùng “Cài chứng chỉ” | Giữ vì là nhãn của Android; không đề xuất đổi |
| 13 | “dừng” và “tắt” | vpn_stopped “đang tắt”, alert_stopped “đã dừng”, nút “Dừng”, stop_filter “Tắt bộ lọc” | Có thể cố ý (dừng bất thường và tắt chủ động). Chỉ ghi nhận |
| 14 | Plurals | vi chỉ có nhóm “other”; 5 plurals có thêm “one” giống hệt “other” (topic_n_keywords, topic_n_channels, home_pages_filtered, minutes_ago, status_json_skipped). Lint có thể báo UnusedQuantity (cảnh báo) | Bỏ mục “one” nếu muốn sạch lint; chưa chạy lint nên chưa xác nhận |
| 15 | %d và %1$d | 5 plurals dùng %d (attn_cert_expiring, minutes_ago, status_ech, status_n_more, topic_n_*), phần còn lại dùng %1$d | Chỉ ghi nhận, không gây lỗi |
| 16 | topic_hint | “giữ video khớp bất kỳ chủ đề nào” trong khi người dùng đang ở trong một chủ đề: đúng nghĩa EN (“any topic”) nhưng dễ đọc nhầm | Có thể “…khớp bất kỳ chủ đề đang bật nào”; hỏi the owner ý gốc |
| 17 | Thuật ngữ Anh | “topic” không xuất hiện trong chuỗi VI (luôn “chủ đề”). Không còn “app”, “filter”, “settings” trong chuỗi VI. Còn Shorts, Mix, Game, Drama, câu view, VPN, DNS, IPv4, ECH, proxy, Wi-Fi, Chrome, Cromite, Canary, Beta, Dev | Giữ. Chỉ “Game” (preset_games) có thể là “Trò chơi”, nhưng ngắn hơn và quen với người dùng, nên chỉ ghi nhận |

## AM. Rà chính tả, viết hoa, dấu câu và thuật ngữ của 181 chuỗi + 9 plurals EN (chỉ liệt kê và đề xuất, chưa đổi chuỗi nào; sửa chuỗi là quyết định của the owner)

Đọc toàn bộ values/strings.xml. Không thấy lỗi chính tả. Viết hoa: tất cả nhãn theo kiểu chữ hoa đầu câu (sentence case), chữ hoa giữa nhãn chỉ ở tên riêng (YouTube, Shorts, Mixes, Explore and Trending, More from YouTube, Subscriptions, Subscribe, Chrome, Cromite, Android, Unrestricted). Không có chữ “cert” viết tắt trong chuỗi EN: luôn “certificate”. Không có dấu phẩy Oxford nào cần quyết (không có danh sách 3 mục nối bằng “and”). Test tools/en-spelling-tone-test.js khóa danh sách hiện tại (tools/en-spelling-tone.pin), đỏ khi có chỗ mới hoặc khi một chỗ đã được sửa (lúc đó cập nhật pin và mục này).

| # | Khóa | Vấn đề | Đề xuất (chờ the owner) |
|---|---|---|---|
| 1 | t_showOnChannels, topic_mode_show, preset_only_show, topics_only | Ba kiểu: “Show-only on channel pages”, “Show only”, “Only show: %1$s”, “Only: %1$d” | Thống nhất “Show only”: “Show only on channel pages”, “Show only: %1$s”, “Show only: %1$d”. Ghi chú: VI đã dùng “Chỉ hiện” cho cả bốn, nên đổi EN là khớp VI hơn. Kiểm độ dài ở 320 dp |
| 2 | start_filter, stop_filter, setup_t3, setup_start, stop_in_vpn_settings, topic_on_named | Thứ tự “Turn filter on” và “Turn on the filter” lẫn nhau | Chọn một: “Turn on filter”/“Turn off filter”, hoặc giữ “Turn filter on” cho nút và “Turn on the filter” cho tiêu đề bước (đang cố ý?) |
| 3 | t_disableAutoplay, t_disableAnnotations | “Disable” trong khi mọi chỗ khác dùng “Turn off” | “Turn off autoplay”, “Turn off annotations” (kiểm 320 dp) |
| 4 | cert_install, cert_install_settings, setup_t2 | “Install certificate” (nút), “Install the certificate” (tiêu đề bước), trong khi nhãn Android là “Install a certificate” | Giữ: nhãn Android phải đúng nguyên văn; nút và tiêu đề có thể khác nhau. Chỉ ghi nhận |
| 5 | cert_body, cert_install_failed, vpn_failed | “phone” (cert_body) và “device” (vpn_failed; “device storage” là nhãn Samsung) | cert_body “Stays on your device.” hoặc vpn_failed “…on this phone”. Chọn một |
| 6 | attn_proxy, t_ignored_reason, vpn_denied, vpn_failed | Câu thông báo không có dấu chấm cuối (mọi chuỗi attn_* khác có) | Thêm “.” cuối attn_proxy và t_ignored_reason. vpn_denied, vpn_failed: theo quy ước nhãn trạng thái (không chấm) hoặc thêm chấm |
| 7 | status_json_skipped, topic_on_disabled | Nhãn không chấm, nhưng gần đó có câu có chấm | Giữ nếu quy ước nhãn trạng thái không chấm; ghi rõ quy ước |
| 8 | cert_title, setup_cert | Hai chuỗi giống hệt “Certificate” | Không sửa, hai màn khác nhau |
| 9 | retry_action, vpn_try_again | Hai chuỗi giống hệt “Try again” | Không sửa; chỉ gộp nếu cần |
| 10 | status_n_more | “%d more” giống nhau ở “one” và “other” | Đúng ngữ pháp (more không đổi), giữ |
| 11 | setup_cert_steps, setup_cert_steps_14, cert_remove, ca_steps_honor | “Encryption & credentials”, “Security & privacy” (dấu &) so với “Encryption and credentials” (Honor) | Đó là nhãn từng hãng; giữ nguyên văn từng máy. Chỉ ghi nhận |
| 12 | browser_missing | “Chrome (stable, Beta, Dev, Canary)”: “stable” viết thường, các kênh khác viết hoa | “Stable” hoặc “regular”: VI dùng “bản thường”, nên “regular” khớp VI hơn |
| 13 | home_pages_filtered | “since start” thiếu mạo từ; “Last one %2$s.” cụt | “since it started”; “Latest: %2$s.” (kiểm EN-VI, VI là “Trang gần nhất”) |
| 14 | Dấu ngoặc kép | EN dùng " thẳng (\" trong XML), VI dùng “ ” cong. Có cả “won\'t” thẳng | Giữ, vì test dấu ngoặc đã khóa cách này. Nếu muốn cong cả EN thì phải đổi test strings-quotes và các doc EN |
| 15 | “filter” / “filters” / “Filter list” | “Filter” (dịch vụ: vpn_running), “Filters” (các mục trong danh sách: reset_filters, filters_updated), “Filter list” (filters_title). VI: bộ lọc và danh sách lọc | Nhất quán với VI. Chỉ ghi nhận. Nếu muốn rõ hơn: “Reset filter list”, “Filter list updated” (khớp VI “danh sách lọc” hơn) |

Không có “cert” viết tắt, “App” (blocks_group_app) khớp VI “Ứng dụng”. IPv4/IPv6 viết đúng.

## AN. So 181 chuỗi + 9 plurals VI của ứng dụng với bảng GLOSSARY.vi.md mới (chỉ đề xuất, chưa đổi chuỗi nào; sửa chuỗi là quyết định của the owner)

Cách làm: đọc cả values-vi/strings.xml (190 mục) cạnh values/strings.xml; quét bằng script các từ bị cấm trong bảng (bấm, nhấn, nhấp, click, app, watchdog, restart, running, stopped, reboot, kill, Home, Start, Stop, consent, revoke, alarm, lockdown, Airplane, wizard, store) ngoài phần trong dấu “ ” (nhãn của Android và của trình duyệt); chạy tools/terminology-test.js. Làm bằng script và đọc, chưa chạy máy, chưa mở Gradle.

Kết quả quét: 0 chỗ vi phạm. Không còn “bấm” trong strings (mọi chỗ là “Chạm”). Không có “app”, “watchdog”, “restart”, “running”, “stopped”, “kill”, “revoke”, “consent”, “alarm” hay “lockdown” trong chữ của ứng dụng. terminology-test: xanh.

| # | Khóa | Hiện tại | Đề xuất | Lý do |
|---|---|---|---|---|
| 1 | notif_channel_info_desc | Nhắc việc như bật lại YTFocus, tự bật lại đang tắt hay mạng không có IPv4. | Nhắc việc như bật lại YTFocus, việc tự bật lại đang tắt hay mạng không có IPv4. | EN “auto-restart being off”. “tự bật lại đang tắt” thiếu danh từ, đọc như hai việc rời nhau. “việc tự bật lại” khớp tiêu đề alert_noalarm_title (“Không tự bật lại”) và giữ đúng từ “tự bật lại” của glossary (Alarm, Restart). |
| 2 | alert_lockdown_text | YTFocus không bật được và Android chặn kết nối khi không có VPN. Chạm để mở cài đặt VPN và tắt mục chặn. | YTFocus không bật được và Android chặn kết nối khi không có VPN. Chạm để mở cài đặt VPN và tắt “Chặn các đường kết nối không qua VPN”. | “mục chặn” không nói tên công tắc, trong khi người đang mất mạng cần đúng tên để tìm. Nhãn đúng đã kiểm trên máy thật (Android 14 tiếng Việt, ảnh chụp, công tắc trong Cài đặt VPN, xám khi “VPN luôn bật” tắt): “Chặn các đường kết nối không qua VPN”. Đây KHÔNG phải “Chặn kết nối không dùng VPN” mà README và vài docs đang viết (xem mục sau). Cần đổi cả EN (“turn the block off” thành tên mục) cho khớp; kiểm giới hạn độ dài ViTerminologyTest sau khi đổi. |
| 3 | status_doh_hint | Nếu “Sử dụng DNS bảo mật” trong trình duyệt đặt nhà cung cấp tùy chỉnh, hãy tắt hoặc chọn “Automatic”. | Nếu “Sử dụng DNS bảo mật” trong trình duyệt đặt nhà cung cấp tùy chỉnh, hãy tắt hoặc chọn “Sử dụng nhà cung cấp dịch vụ hiện tại của bạn”. | Bản đề xuất đầu (đổi thành “Tự động”) SAI: Cromite 153 tiếng Việt trên máy thật (Cài đặt, “Sử dụng DNS bảo mật”, ảnh) không có nhãn “Tự động” hay “Automatic”. Lựa chọn 1 là “Sử dụng nhà cung cấp dịch vụ hiện tại của bạn” (phụ: “DNS bảo mật có thể không phải lúc nào cũng hoạt động”), lựa chọn 2 là “Chọn nhà cung cấp khác”. “Automatic” trong chuỗi hiện tại là nhãn của DNS riêng tư Android, không phải của trình duyệt. Chưa kiểm Chrome tiếng Việt (nhiều khả năng cùng nhãn vì cùng mã Chromium). Cần đổi cả EN: tài liệu công khai về Chrome tiếng Anh ghi nhãn này là “With your current service provider”, rig chưa đọc nhãn EN thật. ViTerminologyTest, ViWalkApplyTest (dòng 17) ghim câu VI hiện tại, nên đổi chuỗi phải RED trước. |

Không đổi, ghi lại để khỏi hỏi lại:
- Ứng dụng không dùng từ “bộ canh chừng”. Cái người dùng thấy là “Không tự bật lại” (alert_noalarm_title) và “hẹn giờ khởi động lại” (alert_noalarm_text), đúng hàng Alarm và Restart của glossary. “bộ canh chừng” là từ của tài liệu, không cần có trong chuỗi ứng dụng.
- Ứng dụng không có “Màn hình chính” (từ của tài liệu cho màn đầu của YTFocus). Chữ “Trang chủ” trong strings luôn là trang chủ của YouTube (t_redirectHomeToSubs, blocks_group_feed, t_ignored_reason), đúng hàng Home (YouTube). “Ẩn bảng tin” (t_hideHome) là “Hide home feed”, khớp phần giải nghĩa “có bảng tin”.
- setup_start “Bật” (nút của bước 3) không lệch hàng Start filter: tiêu đề cùng bước là setup_t3 “Bật bộ lọc”. start_filter “Bật bộ lọc” đúng glossary.
- notif_channel_running “YTFocus đang chạy” khác notif_title “YTFocus đang lọc YouTube”. Đó là hai chữ khác nhau (tên nhóm thông báo trong cài đặt Android và tiêu đề thông báo), và EN cũng khác nhau (“YTFocus running” và “YTFocus is filtering YouTube”). Giữ.
- Các nhãn Android và trình duyệt viết tiếng Anh trong dấu “ ” (allow-user-certificates, chrome://flags, Install from device storage trên Samsung) là chủ ý, đã rà ở mục AL.

Đề xuất cho glossary (tài liệu, Main quyết định, không phải chuỗi ứng dụng): thêm ba hàng để tài liệu dùng đúng chữ ứng dụng đang hiển thị.

| Tiếng Anh | Tiếng Việt | Nguồn |
|---|---|---|
| Network blocked (alert) | Mạng bị chặn | strings.xml (alert_lockdown_title) |
| Auto-restart | tự bật lại | strings.xml (alert_noalarm_title) |
| Subscriptions (YouTube) | Kênh đăng ký | strings.xml (t_hideSubscriptions) |

Cập nhật sau khi kiểm máy: #2 đã có nhãn thật (xem hàng #2). #3 đã có nhãn Cromite tiếng Việt thật và đề xuất cũ của #3 đã được thay (xem hàng #3). Cùng lỗi nhãn nằm trong docs/GUIDE.vi.md dòng 100 (“chọn Tự động”, dòng này nói về DNS bảo mật của trình duyệt) và docs/GUIDE.md dòng 100 (“choose Automatic”, EN, chưa kiểm nhãn EN). Dòng 40 và 82 (DNS riêng tư của Android: Tắt hoặc Tự động) là mục khác và không nằm trong lỗi này.

Hệ quả cho tài liệu (không nằm trong đề xuất chuỗi ứng dụng, chờ Main quyết): nhãn cũ “Chặn kết nối không dùng VPN” đang dùng trong docs/GUIDE.vi.md (4 chỗ), device-checks.vi.md, RELEASE_NOTES_1.0.vi.md, RELEASE_NOTES_1.39.vi.md (và tools/release-notes-gen.py), RC_CHECKLIST.vi.md, KNOWN_LIMITS.vi.md, hai hàng của GLOSSARY.vi.md, label-check.md, vi-walk.md, vi-doc-claims-audit.md, và được ghim trong nhiều test: Kotlin (ReadmeFaqTest, DocParityTest, ViWalkTest, ViReadmeHApplyTest, LabelApplyTest, DocViStringsTest, DocTermsTest, ViDeviceChecksDocTest) và tools (doc-sim.py, vi-doc-quotes.py, strings-quotes.py, readme-quotes-test.js, e-series-test.js). Đổi nhãn là một lượt sửa có RED trước, đồng thời ở docs, test và danh sách ngoại lệ.
