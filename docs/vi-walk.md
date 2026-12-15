# Duyệt chuỗi tiếng Việt theo thứ tự màn hình

Nền: 99113ed1 (z20: 642691a6) (z18 + label-apply). Duyệt toàn bộ values-vi/strings.xml cạnh values/strings.xml, docs/GUIDE.vi.md, RELEASE_NOTES_1.0.vi.md, RC_CHECKLIST.vi.md, KNOWN_LIMITS.vi.md. Chưa chạy gradle, chưa nghe/xem trên máy. Độ dài là mô hình Pillow (Inter 13sp, cột 256dp là màn 320dp, hệ số chữ 1.0 và 2.0), lệch khoảng 3% cao.

## A. Đã sửa (chắc chắn, có pin trong ViWalkTest)

| # | Chỗ | Trước | Sau | Lý do |
|---|---|---|---|---|
| A1 | docs/GUIDE.vi.md mục 5 và đoạn "DNS ... trong trình duyệt" | "DNS an toàn", "Tắt Secure DNS", "Sử dụng DNS an toàn", "nhà cung cấp DNS an toàn riêng" | "DNS bảo mật", "Tắt DNS bảo mật", "Sử dụng DNS bảo mật", "nhà cung cấp DNS bảo mật riêng" | Ứng dụng nói "DNS bảo mật bị chặn" (StringsNamingTest pin). Menu Chrome tiếng Việt là "Sử dụng DNS bảo mật" (Chrome Help, support.google.com/chrome/answer/10468685?hl=vi). README gọi bằng ba tên khác nhau. |
| A2 | KNOWN_LIMITS.vi.md dòng 12 | "Chặn kết nối khi không có VPN" | "Chặn các đường kết nối không qua VPN" | Thuật ngữ đã chốt (README.vi, RC_CHECKLIST.vi, DocTermsTest). |

Không sửa strings.xml trong cây vá này (chữ trong ứng dụng là quyết định của the owner).

## B. Đề xuất chữ trong ứng dụng (the owner quyết, chưa áp dụng)

Theo thứ tự màn hình.

### Home
| # | Khóa | Hiện tại | Vấn đề | Đề xuất |
|---|---|---|---|---|
| B1 | status_doh_hint | Nếu “Use secure DNS” trong trình duyệt đặt nhà cung cấp tùy chỉnh, hãy tắt hoặc chọn “Automatic”. | Trộn Anh-Việt. Chrome tiếng Việt hiện “Sử dụng DNS bảo mật” (nguồn Chrome Help vi). Nhãn chế độ tự động bằng tiếng Việt chưa tìm thấy nguồn (trang chỉ nói "chế độ tự động"). ViTerminologyTest (secureDnsLabelHasOneSpellingAndIsQuoted, dòng 75 đến 83) đang đòi giữ “Use secure DNS”, nên đổi là đổi quyết định cũ. | “Sử dụng DNS bảo mật” cho nhãn Chrome (có nguồn). “Automatic” giữ nguyên đến khi có nguồn. Cần sửa cả test. Cùng vấn đề ở cert_cromite_hint (“Use secure DNS”). |
| B2 | alert_lockdown_text | ...Chạm để mở cài đặt VPN và tắt chặn. | "tắt chặn" cụt. | "...và tắt mục chặn." (hoặc "tắt việc chặn"). |
| B3 | topics_only | Chỉ hiện: %1$d | Số không có đơn vị (số chủ đề). EN cũng là "Only: %1$d". | Giữ. Thêm "chủ đề" làm hàng giá trị rộng thêm, trái giới hạn 320dp đã quyết (LinesAtLargeFontTest.topicsRowValueLeavesRoomForTheTitle). |
| B4 | status_n_more#other | thêm %d | Không có danh từ. Đọc được trong ngữ cảnh dòng Trạng thái. | Giữ. |

