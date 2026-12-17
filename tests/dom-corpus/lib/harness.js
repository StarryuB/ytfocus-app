'use strict';
/* Shared DOM-corpus harness: the assets the app ships, the CSS rule table, the
 * page model, and the checks the property test, the fuzz test and the selector
 * gate all run.
 *
 * Two layers are tested separately, the way the app splits them:
 *   CSS layer  - filters.json/injection.css gated by a class on <html>. This is
 *                where a selector that is too broad hides something it should not.
 *   JS layer   - injection.js decides which cards to remove (keywords, topics,
 *                Shorts-only sections) and adds ytf-keyword-hidden.
 * The harness never reads the app's own tests: the oracle for a keyword decision is
 * computed here from the page text, so a broken matcher cannot agree with itself. */
const fs = require('fs');
const path = require('path');
const { ROOT, makeDom } = require('./corpus');

const cache = {};
function assets(root = ROOT) {
  if (cache[root]) return cache[root];
  const filters = JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8'));
  const css = fs.readFileSync(path.join(root, 'app', 'src', 'main', 'assets', 'injection.css'), 'utf8');
  const js = fs.readFileSync(path.join(root, 'app', 'src', 'main', 'assets', 'injection.js'), 'utf8');
  const flags = {};
  const fm = js.match(/var FLAGS = \{([\s\S]*?)\n  \};/);
  if (fm) for (const m of fm[1].matchAll(/(\w+)\s*:\s*'([\w-]+)'/g)) flags[m[1]] = m[2];
  cache[root] = { filters, css, js, flags, selectors: filters.selectors, rules: parseRules(css) };
  return cache[root];
}

/* A CSS rule list, one entry per (gate, selector) pair. The gate is the class on
 * <html> that turns the rule on ('ytf-hide-comments'), or null for a rule that is
 * always on (the keyword layer's own class). */
function splitTop(s) {
  const out = [];
  let d = 0, cur = '';
  for (const ch of s) {
    if ('(['.includes(ch)) d++;
    else if (')]'.includes(ch)) d--;
    if (ch === ',' && d === 0) { out.push(cur); cur = ''; } else cur += ch;
  }
  out.push(cur);
  return out.map(x => x.trim()).filter(Boolean);
}
function parseRules(css) {
  const clean = css.replace(/\/\*[\s\S]*?\*\//g, '');
  const rules = [];
  for (const m of clean.matchAll(/([^{}]+)\{([^}]*)\}/g)) {
    const hides = /display\s*:\s*none/.test(m[2]);
    for (const sel of splitTop(m[1])) {
      if (sel.startsWith('@')) continue;
      const g = sel.match(/^html\.([A-Za-z0-9_-]+)/);
      rules.push({ gate: g ? g[1] : null, sel: g ? sel.slice(g[0].length).trim() || sel : sel, full: sel, hides });
    }
  }
  return rules;
}

/* injection.js decides the page type from the path; mirror it here so the CSS
 * rules gated on [data-ytf-page] are evaluated the way the app evaluates them. */
function pageTypeOf(url) {
  let p = '/';
  try { p = new URL(url).pathname; } catch (e) { /* keep '/' */ }
  if (p === '/' || p === '') return 'home';
  if (p.indexOf('/feed/subscriptions') === 0) return 'subscriptions';
  if (p.indexOf('/feed/explore') === 0 || p.indexOf('/feed/trending') === 0) return 'explore';
  return 'other';
}

/* Turn on a set of toggles the way injection.js does: a class per toggle on <html>
 * plus data-ytf-page. Nothing else is simulated. */
function applyToggles(doc, url, toggleNames) {
  const a = assets();
  const root = doc.documentElement;
  for (const t of toggleNames) { const cls = a.flags[t]; if (cls) root.classList.add(cls); }
  root.setAttribute('data-ytf-page', pageTypeOf(url));
  return root;
}

/* querySelectorAll with :has() rewritten to a post-filter. jsdom evaluates :has()
 * by scanning every descendant of every candidate, which is minutes per page on a
 * real capture; this is the same relation computed once per candidate. Only the
 * simple forms used by injection.css are handled (:has(X), :not(:has(X))). */
