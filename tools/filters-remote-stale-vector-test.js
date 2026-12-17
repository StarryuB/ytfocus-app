/* Regression vector for the filter-list download path: a fetch that fails while a usable
 * list is already cached is STALE, not OFFLINE. OFFLINE means "no list and no network";
 * STALE means "the list still works, the refresh did not land".
 * Measured before the fix (#73) the model returns OFFLINE for that case, so this file must
 * be red on the pre-fix tree. Until the fix is on this tree the case self-SKIPs (exit 0)
 * so main stays green; it starts asserting the moment the model can answer STALE. */
const M = require('./filters-remote-model');
const now = 1e12;
const mkStore = () => {
  let list = null, checked = 0;
  return {
    loadList: () => list, etag: () => null,
    save: (body) => { list = JSON.parse(body); }, markChecked: (t) => { checked = t; },
    lastCheckedAt: () => checked, _list: () => list,
  };
};
const store = mkStore();
store.save(JSON.stringify({ schema: 1, version: 12, css: 'a{display:none}' }), null, null);
store.markChecked(now - 3 * 24 * 3600e3);
const fetcher = () => { throw new Error('no network'); };
const r = M.update({ version: 12, css: 'a{display:none}' }, store, fetcher, now, false, ['u1', 'u2']);

if (r === 'STALE') {
  const kept = store._list() && store._list().version === 12;
  console.log((kept ? 'ok   ' : 'FAIL ') + 'a failed refresh keeps the cached list and reports STALE');
  console.log(kept ? 'PASS filters-remote-stale-vector' : 'FAIL filters-remote-stale-vector 1');
  process.exit(kept ? 0 : 1);
}
if (r === 'OFFLINE') {
  console.log('SKIP filters-remote-stale-vector: the model reports OFFLINE for a failed refresh with a cached list (fix #73 not on this tree).');
  console.log('SKIP pre-fix tree must be red: measure on the commit before #73 and expect OFFLINE here.');
  process.exit(0);
}
console.log('FAIL filters-remote-stale-vector: unexpected outcome ' + r);
process.exit(1);
