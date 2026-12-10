// In-page probe: counts matches for every selector YTFocus depends on.
// Serialized into the page by run.mjs; `manifest` is injected as JSON.
function ytfProbe(manifest) {
  const out = [];
  for (const e of manifest) {
    let n = -1, err = null, sampleTag = null;
    try {
      const nodes = document.querySelectorAll(e.sel);
      n = nodes.length;
      if (n > 0) sampleTag = nodes[0].tagName;
    } catch (ex) { err = String(ex).slice(0, 120); }
    out.push({ id: e.id, group: e.group, sel: e.sel, ours: !!e.ours, count: n, err, sampleTag });
  }
  let cards = 0;
  try {
    cards = document.querySelectorAll(
      'ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-rich-item-renderer,' +
      'ytm-shorts-lockup-view-model,ytm-lockup-view-model,ytd-video-renderer,ytd-rich-item-renderer,' +
      'yt-lockup-view-model,ytm-playlist-panel-video-renderer').length;
  } catch (e) {}
  return {
    url: location.href,
    title: document.title,
    lang: document.documentElement.lang || '',
    consent: /consent\./.test(location.href),
    bodyTextLen: ((document.body && document.body.innerText) || '').length,
    cards,
    results: out
  };
}
