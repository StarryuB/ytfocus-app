# YTFocus DOM regression harness

Detects YouTube DOM changes before they silently break the filter. Parses
`app/src/main/assets/injection.css` and `injection.js` into a manifest of every
selector the app depends on (154 entries, 28 groups), then loads real
m.youtube.com pages in Cromite on the Android VM over CDP and counts matches
per selector. A selector that matched before and now matches nothing is a
BROKE signal: YouTube renamed or removed it.

## Pages probed

home, search (`/results`), watch (`/watch?v=aqz-KE-bpKQ`), channel
(`@BlenderOfficial`), channel-shorts, one dynamic short (first lockup found on
channel-shorts), subscriptions. Hidden elements stay in the DOM
(`display:none`), so counts are valid whether or not the YTFocus VPN is on.

## Run (on the rig-b rig)

```
adb -s emulator-5554 forward tcp:9222 localabstract:chrome_devtools_remote
node run.mjs --assets ../../app/src/main/assets --write-baseline   # first time
node run.mjs --assets ../../app/src/main/assets                    # every check
```

Exit code 1 = at least one BROKE selector; `results/diff.json` lists every
change, `results/<page>.png` screenshots each page, `results/latest.json` the
raw counts. The harness opens its own tab and closes it; it never touches
other tabs.

## When something breaks

Confirm on the screenshot, find YouTube's new name for the element (DevTools
on the same page), patch `injection.css`/`injection.js`, re-run until the diff
is green again, then report the selector change for merge to main.

## Keyword exposure (what page scripts can still learn)

`app/src/test/keyword-exposure-dom-test.js` (jsdom, real `m-search` fixture, synthetic secrets) plays a page script that ran first and checks that the
user's keywords and channels are not readable from: a MutationObserver (added/removed node data, attributes, old values), the markup after the run,
new globals / storage / console / error events, and `#ytf-js` / `document.scripts`.

Known limits, not closed:
- An observer registered before the injected script with `characterData` and `characterDataOldValue` sees the old text of the config script while it is
  emptied. This cannot be beaten while the config sits in a script element at page load.
- A fake-card probe: a page can insert a card and read the filter's hide class, which tells it whether a word is a keyword. Hiding must stay visible
  to the page, so this is a design limit. Check 5 in the test only prints it.
- The test assumes `<` in the config is escaped as `\u003c`; the Kotlin escaping is covered by `ConfigScriptSafeTest`, not here.
- jsdom only: not run in a real browser, no timing side channels.
