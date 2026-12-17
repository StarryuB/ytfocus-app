/* jsdom-free: the emptied-section batch (beginEmptied ... endEmptied) against the real injection.js source, sliced.
   Two batches can overlap in the page (a mutation callback queues a flush, a flush runs a scan that mutates again), and
   the inner end used to take the queue away from the outer one: the outer end then read a null list and threw
   "Cannot read properties of null (reading 'length')", which cut the rest of that callback (measured: 4 of 192
   dom-fuzz-real-cards configs, on main as well).
   Contract pinned here: an inner begin/end does nothing, the outermost end flushes everything queued, a stray end is a
   no-op, and a queue outside a batch still scans at once.
   Usage: node tools/emptied-reentry-test.js */
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(process.env.INJ || path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('  var empQueue = null'), b = src.indexOf('  function scanEmptied(scope) {');
if (a < 0 || b < 0) { console.log('FAIL slice markers moved (empQueue / scanEmptied)'); process.exit(1) }
const code = src.slice(a, b) + `
  return { beginEmptied: beginEmptied, queueEmptied: queueEmptied, endEmptied: endEmptied };`;
const scanned = [];
const EMPTIABLE = 'ytm-rich-section-renderer';
const sec = name => ({ name: name, querySelectorAll: function () { scanned.push(name); return []; }, closest: function () { return null; } });
/* scanEmptied itself needs the page's DOM; the batch contract is what is under test, so it is stubbed to record calls */
const mk = () => new Function('CONT_ALL', 'EMPTIABLE', 'scanned', 'function scanEmptied(s){ scanned.push(s && s.name); }\n' + code)(CONT_ALL_MARK, EMPTIABLE, scanned);
/* scanEmptied is called with the queued section; a marker keeps its early return from doing DOM work */
const CONT_ALL_MARK = 'ytm-video-with-context-renderer';

let fails = 0, rows = 0;
const ok = (c, m) => { rows++; if (!c) { fails++; console.log('FAIL ' + m); } };
const run = (name, fn) => { try { fn(); } catch (e) { fails++; rows++; console.log('FAIL ' + name + ' threw: ' + e.message); } };

/* 1. nested batches: the inner end must not take the queue, the outer end flushes both sections once */
run('nested', () => {
  const m = mk(); scanned.length = 0;
  m.beginEmptied(); m.queueEmptied(sec('A'));
  m.beginEmptied(); m.queueEmptied(sec('B'));
  const inner = m.endEmptied();
  ok(inner === 0, 'inner endEmptied() flushed nothing (got ' + inner + ')');
  const outer = m.endEmptied();
  ok(outer === 2, 'outer endEmptied() flushed both sections (got ' + outer + ')');
  ok(scanned.length === 2 && scanned.indexOf('A') >= 0 && scanned.indexOf('B') >= 0, 'both sections were scanned once: ' + JSON.stringify(scanned));
});
/* 2. a stray end without a begin is a no-op, not a throw */
run('stray', () => {
  const m = mk(); scanned.length = 0;
  const n = m.endEmptied();
  ok(n === 0, 'stray endEmptied() returns 0 (got ' + n + ')');
  ok(scanned.length === 0, 'stray endEmptied() scanned nothing');
});
/* 3. the plain batch is unchanged */
run('plain', () => {
  const m = mk(); scanned.length = 0;
  m.beginEmptied(); m.queueEmptied(sec('A'));
  ok(m.endEmptied() === 1, 'one section flushed in a plain batch');
  ok(scanned.length === 1 && scanned[0] === 'A', 'the queued section was scanned');
});
/* 4. the same section queued twice in a batch is scanned once */
run('dedupe', () => {
  const m = mk(); scanned.length = 0;
  const A = sec('A');
  m.beginEmptied(); m.queueEmptied(A); m.queueEmptied(A);
  ok(m.endEmptied() === 1, 'a repeated section is queued once');
});
/* 5. outside a batch the scan happens at once (the behaviour the page relies on between passes) */
run('immediate', () => {
  const m = mk(); scanned.length = 0;
  m.queueEmptied(sec('A'));
  ok(scanned.length === 1, 'queueEmptied outside a batch scans immediately');
});
console.log((fails ? 'FAIL ' : 'PASS ') + 'emptied-reentry ' + (rows - fails) + '/' + rows);
process.exit(fails ? 1 : 0);
