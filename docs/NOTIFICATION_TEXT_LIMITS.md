# Notification text limits

Estimate from the "Notifications" section of tools/vi-largefont-measure.py (Pillow, 14 sp, column = screen width minus 80 dp, title column 24 dp narrower for the expand arrow). It is not a device run.

How the system draws these notices:
- Collapsed: the title is one line and the text is one line, each ellipsized. The framework text view for the collapsed text is single line; the expanded big-text view is not (android.googlesource.com, core/res/res/layout/notification_template_material_big_text.xml: singleLine false).
- Expanded: BigTextStyle wraps the full text. The app sets BigTextStyle with the full text on every alert (ids 2 to 7). The exact line limit is chosen by the system from the available height and is not read from a source here, so the expanded numbers below use a 200 dp budget as an estimate.

Findings, English and Vietnamese, six alerts:
- The collapsed text line shows 13 to 36 characters at 320 dp. The first sentence is longer in every alert except the Vietnamese "Bật lại YTFocus" text at font 1.0, so the line is always cut. The meaning is carried by the title, and the text is read expanded or by tapping.
- The title fits whole at font 1.0 and 1.3 on 320 and 360 dp. At font 2.0 the last word of the title is cut in 12 of 24 cases: 7 at 320 dp (for example "YTFocus filter" without "stopped", "Network is bl") and 5 at 360 dp. Only one is Vietnamese ("Thiếu trình du" at 320 dp); the other 11 are English.
- Expanded at 320 dp and font 2.0, the long texts (no-alarm, lockdown, no-browser, IPv4) are 6 to 8 lines, about 235 to 314 dp, over the 200 dp budget. Their last sentence is the action ("Tap to try again", "Switch to a network with IPv4"), so the system may cut it there.
- Nothing is cut at font 1.0 in the expanded view.

No code change: the code already sets the full text as the big text and a title and text for each alert. A shorter title or text would be a new string, so it is not made here.
