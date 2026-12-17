# English string proposals

Read-through of every string and plural in values (z20 base). Nothing was changed: no spelling, punctuation or grammar error was found, and each item below is a style choice. The VI length limits (1.3 over 24 characters, 1.4 over 20) bind every EN edit, because a shorter EN raises the ratio.

Checked and clean: one name for each concept (filter for what YTFocus does, block for keywords and the network, hide for page elements, install for the certificate); every plural has "one" and "other"; sentences end with a period where they are full sentences and not where they are labels; the passive voice appears only where there is no actor to name ("Network is blocked", "Pages shown without filtering").

| key | now | proposal | reason |
|---|---|---|---|
| cert_body, setup_b2 | "Lets YTFocus filter youtube.com. Stays on your phone." and "Lets YTFocus filter youtube.com only." | "So YTFocus can filter youtube.com only." | Both lines have no subject, like setup_b1 ("So you know if the filter stops."). Consistent with each other and short, so left as they are. VI setup_b2 already gets a subject. A change raises the VI ratio (31 over 37 now, 31 over 39 if EN grows). |
| topic_syntax_hint | "^ for starts with" | "^ for the start of a title" | Reads as a fragment. The text is 383 characters and pinned in tests and docs, and the VI string would need to follow. |
| t_redirectNote | "Hide Subscriptions page is off while this is on." | "The Hide Subscriptions page toggle is off while this is on." | The toggle name is used as a sentence subject. Longer by 11 characters, so the VI would need a matching edit. |
| home_notifications_off | "You won't know" | "You will not know" | The only contraction in the file; the rest use "cannot" and "could not". |
| keywords_title, t_filterComments | "Block by keyword", "Filter keywords in comments" | none | Two verbs (block, filter) for keyword matching. They name different things (hiding whole videos, hiding comments), so no change. |

## Second pass: punctuation, grammar and terms (r81, z20 code, nothing changed in strings.xml)

Scope: every string and plural in values/strings.xml, read for spelling, grammar, terms (filter, list, topic, keyword, "turn on" against "enable"), capitals, long lines, final punctuation and "you". Each proposal lists the tests that read the text, found by searching src/test, docs/GUIDE.md, docs and tools for the quote and for the string id. Not run: no Gradle, only reading the tests.

### Proposals

| key | now | proposal | problem | tests and docs that react |
|---|---|---|---|---|
| vpn_failed | "Could not start the VPN on this device" | add "." | Every other start-error line that shares its slot ends with a period: browser_missing, ca_failed. This one does not. | None quote the text. Tests use the id only: StateMatrixTest, SetupServiceErrorTest, UxEmptyStatesTest, LockdownUxTest, BrowserMissingActionTest, SetupFixTest. NotifL10nTest only needs EN to differ from VI. VI "Không khởi động được VPN trên máy này" has no period either, so EN and VI should change together. No doc quotes it. |
| vpn_denied | "VPN permission denied" | add "." | Same slot as vpn_failed (Home startError line, Setup step 3). A noun phrase, but the neighbors are sentences. | StuckPointsTest and tools/doc-sim.py use contains("VPN permission denied"), which still matches. docs/GUIDE.md:75, docs/RC_CHECKLIST.md:70 and docs/device-checks.md:270 quote it inside quotes, so they stay true.
| attn_proxy | "Wi-Fi proxy detected: YouTube not filtered" | add "." | The only attn_* note without a period (attn_battery, attn_data_saver, attn_lockdown, attn_cert_missing, attn_cert_untrusted, attn_cert_expired, attn_filters_failed, attn_no_pages all have one). 41 characters, 42 with the period. | Exempt from the 45-character limit in ViTerminologyTest:52 and from the line cap in LinesAtLargeFontTest:233. docs/GUIDE.md:93 quotes it without the period inside quotes, still true. VI: DocViUiQuotesTest requires docs/GUIDE.md to contain the exact VI text, same caveat as vpn_denied. |
| topic_on_disabled | "Empty, add a keyword to turn on" | "Empty. Add a keyword to turn on." | Comma splice: two clauses with a comma. Same length, so the VI length ratio is unchanged. It is read aloud as the reason the On switch is disabled. | A11ySweep2Test only checks that the key exists and that VI differs from EN. No doc quotes it. |
| home_no_pages_warn | "check the certificate is installed" | "check that the certificate is installed" | Missing "that". 5 characters longer, which lowers the VI/EN ratio, never raises it. | No test or doc quotes it. VI "hãy kiểm tra xem chứng chỉ đã cài chưa" is unaffected. |
| home_canary | "Some may stay unfiltered." | "Some videos may stay unfiltered." | "Some" has no noun: the sentence before it names "video cards" and "pages". VI already says "Một số video". | docs/RELEASE_NOTES_1.0.md:13 quotes the full EN string, so that line must change with it. No test quotes it. |

