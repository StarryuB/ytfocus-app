# Terminology: standard English and Vietnamese terms

One English term, one Vietnamese term, used the same way in every string. The strings in `app/src/main/res/values/strings.xml` are the source and `values-vi/strings.xml` follows them. This table is read from those strings, it does not choose wording. Wording changes are decided by the owner, then this table follows.

How it is enforced: `node tools/terminology-test.js`. For every string (and plural item) that has the same key in both languages, if the English text contains the English term, the Vietnamese text must contain the Vietnamese term. A string that breaks this fails the test unless it is listed in `tools/terminology-exceptions.pin` with a reason. A listed exception that stops breaking the rule also fails, so the list cannot go stale.

Adding a string: use the terms below on both sides. For a new term that will come back, add a row here and a line in `TERMS` in the test, with a sample key. The Vietnamese explanations of each term are in `docs/GLOSSARY.vi.md`.

| English | Vietnamese | Sample key | Example (EN / VI) |
|---|---|---|---|
| filter | bộ lọc | vpn_running | "Filter is on" / "Bộ lọc đang bật" |
| filters, filter list | danh sách lọc | filters_title | "Filter list" / "Danh sách lọc" |
| topic | chủ đề | topics_title | "Topics" / "Chủ đề" |
| keyword | từ khóa | topic_keywords | "Keywords" / "Từ khóa" |
| channel | kênh | topic_channels | "Channels" / "Kênh" |
| certificate | chứng chỉ | cert_title | "Certificate" / "Chứng chỉ" |
| preset | mẫu có sẵn | topics_presets | "Presets" / "Mẫu có sẵn" |
| tap | chạm | setup_b3 | "Tap OK." / "Chạm OK." |
| app | ứng dụng | blocks_group_app | "App" / "Ứng dụng" |
| browser | trình duyệt | status_doh_hint | "in the browser" / "trong trình duyệt" |
| private DNS (Android) | DNS riêng tư | home_private_dns_strict | "Private DNS" / "DNS riêng tư" |
| secure DNS (browser) | DNS bảo mật | status_doh_blocked | "Secure DNS blocked" / "DNS bảo mật bị chặn" |
| undo | hoàn tác | topic_undo | "Undo" / "Hoàn tác" |
| hide | ẩn | t_hideShorts | "Hide Shorts" / "Ẩn Shorts" |
| show only | chỉ hiện | topic_mode_show | "Show only" / "Chỉ hiện" |
| settings | cài đặt | setup_open_settings | "Open settings" / "Mở cài đặt" |
| notification | thông báo | t_hideNotifications | "Hide notifications" / "Ẩn thông báo" |
| subscriptions (YouTube tab) | kênh đăng ký | t_hideSubscriptions | "Hide Subscriptions page" / "Ẩn trang Kênh đăng ký" |
| always-on VPN | VPN luôn bật | always_on_title | "Always-on VPN" / "VPN luôn bật" |
| battery | pin | setup_allow_unrestricted | "Open battery settings" / "Mở cài đặt pin" |
| comments | bình luận | t_hideComments | "Hide comments" / "Ẩn bình luận" |
| expire, expiry | hết hạn | cert_expires | "Expires" / "Hết hạn" |
| try again | thử lại | vpn_try_again | "Try again" / "Thử lại" |
| install | cài | cert_install | "Install certificate" / "Cài chứng chỉ" |
| network | mạng | alert_lockdown_title | "Network is blocked" / "Mạng bị chặn" |
| Downloads (folder) | Tải xuống | cert_export_failed | "to Downloads" / "vào Tải xuống" |
| Data Saver | trình tiết kiệm dữ liệu | attn_data_saver | "Data Saver may block YTFocus." / "Trình tiết kiệm dữ liệu có thể chặn YTFocus." |
| screen lock | khóa màn hình | ca_steps_honor | "set a screen lock first" / "đặt khóa màn hình trước" |

Known exceptions (in `tools/terminology-exceptions.pin`):

- `cert_body`, `setup_b2`: the English "filter" is a verb ("Lets YTFocus filter youtube.com"), Vietnamese uses the verb "lọc".
- `alert_ipv6_title`: "No IPv4 on this network" is "Không có IPv4" in Vietnamese; the body text uses "Mạng này".

Two pairs that look alike and are kept apart on purpose: "filter" (the whole service, bộ lọc) and "filter list" (the rules it uses, danh sách lọc); "private DNS" (an Android setting) and "secure DNS" (a browser setting).
