



(function () {
  'use strict';
  

  try { var me = document.currentScript; if (me && me.id === 'ytf-js') { if (me.firstChild) me.firstChild.data = ''; me.textContent = ''; if (me.parentNode) me.parentNode.removeChild(me); } } catch (_) {}
  var CFG = __YTF_CONFIG__;
  

  var DOC_URL = location.pathname + location.search;
  function docRemoved() {
    try {
      if (location.pathname + location.search !== DOC_URL) return 0;
      var n = window.ytInitialData && window.ytInitialData.ytfRemoved;
      return n > 0 ? +n : 0;
    } catch (e) { return 0; }
  }
  
  var SEL = __YTF_SELECTORS__;
  


  var EVENTS = { navigateFinish: 'yt-navigate-finish', pageDataUpdated: 'yt-page-data-updated', navigationStart: 'yt-navigation-start' };
  (function () {
    var e = (SEL && typeof SEL === 'object' && SEL.events && typeof SEL.events === 'object') ? SEL.events : null;
    if (!e) return;
    for (var k in EVENTS) if (Object.prototype.hasOwnProperty.call(EVENTS, k) && typeof e[k] === 'string' && e[k]) EVENTS[k] = e[k];
  })();
  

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
  
  function selJoin(k) {
    var l = selList(k);
    
    if (hl && hl.adopted && hl.adopted[k] && typeof HL_FB !== 'undefined' && HL_FB[k]) l = l.concat([HL_FB[k]]);
    var j = l.filter(Boolean).join(',');
    return j === '' ? ':not(*)' : j;
  }
  


  var COMMENT_TEXT = (function () { var s = selJoin('commentText'); return s === ':not(*)' ? '#content-text, .comment-text' : s; })();
  if (!CFG || typeof CFG !== 'object') return;
  
  try { var DONE = Symbol.for('ytf.injected'); if (window[DONE]) return; Object.defineProperty(window, DONE, { value: true }); } catch (_) {}

  var root = document.documentElement;
  var pageLang = (root.lang || '').toLowerCase();

  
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
    
    if (k === 'hideSubscriptions' && CFG.redirectHomeToSubs) continue;
    if (CFG[k]) root.classList.add(FLAGS[k]);
  }

  

  function markMixPage() {
    var mix = /[?&]list=RD/.test(location.search || '');
    if (mix) root.classList.add('ytf-mix-page'); else root.classList.remove('ytf-mix-page');
  }
  markMixPage();

  
  function ytfPageType(path) {
    if (path === '/' || path === '') return 'home';
    if (path.indexOf('/feed/subscriptions') === 0) return 'subscriptions';
    if (path.indexOf('/feed/explore') === 0 || path.indexOf('/feed/trending') === 0) return 'explore';
    return 'other';
  }
  
  var navTitle = null, lastPath = location.pathname;
  



  var prevPathTitle = '', lastSettledTitle = '';
  


  var LIB_RE = /^\/(feed\/(library|history|playlists|you)|playlist)(?:[\/?#]|$)/;
  

  var WATCH_RE = /^\/(watch|embed\/[\w-]+|live\/[\w-]+|v\/[\w-]+)\/?$/;
  var ownCtx = false;
  try { if (document.referrer) ownCtx = LIB_RE.test(new URL(document.referrer).pathname) && WATCH_RE.test(location.pathname); } catch (e) {  }
  function noteNav() {
    if (location.pathname !== lastPath) {
      var old = lastPath;
      prevPathTitle = lastSettledTitle;
      lastPath = location.pathname; navTitle = document.title; clearBlocked(); resetSkipState();   
      if (LIB_RE.test(old)) ownCtx = WATCH_RE.test(lastPath);
      else if (!WATCH_RE.test(lastPath)) ownCtx = false;
    }
  }
  /* same idea: the two regexes depend on the URL only, so cache them; ownCtx can change without a navigation and stays live */
  var owAt = null, owWatch = false, owList = false;
  function ownWatch() {
    var k = location.pathname + location.search;
    if (k !== owAt) { owAt = k; owWatch = WATCH_RE.test(location.pathname); owList = /[?&]list=(PL|LL|WL)/.test(location.search); }
    return owWatch && (ownCtx || owList);
  }
  function normTitle(t) { return norm(String(t || '').replace(/\s*-\s*YouTube$/, '')); }
  function curTitle() {
    var t = normTitle(document.title);
    if (!t || t === 'youtube' || t === 'm.youtube.com') return '';   
    if (prevPathTitle && t === prevPathTitle) return '';             
    return t;
  }
  

  var preHideT = 0;
  function preHideShorts() {
    
    var on = location.pathname.indexOf('/shorts/') === 0 && !CFG.hideShorts && (kws ? kws.n : (CFG.keywords ? CFG.keywords.length : 0)) > 0;
    if (!on) { root.classList.remove('ytf-shorts-check'); return; }
    if (root.classList.contains('ytf-shorts-check')) return;
    root.classList.add('ytf-shorts-check');
    clearTimeout(preHideT); preHideT = setTimeout(function () { root.classList.remove('ytf-shorts-check'); }, 2500);
  }
  function ytfSetPage() { swEp++; noteNav(); preHideShorts(); try { redirectShorts(); } catch (e) {  } root.setAttribute('data-ytf-page', ytfPageType(location.pathname)); }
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

  
  function norm(s) {
    
    return jtrim(foldMarks(foldMarks(String(s || '').replace(/\p{Cf}+/gu, '').replace(/[\u2120\u2122]/g, '') /* trade mark signs: NFKD would turn them into letters (Blender(tm) = blendertm) */) /* pre-pass: bounds mark runs before NFKD */
      .normalize('NFKD')) 
      .normalize('NFC')
      .replace(/[đĐðÐ]/g, 'd')
      .toLowerCase()
      .replace(/\u00DF/g, 'ss') 
      .replace(/\u03C2/g, '\u03C3')
      .replace(/\u0131/g, 'i') 
      .replace(/[\u2018\u2019\u201B\u2032]/g, "'") 
      .replace(/[\u201C\u201D\u201F]/g, '"')
      .replace(/\s+/g, ' '));
  }

  /* The exact form: the same text with the accents KEPT, so a keyword that carries an accent of its own can be compared
     against it while an unaccented keyword keeps using norm(). Owner's rule, 2026-12-17: an accented keyword matches its
     own accents only; an unaccented one folds every variant.
     Two things happen here that norm() does not do:
       - the tone of oa / oe / uy is moved to the second vowel, for every tone, so "hoà"/"hòa", "khoẻ"/"khỏe",
         "thuỷ"/"thủy" are the same word (the same decision, same day);
       - U+FE0E / U+FE0F are dropped: they choose how a character is DRAWN, not what it is, so "❤" and "❤️" are the same
         heart. They are dropped here and, in a later commit, in norm() as well - the two forms of one text must never
         disagree about which characters they are looking at. */
  var TONE_MARKS = '[\u0300\u0301\u0309\u0303\u0323]';
  var TONE_OA = new RegExp('([oO])(' + TONE_MARKS + ')([aAeEyY])', 'g');
  var TONE_UY = new RegExp('([uU])(' + TONE_MARKS + ')([yY])', 'g');
  var D_STROKE = /[\u0111\u0110]/;
  /* Bounds a mark run at 16 without folding it: NFKC canonical reordering is quadratic on a long run, and a mark with no
     letter to sit on is not an accent at all. */
  function capMarks(s) {
    return s.replace(/(\P{M})(\p{M}+)|^\p{M}+/gu, function (m, b, ms) {
      if (b === undefined) return '';
      return ms.length > 16 ? b + Array.from(ms).slice(0, 16).join('') : m;
    });
  }
  function tonePos(t) {
    return t.normalize('NFD')
      .replace(TONE_OA, '$1$3$2')
      .replace(TONE_UY, '$1$3$2')
      .normalize('NFC');
  }
  function normExact(s) {
    return jtrim(tonePos(capMarks(String(s || '').replace(/\p{Cf}+/gu, '').replace(/[\u2120\u2122]/g, '').replace(/[\uFE0E\uFE0F]/g, ''))
      .normalize('NFKC')
      .toLowerCase()
      .replace(/\u00DF/g, 'ss')
      .replace(/\u03C2/g, '\u03C3')
      .replace(/\u0131/g, 'i')
      .replace(/[\u2018\u2019\u201B\u2032]/g, "'")
      .replace(/[\u201C\u201D\u201F]/g, '"')
      .replace(/\s+/g, ' ')));
  }
  /* Does the text carry an accent of its own: a combining mark after a base, or a d-stroke. */
  function accented(s) { var t = String(s || ''); return /\p{M}/u.test(t.normalize('NFD')) || D_STROKE.test(t); }
  function exactOf(raw, foldAll) { return !foldAll && accented(raw) ? 1 : 0; }
  function formOf(raw, foldAll) { return exactOf(raw, foldAll) ? normExact(raw) : norm(raw); }

  
  var WSC = /[\s\u001C-\u001F]/;
  function jtrim(s) { var i = 0, j = s.length; while (i < j && WSC.test(s.charAt(i))) i++; while (j > i && WSC.test(s.charAt(j - 1))) j--; return s.slice(i, j); }

  


  var KEEP_BASE_RE = /(?![\p{Script=Latin}\p{Script=Greek}\p{Script=Cyrillic}])\p{L}/u;
  function foldMarks(s) {
    
    if (!KEEP_BASE_RE.test(s)) return s.replace(/\p{M}+/gu, '');
    return s.replace(/(\P{M})(\p{M}+)|^\p{M}+/gu, function (m, b, ms) {
      if (b === undefined) return '';
      if (!KEEP_BASE_RE.test(b)) return b;
      return ms.length > 16 ? b + Array.from(ms).slice(0, 16).join('') : m;
    });
  }

  




  function parseKw(line, foldAll) {
    foldAll = foldAll === true;   /* a channel list folds everything, whatever accents it carries */
    
    var parts = jtrim(String(line || '').replace(/\p{M}{17,}/gu, function (m) { return Array.from(m).slice(0, 16).join(''); } ).replace(/[\u2120\u2122]/g, '').normalize('NFKC').replace(/\p{Cf}/gu, '')).split(/(?:^|\s)!/);
    var excl = parts.slice(1).map(function (x) {
      x = jtrim(x); var w = x.charAt(0) === '='; if (w) x = x.slice(1);
      var t = norm(x); return t ? { text: t, word: w, textE: normExact(x), ex: exactOf(x, foldAll) } : null;
    }).filter(Boolean);
    var raw = jtrim(parts[0]);
    if (!raw) return null;
    var mode = 'contains';
    if (raw.charAt(0) === '=') { mode = 'word'; raw = raw.slice(1); }
    else if (raw.charAt(0) === '^') { mode = 'starts'; raw = raw.slice(1); }
    var text = norm(raw).trim();
    if (!text) return null;
    return { mode: mode, text: text, textE: normExact(raw).trim(), ex: exactOf(raw, foldAll), excl: excl };
  }
  function chanLine(x) { return '=' + jtrim(String(x)).replace(/^[=^]+/, ''); }
  function chanKw(l) { return arr(l).map(function (x) { return parseKw(chanLine(x)); }).filter(Boolean); }
  


  

  /* The same rule as parseKw(), segment by segment: trim, strip a leading "=", normalise. Without the trim a line
     written "lofi != lofi girl" kept the space in the exclusion (" lofi girl"), wordHit() never matched it and the
     exclusion was silently dead on the canonical path while the same line worked on the other one. Canonical lines
     arrive already normalised, so norm() here is idempotent. */
  function canonicalRule(line, mode, txt, exTxt, exStart, exCnt, exWord, txtE, exTxtE, exEx, foldAll) {
    var s = String(line), seg = s.split(' !'), head = jtrim(seg[0]), m = 0, j, e, w, start;
    if (head.charAt(0) === '=') { m = 1; head = head.slice(1); }
    else if (head.charAt(0) === '^') { m = 2; head = head.slice(1); }
    var headRaw = jtrim(head);
    head = norm(headRaw).trim();
    if (!head) return;
    mode.push(m); txt.push(head); txtE.push(normExact(headRaw).trim());
    start = exTxt.length;
    for (j = 1; j < seg.length; j++) {
      e = jtrim(seg[j]); w = e.charAt(0) === '='; if (w) e = jtrim(e.slice(1));
      if (!e) continue;
      exTxt.push(norm(e)); exWord.push(w ? 1 : 0);
      exTxtE.push(normExact(e)); exEx.push(exactOf(e, foldAll === true));
    }
    exStart.push(start); exCnt.push(exTxt.length - start);
  }
  function packRules(lines, chan, packed) {
    if (packed) {
      var pm = [], pt = [], pe = [], ps = [], pc = [], pw = [], ptE = [], peE = [], px = [];
      for (var q = 0; q < lines.length; q++) canonicalRule(lines[q], pm, pt, pe, ps, pc, pw, ptE, peE, px, !!chan);
      return { n: pt.length, txt: pt, txtE: ptE, mode: Uint8Array.from(pm), exTxt: pe, exTxtE: peE, exStart: Uint32Array.from(ps), exCnt: Uint32Array.from(pc), exWord: Uint8Array.from(pw), exEx: Uint8Array.from(px) };
    }
    var a = arr(lines), mode = [], txt = [], txtE = [], exTxt = [], exTxtE = [], exEx = [], exStart = [], exCnt = [], exWord = [], i, j, k, x;
    for (i = 0; i < a.length; i++) {
      if (Array.isArray(a[i])) {
        
        var pp = a[i], ph = String(pp[1] || '');
        if (!ph) continue;
        mode.push(pp[0] | 0); txt.push(ph); txtE.push(formOf(ph, !!chan));
        exStart.push(exTxt.length); exCnt.push((pp.length - 2) >> 1);
        for (j = 0; j < (pp.length - 2) >> 1; j++) {
          var xe = String(pp[2 + j * 2] || '');
          exTxt.push(xe); exWord.push(pp[3 + j * 2] ? 1 : 0);
          exTxtE.push(formOf(xe, !!chan)); exEx.push(exactOf(xe, !!chan));
        }
        continue;
      }
      k = parseKw(chan ? chanLine(a[i]) : a[i]);
      if (!k) continue;
      mode.push(k.mode === 'word' ? 1 : k.mode === 'starts' ? 2 : 0);
      txt.push(k.text); txtE.push(k.textE);
      exStart.push(exTxt.length);
      exCnt.push(k.excl.length);
      for (j = 0; j < k.excl.length; j++) { x = k.excl[j]; exTxt.push(x.text); exWord.push(x.word ? 1 : 0); exTxtE.push(x.textE); exEx.push(x.ex); }
    }
    return { n: txt.length, txt: txt, txtE: txtE, mode: Uint8Array.from(mode), exTxt: exTxt, exTxtE: exTxtE, exStart: Uint32Array.from(exStart), exCnt: Uint32Array.from(exCnt), exWord: Uint8Array.from(exWord), exEx: Uint8Array.from(exEx) };
  }
  function rsN(l) { return l.txt ? l.n : l.length; }
  function rsText(l, i) { return l.txt ? l.txt[i] : l[i].text; }
  function rsTextE(l, i) { return l.txt ? l.txtE[i] : (l[i].textE || l[i].text); }
  function rsExTextE(l, i) { return l.txt ? l.exTxtE[i] : (l[i].exTxtE || l[i].exTxt); }
  function rsMode(l, i) { if (l.txt) return l.mode[i]; var m = l[i].mode; return m === 'word' ? 1 : m === 'starts' ? 2 : 0; }
  function rsExcl(l, i, hay) {
    if (!l.txt) return exclOk(l[i], hay);
    var n = l.exCnt[i], s = l.exStart[i], j, t;
    for (j = 0; j < n; j++) { t = l.exTxt[s + j]; if (l.exWord[s + j] ? wordHit(t, hay) : hay.indexOf(t) !== -1) return false; }
    return true;
  }
  

  

  var kws = packRules(CFG.keywords, false, CFG.kwp === 1);
  var hideCh = packRules(CFG.hideChannels, true, CFG.kwp === 1), showKw = packRules(CFG.showKeywords, false, CFG.kwp === 1), showCh = packRules(CFG.showChannels, true, CFG.kwp === 1);
  
  CFG.keywords = null; CFG.hideChannels = null; CFG.showKeywords = null; CFG.showChannels = null;
  /* Channel whitelist: one normalisation rule for both sides (NFKC, case, runs of spaces, the " - Topic" and "VEVO"
     suffixes), applied to the names the box holds and to a card's own channel. Empty list = no effect. */
  var WHITE_SUFFIX = /(?:\s*[-\u2013\u2014]\s*topic|\s*vevo)$/;
  function whiteName(raw) { return norm(String(raw || '')).replace(WHITE_SUFFIX, '').trim(); }
  var whiteList = arr(CFG.whitelist).map(whiteName).filter(Boolean);
  var whiteOn = !!CFG.whitelistOn && whiteList.length > 0;
  var whiteSet = null;
  function onWhite(ch) { if (!whiteSet) { whiteSet = {}; for (var i = 0; i < whiteList.length; i++) whiteSet[whiteList[i]] = 1; } return whiteSet[ch] === 1; }
  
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
    if (kw.mode === 'starts') return hayNorm.startsWith(kw.text); 
    

    return wordHit(kw.text, hayNorm);
  }
  

  var LN_RE = /[\p{L}\p{N}\p{M}]/u; 
  function wordHit(text, hay) {
    if (!text) return false;
    var from = 0, at;
    while ((at = hay.indexOf(text, from)) !== -1) {
      var end = at + text.length, ok = true;
      if ((at > 0 && hay.charCodeAt(at) >= 0xDC00 && hay.charCodeAt(at) <= 0xDFFF && hay.charCodeAt(at - 1) >= 0xD800 && hay.charCodeAt(at - 1) <= 0xDBFF) || (end < hay.length && hay.charCodeAt(end - 1) >= 0xD800 && hay.charCodeAt(end - 1) <= 0xDBFF && hay.charCodeAt(end) >= 0xDC00 && hay.charCodeAt(end) <= 0xDFFF)) ok = false; 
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
  


  var ytfStats = { verif: 0 };
  function exclOk(kw, hay) {
    for (var xi = 0; xi < kw.excl.length; xi++) {
      var ex = kw.excl[xi];
      if (ex.word ? wordHit(ex.text, hay) : hay.indexOf(ex.text) !== -1) return false;
    }
    return true;
  }
  function isWordAt(hay, at, end) { 
    if ((at > 0 && hay.charCodeAt(at) >= 0xDC00 && hay.charCodeAt(at) <= 0xDFFF && hay.charCodeAt(at - 1) >= 0xD800 && hay.charCodeAt(at - 1) <= 0xDBFF) || (end < hay.length && hay.charCodeAt(end - 1) >= 0xD800 && hay.charCodeAt(end - 1) <= 0xDBFF && hay.charCodeAt(end) >= 0xDC00 && hay.charCodeAt(end) <= 0xDFFF)) return false;
    if (at > 0) {
      var c = hay.charCodeAt(at - 1), h = at > 1 ? hay.charCodeAt(at - 2) : 0, p = (c >= 0xDC00 && c <= 0xDFFF && h >= 0xD800 && h <= 0xDBFF) ? hay.slice(at - 2, at) : hay.charAt(at - 1);
      if (LN_RE.test(p)) return false;
    }
    if (end < hay.length && LN_RE.test(String.fromCodePoint(hay.codePointAt(end)))) return false;
    return true;
  }
  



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
  /* A hay is {f, e}: the folded text and the same text with its accents kept. A plain string is both, so every caller
     that still passes norm(title) keeps working - but it also keeps the exact form folded, which is why the gates are
     being moved to pass both before the matcher learns to use them. */
  function asHay(x) {
    if (x && typeof x === 'object' && typeof x.f === 'string') return x;
    var v = String(x == null ? '' : x);
    return { f: v, e: v };
  }
  function anyOf(list, hayIn) {
    var h = asHay(hayIn), hayNorm = h.f;
    if (!hayNorm || !rsN(list)) return false;
    var ix = list._ytfIx;
    if (!ix || ix.n !== rsN(list)) { ix = buildIdx(list); list._ytfIx = ix; }
    var mkey = h.e === h.f ? h.f : h.f + '\u0000' + h.e;
    var hit = ix.memo.get(mkey);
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
      want = ((c << 16) | hayNorm.charCodeAt(i + 1)) >>> 0;   
      lo = 0; hi = nk;
      while (lo < hi) { mid = (lo + hi) >> 1; if (keys[mid] < want) lo = mid + 1; else hi = mid; }
      for (k = lo; k < nk && keys[k] === want; k++) {
        p = ord[k]; ph = rsText(list, p);
        if (!hayNorm.startsWith(ph, i)) continue;
        kwMode = rsMode(list, p); st = i;
        if (kwMode === 2 && st !== 0) continue;
        if (kwMode === 1 && !isWordAt(hayNorm, st, i + ph.length)) continue;
        ytfStats.verif++;
        
        ok = exMemo === null ? undefined : exMemo.get(p);
        if (ok === undefined) { ok = rsExcl(list, p, hayNorm); if (exMemo === null) exMemo = new Map(); exMemo.set(p, ok); }
        if (ok) { res = true; break scan; }
      }
    }
    
    if (hayNorm.length <= 4096) {
      if (ix.memo.size >= 4096 || (ix.memoChars || 0) + hayNorm.length > 1048576) { ix.memo.clear(); ix.memoChars = 0; }
      ix.memo.set(mkey, res); ix.memoChars = (ix.memoChars || 0) + hayNorm.length;
    }
    return res;
  }
  /* The page kind does not change between two navigations, and every card asks for it (twice in scanCard0, three times
     more in cardBlocked): cache it against the URL instead of running the same two regexes on location.pathname per card.
     Keyed by the pathname (and the search, for the list parameter), so a SPA navigation recomputes on its next call. */
  var pgAt = null, pgChan = false, pgLib = false;
  function pageFlags() {
    var p = location.pathname + location.search;
    if (p !== pgAt) { pgAt = p; pgChan = /^\/(@[^\/]+|channel\/|c\/|user\/)/.test(location.pathname); pgLib = LIB_RE.test(location.pathname); }
  }
  function onChannelPage() { pageFlags(); return pgChan; }
  function onLibraryPage() { pageFlags(); return pgLib; }
  
  function cardBlocked(title, channel, noShow, whiteCh) {
    blockReason = '';
    var T = asHay(title), C = asHay(channel);
    if (!T.f && !T.e && !C.f && !C.e) return false;
    if ((T.f && anyOf(kws, T)) || (C.f && anyOf(kws, C)) || (C.f && anyOf(hideCh, C))) { blockReason = 'kw'; return true; }
    if ((showKw.n || showCh.n) && !noShow && !ownWatch() && !((onChannelPage() && !CFG.showOnChannels) || onLibraryPage())) {
      if ((T.f && anyOf(showKw, T)) || (C.f && anyOf(showKw, C)) || (C.f && anyOf(showCh, C))) return false;
      blockReason = 'kw';
      return true;
    }
    
    var wch = whiteCh || channel;
    if (whiteOn && wch) { var wn = whiteName(wch); if (wn && !onWhite(wn)) { blockReason = 'whitelist'; return true; } }
    return false;
  }
  function anyKw(hay) {
    if (anyOf(kws, hay)) return true;
    return false;
  }

  
  var CONTAINERS = selList('containers');
  



  var EXTRA_CONT = ['ytd-ad-slot-renderer', 'ytm-ad-slot-renderer',   
    'ytm-channel-featured-video-renderer', 'ytm-search-refinement-card-renderer',
    
    'ytm-reel-item-renderer', 'ytm-video-card-renderer', 'ytm-compact-movie-renderer', 'ytm-grid-video-renderer', 'ytm-compact-autoplay-renderer',
    
    'ytd-compact-autoplay-renderer'];
  for (var xc = 0; xc < EXTRA_CONT.length; xc++) if (CONTAINERS.indexOf(EXTRA_CONT[xc]) < 0) CONTAINERS = CONTAINERS.concat([EXTRA_CONT[xc]]);
  var EXTRA_TITLE = ['h3.YtmChannelFeaturedVideoRendererTitle', 'h4.simple-card-title', '.ytwFeedAdMetadataViewModelHostTextsStyleCompactHeadline'];
  if (SEL && typeof SEL === 'object') { if (!Array.isArray(SEL.title)) SEL.title = []; for (var xt = 0; xt < EXTRA_TITLE.length; xt++) if (SEL.title.indexOf(EXTRA_TITLE[xt]) < 0) SEL.title.push(EXTRA_TITLE[xt]); }
  

  var EXTRA_CHANNEL = ['.ytLockupMetadataViewModelMetadata .ytContentMetadataViewModelMetadataRow:first-child .ytContentMetadataViewModelMetadataText'];
  if (SEL && typeof SEL === 'object') { if (!Array.isArray(SEL.channel)) SEL.channel = []; for (var xh = 0; xh < EXTRA_CHANNEL.length; xh++) if (SEL.channel.indexOf(EXTRA_CHANNEL[xh]) < 0) SEL.channel.push(EXTRA_CHANNEL[xh]); }
  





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
  /* The whitelist compares a channel name exactly, so it needs the byline's own item ("Name"), not the merged byline
     ("Name•12K views•3 months ago") that a comma-joined selector can return first: the item is tried first and a
     merged fallback is cut at the bullet. Keywords keep using `channel`, so their matching is unchanged. */
  var CHANNEL_ITEM_SEL = '.ytmBadgeAndBylineRendererItemByline, .media-item-byline, .compact-media-item-byline, #channel-name, .ytd-channel-name, #byline';
  function whiteChannelOf(el, channel) {
    var t = '';
    /* A desktop channel node repeats the name (link + #text + tooltip), so the whole node reads "NAME NAME" and an
       exact whitelist match misses: the link's own text is the name. No mobile capture has this node. */
    var cn = el && el.querySelector ? el.querySelector('#channel-name a, .ytd-channel-name a') : null;
    if (cn) t = norm(cn.textContent || '');
    if (!t && el && el.querySelectorAll) {
      /* A card's byline holds the name AND the metadata ("8.2K watching", "59M views") in two items, and
         querySelector returns whichever YouTube rendered first: read every item and take the one that is not
         metadata. When none qualifies, the first item is the old answer and stays. */
      /* One query for the first item, which is the name unless YouTube rendered the metadata first ("8.2K watching");
         only then is the rest of the card asked, and a card with no item at all asks nothing. */
      var one = null;
      try { one = el.querySelector(CHANNEL_ITEM_SEL); } catch (e) { one = null; }
      var v0 = one ? norm(one.textContent || '') : '';
      if (v0 && !STATS_CH.test(v0)) { t = v0; }
      else if (one && el.querySelectorAll) {
        /* The first item is either metadata or empty, so the rest of the card is read exactly as before. A card that
           matches no item at all (one === null) asks nothing: there is nothing further to find. */
        var its = null, first = '';
        try { its = el.querySelectorAll(CHANNEL_ITEM_SEL); } catch (e) { its = null; }
        for (var i = 0; its && i < its.length; i++) {
          var v = norm(its[i].textContent || '');
          if (!v) continue;
          if (!first) first = v;
          if (!STATS_CH.test(v)) { t = v; break; }
        }
        if (!t) t = first;
      }
    }
    if (t) return t;
    if (!channel) return '';
    var cut = jtrim(String(channel).split('•')[0]);
    return cut || channel;
  }

  



  var ARIA_CHAN = /\s(?:by|via|c\u1ee7a)\s+([\s\S]+?)\s+[\d.,]+\s*[KMB]?\s*(?:views?|l\u01b0\u1ee3t xem)\b/i;
  

  var STATS_CH = /^(?:[\d.,]+\s*(?:[kmb]|tr|nghin|trieu)?\s*)?(?:luot xem|views?)\b|^\d+\s*(?:giay|phut|gio|ngay|tuan|thang|nam|seconds?|minutes?|hours?|days?|weeks?|months?|years?)\s*(?:truoc|ago)\b|^\d+\s*(?:videos?|bai hat|tap|shorts?)\b|^(?:playlist|mix|album|podcast|course|view full playlist|xem toan bo danh sach phat|danh sach phat)$|^\d+(?:[.,]\d+)?\s*[kmb]?(?:\s*(?:watching|viewers?|nguoi xem))?$/i;   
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
      /* The page's own header wins over any channel link that merely comes first in the document: a card or a
         "featured channels" shelf above the header made the whole page read as that channel, and the whitelist then
         hid every card on it. The list runs from the exact header shapes to the broad channel links, which match
         every video item and every channel shelf on the page, and a candidate that disagrees with the page's own
         title is dropped (a SPA can show a shelf before it renders the header). */
      var HDR = ['ytm-channel-header-renderer h1', 'yt-page-header-view-model h1', '[class*="PageHeaderViewModel"] h1', 'ytm-channel-name a', '#channel-name a'];
      var dt = norm(String(document.title || '').replace(/\s*-\s*YouTube\s*$/i, ''));
      var ogm = document.querySelector('meta[property="og:title"]');
      var ogt = norm(ogm ? (ogm.getAttribute('content') || '') : '').replace(/\s*-\s*YouTube\s*$/i, '');
      var want = (dt || ogt).toLowerCase();
      var h = null;
      for (var hi = 0; hi < HDR.length; hi++) {
        var c = null;
        try { c = document.querySelector(HDR[hi]); } catch (e) { c = null; }
        if (!c) continue;
        var cv = norm(c.textContent || '');
        if (!cv) continue;
        if (want && cv.toLowerCase() !== want) continue;
        h = c; break;
      }
      pageChanName = norm(h ? h.textContent : '');
      if (!pageChanName) { var m = document.querySelector('meta[property="og:title"]'); pageChanName = norm(m ? m.getAttribute('content') : ''); }
      if (!pageChanName) {
        
        var t = norm(String(document.title || '').replace(/\s*-\s*YouTube\s*$/, ''));
        if (t && t !== 'youtube') pageChanName = t;
      }
    } catch (e) { pageChanName = ''; }
    


    if (!pageChanName && pageChanTry < 6) {
      pageChanTry++;   
      setTimeout(function () { try { swEp++; scanNode(document); } catch (e) {} }, 800);
    }
    return pageChanName;
  }

  /* A group is a priority list: read the most specific selector that has text, not whichever node the DOM put
     first. querySelector on a comma-joined list follows document order, so a card's merged byline container beat
     the clean item inside it purely because the container comes first. */
  /* A group is a priority list: read the most specific selector that has text, not whichever node the DOM put first.
     One query over the whole group comes first: when nothing in the group matches, no single selector can, so the
     ordered pass is skipped. That is not a shortcut with a different answer - it is the same answer without asking
     nine selectors about a card that has no byline yet. */
  function textOfList(el, arr, useAria) {
    if (!el || !el.querySelector || !arr || !arr.length) return '';
    var joined = arr.filter(Boolean).join(',');
    if (!joined) return '';
    var any = null;
    try { any = el.querySelector(joined); } catch (e) { any = null; }
    if (!any) return '';
    for (var i = 0; i < arr.length; i++) { var v = textOf(el, arr[i], useAria); if (v) return v; }
    return '';
  }
  function textOf(el, sel, useAria) {
    var t = el.querySelector ? el.querySelector(sel) : null;
    if (!t) return '';
    var own = norm(t.textContent || '');
    if (!useAria || own) return own;
    

    var a = t.getAttribute('aria-label');
    if (!a && t.querySelector) { var ch = t.querySelector('[aria-label]'); a = ch ? ch.getAttribute('aria-label') : ''; }
    return a ? norm(ariaClean(a)) : '';
  }
  
  var ARIA_BYLINE = /^([\s\S]*)\s+(?:by|c\u1ee7a)\s+[\s\S]*?[\d.,]+\s*[KMB]?\s*(?:views?|l\u01b0\u1ee3t xem)\b[\s\S]*$/i;
  
  var ARIA_SHORT_TAIL = /,\s*[\d.,]+\s*(?:[KMB]|thousand|million|billion)?\s*views?\s*-\s*play\s+\w+\s*$/i;
  
  var ARIA_SHORT_TAIL_VI = /,\s*[\d.,]+\s*(?:\S+\s+)?l\u01b0\u1ee3t\s+xem\s*[\u2013\u2014-]\s*ph\u00e1t\s+video\s+ng\u1eafn\s*$/i;
  function ariaClean(a) { return a.replace(ARIA_BYLINE, '$1').replace(ARIA_SHORT_TAIL, '').replace(ARIA_SHORT_TAIL_VI, '').replace(ARIA_DURATION_TAIL, ''); }
  var ARIA_DURATION_TAIL = /(?:\s+\d+\s+(?:hours?|minutes?|seconds?|ti\u1ebfng|gi\u1edd|ph\u00fat|gi\u00e2y)\s*,?)+\s*$/i;

  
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
  var SHORTS_TAGS = selList('shortsTags'), SHORTS_LINK = selJoin('shortsLink');   
  function firstItemIsShort(el) {
    /* A card that carries a Shorts link IS a Short: the old single query returned whichever link the DOM put
       first, so a card with both a /watch and a /shorts link was a Short only while the Shorts link came first. */
    var s = null;
    try { s = el.querySelector(selJoin('shortsLink')); } catch (e) { s = null; }
    if (s) return s;
    var first = el.querySelector('a[href*="/watch?v="]');
    return first && first.querySelector ? first.querySelector(selJoin('shortsLink')) : null;
  }
  
  function scanSections(scope) {
    var SEC = 'ytm-rich-section-renderer, ytd-rich-section-renderer';
    var secs = Array.prototype.slice.call(scope.querySelectorAll(SEC));
    
    for (var u = scope.closest ? scope.closest(SEC) : null; u; u = u.parentElement ? u.parentElement.closest(SEC) : null) if (secs.indexOf(u) === -1) secs.push(u);
    for (var i = 0; i < secs.length; i++) {
      var s = secs[i], mine = s.getAttribute('data-ytf-secs') === '1';
      if (s.classList.contains('ytf-keyword-hidden') && !mine) continue;   
      if (s.querySelector(selJoin('shortsLink')) && !s.querySelector('a[href*="/watch?v="]') && !holdsSentinel(s)) { s.classList.add('ytf-keyword-hidden'); s.setAttribute('data-ytf-secs', '1'); }
      else if (mine) { s.classList.remove('ytf-keyword-hidden'); s.removeAttribute('data-ytf-secs'); }   
    }
  }
  var PLAYLIST_CARDS = ['YTM-COMPACT-PLAYLIST-RENDERER', 'YTD-COMPACT-PLAYLIST-RENDERER'];
  
  var MIX_CARDS = ['YTM-RADIO-RENDERER', 'YTM-COMPACT-RADIO-RENDERER', 'YTD-RADIO-RENDERER', 'YTD-COMPACT-RADIO-RENDERER'];
  

  var LOCKUP_TAGS = ['YTM-LOCKUP-VIEW-MODEL', 'YT-LOCKUP-VIEW-MODEL', 'YTD-LOCKUP-VIEW-MODEL'];
  var KIND_SEL = (PLAYLIST_CARDS.concat(MIX_CARDS, LOCKUP_TAGS)).join(',').toLowerCase();
  
  function listKind(el) {
    if (PLAYLIST_CARDS.indexOf(el.tagName) !== -1) return 'playlist';
    if (MIX_CARDS.indexOf(el.tagName) !== -1) return 'mix';
    if (el.tagName === 'YT-LOCKUP-VIEW-MODEL') {
      

      var host = el.querySelector('[class*="content-id-"]'), cl = host ? host.getAttribute('class') || '' : '';
      if (LOCKUP_LIST_RE.test(cl)) return 'playlist';
      if (LOCKUP_MIX_RE.test(cl)) return 'mix';
      return '';
    }
    if (LOCKUP_TAGS.indexOf(el.tagName) !== -1) {
      /* The kind follows the playlist link, not the first anchor: a lockup whose thumbnail link came first used
         to be judged a plain video. */
      var h = '';
      var as = el.querySelectorAll ? el.querySelectorAll('a[href]') : [];
      for (var ai = 0; ai < as.length && ai < 12; ai++) {
        var ah = as[ai].getAttribute('href') || '';
        if (ah.indexOf('/playlist?list=') !== -1) { h = ah; break; }
      }
      if (!h) { var a = el.querySelector('a[href]'); h = a ? a.getAttribute('href') || '' : ''; }
      var m = /^(?:https?:\/\/[^\/]*)?\/playlist\?list=(RD)?/.exec(h);
      if (m) return m[1] ? 'mix' : 'playlist';
    }
    return '';
  }
  
  function firstItemKind(el) {
    /* Same order trap as firstItemIsShort: a playlist lockup that sat after the card's watch link was missed. */
    var k = null;
    try { k = el.querySelector(KIND_SEL); } catch (e) { k = null; }
    if (k) return listKind(k) || (isListLockup(k) ? 'playlist' : '');
    var first = el.querySelector('a[href*="/watch?v="]');
    var inner = first && first.querySelector ? first.querySelector(KIND_SEL) : null;
    return inner ? (listKind(inner) || (isListLockup(inner) ? 'playlist' : '')) : '';
  }
  function firstItemIsPlaylist(el) { return firstItemKind(el) === 'playlist'; }
  

  var LOCKUP_LIST_RE = /(^|\s)content-id-PL[\w-]{10,}(\s|$)/, LOCKUP_MIX_RE = /(^|\s)content-id-RD[\w-]{10,}(\s|$)/;
  function isListLockup(el) {
    if (el.tagName !== 'YT-LOCKUP-VIEW-MODEL') return false;
    var h = el.querySelector('[class*="content-id-"]');
    return !!h && LOCKUP_LIST_RE.test(h.getAttribute('class') || '');
  }
  



  var MIXHERO_SEL = 'ytm-watch-card-hero-video-renderer';
  var MIXHERO_RE = /[?&]list=RD[\w-]{10,}/;
  function scanMixHero(el) {
    var autoHid = el.getAttribute('data-ytf-auto') === '1';
    if (el.classList.contains('ytf-keyword-hidden') && !autoHid) return;   
    if (autoHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-auto'); }   
    if (!CFG.hideMixes) return;
    var as = el.querySelectorAll ? el.querySelectorAll('a[href]') : [], hit = false;
    for (var ai = 0; ai < as.length && ai < 12; ai++) if (MIXHERO_RE.test(as[ai].getAttribute('href') || '')) { hit = true; break; }
    if (hit) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-auto', '1'); }
  }
  var CHAN_CARD_TAGS = ['YTM-COMPACT-CHANNEL-RENDERER', 'YTD-CHANNEL-RENDERER', 'YTD-GRID-CHANNEL-RENDERER'];   
    var swEp = 1;   
  

  var domGen = 0, passCards = null, passCardsGen = -1, lastSweepGen = -1, lastSweepUrl = '', overflowPending = false;
  function cardsNow() {
    if (passCards && passCardsGen === domGen) return passCards;
    try { return CONT_ALL ? document.querySelectorAll(CONT_ALL) : []; } catch (e) { return []; }
  }
  
  function ownNode(n) {
    if (!n || n.nodeType !== 1 || !n.getAttribute) return false;
    if ((n.id || '').indexOf('ytf-') === 0) return true;
    return n.getAttribute('data-ytf-kw') === '1' || n.getAttribute('data-ytf-auto') === '1' || n.getAttribute('data-ytf-cell') === '1' || n.getAttribute('data-ytf-sec') === '1' || n.getAttribute('data-ytf-secs') === '1';
  }
  function voidMarks(t) {   
    if (t && t.nodeType === 3) t = t.parentElement;
    if (!t || !t.closest || !CONT_ALL) return;
    for (var a = t.closest(CONT_ALL); a; a = a.parentElement ? a.parentElement.closest(CONT_ALL) : null) a._ytfEp = 0;
  }
  





  var CELL_RE = /GridShelfItem/;
  

  var CELL_PARENTS = ['grid-shelf-view-model'];
  function cellOf(el) {
    var p = el.parentElement;
    if (!p || !p.tagName) return null;
    var cls = p.getAttribute('class') || '';
    


    if (cls && CELL_RE.test(cls) && p.children.length === 1) return p;
    return null;
  }
  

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
  
  function scanCard(el) { scanCard0(el); el._ytfEp = el._ytfNc === 1 ? 0 : swEp; }
  


  function syncCard(t) {
    if (!t || !CONT_ALL || !t.closest) return;
    var c = t.closest(CONT_ALL);
    if (!c) return;
    try { scanCard(c); } catch (e) {  }
    

    try { if (EMPTIABLE && c.classList && c.classList.contains('ytf-keyword-hidden')) { var sec = c.closest(EMPTIABLE); if (sec) queueEmptied(sec); } } catch (e) {}
  }
  function scanCard0(el) {
    var kwAttr = el.getAttribute('data-ytf-kw');                 /* one read, not two */
    var kwHid = kwAttr === '1' || kwAttr === 'whitelist';
    var autoHid = el.getAttribute('data-ytf-auto') === '1';
    el._ytfNc = el.getAttribute('data-ytf-nochan') === '1' ? 1 : 0;   /* scanCard used to read it again after this call */
    if (el.classList.contains('ytf-keyword-hidden') && !kwHid && !autoHid) return;
    
    if (autoHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-auto'); }
    if (CFG.hideShorts) {
      

      var sl = SHORTS_TAGS.indexOf(el.tagName) !== -1 ? el : firstItemIsShort(el);
      if (sl) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-auto', '1'); el.removeAttribute('data-ytf-kw'); fillDirty = true; syncCell(el); return; }
    }
    
    if (CFG.hidePlaylist || CFG.hideMixes) {
      var lk = listKind(el) || firstItemKind(el) || (isListLockup(el) ? 'playlist' : '');
      if (lk === 'mix' ? CFG.hideMixes : (lk === 'playlist' && CFG.hidePlaylist && !ownCtx && !onLibraryPage())) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-auto', '1'); el.removeAttribute('data-ytf-kw'); fillDirty = true; syncCell(el); return; }
    }
    if (!topicActive) { if (kwHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-kw'); } return; }
    var title = textOf(el, TITLE_SEL, true);
    if (!title) title = textOf(el, 'h3, h4', true);   
    if (!title) title = linkTitle(el);
    


    if (!title) return;
    var channel = textOfList(el, selList('channel'), false);
    if (!channel && onChannelPage()) channel = ariaChannel(el);   
    if (channel && STATS_CH.test(channel)) channel = '';
    if (!channel) channel = pageChannel();
    
    if (onChannelPage() && !channel) { el._ytfNc = 1; try { el.setAttribute('data-ytf-nochan', '1'); } catch (e) {} } else { el._ytfNc = 0; try { el.removeAttribute('data-ytf-nochan'); } catch (e) {} }
    

    if (!channel && title && CHAN_CARD_TAGS.indexOf(el.tagName) !== -1) channel = title;
    

    if (IS_MUSIC && channel) channel = jtrim(channel.split('\u2022')[0]);
    if (cardBlocked(title, channel, IS_MUSIC, whiteChannelOf(el, channel))) { el.classList.add('ytf-keyword-hidden'); el.setAttribute('data-ytf-kw', blockReason === 'whitelist' ? 'whitelist' : '1'); fillDirty = true; syncCell(el); }
    else { if (kwHid) { el.classList.remove('ytf-keyword-hidden'); el.removeAttribute('data-ytf-kw'); fillDirty = true; } syncCell(el); }
  }

  

  var EMPTIABLE = 'ytm-rich-section-renderer, ytd-rich-section-renderer, grid-shelf-view-model, ytm-reel-shelf-renderer, ytd-reel-shelf-renderer';      

  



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
    
    var nodes;
    try { nodes = CONT_ALL ? scope.querySelectorAll(CONT_ALL) : []; } catch (e) { nodes = []; }
    if (scope === document) { passCards = nodes; passCardsGen = domGen; }
    var swp = scope === document;   
    for (var i = 0; i < nodes.length; i++) {
      var nd = nodes[i];
      if (swp && nd._ytfEp === swEp) continue;
      scanCard(nd);
    }
    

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
      
      try { var ds = scope.querySelectorAll(EMPTIABLE); for (var di = 0; di < ds.length; di++) queueEmptied(ds[di]); } catch (e) {  }
      queueEmptied(scope.closest ? scope.closest(EMPTIABLE) : null);
    } else scanEmptied(scope);
  }

  

  var dirty = [];
  var rafSet = false;
  var backstopId = 0;
  function flushDirty() {
    rafSet = false;
    if (backstopId) { clearTimeout(backstopId); backstopId = 0; }   
    if (!dirty.length) return;   
    var list = dirty; dirty = [];
    
    var seen = typeof Set === 'function' ? new Set() : null, done = 0;
    beginEmptied();
    for (var i = 0; i < list.length && done < 300; i++) {
      var t = list[i];
      if (!t.isConnected) continue;
      if (seen) { if (seen.has(t)) continue; seen.add(t); }
      done++;
      

      if (CONT_ALL && t.matches && t.matches(CONT_ALL) && t._ytfEp === swEp) continue;
      scanNode(t);
      var a = (t.closest && CONT_ALL) ? t.closest(CONT_ALL) : null;
      
      /* The mutation callback already judged this card synchronously (syncCard), and stamped the epoch; judging it again
         here was a second full scan of the same card in the same batch (measured: 2 scans and 2 hide events per mutated
         card). A card that changed since then had its mark voided, so its epoch no longer matches and it is scanned. */
      if (a) { if (a._ytfEp !== swEp) scanCard(a); for (var pp = a.parentElement; pp; pp = pp.parentElement) if (pp.matches(CONT_ALL) && pp._ytfEp !== swEp) scanCard(pp); }
      if (CFG.hideMixes && t.closest) { var mh2 = t.closest(MIXHERO_SEL); if (mh2) scanMixHero(mh2); }
      
      if (t.nodeType === 1 && t.closest && EMPTIABLE) queueEmptied(t.closest(EMPTIABLE));
      if (a && a.closest) queueEmptied(a.closest(EMPTIABLE));
    }
    


    endEmptied();
    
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
    
    backstopId = setTimeout(flushDirty, 400);
  }


  



  var FILL_ID = 'ytf-fill', fillTimer = 0, fillCheck = 0, fillTries = 0, fillCards = -1, fillH = 0, fillTotal = 0, fillSince = 0, fillStopped = 0, FILL_MAX_TOTAL = 20;
  



  var fillDirty = true;
  
  ['touchstart', 'wheel', 'keydown'].forEach(function (ev) { window.addEventListener(ev, function () { fillTotal = 0; }, { passive: true }); });
  window.addEventListener('scroll', function (e) { if (e.isTrusted) { fillTotal = 0; fillStopped = 0; } }, { passive: true });
  function isFeedPage() {
    var p = location.pathname;
    


    return ytfPageType(p) !== 'other' || p.indexOf('/results') === 0 || isChannelPage();
  }
  


  function isChannelPage() {
    var p = location.pathname;
    return /^\/@[^/]+/.test(p) || /^\/(c|channel|user)\//.test(p);
  }
  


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
    
    if (fillStopped) { removeFill(); return; }
    
    if (!fillDirty && !fillH) return;
    fillDirty = false;
    var ih = window.innerHeight || 0;
    if (!ih) return;
    var cards = 0, allCards = null;
    if (CONT_ALL) { try { allCards = cardsNow(); cards = allCards.length; } catch (e) {  } }
    if (cards !== fillCards) { fillCards = cards; fillTries = 0; }
    


    


    var visCards = 0;
    if (CONT_ALL) {
      try {
        for (var vc = 0; allCards && vc < allCards.length; vc++) {
          if (!allCards[vc].classList.contains('ytf-keyword-hidden') && !allCards[vc].closest('.ytf-keyword-hidden')) { visCards++; break; }
        }
      } catch (e) {  }
    }
    if (visCards > 0) { removeFill(); fillTries = 0; fillSince = 0; return; }
    
    if (document.querySelector('ytm-message-renderer, ytd-message-renderer')) { removeFill(); fillTries = 0; fillSince = 0; return; }
    


    if (!document.querySelector('ytm-continuation-item-renderer, ytd-continuation-item-renderer') && !isChannelPage()) { removeFill(); fillTries = 0; fillSince = 0; return; }
    var h = (root.scrollHeight || 0) - fillH, need = Math.ceil(ih * 1.5);
    if (h >= need) {
      

      removeFill(); fillH = 0;
    } else {
      var f = document.getElementById(FILL_ID);
      if (!f) {
        f = document.createElement('div');
        f.id = FILL_ID;
        f.style.cssText = 'display:block;width:100%;pointer-events:none;visibility:hidden;';
      }
      

      fillH = Math.min(need - h, need);
      if (fillH < 1) { removeFill(); fillH = 0; }
      else {
        if (f.style.height !== fillH + 'px') f.style.height = fillH + 'px';
        if (!f.parentNode || f.parentNode !== document.body || document.body.lastElementChild !== f) document.body.appendChild(f);
      }
    }
    if (!fillTimer) {
      

      if (!fillSince) fillSince = Date.now();
      if (Date.now() - fillSince > 60000) {
        try { console.warn('[ytf] fill stop: 60 s with no visible card and no end-of-results message'); } catch (e) {  }
        fillStopped = 1; removeFill(); fillTries = 0; fillSince = 0; return;
      }
      
      fillTimer = setTimeout(function () {
        fillTimer = 0; fillTries++; fillTotal++;
        try {
          


          var se = document.scrollingElement || document.documentElement;
          var y0 = se ? se.scrollTop : 0;
          if (se) se.scrollTop = se.scrollHeight;
          window.dispatchEvent(new Event('scroll')); document.dispatchEvent(new Event('scroll'));
          
          if (se) se.scrollTop = y0;
        } catch (e) {  }
        scheduleFill();
      }, fillTries === 0 ? 100 : 350);
    }
  }
  function scheduleFill(fast) { if (!fillCheck) fillCheck = setTimeout(ensureFill, fast ? 60 : 150); }
  
  

  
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
  try { isVi(); } catch (e) {}  

  

  




  



  var CHROME_SEL = 'ytm-mobile-topbar-renderer, ytm-pivot-bar-renderer, ytd-masthead, #masthead, ytm-home-logo';
  var qbMarked = 0;   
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
      
      var list = box ? [box] : [].slice.call(document.querySelectorAll(selJoin('containers')));
      var hit = false;
      for (var i = 0; i < list.length; i++) {
        var e = list[i];
        if (!e || e.querySelector(CHROME_SEL)) continue;
        e.classList.add('ytf-keyword-hidden');
        e.setAttribute('data-ytf-qb', '1');   
        qbMarked++;
        hit = true;
      }
      if (hit) return;
    }
    
    if (!qbMarked) return;
    var qb = document.querySelectorAll('[data-ytf-qb="1"]');
    for (var qi = 0; qi < qb.length; qi++) { qb[qi].classList.remove('ytf-keyword-hidden'); qb[qi].removeAttribute('data-ytf-qb'); }
    qbMarked = 0;
  }

  


  function checkEmptyNotice() {  }

  
  var blockedShown = false, blockedReload = false, blockedFor = null;
  




  function showUnavailable(match) {
    blockedReload = true;
    if (blockedShown) {
      if (document.getElementById('ytf-unavailable')) return;   
      
    } else {
      blockedShown = true;
      blockedFor = { title: (match && match.title) || '', channel: (match && match.channel) || '',
                     byTitle: !!(match && match.byTitle), byChannel: !!(match && match.byChannel), byTopic: !!(match && match.byTopic) };
    }
    var vi = isVi();
    document.title = vi ? 'Video không khả dụng' : 'Video unavailable';
    var body = document.body;
    if (!body) return;
    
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
    

    root.classList.add('ytf-blocked');
  }

  function clearBlocked() {
    

    blockedShown = false; blockedFor = null;
    root.classList.remove('ytf-blocked');
    var w = document.getElementById('ytf-unavailable'); if (w && w.parentNode) w.parentNode.removeChild(w);
  }

  function checkWatchPage() {
    if (!topicActive) { if (blockedShown) clearBlocked(); return false; }
    if (!WATCH_RE.test(location.pathname)) return false; 
    var embed = location.pathname.indexOf('/embed/') === 0;
    var title = curTitle();
    var channel = textOf(document.body || document, selJoin('watchChannel'), false);
    if (!channel) {
      
      var cb = document.querySelector(selJoin('watchChannelBar'));
      if (cb) channel = norm((cb.getAttribute('aria-label') || '').replace(/[\d.,]+\s*[KMB]?\s+subscribers?/i, ''));

    }
    if (!channel) {
      
      var oi = document.querySelector('a.slim-video-owner-icon[aria-label]');
      if (oi) channel = norm((oi.getAttribute('aria-label') || '').replace(/,\s*\d.*$/, '').replace(/\.\s*go to channel\.?$/i, ''));
    }
    


    if (embed && (!title || title === 'youtube') && !channel) {
      try {
        var pr = window.ytInitialPlayerResponse && window.ytInitialPlayerResponse.videoDetails;
        if (pr) { if (pr.title) title = norm(pr.title); if (pr.author) channel = norm(pr.author); }
      } catch (e) {  }
    }
    

    var tl = title.replace(/\s*-\s*youtube\s*$/, '');
    

    var byTitle = !!(title && anyKw(title));
    var byChannel = !!(channel && anyKw(channel));
    var byTopic = !!(tl && tl !== 'youtube' && channel && cardBlocked(tl, channel, embed ? true : ownWatch()));
    if (byTitle || byChannel || byTopic) {
      showUnavailable({ title: tl, channel: channel, byTitle: byTitle, byChannel: byChannel, byTopic: byTopic });
      return true;
    }
    





    if (blockedShown && blockedFor) {
      var ph = isVi() ? 'Video kh\u00f4ng kh\u1ea3 d\u1ee5ng' : 'Video unavailable';
      var tNow = document.title === ph ? '' : norm(title || '');
      var cNow = norm(channel || '');
      var keeps = false;
      

      if (blockedFor.byTitle) keeps = tNow === '' || tNow === norm(blockedFor.title || '');
      if (!keeps && blockedFor.byChannel) keeps = cNow !== '' && cNow === norm(blockedFor.channel || '');
      if (!keeps && blockedFor.byTopic) keeps = !!(tl && tl !== 'youtube' && cNow && cardBlocked(tl, cNow, ownWatch()));
      if (!keeps) clearBlocked();
    }
    return false;
  }

  

  var SHORTS_TITLE_DEFAULT = ['yt-shorts-video-title-view-model h1', 'h1.ytShortsVideoTitleViewModelShortsVideoTitle'];
  


  var SHORTS_TITLE_FALLBACK = SHORTS_TITLE_DEFAULT.concat(['ytm-reel-player-overlay-renderer h1', 'h1']);
  function checkShortsPage() {
    if (kws.n === 0) return false;
    if (location.pathname.indexOf('/shorts/') !== 0) {
      
      if (skipState.path || skipState.waitPath) resetSkipState();
      return false;
    }
    

    if (skipState.gaveUp === location.pathname && !shortsStillBlocked()) resetSkipState();
    var title = curTitle();
    
    var st = selList('shortsTitle'); if (!st.length) st = SHORTS_TITLE_DEFAULT;
    var overlayTitle = textOf(document.body || document, st.join(','), true);
    if (!overlayTitle) overlayTitle = textOf(document.body || document, SHORTS_TITLE_FALLBACK.join(','), true);
    var channel = textOf(document.body || document, selJoin('shortsChannel'), false);
    if ((title && anyKw(title)) || (overlayTitle && anyKw(overlayTitle)) || (channel && anyKw(channel))) {
      skipBlockedShort();
      return true;
    }
    if (skipState.path && skipState.path !== location.pathname) resetSkipState();
    
    
    var named = !!(overlayTitle || channel) || !!(title && title !== 'youtube' && title !== 'm.youtube.com');
    if (named) root.classList.remove('ytf-shorts-check');
    return false;
  }
  




  var skipState = { path: '', t: 0, gaveUp: '', waitPath: '', waitT: 0, sigT: 0, navInFlight: false, mediaStalled: false, waitTimer: 0, escalated: 0 };
  var SKIP_WAIT_BTN = 1500;
  




  var SKIP_SETTLE_MS = 600, SKIP_SAFETY_MS = 15000;
  

  function resetSkipState() {
    if (skipState.waitTimer) clearTimeout(skipState.waitTimer);
    skipState = { path: '', t: 0, gaveUp: '', waitPath: '', waitT: 0, sigT: 0, navInFlight: false, mediaStalled: false, waitTimer: 0, escalated: 0 };
    root.classList.remove('ytf-skipping');
  }
  


  function skipGiveUp(p) {
    



    if (shortsStillBlocked()) {
      if (skipState.waitTimer) clearTimeout(skipState.waitTimer);
      skipState = { path: '', t: 0, gaveUp: p, waitPath: '', waitT: 0, sigT: 0, navInFlight: false, mediaStalled: false, waitTimer: 0, escalated: 0 };
      root.classList.add('ytf-skipping');
      return;
    }
    resetSkipState();
    skipState.gaveUp = p;
  }
  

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
  
  function skipStillLoading() {
    if (!skipState.path && !skipState.waitPath) return;
    skipState.sigT = Date.now();
    skipRecheck();
  }
  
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
  



  var SKIP_ESCALATE_MS = 600;
  function skipSwipeUp() {
    


    var strip = document.querySelector('shorts-carousel .ytShortsCarouselCarouselItems');
    if (strip) {
      var stepX = Math.max(1, Math.round(strip.clientWidth || window.innerWidth));
      try { if (strip.scrollBy) strip.scrollBy({ left: stepX }); else strip.scrollLeft += stepX; } catch (e) { try { strip.scrollLeft += stepX; } catch (e2) {  } }
    }
    var item = document.querySelector('.ytShortsCarouselCarouselItem');
    if (item && item.nextElementSibling && item.nextElementSibling.scrollIntoView) { try { item.nextElementSibling.scrollIntoView({ inline: 'start', block: 'nearest' }); } catch (e) {  } }
    var sc = document.querySelector('#reels, shorts-page, ytm-shorts-player, #player-shorts-container');
    var step = Math.max(1, Math.round((sc && sc.clientHeight) || window.innerHeight));
    try { if (sc && sc.scrollBy) sc.scrollBy(0, step); } catch (e) {  }
    try { window.scrollBy(0, step); } catch (e) {  }
    try {
      var tgt = document.elementFromPoint(window.innerWidth / 2, Math.round(window.innerHeight * 0.75)) || document.body;
      var ys = [0.75, 0.45, 0.15];
      ['touchstart', 'touchmove', 'touchend'].forEach(function (ty, i) {
        var ev = new Event(ty, { bubbles: true, cancelable: true });
        ev.touches = ev.targetTouches = ev.changedTouches = [{ clientX: Math.round(window.innerWidth / 2), clientY: Math.round(window.innerHeight * ys[i]), identifier: 1, pageX: 0, pageY: 0 }];
        tgt.dispatchEvent(ev);
      });
    } catch (e) {  }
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
    if (b) { try { b.click(); } catch (e) {  } }
    skipRecheck();
  }

  // The decision half of skipBlockedShort: no DOM, no timers, no clicks, and
  // the clock is passed in. skipBlockedShort below keeps the side effects
  // (attaching the media listeners, the ytf-skipping class, the Next click,
  // the recheck timers); this says only what should happen next. Split out
  // because the timing edges here (SKIP_SETTLE_MS, SKIP_ESCALATE_MS,
  // SKIP_SAFETY_MS, SKIP_WAIT_BTN, the two-escalation cap) are where a skip
  // goes wrong for a person watching, and none of them can be reached from a
  // saved capture: the flow needs a real blocked Shorts page and real time.
  //   'stop'        already gave up on this path
  //   'escalate'    swipe once, then press Next, then give up
  //   'recheck'     still busy (navigating, media stalled, settling), look again
  //   'giveup'      stop trying on this path
  //   'wait-start'  no Next button yet, start waiting for it
  //   'wait-retry'  still waiting for the button, look again shortly
  //   'start'       press Next and begin tracking this path
  function skipDecide(st, p, now, hasBtn, mediaBusy) {
    if (st.gaveUp === p) return 'stop';
    if (st.path === p) {
      var age = now - st.t;
      var busy = st.navInFlight || mediaBusy || (now - (st.sigT || st.t) < SKIP_SETTLE_MS);
      if (age >= SKIP_ESCALATE_MS && st.escalated < 2 && age < SKIP_SAFETY_MS) return 'escalate';
      if (busy && age < SKIP_SAFETY_MS) return 'recheck';
      return 'giveup';
    }
    if (!hasBtn) {
      if (st.waitPath !== p) return 'wait-start';
      return (now - st.waitT < SKIP_WAIT_BTN) ? 'wait-retry' : 'giveup';
    }
    return 'start';
  }
  function skipBlockedShort() {
    var p = location.pathname;
    if (skipState.gaveUp === p) return;   
    var act, btn = null;
    if (skipState.path === p) {
      skipWatchMedia();
      act = skipDecide(skipState, p, Date.now(), true, skipMediaBusy());
    } else {
      btn = findNextReelButton();
      act = skipDecide(skipState, p, Date.now(), !!btn, false);
    }
    if (act === 'stop') return;
    if (act === 'escalate') { skipEscalate(p); return; }
    if (act === 'recheck') { skipRecheck(); return; }
    if (act === 'giveup') { skipGiveUp(p); return; }
    if (act === 'wait-start') { skipState.waitPath = p; skipState.waitT = Date.now(); }
    if (act === 'wait-start' || act === 'wait-retry') {
      document.documentElement.classList.add('ytf-skipping');
      setTimeout(checkShortsPage, 150);
      return;
    }
    skipState = { path: p, t: Date.now(), gaveUp: '', waitPath: '', waitT: 0, sigT: Date.now(), navInFlight: false, mediaStalled: false, waitTimer: 0, escalated: 0 };
    root.classList.add('ytf-skipping');
    btn.click();
    skipRecheck();   
  }
  

  
  function redirectShorts() {
    if (!CFG.hideShorts) return;
    var m = location.pathname.match(/^\/shorts\/([\w-]{6,})/);
    if (m) { location.replace('/watch?v=' + m[1]); return; }
    
    var c = location.pathname.match(/^(\/(?:@[^\/]+|channel\/[^\/]+|c\/[^\/]+|user\/[^\/]+))\/shorts\/?$/);
    if (c) location.replace(c[1] + '/videos');
  }

  
  var homeRedirected = false;
  function redirectHomeToSubs() {
    if (!CFG.redirectHomeToSubs) return;
    if (ytfPageType(location.pathname) !== 'home') { homeRedirected = false; return; }
    
    if (homeRedirected) return;
    
    var ts = 0, now = Date.now();
    try { ts = parseInt(sessionStorage.getItem('ytf-home-redir') || '0', 10) || 0; } catch (e) {  }
    homeRedirected = true;
    if (ts && now - ts >= 0 && now - ts < 10000) return;
    try { sessionStorage.setItem('ytf-home-redir', String(now)); } catch (e) {  }
    location.replace('/feed/subscriptions');
  }

  
  var INAPT_SHELF = /^(people also (search|watched|ask)|searches related to|related to your search|latest from|previously watched|from related searches|moi nguoi cung tim|nguoi dung cung tim|tim kiem lien quan|moi nhat tu|bai dang moi nhat|video shorts moi nhat|noi dung moi nhat|mua sam qua video shorts|latest shorts from|shop from shorts)/;
  
  var INAPT_ITEM = 'ytd-video-renderer, ytd-compact-video-renderer, ytd-grid-video-renderer, ytd-rich-item-renderer, ytd-channel-renderer, ytd-playlist-renderer, ytd-reel-item-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-media-item, ytm-rich-item-renderer, ytm-reel-item-renderer, ytm-shorts-lockup-view-model, ytm-compact-channel-renderer, ytm-channel-featured-video-renderer, ytm-search-refinement-card-renderer, ytm-simple-card, yt-lockup-view-model';
  

  var CARD_LINK = 'a[href*="/watch?v="], a[href*="/shorts/"], a[href*="/playlist?list="], a[href^="/@"], a[href*="/channel/"]';
  function insideCard(shelf, head) {
    var links = shelf.querySelectorAll(CARD_LINK);
    for (var i = 0; i < links.length; i++) {
      var l = links[i];
      if (l.contains(head) || head.contains(l)) continue;
      if (l.compareDocumentPosition(head) & 4 ) return true;
    }
    return false;
  }
  function hideInaptShelves() {
    if (!CFG.hideInaptShelves || location.pathname.indexOf('/results') !== 0) return;
    var shelves = document.querySelectorAll('ytd-shelf-renderer, ytd-horizontal-card-list-renderer, ytd-vertical-list-renderer, ytd-reel-shelf-renderer, ytm-shelf-renderer, ytm-horizontal-card-list-renderer, grid-shelf-view-model');
    for (var i = 0; i < shelves.length; i++) {
      var el = shelves[i];
      if (el.classList.contains('ytf-inapt-hidden')) continue;
      
      var heads = el.querySelectorAll('#title, #title-container, h2, h3, .ytm-rich-list-header-title, .shelf-title, .horizontal-card-list-header, ytm-rich-list-header-renderer, #subtitle, .subtitle, [class*="subtitle"]');
      for (var j = 0; j < heads.length; j++) {
        var it = heads[j].closest(INAPT_ITEM); 
        if (it && it !== el && el.contains(it)) continue;
        if (insideCard(el, heads[j])) continue;
        if (INAPT_SHELF.test(norm(heads[j].textContent || ''))) { el.classList.add('ytf-inapt-hidden'); break; }
      }
    }
  }

  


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
      else if (n[i].classList.contains('ytf-inapt-hidden')) n[i].classList.remove('ytf-inapt-hidden');   
    }
  }

  
  function filterComments() {
    if (!CFG.filterComments || kws.n === 0) return;
    

    if (!WATCH_RE.test(location.pathname)) return;
    var cs = document.querySelectorAll(selJoin('comments'));
    for (var i = 0; i < cs.length; i++) {
      if (cs[i].classList.contains('ytf-keyword-hidden')) continue;
      
      var tn = cs[i].querySelector(COMMENT_TEXT);
      




      if (!tn) continue;
      var txt = norm(tn.textContent || '');
      if (anyKw(txt)) cs[i].classList.add('ytf-keyword-hidden');
    }
  }

  
  

  var autoplayDone = false, autoplayTries = 0, autoplayLast = 0, autoplayStart = 0;
  function killAutoplay() {
    if (!CFG.disableAutoplay || autoplayDone) return;
    
    if (!WATCH_RE.test(location.pathname)) return;
    var btn = document.querySelector(selJoin('autonav'));
    if (!btn) { if (autoplayTries > 0) autoplayDone = true; return; }
    var now = Date.now();
    


    if (!autoplayStart) autoplayStart = now;
    if (now - autoplayStart > 20000) { autoplayDone = true; return; }
    if (now - autoplayLast < 800) return;
    autoplayLast = now; autoplayTries++;
    btn.click();
  }

  
  var guideSeen = false;   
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

  

  var canaryZero = 0, canarySent = false, canaryCleared = false, canaryAt = 0;
  function canary() {
    if (canaryCleared || !CONT_ALL) return;
    var pn = location.pathname || '';
    
    if (!(pn === '/' || pn.indexOf('/feed/') === 0 || pn === '/results')) return;
    var now = Date.now();
    if (now - canaryAt < 2000) return;
    canaryAt = now;
    var hasCard = null, links = 0;
    try { hasCard = document.querySelector(CONT_ALL); } catch (e) { return; }
    if (hasCard) {
      canaryZero = 0;
      if (canarySent) { canaryCleared = true; try { navigator.sendBeacon('/__ytf_canary?ok=1'); } catch (e) {} }   
      return;
    }
    if (canarySent) return;
    try { links = document.querySelectorAll('a[href*="/watch?v="]').length; } catch (e) { return; }
    if (links < 6) return;
    if (++canaryZero >= 5) { canarySent = true; try { navigator.sendBeacon('/__ytf_canary?z=' + canaryZero); } catch (e) {} }
  }

  






  var HL_MAX = 6;                  
  var HL_ZERO = 3;                 
  var HL_SAMPLE_MAX = 24 * 1024;   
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
  
  function hlCount(k) {
    var l = selList(k);
    if (!l.length) return -1;
    try { return document.querySelectorAll(l.join(',')).length; } catch (e) { return -1; }
  }
  
  

  



  function hlCardsEmpty() {
    var nodes;
    /* A page we could not query tells us nothing: answer "the cards may be empty" so the audit makes no claim.
       Answering false here meant the audit believed it had measured the page and could call a group DEAD. */
    try { nodes = CONT_ALL ? document.querySelectorAll(CONT_ALL) : []; } catch (e) { return true; }
    var n = nodes.length < 5 ? nodes.length : 5;
    if (!n) return false;
    for (var i = 0; i < n; i++) if ((nodes[i].textContent || '').replace(/\s+/g, '').length) return false;
    return true;
  }
  function hlHasVideoCard() {
    var nodes;
    /* Same rule: an unqueryable page is no evidence of a card, so claim nothing. */
    try { nodes = CONT_ALL ? document.querySelectorAll(CONT_ALL) : []; } catch (e) { return false; }
    var n = nodes.length < 20 ? nodes.length : 20;
    for (var i = 0; i < n; i++) { try { if (nodes[i].querySelector('a[href*="/watch?v="]')) return true; } catch (e) {  } }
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
  



  
  var HL_STRUCT_TITLE = 'h3, h4, [role="heading"]', HL_STRUCT_LINK = 'a[href*="/watch?v="], a[href*="/shorts/"]';
  var HL_TITLE_MAX = 2000;   
  



  var HL_FB = {
    


    title: 'h3, h4, [role="heading"]',
    searchCards: 'ytm-video-with-context-renderer, ytd-video-renderer, ytd-compact-video-renderer, #contents > *',
    shortsLink: 'a[href*="/shorts/"]',
    comments: '#comments, ytm-comments-section, ytd-comments, [id*="comment"]',
    watchChannel: '#owner a[href^="/@"], ytm-slim-owner-renderer a[href^="/@"], ytd-watch-metadata a[href^="/@"]',
    channel: 'ytm-badge-and-byline-renderer span, [class*="byline"] span'
  };
  
  var HL_ADOPT = ['title', 'searchCards', 'shortsLink', 'watchChannel', 'channel'];   
  function hlFbCount(k) {
    var f = HL_FB[k];
    if (!f) return 0;
    try { return document.querySelectorAll(f).length; } catch (e) { return 0; }
  }
  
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
      if (hs > 1) break;                   
      if (hs === 1 && links >= 1) {
        

        var ht = null;
        try { ht = a.querySelector(HL_STRUCT_TITLE); } catch (e) { ht = null; }
        if (!ht || (ht.textContent || '').length <= HL_TITLE_MAX) last = a;
      }
      a = a.parentElement;
    }
    return last;
  }
  function hlCardOf(h) { return hlCardWalk(h.parentElement); }
  
  function hlCardAround(n) { return hlCardWalk(n && n.nodeType === 3 ? n.parentElement : (n && n.parentElement)); }
  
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
  
  function hlHash(s) {
    var h = 0x811c9dc5;
    for (var i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = (h + ((h << 1) + (h << 4) + (h << 7) + (h << 8) + (h << 24))) >>> 0; }
    return ('0000000' + h.toString(16)).slice(-8);
  }
  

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
    if (hl.sent[key]) return;                 
    hl.sent[key] = 1; hl.n++;
    var q = '/__ytf_health?v=1&g=' + k + '&p=' + p + '&c=' + c + '&dp=' + dp + '&pg=' + hlPageType() + '&hid=' + hlHidden();
    try {
      if (sample) { q += '&n=' + sample.length + '&h=' + hlHash(sample); navigator.sendBeacon(q, sample); }
      else navigator.sendBeacon(q);
    } catch (e) {  }
  }
  

  var hlTimer = 0;
  function scheduleHealth() {
    if (hlTimer) return;
    hlTimer = setTimeout(function () { hlTimer = 0; try { health(); } catch (e) {  } }, 150);
  }
  

  function hlForcePass() { domGen++; lastSweepGen = -1; }
  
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
      if (n === undefined || n < 0) continue;   
      var dp = hl.prev[k] === undefined ? 0 : n - hl.prev[k];
      hl.prev[k] = n;
      if (n > 0) {
        if (hl.zero[k]) { delete hl.zero[k]; hlSend(k, n, 0, dp, ''); hlForcePass(); }   
        continue;
      }
      if (!hlNeed(k, cnt)) { delete hl.zero[k]; continue; }
      hl.zero[k] = (hl.zero[k] || 0) + 1;
      if (hl.zero[k] === 1) hlForcePass();   
      if (hl.zero[k] < HL_ZERO) continue;
      var chosen = 0;
      if (k === 'containers') chosen = hlStructuralCards(document).length;      
      else if (HL_ADOPT.indexOf(k) >= 0) { chosen = hlFbCount(k); if (chosen > 0) hlAdopt(k); }
      var sample = '';
      if (chosen === 0 && !hl.sample && hlWatchLinks() >= 6) { sample = hlSample(); if (sample) hl.sample = 1; }
      hlSend(k, n, chosen, dp, sample);
    }
  }

  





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
        try { hit = !!document.querySelector(l[i]); } catch (e) { hit = true; }   
        if (hit) cur |= 1 << (total & 7);
        total++;
        if ((total & 7) === 0) { bytes.push(cur); cur = 0; }
      }
    }
    if (cur || bytes.length === 0) bytes.push(cur);
    if (total < SA_MIN) return;
    var b64 = '';
    try { b64 = btoa(String.fromCharCode.apply(null, bytes)); } catch (e) { return; }
    


    try { navigator.sendBeacon('/__ytf_selaudit?t=' + total + '&pg=' + hlPageType() + '&m=' + b64); } catch (e) {  }
  }
  function scheduleSelAudit() {
    if (saTimer || saDone) return;
    saTimer = setTimeout(function () { saTimer = 0; try { selAudit(); } catch (e) {  } }, 2500);
  }

  var sweepErrors = 0, sweepLastErr = '';
  

  function sweep() {
    try {
      sweepStages();
    } catch (e) {
      sweepErrors++;
      var msg = (e && e.message) ? String(e.message) : String(e);
      if (msg !== sweepLastErr && sweepErrors <= 20) { sweepLastErr = msg; try { console.error('[ytf] sweep error: ' + msg); } catch (e2) {  } }
    }
  }
  function sweepStages() {
    try { var tr = mo.takeRecords(); if (tr.length) onMut(tr); } catch (e) {  }
    



    var sweepUrl = location.pathname + location.search;
    

    


    if (domGen === lastSweepGen && sweepUrl === lastSweepUrl && !overflowPending) { canary(); scheduleHealth(); return; }
    lastSweepUrl = sweepUrl;
    passCards = null;   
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
    

    lastSweepGen = domGen;
    overflowPending = false;
  }

  
  var pending = false;
  var mo = new MutationObserver(onMut);
  function onMut(muts) {
    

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
      if (vm.type === 'attributes' && vm.attributeName === 'class') {   
        var vt = vm.target;
        if (vt.classList && vt.classList.contains('ytf-keyword-hidden') === (vt.getAttribute('data-ytf-kw') === '1' || vt.getAttribute('data-ytf-auto') === '1')) continue;
      }
      voidMarks(vm.target);
    }
    canary();   
    

    if (CFG.disableAutoplay) killAutoplay();
    if (topicActive || CFG.hideShorts || CFG.hidePlaylist || CFG.hideMixes) {
      



      var added = 0, j, k;
      for (j = 0; j < muts.length; j++) {
        var an = muts[j].addedNodes;
        for (k = 0; an && k < an.length; k++) if (an[k].nodeType === 1) added++;
      }
      var marks = 0, overflow = false;
      beginEmptied();
      
      if (muts.length > 3000) markDirty(document.body || document.documentElement);
      for (j = 0; j < muts.length && j < 3000; j++) {
        var m = muts[j], tg = m.target;
        if (m.type === "attributes" && m.attributeName === 'class') {   
          if (tg && tg.nodeType === 1 && tg.getAttribute && (tg.getAttribute('data-ytf-kw') === '1' || tg.getAttribute('data-ytf-auto') === '1') && !tg.classList.contains('ytf-keyword-hidden')) markDirty(tg);
          continue;
        }
        if (m.type === "attributes") {   
          var mh = CFG.hideMixes && tg && tg.closest ? tg.closest(MIXHERO_SEL) : null;   
          if (m.attributeName === 'class') { if (mh && tg === mh) markDirty(mh); continue; }   
          if (mh) markDirty(mh);
          else if (tg && tg.closest && CONT_ALL && tg.closest(CONT_ALL)) { markDirty(tg); syncCard(tg); }
          continue;
        }
        if (m.type === "characterData" && tg) tg = tg.parentElement; 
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
              


              try {
                
                if (CONT_ALL && an2[k].matches && an2[k].matches(CONT_ALL)) scanCard(an2[k]);
                scanNode(an2[k]);
              } catch (e) {  }
              

              var cc = (CONT_ALL && an2[k].closest) ? an2[k].closest(CONT_ALL) : null;
              if (cc && cc !== an2[k] && !an2[k].contains(cc)) syncCard(an2[k]);
            } else { overflow = true; overflowPending = true; }
          } else if (nt !== 8) textish = true;
        }
        for (k = 0; rn2 && k < rn2.length; k++) { var rt = rn2[k].nodeType; if (rt === 1) { remEl = true; if (rn2[k].matches && CONT_ALL && rn2[k].matches(CONT_ALL)) fillDirty = true; } else if (rt !== 8) textish = true; }
        var inCard = !!(tg.closest && CONT_ALL && tg.closest(CONT_ALL));
        if (hadEl) { if (overflow || inCard) { markDirty(tg); if (inCard) syncCard(tg); } continue; }
        
        if (remEl || (textish && (inCard || (CFG.hideMixes && tg.closest && tg.closest(MIXHERO_SEL))))) { markDirty(tg); if (inCard) syncCard(tg); }
      }
    }
    endEmptied();
    var onlyAttr = true;
    for (j = 0; j < muts.length; j++) if (muts[j].type !== "attributes") { onlyAttr = false; break; }
    if (onlyAttr) return;   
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
      if (hl.zero.containers) {   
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
      canaryZero = 0; canarySent = false; canaryCleared = false; canaryAt = 0;   
      hlReset();                                                              
      saDone = false; scheduleSelAudit();                                     
      sweep();
    });
    window.addEventListener(EVENTS.pageDataUpdated, sweep);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start);
  } else {
    start();
  }
  
  ['popstate', 'hashchange'].forEach(function (ev) {
    window.addEventListener(ev, function () { if (blockedReload) { blockedReload = false; location.reload(); } });
  });
  redirectShorts();
  redirectHomeToSubs();
})();
