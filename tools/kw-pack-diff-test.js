/* The packed rule list (packRules) against the object list the page used before (parseKw results), same input, same
   verdict. The packed list is what the page matches with now: the phrases stay strings, the mode and the exclusions are
   typed arrays (docs/KEYWORD-MEMORY.md). anyOf takes either shape, so one corpus goes through both.
   Usage: node tools/kw-pack-diff-test.js   (NODE_PATH=<jsdom> not needed: no DOM here) */
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function onChannelPage');
if (a < 0 || b < 0) { console.log('FAIL slice markers moved (function norm(s) / function onChannelPage)'); process.exit(1) }
const body = src.slice(a, b);
const E = new Function('var CFG={keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};function arr(x){return Array.isArray(x)?x:[];}' + body +
  '; return {norm:norm,parseKw:parseKw,kwMatches:kwMatches,anyOf:anyOf,packRules:packRules,packParts:packParts,chanKw:chanKw};')();

const corpus = require(path.join(root, 'tools/corpus/corpus.js')).map(x => x[0]);

/* keyword lines of every shape the box accepts, plus the shapes that used to break a parser */
const EDGE = ['game', '=game', '^game', 'game night', 'game !nba', '=game !=nba', 'nhạc', '=nhạc', 'nhac', 'kỹ', 'kĩ',
  'Ｆｕｌｌ Ｗｉｄｔｈ', 'ｇａｍｅ', 'a.b', '=a.b', 'C++', '=C++', '^top 10', 'top10', 'đ', 'd', 'ß', 'ss', 'İstanbul',
  'ΣΟΦΟΣ', 'σοφός', 'e\u0301', 'é', '👨‍👩‍👧 family', '𝔤𝔞𝔪𝔢', 'ⓖⓐⓜⓔ', 'x'.repeat(120), '=x'.repeat(60), 'a\u00A0b',
  'trailing!', '!only', '=  spaced  ', 'Ünïcödé', 'İ', 'ı', 'ﬁle', 'file'];
function pick(seed) { let s = seed >>> 0; return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296 } }
const rnd = pick(20261215);
function wordOf(t) { const w = t.split(/[^\p{L}\p{N}]+/u).filter(x => x.length > 2); return w.length ? w[Math.floor(rnd() * w.length)] : 'video' }
const lines = EDGE.concat(corpus.slice(0, 120).map(t => {
  const w = wordOf(t), r = rnd();
  if (r < 0.2) return '=' + w;
  if (r < 0.35) return '^' + w;
  if (r < 0.5) return w + ' !' + wordOf(t).slice(0, 3);
  if (r < 0.6) return w + ' ' + wordOf(corpus[Math.floor(rnd() * corpus.length)]);
  return w;
}));
const texts = corpus.concat(EDGE).concat(corpus.map(t => t.toUpperCase())).concat(corpus.map(t => t.normalize('NFD')));

const objList = lines.map(E.parseKw).filter(Boolean);
const packed = E.packRules(lines, false);
if (packed.n !== objList.length) { console.log('FAIL packRules kept ' + packed.n + ' of ' + objList.length + ' lines'); process.exit(1) }

let checks = 0, diff = 0, hits = 0;
for (const t of texts) {
  const h = E.norm(t);
  if (!h) continue;
  /* the old representation, then the packed one, then the independent plain loop over kwMatches */
  const byObj = E.anyOf(objList, h);
  const byPack = E.anyOf(packed, h);
  const byLoop = objList.some(k => E.kwMatches(k, h));
  checks++;
  if (byPack) hits++;
  if (byObj !== byPack || byLoop !== byPack) {
    diff++;
    if (diff < 6) console.log('DIFF ' + JSON.stringify(t.slice(0, 40)) + ' object=' + byObj + ' packed=' + byPack + ' loop=' + byLoop);
  }
}
console.log('packed vs object list: ' + checks + ' texts, ' + hits + ' hits, ' + diff + ' differences');

/* the other direction: a list of words the corpus does not contain, so almost every text is a miss */
const rare = ['zzqx', '=qqwv', '^zzzz', 'qwertyuiop', '=xyzzy', 'plugh', 'zzyzx', '=qzx', '^vvvv', 'kwzebra'];
for (let i = 0; i < 30; i++) rare.push('rare' + i + 'q');
const rareObj = rare.map(E.parseKw).filter(Boolean), rarePack = E.packRules(rare, false);
let rareChecks = 0, rareDiff = 0, rareHits = 0;
for (const t of texts) {
  const h = E.norm(t);
  if (!h) continue;
  const byObj = E.anyOf(rareObj, h), byPack = E.anyOf(rarePack, h);
  rareChecks++;
  if (byPack) rareHits++;
  if (byObj !== byPack || E.anyOf(rareObj, h) !== rareObj.some(k => E.kwMatches(k, h))) { rareDiff++; if (rareDiff < 4) console.log('DIFF rare ' + JSON.stringify(t.slice(0, 30))) }
}
console.log('rare list (mostly misses): ' + rareChecks + ' texts, ' + rareHits + ' hits, ' + rareDiff + ' differences');

