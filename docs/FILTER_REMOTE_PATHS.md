# Remote filter list: what happens on each path

The app can download a newer filter list (filters.json, with a signature) and cache it under filesDir/filters. This file says what each failure does and whether the good list survives.

How this was checked: `tools/filters-remote-model.js` is a node port of FilterStore, FilterUpdater.update and the refresh gate in FilterList.kt, over an in-memory file system where every file step can be stopped (a crash) or alternated between two writers. It was read from the Kotlin and was NOT run against it (Kotlin is not compiled or run). The JSON parse and the signature check are stubs in the model. `tools/filters-remote-model-test.js` runs every row and fails if the tables below differ from the model output.

"Good list" means the cached list that is valid and applies (newer than the bundled list and not disabled). If no cached list is valid, the bundled list applies.

## Situations

<!-- table:begin -->
| Situation | Result | Is the good list lost? |
|---|---|---|
| Network error on every URL | OFFLINE; nothing saved; next try in 1 h | no |
| Fetcher throws (heap error, bug) | OFFLINE (caught); bundled stays | no |
| Offline with a cached v20 (bundled 13) | OFFLINE; cached v20 stays active | no |
| Broken JSON, correct signature (never parses) | OFFLINE: a body that is not JSON at all is the network, not the list; cache untouched; retry in 1 h | no |
| Valid JSON, wrong signature | REJECTED; never parsed or saved | no |
| Body cut short (a transfer cut in the middle) | OFFLINE: it never parses as JSON, so it is the network; cache untouched | no |
| Remote v3 below bundled v13 (the real remote today) | STALE; not saved; next check in 24 h; NOT a successful refresh | no |
| Remote older than the cached list (replay by a stale mirror) | STALE; cache stays | no |
| Remote has the same version as the cache | UNCHANGED; not rewritten | no |
| Remote v21 above the cached v20 | UPDATED; v20 kept as .prev | no |
| 304 Not Modified (cache matches its ETag) | UNCHANGED; mirrors not tried | no |
| 304 although no conditional request was sent | treated as a failed fetch (OFFLINE) | no |
| ETag on disk, but the active list is the bundled v13 (cache v5) | full download, no If-None-Match | no |
| Signed list v30 with disabled=true | UPDATED and saved; NOT applied, bundled v13 is active; floor is now 30 | the cached v20 is replaced, bundled applies |
| After that, a signed v25 (above bundled, below the disabled v30) | STALE; the floor is 30, so the kill switch cannot be undone except by a version above 30 | no |
| First mirror serves garbage, second is good | UPDATED from the second mirror | no |
| Both mirrors hold our version, the commit-pinned copy holds v22 | UNCHANGED and the pinned copy is NOT asked: the mirrors answered, so main is v20 | no |
| One mirror is down, the commit-pinned copy holds v22 | UPDATED from the pinned copy: a failed mirror is what it exists for | no |
| A 200 whose body is json null | REJECTED: valid JSON that is not an object, so a body that is not a list | no |
| A 200 whose body is json array | REJECTED: valid JSON that is not an object, so a body that is not a list | no |
| A 200 whose body is json number | REJECTED: valid JSON that is not an object, so a body that is not a list | no |
| A 200 whose body is json string | REJECTED: valid JSON that is not an object, so a body that is not a list | no |
| A 200 whose body is json true | REJECTED: valid JSON that is not an object, so a body that is not a list | no |
| A captive portal answers 200 with an HTML page | OFFLINE; not a rejected list, no filter-list row; next try in 1 h | no |
| Checked less than 24 h ago, not forced | SKIPPED; no request | no |
| Which outcomes stamp lastSuccess | UPDATED and UNCHANGED only; a publisher that is behind (STALE) does not | no |
| Remote v22 revokes the cached v20 | UPDATED; v20 is not kept as .prev (the older v19 stays as .prev) | v20 on purpose |
| Stamp from the future (clock was ahead when written) | counts as never checked; next page load refreshes | no |
| Clock set back 5 h after an attempt (process stays alive) | non-forced refresh is skipped until the clock passes the attempt time plus 1 h; forced refresh still runs (Filters.lastAttemptMs has no lower bound) | no |
<!-- table:end -->

