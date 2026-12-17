/* Regression vector for the filter-list download path (#73): a mirror that serves a list
 * older than the one in hand is STALE, and the cached list is kept. The states are
 * pinned here because the app shows them to the user: STALE (the publisher is behind)
 * must not be reported as UPDATED, and it must not cost the copy already on disk.
 * Measured on the tree before #73: update() had no STALE state at all, so the first
 * assertion below cannot pass there.
 * A fetch that fails with a usable list cached still reads OFFLINE today; that is the
 * shipped meaning of OFFLINE and is pinned here so a change to it is visible. */
const M = require('./filters-remote-model');

const now = 1e12;
const mkStore = () => {
  let list = null, checked = 0;
  return { loadList: () => list, etag: () => null, save: b => { list = JSON.parse(b); },
           markChecked: t => { checked = t; }, lastCheckedAt: () => checked, list: () => list };
};
const current = { version: 20, css: 'a{display:none}' };
if (typeof M.recordsSuccess !== 'function') {
  console.log('FAIL filters-remote-stale-vector: the model has no recordsSuccess and no STALE state (pre-#73 tree).');
  process.exit(1);
}
let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };

/* 1. a mirror older than what we hold */
{
  const s = mkStore(); const held = M.mk(20); s.save(held.text, null, held.sig); s.markChecked(now - 3 * 24 * 3600e3);
  const older = M.mk(12);
  const r = M.update(current, s, () => ({ k: 'ok', body: older.text, sig: older.sig, etag: 'e1' }), now, false, ['u1', 'u2']);
  ok(r === 'STALE', 'an older list from a mirror reports STALE, not UPDATED (got ' + r + ')');
  ok(s.list() && s.list().version === 20, 'the list already on disk is kept: version ' + (s.list() && s.list().version));
  ok(!M.recordsSuccess(r), 'STALE does not count as a successful refresh (the 14 day staleness row stays possible)');
}
/* 2. the same version served again */
{
  const s = mkStore(); const held = M.mk(20); s.save(held.text, null, held.sig); s.markChecked(now - 3 * 24 * 3600e3);
  const same = M.mk(20);
  const r = M.update(current, s, () => ({ k: 'ok', body: same.text, sig: same.sig, etag: 'e1' }), now, false, ['u1', 'u2']);
  ok(r === 'UNCHANGED', 'the same version reports UNCHANGED (got ' + r + ')');
  ok(M.recordsSuccess(r), 'UNCHANGED counts as a successful refresh');
}
/* 3. every mirror fails while a usable list is cached */
{
  const s = mkStore(); const held = M.mk(20); s.save(held.text, null, held.sig); s.markChecked(now - 3 * 24 * 3600e3);
  const r = M.update(current, s, () => { throw new Error('no network'); }, now, false, ['u1', 'u2']);
  ok(r === 'OFFLINE', 'a total failure with a cached list still reads OFFLINE (got ' + r + '); pinned so a change shows up');
  ok(s.list() && s.list().version === 20, 'and the cached list survives that too');
}
console.log(bad ? 'FAIL filters-remote-stale-vector ' + bad : 'PASS filters-remote-stale-vector');
process.exit(bad ? 1 : 0);
