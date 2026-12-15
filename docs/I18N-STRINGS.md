# String table

Every string the app shows or speaks, in every language it ships. Generated from
`app/src/main/res/values*/strings.xml` by `tools/i18n-table.py`; `tools/i18n-table-test.js` fails when
this file is out of date, so it is never edited by hand.

Languages come from `Languages.all` (`app/src/main/java/com/ytfocus/app/Languages.kt`): `en`, `vi`.
190 rows. A plural row is the longest of its quantities, which is the worst case for a column.

| key | en | vi | chars en / vi |
|---|---|---|---|
| a11y_collapsed | collapsed | đã thu gọn | 9 / 10 |
| a11y_expanded | expanded | đã mở rộng | 8 / 10 |
| alert_browser_text | YTFocus needs Chrome or Cromite and found none. The filter is off. Tap to try again. | YTFocus cần Chrome hoặc Cromite nhưng không tìm thấy. Bộ lọc đang tắt. Chạm để thử lại. | 84 / 87 |
| alert_browser_title | No supported browser | Thiếu trình duyệt | 20 / 17 |
| alert_consent_text | Android reset the VPN permission. Tap to turn the filter back on. | Android đã đặt lại quyền VPN. Chạm để bật lại bộ lọc. | 65 / 53 |
| alert_consent_title | Turn YTFocus back on | Bật lại YTFocus | 20 / 15 |
| alert_ipv6_text | This network has only IPv6, so YouTube may not load while the filter is on. Switch to a network with IPv4. | Mạng này chỉ có IPv6 nên YouTube có thể không tải được khi bật bộ lọc. Hãy đổi sang mạng có IPv4. | 106 / 97 |
| alert_ipv6_title | No IPv4 on this network | Không có IPv4 | 23 / 13 |
| alert_lockdown_text | YTFocus cannot start, and Android blocks connections without VPN. Tap to open VPN settings and turn the block off. | YTFocus không bật được và Android chặn kết nối khi không có VPN. Chạm để mở cài đặt VPN và tắt mục chặn. | 114 / 104 |
| alert_lockdown_title | Network is blocked | Mạng bị chặn | 18 / 12 |
| alert_noalarm_text | YTFocus could not set its restart timer, so it cannot bring the filter back by itself. Open the app and check that the filter is on. | YTFocus không đặt được hẹn giờ khởi động lại nên không tự bật lại bộ lọc được. Hãy mở ứng dụng để xem bộ lọc có đang bật không. | 132 / 127 |
| alert_noalarm_title | Auto-restart is off | Không tự bật lại | 19 / 16 |
| alert_stopped_text | The VPN stopped, so YouTube is no longer filtered. Tap to turn it back on. | VPN đã dừng nên YouTube không còn được lọc. Chạm để bật lại. | 74 / 60 |
| alert_stopped_title | YTFocus filter stopped | Bộ lọc đã dừng | 22 / 14 |
| always_on_off | Off | Đang tắt | 3 / 8 |
| always_on_on | On | Đang bật | 2 / 8 |
| always_on_title | Always-on VPN | VPN luôn bật | 13 / 12 |
| app_name | YTFocus | YTFocus | 7 / 7 |
| attn_battery | Battery limit may stop the filter. | Giới hạn pin có thể dừng bộ lọc. | 34 / 32 |
| attn_cert_expired | Certificate expired. Tap to fix. | Chứng chỉ đã hết hạn. Chạm để sửa. | 32 / 34 |
| attn_cert_expiring | Expires in %d days. | Hết hạn sau %d ngày. | 19 / 20 |
| attn_cert_missing | Missing. Tap to install. | Chưa có. Chạm để cài. | 24 / 21 |
| attn_cert_untrusted | Not trusted by the browser. Tap to fix. | Trình duyệt chưa tin. Chạm để sửa. | 39 / 34 |
| attn_data_saver | Data Saver may block YTFocus. | Trình tiết kiệm dữ liệu có thể chặn YTFocus. | 29 / 44 |
| attn_filters_failed | Not updated. Tap to try again. | Chưa cập nhật. Chạm để thử lại. | 30 / 31 |
| attn_lockdown | Network is blocked while the filter is off. | Mạng bị chặn khi bộ lọc tắt. | 43 / 28 |
| attn_no_pages | No page filtered yet. Tap to check. | Chưa lọc trang nào. Chạm để kiểm tra. | 35 / 37 |
| attn_proxy | Wi-Fi proxy detected: YouTube not filtered | Phát hiện proxy Wi-Fi: YouTube không được lọc | 42 / 45 |
| back_label | Back | Quay lại | 4 / 8 |
| bg_title | Background limits | Giới hạn chạy nền | 17 / 17 |
| blocks_group_app | App | Ứng dụng | 3 / 8 |
| blocks_group_comments | Comments and chat | Bình luận và trò chuyện | 17 / 23 |
| blocks_group_feed | Home and search | Trang chủ và tìm kiếm | 15 / 21 |
| blocks_group_promos | Merch and promos | Bán hàng và quảng bá | 16 / 20 |
| blocks_group_watch | Watch page | Trang xem | 10 / 9 |
| browser_get | Get Chrome | Tải Chrome | 10 / 10 |
| browser_missing | Neither Chrome (stable, Beta, Dev, Canary) nor Cromite is installed. The filter did not start. | Chưa cài Chrome (bản thường, Beta, Dev, Canary) hay Cromite. Bộ lọc chưa bật. | 94 / 77 |
| ca_failed | The certificate could not be read. The filter did not start. | Không đọc được chứng chỉ. Bộ lọc chưa bật. | 60 / 42 |
| ca_steps_honor | 1. Settings, Security, More settings\n2. Encryption and credentials, Install from storage\n3. CA certificate, then %1$s\nIf asked, set a screen lock first. No "CA certificate"? Pick the CA or Certificate authority type. | 1. Cài đặt, Bảo mật, Cài đặt khác\n2. Mã hóa và thông tin xác thực, Cài đặt từ bộ nhớ\n3. Chứng chỉ CA, rồi chọn %1$s\nNếu được hỏi, hãy đặt khóa màn hình trước. Không thấy “Chứng chỉ CA”? Chọn loại chứng chỉ CA. | 219 / 212 |
| cert_admin_hint | If "Install a certificate" is missing or grayed out, a work or school administrator may have blocked it. | Nếu thiếu hoặc không chạm được “Cài đặt chứng chỉ”, quản trị viên cơ quan hoặc trường học có thể đã chặn. | 104 / 105 |
| cert_body | Lets YTFocus filter youtube.com. Stays on your phone. | Để YTFocus lọc youtube.com. Chỉ lưu trên máy bạn. | 53 / 49 |
| cert_cromite_hint | Cromite ignores user certificates unless its "allow-user-certificates" setting is on (chrome://flags, search "user certificate"). Turn it on and restart Cromite. Still failing? Turn off "Use secure DNS" in Privacy and security. | Cromite bỏ qua chứng chỉ người dùng nếu mục “allow-user-certificates” chưa bật (chrome://flags, tìm “user certificate”). Bật mục đó rồi khởi động lại Cromite. Vẫn lỗi? Tắt “Sử dụng DNS bảo mật” trong Quyền riêng tư và bảo mật. | 227 / 226 |
| cert_expires | Expires %1$s | Hết hạn %1$s | 12 / 12 |
| cert_expiry_unknown | Expiry unknown | Chưa rõ ngày hết hạn | 14 / 20 |
| cert_export_failed | Could not save the certificate file to Downloads. Try again. | Không lưu được tệp chứng chỉ vào Tải xuống. Thử lại. | 60 / 52 |
| cert_install | Install certificate | Cài chứng chỉ | 19 / 13 |
| cert_install_failed | Could not open the certificate installer. In Settings, search for "Install a certificate". On Samsung, search for "Install from device storage". | Không mở được trình cài chứng chỉ. Trong Cài đặt, tìm “Cài đặt chứng chỉ”. Trên Samsung, tìm “Install from device storage”. | 144 / 123 |
| cert_install_settings | Install certificate in settings | Cài chứng chỉ trong cài đặt | 31 / 27 |
| cert_reinstall | Install again | Cài lại | 13 / 7 |
| cert_remove | To remove it: Encryption & credentials, then User credentials, then YTFocus CA, then Remove. | Để gỡ: Mã hóa và thông tin xác thực, rồi Thông tin xác thực người dùng, rồi YTFocus CA, rồi Gỡ. | 92 / 95 |
| cert_state_attention | Needs attention | Cần chú ý | 15 / 9 |
| cert_state_checking | Checking | Đang kiểm tra | 8 / 13 |
| cert_state_ok | Installed | Đã cài | 9 / 6 |
| cert_title | Certificate | Chứng chỉ | 11 / 9 |
| filters_reset_done | Filter list was reset | Đã đặt lại danh sách lọc | 21 / 24 |
| filters_title | Filter list | Danh sách lọc | 11 / 13 |
| filters_updated | Filter list was updated | Đã cập nhật danh sách lọc | 23 / 25 |
| home_canary | YouTube may have changed its layout: no video cards found on several pages. Some may stay unfiltered. | YouTube có thể đã đổi giao diện: không thấy thẻ video trên nhiều trang. Một số video có thể chưa được lọc. | 101 / 106 |
| home_cert_expired | Certificate expired. | Chứng chỉ đã hết hạn. | 20 / 21 |
| home_cert_expiring | The certificate expires in %1$d days. Then a new one is made and you need to install it again. | Chứng chỉ hết hạn sau %1$d ngày. Khi đó YTFocus tạo chứng chỉ mới và bạn cần cài lại. | 94 / 85 |
| home_cert_missing | Certificate missing. YouTube will not load. Tap to install. | Thiếu chứng chỉ. YouTube sẽ không tải được. Chạm để cài. | 59 / 56 |
| home_cert_paused | Filter paused for YouTube: the browser does not trust the certificate. Tap to install again. | Bộ lọc tạm dừng cho YouTube: trình duyệt chưa tin chứng chỉ. Chạm để cài lại. | 92 / 77 |
| home_no_pages_warn | No YouTube page filtered yet. If pages look unfiltered, check the certificate is installed (Certificate page). | Chưa lọc trang YouTube nào. Nếu trang chưa được lọc, hãy kiểm tra xem chứng chỉ đã cài chưa (trang Chứng chỉ). | 110 / 110 |
| home_notifications_off | Notifications are off. You won't know if the filter stops. | Thông báo đang tắt. Bạn sẽ không biết nếu bộ lọc dừng. | 58 / 54 |
| home_pages_filtered | Filtered %1$d pages since start. Last one %2$s. | Đã lọc %1$d trang từ lúc bật. Trang gần nhất: %2$s. | 47 / 51 |
| home_private_dns_strict | Private DNS uses a hostname. YTFocus lets it through. If pages stop loading, set Private DNS to Automatic. | DNS riêng tư đang dùng tên máy chủ. YTFocus cho nó đi qua. Nếu trang không tải, hãy đặt DNS riêng tư về Tự động. | 106 / 112 |
| keywords_help | One keyword per line. A plain word matches anywhere in a title or channel name. =word matches that exact word only. ^word matches titles or channel names that start with it. | Mỗi dòng một từ khóa. Từ thường khớp ở bất kỳ đâu trong tiêu đề hoặc tên kênh. =từ chỉ khớp đúng từ đó. ^từ khớp tiêu đề hoặc tên kênh bắt đầu bằng từ đó. | 173 / 154 |
| keywords_hint | skibidi\n=game\n^review | skibidi\n=game\n^đánh giá | 23 / 25 |
| keywords_title | Block by keyword | Chặn theo từ khóa | 16 / 17 |
| kw_truncated | Only the first %1$d lines or 256 KiB are kept, %2$d characters each. The rest is cut when saved. | Chỉ giữ %1$d dòng đầu, tối đa 256 KiB, mỗi dòng %2$d ký tự. Phần còn lại bị cắt khi lưu. | 96 / 88 |
| kw_warn_double_marker | Line %1$d: = and ^ cannot be combined. Use just one of them at the start of the line. | Dòng %1$d: không dùng chung = và ^. Chỉ đặt một trong hai ở đầu dòng. | 85 / 69 |
| kw_warn_exclusion_only | Line %1$d: only an exclusion, no keyword before it, so this line is ignored. Write the keyword first, e.g. remix !=word. | Dòng %1$d: chỉ có loại trừ, không có từ khóa phía trước nên dòng này bị bỏ qua. Hãy viết từ khóa trước, ví dụ remix !=từ. | 120 / 121 |
| kw_warn_glued_bang | Line %1$d: put a space before "!" to make an exclusion, e.g. remix !=word. As typed, "!" is plain text. | Dòng %1$d: cần dấu cách trước “!” để tạo loại trừ, ví dụ remix !=từ. Viết liền thì “!” chỉ là ký tự bình thường. | 103 / 112 |
| language | Language | Ngôn ngữ | 8 / 8 |
| language_en | English | English | 7 / 7 |
| language_vi | Tiếng Việt | Tiếng Việt | 10 / 10 |
| minutes_ago | %d minutes ago | %d phút trước | 14 / 13 |
| notif_channel_alerts | YTFocus alerts | Cảnh báo YTFocus | 14 / 16 |
| notif_channel_alerts_desc | Tells you when the filter has stopped or cannot start. | Báo khi bộ lọc đã dừng hoặc không bật được. | 54 / 43 |
| notif_channel_info | YTFocus notices | Thông báo YTFocus | 15 / 17 |
| notif_channel_info_desc | Reminders such as turning YTFocus back on, auto-restart being off, or a network without IPv4. | Nhắc việc như bật lại YTFocus, tự bật lại đang tắt hay mạng không có IPv4. | 93 / 74 |
| notif_channel_running | YTFocus running | YTFocus đang chạy | 15 / 17 |
| notif_channel_running_desc | Shown while the filter is on, with a Stop button. | Hiện khi bộ lọc đang bật, có nút Dừng. | 49 / 38 |
| notif_title | YTFocus is filtering YouTube | YTFocus đang lọc YouTube | 28 / 24 |
| preset_code | Programming | Lập trình | 11 / 9 |
| preset_drama | Drama and clickbait | Drama và câu view | 19 / 17 |
| preset_games | Games | Game | 5 / 4 |
| preset_only_show | Only show: %1$s | Chỉ hiện: %1$s | 15 / 14 |
| preset_state_add | Add | Thêm | 3 / 4 |
| preset_state_added | Added | Đã thêm | 5 / 7 |
| preset_study | Study | Học tập | 5 / 7 |
| reset_filters | Reset filter list | Đặt lại danh sách lọc | 17 / 21 |
| retry_action | Try again | Thử lại | 9 / 7 |
| section_blocks | Hide page elements | Ẩn thành phần trang | 18 / 19 |
| setup_allow | Allow | Cho phép | 5 / 8 |
| setup_allow_unrestricted | Open battery settings | Mở cài đặt pin | 21 / 14 |
| setup_b1 | So you know if the filter stops. | Để bạn biết khi bộ lọc dừng. | 32 / 28 |
| setup_b2 | Lets YTFocus filter youtube.com only. | Để YTFocus chỉ lọc youtube.com. | 37 / 31 |
| setup_b3 | Android asks once. Tap OK. | Android hỏi một lần. Chạm OK. | 26 / 29 |
| setup_b4 | Set YTFocus to Unrestricted so Android does not stop it. | Đặt YTFocus là Không hạn chế để Android không tự tắt. | 56 / 53 |
| setup_b5 | Open YouTube in Chrome or Cromite. | Mở YouTube trong Chrome hoặc Cromite. | 34 / 37 |
| setup_cert | Certificate | Chứng chỉ | 11 / 9 |
| setup_cert_steps | 1. Encryption & credentials\n2. Install a certificate, CA certificate\n3. Install anyway, %1$s (in Downloads)\nAsked for a screen lock? Set one first. No "CA certificate"? Pick the CA or Certificate authority type. | 1. Mã hóa và thông tin xác thực\n2. Cài đặt chứng chỉ, Chứng chỉ CA\n3. Vẫn cài đặt, %1$s (trong Tải xuống)\nNếu được hỏi, hãy đặt khóa màn hình trước. Không thấy “Chứng chỉ CA”? Chọn loại chứng chỉ CA. | 214 / 202 |
| setup_cert_steps_14 | 1. Settings, Security & privacy\n2. More security & privacy (or More security settings), Encryption & credentials, Install a certificate\n3. CA certificate, Install anyway\n4. %1$s (in Downloads)\nAsked for a screen lock? Set one first. No "CA certificate"? Pick the CA or Certificate authority type. | 1. Cài đặt, Bảo mật và quyền riêng tư\n2. Các chế độ khác về bảo mật và quyền riêng tư (hoặc Chế độ cài đặt bảo mật khác), Mã hóa và thông tin xác thực, Cài đặt chứng chỉ\n3. Chứng chỉ CA, Vẫn cài đặt\n4. %1$s (trong Tải xuống)\nNếu được hỏi, hãy đặt khóa màn hình trước. Không thấy “Chứng chỉ CA”? Chọn loại chứng chỉ CA. | 300 / 322 |
| setup_finish | Done | Xong | 4 / 4 |
| setup_open_settings | Open settings | Mở cài đặt | 13 / 10 |
| setup_skip | Not now | Để sau | 7 / 6 |
| setup_start | Turn on | Bật | 7 / 3 |
| setup_step_of | Step %1$d of %2$d | Bước %1$d trong %2$d | 17 / 20 |
| setup_t1 | Allow notifications | Cho phép thông báo | 19 / 18 |
| setup_t2 | Install the certificate | Cài chứng chỉ | 23 / 13 |
| setup_t3 | Turn on the filter | Bật bộ lọc | 18 / 10 |
| setup_t4 | Keep it running | Giữ ứng dụng chạy nền | 15 / 21 |
| setup_t5 | All set | Xong rồi | 7 / 8 |
| setup_vpn_settings | Open VPN settings | Mở cài đặt VPN | 17 / 14 |
| start_filter | Turn filter on | Bật bộ lọc | 14 / 10 |
| status_doh_blocked | Secure DNS blocked: %1$d | DNS bảo mật bị chặn: %1$d | 24 / 25 |
| status_doh_hint | If "Use secure DNS" in the browser has a custom provider, turn it off or choose "Automatic". | Nếu “Sử dụng DNS bảo mật” trong trình duyệt đặt nhà cung cấp tùy chỉnh, hãy tắt hoặc chọn “Automatic”. | 92 / 102 |
| status_ech | %d connections used ECH and were not filtered. | %d kết nối dùng ECH nên không được lọc. | 46 / 39 |
| status_json_skipped | Filtering skipped: %1$d responses | Phản hồi chưa được lọc: %1$d | 33 / 28 |
| status_n_more | %d more | thêm %d | 7 / 7 |
| status_none | Nothing to report. | Không có gì cần báo. | 18 / 20 |
| status_page_skipped | Pages shown without filtering: %1$d | Trang hiển thị chưa được lọc: %1$d | 35 / 34 |
| status_title | Status | Trạng thái | 6 / 10 |
| stop_filter | Turn filter off | Tắt bộ lọc | 15 / 10 |
| stop_in_vpn_settings | Turn off in VPN settings | Tắt trong cài đặt VPN | 24 / 21 |
| stop_vpn | Stop | Dừng | 4 / 4 |
| t_disableAnnotations | Disable annotations | Tắt chú thích | 19 / 13 |
| t_disableAutoplay | Disable autoplay | Tắt tự động phát | 16 / 16 |
| t_filterComments | Filter keywords in comments | Lọc từ khóa trong bình luận | 27 / 27 |
| t_hideActionBar | Hide like and share buttons | Ẩn nút thích và chia sẻ | 27 / 23 |
| t_hideChannelBar | Hide channel and Subscribe | Ẩn tên kênh và nút Đăng ký | 26 / 26 |
| t_hideChat | Hide live chat | Ẩn chat trực tiếp | 14 / 17 |
| t_hideCommentAvatars | Hide comment profile photos | Ẩn ảnh đại diện bình luận | 27 / 25 |
| t_hideComments | Hide comments | Ẩn bình luận | 13 / 12 |
| t_hideDescription | Hide video description | Ẩn mô tả video | 22 / 14 |
| t_hideEndcards | Hide end cards | Ẩn thẻ cuối video | 14 / 17 |
| t_hideEndscreen | Hide end screen | Ẩn màn hình kết thúc | 15 / 20 |
| t_hideExplore | Hide Explore and Trending | Ẩn Khám phá và Thịnh hành | 25 / 25 |
| t_hideFundraiser | Hide fundraisers | Ẩn mục gây quỹ | 16 / 14 |
| t_hideHeader | Hide top bar | Ẩn thanh trên cùng | 12 / 18 |
| t_hideHome | Hide home feed | Ẩn đề xuất Trang chủ | 14 / 20 |
| t_hideInapt | Hide unrelated results | Ẩn kết quả không liên quan | 22 / 26 |
| t_hideInaptShelves | Hide search shelves | Ẩn mục gợi ý khi tìm | 19 / 20 |
| t_hideMerch | Hide merch, tickets, offers | Ẩn hàng hóa, vé, ưu đãi | 27 / 23 |
| t_hideMixes | Hide Mixes | Ẩn Mix | 10 / 6 |
| t_hideMoreFromYouTube | Hide More from YouTube | Ẩn mục “Thêm từ YouTube” | 22 / 24 |
| t_hideNotifications | Hide notifications | Ẩn thông báo | 18 / 12 |
| t_hidePlaylist | Hide playlists | Ẩn danh sách phát | 14 / 17 |
| t_hideRecommended | Hide recommended videos | Ẩn video gợi ý | 23 / 14 |
| t_hideShorts | Hide Shorts | Ẩn Shorts | 11 / 9 |
| t_hideSidebar | Hide video sidebar | Ẩn thanh bên video | 18 / 18 |
| t_hideSubscriptions | Hide Subscriptions page | Ẩn trang Kênh đăng ký | 23 / 21 |
| t_hideVideoInfo | Hide video info | Ẩn thông tin video | 15 / 18 |
| t_ignored_reason | Ignored: Open Subscriptions as Home is on | Bỏ qua vì “Mở Kênh đăng ký làm Trang chủ” đang bật | 41 / 50 |
| t_redirectHomeToSubs | Open Subscriptions as Home | Mở Kênh đăng ký làm Trang chủ | 26 / 29 |
| t_redirectNote | Hide Subscriptions page is off while this is on. | Ẩn trang Kênh đăng ký bị tắt khi mục này bật. | 48 / 45 |
| t_showOnChannels | Show-only on channel pages | Chỉ hiện trên trang kênh | 26 / 24 |
| topic_channels | Channels | Kênh | 8 / 4 |
| topic_counts | %1$s, %2$s | %1$s, %2$s | 10 / 10 |
| topic_delete | Delete topic | Xóa chủ đề | 12 / 10 |
| topic_deleted | Deleted %1$s | Đã xóa %1$s | 12 / 11 |
| topic_edit_title | Topic | Chủ đề | 5 / 6 |
| topic_empty | Empty | Trống | 5 / 5 |
| topic_hint | Show only keeps videos matching any topic. | Chỉ hiện giữ lại video khớp với bất kỳ chủ đề nào. | 42 / 50 |
| topic_keywords | Keywords | Từ khóa | 8 / 7 |
| topic_mode_hide | Hide | Ẩn | 4 / 2 |
| topic_mode_show | Show only | Chỉ hiện | 9 / 8 |
| topic_n_channels | %d channels | %d kênh | 11 / 7 |
| topic_n_keywords | %d keywords | %d từ khóa | 11 / 10 |
| topic_name | Name | Tên | 4 / 3 |
| topic_new_name | New topic | Chủ đề mới | 9 / 10 |
| topic_off | Off | Tắt | 3 / 3 |
| topic_on | On | Bật | 2 / 3 |
| topic_on_disabled | Empty, add a keyword to turn on | Trống, thêm từ khóa để bật | 31 / 26 |
| topic_on_named | Turn on topic %1$s | Bật chủ đề %1$s | 18 / 15 |
| topic_syntax_hint | Prefix = for a whole word, ^ for starts with. Add a space then !word to skip titles containing that text, or a space then !=word to skip only the whole word, e.g. =game !nba. Matching ignores case and accents, so !mua also skips "mưa". Hidden zero-width characters are removed from titles, so a phrase with a space will not match a title where that space is a zero-width character. | Đặt = trước để khớp nguyên từ, ^ để khớp đầu tiêu đề hoặc tên kênh. Thêm một dấu cách rồi !từ để bỏ qua tiêu đề chứa đoạn chữ đó, hoặc dấu cách rồi !=từ để chỉ bỏ qua khi là nguyên từ, ví dụ =game !nba. Khớp không phân biệt hoa thường và dấu, nên !mua cũng bỏ qua “mưa”. Ký tự ẩn có độ rộng bằng 0 bị xóa khỏi tiêu đề, nên cụm có dấu cách sẽ không khớp nếu tiêu đề dùng ký tự ẩn thay dấu cách. | 381 / 393 |
| topic_syntax_title | Keyword syntax | Cú pháp từ khóa | 14 / 15 |
| topic_undo | Undo | Hoàn tác | 4 / 8 |
| topics_add | Add topic | Thêm chủ đề | 9 / 11 |
| topics_only | Only: %1$d | Chỉ %1$d | 10 / 8 |
| topics_presets | Presets | Mẫu có sẵn | 7 / 10 |
| topics_title | Topics | Chủ đề | 6 / 6 |
| vpn_cert_needed | Filter needs the certificate | Bộ lọc cần chứng chỉ | 28 / 20 |
| vpn_denied | VPN permission denied | Quyền VPN bị từ chối | 21 / 20 |
| vpn_failed | Could not start the VPN on this device | Không khởi động được VPN trên máy này | 38 / 37 |
| vpn_on_idle | On, nothing filtered yet | Đang bật, chưa lọc gì | 24 / 21 |
| vpn_running | Filter is on | Bộ lọc đang bật | 12 / 15 |
| vpn_stopped | Filter is off | Bộ lọc đang tắt | 13 / 15 |
| vpn_try_again | Try again | Thử lại | 9 / 7 |
