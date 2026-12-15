#!/usr/bin/env node
/* Real-page feed continuation probe: real Chromium, real m.youtube.com, and the app's own payload spliced into the
   page HTML exactly the way the proxy does it (PageInjector.splice: <style id="ytf-css"> + <script id="ytf-js">
   right before </head>), so the browser parses it as part of the document and the page's Trusted Types policy is
   not bypassed. injection.js and injection.css are read from the worktree or from YTF_REV.

   Measures, over a long scroll of a real feed (search results or a channel page):
     seen        unique cards (watch/shorts href) that entered the DOM
     hidden      cards hidden at the end (keyword or automatic)
     missed      a card whose own title contains a keyword and that is still visible at the end  (never judged)
     unjudged    a matching card with no judgement attribute and no state change at all          (starved)
     flash       a hidden card that stayed visible longer than FLASH_MS after it was inserted
     flicker     a card whose hidden state changed back to visible, or changed more than twice
     growth      doc height and card count per scroll batch (a feed that stops growing is starved)

   Usage: node tools/real-feed-continuation.js <url> [batches=20] [out=/tmp/feed-continuation.json]
   Env:   YTF_REV=<git rev>  read injection.js/injection.css/filters.json from that rev
          YTF_KWS=a,b,c     keywords (default: a mix that matches part of a real feed)
          YTF_SCROLL_MS=n   wait per batch (default 1400)
*/
const CDP = require("chrome-remote-interface");
const cp = require("child_process"), fs = require("fs"), path = require("path"), os = require("os");
const ROOT = path.join(__dirname, "..");
const URL0 = process.argv[2] || "https://m.youtube.com/results?search_query=minecraft";
const BATCHES = +(process.argv[3] || 20);
const OUT = process.argv[4] || "/tmp/feed-continuation.json";
const REV = process.env.YTF_REV || "";
const KWS = (process.env.YTF_KWS || "asmr,minecraft,prank,unboxing,fortnite,roblox,reaction").split(",");
const CHS = (process.env.YTF_CH || "").split(",").filter(Boolean);
const FLASH_MS = 250;
const SCROLL_MS = +(process.env.YTF_SCROLL_MS || 1400);
const UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Mobile Safari/537.36";

const read = p => REV ? cp.execFileSync("git", ["show", REV + ":" + p], { cwd: ROOT, encoding: "utf8", maxBuffer: 1 << 28 })
                      : fs.readFileSync(path.join(ROOT, p), "utf8");
const selectors = JSON.stringify(JSON.parse(read("filters/filters.json")).selectors);
const cfg = JSON.stringify({
  keywords: KWS, hideChannels: CHS, showKeywords: [], showChannels: [],
  hideShorts: true, hideMixes: true, hidePlaylist: false, hideComments: false, hideMerch: false,
  hideVideoInfo: false, hideHeader: false, hideNotifications: false, hideInaptShelves: false,
});
const js = read("app/src/main/assets/injection.js").replace("__YTF_SELECTORS__", () => selectors).replace("__YTF_CONFIG__", () => cfg);
const css = read("app/src/main/assets/injection.css");
const payloadHtml = '<style id="ytf-css">' + css + '</style>\n<script id="ytf-js">' + js + '</script>\n<script>window.__ytfPayloadRan=1</script>';

