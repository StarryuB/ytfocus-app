// Channel-name matching vs REAL channel names. Real injection.js norm/parseKw/chanKw/cardBlocked slice.
// Usage: node tests/dom-regression/channel-real-names.mjs [--tsv FILE] [--red]
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const ix = s => { const i = src.indexOf(s); if (i < 0) { console.error('FAIL slice', s); process.exit(2); } return i; };
const a = ix('/* ---------- text normalization'), b = ix('  var kws = arr(CFG.keywords)'), c0 = ix('  function kwMatches('), c1 = ix('  /* Many keywords: one Aho-Corasick');
const body = src.slice(a, b) + 'function chanKw(l) { return arr(l).map(function (x) { return parseKw("=" + jtrim(String(x)).replace(/^[=^]+/, "")); }).filter(Boolean); }\n' + src.slice(c0, c1) + 'return { norm: norm, parseKw: parseKw, chanKw: chanKw, kwMatches: kwMatches };';
const M = new Function('CFG', 'arr', body)({}, x => (Array.isArray(x) ? x : []));
const chHit = (line, name) => { const k = M.chanKw([line]); return k.length > 0 && M.kwMatches(k[0], M.norm(name)); };      // Hide channels / Show channels line
const kwHit = (line, name) => { const k = M.parseKw(line); return !!k && M.kwMatches(k, M.norm(name)); };                    // plain keyword, which is also tried on the channel text
// [list, line, channel name, user expects hide?, kind, why]  list: 'ch' = channel list, 'kw' = keyword box
const T = [
 ['ch', 'Vevo', 'TaylorSwiftVEVO', 1, 'TRAP', 'VEVO channels are one word "ArtistVEVO": whole-word "Vevo" misses them, use keyword "vevo"'],
 ['kw', 'vevo', 'TaylorSwiftVEVO', 1, 'OK', 'keyword (contains) catches it'],
 ['ch', 'Taylor Swift', 'Taylor Swift', 1, 'OK', ''],
 ['ch', 'Taylor Swift', 'TaylorSwiftVEVO', 0, 'OK', ''],
 ['ch', 'Taylor Swift', 'Taylor Swift Official', 1, 'TRAP', 'whole-WORD list: the longer name is hidden too (documented)'],
 ['ch', 'Taylor Swift', 'Taylor Swift Fan Page', 1, 'TRAP', 'a fan channel is hidden with the artist'],
 ['ch', 'Official', 'Blender Official', 1, 'TRAP', 'generic word hides every channel that has it'],
 ['kw', 'official', 'Blender Official', 1, 'TRAP', 'keyword "official" also judges channel names, so it hides every "Official" channel, not only videos titled so'],
 ['kw', 'vlog', 'Daily Vlogs', 1, 'TRAP', 'a title keyword reaches channel names'],
 ['ch', 'MrBeast', 'MrBeast', 1, 'OK', ''],
 ['ch', 'MrBeast', 'MrBeast Gaming', 1, 'TRAP', 'sub-channel hidden too'],
 ['ch', 'MrBeast', 'Mr Beast', 0, 'TRAP', 'space variant is another name'],
 ['ch', 'Sơn Tùng M-TP', 'Sơn Tùng M-TP', 1, 'OK', ''],
 ['ch', 'Son Tung M-TP', 'Sơn Tùng M-TP', 1, 'OK', 'unaccented line matches accented name'],
 ['ch', 'Sơn Tùng M-TP', 'SON TUNG M-TP OFFICIAL', 1, 'TRAP', 'longer name'],
 ['ch', 'Sơn Tùng M-TP', 'Son Tung M TP', 1, 'TRAP', 'a hyphen is a word boundary but not the same text as a space; punctuation is not folded to a space'],
 ['ch', 'Đen Vâu', 'Den Vau', 1, 'OK', ''],
 ['ch', 'Đen', 'Đen Vâu', 1, 'TRAP', 'one-word channel also hides every channel with that word (Đen = black / a name)'],
 ['ch', 'Vtv24', 'VTV24', 1, 'OK', ''],
 ['ch', 'VTV', 'VTV24', 0, 'TRAP', 'digit glued: VTV does not match VTV24 (whole word)'],
 ['ch', 'Kurzgesagt – In a Nutshell', 'Kurzgesagt – In a Nutshell', 1, 'OK', 'en dash name'],
 ['ch', 'Kurzgesagt - In a Nutshell', 'Kurzgesagt – In a Nutshell', 1, 'TRAP', 'typed hyphen vs en dash are different characters (only boundaries treat both as separators)'],
 ['ch', 'Kurzgesagt', 'Kurzgesagt – In a Nutshell', 1, 'TRAP', 'short name hides the full name (usually wanted)'],
 ['ch', 'TED', 'TED-Ed', 1, 'TRAP', 'documented'],
 ['ch', 'TED', 'TEDx Talks', 0, 'OK', ''],
 ['ch', 'Blender™', 'Blender', 1, 'BUG', 'NFKD turns the trade mark sign into "tm": the line becomes "blendertm" and no longer matches the plain name'],
 ['ch', 'Blender', 'Blender™', 1, 'BUG', 'the channel with the sign is "blendertm": the word boundary is lost, so the plain line misses it'],
 ['ch', 'Vox', 'Vox ✓', 1, 'OK', 'verified tick in name'],
 ['ch', 'Dude Perfect', '🔥 Dude Perfect 🔥', 1, 'OK', 'emoji around'],
 ['ch', '🔥 Dude Perfect', 'Dude Perfect', 1, 'TRAP', 'line with emoji: emoji kept in text so it does not match the plain name'],
 ['ch', 'AT&T', 'AT&T Business', 1, 'TRAP', 'whole word then more words'],
 ['ch', 'C++ Weekly', 'C++ Weekly With Jason Turner', 1, 'TRAP', 'longer name'],
 ['ch', 'Lex Fridman', 'Lex Clips', 0, 'OK', ''],
 ['ch', 'Fireship', 'Fireship', 1, 'OK', ''],
 ['ch', '@fireship', 'Fireship', 0, 'TRAP', 'handle lines match nothing (known, proposal on the list)'],
 ['ch', 'Some | Channel', 'Some | Channel', 1, 'OK', 'pipe is a separator'],
 ['ch', 'Tom !Jerry', 'Tom !Jerry', 1, 'TRAP', 'a channel NAME containing " !" is read as an exclusion ("Tom" minus "Jerry"), so the real name never matches (proposal: channel lines take no exclusions)'],
 ['ch', 'Oh! Channel', 'Oh! Channel', 1, 'OK', '! glued to the word is plain text'],
 ['ch', 'Yes ! No', 'Yes ! No', 1, 'TRAP', 'same: " ! " splits'],
 ['ch', 'Dr. Dre', 'Dr. Dre', 1, 'OK', ''],
 ['ch', '=Zed', 'Zed', 1, 'OK', 'leading = stripped'],
 ['ch', '^Zed', 'Zed', 1, 'OK', 'leading ^ stripped'],
 ['ch', '=^Zed', 'Zed', 1, 'OK', ''],
 ['ch', 'Çiğdem', 'Cigdem', 1, 'OK', ''],
 ['ch', 'Işık', 'ISIK', 1, 'OK', 'dotless i folds now'],
 ['ch', 'ABC', 'ABC News', 1, 'TRAP', 'short common name hides all "ABC ..." channels'],
 ['ch', 'ABC', 'ABC-Kids', 1, 'TRAP', 'same'],
 ['ch', 'BBC', 'BBC News', 1, 'TRAP', 'same'],
 ['ch', 'CNN', 'CNN Brasil', 1, 'TRAP', 'same'],
];
let bad = 0, hardBad = 0; const out = [];
for (const [l, line, name, want, kind, why] of T) {
  const got = (l === 'ch' ? chHit(line, name) : kwHit(line, name)) ? 1 : 0;
  if (got !== want) { bad++; if (kind === 'BUG' || kind === 'OK') hardBad++; out.push(`${kind === 'TRAP' ? 'TRAP' : kind === 'BUG' ? 'BUG ' : 'FAIL'} [${l}] ${JSON.stringify(line)} vs ${JSON.stringify(name)}: user expects ${want ? 'hide' : 'keep'}, got ${got ? 'hide' : 'keep'} -- ${why}`); }
}
console.log(`A. battery: ${T.length} cases; ${bad} differ from the user's expectation (${hardBad} are bugs or failed controls, the rest follow the documented rule):`); out.forEach(l => console.log('  ' + l));
// B. real channel names
const text = o => !o ? '' : typeof o === 'string' ? o : o.simpleText || (Array.isArray(o.runs) ? o.runs.map(r => r.text || '').join('') : '') || o.content || '';
const lockCh = o => { try { return o.metadata.lockupMetadataViewModel.metadata.contentMetadataViewModel.metadataRows[0].metadataParts[0].text.content || ''; } catch { return ''; } };
const cards = new Map();
const walk = o => { if (Array.isArray(o)) { o.forEach(walk); return; } if (!o || typeof o !== 'object') return;
  const id = typeof o.videoId === 'string' ? o.videoId : (o.contentType === 'LOCKUP_CONTENT_TYPE_VIDEO' ? o.contentId : null);
  if (id) { let t = text(o.title) || text(o.headline); try { t = t || o.metadata.lockupMetadataViewModel.title.content; } catch {} const c = (text(o.ownerText) || text(o.shortBylineText) || text(o.longBylineText) || text(o.bylineText) || lockCh(o)).trim(); if (t && t.trim() && c) cards.set(id + '|' + t.trim(), { id, t: t.trim(), c }); }
  for (const k in o) walk(o[k]); };
