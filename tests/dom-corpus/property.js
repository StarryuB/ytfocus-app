#!/usr/bin/env node
'use strict';
/* Property test over the real DOM corpus.
 *
 * Properties, per captured page:
 *   P1 scope     a toggle that belongs to another page type hides nothing here
 *   P2 protect   no toggle hides the player, the search box, the header, the app
 *                root or the bottom bar, and none hides something that contains one
 *   P3 cards     a toggle that is not about cards removes no result card; a toggle
 *                that is about one kind of card (Shorts, Mix, playlist) removes no
 *                other kind
 *   P4 keywords  with a keyword set, a card is removed exactly when its own title or
 *                channel contains a keyword (oracle computed from the page text),
 *                nothing outside a card or a section is touched, the search box
 *                survives, and the injected script throws nothing
 *
 * Usage:
 *   node tests/dom-corpus/property.js                     # sample: 6 pages per type
 *   node tests/dom-corpus/property.js --full              # every page in the corpus
 *   node tests/dom-corpus/property.js --per-type 20 --seed 7 --json /tmp/p.json
 */
const fs = require('fs');
const C = require('./lib/corpus');
const H = require('./lib/harness');

const argv = process.argv.slice(2);
const has = n => argv.includes('--' + n);
const val = (n, d) => { const i = argv.indexOf('--' + n); return i >= 0 ? argv[i + 1] : d; };
const PER_TYPE = +val('per-type', 6);
const SEED = +val('seed', 11);
const FULL = has('full');
const JSON_OUT = val('json', null);
const SETTLE = +val('settle', 320);
/* findings that are real and not fixed yet: reported as KNOWN, never as a pass */
function knownIssues() {
  const f = require('path').join(__dirname, 'known-issues.txt');
  if (!fs.existsSync(f)) return [];
  return fs.readFileSync(f, 'utf8').split('\n').filter(l => l.trim() && !l.startsWith('#')).map(l => {
    const [page, kind, reason] = l.split('\t');
    return { page: (page || '').trim(), kind: (kind || '').trim(), reason: (reason || '').trim(), used: false };
  });
}

function pick() {
  const out = [];
  for (const t of C.types()) out.push(...(FULL ? C.byType(t) : C.sample(C.byType(t), PER_TYPE, SEED + t.length)));
  return out;
}

/* ---- keyword oracle: the decision this harness says the page text implies ---- */
function oracleHidden(cards, keywords) {
  const kws = keywords.map(H.norm).filter(Boolean);
  const hid = new Set();
  for (const c of cards) {
    const { title, channel } = H.cardText(c);
    const t = H.norm(title), ch = H.norm(channel);
    if (kws.some(k => (t && t.indexOf(k) >= 0) || (ch && ch.indexOf(k) >= 0))) hid.add(c);
  }
  return hid;
}
const KEYWORD_TARGETS = new Set(['ytm-item-section-renderer', 'ytd-item-section-renderer', 'ytm-rich-section-renderer', 'ytd-rich-section-renderer', 'ytm-rich-grid-renderer', 'grid-shelf-view-model', 'ytm-shorts-shelf-renderer', 'ytd-rich-shelf-renderer', 'ytm-reel-shelf-renderer', 'ytd-reel-shelf-renderer']);

