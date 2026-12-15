#!/usr/bin/env node
'use strict';
/* Selector-group coverage over the real DOM corpus: which group is dead on which page
 * type, and a test that goes red when a group that used to match real pages of a type
 * stops matching any of them.
 *
 * A "group" is one named list in filters/filters.json (selectors.containers,
 * selectors.title, ...). For every page the group is matched once and counted as a
 * whole, so a group whose selectors were all renamed by YouTube reads 0 here even
 * though each individual selector still "exists".
 *
 * Memory: a jsdom document of a real page holds tens of MB and is not released
 * promptly, so a full corpus run does not fit in one process. Collect in shards and
 * merge:
 *
 *   node --expose-gc tests/dom-corpus/group-coverage.js --collect --shard 0/10 --out /tmp/gc-0.json
 *   ... shard 1/10 ... 9/10 ...
 *   node tests/dom-corpus/group-coverage.js --merge-shards /tmp/gc-0.json,/tmp/gc-1.json --write
 *   node tests/dom-corpus/group-coverage.js --merge-shards ... --check
 *   node tests/dom-corpus/group-coverage.js --table
 *   node tests/dom-corpus/group-coverage.js --table --md docs/SELECTOR-GROUP-COVERAGE.md
 *
 * A single process can still do a sample: --collect --per-type 12 --write.
 */
const fs = require('fs');
const path = require('path');
const C = require('./lib/corpus');
const H = require('./lib/harness');

const argv = process.argv.slice(2);
const has = n => argv.includes('--' + n);
const val = (n, d) => { const i = argv.indexOf('--' + n); return i >= 0 ? argv[i + 1] : d; };
const BASE = path.join(C.CORPUS, 'group-baseline.json');
const JSON_OUT = val('json', null);
const MD_OUT = val('md', null);
const OUT = val('out', null);
const PER_TYPE = +val('per-type', 0);
const TYPES = (val('types', '') || '').split(',').filter(Boolean);
const SHARD = val('shard', null);            // "i/n"
const SHARDS = (val('merge-shards', '') || '').split(',').filter(Boolean);

const groups = () => Object.keys(H.assets().selectors).filter(g => (H.assets().selectors[g] || []).length);
const toggleNames = () => Object.keys(H.assets().flags);

/* one page -> the number of distinct elements each group matched, and the number of
 * elements each toggle hides */
function measure(row) {
  const dom = C.makeDom(row);
  const doc = dom.window.document;
  const a = H.assets();
  const out = { groups: {}, toggles: {}, cards: H.cards(doc).length };
  for (const g of groups()) {
    const set = new Set();
    for (const sel of a.selectors[g]) {
      try { for (const el of H.matchSel(doc, sel)) set.add(el); } catch (e) { /* invalid selector matches nothing */ }
    }
    out.groups[g] = set.size;
  }
  for (const t of toggleNames()) {
    doc.documentElement.className = '';
    H.applyToggles(doc, row.url, [t]);
    out.toggles[t] = H.hiddenFor(doc, a.flags[t]).size;
  }
  doc.documentElement.className = '';
  dom.window.close();
  return out;
}

function emptyAgg(pages) {
  const a = { pages, cardPages: 0, groups: {}, toggles: {} };
  for (const g of groups()) a.groups[g] = { matched: 0, zero: 0, zeroCard: 0, zeroEmpty: 0, min: null, max: 0, sampleZero: null, sampleZeroCard: null, sampleMatched: null };
  for (const t of toggleNames()) a.toggles[t] = { matched: 0, zero: 0, min: null, max: 0, sampleZero: null, sampleMatched: null };
  return a;
}
function addPage(agg, row, m) {
  if (m.cards > 0) agg.cardPages++;
  for (const bucket of ['groups', 'toggles']) {
    for (const k of Object.keys(agg[bucket])) {
      const c = m[bucket][k], a = agg[bucket][k];
      if (c > 0) { a.matched++; a.min = a.min === null ? c : Math.min(a.min, c); a.max = Math.max(a.max, c); if (!a.sampleMatched) a.sampleMatched = row.file; }
      else {
        a.zero++; if (!a.sampleZero) a.sampleZero = row.file;
        /* the signal that matters for a group: a page that HAS cards but the group
         * matches none of them. A page with no cards explains its own zero. */
        if (bucket === 'groups') {
          if (m.cards > 0) { a.zeroCard++; if (!a.sampleZeroCard) a.sampleZeroCard = row.file; }
          else a.zeroEmpty++;
        }
      }
    }
  }
}