const recorder = `(function(){
  var P = window.__probe = { cards: {}, batch: 0, errors: [] };
  window.addEventListener('error', function(e){ P.errors.push(String(e.message).slice(0,160)); }, true);
  window.__probeCsp = [];
  document.addEventListener('securitypolicyviolation', function(e){ window.__probeCsp.push(e.violatedDirective); });
  function hrefOf(el){ var a = el.querySelector && el.querySelector('a[href*="/watch?v="], a[href*="/shorts/"]'); return a ? a.getAttribute('href') : null; }
  function cardOf(n){
    var el = n.nodeType === 1 ? n : n.parentElement;
    for (var i = 0; i < 8 && el; i++){
      if (el.matches && el.matches('ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-video-renderer, ytm-rich-item-renderer, ytm-grid-video-renderer, ytm-playlist-renderer, ytm-radio-renderer, ytm-reel-item-renderer, ytm-search-refinement-card-renderer')) return el;
      el = el.parentElement;
    }
    return null;
  }
  function titleOf(el){ var t = el.querySelector('h3, h4, a#video-title, .yt-core-attributed-string'); return t ? (t.textContent || '').replace(/\\s+/g, ' ').trim() : ''; }
  function note(el){
    var h = hrefOf(el); if (!h) return;
    var c = P.cards[h];
    if (!c) c = P.cards[h] = { href: h, title: titleOf(el), first: performance.now(), batch: P.batch, hiddenAt: null, back: 0, states: 0, tl: [], kw: false, auto: false };
    if (!c.title) c.title = titleOf(el);
    var hid = el.classList.contains('ytf-keyword-hidden');
    var prev = c.tl.length ? c.tl[c.tl.length - 1].h : false;
    if (!c.tl.length || prev !== hid) {
      c.tl.push({ t: Math.round(performance.now()), h: hid });
      if (hid && c.hiddenAt === null) c.hiddenAt = performance.now();
      if (!hid && c.tl.length > 1) c.back++;
    }
    c.states = c.tl.length;
    c.kw = el.getAttribute('data-ytf-kw') === '1';
    c.auto = el.getAttribute('data-ytf-auto') === '1';
    c.lastHidden = hid;
  }
  var mo = new MutationObserver(function(muts){
    for (var i = 0; i < muts.length; i++){
      var m = muts[i];
      if (m.type === 'childList') { for (var j = 0; j < m.addedNodes.length; j++){ var c = cardOf(m.addedNodes[j]); if (c) note(c); } }
      else if (m.type === 'attributes') note(m.target);
    }
  });
  function start(){ P.nodesAtInstall = document.getElementsByTagName('*').length;
    mo.observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'data-ytf-kw', 'data-ytf-auto'] }); }
  if (document.documentElement) start(); else { var t = setInterval(function(){ if (document.documentElement) { clearInterval(t); start(); } }, 0); }
  window.__probeBatch = function(n){ P.batch = n; };
  window.__probeSnap = function(){
    var out = { cards: [], errors: P.errors, csp: window.__probeCsp, nodesAtInstall: P.nodesAtInstall || 0,
      payloadRan: window.__ytfPayloadRan === 1, styleThere: !!document.getElementById('ytf-css'),
      trustedTypes: window.trustedTypes ? 'present' : 'absent' };
    for (var k in P.cards) { var c = P.cards[k];
      out.cards.push({ href: c.href, title: c.title, first: Math.round(c.first), batch: c.batch,
        hiddenAt: c.hiddenAt === null ? null : Math.round(c.hiddenAt), lastHidden: !!c.lastHidden,
        states: c.states, back: c.back, tl: c.tl.slice(0, 40), kw: !!c.kw, auto: !!c.auto }); }
    out.now = Math.round(performance.now());
    out.scrollY = Math.round(window.scrollY);
    out.docH = Math.round(document.documentElement.scrollHeight);
    out.url = location.href;
    out.scrollRange = Math.round(document.documentElement.scrollHeight - window.innerHeight);
    out.notice = document.querySelectorAll('.ytf-blocked-notice, .ytf-blocked, .ytf-unavailable').length;
    out.noticeVisible = (function(){ var n = document.querySelector('.ytf-blocked-notice, .ytf-blocked'); if (!n) return 0; var r = n.getBoundingClientRect(); return (r.width > 0 && r.height > 0) ? 1 : 0; })();
    return out;
  };
})();`;

const sleep = ms => new Promise(r => setTimeout(r, ms));

