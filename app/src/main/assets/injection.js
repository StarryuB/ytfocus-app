/* YTFocus injection — Unhook-style hiding + keyword filter for youtube.com
 * Config JSON is substituted by the proxy at injection time (single placeholder below).
 * No innerHTML writes with external data; DOM APIs only.
 */
(function () {
  'use strict';
  /* The substituted config (the user's keywords) is this element's text. Take it out of the DOM now, before any page script runs, so YouTube's own JS cannot read it
     from document.getElementById('ytf-js').textContent. The Text node is emptied first: a MutationObserver registered earlier is handed the removed node, which would still carry the keywords. CFG and SEL below are already compiled values, so nothing here needs the element again. */
  try { var me = document.currentScript; if (me && me.id === 'ytf-js') { if (me.firstChild) me.firstChild.data = ''; me.textContent = ''; if (me.parentNode) me.parentNode.removeChild(me); } } catch (_) {}
  var CFG = __YTF_CONFIG__;
  /* How many items the Kotlin layer cut out of THIS document (top-level ytfRemoved in ytInitialData). Read lazily (the data script comes after this one) and only while the
     page is still the document it came with: a later in-page navigation has its own data, which this count does not describe. */
  var DOC_URL = location.pathname + location.search;
  function docRemoved() {
    try {
      if (location.pathname + location.search !== DOC_URL) return 0;
      var n = window.ytInitialData && window.ytInitialData.ytfRemoved;
      return n > 0 ? +n : 0;
    } catch (e) { return 0; }
  }
  /* DOM selectors come from the filter list (filters.json), substituted here by the proxy. */
  var SEL = __YTF_SELECTORS__;
  /* The three YouTube SPA events this script listens to. They come from filters.json (selectors.events) when the list carries
     them, so a rename can be fixed by publishing a filter list instead of an APK; the built-in names are the fallback, used
     whenever the key is missing or a value is not a string, so an older list can never leave the filter deaf to navigation. */
  var EVENTS = { navigateFinish: 'yt-navigate-finish', pageDataUpdated: 'yt-page-data-updated', navigationStart: 'yt-navigation-start' };
  (function () {
    var e = (SEL && typeof SEL === 'object' && SEL.events && typeof SEL.events === 'object') ? SEL.events : null;
    if (!e) return;
    for (var k in EVENTS) if (Object.prototype.hasOwnProperty.call(EVENTS, k) && typeof e[k] === 'string' && e[k]) EVENTS[k] = e[k];
  })();
  /* A selector list can come from a remote update: one invalid entry must not make every querySelector of its group
     throw (that would switch the whole filter off), so invalid or non-string entries are dropped once, here. */
  var selOk = {};
  function okSel(s) {
    if (typeof s !== 'string' || s === '') return false;
    if (Object.prototype.hasOwnProperty.call(selOk, s)) return selOk[s];
    var ok = true;
    try { document.createDocumentFragment().querySelector(s); } catch (e) { ok = false; }
    selOk[s] = ok; return ok;
  }
  function selList(k) { var l = SEL && SEL[k]; return Array.isArray(l) ? l.filter(okSel) : []; }
  function arr(x) { return Array.isArray(x) ? x : []; }
  /* an empty group must never throw (querySelector('') is a SyntaxError): use a selector that matches nothing */
  function selJoin(k) {
    var l = selList(k);
    /* a group whose own selectors died and whose fallback matched: the fallback is queried with them for the rest of this page load */
    if (hl && hl.adopted && hl.adopted[k] && typeof HL_FB !== 'undefined' && HL_FB[k]) l = l.concat([HL_FB[k]]);
    var j = l.filter(Boolean).join(',');
    return j === '' ? ':not(*)' : j;
  }
  /* The comment body selector: filters.json commentText when the list carries it (so a rename is a filter-list push, not an
     APK), the built-in pair when it does not. Before this, the code read the pair directly and filters.json's commentText
     entry was never consulted: editing it changed nothing. */
  var COMMENT_TEXT = (function () { var s = selJoin('commentText'); return s === ':not(*)' ? '#content-text, .comment-text' : s; })();
  if (!CFG || typeof CFG !== 'object') return;
  /* One run per document: a second injection into the same window (double proxy pass, replayed script) would add a second observer and a second set of listeners. */
  try { var DONE = Symbol.for('ytf.injected'); if (window[DONE]) return; Object.defineProperty(window, DONE, { value: true }); } catch (_) {}

  var root = document.documentElement;
  var pageLang = (root.lang || '').toLowerCase();

  /* ---------- toggle classes on <html> (CSS does the hiding) ---------- */
  var FLAGS = {
    hideHome: 'ytf-hide-home',
    hideSidebar: 'ytf-hide-sidebar',
    hideRecommended: 'ytf-hide-recommended',
    hideChat: 'ytf-hide-chat',
    hidePlaylist: 'ytf-hide-playlist',
    hideFundraiser: 'ytf-hide-fundraiser',
    hideEndscreen: 'ytf-hide-endscreen',
    hideEndcards: 'ytf-hide-endcards',
    hideShorts: 'ytf-hide-shorts',
    hideComments: 'ytf-hide-comments',
    hideMixes: 'ytf-hide-mixes',
    hideMerch: 'ytf-hide-merch',
    hideVideoInfo: 'ytf-hide-videoinfo',
    hideHeader: 'ytf-hide-header',
    hideNotifications: 'ytf-hide-notifications',
    hideInapt: 'ytf-hide-inapt',
    hideExplore: 'ytf-hide-explore',
    hideSubscriptions: 'ytf-hide-subscriptions',
    hideActionBar: 'ytf-hide-actionbar',
    hideChannelBar: 'ytf-hide-channelbar',
    hideDescription: 'ytf-hide-description',
    hideCommentAvatars: 'ytf-hide-comment-avatars',
    disableAnnotations: 'ytf-disable-annotations'
  };
  for (var k in FLAGS) {
    /* with the Home redirect on, Subscriptions is the landing page: hiding it would send the user to a blank page */
    if (k === 'hideSubscriptions' && CFG.redirectHomeToSubs) continue;
    if (CFG[k]) root.classList.add(FLAGS[k]);
  }

  /* ---------- Mix page on <html>: a Mix is the ordinary playlist panel with list=RD (real 2026-12-14 capture: one
     ytd-playlist-panel-renderer, no radio renderer at all), so hideMixes can only key on the URL. ---------- */
  function markMixPage() {
    var mix = /[?&]list=RD/.test(location.search || '');
    if (mix) root.classList.add('ytf-mix-page'); else root.classList.remove('ytf-mix-page');
  }
  markMixPage();

  /* ---------- page type on <html>, so CSS does not depend on YouTube's page-subtype ---------- */
  function ytfPageType(path) {
    if (path === '/' || path === '') return 'home';
    if (path.indexOf('/feed/subscriptions') === 0) return 'subscriptions';
    if (path.indexOf('/feed/explore') === 0 || path.indexOf('/feed/trending') === 0) return 'explore';
    return 'other';
  }
  /* title captured when the path changes: until YouTube updates it, document.title still belongs to the previous page */
  var navTitle = null, lastPath = location.pathname;
  /* the title the page we are leaving had settled on, and the title seen at the last sweep: curTitle() blanks a title only
     while it is still the PREVIOUS page's. Comparing with navTitle blanked the new title too whenever YouTube updated
     document.title before the path-change hook ran (opening /shorts/ 2026-12-14: the first Short then never had a title,
     so a blocked one was never skipped). */
  var prevPathTitle = '', lastSettledTitle = '';
  /* the user's own content: Library, History, playlists. A /watch opened from there (or with list=PL/LL/WL) is not blocked by Show-only topics,
     same as the JSON side; Hide keywords and Hide channels still block it. The context sticks across watch -> watch (autoplay, next in playlist)
     and ends at the first page that is neither a watch page nor Library. */
  var LIB_RE = /^\/(feed\/(library|history|playlists|you)|playlist)(?:[\/?#]|$)/;
  /* /embed/ID is the player alone: an embedded player on another site is still a youtube.com document, so it gets this script too and a
     blocked video must not play there either */
  var WATCH_RE = /^\/(watch|embed\/[\w-]+|live\/[\w-]+|v\/[\w-]+)\/?$/;
  var ownCtx = false;
  try { if (document.referrer) ownCtx = LIB_RE.test(new URL(document.referrer).pathname) && WATCH_RE.test(location.pathname); } catch (e) { /* no referrer */ }
  function noteNav() {
    if (location.pathname !== lastPath) {
      var old = lastPath;
      prevPathTitle = lastSettledTitle;
      lastPath = location.pathname; navTitle = document.title; clearBlocked(); resetSkipState();   /* a path change ends the Shorts visit */
      if (LIB_RE.test(old)) ownCtx = WATCH_RE.test(lastPath);
      else if (!WATCH_RE.test(lastPath)) ownCtx = false;
    }
  }
  function ownWatch() { return WATCH_RE.test(location.pathname) && (ownCtx || /[?&]list=(PL|LL|WL)/.test(location.search)); }
  function normTitle(t) { return norm(String(t || '').replace(/\s*-\s*YouTube$/, '')); }
  function curTitle() {
    var t = normTitle(document.title);
    if (!t || t === 'youtube' || t === 'm.youtube.com') return '';   /* YouTube's placeholder is not a title */
    if (prevPathTitle && t === prevPathTitle) return '';             /* the page we just left still owns document.title */
    return t;
  }
  /* keyword-blocked Short must never flash: with keywords set, every /shorts/ page starts hidden (same CSS as ytf-skipping)
     and is revealed once the overlay title is known and allowed; 2.5 s safety so a page without a title never stays hidden */
  var preHideT = 0;
  function preHideShorts() {
    /* runs before the rules are packed (line ~226), so it reads the raw list on that first call and the count after */
    var on = location.pathname.indexOf('/shorts/') === 0 && !CFG.hideShorts && (kws ? kws.n : (CFG.keywords ? CFG.keywords.length : 0)) > 0;
    if (!on) { root.classList.remove('ytf-shorts-check'); return; }
    if (root.classList.contains('ytf-shorts-check')) return;
    root.classList.add('ytf-shorts-check');
    clearTimeout(preHideT); preHideT = setTimeout(function () { root.classList.remove('ytf-shorts-check'); }, 2500);
  }
  function ytfSetPage() { swEp++; noteNav(); preHideShorts(); try { redirectShorts(); } catch (e) { /* CFG not ready on the very first call */ } root.setAttribute('data-ytf-page', ytfPageType(location.pathname)); }
  ytfSetPage();
  [EVENTS.navigateFinish, 'popstate', 'ytf-locchange'].forEach(function (ev) { window.addEventListener(ev, ytfSetPage); });
  ['pushState', 'replaceState'].forEach(function (fn) {
    var orig = history[fn];
    history[fn] = function () {
      var r = orig.apply(this, arguments);
      try { window.dispatchEvent(new Event('ytf-locchange')); } catch (e) {}
      return r;
    };
  });

  /* ---------- text normalization: lowercase + strip diacritics (incl. Vietnamese đ) ---------- */
  function norm(s) {
    /* mirror of JsonFilter.norm (Kotlin) */
    return jtrim(foldMarks(foldMarks(String(s || '').replace(/\p{Cf}+/gu, '').replace(/[\u2120\u2122]/g, '') /* trade mark signs: NFKD would turn them into letters (Blender(tm) = blendertm) */) /* pre-pass: bounds mark runs before NFKD */
      .normalize('NFKD')) /* NFKD folds full-width/circled/math-bold/ligatures */
      .normalize('NFC')
      .replace(/[đĐðÐ]/g, 'd')
      .toLowerCase()
      .replace(/\u00DF/g, 'ss') /* sharp s and final sigma: lowercase leaves them, mirror of JsonFilter.norm */
      .replace(/\u03C2/g, '\u03C3')
      .replace(/\u0131/g, 'i') /* Turkish dotless i: toLowerCase('I') is 'i', so a keyword typed with i-dotless never matched the capitals */
      .replace(/[\u2018\u2019\u201B\u2032]/g, "'") /* curly quotes: a keyword typed with a straight one must match the curly one in a title */
      .replace(/[\u201C\u201D\u201F]/g, '"')
      .replace(/\s+/g, ' '));
  }

  /* trim like Kotlin's trim(): JS trim() keeps U+001C..001F at the edge, Kotlin removes them (isWhitespace). A loop, not a regex, so a hostile run of them stays linear. */
  var WSC = /[\s\u001C-\u001F]/;
  function jtrim(s) { var i = 0, j = s.length; while (i < j && WSC.test(s.charAt(i))) i++; while (j > i && WSC.test(s.charAt(j - 1))) j--; return s.slice(i, j); }

  /* Accents fold only after Latin/Greek/Cyrillic letters. In Hangul, kana, Thai and Indic scripts the
     decomposed marks are part of the letter (voicing, vowels), so stripping them merges different words.
     Kept mark runs are capped at 16 so a hostile run cannot make NFKD reordering quadratic. */
  var KEEP_BASE_RE = /(?![\p{Script=Latin}\p{Script=Greek}\p{Script=Cyrillic}])\p{L}/u;
  function foldMarks(s) {
    /* fast path: no letter outside Latin/Greek/Cyrillic, so every mark folds (the common case, native speed) */
    if (!KEEP_BASE_RE.test(s)) return s.replace(/\p{M}+/gu, '');
    return s.replace(/(\P{M})(\p{M}+)|^\p{M}+/gu, function (m, b, ms) {
      if (b === undefined) return '';
      if (!KEEP_BASE_RE.test(b)) return b;
      return ms.length > 16 ? b + Array.from(ms).slice(0, 16).join('') : m;
    });
  }

  /* ---------- keyword parsing: line syntax ----------
   *   word / multi word phrase   -> contains (default)
   *   =word                      -> exact word (word boundaries)
   *   ^start                     -> title/channel starts with
   */
  function parseKw(line) {
    /* NFKC so full-width "！" counts as the exclusion marker; split on "!" at line start or after whitespace */
    var parts = jtrim(String(line || '').replace(/\p{M}{17,}/gu, function (m) { return Array.from(m).slice(0, 16).join(''); } /* bound mark runs: NFKC reordering is quadratic */).replace(/[\u2120\u2122]/g, '').normalize('NFKC').replace(/\p{Cf}/gu, '')).split(/(?:^|\s)!/);
    var excl = parts.slice(1).map(function (x) {
      x = jtrim(x); var w = x.charAt(0) === '='; if (w) x = x.slice(1);
      var t = norm(x); return t ? { text: t, word: w } : null;
    }).filter(Boolean);
    var raw = jtrim(parts[0]);
    if (!raw) return null;
    var mode = 'contains';
    if (raw.charAt(0) === '=') { mode = 'word'; raw = raw.slice(1); }
    else if (raw.charAt(0) === '^') { mode = 'starts'; raw = raw.slice(1); }
    var text = norm(raw).trim();
    if (!text) return null;
    return { mode: mode, text: text, excl: excl };
  }
  function chanLine(x) { return '=' + jtrim(String(x)).replace(/^[=^]+/, ''); }
  function chanKw(l) { return arr(l).map(function (x) { return parseKw(chanLine(x)); }).filter(Boolean); }
  /* The list the page matches with is packed instead of one object per line: a box can hold 2000 lines and the objects
     cost about 2 KB each (docs/KEYWORD-MEMORY.md). Only the phrases stay strings; the mode and the exclusions go into
     typed arrays. anyOf still takes a plain array of parseKw results, which the vectors and the fuzzers build. */
  /* A list from the app is {p:1, l:[...]}: one canonical line per rule, already normalised, so the page only splits it.
     A list from a hand-built config, a fixture or a vector is an array of raw lines and goes through parseKw. */
  function canonicalRule(line, mode, txt, exTxt, exStart, exCnt, exWord) {
    var s = String(line), seg = s.split(' !'), head = seg[0], m = 0, j, e, w;
    if (head.charAt(0) === '=') { m = 1; head = head.slice(1); }
    else if (head.charAt(0) === '^') { m = 2; head = head.slice(1); }
    if (!head) return;
    mode.push(m); txt.push(head);
    exStart.push(exTxt.length); exCnt.push(seg.length - 1);
    for (j = 1; j < seg.length; j++) { e = seg[j]; w = e.charAt(0) === '='; if (w) e = e.slice(1); if (!e) continue; exTxt.push(e); exWord.push(w ? 1 : 0); }
  }
  function packRules(lines, chan, packed) {
    if (packed) {
      var pm = [], pt = [], pe = [], ps = [], pc = [], pw = [];
      for (var q = 0; q < lines.length; q++) canonicalRule(lines[q], pm, pt, pe, ps, pc, pw);
      return { n: pt.length, txt: pt, mode: Uint8Array.from(pm), exTxt: pe, exStart: Uint32Array.from(ps), exCnt: Uint32Array.from(pc), exWord: Uint8Array.from(pw) };
    }
    var a = arr(lines), mode = [], txt = [], exTxt = [], exStart = [], exCnt = [], exWord = [], i, j, k, x;
    for (i = 0; i < a.length; i++) {
      if (Array.isArray(a[i])) {
        /* already parsed by the app: [mode, phrase, excl text, excl word flag, ...] */
        var pp = a[i], ph = String(pp[1] || '');
        if (!ph) continue;
        mode.push(pp[0] | 0); txt.push(ph);
        exStart.push(exTxt.length); exCnt.push((pp.length - 2) >> 1);
        for (j = 0; j < (pp.length - 2) >> 1; j++) { exTxt.push(String(pp[2 + j * 2] || '')); exWord.push(pp[3 + j * 2] ? 1 : 0); }
        continue;
      }
      k = parseKw(chan ? chanLine(a[i]) : a[i]);
      if (!k) continue;
      mode.push(k.mode === 'word' ? 1 : k.mode === 'starts' ? 2 : 0);
      txt.push(k.text);
      exStart.push(exTxt.length);
      exCnt.push(k.excl.length);
      for (j = 0; j < k.excl.length; j++) { x = k.excl[j]; exTxt.push(x.text); exWord.push(x.word ? 1 : 0); }
    }
    return { n: txt.length, txt: txt, mode: Uint8Array.from(mode), exTxt: exTxt, exStart: Uint32Array.from(exStart), exCnt: Uint32Array.from(exCnt), exWord: Uint8Array.from(exWord) };
  }
  function rsN(l) { return l.txt ? l.n : l.length; }
  function rsText(l, i) { return l.txt ? l.txt[i] : l[i].text; }
  function rsMode(l, i) { if (l.txt) return l.mode[i]; var m = l[i].mode; return m === 'word' ? 1 : m === 'starts' ? 2 : 0; }
  function rsExcl(l, i, hay) {
    if (!l.txt) return exclOk(l[i], hay);
    var n = l.exCnt[i], s = l.exStart[i], j, t;
    for (j = 0; j < n; j++) { t = l.exTxt[s + j]; if (l.exWord[s + j] ? wordHit(t, hay) : hay.indexOf(t) !== -1) return false; }
    return true;
  }
  /* The app already normalised these lines (JsonFilter.packForPage), so the page takes the parsed form when the config
     carries it and only parses the raw lines when it does not (hand-built configs, the fixtures, the vectors). */
  /* A list arrives parsed from the app ([mode, phrase, excl text, excl word flag, ...] per rule) and as raw lines from a
     hand-built config, a fixture or a vector; packRules handles both. */
  var kws = packRules(CFG.keywords, false, CFG.kwp === 1);
  var hideCh = packRules(CFG.hideChannels, true, CFG.kwp === 1), showKw = packRules(CFG.showKeywords, false, CFG.kwp === 1), showCh = packRules(CFG.showChannels, true, CFG.kwp === 1);
  /* the raw lines are not read again: only the packed rules are, so the config copy does not stay alive next to them */
  CFG.keywords = null; CFG.hideChannels = null; CFG.showKeywords = null; CFG.showChannels = null;
  /* Channel whitelist: one normalisation rule for both sides (NFKC, case, runs of spaces, the " - Topic" and "VEVO"
     suffixes), applied to the names the box holds and to a card's own channel. Empty list = no effect. */
  var WHITE_SUFFIX = /(?:\s*[-\u2013\u2014]\s*topic|\s*vevo)$/;
  function whiteName(raw) { return norm(String(raw || '')).replace(WHITE_SUFFIX, '').trim(); }
  var whiteList = arr(CFG.whitelist).map(whiteName).filter(Boolean);
  var whiteOn = !!CFG.whitelistOn && whiteList.length > 0;
  var whiteSet = null;
  function onWhite(ch) { if (!whiteSet) { whiteSet = {}; for (var i = 0; i < whiteList.length; i++) whiteSet[whiteList[i]] = 1; } return whiteSet[ch] === 1; }
  /* why the last cardBlocked said yes: the DOM marker keeps a whitelist hide apart from a keyword hide */
  var blockReason = '';
  var topicActive = kws.n > 0 || hideCh.n > 0 || showKw.n > 0 || showCh.n > 0 || whiteOn;

  function kwMatches(kw, hayNorm) {
    if (!kwBase(kw, hayNorm)) return false;
    for (var xi = 0; xi < kw.excl.length; xi++) {
      var ex = kw.excl[xi];
      if (ex.word ? wordHit(ex.text, hayNorm) : hayNorm.indexOf(ex.text) !== -1) return false;
    }
    return true;
  }
  function kwBase(kw, hayNorm) {
    if (!hayNorm) return false;
    if (kw.mode === 'contains') return hayNorm.indexOf(kw.text) !== -1;
    if (kw.mode === 'starts') return hayNorm.startsWith(kw.text); /* indexOf(...) === 0 scanned the whole title on a miss */
    /* exact word: boundaries on non-letter/digit. A script without spaces is a plain text match, decided once at parse time
       (no regex per card: 20 000 keywords x 500 cards must stay linear) */
    return wordHit(kw.text, hayNorm);
  }
  /* exact word without RegExp: a RegExp built from a long keyword throws "too large" and every distinct keyword costs a compile.
     Same rule as (^|[^\p{L}\p{N}\p{M}])text([^\p{L}\p{N}\p{M}]|$): the code point before and after the hit must not be a letter, digit or mark. */
  var LN_RE = /[\p{L}\p{N}\p{M}]/u; /* \p{M}: marks kept by norm() (Hangul, kana, Thai, Indic) belong to the word */
  function wordHit(text, hay) {
    if (!text) return false;
    var from = 0, at;
    while ((at = hay.indexOf(text, from)) !== -1) {
      var end = at + text.length, ok = true;
      if ((at > 0 && hay.charCodeAt(at) >= 0xDC00 && hay.charCodeAt(at) <= 0xDFFF && hay.charCodeAt(at - 1) >= 0xD800 && hay.charCodeAt(at - 1) <= 0xDBFF) || (end < hay.length && hay.charCodeAt(end - 1) >= 0xD800 && hay.charCodeAt(end - 1) <= 0xDBFF && hay.charCodeAt(end) >= 0xDC00 && hay.charCodeAt(end) <= 0xDFFF)) ok = false; /* a hit that cuts a surrogate pair is not a hit (JsonFilter.wordHit) */
      if (at > 0) {
        var c = hay.charCodeAt(at - 1), h = at > 1 ? hay.charCodeAt(at - 2) : 0, p = (c >= 0xDC00 && c <= 0xDFFF && h >= 0xD800 && h <= 0xDBFF) ? hay.slice(at - 2, at) : hay.charAt(at - 1);
        if (LN_RE.test(p)) ok = false;
      }
      if (ok && end < hay.length) {
        var d = hay.codePointAt(end);
        if (LN_RE.test(String.fromCodePoint(d))) ok = false;
      }
      if (ok) return true;
      from = at + 1;
    }
    return false;
  }
  /* Many keywords: one Aho-Corasick pass per text instead of one indexOf per keyword (20 000 keywords x 500 cards = 10 M indexOf calls).
     Candidates found by the automaton are verified with the same rules as kwMatches (mode, word boundaries, "!" exclusions), so the
     answer is the one of `list.some(kwMatches)`. Same design as JsonFilter.MatchIndex. Decisions are memoised by text (bounded). */
  var ytfStats = { verif: 0 };
  function exclOk(kw, hay) {
    for (var xi = 0; xi < kw.excl.length; xi++) {
      var ex = kw.excl[xi];
      if (ex.word ? wordHit(ex.text, hay) : hay.indexOf(ex.text) !== -1) return false;
    }
    return true;
  }
  function isWordAt(hay, at, end) { /* code point before [at] and at [end] must not be letter/digit/mark */
    if ((at > 0 && hay.charCodeAt(at) >= 0xDC00 && hay.charCodeAt(at) <= 0xDFFF && hay.charCodeAt(at - 1) >= 0xD800 && hay.charCodeAt(at - 1) <= 0xDBFF) || (end < hay.length && hay.charCodeAt(end - 1) >= 0xD800 && hay.charCodeAt(end - 1) <= 0xDBFF && hay.charCodeAt(end) >= 0xDC00 && hay.charCodeAt(end) <= 0xDFFF)) return false;
    if (at > 0) {
      var c = hay.charCodeAt(at - 1), h = at > 1 ? hay.charCodeAt(at - 2) : 0, p = (c >= 0xDC00 && c <= 0xDFFF && h >= 0xD800 && h <= 0xDBFF) ? hay.slice(at - 2, at) : hay.charAt(at - 1);
      if (LN_RE.test(p)) return false;
    }
    if (end < hay.length && LN_RE.test(String.fromCodePoint(hay.codePointAt(end)))) return false;
    return true;
  }
  /* Index for a text scan: the phrases sorted by their first two code units, so one binary search per text position
     gives the handful of phrases that can start there. A trie cost one node object per character of every phrase
     (3.3 MB at 2000 keywords, docs/KEYWORD-MEMORY.md); this costs 8 bytes per phrase and no per-character node.
     One-character phrases (rare) are kept aside and tried directly. Decisions are still memoised by text. */
  function buildIdx(list) {
    var n = rsN(list), i, t, key = new Uint32Array(n), tmp = [], single = [];
    for (i = 0; i < n; i++) {
      t = rsText(list, i);
      if (!t) continue;
      if (t.length < 2) { single.push(i); continue; }
      key[i] = ((t.charCodeAt(0) << 16) | t.charCodeAt(1)) >>> 0;
      tmp.push(i);
    }
    tmp.sort(function (a, b) {
      if (key[a] !== key[b]) return key[a] < key[b] ? -1 : 1;
      var x = rsText(list, a), y = rsText(list, b);
      return x < y ? -1 : x > y ? 1 : a - b;
    });
    var m = tmp.length, ord = new Int32Array(m), skeys = new Uint32Array(m);
    for (i = 0; i < m; i++) { ord[i] = tmp[i]; skeys[i] = key[tmp[i]]; }
    return { n: n, keys: skeys, ord: ord, single: Int32Array.from(single), memo: new Map() };
  }
  function anyOf(list, hayNorm) {
    if (!hayNorm || !rsN(list)) return false;
    var ix = list._ytfIx;
    if (!ix || ix.n !== rsN(list)) { ix = buildIdx(list); list._ytfIx = ix; }
    var hit = ix.memo.get(hayNorm);
    if (hit !== undefined) return hit;
    var res = false, i, k, p, ph, kwMode, st, exMemo = null, ok, lo, hi, mid, want, c;
    var keys = ix.keys, ord = ix.ord, nk = keys.length, single = ix.single, ns = single.length;
    scan: for (i = 0; i < hayNorm.length; i++) {
      c = hayNorm.charCodeAt(i);
      for (k = 0; k < ns; k++) {
        p = single[k]; ph = rsText(list, p);
        if (ph !== hayNorm.charAt(i)) continue;
        kwMode = rsMode(list, p);
        if (kwMode === 2 && i !== 0) continue;
        if (kwMode === 1 && !isWordAt(hayNorm, i, i + 1)) continue;
        ytfStats.verif++;
        ok = exMemo === null ? undefined : exMemo.get(p);
        if (ok === undefined) { ok = rsExcl(list, p, hayNorm); if (exMemo === null) exMemo = new Map(); exMemo.set(p, ok); }
        if (ok) { res = true; break scan; }
      }
      if (i + 1 >= hayNorm.length) continue;
      want = ((c << 16) | hayNorm.charCodeAt(i + 1)) >>> 0;   /* unsigned: a code unit above 0x7FFF makes <<16 negative */
      lo = 0; hi = nk;
      while (lo < hi) { mid = (lo + hi) >> 1; if (keys[mid] < want) lo = mid + 1; else hi = mid; }
      for (k = lo; k < nk && keys[k] === want; k++) {
        p = ord[k]; ph = rsText(list, p);
        if (!hayNorm.startsWith(ph, i)) continue;
        kwMode = rsMode(list, p); st = i;
        if (kwMode === 2 && st !== 0) continue;
        if (kwMode === 1 && !isWordAt(hayNorm, st, i + ph.length)) continue;
        ytfStats.verif++;
        /* the exclusions depend on the text only, not on where the hit is: one scan per keyword per text */
        ok = exMemo === null ? undefined : exMemo.get(p);
        if (ok === undefined) { ok = rsExcl(list, p, hayNorm); if (exMemo === null) exMemo = new Map(); exMemo.set(p, ok); }
        if (ok) { res = true; break scan; }
      }
    }
    /* the memo keeps its key strings alive: bound the total characters, not only the entries (4096 x a long text was GBs). A long text is rarely asked twice and costs one linear scan, so it is not kept */
    if (hayNorm.length <= 4096) {
      if (ix.memo.size >= 4096 || (ix.memoChars || 0) + hayNorm.length > 1048576) { ix.memo.clear(); ix.memoChars = 0; }
      ix.memo.set(hayNorm, res); ix.memoChars = (ix.memoChars || 0) + hayNorm.length;
    }
    return res;
  }
  function onChannelPage() { return /^\/(@[^\/]+|channel\/|c\/|user\/)/.test(location.pathname); }
  /* the user's own content (Library, History, playlists): Show-only topics do not apply, same as channel pages */
  function onLibraryPage() { return LIB_RE.test(location.pathname); }
  /* feed card: hide keywords/channels, then Show-only topics (mirror of JsonFilter.Blocker) */
  function cardBlocked(title, channel, noShow) {
    blockReason = '';
    if (!title && !channel) return false;
    if ((title && anyOf(kws, title)) || (channel && anyOf(kws, channel)) || (channel && anyOf(hideCh, channel))) { blockReason = 'kw'; return true; }
    if ((showKw.n || showCh.n) && !noShow && !ownWatch() && !((onChannelPage() && !CFG.showOnChannels) || onLibraryPage())) {
      if ((title && anyOf(showKw, title)) || (channel && anyOf(showKw, channel)) || (channel && anyOf(showCh, channel))) return false;
      blockReason = 'kw';
      return true;
    }
    /* the whitelist never guesses: a card whose channel cannot be named stays */
    if (whiteOn && channel) { var wn = whiteName(channel); if (wn && !onWhite(wn)) { blockReason = 'whitelist'; return true; } }
    return false;
  }
  function anyKw(hayNorm) {
    if (anyOf(kws, hayNorm)) return true;
    return false;
  }

  /* ---------- card containers -> title + channel selectors ---------- */
  var CONTAINERS = selList('containers');
  /* Containers the bundled filter list (filters.json) does not name yet, added here so a list without them still hides them (the list is signed, so it is not edited):
     channel home featured video <ytm-channel-featured-video-renderer> (title h3.YtmChannelFeaturedVideoRendererTitle, real capture 2026-12-07) and the search
     album/playlist card <ytm-search-refinement-card-renderer> (title h4.simple-card-title). Their title selectors are added below, because a list without
     the generic h3/h4 entries would otherwise leave these containers with no title to match. */
  var EXTRA_CONT = ['ytd-ad-slot-renderer', 'ytm-ad-slot-renderer',   /* in-feed search ad (real search capture 2026-12-14, query "vay tien nhanh": title "Upgrade on your terms"): a card with a title, so keywords judge it like any other card. hideInapt already hides the slot; this covers hideInapt off */
    'ytm-channel-featured-video-renderer', 'ytm-search-refinement-card-renderer',
    /* defensive, NOT seen in any real capture: ytm-<name> tags of renderers JsonFilter already treats as videos (reelItemRenderer, videoCardRenderer, movieRenderer, gridVideoRenderer) + watch autoplay card */
    'ytm-reel-item-renderer', 'ytm-video-card-renderer', 'ytm-compact-movie-renderer', 'ytm-grid-video-renderer', 'ytm-compact-autoplay-renderer',
    /* desktop up-next autoplay card: filters.json never named it and only the ytm tag was added above (2026-12-14) */
    'ytd-compact-autoplay-renderer'];
  for (var xc = 0; xc < EXTRA_CONT.length; xc++) if (CONTAINERS.indexOf(EXTRA_CONT[xc]) < 0) CONTAINERS = CONTAINERS.concat([EXTRA_CONT[xc]]);
  var EXTRA_TITLE = ['h3.YtmChannelFeaturedVideoRendererTitle', 'h4.simple-card-title', '.ytwFeedAdMetadataViewModelHostTextsStyleCompactHeadline'];
  if (SEL && typeof SEL === 'object') { if (!Array.isArray(SEL.title)) SEL.title = []; for (var xt = 0; xt < EXTRA_TITLE.length; xt++) if (SEL.title.indexOf(EXTRA_TITLE[xt]) < 0) SEL.title.push(EXTRA_TITLE[xt]); }
  /* mobile yt-lockup-view-model (real playlist capture 2026-12-08, 20 of 20): the channel name is the first metadata row's first text, in
     .ytLockupMetadataViewModelMetadata (the list's channel selectors only name the older wiz__metadata / byline classes). Not in filters.json (signed). */
  var EXTRA_CHANNEL = ['.ytLockupMetadataViewModelMetadata .ytContentMetadataViewModelMetadataRow:first-child .ytContentMetadataViewModelMetadataText'];
  if (SEL && typeof SEL === 'object') { if (!Array.isArray(SEL.channel)) SEL.channel = []; for (var xh = 0; xh < EXTRA_CHANNEL.length; xh++) if (SEL.channel.indexOf(EXTRA_CHANNEL[xh]) < 0) SEL.channel.push(EXTRA_CHANNEL[xh]); }
  /* ---------- YouTube Music (music.youtube.com) ----------
     music.youtube.com is a MITM target like every *.youtube.com host, so this script runs there, but its DOM is its own: Polymer
     ytmusic-* renderers, no h3 titles, no ytm-* containers. Selectors from a real capture of music.youtube.com (2026-12-15, headless
     Chrome 159, signed out, fresh profile): search results 31 ytmusic-responsive-list-item-renderer, home 20 of them plus 10
     ytmusic-two-row-item-renderer (carousel cards), a playlist page 100. Title: yt-formatted-string.title (.title-column for list items).
     Artist: the first yt-formatted-string of .secondary-flex-columns ("Artist • Album • 2023") or .subtitle on a card. */
  var IS_MUSIC = /(^|\.)music\.youtube\.com$/.test(location.hostname || '');
  var MUSIC_CONT = ['ytmusic-responsive-list-item-renderer', 'ytmusic-two-row-item-renderer', 'ytmusic-player-queue-item'];
  var MUSIC_TITLE = ['yt-formatted-string.title', '.title-column yt-formatted-string'];
  var MUSIC_CHANNEL = ['yt-formatted-string.subtitle', '.secondary-flex-columns .flex-column yt-formatted-string'];
  if (IS_MUSIC && SEL && typeof SEL === 'object') {
    for (var mc = 0; mc < MUSIC_CONT.length; mc++) if (CONTAINERS.indexOf(MUSIC_CONT[mc]) < 0) CONTAINERS = CONTAINERS.concat([MUSIC_CONT[mc]]);
    if (!Array.isArray(SEL.title)) SEL.title = [];
    if (!Array.isArray(SEL.channel)) SEL.channel = [];
    for (var mt = 0; mt < MUSIC_TITLE.length; mt++) if (SEL.title.indexOf(MUSIC_TITLE[mt]) < 0) SEL.title.push(MUSIC_TITLE[mt]);
    for (var mch = 0; mch < MUSIC_CHANNEL.length; mch++) if (SEL.channel.indexOf(MUSIC_CHANNEL[mch]) < 0) SEL.channel.push(MUSIC_CHANNEL[mch]);
  }
  var TITLE_SEL = selJoin('title');
  var CHANNEL_SEL = selJoin('channel');

  /* Channel page (real channel-videos capture 2026-12-14): a channel's own videos carry no byline at all (the subhead is views + age only),
     so a channel keyword never matched them: with keyword "blender", 23 of 30 videos stayed visible on @BlenderOfficial/videos.
     Two fallbacks, cheapest and most precise first: the card's own aria-label names the channel ("<title> by <channel> <views> ..."),
     and on a channel page the page header names the channel every listed video belongs to. */
  var ARIA_CHAN = /\s(?:by|via|c\u1ee7a)\s+([\s\S]+?)\s+[\d.,]+\s*[KMB]?\s*(?:views?|l\u01b0\u1ee3t xem)\b/i;
  /* A stats row read as a channel ("2,7 Tr lượt xem", "13 giờ trước"): a channel page puts its views/age where a playlist keeps the channel, so a
     keyword like "tr" hid every card there while a channel keyword matched none. Text is already norm()ed (no diacritics, lower case). */
  var STATS_CH = /^(?:[\d.,]+\s*(?:[kmb]|tr|nghin|trieu)?\s*)?(?:luot xem|views?)\b|^\d+\s*(?:giay|phut|gio|ngay|tuan|thang|nam|seconds?|minutes?|hours?|days?|weeks?|months?|years?)\s*(?:truoc|ago)\b|^\d+\s*(?:videos?|bai hat|tap|shorts?)\b|^(?:playlist|mix|album|podcast|course|view full playlist|xem toan bo danh sach phat|danh sach phat)$|^\d+(?:[.,]\d+)?\s*[kmb]?(?:\s*(?:watching|viewers?|nguoi xem))?$/i;   /* "10 videos" / "Playlist": a count or a type badge, not a channel (real /@BlenderOfficial/playlists: 6 cards read the badge "Playlist" as their channel) */
  function ariaChannel(el) {
    try {
      var t = el.querySelector(TITLE_SEL);
      if (!t) return '';
      var a = t.getAttribute('aria-label');
      if (!a && t.querySelector) { var ch = t.querySelector('[aria-label]'); a = ch ? ch.getAttribute('aria-label') : ''; }
      var m = a ? ARIA_CHAN.exec(a) : null;
      return m ? norm(m[1]) : '';
    } catch (e) { return ''; }
  }
  var pageChanName = '', pageChanAt = null, pageChanTry = 0;
  function pageChannel() {
    if (pageChanAt === location.pathname && pageChanName) return pageChanName;
    pageChanAt = location.pathname; pageChanName = '';
    if (!onChannelPage()) return '';
    try {
      var h = document.querySelector('ytm-channel-header-renderer h1, [class*="PageHeaderViewModel"] h1, yt-page-header-view-model h1, ytm-channel-name a, #channel-name a');
      pageChanName = norm(h ? h.textContent : '');
      if (!pageChanName) { var m = document.querySelector('meta[property="og:title"]'); pageChanName = norm(m ? m.getAttribute('content') : ''); }
      if (!pageChanName) {
        /* the raw page title is "YouTube" before the page names itself: never take that as a channel */
        var t = norm(String(document.title || '').replace(/\s*-\s*YouTube\s*$/, ''));
        if (t && t !== 'youtube') pageChanName = t;
      }
    } catch (e) { pageChanName = ''; }
    /* The header/meta arrives after the first cards are judged (real /@BlenderOfficial/playlists 2026-12-14: 6 of 30 playlist cards kept an
       empty page channel and stayed visible with the channel keyword). Sweep again while it is missing: at most 3 sweeps per 5 s, channel pages
       only, so a broken channel page cannot loop. */
    if (!pageChanName && pageChanTry < 6) {
      pageChanTry++;   /* 6 attempts, 800 ms apart (~5 s): the grid and its header are in place well before that, and a broken channel page stops */
      setTimeout(function () { try { swEp++; scanNode(document); } catch (e) {} }, 800);
    }
    return pageChanName;
  }

  function textOf(el, sel, useAria) {
    return textOfNode(el.querySelector ? el.querySelector(sel) : null, useAria);
  }
  function textOfNode(t, useAria) {
    if (!t) return '';
    var own = norm(t.textContent || '');
    if (!useAria || own) return own;
    /* aria-label only as a fallback for an empty title node. Real desktop capture (2026-12-05): "<title> <duration>", e.g.
       "Python in 100 Seconds 2 minutes, 24 seconds", so the spoken duration is cut off the end (en; vi tiếng/phút/giây verified on a real vi capture 2026-12-05, giờ kept as extra). */
    var a = t.getAttribute('aria-label');
    if (!a && t.querySelector) { var ch = t.querySelector('[aria-label]'); a = ch ? ch.getAttribute('aria-label') : ''; }
    return a ? norm(ariaClean(a)) : '';
  }
  /* A card's title and channel are both read on every judgement, and each was its own querySelector: one query over the two
     selector groups, then the first node of each group in document order. querySelector(sel) returns the first node matching sel,
     so the two nodes found here are the same two, for one walk of the card instead of two. */
  function textPair(el) {
    var t = null, c = null, list;
    if (!el.querySelectorAll) return { t: null, c: null };
    try { list = el.querySelectorAll(TITLE_SEL + ',' + CHANNEL_SEL); } catch (e) { return { t: null, c: null }; }
    for (var i = 0; i < list.length; i++) {
      var n = list[i];
      if (!t && n.matches(TITLE_SEL)) t = n;
      if (!c && n.matches(CHANNEL_SEL)) c = n;
      if (t && c) break;
    }
    return { t: t, c: c };
  }
  /* Real mobile channel capture (2026-12-05): "<title> by <channel> 346,289 views 3 weeks ago 28 minutes". Cut the byline+stats, then the duration. */
  var ARIA_BYLINE = /^([\s\S]*)\s+(?:by|c\u1ee7a)\s+[\s\S]*?[\d.,]+\s*[KMB]?\s*(?:views?|l\u01b0\u1ee3t xem)\b[\s\S]*$/i;
  /* real mobile Shorts card (channel-shorts capture): the title text node is empty and h3[aria-label] = "<title>, 14 thousand views - play Short"; cut the views and play tail so a keyword never matches it */
  var ARIA_SHORT_TAIL = /,\s*[\d.,]+\s*(?:[KMB]|thousand|million|billion)?\s*views?\s*-\s*play\s+\w+\s*$/i;
  /* vi: ", 10 ngh\u00ecn l\u01b0\u1ee3t xem \u2013 ph\u00e1t video ng\u1eafn" (real m.youtube hl=vi capture; EN DASH, no word Short). Anchored on the observed constant phrase; the magnitude word is optional and unverified beyond "ngh\u00ecn". */
  var ARIA_SHORT_TAIL_VI = /,\s*[\d.,]+\s*(?:\S+\s+)?l\u01b0\u1ee3t\s+xem\s*[\u2013\u2014-]\s*ph\u00e1t\s+video\s+ng\u1eafn\s*$/i;
  function ariaClean(a) { return a.replace(ARIA_BYLINE, '$1').replace(ARIA_SHORT_TAIL, '').replace(ARIA_SHORT_TAIL_VI, '').replace(ARIA_DURATION_TAIL, ''); }
  var ARIA_DURATION_TAIL = /(?:\s+\d+\s+(?:hours?|minutes?|seconds?|ti\u1ebfng|gi\u1edd|ph\u00fat|gi\u00e2y)\s*,?)+\s*$/i;

  /* Fallback when no title selector yields text (e.g. a channel grid ytm-rich-item-renderer without h3): read the video link itself. */
  function linkTitle(el) {
    var as = el.querySelectorAll ? el.querySelectorAll('a[href*="/watch?v="],a[href*="/shorts/"]') : [];
    for (var i = 0; i < as.length && i < 6; i++) {
      var a = as[i];
      var v = a.getAttribute('title') || '';
      if (!v) { v = norm(a.textContent || ''); }
      if (!v) { v = ariaClean(a.getAttribute('aria-label') || ''); }
      v = norm(v);
      if (v) return v;
    }
    return '';
  }

  var CONT_ALL = CONTAINERS.join(',');
  var SHORTS_TAGS = selList('shortsTags'), SHORTS_LINK = selJoin('shortsLink');   /* once, not per card */
  var SHORTS_FIRST_SEL = SHORTS_LINK + ', a[href*="/watch?v="]';                 /* once, not per card */
  function firstItemIsShort(el) {
    var first = el.querySelector(SHORTS_FIRST_SEL);
    if (!first) return null;
    if (first.matches(SHORTS_LINK)) return first;
    /* the Shorts marker (data-style=SHORTS overlay) sits INSIDE the first item's own link: that item is the Short even though its href is /watch */
    return first.tagName === 'A' ? first.querySelector(SHORTS_LINK) : null;
  }
  /* a rich section whose only content is a Shorts shelf leaves an empty gap when just its cards are hidden: hide the whole section */
  function scanSections(scope) {
    var SEC = 'ytm-rich-section-renderer, ytd-rich-section-renderer';
    var secs = Array.prototype.slice.call(scope.querySelectorAll(SEC));
    /* a node added to (or changed in) a section: the section around it is rejudged too, with all its outer sections */
    for (var u = scope.closest ? scope.closest(SEC) : null; u; u = u.parentElement ? u.parentElement.closest(SEC) : null) if (secs.indexOf(u) === -1) secs.push(u);
    for (var i = 0; i < secs.length; i++) {
      var s = secs[i], mine = s.getAttribute('data-ytf-secs') === '1';
      if (s.classList.contains('ytf-keyword-hidden') && !mine) continue;   /* hidden by something else: leave it */
      if (s.querySelector(SHORTS_LINK) && !s.querySelector('a[href*="/watch?v="]') && !holdsSentinel(s)) { s.classList.add('ytf-keyword-hidden'); s.setAttribute('data-ytf-secs', '1'); }
      else if (mine) { s.classList.remove('ytf-keyword-hidden'); s.removeAttribute('data-ytf-secs'); }   /* a video arrived in the Shorts-only section: show it again */
    }
  }
  var PLAYLIST_CARDS = ['YTM-COMPACT-PLAYLIST-RENDERER', 'YTD-COMPACT-PLAYLIST-RENDERER'];
  /* the wrapper (ytm/ytd-rich-item-renderer, grid item) of a playlist card would leave an empty gap: hide it when its FIRST item is the playlist card (same rule as firstItemIsShort) */
  var MIX_CARDS = ['YTM-RADIO-RENDERER', 'YTM-COMPACT-RADIO-RENDERER', 'YTD-RADIO-RENDERER', 'YTD-COMPACT-RADIO-RENDERER'];
  /* lockupViewModel is also how YouTube ships playlists and Mixes (JsonFilter: contentType PLAYLIST, id RD... = Mix). DOM markup of that lockup is NOT in any real capture:
     decided by its own first link only (path /playlist?list=..., RD... = Mix), SYNTHETIC evidence (docs/SYNTHETIC-SIGNEDIN.md). */
  var LOCKUP_TAGS = ['YTM-LOCKUP-VIEW-MODEL', 'YT-LOCKUP-VIEW-MODEL', 'YTD-LOCKUP-VIEW-MODEL'];
  var KIND_SEL = (PLAYLIST_CARDS.concat(MIX_CARDS, LOCKUP_TAGS)).join(',').toLowerCase();
  /* 'mix' | 'playlist' | '' for a card element */
  function listKind(el) {
    if (PLAYLIST_CARDS.indexOf(el.tagName) !== -1) return 'playlist';
    if (MIX_CARDS.indexOf(el.tagName) !== -1) return 'mix';
    if (el.tagName === 'YT-LOCKUP-VIEW-MODEL') {
      /* desktop lockup, REAL captures (dom-lockup-real-test): links are /watch?v=ID&list=PL.. (never /playlist?list=), the kind is the host div class content-id-<id>.
         A video id is exactly 11 chars, so PL + 10 or more chars is a list. Mix (RD + 10 or more) is CONSTRUCTED, no real capture: weak evidence. */
      var host = el.querySelector('[class*="content-id-"]'), cl = host ? host.getAttribute('class') || '' : '';
      if (LOCKUP_LIST_RE.test(cl)) return 'playlist';
      if (LOCKUP_MIX_RE.test(cl)) return 'mix';
      return '';
    }
    if (LOCKUP_TAGS.indexOf(el.tagName) !== -1) {
      /* ONLY the lockup's first link, ONLY the path /playlist?list= . A /watch?v=..&list=PL/RD link is a video opened in a playlist or Mix: never hidden (a video must not be removed by mistake) */
      var a = el.querySelector('a[href]'), h = a ? a.getAttribute('href') || '' : '';
      var m = /^(?:https?:\/\/[^\/]*)?\/playlist\?list=(RD)?/.exec(h);
      if (m) return m[1] ? 'mix' : 'playlist';
    }
    return '';
  }
  /* the wrapper (ytm/ytd-rich-item-renderer, grid item) of such a card would leave an empty gap: its kind is the kind of its FIRST item (same rule as firstItemIsShort) */
  function firstItemKind(el) {
    var first = el.querySelector(KIND_SEL + ', a[href*="/watch?v="]');
    return first && first.tagName.indexOf('-') !== -1 ? (listKind(first) || (isListLockup(first) ? 'playlist' : '')) : '';   /* a desktop list lockup (class content-id-PL..) as the wrapper's first item: hide the wrapper too, not only the inner card (an empty grid cell was left) */
  }
  function firstItemIsPlaylist(el) { return firstItemKind(el) === 'playlist'; }
  /* desktop lockup card (yt-lockup-view-model): its links are /watch?v=ID&list=PL.. (never /playlist?list=), so the kind is read from the host div class content-id-<id>.
     Real captures (26 PLAYLIST+COURSE cards, 5 COURSE cards): every id is PL + 11 or 32 chars. A video id is exactly 11 chars, so PL + 10 or more chars is a list; RD (mix) ids are not matched. */
  var LOCKUP_LIST_RE = /(^|\s)content-id-PL[\w-]{10,}(\s|$)/, LOCKUP_MIX_RE = /(^|\s)content-id-RD[\w-]{10,}(\s|$)/;
  function isListLockup(el) {
    if (el.tagName !== 'YT-LOCKUP-VIEW-MODEL') return false;
    var h = el.querySelector('[class*="content-id-"]');
    return !!h && LOCKUP_LIST_RE.test(h.getAttribute('class') || '');
  }
  /* the Mix hero of a search watch card (ytm-watch-card-hero-video-renderer; real search capture): JsonFilter drops exactly this hero when
     hideMixes is on (universalWatchCardRenderer.callToAction.watchCardHeroVideoRenderer, playlistId RD...); the card and its header stay.
     The structural sign is the RD list id in the hero's own link (/watch?v=..&list=RD..&start_radio=1), NOT its label ("YouTube Mix" is
     localised). Scoped to this tag only: a /watch&list=RD link anywhere else is a video opened in a Mix and is never hidden. */
  var MIXHERO_SEL = 'ytm-watch-card-hero-video-renderer';
  var MIXHERO_RE = /[?&]list=RD[\w-]{10,}/;
  function scanMixHero(el) {
    var autoHid = el.getAttribute('data-ytf-auto') === '1';
    if (el.classList.contains('ytf-keyword-hidden') && !autoHid) return;   /* hidden by something else: leave it */
    if (autoHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-auto'); }   /* YT recycles elements: judge again */
    if (!CFG.hideMixes) return;
    var a = el.querySelector('a[href]'), h = a ? a.getAttribute('href') || '' : '';
    if (MIXHERO_RE.test(h)) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-auto', '1'); }
  }
  var CHAN_CARD_TAGS = ['YTM-COMPACT-CHANNEL-RENDERER', 'YTD-CHANNEL-RENDERER', 'YTD-GRID-CHANNEL-RENDERER'];   /* tags already named in the codebase: real m-search compact-channel; ytd pair mirrors the JsonFilter channelRenderer/gridChannelRenderer branches */
    var swEp = 1;   /* bumped on navigation / page-type change / mutation overflow: every sweep mark from an older epoch is void */
  /* One container query per pass, shared by every reader of it (the card scan, the canary, the fill spacer): each of them used to walk
     the whole tree with the same container selector. The cache is dropped by the next mutation (domGen) and by every pass (passCards = null). */
  var domGen = 0, passCards = null, passCardsGen = -1, lastSweepGen = -1, lastSweepUrl = '', overflowPending = false;
  function cardsNow() {
    if (passCards && passCardsGen === domGen) return passCards;
    try { return CONT_ALL ? document.querySelectorAll(CONT_ALL) : []; } catch (e) { return []; }
  }
  /* our own furniture: an id we created (ytf-*), or a node we marked. A mutation batch made only of these does not change the page. */
  function ownNode(n) {
    if (!n || n.nodeType !== 1 || !n.getAttribute) return false;
    if ((n.id || '').indexOf('ytf-') === 0) return true;
    return n.getAttribute('data-ytf-kw') === '1' || n.getAttribute('data-ytf-auto') === '1' || n.getAttribute('data-ytf-cell') === '1' || n.getAttribute('data-ytf-sec') === '1' || n.getAttribute('data-ytf-secs') === '1';
  }
  function voidMarks(t) {   /* a mutation inside a card voids the mark of it and of every wrapper container above it, before anything is queued */
    if (t && t.nodeType === 3) t = t.parentElement;
    if (!t || !t.closest || !CONT_ALL) return;
    for (var a = t.closest(CONT_ALL); a; a = a.parentElement ? a.parentElement.closest(CONT_ALL) : null) a._ytfEp = 0;
  }
  /* ---------- a card's grid cell (nested containers) ----------
     Real capture (m.youtube.com/results?search_query=shorts, 2026-12-15): every Shorts lockup sits in a plain grid cell
     <div class="ytGridShelfViewModelGridShelfItem"> inside <grid-shelf-view-model>. Hiding the lockup alone left the empty cell behind:
     a blank box in the grid. A cell is ours to hide while every card in it is hidden, and to give back as soon as one is visible again
     (YouTube recycles the card, so the cell can come back with it). Only cells of a grid/shelf are touched, never a wrapper that is itself
     a container (ytm-rich-item-renderer and friends are judged by scanCard, not here). */
  var CELL_RE = /GridShelfItem/;
  /* only the Shorts shelf: a carousel cell emptied by a keyword must keep its own elements (the endscreen/endcard control on the Music
     captures went red when this also applied to ytmusic-carousel-shelf-renderer) */
  var CELL_PARENTS = ['grid-shelf-view-model'];
  function cellOf(el) {
    var p = el.parentElement;
    if (!p || !p.tagName) return null;
    var cls = p.getAttribute('class') || '';
    /* a grid cell wraps ONE item (real captures: 16/16 and 8/8 cells have exactly one element child). A div carrying the cell class with
       more than one child is a wrapper or a recycled cell holding a list: hiding it would take unrelated cards with it, and the emptiness
       walk inside it would read every card it holds. */
    if (cls && CELL_RE.test(cls) && p.children.length === 1) return p;
    return null;
  }
  /* the container selector, restricted to cards that are still visible: querySelector stops at the first one instead of materializing
     every card of the cell (a recycled or cloned cell can hold a whole list, and the walk ran once per judged card). */
  var CELL_VIS = null;
  function cellHasVisibleCard(cell, except) {
    if (CELL_VIS === null) {
      try { CELL_VIS = CONTAINERS.map(function (s) { return s + ':not(.ytf-keyword-hidden)'; }).join(','); }
      catch (e) { CELL_VIS = ''; }
    }
    if (!CELL_VIS) return true;
    try { var v = cell.querySelector(CELL_VIS); return !!v && v !== except; } catch (e) { return true; }
  }
  function syncCell(el) {
    var cell = cellOf(el);
    if (!cell) return;
    var mine = cell.getAttribute('data-ytf-cell') === '1';
    var vis = el.classList.contains('ytf-keyword-hidden') ? cellHasVisibleCard(cell, el) : true;
    if (vis) { if (mine) { cell.classList.remove('ytf-keyword-hidden'); cell.removeAttribute('data-ytf-cell'); } return; }
    if (!mine) { cell.classList.add('ytf-keyword-hidden'); cell.setAttribute('data-ytf-cell', '1'); }
  }
  /* every judgement stamps the card with the current epoch; voidMarks (observer) clears the stamp on any mutation inside it, so a stamp that is still current means: judged, untouched since */
  function scanCard(el) { scanCard0(el); el._ytfEp = el.getAttribute('data-ytf-nochan') === '1' ? 0 : swEp; }
  /* Judge the card that contains a mutated node NOW, inside the MutationObserver callback: the callback runs before the next
     paint, so a title that arrives in a later mutation than the card itself hides the card before it can be painted once.
     Measured 2026-12-12: routing this through the rAF batch (markDirty) left a 1-frame gap on every such card. */
  function syncCard(t) {
    if (!t || !CONT_ALL || !t.closest) return;
    var c = t.closest(CONT_ALL);
    if (!c) return;
    try { scanCard(c); } catch (e) { /* one broken card must not stop the batch */ }
    /* the card was judged before this paint; a section it just emptied has to go with it in the same callback, or its header
       stands alone until the next sweep */
    try { if (EMPTIABLE && c.classList && c.classList.contains('ytf-keyword-hidden')) { var sec = c.closest(EMPTIABLE); if (sec) queueEmptied(sec); } } catch (e) {}
  }
  function scanCard0(el) {
    var kwHid = el.getAttribute('data-ytf-kw') === '1' || el.getAttribute('data-ytf-kw') === 'whitelist';
    /* hidden by something else (shorts, mixes, search notice): leave it. Hidden by a keyword: re-judge, YT recycles cards. */
    var autoHid = el.getAttribute('data-ytf-auto') === '1';
    if (el.classList.contains('ytf-keyword-hidden') && !kwHid && !autoHid) return;
    /* hidden as a Short / playlist / mix by this function: YT recycles the element, so judge it again (it is hidden again below when it still is one) */
    if (autoHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-auto'); }
    if (CFG.hideShorts) {
      /* a card that only CONTAINS a /shorts/ link (a multi-item watch card) stays: hide when the card is a Shorts tag or its first
         video link, in document order, is the Shorts one (the main item) */
      var sl = SHORTS_TAGS.indexOf(el.tagName) !== -1 ? el : firstItemIsShort(el);
      if (sl) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-auto', '1'); el.removeAttribute('data-ytf-kw'); fillDirty = true; syncCell(el); return; }
    }
    /* hidePlaylist: playlist cards in a feed, as the JSON layer removes compactPlaylistRenderer. Library (own playlists) and a watch opened from it stay, same exemption. */
    if (CFG.hidePlaylist || CFG.hideMixes) {
      var lk = listKind(el) || firstItemKind(el) || (isListLockup(el) ? 'playlist' : '');
      if (lk === 'mix' ? CFG.hideMixes : (lk === 'playlist' && CFG.hidePlaylist && !ownCtx && !LIB_RE.test(location.pathname))) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-auto', '1'); el.removeAttribute('data-ytf-kw'); fillDirty = true; syncCell(el); return; }
    }
    if (!topicActive) { if (kwHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-kw'); } return; }
    var pair = textPair(el);
    var title = textOfNode(pair.t, true);
    if (!title) title = textOf(el, 'h3, h4', true);   /* the title group can be dead too: h3/h4 is the structural title */
    if (!title) title = linkTitle(el);
    /* No title yet: not judged. The card is judged the moment its title arrives, synchronously inside the observer callback
       (syncCard), so the verdict still lands before the next paint. Measured 2026-12-12 on m-search: with this, every hidden
       card was hidden in the frame it entered the DOM (0 of them one frame later); before it, 100% were one frame late. */
    if (!title) return;
    var channel = textOfNode(pair.c, false);
    if (!channel && onChannelPage()) channel = ariaChannel(el);   /* channel pages only: elsewhere a byline-less card keeps its old judgement (watch Show-only regression, tools/watch-rel-real-test.js) */
    if (channel && STATS_CH.test(channel)) channel = '';
    if (!channel) channel = pageChannel();
    /* judged before the page named itself: keep the card re-judgeable (scanCard does not stamp it), so the next sweep after the header arrives hides it */
    if (onChannelPage() && !channel) { try { el.setAttribute('data-ytf-nochan', '1'); } catch (e) {} } else { try { el.removeAttribute('data-ytf-nochan'); } catch (e) {} }
    /* a channel card's name is its title: the JSON layer judges it with blocks(name, name), so hideChannels and
       Show-only channels judge the name too (real m-search ytm-compact-channel-renderer; JsonFilter compactChannelRenderer branch) */
    if (!channel && title && CHAN_CARD_TAGS.indexOf(el.tagName) !== -1) channel = title;
    /* YouTube Music: the artist is the first flex column of "Artist • Album • 2023"; matching the whole line would let an album or a year
       block a song. Show-only topics never apply there: they name video topics, and a music page has no channel field the JSON layer agrees on. */
    if (IS_MUSIC && channel) channel = jtrim(channel.split('\u2022')[0]);
    if (cardBlocked(title, channel, IS_MUSIC)) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-kw', blockReason === 'whitelist' ? 'whitelist' : '1'); fillDirty = true; syncCell(el); }
    else { if (kwHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-kw'); fillDirty = true; } syncCell(el); }
  }

  /* a rich section whose cards the filter all hid keeps its header: hide the section too (JSON layer removes an emptied shelf with its title).
     Only sections that have cards; a section hidden by another rule is left; one we hid comes back when a card is visible again. */
  var EMPTIABLE = 'ytm-rich-section-renderer, ytd-rich-section-renderer, grid-shelf-view-model, ytm-reel-shelf-renderer, ytd-reel-shelf-renderer';   /* reel shelf: the Shorts shelf on watch pages; JsonFilter drops reelShelfRenderer whole under hideShorts, so the emptied DOM shelf goes with its cards (real watch-mix-mobile + watch-player-desktop captures) */   /* grid-shelf-view-model: the mobile search Shorts shelf (real m-search capture: header "Latest from <channel>" + 4 Shorts); emptied by hideShorts it left its header alone */

  /* Section emptiness is the one judgement whose cost grows with the feed: it walks every card of the section.
     A continuation that adds or hides 20 cards inside one section ran that walk 20 times per observer callback
     (O(cards x cards) while scrolling a long feed). Inside a callback the sections are collected and judged once,
     after every card of that callback is judged; outside one (the global sweep) they are judged at once. */
  var empQueue = null, empSeen = [];
  function beginEmptied() { empQueue = []; empSeen = []; }
  function queueEmptied(sec) {
    if (!sec) return;
    if (!empQueue) { scanEmptied(sec); return; }
    if (empSeen.indexOf(sec) !== -1) return;
    empSeen.push(sec); empQueue.push(sec);
  }
  function endEmptied() {
    var list = empQueue; empQueue = null; empSeen = [];
    for (var ei = 0; ei < list.length; ei++) scanEmptied(list[ei]);
    return list.length;
  }  function scanEmptied(scope) {
    if (!CONT_ALL) return;
    var secs = Array.prototype.slice.call(scope.querySelectorAll(EMPTIABLE));
    var up = scope.closest && scope.closest(EMPTIABLE);
    if (up && secs.indexOf(up) === -1) secs.push(up);
    for (var i = 0; i < secs.length; i++) {
      var sec = secs[i], mine = sec.getAttribute('data-ytf-sec') === '1';
      if (sec.classList.contains('ytf-keyword-hidden') && !mine) continue;
      var cards = sec.querySelectorAll(CONT_ALL), vis = false;
      for (var j = 0; j < cards.length && !vis; j++) {
        var hid = false;
        for (var e = cards[j]; e && e !== sec; e = e.parentElement) if (e.classList.contains('ytf-keyword-hidden')) { hid = true; break; }
        if (!hid) vis = true;
      }
      if (cards.length && !vis && !holdsSentinel(sec)) { sec.classList.add('ytf-keyword-hidden'); sec.setAttribute('data-ytf-sec', '1'); }
      else if (mine) { sec.classList.remove('ytf-keyword-hidden'); sec.removeAttribute('data-ytf-sec'); }
    }
  }
  function scanNode(scope) {
    if (!topicActive && !CFG.hideShorts && !CFG.hidePlaylist && !CFG.hideMixes) return;
    if (!scope.querySelectorAll) return;
    if (CFG.hideShorts) scanSections(scope);
    /* one query for every container selector (they are validated one by one in selList): 28 separate querySelectorAll calls made 28 NodeLists per scanned node */
    var nodes;
    try { nodes = CONT_ALL ? scope.querySelectorAll(CONT_ALL) : []; } catch (e) { nodes = []; }
    if (scope === document) { passCards = nodes; passCardsGen = domGen; }
    var swp = scope === document;   /* only the global sweep skips: a card whose epoch mark is current has had no mutation, navigation or context change since its last judgement */
    for (var i = 0; i < nodes.length; i++) {
      var nd = nodes[i];
      if (swp && nd._ytfEp === swEp) continue;
      scanCard(nd);
    }
    /* the container selectors are dead: judge the cards found by shape instead, one validated element at a time, and only once per
       epoch (a card that nothing touched since its last judgement is not judged again) */
    if (hlZero('containers')) {
      var sc = hlStructuralCards(scope);
      for (var q = 0; q < sc.length; q++) { if (swp && sc[q]._ytfEp === swEp) continue; scanCard(sc[q]); }
    }
    if (CFG.hideMixes) {
      if (scope.nodeType === 1 && scope.tagName === 'YTM-WATCH-CARD-HERO-VIDEO-RENDERER') scanMixHero(scope);
      var hs = scope.querySelectorAll(MIXHERO_SEL);
      for (var h = 0; h < hs.length; h++) scanMixHero(hs[h]);
    }
    if (empQueue) {
      /* inside an observer callback: collect the sections this node can affect, judged once at the end of the callback */
      try { var ds = scope.querySelectorAll(EMPTIABLE); for (var di = 0; di < ds.length; di++) queueEmptied(ds[di]); } catch (e) { /* ignore */ }
      queueEmptied(scope.closest ? scope.closest(EMPTIABLE) : null);
    } else scanEmptied(scope);
  }

  /* Cards are rescanned right before the next paint (rAF), so a blocked card never shows.
     A mutation inside a card (its title arrives late) rescans the card that contains it. */
  var dirty = [];
  var rafSet = false;
  var backstopId = 0;
  function flushDirty() {
    rafSet = false;
    if (backstopId) { clearTimeout(backstopId); backstopId = 0; }   /* the 400 ms backstop of this round: no second flush */
    if (!dirty.length) return;   /* the other timer of the pair already did the work */
    var list = dirty; dirty = [];
    /* the same node marked several times in one round (a removed-only record marks its parent once per removal: 30 removals from a 200-card feed = 30 scans of the feed) is judged once: the result is the same */
    var seen = typeof Set === 'function' ? new Set() : null, done = 0;
    beginEmptied();
    for (var i = 0; i < list.length && done < 300; i++) {
      var t = list[i];
      if (!t.isConnected) continue;
      if (seen) { if (seen.has(t)) continue; seen.add(t); }
      done++;
      /* a card the observer callback already judged in this epoch, with no mutation inside it since (voidMarks clears the
         stamp), needs nothing from the batch: it was judged before the paint it is queued for */
      if (CONT_ALL && t.matches && t.matches(CONT_ALL) && t._ytfEp === swEp) continue;
      scanNode(t);
      var a = (t.closest && CONT_ALL) ? t.closest(CONT_ALL) : null;
      /* a card filled or recycled inside a wrapper container (rich-item > item > card): the wrappers are rejudged too, as a fresh sweep would, or the inner card is hidden and an empty shell stays */
      if (a) { scanCard(a); for (var pp = a.parentElement; pp; pp = pp.parentElement) if (pp.matches(CONT_ALL)) scanCard(pp); }
      if (CFG.hideMixes && t.closest) { var mh2 = t.closest(MIXHERO_SEL); if (mh2) scanMixHero(mh2); }
      /* the rich section around this node, to be rejudged below once its cards are judged */
      if (t.nodeType === 1 && t.closest && EMPTIABLE) queueEmptied(t.closest(EMPTIABLE));
      if (a && a.closest) queueEmptied(a.closest(EMPTIABLE));
    }
    /* scanNode() runs scanEmptied() before the card the node sits in is judged, so the round that hid a section's last card
       left its header and an empty gap standing until the next sweep (a removal in one round, the recycled title that hid the
       remaining card in the next). The sections this round touched are rejudged here, with every card already judged. */
    endEmptied();
    /* more than 300 distinct nodes in one round: the rest is judged in the NEXT round, not dropped (a 2000-card rewrite left 1700 cards unjudged, and nothing ever came back for them) */
    if (i < list.length) {
      dirty = list.slice(i).concat(dirty);
      if (!rafSet) {
        rafSet = true;
        if (window.requestAnimationFrame) window.requestAnimationFrame(flushDirty); else setTimeout(flushDirty, 16);
        backstopId = setTimeout(flushDirty, 400);
      }
    }
    scheduleFill(true);
    checkEmptyNotice();
  }
  function markDirty(t) {
    dirty.push(t);
    if (rafSet) return;
    rafSet = true;
    if (window.requestAnimationFrame) window.requestAnimationFrame(flushDirty); else setTimeout(flushDirty, 16);
    /* backstop: rAF never fires while the tab is hidden; flush within 400 ms regardless */
    backstopId = setTimeout(flushDirty, 400);
  }


  /* ---------- keep the feed long enough for YouTube to load more ----------
     Hiding cards can leave a feed shorter than the screen. YouTube then never sees its continuation come into view and
     stops loading. Keep a transparent spacer (#ytf-fill) that makes the page at least 1.5 screens tall, and nudge with a
     few scroll events (bounded) in case the page listens for them. Feed pages only; the user's scrolling is untouched. */
  var FILL_ID = 'ytf-fill', fillTimer = 0, fillCheck = 0, fillTries = 0, fillCards = -1, fillH = 0, fillTotal = 0, fillSince = 0, fillStopped = 0, FILL_MAX_TOTAL = 20;
  /* A fill pass queries every container on the page (one querySelectorAll(CONT_ALL), about one node per card: 1046 nodes at
     1000 cards, counter 2026-12-14) and it was running every 60 ms while the page mutated. It only needs to run again when
     something that can change its answer changed: a card was hidden or shown, a card entered or left the DOM, or a spacer is
     up and still being nudged. */
  var fillDirty = true;
  /* budget: at most FILL_MAX_TOTAL nudges (= continuation requests) per page; a real user scroll/touch refills it */
  ['touchstart', 'wheel', 'keydown'].forEach(function (ev) { window.addEventListener(ev, function () { fillTotal = 0; }, { passive: true }); });
  window.addEventListener('scroll', function (e) { if (e.isTrusted) { fillTotal = 0; fillStopped = 0; } }, { passive: true });
  function isFeedPage() {
    var p = location.pathname;
    /* A channel page scrolls the same card list with the same continuation sentinel as the home feed, and an all-filtered
       channel page is exactly the case the spacer exists for: measured 2026-12-14 on /@MrBeast/videos with the channel
       hidden, 808/808 cards hidden, scrollRange 0 and no further request for the whole run. */
    return ytfPageType(p) !== 'other' || p.indexOf('/results') === 0 || isChannelPage();
  }
  /* A channel page lists videos with the same card markup as the home feed but has no continuation sentinel in the DOM: it
     loads the next batch on scroll position. Measured 2026-12-14 on /@MrBeast/videos with the channel hidden: 808/808 cards
     hidden, visibleCards 0, messageRenderer 0, sentinel 0, scrollRange 0, and no further request for the whole run. */
  function isChannelPage() {
    var p = location.pathname;
    return /^\/@[^/]+/.test(p) || /^\/(c|channel|user)\//.test(p);
  }
  /* The infinite-scroll sentinel must stay in the layout. Hiding the block that holds it stops YouTube from ever loading the
     next page: measured 2026-12-12, ytm-continuation-item-renderer sat inside the hidden section-list at height 0 and no
     continuation arrived for 18 s. A block that holds a sentinel is left visible and its cards are hidden one by one. */
  var SENTINEL_SEL = 'ytm-continuation-item-renderer, ytd-continuation-item-renderer';
  function holdsSentinel(el) { try { return !!(el && el.querySelector && el.querySelector(SENTINEL_SEL)); } catch (e) { return false; } }
  function removeFill() {
    var f = document.getElementById(FILL_ID);
    if (f && f.parentNode) f.parentNode.removeChild(f);
    fillH = 0;
  }
  function ensureFill() {
    fillCheck = 0;
    if (!topicActive || !isFeedPage() || blockedShown || !document.body) { removeFill(); fillTries = 0; fillSince = 0; return; }
    /* the 60 s guard already fired on this page: no more pulling until the user scrolls or navigates */
    if (fillStopped) { removeFill(); return; }
    /* nothing that can change the answer changed since the last pass, and no spacer is up: skip the container query */
    if (!fillDirty && !fillH) return;
    fillDirty = false;
    var ih = window.innerHeight || 0;
    if (!ih) return;
    var cards = 0, allCards = null;
    if (CONT_ALL) { try { allCards = cardsNow(); cards = allCards.length; } catch (e) { /* ignore */ } }
    if (cards !== fillCards) { fillCards = cards; fillTries = 0; }
    /* the owner 2026-12-12: pull whenever the page shows no result card, also when the data layer removed every card
       (a page whose items were all filtered out of the JSON has no .ytf-keyword-hidden node at all). The stop
       conditions are below: a visible card, or YouTube's own end-of-list message. */
    /* The guard is the CARDS, not the page height: a page can be 1.5 screens tall from chrome and shelves while every card
       is hidden, and the old scrollHeight test then removed the spacer and never nudged (measured 2026-12-12: 0 visible
       cards, 27 hidden nodes, height 1373 px, no request for 18 s). One visible card means there is nothing to fill. */
    var visCards = 0;
    if (CONT_ALL) {
      try {
        for (var vc = 0; allCards && vc < allCards.length; vc++) {
          if (!allCards[vc].classList.contains('ytf-keyword-hidden') && !allCards[vc].closest('.ytf-keyword-hidden')) { visCards++; break; }
        }
      } catch (e) { /* ignore */ }
    }
    if (visCards > 0) { removeFill(); fillTries = 0; fillSince = 0; return; }
    /* YouTube itself says there is nothing left: stop pulling (its message, not ours). */
    if (document.querySelector('ytm-message-renderer, ytd-message-renderer')) { removeFill(); fillTries = 0; fillSince = 0; return; }
    /* YouTube answered with no continuation at all (empty continuation): nothing is left to pull. A channel page has no
       sentinel even while it still has videos, so there the spacer and its nudge are the only way to ask for the next batch;
       every other page keeps the guard, which is what stops an endless pull loop. */
    if (!document.querySelector('ytm-continuation-item-renderer, ytd-continuation-item-renderer') && !isChannelPage()) { removeFill(); fillTries = 0; fillSince = 0; return; }
    var h = (root.scrollHeight || 0) - fillH, need = Math.ceil(ih * 1.5);
    if (h >= need) {
      /* Tall enough already: no spacer. The nudge below still runs, because "no visible card" is the condition that matters
         (a page can be tall from chrome and shelves while every card is hidden). */
      removeFill(); fillH = 0;
    } else {
      var f = document.getElementById(FILL_ID);
      if (!f) {
        f = document.createElement('div');
        f.id = FILL_ID;
        f.style.cssText = 'display:block;width:100%;pointer-events:none;visibility:hidden;';
      }
      /* clamp: the spacer tops the page up to 1.5 screens, it never adds 1.5 screens on top. Without this, a document whose
         scrollHeight reads 0 (layout not ready yet) made h negative and the spacer grew by another 1.5 screens every pass. */
      fillH = Math.min(need - h, need);
      if (fillH < 1) { removeFill(); fillH = 0; }
      else {
        if (f.style.height !== fillH + 'px') f.style.height = fillH + 'px';
        if (!f.parentNode || f.parentNode !== document.body || document.body.lastElementChild !== f) document.body.appendChild(f);
      }
    }
    if (!fillTimer) {
      /* the owner 2026-12-12: no cap on how far a page is pulled, but a pull episode ends after 60 s if neither stop
         condition arrives (a visible card, or YouTube's own end-of-results message). Logged, never a hung page. */
      if (!fillSince) fillSince = Date.now();
      if (Date.now() - fillSince > 60000) {
        try { console.warn('[ytf] fill stop: 60 s with no visible card and no end-of-results message'); } catch (e) { /* ignore */ }
        fillStopped = 1; removeFill(); fillTries = 0; fillSince = 0; return;
      }
      /* first nudge after new cards arrived goes out quickly (the next request is what we wait for); retries stay slower */
      fillTimer = setTimeout(function () {
        fillTimer = 0; fillTries++; fillTotal++;
        try {
          /* The sentinel only loads when it is really in view: a synthetic scroll event does not move the viewport, so
             scroll the document to the bottom first (measured on the rig 2026-12-12: spacer 666 px, sentinel present,
             page 770 px, 34 s of nudges, no continuation). The page has no visible card, so nothing moves on screen. */
          var se = document.scrollingElement || document.documentElement;
          var y0 = se ? se.scrollTop : 0;
          if (se) se.scrollTop = se.scrollHeight;
          window.dispatchEvent(new Event('scroll')); document.dispatchEvent(new Event('scroll'));
          /* restore in the same frame: the sentinel saw the viewport, the user sees nothing move (the owner 2026-12-13) */
          if (se) se.scrollTop = y0;
        } catch (e) { /* ignore */ }
        scheduleFill();
      }, fillTries === 0 ? 100 : 350);
    }
  }
  function scheduleFill(fast) { if (!fillCheck) fillCheck = setTimeout(ensureFill, fast ? 60 : 150); }
  /* light "filtering" line while the filter has hidden every card so far and more are still being fetched */
  /* The spacer is the LAST thing in <body>, below the fold, so the hint cannot sit inside it: it is fixed to the viewport, just above the bottom nav
     (<ytm-pivot-bar-renderer>, measured; 64px when there is none), and never over it. Colour follows the page theme: #aaa on dark (>= 4.5:1 on #0f0f0f), #606060 on light (>= 4.5:1 on #fff). */
  /* In-page text follows the YouTube page language: <html lang>, an hl=vi in the URL (remembered), or hl=vi in the PREF cookie. */
  var seenHlVi = false;
  function hlIsVi(v) { return !!v && String(v).toLowerCase().indexOf('vi') === 0; }
  function isVi() {
    if (((document.documentElement.lang || pageLang) + '').toLowerCase().indexOf('vi') === 0) return true;
    try { if (hlIsVi(new URLSearchParams(location.search).get('hl'))) seenHlVi = true; } catch (e) {}
    if (seenHlVi) return true;
    try {
      var m = /(?:^|;\s*)PREF=([^;]*)/.exec(document.cookie || '');
      if (m && hlIsVi(new URLSearchParams(m[1]).get('hl'))) return true;
    } catch (e) {}
    return false;
  }
  try { isVi(); } catch (e) {}  /* remember an hl=vi on the first URL */

  /* Which filter hid the results. The Kotlin layer records it when it cuts items out of the data ("kw", "topic" or "both");
     a search query that matched a keyword, and cards the DOM hid, are always the keyword filter. */
  /* Unhook's rule, applied to search: hide with a class and let the stylesheet do the hiding
     (.ytf-keyword-hidden { display:none } in filters.json). Nothing is inserted in place of a hidden container - no notice,
     no text - and nothing is hidden when the container cannot be found: a DOM the selectors do not match (m.youtube.com can
     differ from the captured tree) must leave the page exactly as YouTube has it. The query is the only thing that hides the
     results here; a page whose cards the filter emptied is YouTube's own empty page, not ours to replace. */
  /* A container this rule may hide has to hold the results and NOT the page chrome. On some m.youtube.com variants the only
     match for the searchResults list is a wrapper around the whole page (topbar, pivot bar), and hiding it blanked the page
     (rig 2026-12-12: query "asmr" -> white page, no topbar, no bottom nav; a clean query on the same build kept the topbar).
     Selector order decides: the section list first, a page-wide wrapper last. */
  var CHROME_SEL = 'ytm-mobile-topbar-renderer, ytm-pivot-bar-renderer, ytd-masthead, #masthead, ytm-home-logo';
  var qbMarked = 0;   /* containers hidden for a blocked search query: the give-back scan below runs only when one exists */
  function searchResultsBoxes() {
    var out = [], l = selList('searchResults');
    for (var i = 0; i < l.length; i++) {
      var els;
      try { els = document.querySelectorAll(l[i]); } catch (e) { continue; }
      for (var j = 0; j < els.length; j++) if (els[j] && out.indexOf(els[j]) < 0) out.push(els[j]);
    }
    return out;
  }
  function checkSearchPage() {
    if (location.pathname.indexOf('/results') !== 0) return;
    var q = '';
    try { q = new URLSearchParams(location.search).get('search_query') || ''; } catch (e) {}
    var cands = (q && anyKw(norm(q))) ? searchResultsBoxes() : [];
    if (cands.length) {
      var box = null;
      for (var ci = 0; ci < cands.length; ci++) if (!cands[ci].querySelector(CHROME_SEL)) { box = cands[ci]; break; }
      /* every match wraps the page: hide the cards themselves rather than the chrome around them */
      var list = box ? [box] : [].slice.call(document.querySelectorAll(selJoin('containers')));
      var hit = false;
      for (var i = 0; i < list.length; i++) {
        var e = list[i];
        if (!e || e.querySelector(CHROME_SEL)) continue;
        e.classList.add('ytf-keyword-hidden');
        e.setAttribute('data-ytf-qb', '1');   /* marked: YT may reuse this container for the next in-page search */
        qbMarked++;
        hit = true;
      }
      if (hit) return;
    }
    /* the query is clean now: give back what a blocked query hid */
    if (!qbMarked) return;
    var qb = document.querySelectorAll('[data-ytf-qb="1"]');
    for (var qi = 0; qi < qb.length; qi++) { qb[qi].classList.remove('ytf-keyword-hidden'); qb[qi].removeAttribute('data-ytf-qb'); }
    qbMarked = 0;
  }

  /* ---------- no app text on the page ----------
     The emptied feed / related list stays blank: the owner's rule (2026-12-12) is that the page carries no text of ours at all,
     with the one exception of the blocked-video overlay. The sweep stage name stays so the sweep order is unchanged. */
  function checkEmptyNotice() { /* deliberately empty: nothing is drawn */ }

  /* ---------- blocked video: YouTube's own "Video unavailable" look ---------- */
  var blockedShown = false, blockedReload = false, blockedFor = null;
  /* blockedReload: an overlay was raised, so Back from it needs the reload (a bare SPA back leaves the page blank).
     blockedFor: the page the overlay was raised for, so it can be dropped when the same page stops matching.
     It is written exactly once, at the transition from down to up, and never rewritten while the overlay is up: a sweep or
     mutation that still matches calls showUnavailable() again, and by then document.title is the overlay's own placeholder,
     so re-capturing there would record the placeholder as the page title and drop the side that actually matched. */
  function showUnavailable(match) {
    blockedReload = true;
    if (blockedShown) {
      if (document.getElementById('ytf-unavailable')) return;   /* already up: the captured state and the DOM stay as they are */
      /* still latched, but the page re-rendered the overlay away: rebuild the DOM below, keep the state captured at the raise */
    } else {
      blockedShown = true;
      blockedFor = { title: (match && match.title) || '', channel: (match && match.channel) || '',
                     byTitle: !!(match && match.byTitle), byChannel: !!(match && match.byChannel), byTopic: !!(match && match.byTopic) };
    }
    var vi = isVi();
    document.title = vi ? 'Video không khả dụng' : 'Video unavailable';
    var body = document.body;
    if (!body) return;
    /* overlay, never delete the page: removing ytm-app breaks the SPA (Back gives a blank page until reload) */
    if (!document.getElementById('ytf-blocked-style')) {
      var bst = document.createElement('style'); bst.id = 'ytf-blocked-style';
      bst.textContent = 'html.ytf-blocked body > *:not(#ytf-unavailable){display:none!important}';
      (document.head || root).appendChild(bst);
    }
    var oldw = document.getElementById('ytf-unavailable'); if (oldw) return;
    var wrap = document.createElement('div');
    wrap.id = 'ytf-unavailable'; wrap.setAttribute('role', 'status');
    wrap.style.cssText = 'position:fixed;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;background:#fff;font-family:Roboto,Arial,sans-serif;text-align:center;padding:24px;';
    var icon = document.createElement('div');
    /* SVG built with DOM APIs, never innerHTML: m.youtube.com enforces Trusted Types, and an innerHTML write throws
       "This document requires 'TrustedHTML' assignment" there. That throw used to leave the page hidden with no overlay
       (blank page instead of "Video unavailable"). */
    var SVGNS = 'http://www.w3.org/2000/svg';
    var svg = document.createElementNS(SVGNS, 'svg');
    svg.setAttribute('xmlns', SVGNS);
    svg.setAttribute('width', '72'); svg.setAttribute('height', '72'); svg.setAttribute('viewBox', '0 0 24 24');
    var iconPaths = [
      ['M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z', {fill: '#909090'}],
      ['M9 8l7 4-7 4V8z', {fill: '#909090', opacity: '.45'}],
      ['M4 20L20 4', {stroke: '#fff', 'stroke-width': '1.4'}]
    ];
    for (var ip = 0; ip < iconPaths.length; ip++) {
      var p = document.createElementNS(SVGNS, 'path');
      p.setAttribute('d', iconPaths[ip][0]);
      for (var an in iconPaths[ip][1]) { if (Object.prototype.hasOwnProperty.call(iconPaths[ip][1], an)) p.setAttribute(an, iconPaths[ip][1][an]); }
      svg.appendChild(p);
    }
    icon.appendChild(svg);
    var h1 = document.createElement('h1');
    h1.style.cssText = 'margin:24px 0 8px;font-size:20px;font-weight:500;color:#0f0f0f;';
    h1.textContent = vi ? 'Video không khả dụng' : 'Video unavailable';
    var sub = document.createElement('p');
    sub.style.cssText = 'margin:0;font-size:14px;color:#606060;';
    sub.textContent = vi ? 'Video này không còn tồn tại nữa' : "This video isn't available anymore";
    wrap.appendChild(icon); wrap.appendChild(h1); wrap.appendChild(sub);
    body.appendChild(wrap);
    /* hide the rest of the page only now that the overlay is in the DOM: if building it fails, the page stays visible
       instead of turning into a blank page (m.youtube.com enforces Trusted Types) */
    root.classList.add('ytf-blocked');
  }

  function clearBlocked() {
    /* the latch feeds ensureFill() too: left set after a blocked video it keeps the continuation spacer off for every
       later feed page in the tab, so an all-filtered feed stays too short for YouTube to load more */
    blockedShown = false; blockedFor = null;
    root.classList.remove('ytf-blocked');
    var w = document.getElementById('ytf-unavailable'); if (w && w.parentNode) w.parentNode.removeChild(w);
  }

  function checkWatchPage() {
    if (!topicActive) { if (blockedShown) clearBlocked(); return false; }
    if (!WATCH_RE.test(location.pathname)) return false; /* /live/ID and /v/ID serve the same watch page in place; /embed/ID is the player alone */
    var embed = location.pathname.indexOf('/embed/') === 0;
    var title = curTitle();
    var channel = textOf(document.body || document, selJoin('watchChannel'), false);
    if (!channel) {
      /* current mobile watch: channel name only in the bar's aria-label ("Blender 1.26M subscribers") */
      var cb = document.querySelector(selJoin('watchChannelBar'));
      if (cb) channel = norm((cb.getAttribute('aria-label') || '').replace(/[\d.,]+\s*[KMB]?\s+subscribers?/i, ''));

    }
    if (!channel) {
      /* real mobile watch DOM (mix capture 2026-12-06): owner icon link aria-label "Lee, 418K subscribers. Go to channel." */
      var oi = document.querySelector('a.slim-video-owner-icon[aria-label]');
      if (oi) channel = norm((oi.getAttribute('aria-label') || '').replace(/,\s*\d.*$/, '').replace(/\.\s*go to channel\.?$/i, ''));
    }
    /* an embedded player: www.youtube.com/embed/ID renders the player alone and its document.title can stay "YouTube", so the player
       response is the fallback. Real capture of m.youtube.com/embed/ID (2026-12-15): document.title is the video title with a " - YouTube"
       tail and the page carries the usual watch markup. */
    if (embed && (!title || title === 'youtube') && !channel) {
      try {
        var pr = window.ytInitialPlayerResponse && window.ytInitialPlayerResponse.videoDetails;
        if (pr) { if (pr.title) title = norm(pr.title); if (pr.author) channel = norm(pr.author); }
      } catch (e) { /* no player response in the page */ }
    }
    /* topics (Hide channel, Show-only) block a direct link the same way they empty the feed; never on an embed, which is one deliberate
       video and carries no channel field the JSON layer agrees on */
    var tl = title.replace(/\s*-\s*youtube\s*$/, '');
    /* remember which side matched: only a side that actually matched may keep the overlay up later, or a channel that never
       matched anything would hold it there after the title that did match stops matching */
    var byTitle = !!(title && anyKw(title));
    var byChannel = !!(channel && anyKw(channel));
    var byTopic = !!(tl && tl !== 'youtube' && channel && cardBlocked(tl, channel, embed ? true : ownWatch()));
    if (byTitle || byChannel || byTopic) {
      showUnavailable({ title: tl, channel: channel, byTitle: byTitle, byChannel: byChannel, byTopic: byTopic });
      return true;
    }
    /* The same page can stop matching in two ways: the title changes, or the channel text that made it match turns out to be
       the previous video's and the real one arrives (a mobile watch page can carry the old channel for a moment). Keep both
       the title and the channel the overlay was raised for. The title is compared only once document.title is no longer the
       placeholder the overlay itself wrote, or it would clear the overlay the moment it went up. A side with no text is no
       evidence, so it can neither keep the overlay nor clear it: the overlay goes only when every side that has text differs,
       which is what stops a late channel from dropping a block the title still justifies. */
    if (blockedShown && blockedFor) {
      var ph = isVi() ? 'Video kh\u00f4ng kh\u1ea3 d\u1ee5ng' : 'Video unavailable';
      var tNow = document.title === ph ? '' : norm(title || '');
      var cNow = norm(channel || '');
      var keeps = false;
      /* only the side that matched at raise time can keep it, and only while that side still says the same thing; a side with
         no text at raise time (or one that never matched) is ignored instead of holding the overlay up */
      if (blockedFor.byTitle) keeps = tNow === '' || tNow === norm(blockedFor.title || '');
      if (!keeps && blockedFor.byChannel) keeps = cNow !== '' && cNow === norm(blockedFor.channel || '');
      if (!keeps && blockedFor.byTopic) keeps = !!(tl && tl !== 'youtube' && cNow && cardBlocked(tl, cNow, ownWatch()));
      if (!keeps) clearBlocked();
    }
    return false;
  }

  /* opened short that is keyword-blocked: same unavailable look (feed-level removal
     happens in the proxy's JSON filter, so the feed itself stays seamless) */
  var SHORTS_TITLE_DEFAULT = ['yt-shorts-video-title-view-model h1', 'h1.ytShortsVideoTitleViewModelShortsVideoTitle'];
  /* Real page 2026-12-14: the reel's h1 is sometimes still empty for a long time (slow player, weak device), and the
     pre-hide then waits out its 2.5 s safety timer with the whole reel invisible. Any source that names the Short is
     enough to decide: the overlay h1 first, then a wider set of title nodes, then document.title (the keyword path). */
  var SHORTS_TITLE_FALLBACK = SHORTS_TITLE_DEFAULT.concat(['ytm-reel-player-overlay-renderer h1', 'h1']);
  function checkShortsPage() {
    if (kws.n === 0) return false;
    if (location.pathname.indexOf('/shorts/') !== 0) {
      /* off the Shorts feed: the visit is over, so nothing about it may carry into the next visit to the same Short */
      if (skipState.path || skipState.waitPath) resetSkipState();
      return false;
    }
    /* A Short given up on while still blocked stays hidden; once the page stops naming it (YouTube finally advanced, or the
       title changed), the hiding is undone so the reel is not left black over a Short that is fine. */
    if (skipState.gaveUp === location.pathname && !shortsStillBlocked()) resetSkipState();
    var title = curTitle();
    /* real mobile capture 2026-12-05: the short's title lives in yt-shorts-video-title-view-model > h1 (text + aria-label), document.title is often just "YouTube" */
    var st = selList('shortsTitle'); if (!st.length) st = SHORTS_TITLE_DEFAULT;
    var overlayTitle = textOf(document.body || document, st.join(','), true);
    if (!overlayTitle) overlayTitle = textOf(document.body || document, SHORTS_TITLE_FALLBACK.join(','), true);
    var channel = textOf(document.body || document, selJoin('shortsChannel'), false);
    if ((title && anyKw(title)) || (overlayTitle && anyKw(overlayTitle)) || (channel && anyKw(channel))) {
      skipBlockedShort();
      return true;
    }
    if (skipState.path && skipState.path !== location.pathname) resetSkipState();
    /* reveal as soon as ANY source names this Short: an empty h1 must not hold the reel hidden (measured 2.49-2.53 s of blank screen after every advance on the real page 2026-12-14) */
    /* document.title is only a real name once YouTube has replaced its placeholder ("YouTube" / "m.youtube.com") */
    var named = !!(overlayTitle || channel) || !!(title && title !== 'youtube' && title !== 'm.youtube.com');
    if (named) root.classList.remove('ytf-shorts-check');
    return false;
  }
  /* A blocked Short is skipped like a Short that is not there: hide the player, press the reel's own "next" button, and
     un-hide once the next (allowed) Short is showing. The Shorts feed has no end state - swiping past a channel's last Short
     loads Shorts from other channels - so this path never concludes "last Short": it never shows the unavailable page and
     never navigates back. Its only outcomes are "the next Short arrived" and "gave up quietly", which undoes our hiding and
     leaves the page exactly as YouTube has it. SKIP_WAIT_BTN: the reel's Next button appears about 1 s after load. */
  var skipState = { path: '', t: 0, gaveUp: '', waitPath: '', waitT: 0, sigT: 0, navInFlight: false, mediaStalled: false, waitTimer: 0, escalated: 0 };
  var SKIP_WAIT_BTN = 1500;
  /* After Next is pressed the wait follows the page's own load state, not a guessed duration: a navigation in flight, page
     data that just arrived, a title the reel is swapping, or a player still fetching all keep it alive. It ends when the page
     has been quiet for SKIP_SETTLE_MS and nothing new arrived - that is what "this is the last Short" looks like. SKIP_SAFETY_MS
     is the one long cap: a next Short lands in ~1.5-2 s, so 15 s is far past any load that will finish, and short enough that a
     hung page cannot leave the reel hidden; past it the unavailable page is shown. */
  var SKIP_SETTLE_MS = 600, SKIP_SAFETY_MS = 15000;
  /* Every field of the visit goes, the Next-button wait window included: left behind, a later visit to the same Short
     compares Date.now() with the previous visit's waitT and shows the unavailable page before the button had its grace. */
  function resetSkipState() {
    if (skipState.waitTimer) clearTimeout(skipState.waitTimer);
    skipState = { path: '', t: 0, gaveUp: '', waitPath: '', waitT: 0, sigT: 0, navInFlight: false, mediaStalled: false, waitTimer: 0, escalated: 0 };
    root.classList.remove('ytf-skipping');
  }
  /* Nothing came and the page is idle. The feed has no end state, so there is nothing to announce: undo our hiding and stop,
     leaving the page exactly as YouTube would have it. The path is remembered so this Short is not tried again (any
     navigation clears it). */
  function skipGiveUp(p) {
    /* A Short that is still blocked must not become visible just because the reel would not move. Measured on the carousel
       DOM 2026-12-14 (real m.youtube.com): hidden at 1.44 s, Next pressed at 2.30 s, the reel never moved, give-up at 3.28 s
       un-hid the blocked Short. So when the page still names this Short and the name still matches a keyword, stay hidden and
       stop retrying for this path; the page behind stays YouTube's own. */
    if (shortsStillBlocked()) {
      if (skipState.waitTimer) clearTimeout(skipState.waitTimer);
      skipState = { path: '', t: 0, gaveUp: p, waitPath: '', waitT: 0, sigT: 0, navInFlight: false, mediaStalled: false, waitTimer: 0, escalated: 0 };
      root.classList.add('ytf-skipping');
      return;
    }
    resetSkipState();
    skipState.gaveUp = p;
  }
  /* The page still names this Short and the name still matches a keyword. document.title first: the carousel DOM has no reel
     h1 and no channel anchor, and curTitle() blanks the title when it equals prevPathTitle, so it cannot answer this alone. */
  function shortsStillBlocked() {
    if (!kws.n || location.pathname.indexOf('/shorts/') !== 0) return false;
    var dt = normTitle(document.title);
    if (dt && dt !== 'youtube' && anyKw(dt)) return true;
    var t = curTitle();
    if (t && anyKw(t)) return true;
    var st = selList('shortsTitle'); if (!st.length) st = SHORTS_TITLE_DEFAULT;
    var o = textOf(document.body || document, st.join(','), true) || textOf(document.body || document, SHORTS_TITLE_FALLBACK.join(','), true);
    if (o && anyKw(o)) return true;
    var c = shortsChannelText();
    return !!(c && anyKw(c));
  }
  function skipRecheck() {
    if (skipState.waitTimer) clearTimeout(skipState.waitTimer);
    skipState.waitTimer = setTimeout(checkShortsPage, 250);
  }
  /* the page is still busy with the next Short: remember when it last said so, and look again shortly */
  function skipStillLoading() {
    if (!skipState.path && !skipState.waitPath) return;
    skipState.sigT = Date.now();
    skipRecheck();
  }
  /* a player that is fetching, stalled or waiting is loading state, not a duration */
  function skipMediaBusy() {
    var v = document.querySelector('video');
    if (!v || v.error || v.ended) return false;
    return skipState.mediaStalled;
  }
  function skipWatchMedia() {
    var v = document.querySelector('video');
    if (!v || v._ytfSkipWatched) return;
    v._ytfSkipWatched = 1;
    ['waiting', 'loadstart', 'stalled', 'progress'].forEach(function (ev) {
      v.addEventListener(ev, function () { if (!skipState.path && !skipState.waitPath) return; skipState.mediaStalled = true; skipStillLoading(); });
    });
    ['playing', 'canplay', 'loadeddata', 'error', 'ended', 'pause', 'emptied'].forEach(function (ev) {
      v.addEventListener(ev, function () { skipState.mediaStalled = false; if (skipState.path || skipState.waitPath) skipStillLoading(); });
    });
  }
  /* YouTube's own navigation and page-data events: the page says when it is between Shorts and when the next one landed */
  [EVENTS.navigationStart, EVENTS.navigateFinish, EVENTS.pageDataUpdated].forEach(function (ev) {
    window.addEventListener(ev, function () {
      if (!skipState.path && !skipState.waitPath) return;
      if (ev === EVENTS.navigationStart) skipState.navInFlight = true;
      if (ev === EVENTS.navigateFinish) skipState.navInFlight = false;
      skipStillLoading();
    });
  });
  function findNextReelButton() {
    var bs = document.querySelectorAll('button[aria-label]');
    for (var i = 0; i < bs.length; i++) {
      var a = bs[i].getAttribute('aria-label') || '';
      if (/^(next video|next short|video ti\u1ebfp theo)$/i.test(a.trim())) return bs[i];
    }
    return null;
  }
  /* Next pressed but the reel did not move: on a page whose player has no data the click does nothing (measured on real
     m.youtube.com 2026-12-14: /shorts/ entry, Next pressed at ~1.5 s, reel still the blocked Short at 2.5 s). Fall back
     to a swipe the page can act on, then to one more Next press, then give up exactly as before (un-hide, leave the page
     as YouTube has it). Tries are recorded on skipState so each is used once per visit. */
  var SKIP_ESCALATE_MS = 600;
  function skipSwipeUp() {
    /* Carousel DOM (real m.youtube.com 2026-12-14: shorts-page > shorts-carousel.ytShortsCarouselHost >
       .ytShortsCarouselCarouselItems > .ytShortsCarouselCarouselItem, no reel overlay, no h1, no channel anchor): the reel is
       a horizontal strip, so scroll that, and bring the next item into view. The vertical swipe below is the reel's own move. */
    var strip = document.querySelector('shorts-carousel .ytShortsCarouselCarouselItems');
    if (strip) {
      var stepX = Math.max(1, Math.round(strip.clientWidth || window.innerWidth));
      try { if (strip.scrollBy) strip.scrollBy({ left: stepX }); else strip.scrollLeft += stepX; } catch (e) { try { strip.scrollLeft += stepX; } catch (e2) { /* not scrollable */ } }
    }
    var item = document.querySelector('.ytShortsCarouselCarouselItem');
    if (item && item.nextElementSibling && item.nextElementSibling.scrollIntoView) { try { item.nextElementSibling.scrollIntoView({ inline: 'start', block: 'nearest' }); } catch (e) { /* ignore */ } }
    var sc = document.querySelector('#reels, shorts-page, ytm-shorts-player, #player-shorts-container');
    var step = Math.max(1, Math.round((sc && sc.clientHeight) || window.innerHeight));
    try { if (sc && sc.scrollBy) sc.scrollBy(0, step); } catch (e) { /* not scrollable */ }
    try { window.scrollBy(0, step); } catch (e) { /* ignore */ }
    try {
      var tgt = document.elementFromPoint(window.innerWidth / 2, Math.round(window.innerHeight * 0.75)) || document.body;
      var ys = [0.75, 0.45, 0.15];
      ['touchstart', 'touchmove', 'touchend'].forEach(function (ty, i) {
        var ev = new Event(ty, { bubbles: true, cancelable: true });
        ev.touches = ev.targetTouches = ev.changedTouches = [{ clientX: Math.round(window.innerWidth / 2), clientY: Math.round(window.innerHeight * ys[i]), identifier: 1, pageX: 0, pageY: 0 }];
        tgt.dispatchEvent(ev);
      });
    } catch (e) { /* touch events unsupported: the scroll above is the fallback */ }
  }
  function skipEscalate(p) {
    if (skipState.escalated >= 2) return;
    skipState.escalated++;
    if (skipState.escalated === 1) {
      skipSwipeUp();
      setTimeout(function () { if (location.pathname === p) skipRecheck(); }, SKIP_ESCALATE_MS);
      return;
    }
    var b = findNextReelButton();
    if (b) { try { b.click(); } catch (e) { /* ignore */ } }
    skipRecheck();
  }

  function skipBlockedShort() {
    var p = location.pathname;
    if (skipState.gaveUp === p) return;   /* this Short was already given up on: the page is YouTube's again */
    if (skipState.path === p) {
      skipWatchMedia();
      var now = Date.now();
      /* still loading the next Short: a navigation in flight, a player fetching, or the page having just said something */
      var busy = skipState.navInFlight || skipMediaBusy() || (now - (skipState.sigT || skipState.t) < SKIP_SETTLE_MS);
      /* the reel is still the blocked Short after the first Next press: escalate once per path */
      if (now - skipState.t >= SKIP_ESCALATE_MS && skipState.escalated < 2 && now - skipState.t < SKIP_SAFETY_MS) { skipEscalate(p); return; }
      if (busy && now - skipState.t < SKIP_SAFETY_MS) { skipRecheck(); return; }
      skipGiveUp(p);   /* settled with no new Short: give up quietly, the page goes back to YouTube's */
      return;
    }
    var btn = findNextReelButton();
    if (!btn) {
      /* the reel's Next button appears about 1 s after load: wait for it (player kept hidden) before falling back to the unavailable page */
      if (skipState.waitPath !== p) skipState.waitPath = p, skipState.waitT = Date.now();
      document.documentElement.classList.add('ytf-skipping');
      if (Date.now() - skipState.waitT < SKIP_WAIT_BTN) { setTimeout(checkShortsPage, 150); return; }
      skipGiveUp(p); return;   /* no Next button and none came: leave the page as YouTube has it */
    }
    skipState = { path: p, t: Date.now(), gaveUp: '', waitPath: '', waitT: 0, sigT: Date.now(), navInFlight: false, mediaStalled: false, waitTimer: 0, escalated: 0 };
    root.classList.add('ytf-skipping');
    btn.click();
    skipRecheck();   /* the wait itself is driven by the load-state signals; this is the first look */
  }
  

  /* ---------- shorts redirect: /shorts/ID -> /watch?v=ID ---------- */
  function redirectShorts() {
    if (!CFG.hideShorts) return;
    var m = location.pathname.match(/^\/shorts\/([\w-]{6,})/);
    if (m) { location.replace('/watch?v=' + m[1]); return; }
    /* channel Shorts tab: /@name/shorts, /channel/ID/shorts, /c/name/shorts -> /videos */
    var c = location.pathname.match(/^(\/(?:@[^\/]+|channel\/[^\/]+|c\/[^\/]+|user\/[^\/]+))\/shorts\/?$/);
    if (c) location.replace(c[1] + '/videos');
  }

  /* ---------- Unhook "Redirect to Subscriptions": the home page goes to the Subscriptions feed ---------- */
  var homeRedirected = false;
  function redirectHomeToSubs() {
    if (!CFG.redirectHomeToSubs) return;
    if (ytfPageType(location.pathname) !== 'home') { homeRedirected = false; return; }
    /* once per Home visit (sweeps repeat before the page unloads), again on every later return to Home */
    if (homeRedirected) return;
    /* loop guard: when YouTube sends /feed/subscriptions back to "/" (signed out), redirect at most once per 10 s */
    var ts = 0, now = Date.now();
    try { ts = parseInt(sessionStorage.getItem('ytf-home-redir') || '0', 10) || 0; } catch (e) { /* storage blocked: the page-level flag above still limits repeats */ }
    homeRedirected = true;
    if (ts && now - ts >= 0 && now - ts < 10000) return;
    try { sessionStorage.setItem('ytf-home-redir', String(now)); } catch (e) { /* ignore */ }
    location.replace('/feed/subscriptions');
  }

  /* ---------- Unhook "Hide Irrelevant Search Results": shelves that are not results ---------- */
  var INAPT_SHELF = /^(people also (search|watched|ask)|searches related to|related to your search|latest from|previously watched|from related searches|moi nguoi cung tim|nguoi dung cung tim|tim kiem lien quan|moi nhat tu|bai dang moi nhat|video shorts moi nhat|noi dung moi nhat|mua sam qua video shorts|latest shorts from|shop from shorts)/;
  /* item renderers only: a generic list wrapper (#items, #contents, .items) can also hold the shelf header, so it does not count as an item */
  var INAPT_ITEM = 'ytd-video-renderer, ytd-compact-video-renderer, ytd-grid-video-renderer, ytd-rich-item-renderer, ytd-channel-renderer, ytd-playlist-renderer, ytd-reel-item-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-media-item, ytm-rich-item-renderer, ytm-reel-item-renderer, ytm-shorts-lockup-view-model, ytm-compact-channel-renderer, ytm-channel-featured-video-renderer, ytm-search-refinement-card-renderer, ytm-simple-card, yt-lockup-view-model';
  /* A card of a renderer INAPT_ITEM does not list still has its video/channel/playlist link before its own title. A shelf header comes
     before the first result link, or holds the link itself. Limit: a card that puts its title before its link is not caught (chưa đo). */
  var CARD_LINK = 'a[href*="/watch?v="], a[href*="/shorts/"], a[href*="/playlist?list="], a[href^="/@"], a[href*="/channel/"]';
  function insideCard(shelf, head) {
    var links = shelf.querySelectorAll(CARD_LINK);
    for (var i = 0; i < links.length; i++) {
      var l = links[i];
      if (l.contains(head) || head.contains(l)) continue;
      if (l.compareDocumentPosition(head) & 4 /* head follows the link */) return true;
    }
    return false;
  }
  function hideInaptShelves() {
    if (!CFG.hideInaptShelves || location.pathname.indexOf('/results') !== 0) return;
    var shelves = document.querySelectorAll('ytd-shelf-renderer, ytd-horizontal-card-list-renderer, ytd-vertical-list-renderer, ytd-reel-shelf-renderer, ytm-shelf-renderer, ytm-horizontal-card-list-renderer, grid-shelf-view-model');
    for (var i = 0; i < shelves.length; i++) {
      var el = shelves[i];
      if (el.classList.contains('ytf-inapt-hidden')) continue;
      /* header text only: elements inside an item (video card, #items / #contents list) are results, not the shelf header */
      var heads = el.querySelectorAll('#title, #title-container, h2, h3, .ytm-rich-list-header-title, .shelf-title, .horizontal-card-list-header, ytm-rich-list-header-renderer, #subtitle, .subtitle, [class*="subtitle"]');
      for (var j = 0; j < heads.length; j++) {
        var it = heads[j].closest(INAPT_ITEM); /* an item INSIDE this shelf; an ancestor list (#contents) around the shelf does not count */
        if (it && it !== el && el.contains(it)) continue;
        if (insideCard(el, heads[j])) continue;
        if (INAPT_SHELF.test(norm(heads[j].textContent || ''))) { el.classList.add('ytf-inapt-hidden'); break; }
      }
    }
  }

  /* ---------- hideInapt: junk nudge in the feed and the sidebar ----------
     The same renderer is a promo/survey prompt on a page that has content and the only thing on an empty first-run feed
     ("Try searching to get started", real capture home.html.gz: 0 cards, 1 nudge), so it goes only when the page already has cards. */
  var INAPT_NUDGE = 'ytm-feed-nudge-renderer, ytd-feed-nudge-renderer';
  function hideInaptJunk() {
    if (!CFG.hideInapt) return;
    var n;
    try { n = document.querySelectorAll(INAPT_NUDGE); } catch (e) { return; }
    if (!n.length) return;
    var hasCards = false;
    if (CONT_ALL) { try { hasCards = !!document.querySelector(CONT_ALL); } catch (e) { hasCards = false; } }
    for (var i = 0; i < n.length; i++) {
      if (hasCards) { if (!n[i].classList.contains('ytf-inapt-hidden')) n[i].classList.add('ytf-inapt-hidden'); }
      else if (n[i].classList.contains('ytf-inapt-hidden')) n[i].classList.remove('ytf-inapt-hidden');   /* SPA: the page lost its cards */
    }
  }

  /* ---------- comments keyword filter (optional, default off) ---------- */
  function filterComments() {
    if (!CFG.filterComments || kws.n === 0) return;
    /* comments are a watch-page thing: on a feed the whole-document query below walked every card of the feed every 120 ms
       (counter, 2026-12-14: +114 nodes per scroll round at 60 cards, +1224 at 1000) for a page that can never match */
    if (!WATCH_RE.test(location.pathname)) return;
    var cs = document.querySelectorAll(selJoin('comments'));
    for (var i = 0; i < cs.length; i++) {
      if (cs[i].classList.contains('ytf-keyword-hidden')) continue;
      /* the comment's own text: not the author, not the replies inside the thread */
      var tn = cs[i].querySelector(COMMENT_TEXT);
      /* The group also names the comment entry points and the composer (real mobile watch
         render: comments-entry-point-teaser-view-model, yt-comment-teaser-carousel-item-view-model,
         yt-comments-entry-point-message-view-model, yt-comment-input-box-carousel-item-view-model).
         They carry no comment body, so a keyword that appears in their own text (a teaser
         preview, "Add a comment...") must never hide them as if they were comments. */
      if (!tn) continue;
      var txt = norm(tn.textContent || '');
      if (anyKw(txt)) cs[i].classList.add('ytf-keyword-hidden');
    }
  }

  /* ---------- disable autoplay ---------- */
  /* A click before YouTube has attached its handler does nothing, so "clicked" is not "done": retry (bounded, spaced)
     until the switch is gone from the checked selector; only then stop, so a user who turns it back on is left alone. */
  var autoplayDone = false, autoplayTries = 0, autoplayLast = 0, autoplayStart = 0;
  function killAutoplay() {
    if (!CFG.disableAutoplay || autoplayDone) return;
    /* same: the autoplay toggle lives on a watch page, and looking for it on every feed mutation is a full-document scan */
    if (!WATCH_RE.test(location.pathname)) return;
    var btn = document.querySelector(selJoin('autonav'));
    if (!btn) { if (autoplayTries > 0) autoplayDone = true; return; }
    var now = Date.now();
    /* The toggle is in the DOM before playback starts but display:none, and a click on it is a no-op then (real page
       2026-12-14: aria-checked stayed "true" through 5 clicks on the hidden button, then flipped on the first click
       once the player was playing). A fixed 5-try budget gave up before the player existed, so retry for 20 s instead. */
    if (!autoplayStart) autoplayStart = now;
    if (now - autoplayStart > 20000) { autoplayDone = true; return; }
    if (now - autoplayLast < 800) return;
    autoplayLast = now; autoplayTries++;
    btn.click();
  }

  /* ---------- hide "More from YouTube" guide section (desktop) ---------- */
  var guideSeen = false;   /* a guide (drawer) node was added since the page loaded: only then can "More from YouTube" exist */
  function hideMoreFromYouTube(fromBatch) {
    if (!CFG.hideMoreFromYouTube) return;
    if (fromBatch && !guideSeen) return;
    var titles = document.querySelectorAll(selJoin('guideTitle'));
    for (var i = 0; i < titles.length; i++) {
      var txt = norm(titles[i].textContent || '');
      if (txt.indexOf('more from youtube') !== -1 || txt.indexOf('them tu youtube') !== -1) {
        var sec = titles[i].closest(selJoin('guideSection'));
        if (sec) sec.style.display = 'none';
      }
    }
  }

  /* Canary: a feed page with watch links but no card matching any container selector, several sweeps in a row, means the
     selectors no longer fit YouTube's markup. One beacon per page load; the proxy answers it and Home shows a line. */
  var canaryZero = 0, canarySent = false, canaryCleared = false, canaryAt = 0;
  function canary() {
    if (canaryCleared || !CONT_ALL) return;
    var pn = location.pathname || '';
    /* only pages whose cards are in CONTAINERS: home, /feed/* (subscriptions, history...), search results. Watch, shorts, playlist and channel pages carry watch links in other markup. */
    if (!(pn === '/' || pn.indexOf('/feed/') === 0 || pn === '/results')) return;
    var now = Date.now();
    if (now - canaryAt < 2000) return;
    canaryAt = now;
    var hasCard = null, links = 0;
    try { hasCard = document.querySelector(CONT_ALL); } catch (e) { return; }
    if (hasCard) {
      canaryZero = 0;
      if (canarySent) { canaryCleared = true; try { navigator.sendBeacon('/__ytf_canary?ok=1'); } catch (e) {} }   /* selectors match again: the proxy drops the warning */
      return;
    }
    if (canarySent) return;
    try { links = document.querySelectorAll('a[href*="/watch?v="]').length; } catch (e) { return; }
    if (links < 6) return;
    if (++canaryZero >= 5) { canarySent = true; try { navigator.sendBeacon('/__ytf_canary?z=' + canaryZero); } catch (e) {} }
  }

  /* ---------- selector health: what the selectors actually matched, per page load ----------
     A selector that stops matching hides nothing, so a YouTube rename is silent: the filter still looks on while every card goes
     through. Every sweep counts each monitored group against what the page must contain and reports a group that fell to zero to the
     proxy (/__ytf_health), which answers it itself, keeps a short ledger and stores one sample of the page for analysis.
     Detection hides nothing on its own, so it can never take a card away. The one fallback it may hide with is structural and
     validated (hlStructuralCards): the element must own exactly one video link, so a wrong guess can drop at most that card and
     never a whole grid. A healthy page pays one query per group every 2 s, the same gate the canary uses. */
  var HL_MAX = 6;                  /* reports per page load */
  var HL_ZERO = 3;                 /* sweeps in a row at zero before a group counts as dead */
  var HL_SAMPLE_MAX = 24 * 1024;   /* the proxy reads a request body up to SMALL_BODY (32 KiB) into memory */
  var HL_GROUPS = ['containers', 'title', 'channel', 'shortsLink', 'searchCards', 'comments', 'watchChannel'];
  var hl = { n: 0, sent: {}, zero: {}, prev: {}, at: 0, sample: 0, adopted: {} };
  function hlReset() { hl = { n: 0, sent: {}, zero: {}, prev: {}, at: 0, sample: 0, adopted: {} }; }
  function hlFeedPage() { var pn = location.pathname || ''; return pn === '/' || pn.indexOf('/feed/') === 0 || pn === '/results'; }
  function hlPageType() {
    var pn = location.pathname || '';
    if (pn === '/' || pn === '') return 'home';
    if (pn.indexOf('/feed/') === 0) return 'feed';
    if (pn === '/results') return 'search';
    if (/^\/(watch|live\/)/.test(pn)) return 'watch';
    return 'other';
  }
  /* how many elements the group's own selectors match; -1 = the group is not in this filter list (nothing to compare) */
  function hlCount(k) {
    var l = selList(k);
    if (!l.length) return -1;
    try { return document.querySelectorAll(l.join(',')).length; } catch (e) { return -1; }
  }
  /* a group only has to match on pages that carry its feature: a feed without cards is not a broken title selector */
  /* a channel page and a playlist page carry no byline per card by design (399/399 and 55/55 pages in the 1118-page corpus):
     a channel selector that matches nothing there is not drift, and its fallback is never adopted there */
  /* A page can have cards and still carry no text in them: the shelf was serialized before it hydrated (corpus page
     watch-832cc642: 4 lockup cards, every one with empty textContent). A title selector matching nothing there says nothing about
     YouTube. A search page can also have only playlist and channel cards, in which case the video-card selector is right to match
     nothing. Both are checked before a group is called dead. */
  function hlCardsEmpty() {
    var nodes;
    try { nodes = CONT_ALL ? document.querySelectorAll(CONT_ALL) : []; } catch (e) { return false; }
    var n = nodes.length < 5 ? nodes.length : 5;
    if (!n) return false;
    for (var i = 0; i < n; i++) if ((nodes[i].textContent || '').replace(/\s+/g, '').length) return false;
    return true;
  }
  function hlHasVideoCard() {
    var nodes;
    try { nodes = CONT_ALL ? document.querySelectorAll(CONT_ALL) : []; } catch (e) { return true; }
    var n = nodes.length < 20 ? nodes.length : 20;
    for (var i = 0; i < n; i++) { try { if (nodes[i].querySelector('a[href*="/watch?v="]')) return true; } catch (e) { /* not an element */ } }
    return false;
  }
  function hlNoBylinePage() { var pn = location.pathname || ''; return /^\/(@|channel\/|c\/|user\/)/.test(pn) || pn.indexOf('/playlist') === 0; }
  function hlNeed(k, cnt) {
    var pn = location.pathname || '';
    if (k === 'containers') return hlFeedPage();
    if (k === 'channel') return (cnt.containers > 0 || hl.zero.containers > 0) && !hlNoBylinePage() && !hlCardsEmpty();
    if (k === 'title' || k === 'shortsLink') return (cnt.containers > 0 || hl.zero.containers > 0) && !hlCardsEmpty();
    if (k === 'searchCards') return pn === '/results' && hlHasVideoCard();
    if (k === 'comments') return !!document.querySelector('ytm-comments-section, ytd-comments, #comments');
    if (k === 'watchChannel') return /^\/(watch|live\/)/.test(pn);
    return false;
  }
  /* The container selectors are dead (YouTube renamed the card tag). A card is then found by shape: walk up from a title (h3) while
     the ancestor still holds exactly that one title, and keep the largest ancestor that also holds a video link. A list wrapper (many
     titles) is never a candidate, so a wrong guess can drop one card and never a whole grid; a title with no video link under it (a
     shelf header) yields nothing. Real captures (m-search, watch): 31 of the 32 cards the selectors find, and 12 of 12 on a watch page. */
  /* a title is a heading, whatever YouTube calls the tag this month: the same notion the title group falls back to */
  var HL_STRUCT_TITLE = 'h3, h4, [role="heading"]', HL_STRUCT_LINK = 'a[href*="/watch?v="], a[href*="/shorts/"]';
  var HL_TITLE_MAX = 2000;   /* longer than any real title (YouTube's own cap is far below it) */
  /* One fallback per group, each a STRUCTURAL property rather than a YouTube tag: a title is a heading, a card is the element that
     owns exactly one heading and a video link, a Shorts link is an /shorts/ link, a comments block is the one that says comments.
     Measured against the committed captures in tools/selector-recovery-test.js; a group with no honest fallback (channel: the byline
     shape is not one selector) is left without one rather than guessed. */
  var HL_FB = {
    /* a class-name title ([class*="Title"], the lockup-style span) is NOT in this list: measured on the captures it adds 2 elements
       on m-search and 6 on watch, and on the shadow-DOM case it reported a recovery on section headers. Recovering a lockup-style
       page needs a measured design, not a guessed selector. */
    title: 'h3, h4, [role="heading"]',
    searchCards: 'ytm-video-with-context-renderer, ytd-video-renderer, ytd-compact-video-renderer, #contents > *',
    shortsLink: 'a[href*="/shorts/"]',
    comments: '#comments, ytm-comments-section, ytd-comments, [id*="comment"]',
    watchChannel: '#owner a[href^="/@"], ytm-slim-owner-renderer a[href^="/@"], ytd-watch-metadata a[href^="/@"]',
    channel: 'ytm-badge-and-byline-renderer span, [class*="byline"] span'
  };
  /* the groups a dead selector can be recovered for by adding a fallback selector to the list the code already queries */
  var HL_ADOPT = ['title', 'searchCards', 'shortsLink', 'watchChannel', 'channel'];   /* comments is reported, never adopted: its fallback could match a block that holds several comments, and hiding that would take real comments away */
  function hlFbCount(k) {
    var f = HL_FB[k];
    if (!f) return 0;
    try { return document.querySelectorAll(f).length; } catch (e) { return 0; }
  }
  /* adopt the fallback for the rest of this page load: every query the filter already makes through selJoin(k) now also matches it */
  function hlAdopt(k) {
    if (!HL_FB[k] || hl.adopted[k]) return;
    hl.adopted[k] = 1;
    if (k === 'title') TITLE_SEL = selJoin('title');
    if (k === 'channel') CHANNEL_SEL = selJoin('channel');
  }
  function hlCardWalk(start) {
    var a = start, last = null;
    for (var i = 0; a && i < 12; i++) {
      if (!a.querySelectorAll) break;
      var hs = 0, links = 0;
      try { hs = a.querySelectorAll(HL_STRUCT_TITLE).length; links = a.querySelectorAll(HL_STRUCT_LINK).length; } catch (e) { break; }
      if (hs > 1) break;                   /* a second title: this ancestor is a list, not a card */
      if (hs === 1 && links >= 1) {
        /* a title this long is not a title (a 50 000 character blob is a malformed page, and matching keywords against it costs more
           than the whole rest of the sweep): leave that card alone, which hides nothing */
        var ht = null;
        try { ht = a.querySelector(HL_STRUCT_TITLE); } catch (e) { ht = null; }
        if (!ht || (ht.textContent || '').length <= HL_TITLE_MAX) last = a;
      }
      a = a.parentElement;
    }
    return last;
  }
  function hlCardOf(h) { return hlCardWalk(h.parentElement); }
  /* the card around a node that just changed (a title arriving late): judged once per epoch, like a container card */
  function hlCardAround(n) { return hlCardWalk(n && n.nodeType === 3 ? n.parentElement : (n && n.parentElement)); }
  /* the ledger does not exist yet during the first sweep (start() runs before the module's vars are assigned) */
  function hlZero(k) { return !!(hl && hl.zero && hl.zero[k]); }
  function hlStructuralCards(scope) {
    var out = [];
    if (!hlZero('containers') || !scope || !scope.querySelectorAll) return out;
    var hs;
    try { hs = scope.querySelectorAll(HL_STRUCT_TITLE); } catch (e) { return out; }
    for (var i = 0; i < hs.length && out.length < 200; i++) {
      var c = hlCardOf(hs[i]);
      if (c && out.indexOf(c) < 0 && c !== document.body && c !== document.documentElement) out.push(c);
    }
    return out;
  }
  function hlWatchLinks() { try { return document.querySelectorAll('a[href*="/watch?v="]').length; } catch (e) { return 0; } }
  /* FNV-1a, 32 bit: the proxy dedupes samples by this hash, so it only has to be stable, not cryptographic */
  function hlHash(s) {
    var h = 0x811c9dc5;
    for (var i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = (h + ((h << 1) + (h << 4) + (h << 7) + (h << 8) + (h << 24))) >>> 0; }
    return ('0000000' + h.toString(16)).slice(-8);
  }
  /* One sample of the page as YouTube shipped it: the contents list, with scripts, styles, inline handlers and data: URIs dropped and
     the text capped. It is a diagnosis aid, never replayed into a page. */
  function hlSample() {
    var root = document.querySelector('ytm-rich-grid-renderer, ytd-rich-grid-renderer, #contents');
    if (!root || !root.outerHTML) return '';
    var html = root.outerHTML;
    try {
      html = html.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<style[\s\S]*?<\/style>/gi, '')
                 .replace(/\son[a-z]+="[^"]*"/gi, '').replace(/\s(?:src|href|srcset)="data:[^"]*"/gi, '');
    } catch (e) { return ''; }
    return html.length > HL_SAMPLE_MAX ? html.slice(0, HL_SAMPLE_MAX) : html;
  }
  function hlHidden() { try { return document.querySelectorAll('[data-ytf-kw="1"],[data-ytf-auto="1"],[data-ytf-sec="1"],[data-ytf-secs="1"],[data-ytf-qb="1"]').length; } catch (e) { return 0; } }
  function hlSend(k, p, c, dp, sample) {
    if (hl.n >= HL_MAX) return;
    var key = k + (p > 0 ? ':ok' : ':zero');
    if (hl.sent[key]) return;                 /* one report per group per transition per page load */
    hl.sent[key] = 1; hl.n++;
    var q = '/__ytf_health?v=1&g=' + k + '&p=' + p + '&c=' + c + '&dp=' + dp + '&pg=' + hlPageType() + '&hid=' + hlHidden();
    try {
      if (sample) { q += '&n=' + sample.length + '&h=' + hlHash(sample); navigator.sendBeacon(q, sample); }
      else navigator.sendBeacon(q);
    } catch (e) { /* no beacon support: the counts stay in this page, nothing else to do */ }
  }
  /* Health is a diagnostic, never something a page waits for: the pass runs a moment after the sweep, outside the work that has to
     finish before the next paint (measuring it inside the sweep put the whole sweep over its budget on a big page). */
  var hlTimer = 0;
  function scheduleHealth() {
    if (hlTimer) return;
    hlTimer = setTimeout(function () { hlTimer = 0; try { health(); } catch (e) { /* a broken page must not break the filter */ } }, 150);
  }
  /* A transition changes what the next pass does (a group came back, or a group is dead and a fallback was adopted), so the pass
     must not be skipped as "nothing changed": bump the mutation generation the skip check reads and drop the pass cache. */
  function hlForcePass() { domGen++; lastSweepGen = -1; }
  /* Count every monitored group, compare with the previous sweep (the before/after number), and report a transition. */
  function health() {
    var now = Date.now();
    if (now - hl.at < 2000) return;
    hl.at = now;
    var cnt = {}, i, k, pn = location.pathname || '';
    cnt.containers = hlCount('containers');
    if (cnt.containers > 0 || hl.zero.containers) { cnt.title = hlCount('title'); cnt.channel = hlCount('channel'); cnt.shortsLink = hlCount('shortsLink'); }
    if (pn === '/results') cnt.searchCards = hlCount('searchCards');
    if (/^\/(watch|live\/)/.test(pn)) cnt.watchChannel = hlCount('watchChannel');
    if (cnt.watchChannel > 0 || /^\/(watch|live\/)/.test(pn)) cnt.comments = hlCount('comments');
    for (i = 0; i < HL_GROUPS.length; i++) {
      k = HL_GROUPS[i];
      var n = cnt[k];
      if (n === undefined || n < 0) continue;   /* not counted on this page: no evidence either way */
      var dp = hl.prev[k] === undefined ? 0 : n - hl.prev[k];
      hl.prev[k] = n;
      if (n > 0) {
        if (hl.zero[k]) { delete hl.zero[k]; hlSend(k, n, 0, dp, ''); hlForcePass(); }   /* the markup came back, or the report was a false alarm */
        continue;
      }
      if (!hlNeed(k, cnt)) { delete hl.zero[k]; continue; }
      hl.zero[k] = (hl.zero[k] || 0) + 1;
      if (hl.zero[k] === 1) hlForcePass();   /* the pass now hides by structure for this group, or adopts a fallback below */
      if (hl.zero[k] < HL_ZERO) continue;
      var chosen = 0;
      if (k === 'containers') chosen = hlStructuralCards(document).length;      /* found by shape, not by tag */
      else if (HL_ADOPT.indexOf(k) >= 0) { chosen = hlFbCount(k); if (chosen > 0) hlAdopt(k); }
      var sample = '';
      if (chosen === 0 && !hl.sample && hlWatchLinks() >= 6) { sample = hlSample(); if (sample) hl.sample = 1; }
      hlSend(k, n, chosen, dp, sample);
    }
  }

  /* ---------- filter-list selector audit ----------
     The hiding selectors live in filters.json, which the app downloads: they can go stale exactly like the ones in this file, and
     nothing would notice, because a selector that matches nothing hides nothing. Once per page load, after the page has settled, every
     selector in the list is asked whether it matches anything at all; when more than 30% match nothing, the Status page says so.
     It runs on a timer, never inside a sweep, so the scan path costs exactly what it did before. It never repairs a selector and never
     turns one off: the number is the whole output. */
  var SA_RATIO = 0.3, SA_MIN = 10, saDone = false, saTimer = 0;
  function selAudit() {
    if (saDone || !SEL || typeof SEL !== 'object') return;
    saDone = true;
    var total = 0, bytes = [], cur = 0, n = 0;
    for (var g in SEL) {
      if (!Object.prototype.hasOwnProperty.call(SEL, g)) continue;
      var l = SEL[g];
      if (!Array.isArray(l)) continue;
      for (var i = 0; i < l.length; i++) {
        if (typeof l[i] !== 'string' || l[i] === '') continue;
        var hit = true;
        try { hit = !!document.querySelector(l[i]); } catch (e) { hit = true; }   /* an unparsable entry is dropped by okSel, not stale */
        if (hit) cur |= 1 << (total & 7);
        total++;
        if ((total & 7) === 0) { bytes.push(cur); cur = 0; }
      }
    }
    if (cur || bytes.length === 0) bytes.push(cur);
    if (total < SA_MIN) return;
    var b64 = '';
    try { b64 = btoa(String.fromCharCode.apply(null, bytes)); } catch (e) { return; }
    /* the page does not decide what is stale: it sends which selectors matched, and the app compares that with what the same kind of
       page used to match. A single page never matches the whole list (a search page has no comments block), so a per-page ratio would
       fire on every healthy page. */
    try { navigator.sendBeacon('/__ytf_selaudit?t=' + total + '&pg=' + hlPageType() + '&m=' + b64); } catch (e) { /* no beacon support */ }
  }
  function scheduleSelAudit() {
    if (saTimer || saDone) return;
    saTimer = setTimeout(function () { saTimer = 0; try { selAudit(); } catch (e) { /* a broken page must not break the filter */ } }, 2500);
  }

  var sweepErrors = 0, sweepLastErr = '';
  /* A throw anywhere in a sweep must not stop the sweep silently: log it (bounded, deduped by message) and let the next
     sweep try again. The body used to run unwrapped, so one failing DOM call skipped every stage after it. */
  function sweep() {
    try {
      sweepStages();
    } catch (e) {
      sweepErrors++;
      var msg = (e && e.message) ? String(e.message) : String(e);
      if (msg !== sweepLastErr && sweepErrors <= 20) { sweepLastErr = msg; try { console.error('[ytf] sweep error: ' + msg); } catch (e2) { /* console gone: nothing else to do */ } }
    }
  }
  function sweepStages() {
    try { var tr = mo.takeRecords(); if (tr.length) onMut(tr); } catch (e) { /* observer not created yet */ }
    /* A SPA navigation fires yt-navigate-finish and then yt-page-data-updated several times (3-6 on a real page), and most of those carry
       nothing new: same URL, no page mutation since the last pass. Re-running the whole pass for them was 5.7 full-document container
       queries per navigation (tools/filters-v2-bench.js); a pass with nothing to judge is skipped here. A real navigation always changes
       the URL, so it always runs. The canary still sees the skipped pass: it counts sweeps 2 s apart on a static page. */
    var sweepUrl = location.pathname + location.search;
    /* Skip only when the previous pass FINISHED the page: same URL, no page mutation since it ended, and nothing left in the queue
       (a batch over the 300-mark cap leaves cards for the next round; a pass that ran while work was pending is not a reason to skip). */
    /* The skip is about the filter work, not about the diagnostics: health still samples the page, otherwise a page that stopped
       changing never reaches its third zero count, a group that died is never reported, and a recovery is never applied. It is a
       150 ms timer that itself runs at most once every 2 s, not a second pass. */
    if (domGen === lastSweepGen && sweepUrl === lastSweepUrl && !overflowPending) { canary(); scheduleHealth(); return; }
    lastSweepUrl = sweepUrl;
    passCards = null;   /* a new pass reads the tree again */
    redirectShorts();
    redirectHomeToSubs();
    hideInaptShelves();
    hideInaptJunk();
    markMixPage();
    if (checkWatchPage()) return;
    if (checkShortsPage()) return;
    checkSearchPage();
    killAutoplay();
    hideMoreFromYouTube();
    scanNode(document);
    canary();
    scheduleHealth();
    checkEmptyNotice();
    filterComments();
    fillTries = 0; fillStopped = 0; fillDirty = true; scheduleFill();
    lastSettledTitle = normTitle(document.title);
    /* recorded at the END, and only after the full-document scan judged every card: a batch over the 300-mark cap left cards for a
       later pass (overflowPending), so a pass that ran while that was pending is not a reason to skip the next one. */
    lastSweepGen = domGen;
    overflowPending = false;
  }

  /* ---------- observe (YouTube is a SPA: content streams in) ---------- */
  var pending = false;
  var mo = new MutationObserver(onMut);
  function onMut(muts) {
    /* The pass cache (cardsNow) is only valid for one generation. A batch that is nothing but our own toggles (the hide just done, the
       spacer, a notice) does not make the page a new generation: re-reading the tree would find the same cards and the same answer. */
    var ownBatch = true;
    for (var ob = 0; ob < muts.length && ownBatch; ob++) {
      var om = muts[ob], ot = om.target, ours = false;
      if (om.type === 'attributes' && om.attributeName === 'class' && ot && ot.classList && ot.getAttribute) ours = ot.classList.contains('ytf-keyword-hidden') === (ot.getAttribute('data-ytf-kw') === '1' || ot.getAttribute('data-ytf-auto') === '1' || ot.getAttribute('data-ytf-cell') === '1');
      else if (ownNode(ot)) ours = true;
      else if (om.type === 'childList') {
        var allOurs = true, any = false, lists = [om.addedNodes, om.removedNodes];
        for (var li = 0; li < 2 && allOurs; li++) {
          var nl = lists[li];
          for (var ni = 0; nl && ni < nl.length; ni++) {
            var nd = nl[ni];
            if (nd.nodeType === 3) { if ((nd.data || '').replace(/\s+/g, '') !== '') { allOurs = false; break; } continue; }
            if (nd.nodeType !== 1) continue;
            any = true;
            if (!ownNode(nd)) { allOurs = false; break; }
          }
        }
        ours = any && allOurs;
      }
      if (!ours) ownBatch = false;
    }
    if (!ownBatch) domGen++;
    if (muts.length > 300) swEp++;
    else for (var vj = 0; vj < muts.length; vj++) {
      var vm = muts[vj];
      if (vm.type === 'attributes' && vm.attributeName === 'class') {   /* our own class toggles are consistent with the data-ytf marks: nothing to re-judge */
        var vt = vm.target;
        if (vt.classList && vt.classList.contains('ytf-keyword-hidden') === (vt.getAttribute('data-ytf-kw') === '1' || vt.getAttribute('data-ytf-auto') === '1')) continue;
      }
      voidMarks(vm.target);
    }
    canary();   /* sweep() only runs on navigation events; a static feed must still be checked (the 2 s gap inside keeps it cheap) */
    /* the autoplay switch is retried on a clock (the click only lands once the player is playing), so it cannot wait for a
       navigation event: one querySelector on a watch page, and it returns at once everywhere else or when already done */
    if (CFG.disableAutoplay) killAutoplay();
    if (topicActive || CFG.hideShorts || CFG.hidePlaylist || CFG.hideMixes) {
      /* Mark what changed, not the whole parent: appending one card to a 1000-card feed used to rescan all 1000
         (O(N^2) while scrolling). Added elements are marked themselves (scanNode covers their subtree, closest()
         the card they sit in); a mutation inside a card (late title text) marks its target. A big dump
         (>150 added elements in one callback) falls back to marking the parent once. */
      var added = 0, j, k;
      for (j = 0; j < muts.length; j++) {
        var an = muts[j].addedNodes;
        for (k = 0; an && k < an.length; k++) if (an[k].nodeType === 1) added++;
      }
      var marks = 0, overflow = false;
      beginEmptied();
      /* every record is marked (a 2000-card rewrite is 2000 records; the old cap of 300 left 1700 cards unjudged for good). Only a really huge batch falls back to one full-page pass. */
      if (muts.length > 3000) markDirty(document.body || document.documentElement);
      for (j = 0; j < muts.length && j < 3000; j++) {
        var m = muts[j], tg = m.target;
        if (m.type === "attributes" && m.attributeName === 'class') {   /* the framework rewrote a class string: only a card of ours that LOST ytf-keyword-hidden matters (cheap check, class churn elsewhere is ignored) */
          if (tg && tg.nodeType === 1 && tg.getAttribute && (tg.getAttribute('data-ytf-kw') === '1' || tg.getAttribute('data-ytf-auto') === '1') && !tg.classList.contains('ytf-keyword-hidden')) markDirty(tg);
          continue;
        }
        if (m.type === "attributes") {   /* aria-label/title of a card node changed (the title fallback reads aria-label): rejudge that card only */
          var mh = CFG.hideMixes && tg && tg.closest ? tg.closest(MIXHERO_SEL) : null;   /* href/label of a Mix hero link changed (recycled): rejudge the hero, not the card around it */
          if (m.attributeName === 'class') { if (mh && tg === mh) markDirty(mh); continue; }   /* the framework reset the class of a hero we hid: rejudge it (only the hero: class noise elsewhere is ignored) */
          if (mh) markDirty(mh);
          else if (tg && tg.closest && CONT_ALL && tg.closest(CONT_ALL)) { markDirty(tg); syncCard(tg); }
          continue;
        }
        if (m.type === "characterData" && tg) tg = tg.parentElement; /* recycled card: YT rewrites the title text node in place */
        if (!tg || tg.nodeType !== 1) continue;
        var an2 = m.addedNodes, rn2 = m.removedNodes, hadEl = false, remEl = false, textish = m.type === "characterData";
        for (k = 0; an2 && k < an2.length; k++) {
          var nt = an2[k].nodeType;
          if (nt === 1) {
            hadEl = true;
            if (marks < 300) {
              marks++; markDirty(an2[k]);
              if (an2[k].matches && CONT_ALL && an2[k].matches(CONT_ALL)) fillDirty = true;
              if (!guideSeen && an2[k].tagName && an2[k].tagName.indexOf('GUIDE') !== -1) guideSeen = true;
              /* Judge the added card NOW, in this callback, not in the rAF batch: the batch runs one frame later, and the
                 measurement on 2026-12-12 showed every hidden card had a 1-frame gap (2-35 ms) between entering the DOM and
                 being hidden, i.e. it could be painted once. A MutationObserver callback runs before the next paint. */
              try {
                /* querySelectorAll never returns the node it is called on, so an added node that IS a card is judged here */
                if (CONT_ALL && an2[k].matches && an2[k].matches(CONT_ALL)) scanCard(an2[k]);
                scanNode(an2[k]);
              } catch (e) { /* a broken node must not stop the batch */ }
              /* a card that CONTAINS the added node (a title added into a card already in the page) is judged here too; a card
                 inside the added node was just judged by the two calls above */
              var cc = (CONT_ALL && an2[k].closest) ? an2[k].closest(CONT_ALL) : null;
              if (cc && cc !== an2[k] && !an2[k].contains(cc)) syncCard(an2[k]);
            } else { overflow = true; overflowPending = true; }
          } else if (nt !== 8) textish = true;
        }
        for (k = 0; rn2 && k < rn2.length; k++) { var rt = rn2[k].nodeType; if (rt === 1) { remEl = true; if (rn2[k].matches && CONT_ALL && rn2[k].matches(CONT_ALL)) fillDirty = true; } else if (rt !== 8) textish = true; }
        var inCard = !!(tg.closest && CONT_ALL && tg.closest(CONT_ALL));
        if (hadEl) { if (overflow || inCard) { markDirty(tg); if (inCard) syncCard(tg); } continue; }
        /* no element added: a comment-only record, or text/removal in a spot no card judgement reads, cannot change any verdict. A text node replaced inside a card (YT recycling a title) or an element removed stays marked. */
        if (remEl || (textish && (inCard || (CFG.hideMixes && tg.closest && tg.closest(MIXHERO_SEL))))) { markDirty(tg); if (inCard) syncCard(tg); }
      }
    }
    endEmptied();
    var onlyAttr = true;
    for (j = 0; j < muts.length; j++) if (muts[j].type !== "attributes") { onlyAttr = false; break; }
    if (onlyAttr) return;   /* attribute noise (player buttons...) must not start the 120 ms batch */
    if (pending) return;
    pending = true;
    setTimeout(function () {
      pending = false;
      killAutoplay();
      filterComments();
      hideMoreFromYouTube(true);
      checkSearchPage();
      checkEmptyNotice();
      checkWatchPage();
      checkShortsPage();
      if (hl.zero.containers) {   /* the marked nodes only: a full structural pass on every batch re-read every title on the page */
        for (var qt = 0; qt < dirty.length && qt < 50; qt++) { var ct = hlCardAround(dirty[qt]); if (ct && ct._ytfEp !== swEp) scanCard(ct); }
      }
    }, 120);
  }

  function start() {
    sweep();
    mo.observe(document.body || document.documentElement, {
      childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: ['aria-label', 'title', 'href', 'class']
    });
    scheduleSelAudit();
    window.addEventListener(EVENTS.navigateFinish, function () {
      autoplayDone = false; autoplayTries = 0; autoplayStart = 0;
      canaryZero = 0; canarySent = false; canaryCleared = false; canaryAt = 0;   /* a SPA never reloads: every page gets its own canary */
      hlReset();                                                              /* and its own selector-health ledger */
      saDone = false; scheduleSelAudit();                                     /* and its own filter-list audit */
      sweep();
    });
    window.addEventListener(EVENTS.pageDataUpdated, sweep);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start);
  } else {
    start();
  }
  /* showUnavailable() removed YouTube's page, so its SPA router cannot render the video Back goes to: reload it */
  ['popstate', 'hashchange'].forEach(function (ev) {
    window.addEventListener(ev, function () { if (blockedReload) { blockedReload = false; location.reload(); } });
  });
  redirectShorts();
  redirectHomeToSubs();
})();
