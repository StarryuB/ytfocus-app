# So cặp EN/VI của chuỗi app

Tạo bởi `python3 tools/vi-en-parity.py --pairs`. Cột “Kết luận” là kết quả đọc từng cặp; chỉ lệch nghĩa chắc chắn (số, đối tượng, động từ nút, số bước) mới vá, phần còn lại ở docs/vi-proposals.md mục X.

| # | Khóa | EN | VI | Kết luận |
|---|---|---|---|---|
| 1 | app_name | YTFocus | YTFocus | khớp |
| 2 | vpn_running | Filter is on | Bộ lọc đang bật | khớp |
| 3 | vpn_stopped | Filter is off | Bộ lọc đang tắt | khớp |
| 4 | start_filter | Turn filter on | Bật bộ lọc | khớp |
| 5 | stop_filter | Turn filter off | Tắt bộ lọc | khớp |
| 6 | stop_vpn | Stop | Dừng | khớp |
| 7 | notif_title | YTFocus is filtering YouTube | YTFocus đang lọc YouTube | khớp |
| 8 | cert_title | Certificate | Chứng chỉ | khớp |
| 9 | cert_body | Lets YTFocus filter youtube.com. Stays on your phone. | Để YTFocus lọc youtube.com. Chỉ lưu trên máy bạn. | lệch nhẹ: VI thêm “Chỉ” (EN “Stays on your phone”); đúng với thực tế, mạnh hơn EN (X-b) |
| 10 | cert_install | Install certificate | Cài chứng chỉ | khớp |
| 11 | keywords_title | Block by keyword | Chặn theo từ khóa | khớp |
| 12 | keywords_hint | skibidi / =game / ^review | skibidi / =game / ^đánh giá | khớp |
| 13 | keywords_help | One keyword per line. A plain word matches anywhere in a title or channel name. =word matches that exact word only. ^word matches titles or channel names that start with it. | Mỗi dòng một từ khóa. Từ thường khớp ở bất kỳ đâu trong tiêu đề hoặc tên kênh. =từ chỉ khớp đúng từ đó. ^từ khớp tiêu đề hoặc tên kênh bắt đầu bằng từ đó. | khớp |
| 14 | section_blocks | Hide page elements | Ẩn thành phần trang | khớp |
| 15 | vpn_denied | VPN permission denied | Quyền VPN bị từ chối | khớp |
| 16 | back_label | Back | Quay lại | khớp |
| 17 | language | Language | Ngôn ngữ | khớp |
| 18 | language_en | English | English | khớp |
| 19 | language_vi | Tiếng Việt | Tiếng Việt | khớp |
| 20 | reset_filters | Reset filter list | Đặt lại danh sách lọc | khớp |
| 21 | browser_missing | Neither Chrome (stable, Beta, Dev, Canary) nor Cromite is installed. The filter did not start. | Chưa cài Chrome (bản thường, Beta, Dev, Canary) hay Cromite. Bộ lọc chưa bật. | khớp |
| 22 | ca_failed | The certificate could not be read. The filter did not start. | Không đọc được chứng chỉ. Bộ lọc chưa bật. | khớp |
| 23 | home_notifications_off | Notifications are off. You won't know if the filter stops. | Thông báo đang tắt. Bạn sẽ không biết nếu bộ lọc dừng. | khớp |
| 24 | vpn_failed | Could not start the VPN on this device | Không khởi động được VPN trên máy này | khớp |
| 25 | t_hideShorts | Hide Shorts | Ẩn Shorts | khớp |
| 26 | t_hideHome | Hide home feed | Ẩn đề xuất Trang chủ | khớp |
| 27 | t_hideSidebar | Hide video sidebar | Ẩn thanh bên video | khớp |
| 28 | t_hideRecommended | Hide recommended videos | Ẩn video gợi ý | khớp |
| 29 | t_hideComments | Hide comments | Ẩn bình luận | khớp |
| 30 | t_hideChat | Hide live chat | Ẩn chat trực tiếp | khớp |
| 31 | t_hideEndscreen | Hide end screen | Ẩn màn hình kết thúc | khớp |
| 32 | t_hideEndcards | Hide end cards | Ẩn thẻ cuối video | khớp |
| 33 | t_hideMixes | Hide Mixes | Ẩn Mix | khớp |
| 34 | t_hideMerch | Hide merch, tickets, offers | Ẩn hàng hóa, vé, ưu đãi | khớp |
| 35 | t_hidePlaylist | Hide playlists | Ẩn danh sách phát | khớp |
| 36 | t_hideFundraiser | Hide fundraisers | Ẩn mục gây quỹ | khớp |
| 37 | t_hideVideoInfo | Hide video info | Ẩn thông tin video | khớp |
| 38 | t_hideHeader | Hide top bar | Ẩn thanh trên cùng | khớp |
| 39 | t_hideNotifications | Hide notifications | Ẩn thông báo | khớp |
| 40 | t_hideInapt | Hide unrelated results | Ẩn kết quả không liên quan | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 41 | t_hideExplore | Hide Explore and Trending | Ẩn Khám phá và Thịnh hành | khớp |
| 42 | t_hideMoreFromYouTube | Hide More from YouTube | Ẩn mục “Thêm từ YouTube” | khớp |
| 43 | t_hideSubscriptions | Hide Subscriptions page | Ẩn trang Kênh đăng ký | khớp |
| 44 | t_hideInaptShelves | Hide search shelves | Ẩn mục gợi ý khi tìm | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 45 | t_ignored_reason | Ignored: Open Subscriptions as Home is on | Bỏ qua vì “Mở Kênh đăng ký làm Trang chủ” đang bật | khớp |
| 46 | t_redirectNote | Hide Subscriptions page is off while this is on. | Ẩn trang Kênh đăng ký bị tắt khi mục này bật. | khớp |
| 47 | t_hideActionBar | Hide like and share buttons | Ẩn nút thích và chia sẻ | khớp |
| 48 | t_hideChannelBar | Hide channel and Subscribe | Ẩn tên kênh và nút Đăng ký | khớp |
| 49 | t_hideDescription | Hide video description | Ẩn mô tả video | khớp |
| 50 | t_hideCommentAvatars | Hide comment profile photos | Ẩn ảnh đại diện bình luận | khớp |
| 51 | t_redirectHomeToSubs | Open Subscriptions as Home | Mở Kênh đăng ký làm Trang chủ | khớp |
| 52 | t_disableAutoplay | Disable autoplay | Tắt tự động phát | khớp |
| 53 | t_disableAnnotations | Disable annotations | Tắt chú thích | khớp |
| 54 | t_filterComments | Filter keywords in comments | Lọc từ khóa trong bình luận | khớp |
| 55 | t_showOnChannels | Show-only on channel pages | Chỉ hiện trên trang kênh | khớp |
| 56 | blocks_group_feed | Home and search | Trang chủ và tìm kiếm | khớp |
| 57 | blocks_group_watch | Watch page | Trang xem | khớp |
| 58 | blocks_group_comments | Comments and chat | Bình luận và trò chuyện | khớp |
| 59 | blocks_group_promos | Merch and promos | Bán hàng và quảng bá | lệch nhẹ: EN “Merch and promos”, VI “Bán hàng và quảng bá” (đổi từ hàng hóa sang bán hàng; X-c) |
| 60 | blocks_group_app | App | Ứng dụng | khớp |
| 61 | cert_install_settings | Install certificate in settings | Cài chứng chỉ trong cài đặt | khớp |
| 62 | alert_stopped_title | YTFocus filter stopped | Bộ lọc đã dừng | lệch nhẹ: VI bỏ “YTFocus” (tiêu đề thông báo đã có tên ứng dụng) |
| 63 | alert_stopped_text | The VPN stopped, so YouTube is no longer filtered. Tap to turn it back on. | VPN đã dừng nên YouTube không còn được lọc. Chạm để bật lại. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 64 | alert_noalarm_title | Auto-restart is off | Không tự bật lại | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 65 | alert_noalarm_text | YTFocus could not set its restart timer, so it cannot bring the filter back by itself. Open the app and check that the filter is on. | YTFocus không đặt được hẹn giờ khởi động lại nên không tự bật lại bộ lọc được. Hãy mở ứng dụng để xem bộ lọc có đang bật không. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 66 | setup_cert | Certificate | Chứng chỉ | khớp |
| 67 | setup_allow | Allow | Cho phép | khớp |
| 68 | setup_open_settings | Open settings | Mở cài đặt | khớp |
| 69 | setup_start | Turn on | Bật | khớp |
| 70 | setup_finish | Done | Xong | khớp |
| 71 | setup_t1 | Allow notifications | Cho phép thông báo | khớp |
| 72 | setup_b1 | So you know if the filter stops. | Để bạn biết khi bộ lọc dừng. | khớp |
| 73 | setup_t2 | Install the certificate | Cài chứng chỉ | khớp |
| 74 | setup_b2 | Lets YTFocus filter youtube.com only. | Để YTFocus chỉ lọc youtube.com. | khớp |
| 75 | setup_t3 | Turn on the filter | Bật bộ lọc | khớp |
| 76 | setup_b3 | Android asks once. Tap OK. | Android hỏi một lần. Chạm OK. | khớp (khác cách nói: điều kiện có ở một bên: EN có, VI không) |
| 77 | setup_t4 | Keep it running | Giữ ứng dụng chạy nền | khớp |
| 78 | setup_b4 | Set YTFocus to Unrestricted so Android does not stop it. | Đặt YTFocus là Không hạn chế để Android không tự tắt. | khớp |
| 79 | setup_t5 | All set | Xong rồi | khớp |
| 80 | setup_b5 | Open YouTube in Chrome or Cromite. | Mở YouTube trong Chrome hoặc Cromite. | khớp |
| 81 | setup_cert_steps | 1. Encryption & credentials / 2. Install a certificate, CA certificate / 3. Install anyway, %1$s (in Downloads) / Asked for a screen lock? Set one first. No "CA certificate"? Pick the CA or Certificate authority type. | 1. Mã hóa và thông tin xác thực / 2. Cài đặt chứng chỉ, Chứng chỉ CA / 3. Vẫn cài đặt, %1$s (trong Tải xuống) / Nếu được hỏi, hãy đặt khóa màn hình trước. Không thấy “Chứng chỉ CA”? Chọn loại chứng chỉ CA. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 82 | setup_cert_steps_14 | 1. Settings, Security & privacy / 2. More security & privacy (or More security settings), Encryption & credentials, Install a certificate / 3. CA certificate, Install anyway / 4. %1$s (in Downloads) / Asked for a screen lock? Set one first. No "CA certificate"? Pick the CA or Certificate authority type. | 1. Cài đặt, Bảo mật và quyền riêng tư / 2. Các chế độ khác về bảo mật và quyền riêng tư (hoặc Chế độ cài đặt bảo mật khác), Mã hóa và thông tin xác thực, Cài đặt chứng chỉ / 3. Chứng chỉ CA, Vẫn cài đặt / 4. %1$s (trong Tải xuống) / Nếu được hỏi, hãy đặt khóa màn hình trước. Không thấy “Chứng chỉ CA”? Chọn loại chứng chỉ CA. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 83 | setup_skip | Not now | Để sau | khớp (khác cách nói: phủ định có ở một bên: EN có, VI không) |
| 84 | topics_title | Topics | Chủ đề | khớp |
| 85 | topics_add | Add topic | Thêm chủ đề | khớp |
| 86 | topic_new_name | New topic | Chủ đề mới | khớp |
| 87 | topic_edit_title | Topic | Chủ đề | khớp |
| 88 | topic_name | Name | Tên | khớp |
| 89 | topic_mode_show | Show only | Chỉ hiện | khớp |
| 90 | topic_mode_hide | Hide | Ẩn | khớp |
| 91 | topic_keywords | Keywords | Từ khóa | khớp |
| 92 | topic_channels | Channels | Kênh | khớp |
| 93 | topic_syntax_hint | Prefix = for a whole word, ^ for starts with. Add a space then !word to skip titles containing that text, or a space then !=word to skip only the whole word, e.g. =game !nba. Matching ignores case and accents, so !mua also skips "mưa". Hidden zero-width characters are removed from titles, so a phrase with a space will not match a title where that space is a zero-width character. | Đặt = trước để khớp nguyên từ, ^ để khớp đầu tiêu đề hoặc tên kênh. Thêm một dấu cách rồi !từ để bỏ qua tiêu đề chứa đoạn chữ đó, hoặc dấu cách rồi !=từ để chỉ bỏ qua khi là nguyên từ, ví dụ =game !nba. Khớp không phân biệt hoa thường và dấu, nên !mua cũng bỏ qua “mưa”. Ký tự ẩn có độ rộng bằng 0 bị xóa khỏi tiêu đề, nên cụm có dấu cách sẽ không khớp nếu tiêu đề dùng ký tự ẩn thay dấu cách. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 94 | topic_hint | Show only keeps videos matching any topic. | Chỉ hiện giữ lại video khớp với bất kỳ chủ đề nào. | khớp |
| 95 | topic_syntax_title | Keyword syntax | Cú pháp từ khóa | khớp |
| 96 | topic_on | On | Bật | khớp |
| 97 | topic_off | Off | Tắt | khớp |
| 98 | topic_empty | Empty | Trống | khớp |
| 99 | topic_on_named | Turn on topic %1$s | Bật chủ đề %1$s | khớp |
| 100 | topic_on_disabled | Empty, add a keyword to turn on | Trống, thêm từ khóa để bật | khớp |
| 101 | preset_only_show | Only show: %1$s | Chỉ hiện: %1$s | khớp |
| 102 | topics_only | Only: %1$d | Chỉ %1$d | khớp |
| 103 | setup_step_of | Step %1$d of %2$d | Bước %1$d trong %2$d | khớp |
| 104 | topic_delete | Delete topic | Xóa chủ đề | khớp |
| 105 | topic_deleted | Deleted %1$s | Đã xóa %1$s | khớp |
| 106 | topic_undo | Undo | Hoàn tác | khớp |
| 107 | topic_counts | %1$s, %2$s | %1$s, %2$s | khớp |
| 108 | topics_presets | Presets | Mẫu có sẵn | khớp |
| 109 | preset_code | Programming | Lập trình | khớp |
| 110 | preset_study | Study | Học tập | khớp |
| 111 | preset_games | Games | Game | khớp |
| 112 | preset_drama | Drama and clickbait | Drama và câu view | khớp |
| 113 | ca_steps_honor | 1. Settings, Security, More settings / 2. Encryption and credentials, Install from storage / 3. CA certificate, then %1$s / If asked, set a screen lock first. No "CA certificate"? Pick the CA or Certificate authority type. | 1. Cài đặt, Bảo mật, Cài đặt khác / 2. Mã hóa và thông tin xác thực, Cài đặt từ bộ nhớ / 3. Chứng chỉ CA, rồi chọn %1$s / Nếu được hỏi, hãy đặt khóa màn hình trước. Không thấy “Chứng chỉ CA”? Chọn loại chứng chỉ CA. | khớp |
| 114 | always_on_title | Always-on VPN | VPN luôn bật | khớp |
| 115 | always_on_on | On | Đang bật | khớp |
| 116 | stop_in_vpn_settings | Turn off in VPN settings | Tắt trong cài đặt VPN | khớp |
| 117 | always_on_off | Off | Đang tắt | khớp |
| 118 | bg_title | Background limits | Giới hạn chạy nền | khớp |
| 119 | kw_warn_glued_bang | Line %1$d: put a space before "!" to make an exclusion, e.g. remix !=word. As typed, "!" is plain text. | Dòng %1$d: cần dấu cách trước “!” để tạo loại trừ, ví dụ remix !=từ. Viết liền thì “!” chỉ là ký tự bình thường. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 120 | kw_warn_exclusion_only | Line %1$d: only an exclusion, no keyword before it, so this line is ignored. Write the keyword first, e.g. remix !=word. | Dòng %1$d: chỉ có loại trừ, không có từ khóa phía trước nên dòng này bị bỏ qua. Hãy viết từ khóa trước, ví dụ remix !=từ. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 121 | kw_warn_double_marker | Line %1$d: = and ^ cannot be combined. Use just one of them at the start of the line. | Dòng %1$d: không dùng chung = và ^. Chỉ đặt một trong hai ở đầu dòng. | khớp |
| 122 | kw_opt_word | Match whole words | Khớp cả từ | khớp |
| 123 | kw_opt_word_note | A line matches only as a whole word. Start a line with ~ to keep it a substring match. | Mỗi dòng chỉ khớp khi là cả một từ; đặt ~ ở đầu dòng để dòng đó vẫn khớp chuỗi con. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 124 | kw_opt_regex | Regular expressions | Biểu thức chính quy | khớp |
| 125 | kw_opt_regex_note | Lines starting with re: are patterns, for example re:^top [0-9]+. | Dòng bắt đầu bằng re: là mẫu, ví dụ re:^top [0-9]+. | khớp |
| 126 | kw_opt_vi | Vietnamese i and y | Tiếng Việt: i và y | khớp |
| 127 | kw_opt_vi_note | kỹ and kĩ match each other. Also makes English my and mi match. | Kỹ và kĩ được coi là một từ. | khớp |
| 128 | kw_export | Export list | Xuất danh sách | khớp |
| 129 | kw_import_add | Import list, keep what is here | Nhập danh sách, giữ phần đang có | khớp |
| 130 | kw_import_replace | Import list, replace the box | Nhập danh sách, thay cả ô | khớp |
| 131 | kw_import_ok | %1$d lines now in the box. | Ô hiện có %1$d dòng. | khớp |
| 132 | kw_import_bad | That file is not a keyword list. | Tệp đó không phải danh sách từ khóa. | khớp |
| 133 | kw_export_ok | Keyword list saved. | Đã lưu từ khóa. | khớp |
| 134 | kw_export_bad | Could not write that file. | Không ghi được tệp đó. | khớp |
| 135 | kw_warn_regex_invalid | Line %1$d: the pattern after re: does not compile, so this line never matches. Fix the pattern or remove re:. | Dòng %1$d: mẫu sau re: không hợp lệ nên dòng này không bao giờ khớp. Sửa mẫu hoặc bỏ re:. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 136 | kw_warn_regex_unsafe | Line %1$d: this pattern can backtrack exponentially on a long title, so it is ignored. Avoid nested repeats such as (a+)+ and backreferences. | Dòng %1$d: mẫu này có thể lặp lùi vô hạn trên tiêu đề dài nên bị bỏ qua. Tránh lặp lồng nhau như (a+)+ và tham chiếu ngược. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 137 | notif_channel_running | YTFocus running | YTFocus đang chạy | khớp |
| 138 | notif_channel_alerts | YTFocus alerts | Cảnh báo YTFocus | khớp |
| 139 | notif_channel_info | YTFocus notices | Thông báo YTFocus | khớp |
| 140 | notif_channel_running_desc | Shown while the filter is on, with a Stop button. | Hiện khi bộ lọc đang bật, có nút Dừng. | khớp |
| 141 | notif_channel_alerts_desc | Tells you when the filter has stopped or cannot start. | Báo khi bộ lọc đã dừng hoặc không bật được. | khớp |
| 142 | notif_channel_info_desc | Reminders such as turning YTFocus back on, auto-restart being off, or a network without IPv4. | Nhắc việc như bật lại YTFocus, tự bật lại đang tắt hay mạng không có IPv4. | khớp |
| 143 | alert_browser_title | No supported browser | Thiếu trình duyệt | khớp (khác cách nói: phủ định có ở một bên: EN có, VI không) |
| 144 | alert_browser_text | YTFocus needs Chrome or Cromite and found none. The filter is off. Tap to try again. | YTFocus cần Chrome hoặc Cromite nhưng không tìm thấy. Bộ lọc đang tắt. Chạm để thử lại. | khớp |
| 145 | alert_ipv6_title | No IPv4 on this network | Không có IPv4 | lệch nhẹ: VI bỏ “on this network”; chỗ này không đổi nghĩa vì nội dung nói “Mạng này” |
| 146 | alert_ipv6_text | This network has only IPv6, so YouTube may not load while the filter is on. Switch to a network with IPv4. | Mạng này chỉ có IPv6 nên YouTube có thể không tải được khi bật bộ lọc. Hãy đổi sang mạng có IPv4. | khớp |
| 147 | alert_consent_title | Turn YTFocus back on | Bật lại YTFocus | khớp |
| 148 | alert_consent_text | Android reset the VPN permission. Tap to turn the filter back on. | Android đã đặt lại quyền VPN. Chạm để bật lại bộ lọc. | khớp |
| 149 | home_private_dns_strict | Private DNS uses a hostname. YTFocus lets it through. If pages stop loading, set Private DNS to Automatic. | DNS riêng tư đang dùng tên máy chủ. YTFocus cho nó đi qua. Nếu trang không tải, hãy đặt DNS riêng tư về Tự động. | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 150 | home_cert_missing | Certificate missing. YouTube will not load. Tap to install. | Thiếu chứng chỉ. YouTube sẽ không tải được. Chạm để cài. | khớp |
| 151 | home_cert_paused | Filter paused for YouTube: the browser does not trust the certificate. Tap to install again. | Bộ lọc tạm dừng cho YouTube: trình duyệt chưa tin chứng chỉ. Chạm để cài lại. | khớp |
| 152 | home_no_pages_warn | No YouTube page filtered yet. If pages look unfiltered, check the certificate is installed (Certificate page). | Chưa lọc trang YouTube nào. Nếu trang chưa được lọc, hãy kiểm tra xem chứng chỉ đã cài chưa (trang Chứng chỉ). | khớp |
| 153 | home_canary | YouTube may have changed its layout: no video cards found on several pages. Some may stay unfiltered. | YouTube có thể đã đổi giao diện: không thấy thẻ video trên nhiều trang. Một số video có thể chưa được lọc. | khớp |
| 154 | kw_truncated | Only the first %1$d lines or 256 KiB are kept, %2$d characters each. The rest is cut when saved. | Chỉ giữ %1$d dòng đầu, tối đa 256 KiB, mỗi dòng %2$d ký tự. Phần còn lại bị cắt khi lưu. | khớp |
| 155 | status_title | Status | Trạng thái | khớp |
| 156 | status_page_skipped | Pages shown without filtering: %1$d | Trang hiển thị chưa được lọc: %1$d | lệch nhẹ: EN “without filtering”, VI “chưa được lọc” (chưa = còn có thể lọc sau) |
| 157 | status_doh_blocked | Secure DNS blocked: %1$d | DNS bảo mật bị chặn: %1$d | khớp |
| 158 | status_doh_hint | If "Use secure DNS" in the browser has a custom provider, turn it off or choose "Automatic". | Nếu “Sử dụng DNS bảo mật” trong trình duyệt đặt nhà cung cấp tùy chỉnh, hãy tắt hoặc chọn “Automatic”. | khớp, giữ “Automatic” tiếng Anh có chủ ý (ViWalkApplyTest, tên mục trong Chrome tiếng Việt) |
| 159 | status_none | Nothing to report. | Không có gì cần báo. | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 160 | cert_admin_hint | If "Install a certificate" is missing or grayed out, a work or school administrator may have blocked it. | Nếu thiếu hoặc không chạm được “Cài đặt chứng chỉ”, quản trị viên cơ quan hoặc trường học có thể đã chặn. | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 161 | cert_cromite_hint | Cromite ignores user certificates unless its "allow-user-certificates" setting is on (chrome://flags, search "user certificate"). Turn it on and restart Cromite. Still failing? Turn off "Use secure DNS" in Privacy and security. | Cromite bỏ qua chứng chỉ người dùng nếu mục “allow-user-certificates” chưa bật (chrome://flags, tìm “user certificate”). Bật mục đó rồi khởi động lại Cromite. Vẫn lỗi? Tắt “Sử dụng DNS bảo mật” trong Quyền riêng tư và bảo mật. | khớp |
| 162 | cert_install_failed | Could not open the certificate installer. In Settings, search for "Install a certificate". On Samsung, search for "Install from device storage". | Không mở được trình cài chứng chỉ. Trong Cài đặt, tìm “Cài đặt chứng chỉ”. Trên Samsung, tìm “Install from device storage”. | khớp |
| 163 | browser_get | Get Chrome | Tải Chrome | khớp |
| 164 | cert_state_ok | Installed | Đã cài | khớp |
| 165 | cert_state_attention | Needs attention | Cần chú ý | khớp |
| 166 | cert_state_checking | Checking | Đang kiểm tra | khớp |
| 167 | preset_state_added | Added | Đã thêm | khớp |
| 168 | preset_state_add | Add | Thêm | khớp |
| 169 | cert_expires | Expires %1$s | Hết hạn %1$s | khớp |
| 170 | cert_expiry_unknown | Expiry unknown | Chưa rõ ngày hết hạn | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 171 | cert_export_failed | Could not save the certificate file to Downloads. Try again. | Không lưu được tệp chứng chỉ vào Tải xuống. Thử lại. | khớp |
| 172 | cert_remove | To remove it: Encryption & credentials, then User credentials, then YTFocus CA, then Remove. | Để gỡ: Mã hóa và thông tin xác thực, rồi Thông tin xác thực người dùng, rồi YTFocus CA, rồi Gỡ. | khớp |
| 173 | attn_battery | Battery limit may stop the filter. | Giới hạn pin có thể dừng bộ lọc. | khớp |
| 174 | attn_data_saver | Data Saver may block YTFocus. | Trình tiết kiệm dữ liệu có thể chặn YTFocus. | khớp |
| 175 | attn_lockdown | Network is blocked while the filter is off. | Mạng bị chặn khi bộ lọc tắt. | khớp |
| 176 | attn_cert_missing | Missing. Tap to install. | Chưa có. Chạm để cài. | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 177 | attn_cert_untrusted | Not trusted by the browser. Tap to fix. | Trình duyệt chưa tin. Chạm để sửa. | khớp |
| 178 | cert_reinstall | Install again | Cài lại | khớp |
| 179 | a11y_expanded | expanded | đã mở rộng | khớp |
| 180 | a11y_collapsed | collapsed | đã thu gọn | khớp |
| 181 | vpn_try_again | Try again | Thử lại | khớp |
| 182 | setup_vpn_settings | Open VPN settings | Mở cài đặt VPN | khớp |
| 183 | setup_allow_unrestricted | Open battery settings | Mở cài đặt pin | khớp |
| 184 | alert_lockdown_title | Network is blocked | Mạng bị chặn | khớp |
| 185 | alert_lockdown_text | YTFocus cannot start, and Android blocks connections without VPN. Tap to open VPN settings and turn the block off. | YTFocus không bật được và Android chặn kết nối khi không có VPN. Chạm để mở cài đặt VPN và tắt mục chặn. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
| 186 | vpn_cert_needed | Filter needs the certificate | Bộ lọc cần chứng chỉ | khớp |
| 187 | vpn_on_idle | On, nothing filtered yet | Đang bật, chưa lọc gì | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 188 | attn_proxy | Wi-Fi proxy detected: YouTube not filtered | Phát hiện proxy Wi-Fi: YouTube không được lọc | khớp |
| 189 | filters_reset_done | Filter list was reset | Đã đặt lại danh sách lọc | khớp |
| 190 | retry_action | Try again | Thử lại | khớp |
| 191 | attn_no_pages | No page filtered yet. Tap to check. | Chưa lọc trang nào. Chạm để kiểm tra. | khớp |
| 192 | attn_cert_expired | Certificate expired. Tap to fix. | Chứng chỉ đã hết hạn. Chạm để sửa. | khớp |
| 193 | attn_filters_failed | Not updated. Tap to try again. | Chưa cập nhật. Chạm để thử lại. | khớp |
| 194 | filters_updated | Filter list was updated | Đã cập nhật danh sách lọc | khớp |
| 195 | filters_title | Filter list | Danh sách lọc | khớp |
| 196 | home_cert_expired | Certificate expired. | Chứng chỉ đã hết hạn. | khớp |
| 197 | diag_title | Diagnostics | Chẩn đoán | khớp |
| 198 | diag_filter | Filter | Bộ lọc | khớp |
| 199 | diag_running | Running | Đang chạy | khớp |
| 200 | diag_stopped | Stopped | Đã dừng | khớp |
| 201 | diag_pages | Pages filtered | Số trang đã lọc | khớp |
| 202 | diag_hidden | Cards hidden | Số thẻ đã ẩn | khớp |
| 203 | diag_hidden_note | keyword %1$d, rules %2$d | từ khóa %1$d, quy tắc %2$d | khớp |
| 204 | diag_current | Current page | Trang hiện tại | khớp |
| 205 | diag_current_note | %1$d hidden | ẩn %1$d | khớp |
| 206 | diag_recent | Recent pages | Các trang gần đây | khớp |
| 207 | diag_sweeps | Scans | Số lần quét | khớp |
| 208 | diag_sweeps_note | last %1$d ms, average %2$d ms, max %3$d ms | lần cuối %1$d ms, trung bình %2$d ms, cao nhất %3$d ms | khớp |
| 209 | diag_last_block | Last blocked | Chặn gần nhất | khớp |
| 210 | diag_last_block_note | on %1$s, %2$s | trên %1$s, %2$s | khớp |
| 211 | diag_none | None yet | Chưa có | khớp |
| 212 | diag_export | Export log | Xuất log | khớp |
| 213 | diag_saved | Saved as %1$s | Đã lưu: %1$s | khớp |
| 214 | diag_save_failed | Could not save the log | Không lưu được log | khớp |
| 215 | diag_privacy | The file holds counts, timings, page types and the matched keyword only. No video titles, channel names, URLs, video ids or account data. It is saved in Downloads. | File chỉ có số đếm, thời gian, loại trang và từ khóa đã chặn. Không có tiêu đề video, tên kênh, URL, mã video hay dữ liệu tài khoản. File nằm trong thư mục Tải xuống. | khớp |
| 216 | diag_page_home | Home | Trang chủ | khớp |
| 217 | diag_page_search | Search | Tìm kiếm | khớp |
| 218 | diag_page_feed | Feed | Bảng tin | khớp |
| 219 | diag_page_watch | Video | Trang xem | khớp |
| 220 | diag_page_shorts | Shorts | Video ngắn | khớp (khác cách nói: VI bỏ Shorts) |
| 221 | diag_page_channel | Channel | Kênh | khớp |
| 222 | diag_page_playlist | Playlist | Danh sách phát | khớp |
| 223 | diag_page_other | Other | Khác | khớp |
| 224 | diag_ago_now | just now | vừa xong | khớp |
| 225 | diag_ago_s | %1$d s ago | %1$d giây trước | khớp |
| 226 | diag_ago_min | %1$d minutes ago | %1$d phút trước | khớp |
| 227 | diag_ago_h | %1$d h ago | %1$d giờ trước | khớp |
| 228 | topic_n_keywords#one | %d keyword | %d từ khóa | khớp |
| 229 | topic_n_keywords#other | %d keywords | %d từ khóa | khớp |
| 230 | topic_n_channels#one | %d channel | %d kênh | khớp |
| 231 | topic_n_channels#other | %d channels | %d kênh | khớp |
| 232 | home_cert_expiring#other | The certificate expires in %1$d days. Then a new one is made and you need to install it again. | Chứng chỉ hết hạn sau %1$d ngày. Khi đó YTFocus tạo chứng chỉ mới và bạn cần cài lại. | khớp (khác cách nói: VI thêm YTFocus; điều kiện có ở một bên: EN không, VI có) |
| 233 | attn_cert_expiring#other | Expires in %d days. | Hết hạn sau %d ngày. | khớp |
| 234 | status_n_more#other | %d more | thêm %d | khớp |
| 235 | home_pages_filtered#one | Filtered %1$d page since start. Last one %2$s. | Đã lọc %1$d trang từ lúc bật. Trang gần nhất: %2$s. | khớp |
| 236 | home_pages_filtered#other | Filtered %1$d pages since start. Last one %2$s. | Đã lọc %1$d trang từ lúc bật. Trang gần nhất: %2$s. | khớp |
| 237 | minutes_ago#one | %d minute ago | %d phút trước | khớp |
| 238 | minutes_ago#other | %d minutes ago | %d phút trước | khớp |
| 239 | status_json_skipped#one | Filtering skipped: %1$d response | Phản hồi chưa được lọc: %1$d | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 240 | status_json_skipped#other | Filtering skipped: %1$d responses | Phản hồi chưa được lọc: %1$d | khớp (khác cách nói: phủ định có ở một bên: EN không, VI có) |
| 241 | status_ech#other | %d connections used ECH and were not filtered. | %d kết nối dùng ECH nên không được lọc. | khớp (khác cách nói: điều kiện có ở một bên: EN không, VI có) |
