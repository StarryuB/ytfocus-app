# Selector audit how-to

## Run it

```
NODE_PATH=<dir with jsdom> node tools/selector-audit.js . --write
```

- Reads selectors from `filters/filters.json` (`selectors.*` lists and every rule in `css`).
- Matches them against the committed captures (`tests/dom-regression/fixtures`, `tools/fixtures`) with jsdom.
- `--write` regenerates `docs/SELECTOR-AUDIT.md` and `tools/selector-locks.json`. Commit both together.
- Extra uncommitted dumps go in as a comma-separated third argument:
  `node tools/selector-audit.js . /path/m-home.html,/path/d-watch.html.gz --write`
  `.html` and `.html.gz` both work. Their rows are marked "LIVE (uncommitted dump only)" until the file is committed.

## Read the table

- **LIVE**: the selector matched at least one element in a committed capture.
- **LIVE (uncommitted dump only)**: matched only an uncommitted dump. Commit the dump or treat the row as weak evidence.
- **ATTR-GATED**: the element structure matches but the gating attribute (`page-subtype`, `data-ytf-page`) is absent in a static capture; the app sets it at runtime. Not a failure.
- **DEAD**: no committed capture contains the feature. This is not proof the selector is wrong: lazy comments, live chat, ads and desktop-only parts are simply not in the captures. Rows that no rig capture can serve are marked "không đo được trên anon rig" in the evidence column.
- The evidence column ("data: ... in real ytInitialData") comes from `tools/fixtures/watch-initialdata-renderers.json`, a renderer census of a real anonymous watch response; it says the renderer existed in the data, not that the CSS selector matched.

## Add a capture

1. Save the page as `.html` or `.html.gz` into `tests/dom-regression/fixtures/` (committed, part of the regression set) or keep it outside the repo and pass it as an extra argument.
2. Name it after the page: `watch-*.html.gz`, `m-*.html` for mobile, `d-*.html` for desktop.
3. Re-run with `--write` and commit `docs/SELECTOR-AUDIT.md`, `tools/selector-locks.json` and the new capture together.
4. For a renderer census update, refresh `tools/fixtures/watch-initialdata-renderers.json` from a fresh ytInitialData instead.
