# Not checked on a device

Every sentence in docs/GUIDE.md, docs/KNOWN_LIMITS.md and docs/RELEASE_NOTES_1.0.md that says "no device check" or "not checked on a physical phone", with the section of docs/device-checks.md that would check it. "Gap" means that file has no step for it yet. Everything so far ran on an Android 14 emulator (redroid) with Cromite 153, and in JVM and jsdom tests. Nothing here is verified on a real phone.

Section numbers: "§1 to §8" are the numbered sections at the top of docs/device-checks.md (services, receivers, permissions). "A to J" are its fault-path sections. "Access §0 to §7" are the sections of its accessibility part.

| Source | Sentence starts with | Check in device-checks.md |
|---|---|---|
| docs/GUIDE.md | Screenshots: Android 14 emulator, font scale 1.3. Not a real phone. | Access §2 (font scale) and §3 (dark theme) cover the screens. No step retakes the README screenshots: gap. |
| docs/GUIDE.md | This comes from Samsung's support pages; not tested on a Samsung phone. | Gap. No step for the Samsung Auto Blocker path. |
| docs/GUIDE.md | Honor / MagicOS (steps from the in-app text, not tested on an Honor phone) | Gap. A.4 reinstalls the certificate from the app; no step installs it through Settings on an Honor phone. |
| docs/GUIDE.md | not checked on a device, see the "Boot and update" section | §3 (Boot and update) and H (reboot and app update). |
| docs/GUIDE.md | This is a decided limitation; it has no device check. | Gap. No step for a work profile. |
| docs/GUIDE.md | **Dark theme and Vietnamese layouts.** Not checked on the current version. | Access §1 (TalkBack, English then Vietnamese), §2 (font scale 2.0 and 1.3), §3 (dark theme). |
| docs/GUIDE.md | **Data Saver.** | Gap. No step for Data Saver (Pixel and Samsung labels). |
| docs/GUIDE.md | Not verified on device. | Gap for DoH (the NXDOMAIN answers, TCP 443 resets, strict Private DNS exemption). No step; JVM tests only. |
| docs/GUIDE.md | opening it once re-arms the watchdog. Not verified on device. | Partial. §1 and H.1 use kill and force-stop to test the watchdog; no step opens the app once after a force-stop. |
| docs/GUIDE.md | **Not verified on a real phone.** | Items below. |
| docs/GUIDE.md | the manual certificate install through Settings, including the Honor / MagicOS steps | Gap (see the Honor row). A covers removal and reinstall from the app only. |
| docs/GUIDE.md | stock Chrome with the user-installed certificate | Gap. A is written for the rig browser (Cromite); no step names stock Chrome. |
| docs/GUIDE.md | battery use, Doze (Android's deep-sleep battery mode), and Android 15 and newer | C and G (Doze, exact alarms, watchdog), §7 (foreground service type). |
| docs/GUIDE.md | Always-on VPN restarting the filter after a kill | §4 (Always-on VPN and lockdown), H.4. |
| docs/GUIDE.md | updating over an earlier build keeping keywords, topics and the certificate | §3 and H. |
| docs/GUIDE.md | QUIC refused for YouTube addresses | Gap. No step; the UDP rules are listed at the end of device-checks.md as JVM-test-only. |
| docs/GUIDE.md | the signed-in home feed, the Shorts player and the watch-page blocks | Gap. No step needs a signed-in account. |
| docs/GUIDE.md | **Filter list update.** | Gap. The User-Agent of the list download (device model and Android version) is not checked on a device; no step. |
| docs/GUIDE.md | Read from the code, not checked on a device unless said so. | Applies to the Privacy section as a whole. No single section. |
| docs/GUIDE.md | On some phones (Honor, Xiaomi and others) the maker adds a second setting | Gap. No step for the maker Autostart / App launch / Protected apps setting (Honor, Xiaomi). |
| docs/GUIDE.md | Not checked on a real phone. | Gap. No device step opens an Incognito tab in Chrome or Cromite; the claim is from the code path (per-package capture, per-SNI MITM). |
| KNOWN_LIMITS.md | none was checked on a physical phone yet. | All of device-checks.md; see the rows for docs/GUIDE.md. |
| KNOWN_LIMITS.md | This is observed, not checked against a real ECH-enabled site. | Gap. No step for ECH. |
| KNOWN_LIMITS.md | A browser that drops the connection without an alert is not counted | Gap. A (CA removed or not trusted) says other TLS errors do not count, but has no step where the browser drops the connection without an alert. |
| KNOWN_LIMITS.md | **Real phone.** Not run on a physical phone. | All of device-checks.md. |
| KNOWN_LIMITS.md | Not measured on a real watchable answer | Gap. Needs a signed-in account and a watchable video. |
| KNOWN_LIMITS.md | Not checked on a real phone: the fixtures channel.html.gz | Gap. No step in device-checks.md hides a channel card by its name on a real phone; the fixtures are real captures but the harness retitle step is synthetic. |
| RELEASE_NOTES_1.0.md | See README. Summary: install the APK | Gap (Samsung Auto Blocker, same as the README row). |
| RELEASE_NOTES_1.0.md | Certificate install through Android Settings | Gap (see the Honor row and the stock Chrome row). |
| RELEASE_NOTES_1.0.md | Filtering in stock Chrome on a real device | Gap. |
| RELEASE_NOTES_1.0.md | Android 15 and newer | §6, §7 and H. |
| RELEASE_NOTES_1.0.md | Battery use and Doze overnight | C and G. |
| RELEASE_NOTES_1.0.md | Signed-in home feed | Gap. |
| RELEASE_NOTES_1.0.md | Always-on VPN and "Block connections without VPN" | §4 and H.4. |
| RELEASE_NOTES_1.0.md | Updating over an older build | §3 and H. |
| RELEASE_NOTES_1.0.md | Covered by automated tests only, not measured on a phone. | Gap (QUIC). |
| RELEASE_NOTES_1.0.md | Dark theme: not checked with screenshots on this version. | Access §3. |

Gaps to fill in device-checks.md: Samsung Auto Blocker, manual certificate install on Honor, stock Chrome, work profile, Data Saver, DoH, opening the app once after a force-stop, QUIC, signed-in pages, ECH, a silent close in A.
