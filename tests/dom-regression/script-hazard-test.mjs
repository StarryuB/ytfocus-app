// lane/kw-hazard. Builds the page exactly as PageInjector does (injection.js with __YTF_CONFIG__ / __YTF_SELECTORS__ replaced, spliced into <head> as <script id="ytf-js">),
// parses it with jsdom (parse5, runScripts) and checks (1) the script RUNS for every hostile keyword (class ytf-hide-home on <html> is the sign), (2) the keywords are not
// readable from the page afterwards (T15: document.getElementById('ytf-js').textContent held every keyword, so YouTube's own JS could read the user's filter).
// Config text = JSON.stringify + "<" -> \u003c, the same transform as FilterConfig.toJson (org.json differs only in how it escapes "/" and controls, both valid JS).
// SYNTHETIC keywords. usage: JSDOM_PATH=.../jsdom node tests/dom-regression/script-hazard-test.mjs
import { createRequire } from "node:module"; import fs from "node:fs";
const require = createRequire(import.meta.url);
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const tpl = fs.readFileSync(new URL('../../app/src/main/assets/injection.js', import.meta.url), 'utf8');
const groups = ["containers","title","channel","shortsLink","shortsTags","searchResults","searchCards","watchChannel","watchChannelBar","shortsChannel","comments","autonav","guideTitle","guideSection"];
const sel = JSON.stringify(Object.fromEntries(groups.map(g => [g, ['.a']])));
const hazards = ['<!--<script>', '<!-- <SCRIPT ', 'a<!--b<ScRiPt c', '</script>', '</SCRIPT >', '<script>', '<!--', '-->', ']]>', '\u2028', '\u2029', 'a\u2028b\u2029c',
  '\u0000', '\\', '\\u003c', '\\</script>', '"};window.pwned=1;//', "'", '`${1}`', '__YTF_CONFIG__', '__YTF_SELECTORS__', '$&', '$1', '\ud800', '\udc00', '\ud83d', '</head>', '<style>', '<![CDATA[', '\ufeff', '\u0085', 'nhạc đẹp'];
const build = (cfgJson) => tpl.replace('__YTF_SELECTORS__', () => sel).replace('__YTF_CONFIG__', () => cfgJson);
const cfg = (k, escapeLt) => { const j = JSON.stringify({ hideHome: true, keywords: [k], hideChannels: [k], showKeywords: [k], showChannels: [k] }); return escapeLt ? j.replace(/</g, '\\u003c') : j; };
const page = (js) => '<!doctype html><html><head><title>t</title><script id="ytf-js">' + js + '</script></head><body><p id="x">page</p></body></html>';
const run = (k, escapeLt) => { const w = new JSDOM(page(build(cfg(k, escapeLt))), { runScripts: 'dangerously' }).window; return { ran: w.document.documentElement.classList.contains('ytf-hide-home'), body: !!w.document.getElementById('x'), pwned: !!w.pwned, w }; };
let fail = 0; const bad = (m) => { fail++; console.log('FAIL', m); };
// control: the harness must see the known hazard when "<" is NOT escaped, otherwise a pass proves nothing
{ const r = run('<!--<script>', false); if (r.ran) bad('control: unescaped "<!--<script>" still ran, the harness does not detect the parser hazard'); else console.log('PASS control: unescaped <!--<script> is detected (script did not run)'); }
for (const k of hazards) {
  const r = run(k, true);
  const name = JSON.stringify(k);
  if (!r.ran) bad('script did not run for keyword ' + name); else if (!r.body) bad('page body lost for keyword ' + name); else if (r.pwned) bad('keyword ' + name + ' executed as code'); else console.log('PASS runs', name);
}
// T15: the keywords must not stay readable in the DOM once the script ran
{
  const ks = ['alpha-secret', 'beta-secret', 'gamma-secret', 'delta-secret'];
  const j = JSON.stringify({ hideHome: true, keywords: [ks[0]], hideChannels: [ks[1]], showKeywords: [ks[2]], showChannels: [ks[3]] });
  const w = new JSDOM(page(build(j)), { runScripts: 'dangerously' }).window;
  const el = w.document.getElementById('ytf-js');
  const leaked = ks.filter(k => (el && el.textContent.includes(k)) || w.document.documentElement.outerHTML.includes(k));
  if (!w.document.documentElement.classList.contains('ytf-hide-home')) bad('T15 setup: script did not run');
  else if (leaked.length) bad('T15 keywords readable from the page after the script ran: ' + leaked.length + ' of 4 (element present: ' + !!el + ')');
  else console.log('PASS T15 keywords are not in the DOM after the script ran');
}
console.log('script-hazard:', fail ? fail + ' FAIL' : 'all pass'); process.exit(fail ? 1 : 0);