/* prefixes that are prefixes of each other, and words nested inside other words: the case a bucket index gets wrong
   if it matches a phrase only at its first two characters or skips the phrases that start the same way */
const NESTED = ['game', 'games', 'gameplay', 'game play', '=game', '=games', '^game', '^gameplay', 'play', '=play', 'me',
  'ame', 'ga', 'g', 'gam', 'game!', 'a game', 'game night', 'game nights', 'night', 'nights', 'game night extra',
  'abc', 'abcd', 'abcde', '=abcd', '^abc', 'bc', 'cd', 'de', 'bcd', 'cde', 'abcd !x', 'xabcd', 'abcdx'];
const nestedTexts = ['game', 'games', 'gameplay video', 'game play', 'a game night', 'game nights', 'game night extra',
  'abcd', 'abcde', 'xabcd', 'abcdx', 'abc def', 'bcde', 'play games', 'gaming', 'gam', 'ga', 'night', 'the game!',
  'Games Night', 'gameplay', 'night game', 'game night extra long title'];
const nestedObj = NESTED.map(E.parseKw).filter(Boolean), nestedPack = E.packRules(NESTED, false);
let nChecks = 0, nDiff = 0, nHits = 0;
for (const t of nestedTexts.concat(texts.slice(0, 200))) {
  const h = E.norm(t);
  if (!h) continue;
  const byObj = E.anyOf(nestedObj, h), byPack = E.anyOf(nestedPack, h), byLoop = nestedObj.some(k => E.kwMatches(k, h));
  nChecks++;
  if (byPack) nHits++;
  if (byObj !== byPack || byLoop !== byPack) { nDiff++; if (nDiff < 5) console.log('DIFF nested ' + JSON.stringify(t) + ' object=' + byObj + ' packed=' + byPack + ' loop=' + byLoop) }
}
/* and every phrase of the set must match itself, and every strict prefix of it that is not a phrase of the set must not
   be a hit on its own text: this is where "starts with" and "exact word" separate */
for (const w of NESTED) {
  const k = E.parseKw(w);
  if (!k) continue;
  /* the phrase against its own text (markers stripped), which is where "starts with" and "exact word" separate */
  const h = k.text;
  nChecks++;
  const want = E.kwMatches(k, h);
  if (E.anyOf(nestedPack, h) !== want) { nDiff++; console.log('DIFF nested self ' + JSON.stringify(w) + ' want=' + want) }
}
console.log('nested prefixes: ' + nChecks + ' texts, ' + nHits + ' hits, ' + nDiff + ' differences');

/* the production path against the fallback path: the app sends the list already parsed (packParts, JsonFilter.packForPage)
   and the page parses the raw lines only when the config has no parsed field (packRules). Both must answer the same. */
const partsOf = list => list.map(k => [k.mode === 'word' ? 1 : k.mode === 'starts' ? 2 : 0, k.text].concat(k.excl.flatMap(e => [e.text, e.word ? 1 : 0])));
const fromParts = E.packParts(partsOf(objList));
let pChecks = 0, pDiff = 0, pHits = 0;
for (const t of texts) {
  const h = E.norm(t);
  if (!h) continue;
  const byRaw = E.anyOf(E.packRules(lines, false), h), byParts = E.anyOf(fromParts, h);
  pChecks++;
  if (byParts) pHits++;
  if (byRaw !== byParts) { pDiff++; if (pDiff < 5) console.log('DIFF parsed-vs-raw ' + JSON.stringify(t.slice(0, 40)) + ' raw=' + byRaw + ' parts=' + byParts) }
}
console.log('parsed config vs raw config: ' + pChecks + ' texts, ' + pHits + ' hits, ' + pDiff + ' differences');

/* the channel lists go through the same packing with the whole-word transform (hideChannels / showChannels) */
const chLines = ['Some Channel', '=Some Channel', 'nhạc thiếu nhi', 'Channel 7', '3Blue1Brown'];
const chObj = E.chanKw(chLines), chPack = E.packRules(chLines, true);
let chChecks = 0, chDiff = 0;
for (const t of ['Some Channel', 'some channel', 'Some Channel 2', 'nhạc thiếu nhi', 'Nhac Thieu Nhi', 'Channel 7', 'Channel 70', '3Blue1Brown', 'x3Blue1Brown', '']) {
  const h = E.norm(t);
  const byObj = !!h && chObj.some(k => E.kwMatches(k, h));
  const byPack = !!h && E.anyOf(chPack, h);
  chChecks++;
  if (byObj !== byPack) { chDiff++; console.log('DIFF channel ' + JSON.stringify(t) + ' object=' + byObj + ' packed=' + byPack) }
}
console.log('packed vs object channel list: ' + chChecks + ' names, ' + chDiff + ' differences');

if (diff || chDiff || rareDiff || nDiff || pDiff || hits < 100 || rareHits > rareChecks / 5) { console.log('FAIL kw-pack-diff'); process.exit(1) }
console.log('ok kw-pack-diff');