## Crash while saving a downloaded list

The save writes two temp files, copies the current pair to .prev, renames the temp files into place, then writes the ETag. The model stops the process before each file step and reads the list back with the loader.

<!-- crash:begin -->
| Save | Crash points | Keeps the old list | Gets the new list | Falls back to an older list | No list |
|---|---|---|---|---|---|
| first save, no cache | 11 | 0 | 3 | 0 | 8 |
| cache v20 | 17 | 14 | 3 | 0 | 0 |
| cache v20 + prev v19 | 17 | 14 | 3 | 0 | 0 |
| v21 revokes cached v20, prev v19 | 11 | 7 | 3 | 1 | 0 |
| v21 revokes v20 and prev v19 | 13 | 9 | 3 | 0 | 1 |
<!-- crash:end -->

Notes:
- With nothing revoked, no crash point loses an existing good list. The loader falls back from the pair to the .prev pair when the pair does not verify.
- The first save has no earlier list, so a crash before the rename ends with the bundled list. Nothing was lost.
- A list that revokes the cached one drops it on purpose. The one fall back and the one empty result are that revoke, not a bug.
- Failed writes (disk full on either temp file) and a failing rename (twice) all keep the cached list. A temp file can be left behind after a failed rename.

## Two saves at the same time

FilterStore has no lock and both writers use the same temp file names. If two saves ever overlapped, they could leave no valid list. In the app this cannot happen today: Filters.refresh sets an in-flight flag before it calls update, and refresh is the only caller of update. The protection is that one flag, not the store.

<!-- overlap:begin -->
Two saves interleaved at every file step, 20000 random orders, cache v20 and .prev v19: no list 3563, v20 16195, v21 61, v22 181. With a per-writer suffix on the temp names: no list 0.
<!-- overlap:end -->

A unique suffix per writer on the temp names removes the loss in the model. The Kotlin code is unchanged.

## Marker files

- The success stamp (FilterList.kt, markSuccess) is written with a plain writeText, not a rename. A crash after the truncate leaves 0. A crash in the middle leaves a short number, which reads as a very old time. The home screen can then show "filter list not updated" until the next success. The list itself is not touched.
- The checked stamp has the same torn write. A torn value is always smaller than the real one, so the next refresh runs early. That costs one extra download and nothing else.
- A stamp in the future counts as never checked.
- If the clock is set back after an attempt, the in-process gate (Filters.lastAttemptMs) skips non-forced refreshes until the clock passes the attempt time plus 1 h. A forced refresh still runs. No list is lost.

## Hostile list content (read from the code, not run)

Only the maintainer's key can sign a list, so this is the case of a leaked key or a mistake. The parser (FilterList.parse, selectorOk, cssOk, matchesEverything) rejects the whole list, never part of it, for:
- a css field over 400,000 characters, with NUL, bidi controls, `@import`, `expression(`, a remote `url(`, `</`, `<!--`, or a `body{}`-style rule;
- a selector that matches the whole page (`*`, `body`, `html`, `ytd-app`, `ytm-app`, `ytd-page-manager`, a bare generic tag such as `div`, or one of those followed by only descendants or generic tags), or one with `{ } ; <`, a newline, NUL, bidi controls, an unbalanced paren or bracket, or the internal `__YTF_` token;
- more than 200 selectors in a group, a selector over 500 characters, more than 50 presets or 5,000 keywords, more than 50 revoke entries, JSON nested over 16 levels.

Not blocked by design: a rule on one specific element, such as hiding `ytm-browse`. A signed list can hide a real page area. The signature is the only guard for that. The vector file `tests/fixtures/filterlist-vectors.json` lists these cases (148 parse cases); they were not run.
