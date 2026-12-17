#!/usr/bin/env node
'use strict';
/* Seeded DOM fuzz over the real corpus.
 *
 * Each round takes a real captured page, mutates its DOM the way YouTube's own
 * re-renders, A/B tests and experiments do (extra wrappers, recycled nodes, unknown
 * custom elements, class churn, deep nesting, hostile text), then re-runs the same
 * checks the property test runs. The mutation must not make the filter hide the
 * player, the search box or a card it should keep, must not throw, and must finish.
 *
 * Every round is seeded, so a failure prints the seed and the mutation list that
 * reproduces it: node tests/dom-corpus/fuzz.js --seed 1234 --rounds 1
 *
 * Usage:
 *   node tests/dom-corpus/fuzz.js                       # 60 rounds over sampled pages
 *   node tests/dom-corpus/fuzz.js --rounds 500 --json /tmp/fuzz.json
 */
const fs = require('fs');
const C = require('./lib/corpus');
const H = require('./lib/harness');

const argv = process.argv.slice(2);
const val = (n, d) => { const i = argv.indexOf('--' + n); return i >= 0 ? argv[i + 1] : d; };
const ROUNDS = +val('rounds', 60);
const SEED = +val('seed', 20261215);
const JSON_OUT = val('json', null);
const SETTLE = +val('settle', 200);
const BUDGET_MS = +val('budget-ms', 2000);

