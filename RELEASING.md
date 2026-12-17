# Releasing YTFocus

For the person who builds and signs the APK. No secrets in this file: keys, passwords and keystore paths are never written down here, in the repo, in chat, or in commit messages. Everything in [brackets] is filled in at release time and must not be left in the published copy.

Facts below come from `app/build.gradle.kts`, `FilterList.kt` (FilterVerifier), and the `ytfocus-filters` repo (`sign.sh`, `verify.sh`, README). Commands marked "check" were not run by the author of this file. Versions are written as [VER] (versionName) and [VC] (versionCode): read both from `app/build.gradle.kts` at release time (the tree checked on 2026-12-08 has 1.39 and 49); [VER] and [VC] are brackets filled in at release time.

## Roles
- Release builder: the person who builds and signs the APK. Nobody else does.
- Filter-list owner: holds the filters signing key (ECDSA P-256) and signs `filters.json`. This is a different key from the APK keystore.
- the owner decides when anything is installed on his phone. APKs are not sent to him.

## Keys
| Key | Used for | Where it lives | In repo? |
|---|---|---|---|
| APK keystore (alias `ytf`) | signs the release APK | outside the repo; path in env `YTF_KEYSTORE`, password in env `YTF_KS_PASS` | no |
| Filters signing key (EC P-256) | signs `filters.json` | with the list owner; path in env `FILTERS_SIGNING_KEY` when signing | no |
| Bundled list (in the APK) | fallback list before any download | `assets/filters.json` (built from `filters/filters.json` via `assets.srcDir("../filters")`; the app reads `ctx.assets.open("filters.json")`) | yes |
| Filters public key | app verifies the list | `pubkey.pem` in `ytfocus-filters`, and embedded in the app (`FilterVerifier.PUBLIC_KEY_B64`) | yes (public) |

Rules: never print an env var holding a password; never commit either private key; keep an offline backup of both, held by the owner. Losing the APK keystore means Android will not update over installed copies. Losing the filters key means no list update is accepted until a new APK embeds a new public key.

## 0. Gate (do not start until all true)
- [ ] One RC commit on main: [SHA]. JVM and jsdom suites green on that exact commit (run via `tools/run-full-tests.sh` with `--rerun-tasks --no-build-cache`, one gradle at a time, at least 3.8 GB free RAM; a stale build cache once produced a green that had not really run: CHANGELOG 1.15). Paste the suite line into STATUS.md.
- [ ] Every lane merged for [VER] has its RED commit and fix commit listed. Lanes not compiled (for example json-coverage while it is uncompiled) are left out.
- [ ] 48 h stability run on the rig finished with: crashes 0, unplanned restarts 0, open P1 bugs 0 (times recorded).
- [ ] TESTING.md "Not verified" list matches the README Limits section and `docs/toggle-status.md`.
- [ ] No [bracket] left in docs/GUIDE.md, docs/RELEASE_NOTES_[VER].md (docs/RELEASE_NOTES_1.39.md exists for 1.39; for a newer version write it during section 1).

## 1. Version
1. In `app/build.gradle.kts` set `versionName = "[VER]"` and raise `versionCode` above every APK ever shipped (read the current value from `app/build.gradle.kts`: 49 on 2026-12-08). Android will not install a lower versionCode over a higher one.
2. Update CHANGELOG.md: items under "Verified" only if a test or rig run backs them; the rest under "Not verified".
3. Commit "release [VER]" and tag `v[VER]` on that commit. Record the SHA.

