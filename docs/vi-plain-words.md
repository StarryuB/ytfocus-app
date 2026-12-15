# VI plain words on the 4 Setup steps

Base: 3fb1a934 (z20: e6d8c07b). Not compiled, not run (gradle closed). Line counts are from a Pillow replica (Inter variable font, greedy wrap): tools only measure, the real wrap is Compose's.

## Read as a grade-11 user, no technical background
Texts read: setup_t1..t4, setup_b1..b4, the certificate steps (setup_cert_steps, setup_cert_steps_14, ca_steps_honor), cert_admin_hint, cert_install_failed, vpn_denied, vpn_failed.

| Term | Where | Explained? | Decision |
|---|---|---|---|
| VPN | step 3 (b3 had none; vpn_denied, vpn_failed use it) | no | FIXED: b3 now "Android hỏi một lần về VPN (kết nối trên máy bạn). Chạm OK." The VPN is local (README "How it works": VpnService to 127.0.0.1:8964). |
| chứng chỉ | step 2 (t2, b2) | not in the step; cert_body says "Chỉ lưu trên máy bạn" | NOT changed (proposal below) |
| CA ("Chứng chỉ CA") | cert steps | no, but it is the exact label the user must tap in Android | keep: it is the system label; explaining it does not help the user find it |
| DNS, proxy | not in the 3 steps (DNS only in cert_cromite_hint, "Sử dụng DNS bảo mật" is Chrome's own label) | n/a | none |
| Không hạn chế, Chạm OK, khóa màn hình | b4, b3, cert steps | system labels or everyday words | none |

## Size (15sp is BodySp in SetupScreen; LinesAtLargeFontTest uses 13sp, 328dp, 3 lines)
| text | 13sp 328dp 1.0 / 2.0 | 15sp 256dp (320dp screen) 2.0 |
|---|---|---|
| b3 now | 1 / 2 | 2 |
| b3 new | 2 / 3 | 4 |
Within the test cap (3). Note for the coordinator: the test measures at 13sp but SetupScreen draws the body at BodySp = 15; at 15sp, 256dp, 2.0 the new b3 is 4 lines (b4 was already 4). The body label has no line cap (lines = MAX), so nothing is cut.

## Proposals not applied (not sure, or do not fit)
| key | now | proposal | why not applied |
|---|---|---|---|
| setup_b2 | Để YTFocus chỉ lọc youtube.com. | Chứng chỉ giúp trình duyệt tin YTFocus để lọc youtube.com. Chỉ lưu trên máy bạn. | 5 lines at 2.0 (over the cap 3 at 13sp: 4); the shorter form drops the meaning "only youtube.com" that EN keeps. Wording is the owner's. |
| setup_b4 | Đặt YTFocus là Không hạn chế để Android không tắt. | Đặt YTFocus là Không hạn chế để Android không tắt ứng dụng này khi chạy nền. | 4 lines at 2.0 at 13sp, over the cap 3. Already has no jargon. |
| cert steps | "Chứng chỉ CA" | add a gloss for CA | longer note; the label is what the user must match |

## Pins
ViPlainWordsTest: the new b3 text, b1/b2/b4 unchanged, b3 length cap 62 characters (the longest that still takes 3 lines at the test rule).

## Not checked
Real Compose wrap; how the dialog text of Android's VPN request reads on each device.