### Setup 1 đến 4
| # | Khóa | Hiện tại | Vấn đề | Đề xuất |
|---|---|---|---|---|
| B5 | setup_cert_steps và ca_steps_honor | "Nếu được hỏi, đặt khóa màn hình trước." và "Nếu được hỏi, hãy đặt khóa màn hình trước." | Cùng câu, một có "hãy", một không. Trong file cũng lẫn: "Hãy mở ứng dụng", "Hãy viết từ khóa" có "hãy"; các câu hướng dẫn bước (setup_b*) không có. | Chọn một. Đề xuất bỏ "hãy" ở câu hướng dẫn ngắn và giữ ở lời nhắc dài; hoặc thêm "hãy" vào setup_cert_steps cho khớp ca_steps_honor. |
| B6 | setup_allow_unrestricted | Cho phép không hạn chế | Nút bước 4 giờ mở trang thông tin ứng dụng (D1), nhãn không nói mở đâu. EN cùng vấn đề ("Allow unrestricted"). | "Mở cài đặt pin" / "Open battery settings". Cần đổi cả EN, và SetupFixTest.stepFourButtonSaysAllowUnrestricted chỉ pin tên khóa nên không vỡ. |
| B7 | cert_install_failed (VI) | ... Trên Samsung, tìm “Install from device storage”. | Nhãn tiếng Anh trong câu tiếng Việt; Samsung chạy tiếng Việt sẽ không thấy chữ này. Chưa tìm thấy nhãn Samsung tiếng Việt. | Giữ đến khi có nguồn nhãn Samsung tiếng Việt, hoặc bỏ câu VI. |

### Topics (Chủ đề)
| # | Khóa | Hiện tại | Vấn đề | Đề xuất |
|---|---|---|---|---|
| B8 | t_hideChat so với blocks_group_comments | "Ẩn chat trực tiếp" so với "Bình luận và trò chuyện" | Cùng khái niệm, hai từ: "chat" và "trò chuyện". Trò chuyện trực tiếp là cách YouTube tiếng Việt gọi live chat (chưa kiểm nguồn). | "Ẩn trò chuyện trực tiếp", hoặc đổi nhóm sang "Bình luận và chat". |
| B9 | t_hideMixes | Ẩn Mix | "Mix" giữ tên riêng của YouTube; ổn nếu nhãn YouTube tiếng Việt cũng là "Mix" (chưa kiểm). | Giữ. |
| B10 | t_hideHome | Ẩn bảng tin | Nhóm gọi là "Trang chủ và tìm kiếm", mục gọi là "bảng tin". Hai tên cho một chỗ. | "Ẩn nội dung trang chủ" (khớp t_redirectHomeToSubs dùng "Trang chủ"). |

### Settings và Status
| # | Khóa | Hiện tại | Vấn đề | Đề xuất |
|---|---|---|---|---|
| B11 | status_page_skipped | Trang hiển thị chưa được lọc: %1$d | Đủ ngữ cảnh (có dấu hai chấm và số). | Giữ. |
| B12 | attn_proxy | Phát hiện proxy Wi-Fi: ... | "proxy" là từ mượn dùng nhất quán trong README.vi. | Giữ. |

### Thông báo
Không thấy câu cụt hay trộn ngôn ngữ trong notif_*, alert_*. alert_noalarm_title "Tự bật lại đang tắt" đọc được nhưng gần với EN "Auto-restart is off"; giữ.

## C. Độ dài ở 320dp (cột 256dp)

Chuỗi VI dài hơn 2 dòng ở cỡ chữ 1.0 (mô hình). Các chuỗi có giới hạn trong test đã được test bảo vệ (home_* tối đa 3 ở 1.0 và 5 ở 2.0, attn_* tối đa 4, setup_b* tối đa 3). Cột "giới hạn" cho biết có Label bị chặn dòng hay không (Int.MAX_VALUE nghĩa là xuống dòng, không cắt).

| Khóa | Dòng ở 1.0 / 2.0 |
|---|---|
| keywords_help | 4 / 9 |
| alert_noalarm_text (thông báo hệ thống, rộng khác cột 256dp) | 4 / 7 |
| topic_syntax_hint | 10 / 20 |
| kw_warn_glued_bang, kw_warn_exclusion_only | 3 / 6, 3 / 7 |
| home_private_dns_strict | 3 / 6 |
| home_cert_paused | 3 / 4 |
| home_no_pages_warn | 3 / 7 |
| home_canary | 3 / 6 |
| home_cert_expiring#other | 3 / 5 |
| status_doh_hint | 3 / 6 |
| cert_admin_hint | 3 / 6 |
| cert_cromite_hint | 6 / 13 |
| cert_install_failed | 4 / 7 |
| cert_remove | 3 / 5 |
| alert_lockdown_text (thông báo) | 3 / 6 |