## 2. Filter list (check before the APK; sign and publish AFTER the [VER] build has run on the rig soak)
The app bundles `filters/filters.json` and downloads the published copy at most every 24 h. A list is applied only if its `version` is higher and the signature verifies.
Order: steps 1 and 2 (edit, copy, precheck), the dry run (`tools/filters/dry-run-release.sh`) and the key-match check happen before the APK is built, so the bundled list in the APK is the checked one. Steps 3 to 6 (real signature, clean-clone verify, push, URL check) happen AFTER the [VER] build has run on the rig soak. Step 7 is a check that the bundled and published versions agree.
Why waiting is safe (read from `FilterUpdater.update` and `FilterList.effective`, 2026-12-08): the app uses `effective(bundled, cached)`, which is the bundled list unless the downloaded one has a HIGHER version. `update` accepts a signed list only if its version is above the list in use; a list at exactly the bundled version returns UNCHANGED and saves nothing, and an OLDER one returns STALE and saves nothing. STALE is not a successful refresh (`FilterUpdater.recordsSuccess`), so `lastSuccess` is not stamped and the 14 day "filters are stale" row on Status counts from the last list that actually arrived. The 1.0 APK bundles version 15 and the list published today is version 3: it is fetched, its signature checked, found not newer, and ignored. So leaving version 3 published until after the soak does no harm.
What it means for the release: a published list reaches [VER] phones only if its version is above the bundled one. Publishing the same version 15 changes nothing on [VER] phones. If the list content changed after the bundled copy was cut, raise the version (and the APK must bundle the matching file, step 7).
1. Edit `filters/filters.json` in YTFocus and raise `"version"` (integer, only goes up).
2. Copy it to the root of `ytfocus-filters`, then check the copy before signing: `python3 tools/filters/precheck.py filters/filters.json --same-as ../ytfocus-filters/filters.json`. It must print "PRECHECK OK" (UTF-8, no BOM, no CR, one final LF, integer version, css present, `disabled` not true, copy byte-identical). Then run `python3 tools/filters-publish-check.py filters/filters.json --live <the live filters.json> --floor <highest version ever published>` (version step, braces, selector groups, size, keywords, bundled copy identical, revoke rules; see docs/EMERGENCY-FILTERS.md). Then run the app's own parser on the real file: `FilterListTest` and `BundledFilterFileTest` (one gradle, `--tests '*FilterListTest' --tests '*BundledFilterFileTest'`). The signature covers the exact bytes, so never sign a list the app would reject; a rejected list is dropped whole and the phones keep the old one.
3. List owner signs: `FILTERS_SIGNING_KEY=<path> ./sign.sh` in `ytfocus-filters`. It writes `filters.json.sig` (one line of base64, `base64 -w0`) and runs `verify.sh`. NOTE (checked 2026-12-08): the PUBLISHED `ytfocus-filters` (main 531f00b) still has the original `sign.sh`/`verify.sh`: `verify.sh` only runs openssl, so it ACCEPTS a wrapped signature, a BOM and CR that the app refuses, and both scripts use fixed /tmp names. Use the replacements in `tools/filters/publisher/` (copy into that repo, see its README) or rely on `precheck.py --sig` below, which does refuse them. Also run `python3 tools/filters/precheck.py filters/filters.json --sig ../ytfocus-filters/filters.json.sig`. The signature is over the exact bytes of `filters.json`: do not reformat, re-save, or let git change line endings after signing.
   Needs: bash, openssl, python3 (the string rule, U+2028/2029, U+202A-202E, U+2066-2069 and control characters, is enforced by `tools/filters/precheck.py` and `tools/filters-publish-check.py`; the published repo has NO `check-strings.py`). The key that signs must match `pubkey.pem`: `sign.sh` writes the `.sig` first and runs `verify.sh` last, so a wrong key leaves a bad `filters.json.sig` and exits 1 ("Verification failure"). Delete that `.sig` and sign again with the right key; never commit it.
   Key match check (run once per release, needs no private key): `grep -o 'PUBLIC_KEY_B64 = "[^"]*"' app/src/main/java/com/ytfocus/app/inject/FilterList.kt | cut -d'"' -f2` must equal `grep -v -- ----- ../ytfocus-filters/pubkey.pem | tr -d '\n'`. If they differ, phones reject every list this key signs: stop and follow "Replacing the key" below.
