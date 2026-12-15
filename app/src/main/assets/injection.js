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
  var rmSince = 0, rmTimer = 0;
  /* DOM selectors come from the filter list (filters.json), substituted here by the proxy. */
  var SEL = __YTF_SELECTORS__;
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

  /* ---------- page type on <html>, so CSS does not depend on YouTube's page-subtype ---------- */
  function ytfPageType(path) {
    if (path === '/' || path === '') return 'home';
    if (path.indexOf('/feed/subscriptions') === 0) return 'subscriptions';
    if (path.indexOf('/feed/explore') === 0 || path.indexOf('/feed/trending') === 0) return 'explore';
    return 'other';
  }
  /* title captured when the path changes: until YouTube updates it, document.title still belongs to the previous page */
  var navTitle = null, lastPath = location.pathname;
  /* the user's own content: Library, History, playlists. A /watch opened from there (or with list=PL/LL/WL) is not blocked by Show-only topics,
     same as the JSON side; Hide keywords and Hide channels still block it. The context sticks across watch -> watch (autoplay, next in playlist)
     and ends at the first page that is neither a watch page nor Library. */
  var LIB_RE = /^\/(feed\/(library|history|playlists|you)|playlist)(?:[\/?#]|$)/;
  var WATCH_RE = /^\/(watch|live\/[\w-]+|v\/[\w-]+)\/?$/;
  var ownCtx = false;
  try { if (document.referrer) ownCtx = LIB_RE.test(new URL(document.referrer).pathname) && WATCH_RE.test(location.pathname); } catch (e) { /* no referrer */ }
  function noteNav() {
    if (location.pathname !== lastPath) {
      var old = lastPath;
      lastPath = location.pathname; navTitle = document.title; clearBlocked();
      if (LIB_RE.test(old)) ownCtx = WATCH_RE.test(lastPath);
      else if (!WATCH_RE.test(lastPath)) ownCtx = false;
    }
  }
  function ownWatch() { return WATCH_RE.test(location.pathname) && (ownCtx || /[?&]list=(PL|LL|WL)/.test(location.search)); }
  function curTitle() { return (navTitle !== null && document.title === navTitle) ? '' : norm(document.title || ''); }
  /* keyword-blocked Short must never flash: with keywords set, every /shorts/ page starts hidden (same CSS as ytf-skipping)
     and is revealed once the overlay title is known and allowed; 2.5 s safety so a page without a title never stays hidden */
  var preHideT = 0;
  function preHideShorts() {
    var on = location.pathname.indexOf('/shorts/') === 0 && !CFG.hideShorts && CFG.keywords && CFG.keywords.length;
    if (!on) { root.classList.remove('ytf-shorts-check'); return; }
    if (root.classList.contains('ytf-shorts-check')) return;
    root.classList.add('ytf-shorts-check');
    clearTimeout(preHideT); preHideT = setTimeout(function () { root.classList.remove('ytf-shorts-check'); }, 2500);
  }
  function ytfSetPage() { swEp++; noteNav(); preHideShorts(); try { redirectShorts(); } catch (e) { /* CFG not ready on the very first call */ } root.setAttribute('data-ytf-page', ytfPageType(location.pathname)); }
  ytfSetPage();
  ['yt-navigate-finish', 'popstate', 'ytf-locchange'].forEach(function (ev) { window.addEventListener(ev, ytfSetPage); });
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
   *   ~word                      -> contains, even when the box matches whole words by default
   *   =word                      -> exact word (word boundaries)
   *   ^start                     -> title/channel starts with
   *   re:pattern                 -> regular expression, run on the normalised text
   *   #@Channel                  -> the lines after it are limited to that channel ("#@" alone: every channel)
   * Mirror of KeywordRule.kt and JsonFilter.Kw.
   */
  var KWO = CFG.kw || {};
  var KW_OPTS = { word: !!KWO.word, regex: KWO.regex !== false, viIy: !!KWO.viIy };
  var MAX_RE_TEXT = 400, MAX_RE_RULES = 50, MAX_RE_PATTERN = 120, MAX_SCOPED = 200;
  /* a group that already quantifies, quantified again: exponential backtracking on a near miss (KeywordRule.isUnsafe) */
  var NESTED_Q = /\([^()]*[*+][^()]*\)\s*[*+]/;
  var BACKREF = /\\[1-9]/;
  function reOk(p) {
    if (!p || p.length > MAX_RE_PATTERN || NESTED_Q.test(p) || BACKREF.test(p)) return false;
    try { new RegExp(p, 'u'); return true; } catch (e) { return false; }
  }
  /* i/y folding: "kỹ" and "kĩ" are the same word. Applied to the keyword and to the text, never to a pattern. */
  function foldIy(s) { return KW_OPTS.viIy ? s.replace(/y/g, 'i') : s; }
  function parseKw(line, scope) {
    /* NFKC so full-width "！" counts as the exclusion marker; split on "!" at line start or after whitespace */
    var parts = jtrim(String(line || '').replace(/\p{M}{17,}/gu, function (m) { return Array.from(m).slice(0, 16).join(''); } /* bound mark runs: NFKC reordering is quadratic */).replace(/[\u2120\u2122]/g, '').normalize('NFKC').replace(/\p{Cf}/gu, '')).split(/(?:^|\s)!/);
    var excl = parts.slice(1).map(function (x) {
      x = jtrim(x); var w = x.charAt(0) === '='; if (w) x = x.slice(1);
      var t = foldIy(norm(x)); return t ? { text: t, word: w } : null;
    }).filter(Boolean);
    var raw = jtrim(parts[0]);
    if (!raw) return null;
    var mode = KW_OPTS.word ? 'word' : 'contains';
    if (raw.indexOf('re:') === 0) {
      var pat = jtrim(raw.slice(3));
      if (!KW_OPTS.regex || !reOk(pat)) return null;
      return { mode: 're', text: pat, re: new RegExp(pat, 'u'), excl: excl, scope: scope || '' };
    }
    if (raw.charAt(0) === '=') { mode = 'word'; raw = raw.slice(1); }
    else if (raw.charAt(0) === '^') { mode = 'starts'; raw = raw.slice(1); }
    else if (raw.charAt(0) === '~') { mode = 'contains'; raw = raw.slice(1); }
    var text = foldIy(norm(raw).trim());
    if (!text) return null;
    return { mode: mode, text: text, excl: excl, scope: scope || '' };
  }
  /* The whole box: "#@Channel" sets the scope of the lines under it. Splits into what the automaton can hold (literal, every channel),
     the scoped literal rules and the regex rules, because the automaton only matches plain substrings. */
  function parseList(lines) {
    var out = { lit: [], scoped: [], re: [], reScoped: [] }, scope = '', reN = 0, scopedN = 0;
    var arr0 = arr(lines);
    for (var i = 0; i < arr0.length; i++) {
      var line = String(arr0[i] || '');
      if (jtrim(line).indexOf('#@') === 0) { scope = foldIy(norm(jtrim(line).slice(2).trim())); continue; }
      var k = parseKw(line, scope);
      if (!k) continue;
      if (k.mode === 're') {
        if (reN >= MAX_RE_RULES) continue;
        reN++;
        (k.scope ? out.reScoped : out.re).push(k);
      } else if (k.scope) {
        if (scopedN >= MAX_SCOPED) continue;
        scopedN++;
        out.scoped.push(k);
      } else out.lit.push(k);
    }
    return out;
  }
  var kwAll = parseList(CFG.keywords);
  var kws = kwAll.lit, kwsScoped = kwAll.scoped, kwRe = kwAll.re, kwReScoped = kwAll.reScoped;
  function chanKw(l) { return arr(l).map(function (x) { return parseKw('=' + jtrim(String(x)).replace(/^[=^]+/, ''), ''); }).filter(Boolean); }
  var hideCh = chanKw(CFG.hideChannels), showAll = parseList(CFG.showKeywords), showKw = showAll.lit, showKwScoped = showAll.scoped,
    showRe = showAll.re.concat(showAll.reScoped), showCh = chanKw(CFG.showChannels);
  var kwCount = kws.length + kwsScoped.length + kwRe.length + kwReScoped.length;
  var topicActive = kwCount > 0 || hideCh.length > 0 || showKw.length > 0 || showKwScoped.length > 0 || showRe.length > 0 || showCh.length > 0;

  /* a scoped rule only judges a card from its channel (whole word, normalised) */
  function inScope(k, channelNorm) { return !k.scope || (!!channelNorm && wordHit(k.scope, channelNorm)); }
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
    if (kw.mode === 're') return hayNorm.length <= MAX_RE_TEXT && kw.re.test(hayNorm);
    if (kw.mode === 'contains') return hayNorm.indexOf(kw.text) !== -1;
    if (kw.mode === 'starts') return hayNorm.startsWith(kw.text); /* indexOf(...) === 0 scanned the whole title on a miss */
    /* exact word: boundaries on non-letter/digit */
    return wordHit(kw.text, hayNorm);
  }
  /* the scoped rules and the regex rules: linear over a bounded list, the automaton cannot hold them */
  function listHit(list, hay, channelNorm) {
    if (!hay || !list.length) return false;
    hay = foldIy(hay); channelNorm = foldIy(channelNorm || '');
    for (var i = 0; i < list.length; i++) { var k = list[i]; if (inScope(k, channelNorm) && kwMatches(k, hay)) return true; }
    return false;
  }
  function kwHits(title, channel) {
    return (title && (anyOf(kws, title) || listHit(kwsScoped, title, channel) || listHit(kwRe, title, channel) || listHit(kwReScoped, title, channel))) ||
      (channel && (anyOf(kws, channel) || listHit(kwsScoped, channel, channel) || listHit(kwRe, channel, channel) || listHit(kwReScoped, channel, channel))) || false;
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
  function buildIdx(list) {
    var next = new Map(), out = [[]], from = [], chs = [], to = [], n = 1, i, j;
    for (i = 0; i < list.length; i++) {
      var t = list[i].text, node = 0;
      for (j = 0; j < t.length; j++) {
        var key = node * 65536 + t.charCodeAt(j), nx = next.get(key);
        if (nx === undefined) { nx = n++; next.set(key, nx); from.push(node); chs.push(t.charCodeAt(j)); to.push(nx); out.push([]); }
        node = nx;
      }
      out[node].push(i);
    }
    var children = new Array(n), fail = new Int32Array(n), dict = new Int32Array(n).fill(-1);
    for (i = 0; i < from.length; i++) (children[from[i]] || (children[from[i]] = [])).push(i);
    var q = [], qi = 0, e;
    (children[0] || []).forEach(function (x) { q.push(to[x]); });
    while (qi < q.length) {
      var u = q[qi++], ce = children[u] || [];
      for (e = 0; e < ce.length; e++) {
        var v = to[ce[e]], c = chs[ce[e]], f = fail[u];
        while (f !== 0 && !next.has(f * 65536 + c)) f = fail[f];
        var g = next.get(f * 65536 + c); g = g === undefined ? 0 : g;
        fail[v] = g === v ? 0 : g;
        q.push(v);
      }
      var fu = fail[u]; dict[u] = out[fu].length ? fu : dict[fu];
    }
    return { n: list.length, next: next, out: out, fail: fail, dict: dict, memo: new Map() };
  }
  function anyOf(list, hayNorm) {
    if (!hayNorm || !list.length) return false;
    if (KW_OPTS.viIy) hayNorm = foldIy(hayNorm);   /* the keywords were folded at parse time; the text is folded here, once */
    var ix = list._ytfIx;
    if (!ix || ix.n !== list.length) { ix = buildIdx(list); list._ytfIx = ix; }
    var hit = ix.memo.get(hayNorm);
    if (hit !== undefined) return hit;
    var res = false, node = 0, i, k, ks, x, kw, st, exMemo = null;
    scan: for (i = 0; i < hayNorm.length; i++) {
      var c = hayNorm.charCodeAt(i);
      while (node !== 0 && !ix.next.has(node * 65536 + c)) node = ix.fail[node];
      var nx = ix.next.get(node * 65536 + c); node = nx === undefined ? 0 : nx;
      x = ix.out[node].length ? node : ix.dict[node];
      while (x > 0) {
        ks = ix.out[x];
        for (k = 0; k < ks.length; k++) {
          kw = list[ks[k]]; st = i + 1 - kw.text.length;
          if (kw.mode === 'starts' && st !== 0) continue;
          if (kw.mode === 'word' && !isWordAt(hayNorm, st, i + 1)) continue;
          ytfStats.verif++;
          /* the exclusions depend on the text only, not on where the hit is: one scan per keyword per text (a keyword hit at every position of a long text rescanned it each time) */
          var ok = exMemo === null ? undefined : exMemo.get(ks[k]);
          if (ok === undefined) { ok = exclOk(kw, hayNorm); if (exMemo === null) exMemo = new Map(); exMemo.set(ks[k], ok); }
          if (ok) { res = true; break scan; }
        }
        x = ix.dict[x];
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
    if (!title && !channel) return false;
    if (kwHits(title, channel) || (channel && anyOf(hideCh, channel))) return true;
    if ((showKw.length || showKwScoped.length || showRe.length || showCh.length) && !noShow && !ownWatch() && !((onChannelPage() && !CFG.showOnChannels) || onLibraryPage())) {
      if ((title && anyOf(showKw, title)) || (channel && anyOf(showKw, channel)) || (channel && anyOf(showCh, channel)) ||
        listHit(showKwScoped, title, channel) || listHit(showKwScoped, channel, channel) || listHit(showRe, title, channel) || listHit(showRe, channel, channel)) return false;
      return true;
    }
    return false;
  }
  /* regex rules with no channel in hand (see anyKw) */
  function reAny(list, hayNorm) {
    if (!hayNorm || !list.length) return false;
    hayNorm = foldIy(hayNorm);
    if (hayNorm.length > MAX_RE_TEXT) return false;
    for (var i = 0; i < list.length; i++) if (kwMatches(list[i], hayNorm)) return true;
    return false;
  }
  /* no channel in hand (a search query, a comment, a Shorts overlay title): only the rules that apply to every channel */
  function anyKw(hayNorm) {
    if (anyOf(kws, hayNorm)) return true;
    if (reAny(kwRe, hayNorm)) return true;
    return false;
  }

  /* ---------- card containers -> title + channel selectors ---------- */
  var CONTAINERS = selList('containers');
  /* Containers the bundled filter list (filters.json) does not name yet, added here so a list without them still hides them (the list is signed, so it is not edited):
     channel home featured video <ytm-channel-featured-video-renderer> (title h3.YtmChannelFeaturedVideoRendererTitle, real capture 2026-12-07) and the search
     album/playlist card <ytm-search-refinement-card-renderer> (title h4.simple-card-title). Their title selectors are added below, because a list without
     the generic h3/h4 entries would otherwise leave these containers with no title to match. */
  var EXTRA_CONT = ['ytm-channel-featured-video-renderer', 'ytm-search-refinement-card-renderer',
    /* defensive, NOT seen in any real capture: ytm-<name> tags of renderers JsonFilter already treats as videos (reelItemRenderer, videoCardRenderer, movieRenderer, gridVideoRenderer) + watch autoplay card */
    'ytm-reel-item-renderer', 'ytm-video-card-renderer', 'ytm-compact-movie-renderer', 'ytm-grid-video-renderer', 'ytm-compact-autoplay-renderer'];
  for (var xc = 0; xc < EXTRA_CONT.length; xc++) if (CONTAINERS.indexOf(EXTRA_CONT[xc]) < 0) CONTAINERS = CONTAINERS.concat([EXTRA_CONT[xc]]);
  var EXTRA_TITLE = ['h3.YtmChannelFeaturedVideoRendererTitle', 'h4.simple-card-title'];
  if (SEL && typeof SEL === 'object') { if (!Array.isArray(SEL.title)) SEL.title = []; for (var xt = 0; xt < EXTRA_TITLE.length; xt++) if (SEL.title.indexOf(EXTRA_TITLE[xt]) < 0) SEL.title.push(EXTRA_TITLE[xt]); }
  /* mobile yt-lockup-view-model (real playlist capture 2026-12-08, 20 of 20): the channel name is the first metadata row's first text, in
     .ytLockupMetadataViewModelMetadata (the list's channel selectors only name the older wiz__metadata / byline classes). Not in filters.json (signed). */
  var EXTRA_CHANNEL = ['.ytLockupMetadataViewModelMetadata .ytContentMetadataViewModelMetadataRow:first-child .ytContentMetadataViewModelMetadataText'];
  if (SEL && typeof SEL === 'object') { if (!Array.isArray(SEL.channel)) SEL.channel = []; for (var xh = 0; xh < EXTRA_CHANNEL.length; xh++) if (SEL.channel.indexOf(EXTRA_CHANNEL[xh]) < 0) SEL.channel.push(EXTRA_CHANNEL[xh]); }
  var TITLE_SEL = selJoin('title');
  var CHANNEL_SEL = selJoin('channel');

  function textOf(el, sel, useAria) {
    var t = el.querySelector ? el.querySelector(sel) : null;
    if (!t) return '';
    var own = norm(t.textContent || '');
    if (!useAria || own) return own;
    /* aria-label only as a fallback for an empty title node. Real desktop capture (2026-12-05): "<title> <duration>", e.g.
       "Python in 100 Seconds 2 minutes, 24 seconds", so the spoken duration is cut off the end (en; vi tiếng/phút/giây verified on a real vi capture 2026-12-05, giờ kept as extra). */
    var a = t.getAttribute('aria-label');
    if (!a && t.querySelector) { var ch = t.querySelector('[aria-label]'); a = ch ? ch.getAttribute('aria-label') : ''; }
    return a ? norm(ariaClean(a)) : '';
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
  function firstItemIsShort(el) {
    var first = el.querySelector(selJoin('shortsLink') + ', a[href*="/watch?v="]');
    if (!first) return null;
    if (first.matches(selJoin('shortsLink'))) return first;
    /* the Shorts marker (data-style=SHORTS overlay) sits INSIDE the first item's own link: that item is the Short even though its href is /watch */
    return first.tagName === 'A' ? first.querySelector(selJoin('shortsLink')) : null;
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
      if (s.querySelector(selJoin('shortsLink')) && !s.querySelector('a[href*="/watch?v="]')) { s.classList.add('ytf-keyword-hidden'); s.setAttribute('data-ytf-secs', '1'); }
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
  function voidMarks(t) {   /* a mutation inside a card voids the mark of it and of every wrapper container above it, before anything is queued */
    if (t && t.nodeType === 3) t = t.parentElement;
    if (!t || !t.closest || !CONT_ALL) return;
    for (var a = t.closest(CONT_ALL); a; a = a.parentElement ? a.parentElement.closest(CONT_ALL) : null) a._ytfEp = 0;
  }
  /* every judgement stamps the card with the current epoch; voidMarks (observer) clears the stamp on any mutation inside it, so a stamp that is still current means: judged, untouched since */
  function scanCard(el) { scanCard0(el); el._ytfEp = swEp; }
  function scanCard0(el) {
    var kwHid = el.getAttribute('data-ytf-kw') === '1';
    /* hidden by something else (shorts, mixes, search notice): leave it. Hidden by a keyword: re-judge, YT recycles cards. */
    var autoHid = el.getAttribute('data-ytf-auto') === '1';
    if (el.classList.contains('ytf-keyword-hidden') && !kwHid && !autoHid) return;
    /* hidden as a Short / playlist / mix by this function: YT recycles the element, so judge it again (it is hidden again below when it still is one) */
    if (autoHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-auto'); }
    if (CFG.hideShorts) {
      /* a card that only CONTAINS a /shorts/ link (a multi-item watch card) stays: hide when the card is a Shorts tag or its first
         video link, in document order, is the Shorts one (the main item) */
      var sl = SHORTS_TAGS.indexOf(el.tagName) !== -1 ? el : firstItemIsShort(el);
      if (sl) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-auto', '1'); el.removeAttribute('data-ytf-kw'); return; }
    }
    /* hidePlaylist: playlist cards in a feed, as the JSON layer removes compactPlaylistRenderer. Library (own playlists) and a watch opened from it stay, same exemption. */
    if (CFG.hidePlaylist || CFG.hideMixes) {
      var lk = listKind(el) || firstItemKind(el) || (isListLockup(el) ? 'playlist' : '');
      if (lk === 'mix' ? CFG.hideMixes : (lk === 'playlist' && CFG.hidePlaylist && !ownCtx && !LIB_RE.test(location.pathname))) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-auto', '1'); el.removeAttribute('data-ytf-kw'); return; }
    }
    if (!topicActive) { if (kwHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-kw'); } return; }
    var title = textOf(el, TITLE_SEL, true);
    if (!title) title = textOf(el, 'h3, h4', true);   /* the title group can be dead too: h3/h4 is the structural title */
    if (!title) title = linkTitle(el);
    var channel = textOf(el, CHANNEL_SEL, false);
    /* a channel card's name is its title: the JSON layer judges it with blocks(name, name), so hideChannels and
       Show-only channels judge the name too (real m-search ytm-compact-channel-renderer; JsonFilter compactChannelRenderer branch) */
    if (!channel && title && CHAN_CARD_TAGS.indexOf(el.tagName) !== -1) channel = title;
    if (cardBlocked(title, channel)) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-kw', '1'); }
    else if (kwHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-kw'); }
  }

  /* a rich section whose cards the filter all hid keeps its header: hide the section too (JSON layer removes an emptied shelf with its title).
     Only sections that have cards; a section hidden by another rule is left; one we hid comes back when a card is visible again. */
  var EMPTIABLE = 'ytm-rich-section-renderer, ytd-rich-section-renderer, grid-shelf-view-model, ytm-reel-shelf-renderer, ytd-reel-shelf-renderer';   /* reel shelf: the Shorts shelf on watch pages; JsonFilter drops reelShelfRenderer whole under hideShorts, so the emptied DOM shelf goes with its cards (real watch-mix-mobile + watch-player-desktop captures) */   /* grid-shelf-view-model: the mobile search Shorts shelf (real m-search capture: header "Latest from <channel>" + 4 Shorts); emptied by hideShorts it left its header alone */
  function scanEmptied(scope) {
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
      if (cards.length && !vis) { sec.classList.add('ytf-keyword-hidden'); sec.setAttribute('data-ytf-sec', '1'); }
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
    var swp = scope === document;   /* only the global sweep skips: a card whose epoch mark is current has had no mutation, navigation or context change since its last judgement */
    for (var i = 0; i < nodes.length; i++) {
      var nd = nodes[i];
      if (swp && nd._ytfEp === swEp) continue;
      scanCard(nd);
    }
    /* the container selectors are dead: judge the cards found by shape instead, one validated element at a time, and only once per
       epoch (a card that nothing touched since its last judgement is not judged again) */
    if (hl.zero.containers) {
      var sc = hlStructuralCards(scope);
      for (var q = 0; q < sc.length; q++) { if (swp && sc[q]._ytfEp === swEp) continue; scanCard(sc[q]); }
    }
    if (CFG.hideMixes) {
      if (scope.nodeType === 1 && scope.tagName === 'YTM-WATCH-CARD-HERO-VIDEO-RENDERER') scanMixHero(scope);
      var hs = scope.querySelectorAll(MIXHERO_SEL);
      for (var h = 0; h < hs.length; h++) scanMixHero(hs[h]);
    }
    scanEmptied(scope);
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
    for (var i = 0; i < list.length && done < 300; i++) {
      var t = list[i];
      if (!t.isConnected) continue;
      if (seen) { if (seen.has(t)) continue; seen.add(t); }
      done++;
      scanNode(t);
      var a = (t.closest && CONT_ALL) ? t.closest(CONT_ALL) : null;
      /* a card filled or recycled inside a wrapper container (rich-item > item > card): the wrappers are rejudged too, as a fresh sweep would, or the inner card is hidden and an empty shell stays */
      if (a) { scanCard(a); for (var pp = a.parentElement; pp; pp = pp.parentElement) if (pp.matches(CONT_ALL)) scanCard(pp); }
      if (CFG.hideMixes && t.closest) { var mh2 = t.closest(MIXHERO_SEL); if (mh2) scanMixHero(mh2); }
    }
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
  var FILL_ID = 'ytf-fill', fillTimer = 0, fillCheck = 0, fillTries = 0, fillCards = -1, fillH = 0, fillTotal = 0, FILL_MAX_TOTAL = 20;
  /* budget: at most FILL_MAX_TOTAL nudges (= continuation requests) per page; a real user scroll/touch refills it */
  ['touchstart', 'wheel', 'keydown'].forEach(function (ev) { window.addEventListener(ev, function () { fillTotal = 0; }, { passive: true }); });
  window.addEventListener('scroll', function (e) { if (e.isTrusted) fillTotal = 0; }, { passive: true });
  function isFeedPage() {
    var p = location.pathname;
    return ytfPageType(p) !== 'other' || p.indexOf('/results') === 0;
  }
  function removeFill() {
    var f = document.getElementById(FILL_ID);
    if (f && f.parentNode) f.parentNode.removeChild(f);
    fillH = 0;
  }
  function ensureFill() {
    fillCheck = 0;
    if (!topicActive || !isFeedPage() || blockedShown || !document.body) { removeFill(); fillTries = 0; return; }
    var ih = window.innerHeight || 0;
    if (!ih) return;
    var cards = 0;
    if (CONT_ALL) { try { cards = document.querySelectorAll(CONT_ALL).length; } catch (e) { /* ignore */ } }
    if (cards !== fillCards) { fillCards = cards; fillTries = 0; }
    /* only when our own filter hid something: an empty or unfiltered page needs no spacer */
    if (!document.querySelector('.ytf-keyword-hidden')) { removeFill(); fillTries = 0; return; }
    var h = (root.scrollHeight || 0) - fillH, need = Math.ceil(ih * 1.5);
    if (h >= need) { removeFill(); fillTries = 0; return; }
    var f = document.getElementById(FILL_ID);
    if (!f) {
      f = document.createElement('div');
      f.id = FILL_ID;
      f.style.cssText = 'display:block;width:100%;pointer-events:none;visibility:hidden;';
    }
    fillH = need - h;
    if (f.style.height !== fillH + 'px') f.style.height = fillH + 'px';
    if (!f.parentNode || f.parentNode !== document.body || document.body.lastElementChild !== f) document.body.appendChild(f);
    if (fillTries < 6 && fillTotal < FILL_MAX_TOTAL && !fillTimer) {
      /* first nudge after new cards arrived goes out quickly (the next request is what we wait for); retries stay slower */
      fillTimer = setTimeout(function () {
        fillTimer = 0; fillTries++; fillTotal++;
        try { window.dispatchEvent(new Event('scroll')); document.dispatchEvent(new Event('scroll')); } catch (e) { /* ignore */ }
        scheduleFill();
      }, fillTries === 0 ? 100 : 350);
    }
    filteringHint(f, cards);
  }
  function scheduleFill(fast) { if (!fillCheck) fillCheck = setTimeout(ensureFill, fast ? 60 : 150); }
  /* light "filtering" line while the filter has hidden every card so far and more are still being fetched */
  /* The spacer is the LAST thing in <body>, below the fold, so the hint cannot sit inside it: it is fixed to the viewport, just above the bottom nav
     (<ytm-pivot-bar-renderer>, measured; 64px when there is none), and never over it. Colour follows the page theme: #aaa on dark (>= 4.5:1 on #0f0f0f), #606060 on light (>= 4.5:1 on #fff). */
  function hintBottom() {
    var ih = window.innerHeight || 0, top = ih - 64;
    try {
      var nb = document.querySelector('ytm-pivot-bar-renderer'), r = nb && nb.getBoundingClientRect();
      if (r && r.height > 0 && r.top > 0 && r.top <= ih) top = r.top;
    } catch (e) { /* ignore */ }
    return Math.max(0, ih - top) + 8;
  }
  function hintColor() {
    var dark = false, known = false, els = [document.body, document.documentElement];
    for (var i = 0; i < els.length && !known; i++) {
      try {
        var m = /rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?/.exec(getComputedStyle(els[i]).backgroundColor || '');
        if (m && (m[4] === undefined || +m[4] > 0)) { known = true; dark = (0.299 * m[1] + 0.587 * m[2] + 0.114 * m[3]) < 128; }
      } catch (e) { /* ignore */ }
    }
    if (!known) { try { dark = !document.documentElement.hasAttribute('light'); } catch (e) { dark = true; } } /* no media-query read: injection.js must not depend on the viewport or media (no-viewport-dependence-test) */
    return dark ? '#aaaaaa' : '#606060';
  }
  function filteringHint(f, cards) {
    var h = f.querySelector('#ytf-filtering');
    if (document.getElementById('ytf-blocked-notice') || document.getElementById(EMPTY_ID)) { if (h) f.removeChild(h); return; }   /* a results-hidden / empty-state notice is up: no fetching hint with it (overlap-UX) */
    /* a recycled card can lose the hidden class a frame before the observer re-hides it; its data-ytf mark is still on it, so it is not visible content (counting it blinked the hint off/on when a continuation landed) */
    var marked = 0;
    try { marked = document.querySelectorAll('[data-ytf-kw="1"]:not(.ytf-keyword-hidden), [data-ytf-auto="1"]:not(.ytf-keyword-hidden)').length; } catch (e) { /* ignore */ }
    var visible = cards - document.querySelectorAll('.ytf-keyword-hidden').length - marked;
    if (visible > 0 || fillTotal >= FILL_MAX_TOTAL || fillTries >= 6) { if (h) f.removeChild(h); return; }
    if (h) { h.style.bottom = hintBottom() + 'px'; h.style.color = hintColor(); return; }
    h = document.createElement('div');
    h.id = 'ytf-filtering';
    h.setAttribute('role', 'status');
    h.style.cssText = 'visibility:visible;position:fixed;left:0;right:0;bottom:' + hintBottom() + 'px;z-index:2147483647;pointer-events:none;padding:8px 24px;text-align:center;font:14px Roboto,Arial,sans-serif;color:' + hintColor() + ';';
    h.textContent = isVi() ? 'Đang lọc…' : 'Filtering…';
    f.appendChild(h);
  }

  /* ---------- search page: blocked word in the query blocks results ---------- */
  /* empty state shown when the filter leaves nothing on a search page */
  /* In-page text follows the YouTube page language. Any of these says Vietnamese: <html lang> (read when the text is built; it can
     be set after this script starts), an hl=vi in the URL (remembered: an in-page navigation drops it), or hl=vi in the PREF cookie. */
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
  function blockedCauseText(cause, vi) {
    if (cause === 'topic') return vi ? 'Bị chặn bởi bộ lọc chủ đề YTFocus' : 'Blocked by the YTFocus topic filter';
    if (cause === 'both') return vi ? 'Bị chặn bởi bộ lọc YTFocus' : 'Blocked by the YTFocus filters';
    return vi ? 'Bị chặn bởi bộ lọc từ khóa YTFocus' : 'Blocked by the YTFocus keyword filter';
  }
  function docCause() {
    try {
      if (location.pathname + location.search !== DOC_URL) return '';
      return (window.ytInitialData && window.ytInitialData.ytfRemovedCause) || '';
    } catch (e) { return ''; }
  }

  function blockedNotice(cause) {
    var n = document.getElementById('ytf-blocked-notice');
    var vi = isVi();
    if (n) {   /* the node stays (a role=status re-insert is re-announced): only the line under the title follows the cause */
      var why = document.getElementById('ytf-blocked-why');
      if (why) why.textContent = blockedCauseText(cause, vi);
      return n;
    }
    n = document.createElement('div');
    n.id = 'ytf-blocked-notice'; n.setAttribute('role', 'status');
    n.style.cssText = 'display:flex;flex-direction:column;align-items:center;justify-content:center;padding:64px 24px;text-align:center;font-family:Roboto,Arial,sans-serif;background:#fff;';
    var icon = document.createElement('div');
    icon.innerHTML = '<svg xmlns="http://www.w3.org/2000/svg" width="72" height="72" viewBox="0 0 24 24"><path fill="#909090" d="M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z"/><path fill="#909090" opacity=".45" d="M9 8l7 4-7 4V8z"/><path stroke="#fff" stroke-width="1.4" d="M4 20L20 4"/></svg>';
    var h = document.createElement('div');
    h.style.cssText = 'margin-top:20px;font-size:16px;font-weight:500;color:#0f0f0f;';
    h.textContent = vi ? 'Kết quả đã bị ẩn' : 'Results hidden';
    var s = document.createElement('div');
    s.id = 'ytf-blocked-why';
    s.style.cssText = 'margin-top:6px;font-size:13px;color:#606060;';
    s.textContent = blockedCauseText(cause, vi);
    n.appendChild(icon); n.appendChild(h); n.appendChild(s);
    return n;
  }

  function checkSearchPage() {
    var old = document.getElementById('ytf-blocked-notice');
    var rm = docRemoved();
    if (kwCount === 0 && !rm) { if (old) old.parentNode.removeChild(old); return; }
    if (location.pathname.indexOf('/results') !== 0) { if (old) old.parentNode.removeChild(old); return; }
    var q = '';
    try { q = new URLSearchParams(location.search).get('search_query') || ''; } catch (e) {}
    var results = document.querySelector(selJoin('searchResults'));
    var queryBlocked = q && anyKw(norm(q));
    if (queryBlocked && results) {
      results.classList.add('ytf-keyword-hidden');
      results.setAttribute('data-ytf-qb', '1');   /* marked: YT may reuse this container for the next in-page search */
    } else {   /* the query is clean now: give back what the blocked query hid */
      var qb = document.querySelectorAll('[data-ytf-qb="1"]');
      for (var qi = 0; qi < qb.length; qi++) { qb[qi].classList.remove('ytf-keyword-hidden'); qb[qi].removeAttribute('data-ytf-qb'); }
    }
    /* show the empty state when the filter left nothing visible */
    var cards = document.querySelectorAll(selJoin('searchCards'));
    var anyVisible = false;
    for (var i = 0; i < cards.length; i++) {
      if (!cards[i].classList.contains('ytf-keyword-hidden')) { anyVisible = true; break; }
    }
    /* the Kotlin layer cut the results out of the data before the page drew them: no card in the DOM, so the test above cannot see it. Only after 3 s of emptiness. */
    var rmEmpty = false;
    if (rm && !anyVisible) {
      if (!rmSince) rmSince = Date.now();
      if (Date.now() - rmSince >= 3000) rmEmpty = true;
      else if (!rmTimer) rmTimer = setTimeout(function () { rmTimer = 0; checkSearchPage(); }, 3100 - (Date.now() - rmSince));
    } else rmSince = 0;
    var needNotice = (queryBlocked && results && results.classList.contains('ytf-keyword-hidden')) ||
      (cards.length > 0 && !anyVisible) || rmEmpty;
    /* the query and the DOM path are keyword work; the data path knows which filter dropped the cards.
       A blocked query can ALSO have been emptied by a Show-only topic: the data says so, and then the page must
       name both filters instead of blaming the keyword alone (rig 2026-12-10: keywords=piano, topic Programming). */
    var dc = docCause();
    var cause = queryBlocked ? (dc === 'topic' || dc === 'both' ? 'both' : 'kw') : (dc || 'kw');
    var show = false;
    if (needNotice && results && results.parentNode) {
      show = true;
      /* already up in place: keep the node. Re-inserting a role=status element makes TalkBack announce it again */
      if (!old || old.previousSibling !== results) results.parentNode.insertBefore(blockedNotice(cause), results.nextSibling);
    } else if (rmEmpty && !results) {
      var sp = document.querySelector('ytm-search');
      if (sp) { show = true; if (!old || old.parentNode !== sp) sp.appendChild(blockedNotice(cause)); }
    }
    if (!show && old) old.parentNode.removeChild(old);
    if (document.getElementById('ytf-blocked-notice')) {   /* notice just went up: drop the "Filtering..." hint at once, do not wait for the fill loop (overlap-UX) */
      var fh = document.getElementById('ytf-filtering');
      if (fh && fh.parentNode) fh.parentNode.removeChild(fh);
    }
  }

  /* ---------- one-line empty state: Watch related and Home/Subs feeds the filter emptied ----------
     Shown only after >= 3 s of continuous emptiness (page may still be loading) and never where the section is hidden on purpose
     (hideRecommended / hideHome / hideSubscriptions) or where YouTube itself serves no cards. Removed as soon as a card is visible. */
  var EMPTY_ID = 'ytf-empty-notice', emptySince = 0, emptyTimer = 0;
  function emptyNotice() {
    var n = document.getElementById(EMPTY_ID);
    if (n) return n;
    n = document.createElement('div');
    n.id = EMPTY_ID;
    n.style.cssText = 'display:block;padding:24px 16px;text-align:center;font-family:Roboto,Arial,sans-serif;font-size:13px;color:#606060;';
    n.textContent = isVi() ? '\u0110\u00e3 \u1ea9n b\u1edfi b\u1ed9 l\u1ecdc YTFocus' : 'Hidden by YTFocus filter';
    return n;
  }
  function emptyBox() {
    var p = location.pathname, box = null, watch = false;
    if (p.indexOf('/watch') === 0) {
      if (root.classList.contains('ytf-hide-recommended') || !document.querySelector('ytm-slim-video-metadata-section-renderer')) return null;
      box = document.querySelector('ytm-single-column-watch-next-results-renderer [section-identifier="related-items"]');
      watch = true;
    } else {
      var t = ytfPageType(p);
      if (t === 'home') {
        if (root.classList.contains('ytf-hide-home')) return null;
        box = document.querySelector('ytm-browse ytm-rich-grid-renderer');
      } else if (t === 'subscriptions') {
        if (root.classList.contains('ytf-hide-subscriptions')) return null;
        box = document.querySelector('ytm-browse ytm-section-list-renderer') || document.querySelector('ytm-browse ytm-rich-grid-renderer');
      }
    }
    return box ? { box: box, watch: watch } : null;
  }
  function checkEmptyNotice() {
    var old = document.getElementById(EMPTY_ID);
    var tgt = (topicActive && CONT_ALL && !blockedShown) ? emptyBox() : null;
    var empty = false;
    if (tgt) {
      var cards = [];
      try { cards = tgt.box.querySelectorAll(CONT_ALL); } catch (e) { /* ignore */ }
      var vis = 0;
      for (var i = 0; i < cards.length; i++) if (!cards[i].classList.contains('ytf-keyword-hidden')) { vis++; break; }
      if (cards.length > 0) empty = vis === 0;
      else {
        if (tgt.watch) { var ll = tgt.box.querySelector('lazy-list'); empty = !!ll && ll.children.length === 0; }
        if (!empty && docRemoved()) empty = true;   /* no card drawn because the data layer cut them all */
      }
    }
    if (!empty) {
      emptySince = 0;
      if (old && old.parentNode) old.parentNode.removeChild(old);
      return;
    }
    if (!emptySince) emptySince = Date.now();
    if (Date.now() - emptySince < 3000) {
      if (!emptyTimer) emptyTimer = setTimeout(function () { emptyTimer = 0; checkEmptyNotice(); }, 3100 - (Date.now() - emptySince));
      return;
    }
    if (!old && tgt.box.parentNode) {
      tgt.box.parentNode.insertBefore(emptyNotice(), tgt.box.nextSibling);
      var fh = document.getElementById('ytf-filtering');   /* notice just went up: drop the "Filtering..." hint at once (overlap-UX) */
      if (fh && fh.parentNode) fh.parentNode.removeChild(fh);
    }
  }

  /* ---------- blocked video: YouTube's own "Video unavailable" look ---------- */
  var blockedShown = false;
  function showUnavailable() {
    blockedShown = true;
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
    root.classList.add('ytf-blocked');
    var oldw = document.getElementById('ytf-unavailable'); if (oldw) return;
    var wrap = document.createElement('div');
    wrap.id = 'ytf-unavailable'; wrap.setAttribute('role', 'status');
    wrap.style.cssText = 'position:fixed;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;background:#fff;font-family:Roboto,Arial,sans-serif;text-align:center;padding:24px;';
    var icon = document.createElement('div');
    icon.innerHTML = '<svg xmlns="http://www.w3.org/2000/svg" width="72" height="72" viewBox="0 0 24 24"><path fill="#909090" d="M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z"/><path fill="#909090" opacity=".45" d="M9 8l7 4-7 4V8z"/><path stroke="#fff" stroke-width="1.4" d="M4 20L20 4"/></svg>';
    var h1 = document.createElement('h1');
    h1.style.cssText = 'margin:24px 0 8px;font-size:20px;font-weight:500;color:#0f0f0f;';
    h1.textContent = vi ? 'Video không khả dụng' : 'Video unavailable';
    var sub = document.createElement('p');
    sub.style.cssText = 'margin:0;font-size:14px;color:#606060;';
    sub.textContent = vi ? 'Video này không còn tồn tại nữa' : "This video isn't available anymore";
    wrap.appendChild(icon); wrap.appendChild(h1); wrap.appendChild(sub);
    body.appendChild(wrap);
  }

  function clearBlocked() {
    root.classList.remove('ytf-blocked');
    var w = document.getElementById('ytf-unavailable'); if (w && w.parentNode) w.parentNode.removeChild(w);
  }

  function checkWatchPage() {
    if (!topicActive) return false;
    if (!/^\/(watch|live\/[\w-]+|v\/[\w-]+)\/?$/.test(location.pathname)) return false; /* /live/ID and /v/ID serve the same watch page in place */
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
    /* topics (Hide channel, Show-only) block a direct link the same way they empty the feed */
    var tl = title.replace(/\s*-\s*youtube\s*$/, '');
    if ((title && anyKw(title)) || (channel && anyKw(channel)) || (tl && tl !== 'youtube' && channel && cardBlocked(tl, channel, ownWatch()))) {
      showUnavailable();
      return true;
    }
    return false;
  }

  /* opened short that is keyword-blocked: same unavailable look (feed-level removal
     happens in the proxy's JSON filter, so the feed itself stays seamless) */
  var SHORTS_TITLE_DEFAULT = ['yt-shorts-video-title-view-model h1', 'h1.ytShortsVideoTitleViewModelShortsVideoTitle'];
  function checkShortsPage() {
    if (kwCount === 0) return false;
    if (location.pathname.indexOf('/shorts/') !== 0) return false;
    var title = curTitle();
    /* real mobile capture 2026-12-05: the short's title lives in yt-shorts-video-title-view-model > h1 (text + aria-label), document.title is often just "YouTube" */
    var st = selList('shortsTitle'); if (!st.length) st = SHORTS_TITLE_DEFAULT;
    var overlayTitle = textOf(document.body || document, st.join(','), true);
    var channel = textOf(document.body || document, selJoin('shortsChannel'), false);
    if ((title && anyKw(title)) || (overlayTitle && anyKw(overlayTitle)) || (channel && anyKw(channel))) {
      skipBlockedShort();
      return true;
    }
    if (skipState.path && skipState.path !== location.pathname) {
      document.documentElement.classList.remove('ytf-skipping');
      skipState = { path: '', t: 0, fell: false };
    }
    if (overlayTitle) root.classList.remove('ytf-shorts-check');
    return false;
  }
  /* A blocked Short is skipped like a Short that is not there: hide the player, press the
     reel's own "next" button, and un-hide once the next (allowed) Short is showing. No
     "unavailable" page when a next button exists. If nothing moved after ~1 s (last Short),
     go back, or show the unavailable page when there is nowhere to go. */
  var skipState = { path: '', t: 0, fell: false };
  function findNextReelButton() {
    var bs = document.querySelectorAll('button[aria-label]');
    for (var i = 0; i < bs.length; i++) {
      var a = bs[i].getAttribute('aria-label') || '';
      if (/^(next video|next short|video ti\u1ebfp theo)$/i.test(a.trim())) return bs[i];
    }
    return null;
  }
  function skipBlockedShort() {
    var p = location.pathname;
    if (skipState.path === p) {
      if (!skipState.fell && Date.now() - skipState.t > 1000) {
        skipState.fell = true;
        if (history.length > 1) history.back(); else showUnavailable();
      }
      return;
    }
    var btn = findNextReelButton();
    if (!btn) {
      /* the reel's Next button appears about 1 s after load: wait for it (player kept hidden) before falling back to the unavailable page */
      if (skipState.waitPath !== p) skipState.waitPath = p, skipState.waitT = Date.now();
      document.documentElement.classList.add('ytf-skipping');
      if (Date.now() - skipState.waitT < 1500) { setTimeout(checkShortsPage, 150); return; }
      showUnavailable(); return;
    }
    skipState = { path: p, t: Date.now(), fell: false };
    document.documentElement.classList.add('ytf-skipping');
    btn.click();
    setTimeout(checkShortsPage, 1100);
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

  /* ---------- comments keyword filter (optional, default off) ---------- */
  function filterComments() {
    if (!CFG.filterComments || kwCount === 0) return;
    var cs = document.querySelectorAll(selJoin('comments'));
    for (var i = 0; i < cs.length; i++) {
      if (cs[i].classList.contains('ytf-keyword-hidden')) continue;
      /* the comment's own text: not the author, not the replies inside the thread */
      var tn = cs[i].querySelector('#content-text, .comment-text');
      var txt = norm((tn || cs[i]).textContent || '');
      if (anyKw(txt)) cs[i].classList.add('ytf-keyword-hidden');
    }
  }

  /* ---------- disable autoplay ---------- */
  /* A click before YouTube has attached its handler does nothing, so "clicked" is not "done": retry (bounded, spaced)
     until the switch is gone from the checked selector; only then stop, so a user who turns it back on is left alone. */
  var autoplayDone = false, autoplayTries = 0, autoplayLast = 0;
  function killAutoplay() {
    if (!CFG.disableAutoplay || autoplayDone) return;
    var btn = document.querySelector(selJoin('autonav'));
    if (!btn) { if (autoplayTries > 0) autoplayDone = true; return; }
    var now = Date.now();
    if (autoplayTries >= 5 || now - autoplayLast < 800) return;
    autoplayLast = now; autoplayTries++;
    btn.click();
  }

  /* ---------- hide "More from YouTube" guide section (desktop) ---------- */
  function hideMoreFromYouTube() {
    if (!CFG.hideMoreFromYouTube) return;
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
    var n = 0, links = 0;
    try { n = document.querySelectorAll(CONT_ALL).length; } catch (e) { return; }
    if (n > 0) {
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
  function hlStructuralCards(scope) {
    var out = [];
    if (!hl.zero.containers || !scope || !scope.querySelectorAll) return out;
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
        if (hl.zero[k]) { delete hl.zero[k]; hlSend(k, n, 0, dp, ''); }   /* the markup came back, or the report was a false alarm */
        continue;
      }
      if (!hlNeed(k, cnt)) { delete hl.zero[k]; continue; }
      hl.zero[k] = (hl.zero[k] || 0) + 1;
      if (hl.zero[k] < HL_ZERO) continue;
      var chosen = 0;
      if (k === 'containers') chosen = hlStructuralCards(document).length;      /* found by shape, not by tag */
      else if (HL_ADOPT.indexOf(k) >= 0) { chosen = hlFbCount(k); if (chosen > 0) hlAdopt(k); }
      var sample = '';
      if (chosen === 0 && !hl.sample && hlWatchLinks() >= 6) { sample = hlSample(); if (sample) hl.sample = 1; }
      hlSend(k, n, chosen, dp, sample);
    }
  }

  function sweep() {
    try { var tr = mo.takeRecords(); if (tr.length) onMut(tr); } catch (e) { /* observer not created yet */ }
    redirectShorts();
    redirectHomeToSubs();
    hideInaptShelves();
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
    fillTries = 0; scheduleFill();
  }

  /* ---------- observe (YouTube is a SPA: content streams in) ---------- */
  var pending = false;
  var mo = new MutationObserver(onMut);
  function onMut(muts) {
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
          else if (tg && tg.closest && CONT_ALL && tg.closest(CONT_ALL)) markDirty(tg);
          continue;
        }
        if (m.type === "characterData" && tg) tg = tg.parentElement; /* recycled card: YT rewrites the title text node in place */
        if (!tg || tg.nodeType !== 1) continue;
        var an2 = m.addedNodes, rn2 = m.removedNodes, hadEl = false, remEl = false, textish = m.type === "characterData";
        for (k = 0; an2 && k < an2.length; k++) {
          var nt = an2[k].nodeType;
          if (nt === 1) {
            hadEl = true;
            if (marks < 300) { marks++; markDirty(an2[k]); } else overflow = true;   /* each added element is judged itself (scanNode covers its subtree), the batch size no longer decides; past 300 in one callback the parent is marked once */
          } else if (nt !== 8) textish = true;
        }
        for (k = 0; rn2 && k < rn2.length; k++) { var rt = rn2[k].nodeType; if (rt === 1) remEl = true; else if (rt !== 8) textish = true; }
        var inCard = !!(tg.closest && CONT_ALL && tg.closest(CONT_ALL));
        if (hadEl) { if (overflow || inCard) markDirty(tg); continue; }
        /* no element added: a comment-only record, or text/removal in a spot no card judgement reads, cannot change any verdict. A text node replaced inside a card (YT recycling a title) or an element removed stays marked. */
        if (remEl || (textish && (inCard || (CFG.hideMixes && tg.closest && tg.closest(MIXHERO_SEL))))) markDirty(tg);
      }
    }
    var onlyAttr = true;
    for (j = 0; j < muts.length; j++) if (muts[j].type !== "attributes") { onlyAttr = false; break; }
    if (onlyAttr) return;   /* attribute noise (player buttons...) must not start the 120 ms batch */
    if (pending) return;
    pending = true;
    setTimeout(function () {
      pending = false;
      killAutoplay();
      filterComments();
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
    window.addEventListener('yt-navigate-finish', function () {
      autoplayDone = false; autoplayTries = 0;
      canaryZero = 0; canarySent = false; canaryCleared = false; canaryAt = 0;   /* a SPA never reloads: every page gets its own canary */
      hlReset();                                                              /* and its own selector-health ledger */
      sweep();
    });
    window.addEventListener('yt-page-data-updated', sweep);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start);
  } else {
    start();
  }
  /* showUnavailable() removed YouTube's page, so its SPA router cannot render the video Back goes to: reload it */
  ['popstate', 'hashchange'].forEach(function (ev) {
    window.addEventListener(ev, function () { if (blockedShown) { blockedShown = false; location.reload(); } });
  });
  redirectShorts();
  redirectHomeToSubs();
})();
