# Emergency: a bad filters.json is live

How the app treats versions (FilterUpdater.update, FilterList.kt):
- The app keeps a floor: the highest version it ever accepted (cached list included, even a disabled one). A signed list with a version at or below the floor is ignored, so a replayed old list cannot undo a newer one. This also means you cannot go back by publishing the old version number again.
- Bundled list in the app is the base. A downloaded list is used only if its version is higher than the bundled one and `disabled` is not true.
- Every client checks at most once a day (an hour after a failed check). The fix reaches a phone at its next check, or at once when the user opens Home and refreshes.

| Situation | What to publish | What happens on the phone |
|---|---|---|
| v14 is bad, an older good list exists | v15 = the old good content (or a fix) with `"version": 15`, signed | v15 is above the floor 14, replaces v14. v14 is kept as .prev only for a crash fallback; the app never goes back to .prev by itself once v15 verifies |
| Need filtering off right now, fix not ready | v15 with `"disabled": true` (same css/selectors, any content that passes the checks) | v15 is saved and raises the floor, but is not applied: the bundled list runs. Then publish v16 with `disabled` false or removed when the fix is ready |
| Bad list is already at a very high version (typo, e.g. 1000000) | a good list at a normal version, signed (helps only phones that have NOT saved the bad one) | A phone that saved the bad list cannot be rescued by any download: its floor is the bad version, the app rejects anything not above the floor before looking at `revoke` (revoke is read only in `saveUnsafe` after the version check and only deletes the `.prev` pair; FilterList.kt). The only rescue on that phone is Settings, Reset filter list - publish a good list above the bundled version first, or the phone downloads the bad one again |
| Only one selector group is broken | a higher version with the group fixed | Until then a selector the browser rejects is skipped alone; a group whose selectors are ALL rejected uses the bundled selectors |
| css is broken | a higher version | A css with a missing or stray brace is refused by the app (and by the publish check), so the old list stays |
| User wants it gone now | Settings, Reset filter list (keeps an Undo copy) | The cache is deleted, the floor drops to the bundled version. The bad list is downloaded again at the next check if it is still published, so fix the published file first |

Before publishing: `python3 tools/filters-publish-check.py CANDIDATE --live LIVE_FILE` (version above live, no jump over 1000, nothing above 900000, braces, selectors, size, keywords, bundled copy identical). Keep versions small steps (+1).
Never sign a version above 900000.

Why the cap matters, and why 900,000 is enough: the tool never lets a version above 900,000 through, and no step may be more than 1,000 above the live version, so the cap cannot be reached by following RELEASING.md. It can be reached only by signing a file that skipped the tool. If that happens (a list with version 1,000,000, saved on a phone), this is what the code does:
- That phone's floor is 1,000,000. The app rejects any version above 1,000,000 (the parse rule, MAX_VERSION), and a list at exactly 1,000,000 is not above the floor. So no signed list can ever replace it by download. Remote updates stop for that phone, and a new signed list, a revoke and a kill switch all stop working with them.
- If the list at 1,000,000 hurts the page, it stays in use: the app applies a saved list whenever its version is above the bundled one and `disabled` is not true (`FilterList.effective`, line 295).
- A new APK helps only if its bundled list has version 1,000,000 (the largest the parser accepts). The saved list then is not above the bundled one, so the bundled list is applied. A bundled version below 1,000,000 leaves the bad saved list in use. Updating the app does not clear the saved list (nothing in the code does). The phone still never takes a download again.
- The only other way out is on the phone: Settings, Reset filter list deletes the saved list (`FilterStore.clear`, called only from that button). The floor then falls back to the bundled version, and the phone downloads again. Before you ask users to do it, replace the published file: the repo must serve a good list at a version above the bundled one, or the phone downloads the bad one again. A fixed list at version 1,000,000 works for phones that have not saved the bad one yet and for phones after Reset.
- The phone is not rescued by the file you publish while it holds the bad list. This was read from the code, not run on a phone.

Why a high revoke is rare: a phone that already holds the high version refuses your new list first, because the new version is not above its floor. The entry can only delete a previous copy with that number. No case in the code was found where it helps. `--allow-high-revoke` exists for a deliberate decision, and the tool names it "emergency only".