### Checked, no change proposed

| key or group | observation | why left as is |
|---|---|---|
| t_ignored_reason | "Ignored: Open Subscriptions as Home is on" has no period. | ViTerminologyTest.togglesAndTitlesHaveNoFinalPeriod covers every t_* key except t_redirectNote, so a period here turns it red. It is also pinned by LinesAtLargeFontTest.ignoredReasonFitsFourLinesOn320dp. |
| vpn_running, vpn_stopped, vpn_cert_needed, vpn_on_idle | Status labels, no period. | A different family from the start errors: they name a state and are checked by LinesAtLargeFontTest.statusLineStringsFitTwoLines. |
| vpn_try_again, retry_action | Two ids with the same text "Try again". | No visible effect. SetupFixTest pins R.string.vpn_try_again in Setup, UxEmptyStatesTest pins retry_action on Home. Merging would turn both red. |
| "turn on" and "enable" | "enable" appears nowhere. "Disable autoplay" and "Disable annotations" are YouTube feature names. | One verb for switching the filter, a topic or a notice: turn on or turn off. docs/GUIDE.md quotes the two Disable labels. |
| filter, list, topic, keyword | filter is what YTFocus does, "Filter list" is filters.json, topic and keyword are the user's own entries. "Reset filters" and "Filters updated" refer to the list. | ViTerminologyTest.filterVersusFilterList pins that the Status note does not repeat "Filter list". |
| "Secure DNS", "secure DNS", "Private DNS" | The row title status_doh_blocked is capitalized, the quoted Chrome label "Use secure DNS" is lower case, "Private DNS" is Android's label. | Each follows the name it quotes. |
| capitals | Hide Shorts, Mixes, Explore and Trending, More from YouTube, Subscriptions page, Wi-Fi, Data Saver, Always-on VPN. | All are product or Android names. a11y_expanded and a11y_collapsed are lower case on purpose (state words). |
| "you" | Used in home_notifications_off, setup_b1 and home_cert_expiring ("you need to install it again"). The rest are imperatives or have no subject. | No mixed person (never "the user", never "we"). |
| steps with commas | setup_cert_steps and ca_steps_honor join menu names with commas and "then", while README uses ">". | The reason is not recorded; a guess is that TalkBack would read ">" aloud. CaStepsResTest and CaInstallFlowModelTest read these strings. |
| long lines | topic_syntax_hint (383 characters incl. escapes), alert_noalarm_text, cert_cromite_hint, cert_install_failed. | Splitting needs a UI change, not a wording change. topic_syntax_hint is pinned by TopicSyntaxFoldTest and StringsQuotesTest, and the owner already kept it (docs/en-strings-audit.md, "Kept as they are"). |
| kw_truncated | "Only the first %1$d lines are kept, %2$d characters each." | DocEnUiQuotesTest.deleteAndKeywordNotesAreAsTheAppSaysThem requires docs/device-checks.md and docs/RC_CHECKLIST.md to contain it exactly. |
| t_showOnChannels, topics_only | "Show-only", "Only: %1$d". | Decided by the owner (docs/en-strings-audit.md). topics_only is pinned by LinesAtLargeFontTest.topicsRowValueLeavesRoomForTheTitle. |
| spelling | US spelling throughout. | DocEnSpellingTest pins it. |

### How a change would go

One patch for the six rows. Doc lines to edit in the same patch: docs/RC_CHECKLIST.md (vpn_denied quote) (attn_proxy quote) and docs/RELEASE_NOTES_1.0.md:13 (home_canary).

## Y. First-run journey, in the app's own words

