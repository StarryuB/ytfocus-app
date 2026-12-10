// Preset recall / precision on SYNTHETIC titles (hand written in the style of real YouTube titles, hand labeled). THIS IS NOT A REAL MEASUREMENT:
// the titles are made up by the author, the labels are the author's judgement, the sample is small. It exists to expose wrong calls in both directions, not to give a rate.
// Labels: topics the title belongs to (drama, games, code, study); [] = none; amb = a title whose label is debatable, listed but not scored.
// Label rule: a "tutorial" / "course" that teaches a skill belongs to study as well as to its subject (code). Debatable titles are 'amb' and are not scored.
// Usage: node tests/dom-regression/preset-recall-precision-vi.mjs [--red]
import fs from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const ix = s => { const i = src.indexOf(s); if (i < 0) { console.error('FAIL slice', s); process.exit(2); } return i; };
const a = ix('/* ---------- text normalization'), b = ix('  var kws = arr(CFG.keywords)'), c0 = ix('  function kwMatches('), c1 = ix('  /* Many keywords: one Aho-Corasick');
const J = new Function('CFG', 'arr', src.slice(a, b) + src.slice(c0, c1) + 'return { norm: norm, parseKw: parseKw, kwMatches: kwMatches };')({}, x => x);
const P = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).presets;
const caught = (id, t) => { const nt = J.norm(t); return P.find(p => p.id === id).keywords.some(k => { const q = J.parseKw(k); return q && J.kwMatches(q, nt); }); };
const D = 'drama', G = 'games', C = 'code', S = 'study';
const T = [
 ['Học lập trình Python từ con số 0 | Bài 1', [C, S]], ['Hướng dẫn làm game bằng Unity cho người mới', [C]], ["Game theory explained: the prisoner's dilemma", 'amb'],
 ['Dress code for a job interview: what to wear', []], ['Case study: how Airbnb scaled to 1 billion users', 'amb'], ['Phản ứng của dân mạng về scandal của ca sĩ A', [D]],
 ['Phản ứng hóa học giữa axit và bazơ | Hóa 10', [S]], ['Reacting to my old cringe videos', [D]], ['Review xe VinFast VF8: phản ứng của tôi sau 1 tuần sử dụng', 'amb'],
 ['Liên Quân Mobile rank Thách Đấu cùng team | Tập 12', [G]], ['Minecraft survival tập 100 | Xây nhà dưới nước', [G]], ['Elden Ring boss guide: Malenia no hit', [G]],
 ['Valorant ranked highlights | Radiant gameplay', [G]], ['Speedrun Mario 64 in 5 minutes', [G]], ['Walkthrough of my new apartment | Home tour', []],
 ['Gameplay programming in C++: ability system explained', [C]], ['Genshin Impact 5.0 trailer reaction', [G, D]], ['How I made a game in 7 days | Godot devlog', [C]],
 ['Learn JavaScript in 1 hour | Full course for beginners', [C, S]], ['Java coffee brewing guide at home', []], ['Monty Python best sketches', []],
 ['Python snake care sheet for beginners', []], ['Giải toán lớp 9: phương trình bậc hai', [S]], ['Ôn thi THPT quốc gia môn Toán 2025 | Đề minh họa', [S]],
 ['Khóa học tiếng Anh IELTS 7.0 miễn phí', [S]], ['Calculus 1 full course for beginners', [S]], ['Crash Course Chemistry #1: Atoms', [S]],
 ['Vlog đi học ngày đầu tiên | hài hước', []], ['Học viện Cảnh sát nhân dân | Review tuyển sinh', []], ['Drama showbiz: bóc phốt nghệ sĩ gây sốc cả mạng', [D]],
 ['K-drama Hospital Playlist recap', [D]], ['Prank bạn thân trong đêm | gone wrong', [D]], ['Clickbait thumbnails are destroying YouTube', [D]],
 ['Mukbang bánh tráng trộn | ASMR', []], ['Podcast: Why I quit my job at Google', []], ['Kotlin coroutines tutorial for Android', [C, S]],
 ['Rust vs Go: which language to learn in 2025?', [C]], ['Thuật toán sắp xếp nổi bọt | Cấu trúc dữ liệu và giải thuật', [C]], ['Machine learning from scratch | Neural network in 100 lines', [C]],
 ['Docker và Kubernetes cho người mới bắt đầu', [C]], ['Vật lý 12: dao động điều hòa | Bài giảng đầy đủ', [S]], ['Ngữ văn 12: phân tích bài thơ Sóng', [S]],
 ['Lịch sử Việt Nam lớp 11 | Ôn tập giữa kì 1', [S]], ['Lo-fi hip hop beats to study and relax', 'amb'], ['Pokemon Scarlet nuzlocke ep 3', [G]],
 ['FIFA 24 career mode ep 12: signing a wonderkid', [G]], ['FIFA World Cup 2026 highlights: final', []], ['Chung kết Free Fire World Series 2025', [G]],
 ['Hades: Greek mythology explained', []], ['Hades best build after the patch', [G]], ['NBA game highlights: Lakers vs Warriors', []],
 ['Game of Thrones season 8 recap', []], ['Roblox Studio scripting for beginners', [C]], ['Roblox obby but every minute gets harder', [G]],
 ['Linux for beginners: terminal commands you need', [C]], ['How to learn anything fast: memorization techniques', [S]], ['Lex Fridman Podcast: Elon Musk interview', []],
 ['Ảo thuật bài cực đỉnh | Magic trick tutorial', 'amb'], ['Địa lí lớp 10: vì sao Việt Nam có nhiều sông?', [S]], ['Code review: 5 mistakes junior developers make', [C]],
 ['Con mèo hài hước nhất quả đất', []], ['Promo code SAVE20 for 20% off your first order', []], ['QR code scanner app review', []], ['The Da Vinci Code explained', []], ['Morse code practice for beginners', 'amb'], ['Python ball python morph care guide', []], ['Source code walkthrough of the Linux kernel scheduler', [C]], ['Reaction to the Super Bowl halftime show', [D]], ['Unity vs Unreal for beginners: which engine?', [C]],
 ['Lập trình game bằng Python với Pygame | Bài 1', [C]], ['React hooks tutorial | useEffect explained', [C, S]], ['Phản ứng của bé khi nghe nhạc lần đầu', []],
 ['Tesla Roadster review: my honest reaction', 'amb'], ['Bài giảng Toán cao cấp 1 | Giới hạn của hàm số', [S]], ['Scandal (TV series) best moments', 'amb'],
];
const ids = [D, G, C, S]; const tot = {};
const fn = [], fp = [];
for (const id of ids) { let tp = 0, f1 = 0, f2 = 0; for (const [t, lab] of T) { if (lab === 'amb') continue; const pred = caught(id, t), want = lab.includes(id);
  if (pred && want) tp++; else if (pred && !want) { f1++; fp.push([id, t]); } else if (!pred && want) { f2++; fn.push([id, t]); } }
  tot[id] = { tp, fp: f1, fn: f2, recall: tp + f2 ? (tp / (tp + f2)).toFixed(2) : '-', precision: tp + f1 ? (tp / (tp + f1)).toFixed(2) : '-' }; }
const scored = T.filter(x => x[1] !== 'amb').length;
console.log(`SYNTHETIC: ${T.length} hand-written titles (${scored} scored, ${T.length - scored} ambiguous, not scored). Not a real measurement.`);
console.log('preset | tp | false catch (fp) | miss (fn) | recall | precision'); for (const id of ids) { const r = tot[id]; console.log(`${id} | ${r.tp} | ${r.fp} | ${r.fn} | ${r.recall} | ${r.precision}`); }
console.log('\nfalse catches (preset catches, label says no):'); fp.forEach(([id, t]) => console.log(`  ${id}: ${t}`));
console.log('\nmisses (label says yes, preset does not catch):'); fn.forEach(([id, t]) => console.log(`  ${id}: ${t}`));
console.log('\nambiguous titles, what each preset does:'); for (const [t, l] of T) if (l === 'amb') console.log(`  ${t} -> ${ids.filter(id => caught(id, t)).join(',') || 'none'}`);

if (process.argv.includes('--red') && (fp.length + fn.length)) process.exit(1);