(async () => {
  const userDir = fs.mkdtempSync(path.join(os.tmpdir(), "ytf-real-"));
  const proc = cp.spawn("/usr/bin/chromium", ["--headless=new", "--no-sandbox", "--disable-gpu", "--disable-dev-shm-usage",
    "--remote-debugging-port=9223", "--user-data-dir=" + userDir, "--window-size=412,915", "--no-first-run",
    "--autoplay-policy=no-user-gesture-required"], { stdio: ["ignore", "ignore", "pipe"] });
  let client;
  for (let i = 0; i < 60; i++) { try { client = await CDP({ port: 9223 }); break; } catch (_) { await sleep(250); } }
  if (!client) { console.log("could not attach to chromium"); process.exit(2); }
  const { Page, Runtime, Emulation, Fetch } = client;
  const spliced = { documents: 0, lastBytes: 0 };
  try {
    await Page.enable(); await Runtime.enable();
    await Emulation.setUserAgentOverride({ userAgent: UA, platform: "Linux armv8l", acceptLanguage: "en-US,en" });
    await Emulation.setDeviceMetricsOverride({ width: 412, height: 915, deviceScaleFactor: 2, mobile: true });
    await Page.addScriptToEvaluateOnNewDocument({ source: recorder });
    await Fetch.enable({ patterns: [{ urlPattern: "*", requestStage: "Response" }] });
    client.on("Fetch.requestPaused", async ev => {
      try {
        if (ev.resourceType === "Document" && ev.responseStatusCode) {
          const r = await Fetch.getResponseBody({ requestId: ev.requestId });
          const html = r.base64Encoded ? Buffer.from(r.body, "base64").toString("utf8") : r.body;
          const i = html.toLowerCase().indexOf("</head>");
          const out = i >= 0 ? html.slice(0, i) + payloadHtml + html.slice(i) : payloadHtml + html;
          spliced.documents++; spliced.lastBytes = out.length;
          /* the app's proxy drops the page CSP (Http1.SKIP_RESP), which is what lets the inline payload run in the WebView */
          const headers = (ev.responseHeaders || []).filter(h => !/^(content-length|content-encoding|transfer-encoding|content-security-policy|content-security-policy-report-only)$/i.test(h.name));
          await Fetch.fulfillRequest({ requestId: ev.requestId, responseCode: ev.responseStatusCode, responseHeaders: headers,
            body: Buffer.from(out, "utf8").toString("base64") });
          return;
        }
        await Fetch.continueRequest({ requestId: ev.requestId });
      } catch (e) { try { await Fetch.continueRequest({ requestId: ev.requestId }); } catch (_) {} }
    });
    await Page.navigate({ url: URL0 });
    for (let i = 0; i < 80; i++) {
      const r = await Runtime.evaluate({ expression: "document.readyState", returnByValue: true }).catch(() => null);
      if (r && String(r.result.value) === "complete") break;
      await sleep(500);
    }
    await sleep(3500);
    const head = await Runtime.evaluate({ expression: "JSON.stringify({url:location.href,title:document.title,ran:window.__ytfPayloadRan===1,style:!!document.getElementById('ytf-css')})", returnByValue: true });
    console.error("[probe] loaded " + head.result.value + " splicedDocs=" + spliced.documents);
    const snaps = [];
    for (let b = 1; b <= BATCHES; b++) {
      await Runtime.evaluate({ expression: `window.__probeBatch && window.__probeBatch(${b}); window.scrollTo(0, document.documentElement.scrollHeight);` });
      await sleep(SCROLL_MS);
      const s = await Runtime.evaluate({ expression: "JSON.stringify(window.__probeSnap())", returnByValue: true });
      let snap = {}; try { snap = JSON.parse(s.result.value || "{}"); } catch (_) {}
      snaps.push({ batch: b, seen: (snap.cards || []).length, scrollY: snap.scrollY, docH: snap.docH, url: snap.url });
      console.error("[probe] batch " + b + " cards=" + (snap.cards || []).length + " y=" + snap.scrollY + " h=" + snap.docH);
    }
    /* the three guards ensureFill() uses, measured in the page: which one is on decides the fix */
    const diag = await Runtime.evaluate({ expression: `JSON.stringify((function(){
      var CARD = 'ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-video-renderer, ytm-rich-item-renderer, ytm-grid-video-renderer, ytm-playlist-renderer, ytm-radio-renderer, ytm-reel-item-renderer, ytm-search-refinement-card-renderer';
      var all = document.querySelectorAll(CARD);
      var vis = 0; for (var i = 0; i < all.length; i++) if (!all[i].classList.contains('ytf-keyword-hidden') && !all[i].closest('.ytf-keyword-hidden')) { vis++; }
      return { cards: all.length, visibleCards: vis,
        messageRenderer: document.querySelectorAll('ytm-message-renderer, ytd-message-renderer').length,
        sentinel: document.querySelectorAll('ytm-continuation-item-renderer, ytd-continuation-item-renderer').length,
        fillSpacer: !!document.getElementById('ytf-fill'),
        endLine: (document.getElementById('ytf-end') || {}).textContent || '',
        scrollRange: Math.round(document.documentElement.scrollHeight - window.innerHeight),
        docH: Math.round(document.documentElement.scrollHeight),
        path: location.pathname };
    })())`, returnByValue: true });
    let diagObj = {}; try { diagObj = JSON.parse(diag.result.value || "{}"); } catch (_) {}
    console.error("[probe] diag " + JSON.stringify(diagObj));
    const fin = await Runtime.evaluate({ expression: "JSON.stringify(window.__probeSnap())", returnByValue: true });
    const snap = JSON.parse(fin.result.value || "{}");
    const cards = snap.cards || [];
    const match = t => { const s = String(t || "").toLowerCase(); return KWS.some(k => k && s.includes(k.toLowerCase())); };
    const missed = cards.filter(c => match(c.title) && !c.lastHidden);
    const unjudged = missed.filter(c => !c.kw && !c.auto && c.states === 0);
    const flash = cards.filter(c => c.hiddenAt !== null && (c.hiddenAt - c.first) > FLASH_MS);
    const flicker = cards.filter(c => c.back > 0 || c.states > 2);
    const out = {
      rev: REV || "worktree", url: URL0, batches: BATCHES, keywords: KWS, hideChannels: CHS, splicedDocuments: spliced.documents,
      payloadRan: snap.payloadRan, styleThere: snap.styleThere, trustedTypes: snap.trustedTypes,
      nodesAtInstall: snap.nodesAtInstall, pageErrors: snap.errors || [], csp: snap.csp || [], finalUrl: snap.url,
      seen: cards.length, hidden: cards.filter(c => c.lastHidden).length, kwHidden: cards.filter(c => c.kw).length,
      autoHidden: cards.filter(c => c.auto).length, matched: cards.filter(c => match(c.title)).length,
      missed: missed.length, unjudged: unjudged.length, flash: flash.length, flicker: flicker.length,
      flashMs: flash.map(c => c.hiddenAt - c.first).sort((a, b) => a - b),
      notice: snap.notice, noticeVisible: snap.noticeVisible, finalScrollRange: snap.scrollRange,
      visibleGaps: flicker.map(c => { var g = [], last = null; for (const e of (c.tl || [])) { if (last && last.h && !e.h) g.push(e.t - last.t); last = e; } return { title: c.title.slice(0, 60), visibleMs: g, tl: c.tl }; }),
      missedSample: missed.slice(0, 12).map(c => ({ batch: c.batch, title: c.title.slice(0, 70), kw: c.kw, auto: c.auto, states: c.states })),
      flickerSample: flicker.slice(0, 12).map(c => ({ title: c.title.slice(0, 60), states: c.states, back: c.back })),
      growth: snaps.map(s => ({ b: s.batch, cards: s.seen, h: s.docH })),
      diag: diagObj,
      cards,
    };
    fs.writeFileSync(OUT, JSON.stringify(out, null, 1));
    const { cards: _c, ...summary } = out;
    console.log(JSON.stringify(summary, null, 1));
  } finally {
    try { await client.close(); } catch (_) {}
    try { proc.kill("SIGKILL"); } catch (_) {}
    try { fs.rmSync(userDir, { recursive: true, force: true }); } catch (_) {}
  }
})().catch(e => { console.log("PROBE FAILED: " + (e && e.stack || e)); process.exit(1); });