function rng(seed) {
  let a = seed >>> 0;
  return () => { a = (a + 0x6D2B79F5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
}

const NOISE_TEXT = ['', '   ', '‮txet ɹǝʌǝᴚ‬', '０１２３', '🎬🎬🎬', 'ا'.repeat(40), 'a'.repeat(400), '\u200b\u200c\u200d'];

/* Each mutation gets (doc, rnd) and returns a short label or null when it could not
 * apply (an empty page has nothing to wrap). */
const MUTATIONS = [
  function wrapSubtree(doc, rnd) {
    const els = [...doc.querySelectorAll('ytm-item-section-renderer,ytm-rich-item-renderer,ytd-item-section-renderer,div')];
    if (!els.length) return null;
    const el = els[Math.floor(rnd() * els.length)];
    for (let i = 0; i < 1 + Math.floor(rnd() * 3); i++) {
      const w = doc.createElement(rnd() < 0.5 ? 'div' : 'ytm-unknown-wrapper-' + i);
      w.className = 'fz-wrap-' + i;
      el.parentNode.insertBefore(w, el);
      w.appendChild(el);
    }
    return 'wrap<' + el.tagName.toLowerCase() + '>';
  },
  function duplicateCard(doc, rnd) {
    const cards = H.cards(doc);
    if (!cards.length) return null;
    const c = cards[Math.floor(rnd() * cards.length)];
    const copy = c.cloneNode(true);
    copy.setAttribute('data-fz-clone', '1');
    c.parentNode.insertBefore(copy, c);
    return 'clone<' + c.tagName.toLowerCase() + '>';
  },
  function recycleNode(doc, rnd) {
    const cards = H.cards(doc);
    if (cards.length < 2) return null;
    const a = cards[Math.floor(rnd() * cards.length)], b = cards[Math.floor(rnd() * cards.length)];
    if (a === b || a.contains(b) || b.contains(a)) return null;
    const t = doc.createTextNode('');
    a.parentNode.replaceChild(t, a);
    b.parentNode.replaceChild(a, b);
    t.parentNode.replaceChild(b, t);
    return 'swap<' + a.tagName.toLowerCase() + '>';
  },
  function unknownTag(doc, rnd) {
    const els = [...doc.querySelectorAll('ytm-item-section-renderer,ytm-compact-video-renderer,ytd-item-section-renderer')];
    if (!els.length) return null;
    const el = els[Math.floor(rnd() * els.length)];
    const tag = 'ytm-' + ['video-with-context-renderer2', 'compact-video-renderer-v3', 'lockup-view-model', 'foo-renderer'][Math.floor(rnd() * 4)];
    const n = doc.createElement(tag);
    for (const a of el.attributes) n.setAttribute(a.name, a.value);
    while (el.firstChild) n.appendChild(el.firstChild);
    el.parentNode.replaceChild(n, el);
    return 'retag<' + tag + '>';
  },
  function classChurn(doc, rnd) {
    const els = [...doc.querySelectorAll('[class]')];
    if (!els.length) return null;
    for (let i = 0; i < 20; i++) {
      const el = els[Math.floor(rnd() * els.length)];
      const cls = (el.getAttribute('class') || '').split(/\s+/).filter(Boolean);
      const mode = Math.floor(rnd() * 3);
      if (mode === 0) cls.push('fz-' + i);
      else if (mode === 1 && cls.length) cls.splice(Math.floor(rnd() * cls.length), 1);
      else cls.reverse();
      el.setAttribute('class', cls.join(' '));
    }
    return 'class-churn';
  },
  function stripAttrs(doc, rnd) {
    const els = [...doc.querySelectorAll('[aria-label],[role],[tabindex],[data-ytf-page]')];
    if (!els.length) return null;
    for (const el of els.slice(0, 25)) el.removeAttribute(['aria-label', 'role', 'tabindex', 'data-ytf-page'][Math.floor(rnd() * 4)]);
    return 'strip-attrs';
  },
  function deepNest(doc, rnd) {
    const cards = H.cards(doc);
    if (!cards.length) return null;
    let el = cards[0];
    const depth = 20 + Math.floor(rnd() * 60);
    for (let i = 0; i < depth; i++) { const d = doc.createElement('div'); el.appendChild(d); el = d; }
    return 'nest' + depth;
  },
  function hostileText(doc, rnd) {
    const cards = H.cards(doc);
    if (!cards.length) return null;
    const a = H.assets();
    const t = cards[Math.floor(rnd() * cards.length)].querySelector(a.selectors.title.join(','));
    if (!t) return null;
    t.textContent = NOISE_TEXT[Math.floor(rnd() * NOISE_TEXT.length)];
    return 'text-noise';
  },
  function decoyCard(doc, rnd) {
    const a = H.assets();
    const tag = ['ytm-video-with-context-renderer', 'ytm-compact-video-renderer', 'ytd-video-renderer'][Math.floor(rnd() * 3)];
    const el = doc.createElement(tag);
    el.className = 'fz-decoy';
    const h = doc.createElement('h3');
    h.className = 'media-item-headline';
    h.textContent = 'decoy ' + rnd().toFixed(3);
    el.appendChild(h);
    (doc.body || doc.documentElement).appendChild(el);
    return 'decoy<' + tag + '>';
  },
  function reorderChildren(doc, rnd) {
    const els = [...doc.querySelectorAll('ytm-item-section-renderer,ytm-rich-grid-renderer,ytd-item-section-renderer')];
    if (!els.length) return null;
    const el = els[Math.floor(rnd() * els.length)];
    const kids = [...el.children];
    if (kids.length < 2) return null;
    for (const k of kids) el.appendChild(k);
    if (rnd() < 0.5) kids.reverse().forEach(k => el.appendChild(k));
    return 'reorder' + kids.length;
  },
];

async function main() {
  const rows = C.rows();
  if (!rows.length) { console.log('FAIL dom-corpus-fuzz: corpus is empty'); process.exit(1); }
  const a = H.assets();
  const toggles = Object.keys(a.flags);
  const failures = [];
  let applied = 0, slowest = 0;
  for (let r = 0; r < ROUNDS; r++) {
    const seed = (SEED + r * 7919) >>> 0;
    const rnd = rng(seed);
    const row = rows[Math.floor(rnd() * rows.length)];
    const dom = C.makeDom(row);
    const doc = dom.window.document;
    const before = H.cards(doc).length;
    const label = MUTATIONS[Math.floor(rnd() * MUTATIONS.length)](doc, rnd);
    if (!label) { dom.window.close(); continue; }
    applied++;
    const t0 = Date.now();
    const v = H.cssChecks(doc, row, toggles);
    const cssMs = Date.now() - t0;
    if (cssMs > slowest) slowest = cssMs;
    if (cssMs > BUDGET_MS) failures.push({ seed, page: row.file, label, kind: 'slow', detail: `css checks took ${cssMs} ms (budget ${BUDGET_MS})` });
    for (const x of v) failures.push({ seed, page: row.file, label, kind: x.kind, toggle: x.toggle, detail: x.detail });
    /* the JS layer on the mutated DOM: a keyword from a surviving card must still
     * remove only cards that carry it, and must not throw */
    const cards = H.cards(doc);
    if (cards.length) {
      const t = cards.find(c => H.cardText(c).title.length > 12);
      const kw = t ? H.cardText(t).title.slice(0, 40) : 'zzq-' + seed;
      const run = await H.runInjection(row, { keywords: [kw] }, { settle: SETTLE, dom });
      if (run.errors.length) failures.push({ seed, page: row.file, label, kind: 'js-error', detail: run.errors[0].slice(0, 160) });
      const got = new Set([...run.doc.querySelectorAll('.ytf-keyword-hidden')]);
      const cardsNow = H.cards(run.doc);
      /* data-ytf-cell marks a grid cell the filter owns (injection.js, the cell bookkeeping), and on
       * a Shorts shelf the hide class lands on the cell wrapper as well as on the card inside it. A
       * cell is exempt ONLY when it holds exactly one card AND that card is hidden: a cell holding
       * two cards, or holding a card that stayed visible, is a real stray hide and must be reported.
       * Do not widen this to the bare attribute, that would hide the very bug the check exists for. */
      const cellOwnsOneHiddenCard = el => {
        if (!el.hasAttribute('data-ytf-cell')) return false;
        const inside = cardsNow.filter(c => el.contains(c));
        return inside.length === 1 && H.cardHidden(inside[0], got);
      };
      const stray = [...got].filter(el => {
        const tag = el.tagName.toLowerCase();
        return !cardsNow.includes(el) && !H.isInsideAny(el, new Set(cardsNow)) &&
          !['ytm-item-section-renderer', 'ytd-item-section-renderer', 'ytm-rich-section-renderer', 'ytd-rich-section-renderer', 'ytm-rich-grid-renderer', 'grid-shelf-view-model'].includes(tag) &&
          !el.hasAttribute('data-ytf-sec') && !el.hasAttribute('data-ytf-qb') && !cellOwnsOneHiddenCard(el);
      });
      if (stray.length) failures.push({ seed, page: row.file, label, kind: 'kw-stray', detail: `hide class on <${stray[0].tagName.toLowerCase()}>` });
      const box = run.doc.querySelector('ytm-searchbox,ytd-searchbox,#search-form,input[name="search_query"]');
      if (box && H.cardHidden(box, got)) failures.push({ seed, page: row.file, label, kind: 'kw-searchbox', detail: 'search box removed' });
      run.window.close();
    }
    dom.window.close();
    if ((r + 1) % 20 === 0) console.log(`  ${r + 1}/${ROUNDS} rounds, ${failures.length} failure(s)`);
  }
  const summary = { rounds: ROUNDS, applied, seed: SEED, failures: failures.length, slowestCssMs: slowest };
  if (JSON_OUT) fs.writeFileSync(JSON_OUT, JSON.stringify({ summary, failures }, null, 1));
  for (const f of failures.slice(0, 10)) console.log(` FAIL seed=${f.seed} ${f.kind} [${f.toggle || '-'}] ${f.page} ${f.label}: ${f.detail}`);
  console.log(`dom-corpus-fuzz: ${applied} mutations over ${ROUNDS} rounds, ${failures.length} failure(s), slowest css pass ${slowest} ms`);
  console.log(failures.length ? `FAIL dom-corpus-fuzz ${failures.length}` : `PASS dom-corpus-fuzz ${applied} mutations`);
  process.exit(failures.length ? 1 : 0);
}
main().catch(e => { console.error(e); process.exit(1); });
