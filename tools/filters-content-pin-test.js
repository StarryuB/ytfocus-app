/* The bundled filter list's version must track its content.
 *
 *   filters/filters.json declares a `version`, and the app decides from that number whether a newer published
 *   list exists. On 2026-12-19 this file's content changed seven times while its `version` stayed 17, so a
 *   comparison of "v17 here" against "v17 there" read as identical when the two lists were not: the bundled
 *   file already carried the v19 CSS. That is the trap this gate closes.
 *
 * What is pinned: tools/filters-content-pins.json holds one row per version, each row the sha256 of the list's
 * CONTENT with `version` and `updated` removed (parsed, keys sorted, no whitespace, array order kept). So a
 * reformat or a new timestamp is not a content change, and nothing else can hide.
 *
 * The rule:
 *   green  the file's version has a pin row and the content hash equals that row's
 *   RED    the content differs from what its own version pinned
 *          -> "content changed without a version bump: expected v<N+1>"
 *   RED    the version has no pin row (a bump that was never pinned)
 *          -> append the row this run prints
 *
 * An empty bump (version raised, content identical, row appended) is allowed: v18 shipped that way on purpose,
 * to prove the signed update path end to end.
 *
 * --selftest runs the checker over built fixtures and asserts each outcome, including the one-byte CSS edit
 * with no bump that must go red. The gate proving it can go red is part of the gate.
 */
'use strict';
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const root = path.join(__dirname, '..');
const LIST = 'filters/filters.json';
const PINS = 'tools/filters-content-pins.json';

/* ---------- canonical content hash: version and updated are metadata, everything else is content ---------- */
function canon(v) {
  if (Array.isArray(v)) return '[' + v.map(canon).join(',') + ']';
  if (v && typeof v === 'object') {
    return '{' + Object.keys(v).sort().map(k => JSON.stringify(k) + ':' + canon(v[k])).join(',') + '}';
  }
  return JSON.stringify(v === undefined ? null : v);
}

function contentHash(list) {
  const o = Object.assign({}, list);
  delete o.version;
  delete o.updated;
  return crypto.createHash('sha256').update(canon(o)).digest('hex');
}

/* ---------- the check, pure so --selftest can drive it ---------- */
function check(list, pins) {
  const rows = (pins && Array.isArray(pins.pins)) ? pins.pins : null;
  if (!rows) return { ok: false, message: PINS + ': no "pins" array' };
  for (const r of rows) {
    if (!Number.isInteger(r.version) || r.version < 1) return { ok: false, message: PINS + ': a row has no integer version' };
    if (!/^[0-9a-f]{64}$/.test(String(r.content_sha256))) return { ok: false, message: PINS + ': row v' + r.version + ' has no 64-char sha256' };
  }
  const vs = rows.map(r => r.version);
  for (let i = 1; i < vs.length; i++) {
    if (vs[i] <= vs[i - 1]) return { ok: false, message: PINS + ': versions must ascend and not repeat (' + vs.join(',') + ')' };
  }
  if (!Number.isInteger(list.version) || list.version < 1) return { ok: false, message: LIST + ': no integer "version"' };

  const h = contentHash(list);
  const row = rows.find(r => r.version === list.version);
  if (!row) {
    const maxV = vs[vs.length - 1];
    if (list.version <= maxV) {
      return { ok: false, message: 'v' + list.version + ' is below the highest pinned version v' + maxV + '; a version cannot go back' };
    }
    return {
      ok: false,
      message: 'version v' + list.version + ' has no content pin: append {"version": ' + list.version + ', "content_sha256": "' + h + '"} to ' + PINS,
    };
  }
  if (row.content_sha256 === h) return { ok: true, version: list.version, hash: h };

  const maxV = vs[vs.length - 1];
  return {
    ok: false,
    message: 'content changed without a version bump: expected v' + (maxV + 1) + ' (v' + list.version + ' is pinned to content ' +
      row.content_sha256.slice(0, 12) + '…, the file now has ' + h.slice(0, 12) + '…)',
  };
}