Followed in the real code order: MainActivity.screenFor picks the "setup" screen until it is done; SetupFlow.stepFor picks step 1 notifications (Android 13 and later only), 2 certificate, 3 turn on the filter, 4 keep it running (skippable), 5 done; then Home. `python3 tools/first-run-journey.py` lists the strings of each screen (every key is checked against values, values-vi and the code) and the technical terms in them. `node tools/first-run-journey-test.js` pins that check and both tables (English here, Vietnamese in. No string is changed.

| # | Screen | Strings | Terms not explained on that screen |
|---|---|---|---|
| Y1 | First launch | 0 | none |
| Y2 | Setup 1: notifications | 5 | none |
| Y3 | Setup 2: certificate | 10 | CA |
| Y4 | Setup 3: turn on the filter | 10 | VPN, certificate |
| Y5 | Setup 4: keep it running | 4 | Unrestricted |
| Y6 | Setup 5: all set | 3 | none |
| Y7 | Home: button and status | 16 | VPN, certificate |
| Y8 | Home: notes (at most 2) | 14 | certificate, DNS, proxy, Data Saver, hostname |
| Y9 | Certificate page | 9 | CA, DNS, Cromite |
| Y10 | Status page | 6 | ECH, DNS |
| Y11 | System notifications (errors) | 12 | VPN, IPv4/IPv6, Cromite |

Where a person who knows nothing about VPNs or certificates gets stuck (read from SetupBody, HomeAttention and StopAlert):

| # | Screen | Problem | Proposal (wording is the owner's decision) |
|---|---|---|---|
| Y-a | Y1, Y2 | No welcome screen. The first text is "Allow notifications / So you know if the filter stops." "Filter" is never said to mean anything, and nothing in Setup says what YTFocus does. | Add one sentence to step 1, for example "YTFocus hides videos and pages you do not want to see when you watch YouTube in Chrome or Cromite." (new string, needs a length check on the Setup screen). |
| Y-b | Y3 | "Install the certificate" gives a reason ("Lets YTFocus filter youtube.com only.") but not what a certificate is. On Android 11 and later the menu steps sit under the button in note size, and the line about an administrator blocking it (cert_admin_hint) is shown BEFORE the steps, so a new person reads the troubleshooting before the how-to. | Swap the order in SetupBody: steps (setup_cert_steps) first, cert_admin_hint after. Add "Android will show a warning; that is normal" only if a real phone confirms the warning (not checked on a phone). |
| Y-c | Y3 | The steps are menu names joined by commas ("Install a certificate, CA certificate") with no verb, so it is not clear what to tap first. "CA" is only Android's own label and is not explained. The file name %1$s is not said to be the file YTFocus just saved. | Put "Tap" before each menu item and "the file YTFocus just saved" after %1$s. CA needs no explanation because the person only has to match Android's label. |
| Y-d | Y4 | In Vietnamese, setup_b3 says "VPN" without saying what it is. The English text does not say "VPN" at all ("Android asks once. Tap OK."), so an English user meets Android's VPN dialog with no warning. Release notes 1.39 line 38 says "Setup step 3 explains what a VPN is", but the current string (pinned in ViPlainWordsTest, at most 50 characters in Vietnamese) does not explain it. | Fix the sentence in the release notes ("mentions" instead of "explains"), or add one short clause to b3 in both languages: "Android will ask about a VPN: that is how YTFocus filters on this phone, and no data leaves it." The last clause only if it is true in the code; not checked. |
| Y-e | Y4 | Errors at step 3 have no way out: ca_failed ("The certificate could not be read") has no button in Setup (Home has one that opens the Certificate page); vpn_failed has no retry hint (Home has RETRY). Only browser_missing has a "Get Chrome" button, and it lists "stable, Beta, Dev, Canary". | Give Setup the same actions as Home: ca_failed opens the Certificate page, vpn_failed says "Tap Turn on to try again" (SetupBody, not strings). Shorten the Chrome list if space is needed. |
| Y-f | Y5 | "Set YTFocus to Unrestricted" but the "Open battery settings" button opens the app info page, and the person must find Battery then Unrestricted alone (the README gives the path, the screen does not). | Add the path as in README line 39: "choose Battery (App battery usage on Android 14 and later), then Unrestricted." |
| Y-g | Y6 | "Open YouTube in Chrome or Cromite." does not say the YouTube app is not filtered (README line 140 does). Someone who watches in the YouTube app sees the filter do nothing and gets no hint. "Cromite" is a name nobody has been told about. | Add "The YouTube app is not filtered." and write "in the Chrome browser (or Cromite)". |
| Y-h | Y7 | The "Always-on VPN / On" row on Home uses a term a new person has not met; it shows state but not what the row is for. | Keep, since it matches Android's label. Add an explanation only if the owner wants a longer Home. |
| Y-i | Y8 | Home notes name the condition but give no way to act: attn_data_saver, attn_battery and attn_proxy; home_private_dns_strict says "set Private DNS to Automatic" with no path (it differs by phone). | Keep (paths differ by phone and the README gives them). Optionally add "Tap to open settings" to attn_data_saver and attn_battery, since Home can already open those pages. |
| Y-j | Y10 | status_ech ("N connections used ECH and were not filtered.") and "Secure DNS" are on the Status page, which is for people who already use the app; ECH has no explanation and nothing to do. | Keep, it is a technical page; README line 146 explains ECH. |
| Y-k | Y11 | alert_lockdown_text says "turn the block off" without naming the switch ("Block connections without VPN", named in the README). alert_ipv6_text says "Switch to a network with IPv4" but most people do not know which network has IPv4. | Name the switch in the notification if there is room; for IPv6 add "try other Wi-Fi or mobile data". |

The remaining strings are enough for a new person: the step 1 buttons "Allow" and "Not now", the step 3 button "Turn on" with the title "Turn on the filter", the "Done" button, and the alert_stopped, alert_consent and alert_noalarm notifications all say what to do ("Tap to turn it back on", "Open the app").

## Notification titles and the action in long alerts

From docs/NOTIFICATION_TEXT_LIMITS.md. At font 2.0 the collapsed title loses its last word in 12 of 24 cases (7 at 320 dp, 5 at 360 dp, 11 of them English). The long alerts put the action in the last sentence, which the expanded view may cut at font 2.0. Nothing is changed; these are proposals for the decision list.

| key | now | proposal | reason |
|---|---|---|---|
| alert_stopped_title | "YTFocus filter stopped" | "Filter stopped" | The app name is already on the notification (small icon and app label). Shows whole at 320 dp and 2.0 (14 characters). |
| alert_noalarm_title | "Auto-restart is off" | "Restart is off" | The cut at 320 dp and 2.0 is after "Auto-restart i". |
| alert_browser_title | "No supported browser" | "No browser" | Cut at "No supported" at 320 dp and 2.0. |
| alert_ipv6_title | "No IPv4 on this network" | "No IPv4 here" | Keeps the key word IPv4. |
| alert_consent_title | "Turn YTFocus back on" | "Turn it back on" or keep | Cut at "Turn YTFocus" at 320 dp and 2.0; "back on" is the action. |
| alert_lockdown_title | "Network is blocked" | "Network blocked" | One word shorter, still cut at 320 dp and 2.0 by a few characters. |
| alert_noalarm_text, alert_lockdown_text, alert_ipv6_text, alert_browser_text | the action ("Open the app and check...", "Tap to open VPN settings...", "Switch to a network with IPv4.", "Tap to try again.") is the last sentence | put the action first, then the reason | The collapsed line shows the first 13 to 16 characters at 2.0, and the expanded view of the long ones is over the estimated height budget, so the last sentence is the one that can be cut. Tests pin the current texts, so the VI strings change in the same step. |


## Silent taps (empty and error states)

From docs/EMPTY_ERROR_STATES.md. Three taps do nothing and say nothing; each needs a line that does not exist yet. Nothing is changed.

| where | now | proposal | reason |
|---|---|---|---|
| Topics, Add topic or a preset when the stored list cannot be read | nothing happens | "Topics could not be read. Nothing was changed." under the Add row | The page looks empty and the button looks dead. |
| Topics, Add topic at 100 topics | nothing happens | "The topic limit is 100." | Same. |
| A saved setting or keyword list that fails to write | the keywords page says "Could not save the keywords." in one line (closed 2026-12-17); the other settings screens still look saved | "Could not save. Try again." as a line on the page | The text stays in the box and is lost on leave. |
| Language page, Reset filters with no cached filters | nothing happens | show the existing "Filters reset" line without Undo (no new string) | One tap, no sign it ran. |


## Topic limit (Add topic at 100)

From docs/ADD_TOPIC_SILENT_LIMIT.md. Two ways to fix the silent tap need no new string (hide the rows at 100, or an inert row showing "100"). These are the lines that would make it clear.

**Closed 2026-12-17:** the Topics page now answers both silent taps in one line under the list, in its polite live region. The strings that shipped are `topics_full` ("You already have the maximum of %1$d topics.", the number taken from `Topics.MAX_TOPICS`) and `topics_add_failed` ("Could not save the topic."), in EN and VI. The rows below are kept as the record of what was proposed; see docs/ADD_TOPIC_SILENT_LIMIT.md, which is now marked closed.

| where | now | proposal | reason |
|---|---|---|---|
| Topics, under the Add row at 100 topics | the tap does nothing | "The topic limit is 100." (only with option 2, or beside option 1) | Option 1 hides the row and says nothing; this line explains why. |
| Topics, Presets at 100 topics | the tap does nothing (the store refuses) | same line, or hide the section | Not in the earlier list; the preset tap is silent too. |


## Reset filters and Undo: two silent ends

From docs/SETTINGS_TAIL_AUDIT.md. Nothing is changed.

| where | now | proposal | reason |
|---|---|---|---|
| Language page, Reset filters when the cache folder cannot be deleted | the tap does nothing visible (the list in memory now stays as it is) | "Could not reset the filters." | The row "Filters reset" no longer appears, so the tap is silent. |
| Language page, Undo when the copy is gone (the system cleared the cache folder after the app was closed) | the Undo row closes, nothing is restored | "Could not undo. The filters will download again." | Same: the tap ends with no sign. |
