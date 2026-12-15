#!/usr/bin/env node
'use strict';
/* Selector gate: fails CI when a selector the app ships stops matching real pages.
 *
 * --write pins a baseline from the corpus: for a deterministic sample of pages, which
 *   selector matched which page, how many times, and how many elements each toggle
 *   hid. Commit the baseline with the corpus.
 * --check re-evaluates only the (page, selector) pairs the baseline says are live.
 *   That keeps the gate fast (a few seconds) and makes it sharp: a selector that
 *   matched on a pinned real page and now matches nothing there is drift, the exact
 *   failure the DOM regression harness exists to catch.
 *
 * Fails when: a pinned selector lost its match; a toggle that hid something now hides
 * nothing; filters.json ships a selector with no baseline row (new selector needs
 * --write after review); the baseline names a selector filters.json no longer has.
 *
 * Usage:
 *   node tests/dom-corpus/selector-gate.js --write [--per-type 3]
 *   node tests/dom-corpus/selector-gate.js --check [--json /tmp/gate.json]
 */
const fs = require('fs');
const path = require('path');
const C = require('./lib/corpus');
const H = require('./lib/harness');

const argv = process.argv.slice(2);
const val = (n, d) => { const i = argv.indexOf('--' + n); return i >= 0 ? argv[i + 1] : d; };
const WRITE = argv.includes('--write');
const CHECK = argv.includes('--check') || !WRITE;
const PER_TYPE = +val('per-type', 3);
const SEED = +val('seed', 424242);
const JSON_OUT = val('json', null);
const BASE = path.join(C.CORPUS, 'selector-baseline.json');

/* every selector the app ships: the named groups in filters.json plus each CSS rule */
function shipped() {
  const a = H.assets();
  const out = [];
  for (const [group, list] of Object.entries(a.selectors)) { if (!Array.isArray(list)) continue; for (const sel of list) if (String(sel).trim()) out.push({ kind: 'selectors.' + group, sel: String(sel).trim() }); }
  for (const r of a.rules) out.push({ kind: 'css:' + (r.gate || 'always'), sel: r.sel, gate: r.gate || null });
  const seen = new Set();
  return out.filter(x => { const k = x.kind + '\u0000' + x.sel; if (seen.has(k)) return false; seen.add(k); return true; });
}
function sample() {
  const out = [];
  for (const t of C.types()) out.push(...C.sample(C.byType(t), PER_TYPE, SEED + t.length));
  return out;
}
function pageKey(row) { return row.file; }

function write() {
  const pages = sample();
  const live = {};   // selector key -> {kind, sel, gate, hits: {page: n}}
  const dead = [];
  const toggles = {};
  const a = H.assets();
  for (const row of pages) {
    const dom = C.makeDom(row);
    const doc = dom.window.document;
    for (const s of shipped()) {
      let n = 0;
      try { n = H.matchSel(doc, s.sel).length; } catch (e) { n = -1; }
      const k = s.kind + '\u0000' + s.sel;
      if (n > 0) { (live[k] = live[k] || { kind: s.kind, sel: s.sel, gate: s.gate, hits: {} }).hits[pageKey(row)] = n; }
    }
    for (const t of Object.keys(a.flags)) {
      doc.documentElement.className = '';
      H.applyToggles(doc, row.url, [t]);
      const hid = H.hiddenFor(doc, a.flags[t]).size;
      if (hid > 0) (toggles[t] = toggles[t] || { hits: {} }).hits[pageKey(row)] = hid;
    }
    doc.documentElement.className = '';
    dom.window.close();
  }
  for (const s of shipped()) if (!live[s.kind + '\u0000' + s.sel]) dead.push({ kind: s.kind, sel: s.sel, gate: s.gate });
  const baseline = {
    note: 'Pinned by tests/dom-corpus/selector-gate.js --write. Each row lists the pinned pages where the selector matched. --check fails when one of them stops matching.',
    generated: new Date().toISOString().slice(0, 10),
    corpus: { pages: C.rows().length, sample: pages.length, perType: PER_TYPE, byType: pages.reduce((m, r) => (m[r.type] = (m[r.type] || 0) + 1, m), {}) },
    samples: pages.map(pageKey),
    live: Object.values(live),
    toggles,
    dead,
  };
  fs.writeFileSync(BASE, JSON.stringify(baseline, null, 1) + '\n');
  console.log(`wrote ${path.relative(C.ROOT, BASE)}: ${baseline.live.length} live selectors over ${pages.length} pages, ${dead.length} with no match in the sample, ${Object.keys(toggles).length} toggles hiding something`);
}

