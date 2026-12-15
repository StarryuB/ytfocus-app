# VI/EN on the real screens: how the audit runs, and what it can say

Written 2026-12-14 for YTFocus 1.67 (versionCode 77, commit `7d9f56af`). One machine turn has run
(see "What the machine turn found"); the four script bugs it exposed are fixed below. The string resources can
be perfect and a screen still wrong: a string can be hardcoded in Kotlin, one language can be
missing on one page, a long Vietnamese string can be cut, or a row can have no name for TalkBack.
This audit reads what the app actually put on screen.

## Two commands, one machine turn

    python3 tools/rig-vi-en-audit.py run   --out /work/ytf/vien-rc38
    python3 tools/rig-vi-en-audit.py check --dir /work/ytf/vien-rc38 --userdata "french,asmr"

`run` sets the font scale to 1.0 and 2.0, switches the app language with the app's own
Settings > Language rows, walks the screens, and for each screen keeps a uiautomator dump, a
screenshot, and the density and font scale beside them. It also reads the notification shade with
`dumpsys notification --noredact` for the language checks a screen dump cannot see. It ends with a
table of every screen × language × font scale and one of CAPTURED, SKIPPED or BLOCKED.

`check` runs the five checks over that directory and prints one line per finding. Exit code 0 means
no FAIL. A WARN is a lead that needs the screenshot next to the dump.

The two commands take a machine turn: install nothing, uninstall nothing, do not reboot, do not
change the network. Ask the machine's gatekeeper for the turn before running them.

## The five checks, and what settles each one

| Question | How it is settled | Finding code |
|---|---|---|
| Đủ chuỗi | every key listed for the screen in `tools/vi-en-expect.json` must be on the screen, in that language | `MISSING`, `EXPECT_UNKNOWN_KEY` |
| Không cắt chữ | the node's bounds against the text measured with the app's own font (Inter, `res/font/inter_variable.ttf`); a drawn "…" is definitive | `CLIP`, `CLIP_SUSPECT` |
| Không lẫn ngôn ngữ | every node of the VI dump against the EN values, and the reverse; the two dumps of a screen must have the same structure | `MIXED`, `NOT_TRANSLATED`, `STRUCTURE` |
| Không còn chuỗi cứng | every text the app draws must be a value in `strings.xml` for that language; anything else is hardcoded or user-typed | `HARDCODED` |
| Đọc được bằng trình đọc màn hình | every tappable node and every text field must have text or a content-desc | `A11Y`, `A11Y_FIELD` |
| Thông báo | `dumpsys notification` text and channel names against `strings.xml` | `NOTIF_LANG`, `NOTIF_UNKNOWN`, `NOTIF_CHANNEL_LANG` |

`--userdata` is the text a person typed (keywords, a topic name); everything else on the screen
must come from the resources.

## Screens that need app state

`run` reports these SKIPPED with the reason instead of faking the state:

- `home-on`: the filter must be up, so it needs a working tun.
- `notice`: a Home notice must be on screen.
- `topic-undo`: a topic must have just been deleted (the audit does not delete anything).
- `setup1`, `setup2`, `setup3`: a fresh install.

They are captured in the same directory on a later run (fresh install, VPN up) and `check` picks
them up without a change.

## Before the turn: what is already known from the source

- 181 strings and 9 plurals in both languages, no key in one language only; the only values
  identical in both are `app_name`, `language_en`, `language_vi` and `topic_counts`.
- Every user-visible string in Kotlin goes through `R.string`/`R.plurals`. What is left as a
  literal is glyphs (`›`, `✓`, `−`, `+`) and the certificate name "YTFocus CA".
- The in-page text in `assets/injection.js` is hardcoded in JS and bilingual (`isVi()`), and it
  follows the YouTube page language, not the app language: three places on the blocked-video page.
- A jsdom pin for the audit's own navigation table (every key it taps by must exist in both languages,
  no tap target may be a literal, the five checks must be present) lives on the VI/EN branch as
  `vi-en-audit-nav-test.js` and is not in this tree yet.

## What the machine turn found (2026-12-14, machine Y, RC38)

The turn ran the audit on the real app. Headline, unchanged by the script bugs below: **MIXED 0,
STRUCTURE 0** — no English text leaked onto a Vietnamese screen, the two dumps of a screen had the
same structure, and the Vietnamese translation was complete on the 8 screens the run reached.

Four bugs in the audit script itself (the machine holder patched a private copy; the RC tree was not
touched). All four are fixed in this version:

1. The Language screen was opened with the label of the language being captured. While the VI block
   ran, the app was still in English, so the tap found nothing and the block walked the wrong screen.
   The taps are now resolved in the language the app is **in**, read from the app's own store
   (`shared_prefs/ytfocus_lang.xml`), not in the language being captured.
2. `go_home()` matched the back arrow only by `content-desc == "Back"`; the Vietnamese build says
   "Quay lại". It now accepts the localised label from either language.
3. The scroll step used a hard-coded `540 1600`, which is off a 720x1280 screen, so `blocks` and
   `blocks-tail` came out byte-identical and 16 of the 20 FAIL MISSING came from that. Geometry is now
   read from `adb shell wm size`; nothing about the screen is assumed.
4. The nav table sent the `settings` row into the Language row, so two screens produced the same file
   and every finding counted twice, and the expectation map named a Status screen this build does not
   have. The map now reaches Settings and Language by distinct paths, and `status` is a SKIPPED row
   with the reason instead of an expectation.

A block that cannot reach its screen is now recorded BLOCKED (and the run prints how many screens were
CAPTURED, SKIPPED and BLOCKED) instead of being captured as if it were that screen.

## The 98 A11Y findings: what they do and do not say

`uiautomator` reports the tappable rows as `android.view.View` with no `text` and no `content-desc`.
That is what a Compose row looks like to the accessibility tree when its label is merged into a child
node, so the dump alone cannot tell whether TalkBack reads the row's label.

**Not verified with TalkBack.** Until a person puts TalkBack on the screen and listens, the claim is
only "the dump shows no label on these nodes", not "TalkBack reads nothing". This is a known limit of
1.0 and not a release blocker: the owner decided on 2026-12-12 that accessibility of these fields is
outside the app's purpose.