function collect() {
  const types = TYPES.length ? TYPES : C.types();
  const [si, sn] = SHARD ? SHARD.split('/').map(Number) : [0, 1];
  const t0 = Date.now();
  const result = { types: {}, pages: 0 };
  let n = 0;
  for (const type of types) {
    let list = C.byType(type);
    if (PER_TYPE > 0) list = C.sample(list, PER_TYPE, 5150 + type.length);
    if (sn > 1) list = list.filter((_, i) => i % sn === si);
    const agg = emptyAgg(list.length);
    for (const row of list) {
      addPage(agg, row, measure(row));
      n++;
      if (n % 20 === 0 && typeof global.gc === 'function') global.gc();
      if (n % 100 === 0) console.log(`  ${n} pages, ${((Date.now() - t0) / 1000).toFixed(0)}s, heap ${Math.round(process.memoryUsage().heapUsed / 1e6)}MB`);
    }
    result.types[type] = agg;
    result.pages += list.length;
  }
  result.generated = new Date().toISOString().slice(0, 10);
  result.shard = SHARD;
  result.perType = PER_TYPE;
  const dest = OUT || (SHARD || PER_TYPE ? null : BASE);
  if (dest) { fs.writeFileSync(dest, JSON.stringify(result, null, 1) + '\n'); console.log(`wrote ${dest}: ${n} pages in ${((Date.now() - t0) / 1000).toFixed(1)}s`); }
  else console.log(JSON.stringify({ pages: n, types: Object.fromEntries(Object.entries(result.types).map(([k, v]) => [k, v.pages])), ms: Date.now() - t0 }));
  if (!dest) fs.writeFileSync('/tmp/gc-last.json', JSON.stringify(result, null, 1));
}

function mergeShards(files) {
  const out = { types: {}, pages: 0, generated: new Date().toISOString().slice(0, 10) };
  for (const f of files) {
    const part = JSON.parse(fs.readFileSync(f, 'utf8'));
    for (const [type, agg] of Object.entries(part.types)) {
      if (!out.types[type]) out.types[type] = emptyAgg(0);
      const dst = out.types[type];
      dst.pages += agg.pages;
      dst.cardPages = (dst.cardPages || 0) + (agg.cardPages || 0);
      for (const bucket of ['groups', 'toggles']) for (const k of Object.keys(agg[bucket])) {
        const s = agg[bucket][k], d = dst[bucket][k];
        d.matched += s.matched; d.zero += s.zero;
        d.zeroCard = (d.zeroCard || 0) + (s.zeroCard || 0); d.zeroEmpty = (d.zeroEmpty || 0) + (s.zeroEmpty || 0);
        if (!d.sampleZeroCard && s.sampleZeroCard) d.sampleZeroCard = s.sampleZeroCard;
        if (s.min !== null) d.min = d.min === null ? s.min : Math.min(d.min, s.min);
        d.max = Math.max(d.max, s.max);
        if (!d.sampleMatched && s.sampleMatched) d.sampleMatched = s.sampleMatched;
        if (!d.sampleZero && s.sampleZero) d.sampleZero = s.sampleZero;
      }
      out.pages += agg.pages;
    }
  }
  return out;
}

function baselineFrom(collected) {
  const base = { groups: {}, toggles: {}, byType: {}, generated: collected.generated, perType: 0, corpus: { pages: C.rows().length, byType: C.types().reduce((m, t) => (m[t] = C.byType(t).length, m), {}) } };
  for (const [type, agg] of Object.entries(collected.types)) {
    base.groups[type] = agg.groups;
    base.toggles[type] = agg.toggles;
    base.byType[type] = { pages: agg.pages, cardPages: agg.cardPages || 0 };
  }
  return base;
}

