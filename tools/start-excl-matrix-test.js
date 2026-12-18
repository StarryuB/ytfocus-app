/* "^" (starts-with) and exclusion ("!word", "!=word") matrices on the real injection.js matcher.
   Syntax read from parseKw: NFKC + strip Cf, split on (^|whitespace)"!", each exclusion trimmed, leading "=" = whole word, then norm(). */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), bIdx=src.indexOf('function anyKw'); const b=src.indexOf('}\n',src.indexOf('return false;',bIdx))+2;
const code=src.slice(a,b);
const mk=kw=>new Function('CFG','return (function(){function arr(x){return Array.isArray(x)?x:[];}'+code+'; return {m:function(t){return kwRaw(t);},n:kws.length};})()')({keywords:[kw],hideChannels:[],showKeywords:[],showChannels:[]});
const M=[];const row=(cat,kw,list)=>list.forEach(([t,e,n])=>M.push([cat,kw,t,e,n||'']));
// ---------- "^" starts-with ----------
row('^','^nba',[
 ['nba finals',1],['NBA finals',1],['NBA',1],['top nba',0,'not at start'],['the nba',0],['nbaaa',1,'prefix, not a whole word (use "=" for words)'],["nba's",1],
 ['  nba finals',1,'leading spaces trimmed'],['\u00a0nba finals',1,'leading NBSP trimmed'],['\u200bnba finals',1,'leading ZWSP stripped'],['\u200dnba',1],['\uFEFFnba finals',1,'BOM is Cf, stripped'],
 ['(nba) finals',0,'leading punctuation blocks ^'],['"nba"',0],['#nba',0],['-nba',0],['\u00a1nba',0],['\u300cnba\u300d',0],['\u201cnba\u201d',0],['[nba]',0],['\ud83d\udd25nba',0,'leading emoji blocks ^'],['\ud83d\udd25 nba',0],
 ['\uff2e\uff22\uff21 finals',1,'full-width NBA folds'],['\uff4e\uff42\uff41',1],['nb\u00e1',1,'accent folds'],['nba',1],['Nba',1],['',0],[' ',0],['n ba',0]]);
row('^','^nhạc',[['Nhạc trẻ',1],['nhac tre',0,'accented keyword, unaccented title: no match'],['NHẠC',1],['Nha\u0323c tre',1,'NFD title'],['âm nhạc',0],['nhạcsĩ',1,'prefix'],['  nhạc',1],['\ud83c\udfb5nhạc',0],['#nhạc',0]]);
row('^','^đồ',[['Đồ chơi',1],['do choi',0,'accented keyword, unaccented title: no match'],['ĐỒ',1],['độ',0,'another tone: exact'],['đổ',0],['dong ho',0,'the folded title has no accent to match'],['mua đồ',0],['đồ ăn',1,'same accents, prefix']]);
row('^','^ nba',[['nba x',1,'space after ^ is trimmed']]);
row('^','^NBA',[['nba finals',1,'keyword is normalised too']]);
row('^','＾nba',[['nba finals',1,'full-width caret NFKC-folds to ^'],['top nba',0]]);
row('^','^ｎｂａ',[['nba finals',1,'full-width keyword letters fold']]);
row('^','^',[['anything',0,'empty keyword is dropped, matches nothing'],['',0]]);
row('^','^^nba',[['nba',0,'second ^ is literal text'],['^nba x',1]]);
row('^','^=nba',[['nba x',0,'text is "=nba" after the ^ mode'],['=nba x',1]]);
row('^','=^nba',[['x ^nba y',1,'word mode, text is "^nba"'],['nba',0],['^nba',1]]);
row('^','^c++',[['c++ tutorial',1],['c tutorial',0],['c+++',1],['abc++',0]]);
row('^','^.net',[['.net core',1],['dotnet',0],['x.net',0]]);
// ---------- exclusions ----------
row('excl','remix !=sĩ',[
 ['remix sĩ',0,'blocked by the word exclusion'],['Remix Si',1,'accented exclusion, unaccented title: no exclusion'],['Remix Sĩ',0,'same accents: excluded'],['remix sĩa',1,'sĩa is not the word sĩ'],['remix',1,'exclusion does not match'],['nhạc sĩ remix',0],['remix, sĩ.',0],['remix-sĩ',0,'hyphen is a boundary'],['remix_sĩ',0],['remix sĩ2',1,'digit neighbour'],['remixsĩ',1,'no boundary before sĩ'],['sĩ',0,'no remix at all']]);