async function pageChecks(row) {
  const v = [];
  const a = H.assets();
  const toggles = Object.keys(a.flags);
  const dom = C.makeDom(row);
  const doc = dom.window.document;
  for (const x of H.cssChecks(doc, row, toggles)) v.push(Object.assign({ page: row.file }, x));

  /* keyword layer: an absent keyword must remove nothing; a real title must remove
   * exactly the cards whose own text contains it */
  const firstCards = H.cards(doc);
  if (firstCards.length) {
    const absent = 'zzq' + row.sha256.slice(0, 6);
    const withTitle = firstCards.find(c => H.cardText(c).title.length > 12);
    const kws = [absent];
    if (withTitle) kws.push(H.cardText(withTitle).title.slice(0, 60));
    const run = await H.runInjection(row, { keywords: kws }, { settle: SETTLE });
    if (run.errors.length) v.push({ page: row.file, kind: 'js-error', toggle: '-', detail: run.errors[0].slice(0, 160) });
    /* identity matters: the oracle and the check must look at the same document the
     * script ran in */
    const allCards = H.cards(run.doc);
    const got = new Set([...run.doc.querySelectorAll('.ytf-keyword-hidden')]);
    /* Documented rule (README, "How it works"): a search query that contains a blocked
     * word hides the whole results set. On such a page every card is hidden on purpose,
     * so the oracle flips: all cards hidden is correct, any card left visible is not. */
    const query = (() => { try { return new URL(row.url).searchParams.get('search_query') || ''; } catch (e) { return ''; } })();
    const queryBlocked = /\/results/.test(row.url) && kws.some(k => query && H.norm(query).indexOf(H.norm(k)) >= 0);
    const cardsGot = allCards.filter(c => H.cardHidden(c, got));
    const want = oracleHidden(allCards, kws);
    const wrongHide = queryBlocked ? [] : cardsGot.filter(c => !want.has(c));
    const missed = queryBlocked ? allCards.filter(c => !cardsGot.includes(c)) : [...want].filter(c => !cardsGot.includes(c));
    if (wrongHide.length) v.push({ page: row.file, kind: 'kw-false-positive', toggle: '-', detail: `hid ${wrongHide.length} card(s) whose text has no keyword: "${H.cardText(wrongHide[0]).title.slice(0, 60)}"` });
    if (missed.length) v.push({ page: row.file, kind: 'kw-miss', toggle: '-', detail: `${missed.length} card(s) contain the keyword but stayed: "${H.cardText(missed[0]).title.slice(0, 60)}"` });
    /* nothing but cards and their sections may carry the hide class */
    /* data-ytf-cell marks a grid cell the filter owns; a cell is exempt ONLY when it holds exactly
     * one card and that card is hidden. A cell with two cards, or with a card that stayed visible,
     * is a real stray hide. Do not widen this to the bare attribute. */
    const cellOwnsOneHiddenCard = el => {
      if (!el.hasAttribute('data-ytf-cell')) return false;
      const inside = allCards.filter(c => el.contains(c));
      return inside.length === 1 && H.cardHidden(inside[0], got);
    };
    const stray = [...got].filter(el => !allCards.includes(el) && !H.isInsideAny(el, new Set(allCards)) && !KEYWORD_TARGETS.has(el.tagName.toLowerCase()) && !el.hasAttribute('data-ytf-sec') && !el.hasAttribute('data-ytf-qb') && !cellOwnsOneHiddenCard(el));
    if (stray.length) v.push({ page: row.file, kind: 'kw-stray', toggle: '-', detail: `hide class on <${stray[0].tagName.toLowerCase()}> ${(stray[0].className || '').toString().slice(0, 60)}` });
    const box = run.doc.querySelector('ytm-searchbox,ytd-searchbox,#search-form,input[name="search_query"]');
    if (box && (box.classList.contains('ytf-keyword-hidden') || H.isInsideAny(box, got))) v.push({ page: row.file, kind: 'kw-searchbox', toggle: '-', detail: 'search box removed by the keyword layer' });
    if (!box) v.push({ page: row.file, kind: 'kw-no-searchbox', toggle: '-', detail: 'page has no search box: keyword check is weaker here' });
    dom.window.close();
    return { v, cards: allCards.length, keywordCards: cardsGot.length };
  }
  dom.window.close();
  return { v, cards: 0, keywordCards: 0 };
}

(async () => {
  const pages = pick();
  if (!pages.length) { console.log('FAIL dom-corpus-property: corpus is empty (run capture.mjs)'); process.exit(1); }
  let checks = 0, cards = 0, kw = 0;
  const violations = [];
  const t0 = Date.now();
  for (const row of pages) {
    const r = await pageChecks(row);
    cards += r.cards; kw += r.keywordCards;
    checks += 2 + (r.cards ? 4 : 0);
    violations.push(...r.v);
  }
  const known = knownIssues();
  const knownHits = [];
  const rest = [];
  for (const v of violations) {
    const k = known.find(x => x.page === v.page && x.kind === v.kind);
    if (k) { k.used = true; knownHits.push(v); } else rest.push(v);
  }
  for (const k of known) if (!k.used) console.log(` STALE known-issue ${k.page} ${k.kind}: no longer reproduced, remove the line`);
  for (const v of knownHits) console.log(` KNOWN ${v.kind} ${v.page}: ${v.detail}`);
  violations.length = 0;
  violations.push(...rest);
  const byKind = {};
  for (const x of violations) byKind[x.kind] = (byKind[x.kind] || 0) + 1;
  const summary = { pages: pages.length, full: FULL, cards, keywordCards: kw, checks, violations: violations.length, known: knownHits.length, byKind, ms: Date.now() - t0 };
  if (JSON_OUT) fs.writeFileSync(JSON_OUT, JSON.stringify({ summary, violations }, null, 1));
  for (const x of violations.slice(0, 12)) console.log(` FAIL ${x.kind} [${x.toggle}] ${x.page}: ${x.detail}`);
  if (violations.length > 12) console.log(` ... ${violations.length - 12} more (see --json)`);
  console.log(`dom-corpus-property: ${pages.length} pages, ${cards} cards, ${checks} checks, ${violations.length} violation(s) in ${((Date.now() - t0) / 1000).toFixed(1)}s`);
  console.log(violations.length ? `FAIL dom-corpus-property ${JSON.stringify(byKind)}` : `PASS dom-corpus-property ${pages.length} pages ${checks} checks, ${knownHits.length} known issue(s)`);
  process.exit(violations.length ? 1 : 0);
})();