Đáng chú ý: topic_syntax_hint 10 dòng ở 1.0 và 20 ở 2.0 là chuỗi dài nhất; nó là gợi ý cú pháp có nút mở/đóng nên có thể chấp nhận, nhưng chưa kiểm xem trang Chủ đề có cuộn được ở cỡ 2.0 không. home_* vượt 2 dòng nhưng nằm trong giới hạn 3 và 5 đã pin.

## D. Không tìm thấy lỗi

- Không có placeholder lệch giữa EN và VI (pair.py kiểm %d, %s, %1$d...).
- Không có chuỗi VI nào còn là bản EN chưa dịch (trừ các nhãn trong dấu ngoặc kép đã nêu ở B1 và B7).
- Số nhiều: VI chỉ có "other", đúng quy tắc tiếng Việt.
- Các trích dẫn nhãn ứng dụng trong docs/GUIDE.vi.md, RELEASE_NOTES_1.0.vi.md, RC_CHECKLIST.vi.md khớp strings.xml, trừ A1 và A2 đã sửa (kiểm bằng script so khớp chuỗi trong ngoặc kép).

## E. Chưa kiểm

Chưa xem màn hình thật; chưa nghe TalkBack; chưa kiểm nhãn YouTube tiếng Việt cho "Mix" và "live chat"; chưa kiểm nhãn Chrome tiếng Việt cho chế độ "Tự động".

## F. Đã áp dụng (quyết định của the owner qua coordinator)

| Mục | Thay đổi | Pin |
|---|---|---|
| B1 | VI status_doh_hint, cert_cromite_hint và docs/GUIDE.vi.md dòng 28: “Use secure DNS” thành “Sử dụng DNS bảo mật” (Chrome Help vi). “Automatic” giữ tiếng Anh trong ngoặc kép. EN giữ “Use secure DNS”. ViTerminologyTest.secureDnsLabelHasOneSpellingAndIsQuoted sửa cùng lúc: EN đòi nhãn Anh, VI đòi nhãn Việt, và không chuỗi VI nào còn “Use secure DNS”. | ViWalkApplyTest.vietnameseNamesChromesVietnameseSecureDnsLabel; ViTerminologyTest |
| B2 | alert_lockdown_text VI kết thúc "...và tắt mục chặn." | lockdownAlertEndsWithAWholePhrase |
| B3 | Giữ "Chỉ hiện: N". | không đổi |
| B5 | "Nếu được hỏi, hãy đặt khóa màn hình trước." ở setup_cert_steps, setup_cert_steps_14, ca_steps_honor (VI). | screenLockReminderIsWorded_theSameInBothCertificateSteps |
| B6 | setup_allow_unrestricted: EN "Open battery settings", VI "Mở cài đặt pin". docs/vi-largefont-check.md câu về nút bước 4 cập nhật. | stepFourButtonSaysItOpensBatterySettings |
| B7, B8, B10 | Giữ. | không đổi |

Đo (Pillow, Inter, cột 256dp = màn 320dp): status_doh_hint 3 và 6 dòng (1.0 và 2.0, không đổi); cert_cromite_hint 6 và 13 (không đổi); setup_cert_steps 6 và 12, setup_cert_steps_14 10 và 19 (không đổi, nhãn Label không giới hạn dòng); alert_lockdown_text (thông báo hệ thống, rộng khác cột 256dp) 3 và 6 thành 3 và 7 ở 2.0, thêm một dòng vì thêm chữ "mục". Nút bước 4 (BigButton, cỡ chữ giả định 16sp, chưa kiểm đúng cỡ): VI 2 thành 1 dòng ở 2.0 trong 256dp và 296dp; EN 2 thành 2 (256dp) và 1 thành 2 (296dp). Nút xuống dòng, không bị cắt.