function matchSel(doc, sel) {
  const has = [], notHas = [];
  const base = String(sel)
    .replace(/:not\(:has\(([^()]*)\)\)/g, (m, x) => { notHas.push(x); return ''; })
    .replace(/:has\(([^()]*)\)/g, (m, x) => { has.push(x); return ''; });
  if (!has.length && !notHas.length) return [...doc.querySelectorAll(sel)];
  let els;
  try { els = [...doc.querySelectorAll(base.trim() || '*')]; } catch (e) { return []; }
  return els.filter(el => has.every(x => { try { return !!el.querySelector(x); } catch (e) { return false; } })
    && notHas.every(x => { try { return !el.querySelector(x); } catch (e) { return true; } }));
}

/* Every element the given gate hides, as a Set. Rules are matched once and cached
 * per document, because one page is checked against many toggles. */
function hiddenFor(doc, gate, cache) {
  const a = assets();
  const key = gate || '__always__';
  if (cache && cache.has(key)) return cache.get(key);
  const out = new Set();
  for (const r of a.rules) {
    if (!r.hides) continue;
    if ((r.gate || '__always__') !== key) continue;
    let hits;
    try { hits = matchSel(doc, r.sel); } catch (e) { continue; }
    for (const el of hits) out.add(el);
  }
  if (cache) cache.set(key, out);
  return out;
}

/* ---------- the card model ----------
 * Cards are what the filter removes: the container selectors the app ships. */
/* Surfaces the filter judges as cards that the product's container list does not
 * name. The channel page's featured video is one: the keyword layer hides it by its
 * title, and scoring it as "not a card" made a correct hide look like a stray hide
 * (channel-letsgetrusty-shorts, 2026-12-17). Kept in the corpus, not in
 * filters/filters.json, because it changes what the harness scores, not what the
 * app does. */
const EXTRA_CARD_SELECTORS = ['ytm-channel-featured-video-renderer'];
function cards(doc) {
  const a = assets();
  const sel = (a.selectors.containers || []).concat(EXTRA_CARD_SELECTORS).filter(Boolean).join(',');
  if (!sel) return [];
  try { return matchSel(doc, sel); } catch (e) { return []; }
}
/* An ad card is a card too. Measured 2026-12-17 on the desktop Explore capture: the
 * in-feed ads there are ordinary yt-lockup-view-model cards sitting INSIDE
 * <ytd-ad-slot-renderer> > <ytd-in-feed-ad-layout-renderer> and carrying a "Sponsored"
 * badge. The ad slot is the card's ancestor, not its descendant, so the test is closest(). */