function loadBase() {
  if (!fs.existsSync(BASE)) { console.log('FAIL dom-corpus-groups: no baseline; run --write and commit tests/dom-corpus/group-baseline.json'); process.exit(1); }
  return JSON.parse(fs.readFileSync(BASE, 'utf8'));
}

function compare(collected) {
  const base = loadBase();
  const problems = [], infos = [];
  compare.infos = infos;
  for (const [type, agg] of Object.entries(collected.types)) {
    const want = base.groups[type];
    if (!want) { problems.push({ kind: 'unbaselined-type', type, detail: `type ${type} has pages but no baseline row` }); continue; }
    for (const g of groups()) {
      const before = want[g], now = agg.groups[g];
      if (!before) { problems.push({ kind: 'unbaselined-group', type, group: g, detail: `group ${g} is new: run --write and review` }); continue; }
      const cardBefore = (base.byType[type] || {}).cardPages || 0;
      const aliveBefore = cardBefore - (before.zeroCard || 0);
      const ratio = cardBefore ? aliveBefore / cardBefore : 0;
      /* Red only where the group normally matches most card pages of that type. A group
       * that matched 3 of 69 pages (shortsChannel on watch) can be absent from a sample
       * by chance, so a sample zero there is not evidence of drift; it is reported as
       * INFO so a full run can judge it. */
      if (ratio >= 0.5 && agg.cardPages >= 8 && now.matched === 0) {
        problems.push({ kind: 'group-dead', type, group: g, detail: `${g} matched on ${aliveBefore}/${cardBefore} ${type} page(s) with cards (e.g. ${before.sampleMatched}) and now matches 0 of ${agg.cardPages} (e.g. ${(now.sampleZeroCard || '')})` });
      } else if (aliveBefore > 0 && now.matched === 0) {
        infos.push({ type, group: g, detail: `${g} matched ${aliveBefore}/${cardBefore} ${type} page(s) in the baseline (sparse) and 0 of ${agg.cardPages} here: too sparse for this run to judge` });
      }
    }
    for (const g of Object.keys(want)) if (!groups().includes(g)) problems.push({ kind: 'stale-baseline', type, group: g, detail: `baseline row for group ${g}, which filters.json no longer ships` });
  }
  return problems;
}

function table(base) {
  const types = Object.keys(base.byType).sort();
  const first = types.find(t => base.groups[t]) || types[0];
  const lines = ['| group | ' + types.join(' | ') + ' |', '|---' + types.map(() => '---').join('|') + '|'];
  for (const g of Object.keys(base.groups[first] || {})) {
    const cells = types.map(t => {
      const a = (base.groups[t] || {})[g];
      const total = (base.byType[t] || {}).cardPages || 0;
      if (!a || !total) return '-';
      return `${a.zeroCard}/${total}${a.zeroCard >= total ? ' **DEAD**' : ''}`;
    });
    lines.push(`| ${g} | ${cells.join(' | ')} |`);
  }
  return lines.join('\n');
}
function livingTable(base) {
  const types = Object.keys(base.byType).sort();
  const first = types.find(t => base.groups[t]) || types[0];
  const rows = ['| group | solid on | sparse on | absent on |', '|---|---|---|---|'];
  for (const g of Object.keys(base.groups[first] || {})) {
    const solid = [], sparse = [], absent = [];
    for (const t of types) {
      const a = (base.groups[t] || {})[g];
      const total = (base.byType[t] || {}).cardPages || 0;
      if (!a || !total) continue;
      const alive = total - a.zeroCard;
      if (alive === 0) absent.push(t);
      else if (alive / total >= 0.5) solid.push(`${t} (${alive}/${total})`);
      else sparse.push(`${t} (${alive}/${total})`);
    }
    rows.push(`| ${g} | ${solid.join(', ') || '-'} | ${sparse.join(', ') || '-'} | ${absent.join(', ') || '-'} |`);
  }
  return rows.join('\n');
}

