# Filter list publishing

Rules for the remote filter list (`filters.json` plus `filters.json.sig`). Read from `FilterList.kt`, `tools/filters/precheck.py` and RELEASING.md section 2. The full release steps are in RELEASING.md; this page is the short rule set.

## What the app accepts

- Version: an integer from 1 to 1,000,000 (`MAX_VERSION`). A downloaded list is applied only when its version is higher than the bundled list (`FilterList.effective`: `cand.version <= bundled.version` keeps the bundled list). On a tie the bundled list stays. An update is also refused unless its version is above the highest version ever accepted on that phone. A rollback is a new, higher version.
- Signature: ECDSA P-256 with SHA-256 (`SHA256withECDSA`), a DER signature as one line of base64, at most 200 characters, fetched from the list URL plus `.sig` (at most 4096 bytes). It covers the exact UTF-8 bytes of `filters.json`. The public key is `PUBLIC_KEY_B64` in `FilterList.kt`; the private key is held by the list owner and is never in the repo. The app checks the signature before it parses the body. A bad or missing signature drops the list and the phone keeps the old one.
- Content: `schema` 1; at most 1,000,000 bytes; `css` at most 400,000 characters, with no `</`, `<!--`, `@import`, `expression(` or remote `url(`, and no rule that matches the whole page; every selector group the app needs present and non-empty; `revoke` at most 50 versions. One bad field drops the whole list.

## CSS must match the APK

The bundled `filters/filters.json` css is byte-equal to `app/src/main/assets/injection.css` (`tools/css-sync-test.js`). A published list with a higher version replaces the css the APK ships. So build the published list from the bundled file and change only `version` (and fields you meant to change). Never publish css that differs from `injection.css` by accident. Example: the hideHeader rule on mobile hides only the logo, the page title and the Open App button; an older published rule that hides the whole top bar would take the search box away again.

## Make and sign a list

1. Edit `filters/filters.json` in the app repo and raise `version`. Keep css byte-equal to `injection.css`.
2. Copy it to `ytfocus-filters`, then run `python3 tools/filters/precheck.py filters/filters.json --same-as ../ytfocus-filters/filters.json`. It must print `PRECHECK OK`.
3. The list owner signs: `FILTERS_SIGNING_KEY=<path> ./sign.sh` in `ytfocus-filters`. It writes `filters.json.sig` and runs `verify.sh`, which must print `Verified OK`. Do not reformat the file after signing.
4. Commit `filters.json` and `filters.json.sig` in one commit, clone it fresh, run `./verify.sh`, push, then check both URLs (raw.githubusercontent.com and jsDelivr pinned to the commit).
5. The bundled copy in the APK source must be the same version as the published one.

The signing key, step 3 and the push are the list owner's. See RELEASING.md for the key match check, the kill switch (`disabled`) and the lost-key steps.
