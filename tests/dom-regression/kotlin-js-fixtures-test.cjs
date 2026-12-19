/* Kotlin-vs-JS fixtures. tests/fixtures/kotlin-js-fixtures.json holds input -> expected output read from the Kotlin source (KeywordText.kt, Topics.kt, JsonFilter.kt), for a Kotlin test to load later
   (not written here: no JVM). This script runs the JS side: the REAL injection.js norm/parseKw for the sections both sides implement, and a JS PORT of KeywordText/Topics.compile
   (ported by reading the Kotlin, so a port bug shows as a fixture mismatch) for the Kotlin-only sections. Exit 1 on any mismatch.  node tests/dom-regression/kotlin-js-fixtures-test.cjs */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','..');
const F=JSON.parse(fs.readFileSync(path.join(root,'tests','fixtures','kotlin-js-fixtures.json'),'utf8'));
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), bIdx=src.indexOf('function anyKw'); const b=src.indexOf('}\n',src.indexOf('return false;',bIdx))+2;
const code=src.match(/function arr\(x\)[^\n]*\n/)[0]+src.slice(a,b);
const J=new Function('CFG','return (function(){'+code+'; return {norm:norm,parseKw:parseKw};})()')({keywords:[],hideChannels:[],showKeywords:[],showChannels:[]});
// ---- JS port of KeywordText.kt / Topics.compile
const cp=s=>Array.from(s);
const isPad=c=>/[\s\u00A0\u2007\u202F\u200B\uFEFF\u2060\u001C-\u001F]/.test(c)||/^[\p{Cc}\p{Cf}]$/u.test(c);
const trimPad=s=>{const x=cp(s);let i=0,j=x.length;while(i<j&&isPad(x[i]))i++;while(j>i&&isPad(x[j-1]))j--;return x.slice(i,j).join('')};
const SPLIT=/\r\n|[\n\r\u000B\u000C\u0085\u2028\u2029]/;
const joins=c=>{const p=c.codePointAt(0);return /^[\p{Mn}\p{Me}\p{Mc}]$/u.test(c)||p===0x200D||(p>=0xFE00&&p<=0xFE0F)||(p>=0x1F3FB&&p<=0x1F3FF)||(p>=0xE0020&&p<=0xE007F)};
function cut(l,max=200){const x=cp(l);if(x.length<=max)return l;let e=max;while(e>0&&e<x.length&&(joins(x[e])||x[e-1]==='\u200D'))e--;return x.slice(0,e===0?max:e).join('')}
/* KeywordText composes NFC at every entry that measures or stores text (2026-12-19): the port does too, or a
   decomposed PDF paste is cut differently here than in the app. */
const nfc=s=>s.normalize('NFC');
const lines=s=>nfc(s).split(SPLIT).map(trimPad).filter(Boolean).slice(0,2000).map(l=>trimPad(cut(l))).filter(Boolean);
const line=(s,max=200)=>trimPad(cut(trimPad(nfc(s)),max));
const dkey=l=>l.normalize('NFKC').toLowerCase().replace(/\u00DF/g,'ss').replace(/\u03C2/g,'\u03C3').replace(/\u0131/g,'i').replace(/[\u2018\u2019\u201B\u2032]/g,"'").replace(/\s+/g,' ');
const dedupe=l=>{const s=new Set();return l.filter(x=>{const k=dkey(x);if(s.has(k))return false;s.add(k);return true})};
const cleanName=s=>trimPad(s.replace(/[\r\n\t\u000B\u000C\u0085\u2028\u2029\u00A0\u2007\u202F]+/g,' ').replace(/ {2,}/g,' '));
const capChars=l=>{let used=0,n=0;for(const s of l){used+=s.length+3;if(used>262144)break;n++}return l.slice(0,n)};
const cap=l=>capChars(dedupe(l).slice(0,20000));
function compile(base,topics){const on=topics.filter(t=>t.enabled!==false),hide=on.filter(t=>!t.show),show=on.filter(t=>t.show);
  return {keywords:cap([...base.keywords,...hide.flatMap(t=>t.keywords)]),hideChannels:cap(hide.flatMap(t=>t.channels||[])),showKeywords:cap(show.flatMap(t=>t.keywords)),showChannels:cap(show.flatMap(t=>t.channels||[]))}}
const gen=g=>g.gen?Array.from({length:g.gen.count},(_,i)=>g.gen.prefix+(g.gen.pad?String(i).padStart(g.gen.pad,'0'):i)).map(x=>g.gen.fill?x+g.gen.fill.repeat(g.gen.len-x.length):x):g;
let bad=0,n=0;const eq=(a,b)=>JSON.stringify(a)===JSON.stringify(b);
function chk(sec,name,got,exp){n++;if(!eq(got,exp)){bad++;console.log('MISMATCH',sec,JSON.stringify(name).slice(0,60),'\n   expected',JSON.stringify(exp).slice(0,160),'\n   JS got  ',JSON.stringify(got).slice(0,160))}}
for(const c of F.norm)chk('norm',c.in,J.norm(c.in),c.out);
for(const c of F.kw){const r=J.parseKw(c.in);chk('kw',c.in,r?{mode:r.mode,text:r.text,excl:r.excl.map(e=>[e.text,e.word])}:null,c.out)}
for(const c of F.lines)chk('lines',c.in,lines(c.in),c.out);
for(const c of F.line)chk('line',c.in,line(c.in),c.out);
for(const c of F.cleanName)chk('cleanName',c.in,cleanName(c.in),c.out);
for(const c of F.dedupe)chk('dedupe',c.in,dedupe(c.in),c.out);
for(const c of F.compile){const topics=c.topics.map(t=>Object.assign({},t,{keywords:gen(t.keywords),channels:t.channels?gen(t.channels):[]}));const r=compile({keywords:c.base||[]},topics);
  const view=c.expect.count?Object.fromEntries(Object.keys(c.expect.count).map(k=>[k,r[k].length])):r;chk('compile',c.name,view,c.expect.count||c.expect)}
for(const c of F.compile.filter(x=>x.expect.last)){const topics=c.topics.map(t=>Object.assign({},t,{keywords:gen(t.keywords),channels:[]}));const r=compile({keywords:[]},topics);chk('compile-last',c.name,r.keywords[r.keywords.length-1],c.expect.last)}
console.log('fixtures',n,'mismatches',bad);process.exit(bad?1:0);
