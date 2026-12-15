# Large font at the real geometry (largefont-real)

Base: ca0c4194 (z20: 1db13da7). Not compiled, not run (gradle closed). Line counts come from tools/vi-largefont-measure.py (Pillow, Inter, greedy wrap): a model, one line of error on long notes. LinesAtLargeFontTest asks Compose itself and is the judge once gradle is open.

## What was wrong in the old model
| Text | Old model | Code (real) |
|---|---|---|
| Setup body (setup_b1..b5) | 13 sp, 328 dp | HexTokens.BodySp = 15 sp, page label: 328 dp (360 screen), 288 dp (320 screen) |
| Home notes (home_canary, home_no_pages_warn, home_private_dns_strict, home_notifications_off) | 13 sp, 328 dp | 13 sp in the Attention box (16 dp each side): 296 / 256 dp |
| Cert page lines (home_cert_*) | 266 dp | page labels: 328 / 288 dp (the old value was narrower than real) |
| Setup notes (cert steps, hints, vpn_denied, ...) | not measured | 13 sp, 16 dp padding: 296 / 256 dp |
| Entry values ("Only: 99  >") | measured without the "  >" | HexAtoms.Entry: lines = 2, widthIn(max 140), Home appends "  >" |
The measuring tool now reads sizes and paddings from the code (HexTokens.kt, Page.kt, HexAtoms.kt, SetupScreen.kt) and prints them first. The one estimate left is the chevron width next to an Attention note (20 dp).

## What can be cut
Every Label is lines = Int.MAX_VALUE. The only Labels with a real cap are the Entry values (2 lines, 140 dp), the "!" of the status line (1 line) and the keyword box (12 lines, scrolls). So the "caps" in the test (3 / 5 / 4 / 2 lines) are policy caps: a text over its cap makes the page taller, it is not cut. Entry values: all of EN and VI fit 2 lines at 1.3 and 2.0; at 2.0 on 320 dp these are exactly 2 of 2 (no room to grow): VI "Chỉ hiện: 99 >", "Đang bật >", "Đang tắt >", "thêm N >", "Tiếng Việt >", EN "Only: 99 >", "N more >", "Tiếng Việt >".

## Over the policy cap at 2.0, real geometry (tool run, 360 and 320 dp)
| Text | Lang | Lines / cap | Action |
|---|---|---|---|
| setup_b3 | VI | 4 / 3 on 320 dp (with my wording of ca0c4194 (z20: 1db13da7), 59 characters) | FIXED: "Android hỏi một lần về VPN trên máy. Chạm OK." (3 / 3). Pinned in ViPlainWordsTest. |
| setup_b4 | EN | 4 / 3 on 320 and 360 dp | NOT changed: DocEnApplyTest pins the text the owner chose; listed in knownOver. Proposal: "Set YTFocus to Unrestricted. Android will not stop it." (the owner decides) |
| home_canary | EN (320, 360), VI (320) | 6 / 5 | NOT changed: wording is the owner's; knownOver |
| home_no_pages_warn | EN, VI | 7 / 5 on 320 dp, 6 / 5 on 360 dp (EN) | NOT changed; knownOver |
| home_private_dns_strict | EN (320), VI (320, 360) | 6 / 5 | NOT changed; knownOver |
These are all uncapped in the code, so the effect is a taller page, not a cut. The old test did not see them because it used a wider column (328 dp).

## Everything else
Toggles (t_*, 4 lines at 1.3 and 2.0), status lines (2 lines), attention notes (4 lines), row titles (2 lines) are unchanged from the old rules and pass in the tool run on both screens. Setup notes (cert steps and hints) have no cap; at 2.0 on 320 dp the long ones are 12 to 19 lines (setup_cert_steps_14 VI 19), the page scrolls.

## Pins
- LinesAtLargeFontTest.homeNotesAndSetupBodyFitTheirLines: new geometry (reads the page margin from Page.kt, sizes from HexTokens), 3 lines at 1.0, 3 (Setup body) or 5 (note) at 2.0, on 360 and 320 dp, with a knownOver list that must not go stale.
- LinesAtLargeFontTest.entryValuesFitTwoLinesIn140dp: new.
- ViPlainWordsTest: new b3 text.
- README step 2 (EN and VI) says what a certificate is (agreed with the coordinator instead of changing the Setup text).

## Not checked
Compose's real wrap (the model can be one line off, and a text at its cap may tip over); chevron width; the gradle run of both tests.
