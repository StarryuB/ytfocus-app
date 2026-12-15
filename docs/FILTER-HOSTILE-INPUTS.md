# Filter list: hostile inputs

`python3 tools/filters/hostile-inputs-test.py -v` lists all 133 inputs: what the app does (`tools/filters/app-parse-model.py`, a Python port of `FilterList.parse` read from the Kotlin, not run on a JVM), and what the maintainer gate says (`precheck.py` plus `filters-publish-check.py`).

## Found and fixed (RED 294aca05)
The gate passed 23 lists the app refuses: nesting deeper than 16, `schema: 1.0`, selectors `body`, `*`, `html:not(.x)`, `body *`, `div span`, `:root`, `ytd-app`, css rules on `*`/`body`/`html`/bare tags (also written with CSS escapes), `@\69mport`, remote `url(//...)` (also `u\72l(`). Now `filters-publish-check.py` runs the model and refuses what it refuses. It also refuses a preset `show` that is not a JSON boolean (org.json reads `"true"` as true and `1` as false). `precheck.py` refuses `schema: 1.0`.

## What the app does (by reading FilterList.kt; the model agrees on all 133)
- Crash: none found. `parse` catches Throwable; depth over 16 is refused before the parser recurses; `readPair` catches Throwable (a huge cache file gives an OutOfMemoryError that becomes null).
- Refused: size over 1,000,000, invalid UTF-8 (CESU, overlong), U+FFFD, version 0, negative, above 1,000,000, float, string, bool, NaN/Infinity, `revoke` of own version or over 50 entries or a non-integer, `disabled` not a boolean, preset or keyword limits, keyword over 200 chars after trim, controls, lone surrogates, U+2028/2029, bidi controls, css over 400,000 chars, selector rules, css rules.
- Accepted, and fine: BOM first (stripped), CRLF, ZWSP/ZWJ/emoji/Thai/Arabic keywords, extra keys, an extra selector group (dropped), data: urls, a brace inside a css string.
- Accepted with a surprise (read from org.json, not run): a key set to `null` is removed (`"disabled": null` means enabled, `"presets": null` or a non-array means no presets); a duplicate key keeps the last value; trailing text after the object, comments, single quotes and unquoted strings are accepted. The gate refuses the null/duplicate/non-boolean forms or the Python parser does, so a list the maintainer signs never relies on them.

## Disk full or an I/O error mid-write (by reading FilterStore, not run)
- `save()` catches IOException and SecurityException and removes the tmp files; the old pair stays.
- A failed `copyTo(prev)` leaves a torn `.prev` (does not verify, ignored); the current pair is untouched.
- Window: `.prev.json` copied, `.prev.sig` copy fails: the previous pair does not verify, so a later torn current file has no fallback. Needs two faults in a row.
- `rememberRevoked` runs before the swap: a save that fails afterwards still remembers the revoke. The set only blocks versions above the floor from a stale mirror, so this is harmless.
- `save()` returns Unit: `FilterUpdater` reports UPDATED and applies the list in memory even when nothing reached the disk; the next refresh fetches it again. Not changed.

## Consequence of a failed save (assessed from FilterUpdater.update, Filters.refresh, FilterStore.save; not run)

Question: can a list be applied now and the old one come back after a restart, and does anything repeat every hour?

What happens when `FilterStore.save` throws (disk full, read-only, quota) and the error is swallowed:
1. The old pair on disk is untouched (tmp files removed, renames not reached). Nothing corrupt is left; a torn `.prev` does not verify and is ignored.
2. `update` still calls `onNew`, so the new list N+1 is applied in memory and `lastOutcome` is UPDATED. This is on purpose: a kill switch (`disabled`) or a `revoke` must take effect now even when the disk is full. Not applying it would be worse.
3. Restart: the cache still holds N, so the app starts on N. Yes, the old list comes back after a restart. `MainActivity` runs `refreshOnLaunch` (force, at most once per hour per process), which downloads N+1 again and applies it in memory again. The VPN service alone (no screen opened) stays on N until the next screen open or the 24 h check.
4. Repeats: no loop. Inside one process after the failed save, `etag` is null (cache version N differs from in-use N+1), so each later check downloads the whole list (18 KB now, 1 MB at most) once per 24 h, or once per hour at launch at most; the `sameAsInUse` save then fails again, silently. Cost is a small download, not an hourly retry storm.
5. The stamps (`filters.checked`, `success`) go to the same directory. With a full disk they fail too, and `lastAttemptMs` (in memory) keeps the hourly floor. With a partly full disk a small stamp can succeed while the list fails: then `markChecked(now)` waits 24 h before the next non-launch retry and Status shows "updated" with a fresh time while the cache holds N. The launch refresh still retries within the hour.

Verdict: no hot loop and no wrong list applied; the cost is "new list applied now, old list after a restart until the next launch refresh" and a Status line that says updated when the disk was not written, only when the disk refuses writes (which breaks the prefs file and the rest of the app first). Not a sure bug, so no RED and no change to Kotlin.
If the owner wants it closed: `save` returns Boolean; on false `update` keeps applying the list but calls `markChecked(now - (INTERVAL_MS - OFFLINE_RETRY_MS))` (retry in an hour, not 24 h) and `Filters.refresh` skips `markSuccess`. That needs a new Outcome value or a flag, and every `when` over Outcome in the UI must be checked, which cannot be compiled here. Proposal, not done.

The `.prev.sig` point: `prevList` is copied first, then `prevSig`. If the second copy throws, `save` stops before any rename, so the CURRENT pair is intact and keeps working; only `.prev` is a mismatched pair and is ignored. It matters only when a second fault, a torn current file, follows before the next good save. Two independent faults in a row: left as is.