function check() {
  if (!fs.existsSync(BASE)) { console.log('FAIL dom-corpus-gate: no baseline; run --write and commit tests/dom-corpus/selector-baseline.json'); process.exit(1); }
  const base = JSON.parse(fs.readFileSync(BASE, 'utf8'));
  const rows = new Map(C.rows().map(r => [r.file, r]));
  const problems = [];
  const perPage = new Map();   // page -> [{kind, sel, min}]
  for (const row of base.live) for (const [page, n] of Object.entries(row.hits)) {
    if (!perPage.has(page)) perPage.set(page, []);
    perPage.get(page).push({ kind: row.kind, sel: row.sel, min: 1, was: n });
  }
  let checkedPairs = 0;
  for (const [page, sels] of perPage) {
    const row = rows.get(page);
    if (!row) { problems.push({ kind: 'missing-page', page, detail: 'pinned page is gone from the corpus' }); continue; }
    const dom = C.makeDom(row);
    const doc = dom.window.document;
    for (const s of sels) {
      let n = 0;
      try { n = H.matchSel(doc, s.sel).length; } catch (e) { n = 0; }
      checkedPairs++;
      if (n < s.min) problems.push({ kind: 'lost', page, sel: s.sel, detail: `${s.sel} matched ${s.was} before, ${n} now` });
    }
    dom.window.close();
  }
  /* toggles that hid something must still hide something */
  for (const [t, info] of Object.entries(base.toggles)) {
    const pages = Object.keys(info.hits);
    let best = 0;
    for (const page of pages.slice(0, 4)) {
      const row = rows.get(page);
      if (!row) continue;
      const dom = C.makeDom(row);
      const doc = dom.window.document;
      H.applyToggles(doc, row.url, [t]);
      best = Math.max(best, H.hiddenFor(doc, H.assets().flags[t]).size);
      doc.documentElement.className = '';
      dom.window.close();
    }
    if (best === 0) problems.push({ kind: 'toggle-dead', page: pages[0], sel: t, detail: `toggle ${t} hid elements on ${pages.length} pinned page(s) before, hides nothing now` });
  }
  /* filters.json vs baseline: a new selector needs a --write review */
  const baseKeys = new Set([...base.live, ...(base.dead || [])].map(x => x.kind + '\u0000' + x.sel));
  for (const s of shipped()) if (!baseKeys.has(s.kind + '\u0000' + s.sel)) problems.push({ kind: 'unbaselined', page: '-', sel: s.sel, detail: `new selector ${s.kind} ${s.sel}: run --write and review the baseline` });
  const shippedKeys = new Set(shipped().map(s => s.kind + '\u0000' + s.sel));
  for (const x of base.live) if (!shippedKeys.has(x.kind + '\u0000' + x.sel)) problems.push({ kind: 'stale-baseline', page: '-', sel: x.sel, detail: `baseline row for a selector filters.json no longer ships (${x.kind})` });
  const summary = { pages: perPage.size, pairs: checkedPairs, toggles: Object.keys(base.toggles).length, problems: problems.length };
  if (JSON_OUT) fs.writeFileSync(JSON_OUT, JSON.stringify({ summary, problems }, null, 1));
  for (const p of problems.slice(0, 12)) console.log(` FAIL ${p.kind} ${p.page} ${p.sel}: ${p.detail}`);
  if (problems.length > 12) console.log(` ... ${problems.length - 12} more (see --json)`);
  console.log(`dom-corpus-gate: ${perPage.size} pinned pages, ${checkedPairs} (page,selector) pairs, ${summary.toggles} toggles, ${problems.length} problem(s)`);
  console.log(problems.length ? `FAIL dom-corpus-gate ${problems.length}` : `PASS dom-corpus-gate ${checkedPairs} pairs on ${perPage.size} pages`);
  process.exit(problems.length ? 1 : 0);
}
if (WRITE) write(); else if (CHECK) check();
