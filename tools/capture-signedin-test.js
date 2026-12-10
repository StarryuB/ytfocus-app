/* capture-sanitize: identity/session fields are gone, shape stays; the capture script never reads cookies. Pure node. */
const fs = require('fs'); const path = require('path');
const { sanitize } = require('./capture-sanitize.js');
let f = 0; const ok = (n, c) => { if (!c) { f++; console.log('FAIL', n); } else console.log('PASS', n); };
const sample = {
  responseContext: { visitorData: 'CgtSECRETvisitor', serviceTrackingParams: [{ service: 'GFEEDBACK' }] },
  topbar: { accountName: { simpleText: 'Account Example' }, email: 'someone@gmail.com' },
  contents: { richGridRenderer: { contents: [
    { richItemRenderer: { content: { videoRenderer: { videoId: 'abc', title: { runs: [{ text: 'Hello Account Example fans' }] }, trackingParams: 'TP', navigationEndpoint: { clickTrackingParams: 'CT', watchEndpoint: { videoId: 'abc', params: 'PPP' } } } } } },
    { continuationItemRenderer: { continuationEndpoint: { continuationCommand: { token: 'EpgBSECRETtoken' } } } } ] } }
};
const out = sanitize(sample); const s = JSON.stringify(out);
ok('visitorData gone', !/visitorData|SECRETvisitor/.test(s));
ok('responseContext gone', !('responseContext' in out));
ok('account name replaced everywhere', !/Account Example/.test(s) && /Hello Account fans/.test(s));
ok('email gone', !/gmail\.com|someone@/.test(s));
ok('continuation token blanked', !/SECRETtoken/.test(s) && out.contents.richGridRenderer.contents[1].continuationItemRenderer.continuationEndpoint.continuationCommand.token === 'x');
ok('tracking params gone', !/"TP"|"CT"/.test(s));
ok('shape kept: videoRenderer videoId + continuationItemRenderer', /"videoRenderer"/.test(s) && /"videoId":"abc"/.test(s) && /continuationItemRenderer/.test(s));
const cap = fs.readFileSync(path.join(__dirname, 'capture-signedin.mjs'), 'utf8');
ok('capture script never touches cookies or storage', !/getCookies|getAllCookies|Storage\.|document\.cookie|Network\.enable|setCookie/.test(cap));
ok('capture script refuses a logged-out page', /LOGGED_IN/.test(cap));
process.exit(f ? 1 : 0);
