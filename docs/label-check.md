# Android system label check

Scope: every place our strings and docs name a label from Android's own Settings, compared with the real label. Doc and proposals only. No string, README or test was changed.

Base: 6fa85f7a (z20: 8ecffcd3) (contains z18 fefe9776). Nothing here was seen on a device. The sources are listed at the end; "AOSP" means the Settings app source (res/values/strings.xml, res/values-vi/strings.xml) at the tags android-11.0.0_r1, 12, 13, 14, 15 on github.com/aosp-mirror/platform_packages_apps_settings. Samsung and Honor labels come from web pages, not from source, and are weaker.

## 1. Table of real labels (English)

| What | Android 11 | Android 12-13 | Android 14-15 (Pixel) | Samsung One UI (5 and later) |
|---|---|---|---|---|
| Top menu to the certificate page | Security > Advanced > Encryption & credentials (security_settings_title, advanced_security_title "Advanced", encryption_and_credential_settings_title) | 12: Security > Advanced settings; 13: Security > "More security settings" (security_advanced_settings) > Encryption & credentials | Security & privacy > "More security & privacy" > Encryption & credentials. Source: AOSP has both strings "More security settings" (security_advanced_settings) and "More security & privacy" (more_security_privacy_settings); a user report for Pixel 6a, Android 14 gives the second (news.ycombinator.com/item?id=39913555) | Settings > Security and privacy > More security settings > Credential storage > Install from device storage > CA certificate (helpdesk.musharaka.sa page) |
| Install entry | "Install a certificate" (credentials_install) | same | same | "Install from device storage" |
| Certificate type | "CA certificate" (ca_certificate); the others are "VPN & app user certificate" and "Wi-Fi certificate" | same | same | "CA certificate" |
| Warning button | "Install anyway" (certificate_warning_install_anyway) | same | same | not confirmed |
| Remove | Encryption & credentials > "User credentials" (user_credentials) | same | same | not confirmed |
| Battery, the list opened by ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS | "Battery optimization" (high_power_apps); rows say "Not optimized" / "Optimized" (high_power_filter_on) | same | same | same list exists; Samsung also has App info > Battery |
| Battery, App info page | no "Unrestricted" in 11 | App info > Battery > "Unrestricted" / "Optimized" / "Restricted" (manager_battery_usage_*_title) | 14: App info > "App battery usage" > "Unrestricted" (filter_battery_unrestricted_title); 15 adds "Allow background usage" | Apps > app > Battery > Unrestricted (9to5google.com/2023/02/17/galaxy-phone-unrestricted-access/) |
| Data Saver | "Data Saver" (data_saver_title) | same | same | "Data saver" under Connections > Data usage |
| Data Saver per-app switch | "Unrestricted data usage" (unrestricted_app_title) | same | 14: "Unrestricted data usage"; 15: "Unrestricted mobile data usage", summary "Allow unrestricted mobile data access when Data Saver is on" | "Allowed to use data while Data saver is on" (list), or app > Mobile data > "Allow app while Data saver on" (itechguides.com page) |
| VPN | "Always-on VPN" (vpn_menu_lockdown) and "Block connections without VPN" (vpn_require_connection) | same | same | same |
| Private DNS | Not in the Settings strings file we fetched. Pixel: Network & internet > Private DNS (Android Police) | | | Connections > More connection settings > Private DNS (androidpolice.com/how-to-change-your-phones-dns-to-google-or-cloudflare) |
| Samsung APK block | | | | Auto Blocker (Settings > Security and privacy > Auto Blocker); already marked untested in README |

## 2. Vietnamese labels (AOSP values-vi, Android 11, 14, 15)

| Label | AOSP Vietnamese | Our string |
|---|---|---|
| Encryption & credentials | Mã hóa và thông tin xác thực | same |
| Install a certificate | Cài đặt chứng chỉ | same |
| CA certificate | Chứng chỉ CA | same |
| Install anyway | Vẫn cài đặt | same |
| User credentials | Thông tin xác thực người dùng | "Thông tin xác thực của người dùng" (DIFFERENT, see D4) |
| Unrestricted (battery) | Không hạn chế | same |
| Battery optimization / Not optimized | Tối ưu hóa pin / Không được tối ưu hóa | not used |
| Data Saver | Trình tiết kiệm dữ liệu | same since the last apply |
| Unrestricted data usage | Sử dụng dữ liệu không hạn chế (15: "Sử dụng dữ liệu di động không bị hạn chế") | not used |
| Always-on VPN | VPN luôn bật | same |
| Block connections without VPN | Chặn các đường kết nối không qua VPN | "Chặn các đường kết nối không qua VPN" (DIFFERENT, see D5) |
| Security & privacy | Bảo mật và quyền riêng tư | same |
| More security settings | Chế độ cài đặt bảo mật khác | "Cài đặt bảo mật khác" (DIFFERENT, see D3) |
| More security & privacy | Các chế độ khác về bảo mật và quyền riêng tư | not used |
| Private DNS | not in the fetched file | "DNS riêng tư" (unverified) |

