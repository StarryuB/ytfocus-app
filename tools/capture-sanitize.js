/* Pure sanitizer for a signed-in ytInitialData capture (used by tools/capture-signedin.mjs). No I/O.
 * Drops identity and session material, keeps the renderer SHAPE (that is what the filters test). */
'use strict';
const DROP = new Set(['visitorData', 'responseContext', 'serviceTrackingParams', 'sessionToken', 'idToken', 'datasyncId', 'delegatedSessionId',
  'clickTrackingParams', 'trackingParams', 'loggingDirectives', 'ei', 'accountName', 'accountPhoto', 'accountByline', 'channelHandle', 'email']);
const TOKEN = new Set(['continuation', 'token', 'params', 'playerParams', 'getTranscriptEndpoint', 'sharePanelEndpoint']);
const EMAIL = /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g;
function accountNames(data) {
  const out = new Set();
  (function walk(o) {
    if (!o || typeof o !== 'object') return;
    if (Array.isArray(o)) return o.forEach(walk);
    for (const k of Object.keys(o)) {
      if (k === 'accountName' || k === 'accountByline' || k === 'channelHandle') {
        const v = o[k]; const t = v && (v.simpleText || (v.runs || []).map(r => r.text).join('')) || (typeof v === 'string' ? v : '');
        if (t && t.length >= 3) out.add(t);
      } else walk(o[k]);
    }
  })(data);
  return [...out];
}
function sanitize(data, extraNames) {
  const names = [...new Set([...(extraNames || []), ...accountNames(data)])].filter(n => n && n.length >= 3).sort((a, b) => b.length - a.length);
  const esc = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const nameRe = names.length ? new RegExp(names.map(esc).join('|'), 'g') : null;
  function walk(o) {
    if (Array.isArray(o)) return o.map(walk);
    if (o && typeof o === 'object') {
      const r = {};
      for (const k of Object.keys(o)) {
        if (DROP.has(k)) continue;
        r[k] = TOKEN.has(k) && typeof o[k] === 'string' ? 'x' : walk(o[k]);
      }
      return r;
    }
    if (typeof o === 'string') { let s = o.replace(EMAIL, 'user@example.invalid'); if (nameRe) s = s.replace(nameRe, 'Account'); return s; }
    return o;
  }
  return walk(data);
}
module.exports = { sanitize, accountNames };