const dir = path.join(root, 'tests/fixtures/json-corpus');
for (const f of fs.readdirSync(dir).filter(f => f.endsWith('.json.gz'))) { try { walk(JSON.parse(zlib.gunzipSync(fs.readFileSync(path.join(dir, f))).toString('utf8'))); } catch {} }
try { walk(JSON.parse(fs.readFileSync(path.join(root, 'tests/fixtures/real-card-parity.json'), 'utf8'))); } catch {}
const ti = process.argv.indexOf('--tsv');
if (ti > 0) for (const line of fs.readFileSync(process.argv[ti + 1], 'utf8').split('\n')) { if (!line || line[0] === '#') continue; const f = line.split('\t'); if (f.length >= 6 && f[5]) cards.set(f[3] + '|' + f[4], { id: f[3], t: f[4], c: f[5] }); }
const corpus = [...cards.values()]; const chans = [...new Set(corpus.map(c => c.c))];
console.log(`\nB. ${corpus.length} real cards with a channel text, ${chans.length} distinct channel names.`);
const ex = (l, n = 4) => l.slice(0, n).map(x => JSON.stringify(x.slice(0, 40))).join(' ; ');
const kinds = { 'has non-ASCII symbol (emoji, ™, ✓, …)': /[\u2122\u00AE\u2713\u2714\u{1F000}-\u{1FAFF}\u2600-\u27BF]/u, 'has " ! " or leading "!"': /(^|\s)!/, 'has | or & or + or #': /[|&+#]/, 'has digits': /\d/, 'ends with Official/VEVO/TV/Channel/Records/Music': /(official|vevo|tv|channel|records|music)$/i, 'has accents/diacritics': /[^\u0000-\u007f]/, 'single word': /^\S+$/ };
for (const [k, re] of Object.entries(kinds)) { const l = chans.filter(c => re.test(c)); console.log(`  ${k}: ${l.length}${l.length ? '  e.g. ' + ex(l) : ''}`); }
// self-match: does a channel line made of the exact displayed name hide its own cards? (must be 100%)
let selfFail = []; for (const c of chans) if (!chHit(c, c)) selfFail.push(c);
console.log(`\n   self-match: Hide-channel line = the exact displayed name must hide that channel: ${chans.length - selfFail.length}/${chans.length} ok${selfFail.length ? '  FAIL e.g. ' + ex(selfFail, 6) : ''}`);
// collateral: one channel name used as a line hides how many OTHER channels?
const coll = chans.map(c => ({ c, others: chans.filter(o => o !== c && chHit(c, o)) })).filter(x => x.others.length);
console.log(`   collateral: ${coll.length} of ${chans.length} names, used as a line, also hide other channels in this corpus${coll.length ? '  e.g. ' + coll.slice(0, 4).map(x => JSON.stringify(x.c.slice(0, 25)) + '->' + ex(x.others, 2)).join(' ; ') : ''}`);
// channel name equal to / inside a title: keyword on channel text hides the channel's other videos
const same = corpus.filter(c => M.norm(c.t).includes(M.norm(c.c)) && M.norm(c.c).length > 2);
console.log(`   channel name appears inside its own video title: ${same.length} of ${corpus.length}  e.g. ${ex(same.map(x => x.t + ' / ' + x.c), 3)}`);
// keyword (contains) hits on channel only: title keyword that matches the channel text but not the title
const wordsOfChan = new Map(); for (const c of chans) for (const w of M.norm(c).split(/[^\p{L}\p{N}]+/u)) if (w.length >= 3) wordsOfChan.set(w, (wordsOfChan.get(w) || 0) + 1);
let onlyCh = 0, exs = []; for (const [w] of [...wordsOfChan].sort((x, y) => y[1] - x[1]).slice(0, 40)) { const l = corpus.filter(c => kwHit(w, c.c) && !kwHit(w, c.t)); onlyCh += l.length; if (l.length && exs.length < 5) exs.push(`"${w}" ${l.length}`); }
console.log(`   keywords that are the 40 commonest channel words: cards hidden ONLY because of the channel text (title does not have it): ${onlyCh}  e.g. ${exs.join(', ')}`);
const nch = corpus.filter(c => !c.c).length; console.log(`   cards without a channel text: ${nch}`);
if (process.argv.includes('--red') && hardBad + selfFail.length) process.exit(1);