## 3. Where we name a system label (file:key)

- values/strings.xml and values-vi: setup_b4, setup_cert_steps, setup_cert_steps_14, ca_steps_honor, cert_admin_hint, cert_install_failed, cert_remove, always_on_title, home_private_dns_strict, status_doh_hint, attn_battery, attn_data_saver.
- docs/GUIDE.md lines 23 to 35, 75, 78 to 79, 111; docs/GUIDE.vi.md the same sections.
- docs: TESTED-LOG.md 58, 108, 132 to 148, 157; device-checks.md 24, 58, 269 to 271; rig-automation-notes.md 14 to 17; RELEASE_NOTES_1.0.md 41, 42, 52 and the .vi file; BROWSERS.md 23.
- Tests that pin these names: CaPathsTest, CaInstallFlowModelTest (lines 189 to 190), ViTerminologyTest, DocViStringsTest, DocTermsTest, DocViUiQuotesTest, DocEnApplyTest, DocViApplyTest, DocHomeOrderTest.

## 4. Differences found (ours vs the real label)

D1. setup_b4 says "Unrestricted", but the button on that step (SetupScreen.kt:193, ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) opens the "Battery optimization" list, whose values are "Not optimized" / "Optimized" on every version. "Unrestricted" is on the App info battery page (Android 12 and later, and Samsung). The Home action for the same topic (HomeScreen.kt:569, ACTION_APPLICATION_DETAILS_SETTINGS) opens App info, so attn_battery and "Unrestricted" fit there. On Android 11 there is no "Unrestricted" at all. README step 4 and the release notes repeat "Unrestricted". This is the one that can send a user to a label that is not on the screen they land on.
  Options for the owner: (a) change the step 4 button to open App info like Home does (code change, then "Unrestricted" is right for 12 and later); (b) keep the button and change the text to the list label, EN "Set YTFocus to Not optimized so Android does not stop it." and VI "Đặt YTFocus là Không được tối ưu hóa để Android không tắt." (AOSP 11 to 15 wording; on Samsung that list is a different screen); (c) text names both: "Not optimized (or Unrestricted)". Option (a) is the most consistent with README; it is outside this job.

D2. setup_cert_steps_14, docs/GUIDE.md:25, TESTED-LOG:132: "Security & privacy > More security settings". On Pixel Android 14 and 15 the entry after Security & privacy is "More security & privacy" (AOSP string and the Pixel 6a report). "More security settings" is the Android 13 and Samsung label. An earlier change replaced "More security & privacy" with "More security settings" because it was unsourced; there is now a source for the first, and the old change is wrong for Pixel. CaPathsTest line 23 asserts the old label is absent, and CaInstallFlowModelTest:189 asserts "More security" is present (passes with either). Proposal: Pixel text "More security & privacy", and keep "More security settings" for Samsung. Needs a decision on how to fit both in one line (for example "More security & privacy (Samsung: More security settings)"). I did not check a Pixel on Android 15; AOSP 15 has the same two strings and both pages list Encryption & credentials.

D3. VI "Cài đặt bảo mật khác" vs AOSP "Chế độ cài đặt bảo mật khác" (security_advanced_settings). If D2 moves to the Pixel label, the VI would be "Các chế độ khác về bảo mật và quyền riêng tư".

D4. VI "Thông tin xác thực của người dùng" (cert_remove, docs/GUIDE.vi.md) vs AOSP "Thông tin xác thực người dùng". One word ("của") differs.

D5. VI "Chặn các đường kết nối không qua VPN" vs AOSP "Chặn các đường kết nối không qua VPN". This name is a recorded the owner term (DocTermsTest, DocViStringsTest pin it), so a change needs his decision; the user searches for the system label in Android's VPN settings.

D6. Samsung: our steps say "Install a certificate" (cert_admin_hint, cert_install_failed) and "Install anyway". Samsung shows "Install from device storage" under Credential storage. Honor text uses "Install from storage" (ca_steps_honor); the Honor label itself has no source here (README already says not tested). cert_install_failed tells the user to search Settings for "Install a certificate", which finds nothing on Samsung.

D7. Data Saver action text (attn_data_saver note, README:111, release notes 42) says "allow unrestricted data". Real label on Pixel 14: "Unrestricted data usage"; on 15: "Unrestricted mobile data usage"; Samsung: "Allowed to use data while Data saver is on". We are close on Pixel and different on Samsung.

D8. "Certificate authority" (setup_cert_steps, ca_steps_honor, README:29): there is no such label in AOSP Settings (the type is "CA certificate"); it is a fallback for vendor wording and has no source. Not found on a Samsung or Pixel page either. Leave it only if the owner knows a device that uses it.

D9. Private DNS: our strings and README use "Private DNS"; Pixel and Samsung pages use it. The mode names ("Automatic", "Off") are not confirmed in the Settings source we fetched (the string is in another file). Unverified.

Matches (no action): "Encryption & credentials", "Install a certificate", "CA certificate", "Install anyway", "User credentials" (EN), "Always-on VPN", "Block connections without VPN" (EN), "Data Saver", "Auto Blocker" (Samsung, marked untested).