const AD_MARKERS = 'ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,ytd-promoted-sparkles-web-renderer,ytd-display-ad-renderer,ytd-promoted-video-renderer,ytm-promoted-sparkles-web-renderer';
function cardKind(el) {
  try { if (el.closest && el.closest(AD_MARKERS)) return 'ad'; } catch (e) { /* bad selector */ }
  const tag = el.tagName.toLowerCase();
  const links = [...el.querySelectorAll('a[href]')].map(a => a.getAttribute('href') || '');
  const href = links[0] || '';
  const any = links.join(' ');
  if (/\/shorts\//.test(any) || tag.indexOf('shorts-lockup') >= 0 || tag.indexOf('reel') >= 0) return 'shorts';
  if (/[?&]list=RD/.test(any)) return 'mix';
  if (/\/playlist\?list=/.test(any) || (tag.indexOf('playlist-renderer') >= 0 && !/\/watch\?/.test(any))) return 'playlist';
  if (tag.indexOf('channel-renderer') >= 0 || /^\/(@|channel\/|c\/|user\/)/.test(href)) return 'channel';
  return 'video';
}
function textOf(el, sels) {
  for (const s of sels || []) {
    try { const n = el.querySelector(s); if (n) { const t = (n.textContent || '').trim(); if (t) return t; } } catch (e) { /* bad selector */ }
  }
  return '';
}
function cardText(el) {
  const a = assets();
  return { title: textOf(el, a.selectors.title), channel: textOf(el, a.selectors.channel) };
}
/* Same folding the app documents: lowercase, accents dropped, đ -> d. */
function norm(s) {
  return String(s || '').replace(/[\u200b-\u200d\ufeff]/g, '').normalize('NFKD').replace(/[\u0300-\u036f]/g, '')
    .replace(/[đĐðÐ]/g, 'd').toLowerCase().replace(/\s+/g, ' ').trim();
}

/* ---------- protected elements ----------
 * Hiding any of these, or hiding something that contains one, breaks the page.
 * `except` lists the toggles whose job it is to hide that element. */
const PROTECTED = [
  { sel: 'html', why: 'page root' },
  { sel: 'body', why: 'page body' },
  { sel: 'ytm-app,ytd-app,ytmusic-app', why: 'app root' },
  { sel: 'ytm-searchbox,ytd-searchbox,#search-form,form[role="search"],input[name="search_query"]', why: 'search box', except: ['hideHeader'] },
  /* A card's thumbnail preview is a player element too: YouTube puts
   * <div id="player" class="player-api player-size inline-on-thumbnail"> inside
   * <ytm-video-preview> inside an ordinary feed card, and hiding the card takes it
   * with it. `notIn` names the DOM markers that make a player a preview rather than
   * the video the user is watching (measured on home-root-m20, 2026-12-17: the
   * preview's <video> had readyState 0 and an empty currentSrc). */
  { sel: 'ytm-player,#player,ytm-player-container,.html5-video-player,ytd-player', why: 'video player', notIn: 'ytm-video-preview,.player-api.inline-on-thumbnail' },
  { sel: 'ytm-header,ytd-masthead', why: 'header', except: ['hideHeader'] },
  { sel: 'ytm-pivot-bar-renderer', why: 'bottom bar', except: ['hideShorts', 'hideExplore', 'hideSubscriptions'] },
];
/* Toggles whose purpose includes removing result cards, and the card kinds each may
 * remove. Any other toggle that removes a card is a selector that is too broad. */
const CARD_TOGGLES = {
  hideHome: null,          // may remove the whole feed, any kind
  hideShorts: ['shorts'],
  hideMixes: ['mix'],
  hidePlaylist: ['playlist'],
  hideRecommended: null,   // the related shelf, any kind
  hideSidebar: null,       // the desktop secondary column, any kind
  hideExplore: null,
  hideSubscriptions: null,
  hideInapt: ['ad'],      // the ad/inapt toggle: an ad card may go, an organic card may not
};
/* Page types where a toggle must do nothing at all: the rule exists for another
 * page, and matching here means a selector leaked out of its page. */
const INERT_ON = {
  hideHome: ['search', 'watch', 'channel', 'shorts', 'playlist', 'music', 'embed', 'hashtag'],
  hideComments: ['search', 'home', 'channel', 'shorts', 'playlist', 'music', 'hashtag'],
  hideChat: ['search', 'home', 'channel', 'shorts', 'playlist', 'music', 'hashtag', 'embed'],
  hideSidebar: ['search', 'home', 'channel', 'shorts', 'playlist', 'music', 'hashtag', 'embed'],
  hidePlaylist: ['search', 'home', 'channel', 'shorts', 'music', 'hashtag', 'embed'],
  hideFundraiser: ['search', 'home', 'channel', 'shorts', 'playlist', 'music', 'hashtag', 'embed'],
  hideMixes: ['home', 'channel', 'shorts', 'music', 'hashtag', 'embed'],
  hideMerch: ['search', 'home', 'channel', 'shorts', 'playlist', 'music', 'hashtag', 'embed'],
  hideEndscreen: ['search', 'home', 'channel', 'shorts', 'playlist', 'music', 'hashtag', 'embed'],
  hideEndcards: ['search', 'home', 'channel', 'shorts', 'playlist', 'music', 'hashtag', 'embed'],
};

function containsProtected(el, toggle) {
  for (const p of PROTECTED) {
    if (p.except && p.except.includes(toggle)) continue;
    let inner = null;
    try { inner = el.matches(p.sel) ? el : el.querySelector(p.sel); } catch (e) { inner = null; }
    if (!inner) continue;
    if (p.notIn) {
      let preview = false;
      try { preview = !!(inner.closest && inner.closest(p.notIn)) || !!(el.closest && el.closest(p.notIn)); } catch (e) { preview = false; }
      if (preview) continue;
    }
    return p.why;
  }
  return null;
}

/* ---------- the CSS-layer checks for one page ----------
 * Returns a list of violations, each {kind, toggle, detail}. Empty = clean. */
function cssChecks(doc, row, toggles) {
  const a = assets();
  const out = [];
  const ruleCache = new Map();
  const allCards = cards(doc);
  const type = row.type;
  for (const t of toggles) {
    if (!a.flags[t]) continue;
    doc.documentElement.className = '';
    applyToggles(doc, row.url, [t]);
    const hidden = hiddenFor(doc, a.flags[t], ruleCache);
    if (!hidden.size) continue;
    if ((INERT_ON[t] || []).includes(type)) {
      /* panel-container is the shared host for every engagement panel (comments, description,
       * queue) and is an EMPTY element on every page until one opens: hiding the empty host
       * removes nothing a user can see. The 1.0 CSS hides it under hidePlaylist for the
       * mobile queue panel (injection.css line 39, capture 2026-12-12). An empty host is not
       * an out-of-scope hide; a populated one would be, and that is still a violation. */
      const offenders = [...hidden].filter(el => !(t === 'hidePlaylist' && el.tagName.toLowerCase() === 'panel-container' && el.children.length === 0));
      if (offenders.length) {
        const first = offenders[0];
        out.push({ kind: 'inert', toggle: t, detail: `${type}: hid ${offenders.length} element(s), first <${first.tagName.toLowerCase()}> ${first.className || ''}`.trim() });
      }
    }
    for (const el of hidden) {
      const prot = containsProtected(el, t);
      if (prot) { out.push({ kind: 'protected', toggle: t, detail: `hid <${el.tagName.toLowerCase()}> which contains the ${prot}` }); break; }
    }
    const hiddenCards = allCards.filter(c => hidden.has(c) || (hidden.has(c.parentElement) ? false : isInsideAny(c, hidden)));
    if (hiddenCards.length) {
      const kinds = CARD_TOGGLES[t];
      if (kinds === undefined) {
        out.push({ kind: 'cards', toggle: t, detail: `removed ${hiddenCards.length} result card(s) on ${type}: <${hiddenCards[0].tagName.toLowerCase()}>` });
      } else if (kinds) {
        const wrong = hiddenCards.filter(c => !kinds.includes(cardKind(c)));
        if (wrong.length) out.push({ kind: 'cards', toggle: t, detail: `removed ${wrong.length} card(s) of the wrong kind (${cardKind(wrong[0])}) on ${type}` });
      }
    }
  }
  doc.documentElement.className = '';
  return out;
}
function isInsideAny(el, set) { for (let p = el.parentElement; p; p = p.parentElement) if (set.has(p)) return true; return false; }

/* ---------- the JS layer ----------
 * Run the real injection.js in the page with a config, then check what it removed. */
const sleep = ms => new Promise(r => setTimeout(r, ms));
async function runInjection(row, cfg, opts = {}) {
  const a = assets();
  /* opts.dom lets a caller run the script in a document it already mutated: the
   * identity of the elements it hid then matches the caller's own node list */
  const dom = opts.dom || makeDom(row);
  const w = dom.window;
  const errors = [];
  w.addEventListener('error', e => errors.push(String(e.message || e)));
  const SELJ = JSON.stringify(a.selectors);
  const full = Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: false }, cfg);
  try {
    w.eval(a.js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(full)));
  } catch (e) { errors.push(String(e && e.message || e)); }
  await sleep(opts.settle == null ? 320 : opts.settle);
  return { dom, doc: w.document, window: w, errors };
}

