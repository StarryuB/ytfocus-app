# TalkBack test plan for a real phone

How to check YTFocus with TalkBack on a physical phone, screen by screen: what TalkBack must say, in what order focus moves, and which gestures to try. Every quoted sentence is the exact string the app ships, in English and in Vietnamese, and tools/talkback-plan-test.js checks each quote against strings.xml.

This plan has not been run on a phone or with TalkBack yet. This is what the code gives TalkBack; the plan says what to listen for, not what was heard. Run it once in English and once in Vietnamese.

## Gestures used in every section

- Swipe right: move to the next item. Swipe left: back to the previous one.
- Double-tap: activate the focused item (button, row, switch, radio).
- Two-finger drag: scroll.
- Swipe up then down in one motion: read the screen from the top.
- System dialogs (notification permission, certificate install, VPN consent, battery exemption) are Android screens, not YTFocus. They are out of scope here.

## Setup (first run, five steps)

What TalkBack must say: the progress bar carries a spoken state, EN "Step %1$d of %2$d" / VI "Bước %1$d trong %2$d", so moving a step announces it. Each step speaks its title as a heading, then its body text, then the main button, then the skip link where there is one.

- Step 1: title "Allow notifications" / "Cho phép thông báo", main button "Allow" / "Cho phép", skip "Not now" / "Để sau".
- Step 2 (certificate): title "Install the certificate" / "Cài chứng chỉ", main button "Open settings" / "Mở cài đặt", skip "Not now" / "Để sau".
- Step 3 (VPN): title "Turn on the filter" / "Bật bộ lọc", main button "Turn on" / "Bật"; if the consent was denied the retry link is "Try again" / "Thử lại".
- Step 4 (battery): title "Keep it running" / "Giữ ứng dụng chạy nền", main button "Open battery settings" / "Mở cài đặt pin", skip "Not now" / "Để sau".
- Step 5: title "All set" / "Xong rồi", button "Done" / "Xong".

Focus order per step: heading, body, main button, skip. A step change moves focus to the new first button.

Try: swipe right through every step; double-tap the main button on each; on step 5 double-tap the finish button and land on Home.

## Home

What TalkBack must say, in swipe order from the top:

- The status line, one merged announcement: EN "Filter is off" or "Filter is on" / VI "Bộ lọc đang tắt" or "Bộ lọc đang bật".
- The main button: EN "Turn filter on" or "Turn filter off" / VI "Bật bộ lọc" or "Tắt bộ lọc".
- When the filter failed to start: an error line plus one action (conditional, only then present).
- An attention card when something needs it, for example EN "Missing. Tap to install." / VI "Chưa có. Chạm để cài.".
- Rows, each spoken as name, value, button: "Hide page elements" / "Ẩn thành phần trang", "Block by keyword" / "Chặn theo từ khóa", "Topics" / "Chủ đề" (a number after the name is a count), then "Certificate" / "Chứng chỉ" with the spoken state "Checking", "Installed" or "Needs attention" / "Đang kiểm tra", "Đã cài" or "Cần chú ý", then "Always-on VPN" / "VPN luôn bật" with "Off" or "On" / "Đang tắt" or "Đang bật", then "Language" / "Ngôn ngữ" with "English" or "Tiếng Việt".
- After a retried filter refresh, one announcement: EN "Filter list was updated" / VI "Đã cập nhật danh sách lọc".

Focus order: status line, main button, [error line + one action when a start error shows], attention card, the three section rows, then the certificate, always-on and language rows. The chevron and tick glyphs on rows are silent; the certificate row speaks its state instead.

Try: swipe right through all rows; double-tap the main button and hear the status line change; double-tap the certificate row to open the Certificate page; two-finger scroll on a small screen.

## Status

What TalkBack must say: first the back button "Back" / "Quay lại", then the heading "Status" / "Trạng thái", then one row per notice. With nothing to report: EN "Nothing to report." / VI "Không có gì cần báo.".

Focus order: back button, heading, rows top to bottom.

Try: swipe right through the rows; double-tap the back button to return Home.

## Topics

What TalkBack must say: back button "Back" / "Quay lại", heading "Topics" / "Chủ đề", then your own topic rows, each with its mode note EN "Show only" or "Hide" / VI "Chỉ hiện" or "Ẩn". A topic with nothing in it adds EN "Empty" / VI "Trống". Then the presets under the heading "Presets" / "Mẫu có sẵn", each spoken with "Add" or "Added" / "Thêm" or "Đã thêm", and the last row "Add topic" / "Thêm chủ đề".

The editor, in swipe order: heading "Topic" / "Chủ đề", heading "Name" / "Tên" with its edit box, the two radios "Show only" / "Chỉ hiện" and "Hide" / "Ẩn" spoken as radio buttons with selected on the active one, the switch spoken as EN "Turn on topic %1$s" / VI "Bật chủ đề %1$s" with the topic name filled in (an empty topic instead speaks its reason, EN "Empty, add a keyword to turn on" / VI "Trống, thêm từ khóa để bật"), then "Delete topic" / "Xóa chủ đề", the headings "Keywords" / "Từ khóa" and "Channels" / "Kênh" each with an edit box, and the last row "Keyword syntax" / "Cú pháp từ khóa" spoken with "collapsed" or "expanded" / "đã thu gọn" or "đã mở rộng". Deleting a topic announces EN "Deleted %1$s" / VI "Đã xóa %1$s" and offers "Undo" / "Hoàn tác".

Focus order on the editor: name, mode radios, switch, delete, keywords, channels, syntax row.

Try: double-tap the switch and each radio; double-tap an edit box and type with the on-screen keyboard, then swipe left to leave the box; double-tap the syntax row and hear expanded; delete a topic and listen for the announcement and the undo button.

## Settings

What TalkBack must say: back button "Back" / "Quay lại", heading "Language" / "Ngôn ngữ", the two radios "English" / "English" and "Tiếng Việt" / "Tiếng Việt" with selected on the current one, then "Reset filter list" / "Đặt lại danh sách lọc". Resetting announces EN "Filter list was reset" / VI "Đã đặt lại danh sách lọc" and shows "Undo" / "Hoàn tác".

Focus order: back button, heading, English, Vietnamese, reset.

Try: double-tap a radio and hear the UI language change on the next items; double-tap reset and swipe right to the undo button.

## Certificate

What TalkBack must say: back button "Back" / "Quay lại", heading "Certificate" / "Chứng chỉ", the removal note "To remove it: Encryption & credentials, then User credentials, then YTFocus CA, then Remove." / "Để gỡ: Mã hóa và thông tin xác thực, rồi Thông tin xác thực người dùng, rồi YTFocus CA, rồi Gỡ.", the expiry line EN "Expires %1$s" / VI "Hết hạn %1$s" with the date filled in, and the main button EN "Install certificate" or "Install again" / VI "Cài chứng chỉ" or "Cài lại". A failed export adds the polite live text EN "Could not save the certificate file to Downloads. Try again." / VI "Không lưu được tệp chứng chỉ vào Tải xuống. Thử lại.".

Focus order: back button, heading, body, expiry, button, hints.

Try: swipe right through the page; double-tap the button (the install dialog is an Android screen).

## What this plan does not say

This page is not a record of a device run. The quotes come from strings.xml, checked by tools/talkback-plan-test.js; the focus orders come from the composition order in the layout code; TalkBack itself has not spoken any of it back to us.