## 5. Not checked

Nothing was read on a device. Not found: Honor/MagicOS source, Xiaomi, Oppo, Vivo, Android 15 Samsung (One UI 7) screens, the Private DNS mode names, the battery list dialog text on Android 11.

## 6. Sources

- AOSP Settings strings, English: https://raw.githubusercontent.com/aosp-mirror/platform_packages_apps_settings/android-14.0.0_r1/res/values/strings.xml (same path with android-11.0.0_r1, 12.0.0_r1, 13.0.0_r1, 15.0.0_r1).
- AOSP Settings strings, Vietnamese: same path with values-vi, tags android-11.0.0_r1, 14.0.0_r1, 15.0.0_r1.
- AOSP res/xml/security_dashboard_settings.xml, security_advanced_settings.xml, more_security_privacy_settings.xml (tags 13 to 15): which page holds Encryption & credentials.
- https://support.google.com/pixelphone/answer/2844832 (Pixel: Install a certificate, Credential storage, User credentials).
- https://news.ycombinator.com/item?id=39913555 (Pixel 6a, Android 14 path; a user comment, not a doc).
- https://helpdesk.musharaka.sa/portal/en/kb/articles/installing-a-ca-root-certificate-on-samsung (Samsung path; an IT helpdesk page).
- https://9to5google.com/2023/02/17/galaxy-phone-unrestricted-access/ (Samsung One UI 5 battery: Optimized to Unrestricted).
- https://www.itechguides.com/samsung-data-saver-let-selected-apps-use-background-mobile-data/ (Samsung Data saver labels).
- https://www.androidpolice.com/how-to-change-your-phones-dns-to-google-or-cloudflare/ (Samsung Private DNS path).

## 7. Decision

Pending the owner. D1 and D2 are the two with a real effect; the rest are wording.

## 8. Applied (decisions by the owner via the coordinator)

| Item | What changed | Pin (LabelApplyTest unless noted) |
|---|---|---|
| D1 | SetupScreen onBattery opens the app info page first (ACTION_APPLICATION_DETAILS_SETTINGS with package:<this app>, the same intent the Home note uses); only if that fails it opens the Battery optimization list (ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS); skippedBattery is set only when both fail. setup_b4 text is unchanged ("Unrestricted"). README step 4 (EN, VI) says where the button goes and the fallback label. | stepFourOpensAppInfoFirstAndTheBatteryListAsFallback; DocEnApplyTest keeps the fallback action in the source |
| D2 | setup_cert_steps_14 EN: "More security & privacy (or More security settings)". VI: "Các chế độ khác về bảo mật và quyền riêng tư (hoặc Chế độ cài đặt bảo mật khác)". docs/GUIDE.md and docs/GUIDE.vi.md path lines the same. | androidFourteenStepsNameBothMenus; CaPathsTest changed in the same commit (the old "not the unsourced label" assert is gone, order is Pixel label then Samsung/13 label) |
| D3 | VI "Cài đặt bảo mật khác" became AOSP "Chế độ cài đặt bảo mật khác" (strings and docs/GUIDE.vi.md). | vietnameseUsesAndroidsOwnLabels |
| D4 | VI cert_remove and docs/GUIDE.vi.md: "Thông tin xác thực người dùng". | vietnameseUsesAndroidsOwnLabels |
| D5 | "Chặn các đường kết nối không qua VPN" kept (agreed term). | blockConnectionsTermStays |
| D6 | cert_install_failed EN: adds `On Samsung, search for "Install from device storage".` VI: `Trên Samsung, tìm “Install from device storage”.` The VI keeps the English label because no Vietnamese Samsung label was found; on a Vietnamese Samsung the user will not find that exact text. | installFailedMentionsSamsungLabel; ViTerminologyTest (still has "search"/"tìm") |
| D7 | docs/GUIDE.md and docs/GUIDE.vi.md Data Saver paragraph names "Unrestricted data usage" ("Unrestricted mobile data usage" on Android 15) for Pixel and "Allowed to use data while Data saver is on" / "Allow app while Data saver on" for Samsung; marked not tested on a phone. attn_data_saver string unchanged. | readmeNamesTheRealDataSaverAndBatteryLabels |
| D8, D9 | Not changed. "Certificate authority" (setup_cert_steps, ca_steps_honor, README:29) has no source; Private DNS mode names unverified. Kept as weak sources. | none |

Length (Pillow model, Inter 13sp, not a device): setup_cert_steps_14 EN 19 lines and VI 20 lines at 256dp and 2.0 (EN 10, VI 11 at 1.0); cert_install_failed EN 8 and VI 7 lines at 256dp and 2.0. Both Labels use lines = Int.MAX_VALUE, so they wrap and are not cut; no test caps them. Whether the setup page scrolls at that size was not checked.

Left as before: docs/TESTED-LOG.md line 132 still says "[now: More security settings]" (a dated log); README step 4 and the release notes keep "Unrestricted".