function togglesTable(base) {
  const types = Object.keys(base.byType).sort();
  const first = types.find(t => base.toggles[t]) || types[0];
  const lines = ['| toggle | ' + types.join(' | ') + ' |', '|---' + types.map(() => '---').join('|') + '|'];
  for (const t of Object.keys(base.toggles[first] || {})) {
    const cells = types.map(ty => {
      const a = (base.toggles[ty] || {})[t];
      const total = (base.byType[ty] || {}).pages || 0;
      if (!a || !total) return '-';
      return `${a.matched}/${total}`;
    });
    lines.push(`| ${t} | ${cells.join(' | ')} |`);
  }
  return lines.join('\n');
}

if (has('collect')) collect();
else if (has('table')) {
  const base = loadBase();
  const t = table(base), tt = togglesTable(base);
  if (MD_OUT) {
    const md = ['# Selector group coverage on real pages', '',
      `Generated by \`node tests/dom-corpus/group-coverage.js --table --md docs/SELECTOR-GROUP-COVERAGE.md\` from \`tests/dom-corpus/group-baseline.json\` (${base.corpus ? base.corpus.pages : '?'} pages in the corpus).`,
      '',
      'Each cell is the number of pages of that type **with cards** where the group matched **no** element, over the pages with cards. A group that matches nothing on every one of them is **DEAD** there. Most DEAD cells are by design (a watch-only group has nothing to match on a search page); the regression signal is a cell that used to be alive and is now DEAD, which `--check` enforces against the baseline.',
      '', '## Selector groups', '', t, '',
      '## Where each group actually lives', '',
      'Derived from the same baseline: **solid** = matched on at least half of the pages with cards of that type, **sparse** = matched on some but fewer than half, **absent** = matched none of them.', '',
      livingTable(base), '',
      '## Toggles', '', 'Each cell is the number of pages of that type where the toggle hid at least one element, over the pages of that type. A zero is normal where the feature does not exist on that page type (no player on a search page); a toggle that used to hide something on a type and now hides nothing is what the property test and the selector gate catch.', '', tt, ''].join('\n');
    fs.writeFileSync(MD_OUT, md);
    console.log('wrote ' + MD_OUT);
  }
  console.log(t);
  console.log('');
  console.log(tt);
} else if (has('write')) {
  const collected = SHARDS.length ? mergeShards(SHARDS) : JSON.parse(fs.readFileSync('/tmp/gc-last.json', 'utf8'));
  const base = baselineFrom(collected);
  fs.writeFileSync(BASE, JSON.stringify(base, null, 1) + '\n');
  console.log(`wrote ${path.relative(C.ROOT, BASE)}: ${collected.pages} pages, ${Object.keys(base.groups).length} types, ${groups().length} groups`);
  console.log(table(base));
} else if (has('check')) {
  const collected = SHARDS.length ? mergeShards(SHARDS) : JSON.parse(fs.readFileSync('/tmp/gc-last.json', 'utf8'));
  const problems = compare(collected);
  const summary = { pages: collected.pages, types: Object.keys(collected.types).length, groups: groups().length, problems: problems.length };
  if (JSON_OUT) fs.writeFileSync(JSON_OUT, JSON.stringify({ summary, problems }, null, 1));
  for (const i of (compare.infos || []).slice(0, 6)) console.log(` INFO sparse ${i.type} ${i.group}: ${i.detail}`);
  for (const p of problems.slice(0, 12)) console.log(` FAIL ${p.kind} ${p.type} ${p.group || ''}: ${p.detail}`);
  if (problems.length > 12) console.log(` ... ${problems.length - 12} more (see --json)`);
  console.log(`dom-corpus-groups: ${collected.pages} pages over ${summary.types} type(s), ${summary.groups} groups, ${problems.length} problem(s)`);
  console.log(problems.length ? `FAIL dom-corpus-groups ${problems.length}` : `PASS dom-corpus-groups ${collected.pages} pages ${summary.groups} groups`);
  process.exit(problems.length ? 1 : 0);
} else {
  console.log('usage: --collect [--shard i/n] [--per-type N] [--types a,b] [--out FILE] | --write --merge-shards a,b | --check --merge-shards a,b | --table [--md FILE]');
  process.exit(2);
}