/* A card counts as removed when the filter hid it, hid a wrapper above it, or hid a
 * container inside it: YouTube nests one container renderer inside another on some
 * channel pages (a ytm-compact-video-renderer inside a ytm-rich-item-renderer), and the
 * filter judges the inner one, which removes the title the user sees. */
function cardHidden(card, hiddenSet) {
  if (hiddenSet.has(card) || isInsideAny(card, hiddenSet)) return true;
  for (const el of card.querySelectorAll('*')) if (hiddenSet.has(el)) return true;
  return false;
}

/* Elements whose whole job is to hold cards: hiding one of these is hiding the
 * cards inside it, so the stray check lets them through. */
const KEYWORD_TARGETS = new Set(['ytm-item-section-renderer', 'ytd-item-section-renderer', 'ytm-rich-section-renderer', 'ytd-rich-section-renderer', 'ytm-rich-grid-renderer', 'grid-shelf-view-model', 'ytm-shorts-shelf-renderer', 'ytd-rich-shelf-renderer', 'ytm-reel-shelf-renderer', 'ytd-reel-shelf-renderer']);

/* A keyword taken from page text has to survive the app's own operator syntax, or
 * the test measures the parser instead of the filter: " !" starts an exclusion
 * (injection.js parseKw), and NFKC turns "‼" into "!!", so a title like
 * "Best Of !! Part 2" carries an exclusion that stops it matching its own card.
 * "=" (whole word) and "^" (starts with) are the other two operators. Same rule as
 * oracle-sweep.js safeKeyword(), which learned it first. */
