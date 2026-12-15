# English strings, README and release notes: audit

Read on fefe9776: app/src/main/res/values/strings.xml (EN, with values-vi side by side), docs/GUIDE.md, docs/RELEASE_NOTES_1.0.md. Behavior claims were checked against code (Config.isIgnored, KeywordText.MAX_LINES and MAX_LINE_CHARS, CA validity and warning days). Gradle has not been run: every result is by reading and by aspell (en_US) plus grep.

## Fixed (pinned by DocEnSpellingTest)

| Where | Was | Now |
|---|---|---|
| docs/GUIDE.md:140 | "is not recognised there" | "is not recognized there" (all other text is US spelling) |

## Checked, no error

- Spelling: aspell finds only product, protocol and tool names, and the two British words listed below. No typos.
- Promises against code: t_ignored_reason and t_redirectNote ("Hide Subscriptions page is off while this is on"): only hideSubscriptions is ignored when redirectHomeToSubs is on (FilterConfig.isIgnored). kw_truncated ("first 2000 lines, 200 characters each"): MAX_LINES 2000, MAX_LINE_CHARS 200. home_cert_expiring ("a new one is made"): the CA is regenerated after it ends (Certs.kt, validity 730 days, warning 30 days). cert_body and setup_b2 ("youtube.com only", "stays on your phone"): the CA is limited by Name Constraints and nothing uploads it.
- Placeholders: EN and VI have the same %d and %s in every string; the plural "one" form exists only in EN where VI has one form, as expected.

## Not changed, for the owner to decide

| # | Where | Now | Proposal | Why |
|---|---|---|---|---|
| 1 | strings.xml cert_admin_hint; docs/GUIDE.md:27 | "greyed out" | "grayed out" | British spelling next to US spelling everywhere else. It is a user-visible string, so listed only |
| 2 | strings.xml topics_only | "Only: %1$d" | "Only show: %1$d" (as preset_only_show) | VI says "Chỉ hiện: %1$d", EN drops the verb and reads as a bare label |
| 3 | strings.xml setup_b4 | "So Android does not stop the filter." | add what to choose, as VI does: "Choose Unrestricted so Android does not stop the filter." | VI says "Chọn Không hạn chế để Android giữ ứng dụng" and EN gives no instruction. The button right below is setup_allow_unrestricted, so EN works, but the two differ in meaning |
| 4 | strings.xml attn_data_saver | EN "Data Saver may block YTFocus." | VI "Trình tiết kiệm dữ liệu có thể chặn." has no YTFocus | VI is shorter than EN; README.vi calls it "Tiết kiệm dữ liệu" while the string says "Trình tiết kiệm dữ liệu": one name in both |
| 5 | strings.xml topic_syntax_hint | "Prefix = for a whole word, ^ for starts with." | "Prefix = for a whole word, ^ for a title that starts with it." | "for starts with" is not a phrase |
| 6 | strings.xml t_showOnChannels | "Show-only on channel pages" | needs the owner: the hyphen reads as a noun. VI "Chỉ hiện trên trang kênh" | meaning depends on what the toggle does (docs/GUIDE.md:59) |
| 7 | docs/GUIDE.md, RELEASE_NOTES | "toggles" (README, 2) and "switches" (README 4, notes 2) for the same 29 controls | pick one | Same thing under two names. DocTogglesTest and DocClaimsTest may pin one of them: check before changing |
| 8 | RELEASE_NOTES lines 15 and 49 | "After 3 failed secure connections in 5 minutes" | "After 3 failed TLS handshakes in 5 minutes" | The VI notes already say "bắt tay TLS"; "secure connections" is vague |
| 9 | Terms | "Always-on VPN" (title) and "Block connections without VPN" (Android's name) | keep both | They are two different Android settings; README and notes use each name for the right one. Consistent |
| 10 | Terms | "CA certificate" (Android's menu label), "certificate" (everywhere else), "YTFocus CA" (the name shown in the user credentials list) | keep | Each is used for a different thing. Consistent |

## Applied (the owner decided)

| # | Change | Pin |
|---|---|---|
| 1 | cert_admin_hint EN and docs/GUIDE.md:27: "greyed out" to "grayed out" | DocEnApplyTest.grayedOut |
| 3 | setup_b4 says the same in EN and VI, from the real flow: the step-4 button opens Android's battery settings (ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), so the body tells what to set there. EN "Set YTFocus to Unrestricted so Android does not stop it." VI "Đặt YTFocus là Không hạn chế để Android không tắt." (README and README.vi already say Unrestricted / Không hạn chế). Which label the Android version shows in that list was not checked on a device | DocEnApplyTest.stepFourBodyIsTheSameInBothLanguages |
| 4 | VI attn_data_saver "Trình tiết kiệm dữ liệu có thể chặn YTFocus."; docs/GUIDE.vi.md says "Trình tiết kiệm dữ liệu" in both places (DocHomeOrderTest follows) | DocEnApplyTest.dataSaverHasOneNameAndNamesYtfocus (ViTerminologyTest already pins the name in strings) |
| 7 | "toggles" for the 29 controls in docs/GUIDE.md and RELEASE_NOTES_1.0.md. "button or switch" (README:45) stays, it is Android's switch widget | DocEnApplyTest.togglesNotSwitches |
| 8 | RELEASE_NOTES lines 15 and 49: "failed TLS handshakes" | DocEnApplyTest.tlsHandshakes |

Kept as they are (the owner): 5 (topic_syntax_hint), 6 (t_showOnChannels).

## Not applied: 2 (topics_only EN "Only show: %1$d")

LinesAtLargeFontTest.topicsRowValueLeavesRoomForTheTitle needs value + 10 dp gap + longest title word <= 256 dp on a 320 dp screen at 2.0. By the Pillow model: "Only: 99  ›" 242 dp (passes), "Only show: 99  ›" 326 dp (fails by about 70 dp, and 215 dp at 1.3 passes). The VI "Chỉ hiện: 99  ›" is 263 dp in the same model and the test passes today, so the model reads about 3% high; the 70 dp gap is far beyond that. The value is also capped at 140 dp and 2 lines in Entry, so in the app it would wrap to two lines instead of cutting, but that is not what the test checks. Left as "Only: %1$d" until the owner picks: a shorter wording, or relax the test to the wrapped layout.

## Decision on topics_only (2)

Decided by the owner via the coordinator: keep "Only: %1$d". The test LinesAtLargeFontTest.topicsRowValueLeavesRoomForTheTitle protects a real limit, so the longer "Only show: %1$d" is not used.
