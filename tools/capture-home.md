# Capture a signed-in Home / Subscriptions / Shorts page

The repo has no real signed-in capture, so the Home and Subscriptions JSON paths are tested only with synthetic data. This tool saves a real one.

Use a TEST account. Nobody's personal account is used by the rig or by any agent. A person who owns a test account (or a rig that has one) runs it.

## Steps

1. Start Cromite (or Chrome) on the phone, sign in to the test account at m.youtube.com, open Home once.
2. Forward DevTools to the computer: `adb forward tcp:9222 localabstract:chrome_devtools_remote`
3. From the repo root: `node tools/capture-signedin.mjs --cdp http://127.0.0.1:9222`
   Options: `--pages home,subs,shorts`, `--out DIR` (default tests/fixtures/real-signedin/), `--name "Display Name"` (repeat; extra names to blank out).
4. Check `tests/fixtures/real-signedin/{home,subs,shorts}.json`, then commit them.

## What it does and does not do

- Opens its own tab, reads `ytInitialData` (and `ytInitialReelWatchSequenceResponse` on Shorts), closes the tab.
- Refuses to save when the browser is signed out (exit 4).
- Never reads cookies or storage and never opens account pages. The cookie jar stays in the browser.
- Removes: visitorData, responseContext, tracking and click params, session and id tokens, account name and handle (found in the data, plus any `--name`), email addresses. Continuation tokens and request params become "x".
- Keeps the renderer shape (richGridRenderer, videoRenderer, shortsLockupViewModel, continuationItemRenderer ...), which is what the filters are tested on.

Exit codes: 1 nothing saved or bad page name, 2 cannot reach the browser, 3 no page data in 30 s, 4 signed out.

## Test

`node tools/capture-signedin-test.js` checks the sanitizer on synthetic data and that the script has no cookie or storage calls. It is picked up by tools/run-parity.sh. It does not need a browser.
