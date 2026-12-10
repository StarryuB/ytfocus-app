// Scrub a raw wire capture (needs the capture in /data/ytfocus/wire-captures, not committed) into tests/dom-regression/fixtures/wire/<name>.html.gz.
// Removes: the visitorData token (every occurrence, raw and %-encoded), DATASYNC_ID, deviceExperimentId, rolloutToken, remoteHost and the capture machine's public IP.
// Structure is kept (every key and array stays). Run: node scrub-wire.mjs desk-search desk-watch
import { readFileSync, writeFileSync } from 'node:fs'; import zlib from 'node:zlib';
const R = new URL('../../', import.meta.url).pathname; const SRC = '/data/ytfocus/wire-captures/';
for (const name of process.argv.slice(2)) {
  let h = readFileSync(`${SRC}${name}.html`, 'utf8'); const toks = new Set([...h.matchAll(/"(?:visitorData|VISITOR_DATA)":"([^"]+)"/g)].map(m => m[1])); const ips = new Set([...(h.match(/"remoteHost":"([0-9.]+)"/g) || [])].map(s => s.match(/[0-9.]+/)[0]));
  for (const t of toks) { h = h.split(t).join('SCRUBBED'); h = h.split(encodeURIComponent(t)).join('SCRUBBED'); }
  for (const ip of ips) h = h.split(ip).join('192.0.2.1');
  h = h.replace(/("DATASYNC_ID":")[^"]*/g, '$1SCRUBBED').replace(/("deviceExperimentId":")[^"]*/g, '$1SCRUBBED').replace(/("rolloutToken":")[^"]*/g, '$1SCRUBBED');
  const left = [...toks].filter(t => h.includes(t.slice(0, 24))).length; if (left) throw new Error('visitor token prefix still present in ' + name);
  writeFileSync(`${R}tests/dom-regression/fixtures/wire/${name}.html.gz`, zlib.gzipSync(Buffer.from(h), { level: 9 }));
  console.log(name, 'tokens', toks.size, 'ips', ips.size, 'bytes', h.length);
}
