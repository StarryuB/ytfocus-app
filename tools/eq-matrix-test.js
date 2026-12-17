/* "=" (word-boundary) operator matrix on the real injection.js matcher. Boundary = any char that is not a Unicode letter or digit, after norm (accents stripped, lowercase). */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), bIdx=src.indexOf('function anyKw'); const b=src.indexOf('}\n',src.indexOf('return false;',bIdx))+2;
const code=src.slice(a,b);
/* Both forms go in: anyKw(norm(t)) handed the matcher a folded string, so an accented rule was only ever compared
   against folded text and this gate could not tell the two laws apart. */
const mk=kw=>new Function('CFG','return (function(){function arr(x){return Array.isArray(x)?x:[];}'+code+'; return {m:function(t){return anyKw({f:norm(t),e:normExact(t)});}};})()')({keywords:[kw],hideChannels:[],showKeywords:[],showChannels:[]});
// [kw, title, expect, note]
const M=[];const row=(kw,list)=>list.forEach(([t,e,n])=>M.push([kw,t,e,n||'']));
/* The law of 2026-12-17, stated as a row before the matcher implements it: an accented rule matches its own accents
   only. This row must be RED until the exact rule set exists - if it is green on a folded-only matcher, this gate is
   not seeing the accent form at all. */
row('=nhạc',[['nhạc',1,'own accent'],['nhac',0,'accented rule must miss the unaccented title']]);
row('nhac',[['nhạc',1,'unaccented rule still folds every variant']]);
row('=remix',[
 ['premix',0],['remix',1],['remixer',0],['re-mix',0,'hyphen splits the word'],['remix,',1],['remixes',0],['REMIX',1],['Remix!',1],['(remix)',1],['[remix]',1],
 ['"remix"',1],['remix.',1],['remix?',1],['remix:',1],['remix;',1],['a/remix/b',1],['a|remix|b',1],['a_remix_b',1,'underscore is not a letter or digit'],['remix2027',0,'digit neighbour'],['2027remix',0],
 ['premix remix remixer re-mix remix,',1,'the combined string from the request: has two exact words'],['premix remixer re-mix',0],
 ['remix\u3002',1,'ideographic full stop'],['\u300cremix\u300d',1,'CJK corner brackets'],['remix\u2026',1,'ellipsis'],['\u201cremix\u201d',1,'curly quotes'],['remix\u2014mix',1,'em dash'],
 ['remix\u00a0mix',1,'NBSP'],['remix\u200bmix',0,'ZWSP is stripped, so it becomes one word "remixmix"'],['remix\u200d',1],['remix\uFE0F',1,'VS16 stripped'],
 ['\ud83c\udfb5remix\ud83c\udfb5',1,'emoji neighbours'],['#remix',1],['#remix2027',0],['#nonstopremix',0],['\uff52\uff45\uff4d\uff49\uff58',1,'full-width letters fold to ascii'],
 ['r\u00e9mix',1,'accented e folds'],['remi\u0301x',1,'NFD combining mark on i is stripped, giving remix'],['',0],[' ',0]]);
row('=nhạc',[
 ['nhạc sĩ',1,'nhạc is a whole word in "nhạc sĩ"'],['nhac si',1],['NHẠC',1],['nhạcsĩ',0],['âm nhạc',1,'nhạc is its own word after a space'],['ânhạc',0],
 ['Nhạc,remix',1],['nhạc.',1],['nhạc！',1,'full-width exclamation'],['nhạc。',1],['nhạc\u2019',1],['nhạc-trẻ',1],['nhạc_trẻ',1],['nhạc2026',0],['2026nhạc',0],
 ['#nhạctrẻ',0],['#nhạc #trẻ',1],['nhạcvàng',0],['nhacc',0],['nh\u1ea1c',1,'precomposed'],['nha\u0323c',1,'NFD decomposed title'],['nha\u0323c si',1]]);
row('nhạc sĩ',[['Nhạc Sĩ Việt',1],['nhạc',0],['sĩ',0],['nhac si',1],['nhạc  sĩ',1,'double space collapsed']]);
row('=nhạc sĩ',[['Nhạc sĩ Việt',1],['nhạc sĩ,',1],['nhạc sĩa',0],['anhạc sĩ',0],['nhạc',0]]);
row('=đồ',[['Đồ chơi',1],['do choi',1],['độ',1,'đ folds to d and the tone marks are stripped, so độ and đồ are both "do"'],['Đồng hồ',0],['đồ',1],['ĐỒ',1]]);
row('=c++',[['learn c++ now',1,'regex-special chars escaped'],['c+++',1,'+ is not a letter or digit, so the boundary after c++ holds'],['c++',1],['abc++',0],['(c++)',1]]);
row('=.net',[['.net core',1],['asp.net',0,'. precedes: asp then .net: the char before ".net" is p, a letter'],['x .net y',1]]);
row('=a.b',[['a.b',1],['aXb',0,'dot is escaped, not a wildcard']]);
let bad=0;
for(const [kw,t,e,n] of M){const g=mk(kw).m(t)?1:0; if(process.argv.includes("-v"))console.log((g===e?"ok   ":"FAIL ")+JSON.stringify(kw)+" vs "+JSON.stringify(t)+" -> "+(g?"HIDE":"keep"));
 if(g!==e){bad++;console.log('FAIL kw=%j title=%j expected=%s got=%s  %s',kw,t,e,g,n)} }
console.log(bad?'FAIL eq-matrix '+bad+'/'+M.length:'PASS eq-matrix '+M.length+'/'+M.length);process.exit(bad?1:0);
