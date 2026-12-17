// Topics edge cases on the REAL injection.js matcher (norm, parseKw, anyOf, cardBlocked) sliced out of the file, with Topics.compile modelled.
// Not a rig run: no prefs changed. Cases: accented keyword vs unaccented title, empty topics, 50 topics, channel name equal to a keyword.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
const here = path.dirname(fileURLToPath(import.meta.url));
const src = fs.readFileSync(path.join(here, '../../app/src/main/assets/injection.js'), 'utf8');
/* One slice from norm() to anyKw(): it carries norm, normExact, parseKw, kwMatches, the packed keyword lists and
   cardBlocked. The three markers this file used before (the "text normalization" banner, "var kws = arr(CFG.keywords)",
   the anyKw banner) died when injection.js moved to packed lists - var kws = packList(kwR, 0) - so this file exited 2
   before running a single case and its 24 expectations had never been checked against the page. */
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyKw');
if (a < 0 || b < 0 || b < a) { console.error('FAIL slice: norm()/anyKw() not found in injection.js'); process.exit(2); }
const body = 'function arr(x){return Array.isArray(x)?x:[];}var location={pathname:"/",search:""};var LIB_RE=/^$/;function ownWatch(){return false;}function onChannelPage(){return false;}function onLibraryPage(){return false;}'
  + src.slice(a, b) + '; return { norm: norm, normExact: normExact, cardBlocked: cardBlocked };';
const build = CFG => new Function('CFG', body)(CFG);
// Topics.compile model (Topics.kt): enabled hide topics add to keywords/hideChannels; enabled show topics become showKeywords/showChannels.
const compile = (base, topics) => {
  const on = topics.filter(t => t.enabled), hide = on.filter(t => !t.show), show = on.filter(t => t.show);
  return { keywords: base.keywords.concat(hide.flatMap(t => t.keywords)), hideChannels: hide.flatMap(t => t.channels), showKeywords: show.flatMap(t => t.keywords), showChannels: show.flatMap(t => t.channels), showOnChannels: false };
};
const T = (name, show, keywords, channels = [], enabled = true) => ({ name, show, enabled, keywords, channels });
const base = { keywords: [] };
let bad = 0, n = 0;
/* --write prints what the page answers so the expectations can be regenerated from it instead of hand-edited */
const WRITE = process.argv.includes('--write');
const eq = (label, got, want) => { n++; if (WRITE) { console.log('REGEN\t' + label + '\t' + got); return; } if (got !== want) { bad++; console.log('FAIL', label, 'want', want, 'got', got); } };
/* the page hands cardBlocked BOTH forms of a text (folded and accents kept); feeding it norm() only, as this file
   used to, answers a different question - an accented keyword can never match on the folded side. */
const blocked = (topics, title, chan) => { const m = build(compile(base, topics)); const h = x => ({ f: m.norm(x), e: m.normExact(x) }); return m.cardBlocked(h(title), h(chan), false); };
// 1. accents: keyword with accents vs title without, and the reverse
eq('hide nhạc vs "nhac lofi"', blocked([T('m', false, ['nhạc'])], 'nhac lofi 2024', 'X'), false);
eq('hide nhac vs "Nhạc lofi"', blocked([T('m', false, ['nhac'])], 'Nhạc lofi 2024', 'X'), true);
eq('hide =nhạc vs "nhac"', blocked([T('m', false, ['=nhạc'])], 'nhac', 'X'), false);
eq('hide =nhạc vs "nhacccc" (word)', blocked([T('m', false, ['=nhạc'])], 'nhacccc', 'X'), false);
eq('show nhạc keeps "nhac" card', blocked([T('m', true, ['nhạc'])], 'nhac lofi', 'X'), true);
eq('show nhạc hides unrelated', blocked([T('m', true, ['nhạc'])], 'python', 'X'), true);
eq('đ is not d: hide "đá bóng" vs "da bong"', blocked([T('m', false, ['đá bóng'])], 'Da bong hay', 'X'), false);
eq('decomposed NFD keyword', blocked([T('m', false, ['nha\u0323c'])], 'nhac', 'X'), false);
// 2. empty topics
eq('empty show topic: nothing hidden', blocked([T('e', true, [])], 'anything', 'X'), false);
eq('empty hide topic: nothing hidden', blocked([T('e', false, [])], 'anything', 'X'), false);
eq('disabled show topic: nothing hidden', blocked([T('d', true, ['python'], [], false)], 'anything', 'X'), false);
eq('empty show + real hide still hides', blocked([T('e', true, []), T('h', false, ['spam'])], 'spam here', 'X'), true);
eq('no topics', blocked([], 'anything', 'X'), false);
// 3. 50 topics: 25 show, 25 hide, one keyword each
const many = []; for (let i = 0; i < 25; i++) many.push(T('s' + i, true, ['showw' + i])); for (let i = 0; i < 25; i++) many.push(T('h' + i, false, ['hidee' + i]));
eq('50 topics: show #24 card visible', blocked(many, 'x showw24 y', 'C'), false);
eq('50 topics: hide #24 card hidden', blocked(many, 'x hidee24 showw0', 'C'), true);
eq('50 topics: unrelated hidden by Show-only', blocked(many, 'nothing', 'C'), true);
// 4. channel name equals a keyword
eq('hide keyword = channel name hides', blocked([T('h', false, ['=dev'])], 'cool song', 'DEV'), true);
eq('hide keyword = channel name (apostrophe)', blocked([T('h', false, ['=dev'])], 'cool song', "DEV's Expertise"), true);
eq('show keyword = channel name keeps', blocked([T('s', true, ['=dev'])], 'cool song', 'DEV'), false);
eq('hide channel list exact', blocked([T('h', false, [], ['=Some Channel'])], 'x', 'Some Channel'), true);
eq('hide channel list is a whole-WORD match, not exact name: "Some Channel 2" is hidden too', blocked([T('h', false, [], ['Some Channel'])], 'x', 'Some Channel 2'), true);
eq('hide channel list: "Some Channels" is not a word hit', blocked([T('h', false, [], ['Some Channel'])], 'x', 'Some Channels'), false);
eq('show channel list keeps', blocked([T('s', true, [], ['=Some Channel'])], 'x', 'Some Channel'), false);
eq('hide wins over show (same card)', blocked([T('s', true, ['python']), T('h', false, [], [], true)].concat([T('h2', false, ['python'])]), 'python tut', 'X'), true);
if (WRITE) { console.log('REGEN done ' + n + ' cases'); process.exit(0); }
console.log(bad ? 'FAILED ' + bad + '/' + n : 'OK ' + n + ' cases');
process.exit(bad ? 1 : 0);