row('excl','remix !sĩ',[['remix sĩa',0,'substring exclusion'],['remix asi',1,'accented exclusion does not match unaccented text'],['remix',1],['remix pop',1],['Remix SĨ',0],['remix sĩ',0,'same accents']]);
row('excl','remix !=sĩ !lofi',[['remix lofi',0],['remix sĩ',0],['remix pop',1],['remix lofi sĩ',0],['remix lofis',0,'second exclusion is a substring'],['remix sĩa',1],['remix \u0070op lofi',0]]);
row('excl','remix !hoat hinh',[['remix hoạt hình',0,'multi-word exclusion'],['remix hoat',1],['remix hình hoạt',1,'order matters'],['remix hoạt  hình',0,'norm collapses whitespace in the title']]);
row('excl','remix !=nba !=nfl !=nhl',[['remix nba',0],['remix nfl',0],['remix nhl',0],['remix nbaa',1],['remix mlb',1]]);
row('excl','=remix !=sĩ',[['remix sĩ',0],['premix sĩ',0,'no remix word'],['remix sĩa',1],['remix',1],['REMIX Sĩ',0],['(remix) [sĩ]',0]]);
row('excl','=remix !sĩ',[['remix sĩa',0],['remix',1],['remix asi',1,'accented exclusion, unaccented text'],['remix sĩ',0]]);
row('excl','=remix !=remixer',[['remix remixer',0,'exclusion word present'],['remix',1],['remixer',0,'no remix word'],['remix remixers',1]]);
row('excl','^nba !=draft',[['nba draft',0],['nba finals',1],['top nba draft',0,'no start match'],['nba drafts',1],['nba finals draft',0,'exclusion anywhere in the title'],['nba',1]]);
row('excl','^nba !draft',[['nba drafts',0],['nba finals',1],['nba Draft',0]]);
row('excl','^nba !^x',[['nba x',1,'exclusion "^x" is literal text, not a start anchor'],['nba ^x',0]]);
row('excl','=c !=c++',[['c++ code',0],['c code',1],['c, c++',0]]);
row('excl','=game !=nba !of thrones',[['game of thrones',0],['Game hay nhất',1],['NBA game',0],['game nba2k',1],['Games of Thrones',0,'no game word, no match']]);
row('excl','remix !\uff1dsĩ',[['remix sĩ',0,'full-width = folds, so word exclusion'],['remix sĩa',1]]);
row('excl','remix \uff01sĩ',[['remix sĩ',0,'full-width ! folds to the marker'],['remix',1]]);
row('excl','remix\u00a0!sĩ',[['remix sĩ',0,'NBSP before ! is whitespace after NFKC']]);
row('excl','remix !\u200bsĩ',[['remix sĩ',0,'Cf stripped from the exclusion text']]);
row('excl','remix !SĨ',[['remix si',1,'accented exclusion, unaccented text'],['remix sĩ',0,'same accents'],['remix',1]]);
row('excl','remix !si',[['remix sĩ',0],['remix si',0]]);
row('excl','remix\t!sĩ',[['remix sĩ',0,'tab is whitespace before !']]);
row('excl','remix ! sĩ',[['remix sĩ',0,'space after ! is trimmed'],['remix',1]]);
row('excl','remix  !  =sĩ',[['remix sĩ',0],['remix sĩa',1]]);
row('excl','remix !',[['remix',1,'empty exclusion is dropped, same as plain remix'],['premix',1,'plain keyword is a substring match']]);
row('excl','remix !=',[['remix',1,'"!=" with nothing after is dropped']]);
row('excl','remix!sĩ',[['remix sĩ',0,'no space before !, so it is NOT an exclusion: keyword text is "remix!si"'],['remix!sĩ',1],['remix',0,'plain remix does not match the literal keyword']]);
row('excl','remix !!sĩ',[['remix sĩ',1,'second ! is literal: the exclusion text is "!si"'],['remix !sĩ',0]]);
row('excl','remix !=sĩ!=lofi',[['remix lofi',1,'no space before the second !, one exclusion "si!=lofi"'],['remix sĩ',1],['remix sĩ!=lofi',0]]);
row('excl','!sĩ',[['sĩ',0,'only an exclusion: empty keyword, dropped, matches nothing'],['remix',0]]);
row('excl','!=remix',[['remix',0],['x',0]]);
let bad=0;const byCat={};
for(const [cat,kw,t,e,n] of M){const g=mk(kw).m(t)?1:0;const ok=g===e;byCat[cat]=byCat[cat]||[0,0];byCat[cat][1]++;if(ok)byCat[cat][0]++;
 if(process.argv.includes('-v'))console.log((ok?'ok   ':'FAIL ')+JSON.stringify(kw)+' vs '+JSON.stringify(t)+' -> '+(g?'HIDE':'keep')+(n?'   // '+n:''));
 if(!ok){bad++;console.log('FAIL kw=%j title=%j expected=%s got=%s  %s',kw,t,e,g,n)}}
for(const [c,[o,t]] of Object.entries(byCat))console.log((o===t?'ok   ':'FAIL ')+o+'/'+t+'  '+c);
console.log(bad?'FAIL start+excl matrix '+bad+'/'+M.length:'PASS start+excl matrix '+M.length+'/'+M.length);process.exit(bad?1:0);