function safeKeyword(title) {
  let t = String(title || '').normalize('NFKC');
  const cut = t.search(/\s+[!\u203C]/);
  if (cut >= 0) t = t.slice(0, cut);
  t = t.trim();
  if (/^[=^]/.test(t)) return '';
  return t.slice(0, 60);
}

/* The app blanks a page on purpose: a blocked video opened by link gets
 * html.ytf-blocked AND #ytf-unavailable. The two must arrive together. The class
 * alone is a page hidden with nothing telling the user why; the overlay alone is a
 * message sitting on a page that is still live. Card scoring means nothing in a
 * blocked page: the app replaced the page instead of hiding cards. */
function pageBlockState(doc) {
  const el = doc && doc.documentElement;
  const cls = !!(el && el.classList && el.classList.contains('ytf-blocked'));
  const overlay = !!(doc && doc.getElementById && doc.getElementById('ytf-unavailable'));
  return { cls, overlay, blocked: cls && overlay, inconsistent: cls !== overlay };
}

/* Nothing but cards and their sections may carry the hide class. Exemptions, each
 * narrow: a card, anything inside a card, a section renderer, the filter's own
 * grid cell (data-ytf-cell), and any wrapper that holds exactly one card and hid
 * it. A wrapper holding two cards, or holding a card that stayed visible, is a
 * real stray hide and still fails. */
function keywordStray(allCards, got) {
  const set = new Set(allCards);
  const ownsOneHiddenCard = el => {
    const inside = allCards.filter(c => el.contains(c));
    if (inside.length !== 1) return false;
    /* The card must be hidden by itself, not merely because this wrapper is: a
     * wrapper hidden with its card left untouched is the stray hide this check
     * exists to catch. */
    const c = inside[0];
    if (c.classList.contains('ytf-keyword-hidden')) return true;
    for (const n of c.querySelectorAll('*')) if (got.has(n)) return true;
    return false;
  };
  return [...got].filter(el => !set.has(el) && !isInsideAny(el, set) &&
    !KEYWORD_TARGETS.has(el.tagName.toLowerCase()) &&
    !el.hasAttribute('data-ytf-sec') && !el.hasAttribute('data-ytf-qb') &&
    !ownsOneHiddenCard(el));
}

module.exports = {
  assets, matchSel, cardHidden, parseRules, pageTypeOf, applyToggles, hiddenFor, cards, cardKind, cardText, norm,
  PROTECTED, CARD_TOGGLES, INERT_ON, KEYWORD_TARGETS, containsProtected, cssChecks, isInsideAny, runInjection, sleep,
  safeKeyword, pageBlockState, keywordStray,
};