4. Commit `filters.json`, `filters.json.sig` and nothing else in a local commit (do not push yet), clone that commit to a new directory (`git clone ytfocus-filters /tmp/clean`) and run `./verify.sh` there. It must print "Verified OK". The published `ytfocus-filters` has NO `.gitattributes` yet: add `tools/filters/publisher/gitattributes` as `.gitattributes` (`filters.json -text`) so git does not rewrite line endings on another machine. Finally run `node tools/filters/app-verify-model.js filters.json filters.json.sig pubkey.pem` (node model of the app's FilterVerifier; exit 0 = the app would accept). `bash tools/filters/dry-run-e2e.sh` runs the whole path with a throwaway key.
5. Push that one commit (it holds `filters.json` and `filters.json.sig` together). Record the commit SHA [filters-SHA].
6. Check both URLs serve the new version and the signature verifies against each:
   - https://raw.githubusercontent.com/StarryuB/ytfocus-filters/main/filters.json (and `.sig`)
   - https://cdn.jsdelivr.net/gh/StarryuB/ytfocus-filters@[filters-SHA]/filters.json (and `.sig`). Use the commit-pinned URL: `@main` on jsDelivr can serve a new `.sig` with an old `filters.json` for a while (seen 2026-12-05); the app then skips the update, which is safe but slow.
7. The same version must be in the APK's bundled copy, so the bundled and the published lists agree.

### Dry run with a test key (done 2026-12-08, `tools/filters/dry-run-release.sh`)
Runs steps 1 to 4 in `/tmp/dry` with copies of both repos and a throwaway key from `openssl ecparam -name prime256v1 -genkey -noout`. The real key is never used, nothing is pushed, steps 6 and 7 (URLs, bundled copy) cannot be tried offline. Result with bundled list version 13: precheck 20 ms, sign 40 ms, verify 21 ms, all OK.
Replacing the key (what the test key forces, and what a lost or leaked key needs): a key other than the one in `PUBLIC_KEY_B64` signs a list that the app drops. To test with a throwaway key, in the temp copy only: copy the test public key over `pubkey.pem` (`openssl ec -in test-key.pem -pubout -out pubkey.pem`), sign, verify. That proves the scripts. It does NOT prove the app accepts the list: the app still holds the real key, so a list signed with the test key is rejected on every install. Only a build with the test key in `PUBLIC_KEY_B64` (an emulator-only build, never released) would accept it. For a real key change: new `pubkey.pem` in `ytfocus-filters`, new base64 in `FilterVerifier.PUBLIC_KEY_B64` (the output of `openssl ec -pubout -outform DER | base64 -w0`), higher versionCode, then the Rollback step on a lost key.
Tamper check: one added byte to `filters.json` makes `verify.sh` fail ("Verification failure"). The real published list (version 3) still verifies with the real key.

### Kill switch and revoke (fields of filters.json)
- `"disabled": true` (boolean, optional, default false): a signed list with it is saved, so the version floor rises, but is never applied. The bundled list stays active on every phone that fetches it. Use only to stop a list that does harm. It needs the filters signing key and a higher `version`, like any list. precheck.py refuses it unless `--allow-disabled`.
- To switch filtering back on, publish a list with a still higher `version` and `disabled` absent or false. The old version cannot be reused.
- `"revoke": [versions]` (optional list of integers): saving this list deletes a cached copy of any listed version, including the saved previous copy.
- Risk: whoever holds the filters signing key can switch the filter off for every phone. Keep the key as the Keys table says; if it leaks, follow the lost-key step in Rollback.
- Check: `bundled list is not a kill switch` is pinned by `BundledFilterFileTest`.

## 3. Build and sign the APK (only the person who builds and signs the APK)
1. Clean checkout of the tag `v[VER]` on rig-a. Export env vars `YTF_KEYSTORE`, `YTF_KS_PASS` without echoing them.
## 3. Build and sign the APK
1. Clean checkout of the tag `v1.0` on rig-a. Export env vars `YTF_KEYSTORE`, `YTF_KS_PASS` without echoing them.
2. `gradle assembleRelease` (check the task name; one gradle at a time). If `YTF_KEYSTORE` is not set the release build is unsigned: treat that as a failed build, not a release.
3. Verify: `apksigner verify --print-certs <apk>` (check) shows the expected release certificate; record its SHA-256 certificate fingerprint [cert-fp] and compare with the previous release. A different fingerprint means Android refuses the update.
4. `aapt dump badging <apk>` (check) shows versionName 1.0 and the new versionCode.
5. Smoke test on the rig only (emulator): install over the previous build with `adb install -r`, restore baseline, confirm Home shows running, CA OK, a filtered page. Record the result as an emulator result.

## 4. Checksum and publish
1. `sha256sum ytfocus-1.0.apk > ytfocus-1.0.apk.sha256`. Record the full hash [apk-sha256] in RELEASE_NOTES_1.0.md (build line), in STATUS.md, and in the release page.
2. Create the GitHub release for tag `v1.0` with: the APK, the `.sha256` file, RELEASE_NOTES_1.0.md as the body. Keep the "Not verified on a real phone (A1 to A9)" section in the body.
3. State in the release body: built and signed by [name of the person who built and signed it], date [date], rig result [48 h link or summary], and that it has not been checked on a physical phone.
4. Do not attach the APK to any message to the owner. Tell him the release exists and where; he decides when to install.

## 5. After publishing
- [ ] Download the published APK from the release page and compare its sha256 with the recorded value.
- [ ] Update STATUS.md: latest APK, commit, sha256, filters version, filters-SHA.
- [ ] Watch the rig for 1 h with the published list: Home shows the new list version, no signature rejections in the log.

## 6. Rollback
APK: Android does not allow installing a lower versionCode over a higher one, and a new APK signed with a different key cannot update an installed one. So:
1. Unpublish or mark the bad release as pre-release/withdrawn on the release page (do not delete the tag: keep it for the record).
2. Fix forward: build the last good commit with a HIGHER versionCode (for example [VER].1), signed with the same keystore, and publish it the same way.
3. A user who must go back uninstalls first. This deletes keywords, topics and the certificate (they would need to install the certificate again). Say so in the notice.

Filter list: the app ignores a list that is not newer, so a rollback must be a NEW version.
1. Take the last good `filters.json` content, set `"version"` to one more than the bad one, sign, verify, push (steps 1 to 6 of the "Filter list" section above).
2. Phones that already hold the bad list pick up the new one at the first page load or VPN start after 24 h since their last check (a rejected download is retried after 1 h), or when the user opens the app (opening it forces a refresh with no hourly limit: MainActivity.onCreate calls `Filters.refresh(force = true)`, which skips the 24 h and the 1 h checks; only a refresh that is already running stops it), or when the user taps the filters row on Home after a failure. Phones that have not fetched it yet keep the last good list.
3. A bad signature or a list that fails validation is rejected by the app; the last good list or the bundled one stays. If the signing key is lost or leaked: ship an APK with a new public key (`PUBLIC_KEY_B64`), a higher versionCode, and a new `pubkey.pem`; until installs update, lists signed with the new key are rejected on old installs.

Certificate (device CA): there is no shared key; each phone makes its own. Nothing to roll back at release time. If an earlier build used a shared CA (the Nov 30 APK), the owner removes the old "YTFocus CA" from the phone; this is separate from [VER] and still waiting on the owner's answer.

## 7. What not to do
- Do not sign with a debug key, or with a key from a different keystore, even for a test copy that goes to a real phone.
- Do not re-sign or edit `filters.json` after `filters.json.sig` exists without signing again.
- Do not publish [VER] with the rig 48 h run unfinished, or with a failing test marked as skipped without a reason in TESTING.md.
- Do not describe anything as verified on a phone: none of A1 to A7 has been.
