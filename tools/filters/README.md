# Filter list
filters/filters.json is the source of truth for DOM selectors, hide CSS and keyword presets (schema 1, integer version that only goes up).
The app bundles it (assets) and refreshes from https://raw.githubusercontent.com/StarryuB/ytfocus-filters/main/filters.json (fallback jsDelivr) at most every 24 h and at app start, using ETag. A list that fails validation is ignored.
Publish: bump "version", copy filters/filters.json to the ytfocus-filters repo root, push.
node tools/filters/build-css.js   regenerates assets/injection.css (legacy tools read it).
node tools/filters/extract.js     rebuilds filters.json from the current css, selector lists and Presets.kt (version resets to 1, bump after).