/* ---------- --selftest: every case here is a claim about the gate, asserted ---------- */
function selftest() {
  const base = JSON.parse(fs.readFileSync(path.join(root, LIST), 'utf8'));
  const pinned = JSON.parse(fs.readFileSync(path.join(root, PINS), 'utf8'));
  const v0 = base.version;
  const h0 = contentHash(base);
  const pins0 = { pins: pinned.pins.filter(p => p.version <= v0) };
  /* make sure the live file is the top row, so the fixture starts from a known green */
  if (!pins0.pins.some(p => p.version === v0)) throw new Error('selftest: no pin row for the live version v' + v0);

  const oneByte = JSON.parse(JSON.stringify(base));
  oneByte.css = oneByte.css.replace(/(.)/, '$1 ');          /* exactly one byte added to the css */

  const cases = [];
  const add = (name, list, pins, want) => cases.push({ name, list, pins, want });

  add('unchanged file, pinned version', base, pins0, 'ok');
  add('one byte of css changed, version untouched', oneByte, pins0, 'red:content changed without a version bump: expected v' + (v0 + 1));
  const bumped = JSON.parse(JSON.stringify(oneByte)); bumped.version = v0 + 1;
  add('one byte of css changed, version raised, pin row added', bumped, { pins: pins0.pins.concat([{ version: v0 + 1, content_sha256: contentHash(bumped) }]) }, 'ok');
  add('one byte of css changed, version raised, pin NOT added', bumped, pins0, 'red:version v' + (v0 + 1) + ' has no content pin');
  const emptyBump = JSON.parse(JSON.stringify(base)); emptyBump.version = v0 + 1; emptyBump.updated = '2099-01-01T00:00:00Z';
  add('empty bump: version raised, content identical, row added', emptyBump, { pins: pins0.pins.concat([{ version: v0 + 1, content_sha256: h0 }]) }, 'ok');
  const stamp = JSON.parse(JSON.stringify(base)); stamp.updated = '2099-01-01T00:00:00Z';
  add('timestamp only', stamp, pins0, 'ok');
  const reorder = JSON.parse(fs.readFileSync(path.join(root, LIST), 'utf8'));
  const flipped = {}; Object.keys(reorder).reverse().forEach(k => { flipped[k] = reorder[k]; });
  add('keys reordered, no content change', flipped, pins0, 'ok');
  const back = JSON.parse(JSON.stringify(base)); back.version = v0 - 1;
  add('version moved back below the pin table', back, pins0, 'red:v' + (v0 - 1) + ' is below the highest pinned version');

  let bad = 0;
  for (const c of cases) {
    const got = check(c.list, c.pins);
    const gotStr = got.ok ? 'ok' : 'red:' + got.message;
    const pass = c.want === 'ok' ? got.ok === true : (!got.ok && got.message.indexOf(c.want.slice(4)) === 0);
    if (!pass) bad++;
    console.log((pass ? 'SELFTEST OK   ' : 'SELFTEST FAIL ') + c.name + ' -> ' + gotStr);
  }
  console.log(bad === 0 ? 'SELFTEST OK ' + cases.length + ' cases' : 'SELFTEST FAIL ' + bad + ' of ' + cases.length + ' cases');
  process.exit(bad === 0 ? 0 : 1);
}

/* ---------- --pin: write the row, and refuse the one thing that would make the gate pointless ---------- */
function pin() {
  const list = JSON.parse(fs.readFileSync(path.join(root, LIST), 'utf8'));
  const pins = JSON.parse(fs.readFileSync(path.join(root, PINS), 'utf8'));
  const rows = pins.pins || [];
  const h = contentHash(list);
  const row = rows.find(r => r.version === list.version);
  if (row) {
    if (row.content_sha256 === h) {
      console.log('OK v' + list.version + ' is already pinned to this content; nothing to write');
      process.exit(0);
    }
    console.log('FAIL v' + list.version + ' is already pinned to content ' + row.content_sha256.slice(0, 12) +
      '…, the file now has ' + h.slice(0, 12) + '…: raise "version" in ' + LIST + ' first, then pin. ' +
      'Re-pinning a version to different content is the bypass this gate exists to stop.');
    process.exit(1);
  }
  const maxV = rows.length ? rows[rows.length - 1].version : 0;
  if (list.version <= maxV) {
    console.log('FAIL v' + list.version + ' is below the highest pinned version v' + maxV + '; a version cannot go back');
    process.exit(1);
  }
  rows.push({ version: list.version, content_sha256: h, date: new Date().toISOString().slice(0, 10) });
  rows.sort((a, b) => a.version - b.version);
  pins.pins = rows;
  fs.writeFileSync(path.join(root, PINS), JSON.stringify(pins, null, 1) + '\n');
  console.log('OK pinned v' + list.version + ' -> ' + h.slice(0, 12) + '… in ' + PINS);
  process.exit(0);
}

/* ---------- run ---------- */
if (process.argv.indexOf('--selftest') >= 0) selftest();
if (process.argv.indexOf('--pin') >= 0) pin();

let list, pins;
try {
  list = JSON.parse(fs.readFileSync(path.join(root, LIST), 'utf8'));
} catch (e) {
  console.log('FAIL ' + LIST + ': ' + e.message);
  process.exit(1);
}
try {
  pins = JSON.parse(fs.readFileSync(path.join(root, PINS), 'utf8'));
} catch (e) {
  console.log('FAIL ' + PINS + ': ' + e.message);
  process.exit(1);
}
const r = check(list, pins);
if (r.ok) {
  console.log('OK filters/filters.json v' + r.version + ' content ' + r.hash.slice(0, 12) + '… matches its pin');
  process.exit(0);
}
console.log('FAIL ' + r.message);
process.exit(1);
