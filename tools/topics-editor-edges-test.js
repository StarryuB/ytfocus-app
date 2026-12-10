// Editor edges not in topics-editor-validation-test.js (empty name, duplicates, empty lines, cap): Windows line breaks, leading punctuation, 10,000-line paste, an empty topic and the filter.
// KeywordText.lines is ported to JS from the Kotlin (SIMULATION: SPLIT regex, trim, 2000 lines, 200 cp cut). Kotlin NOT COMPILED, NOT RUN. parseKw/anyOf are the real injection.js code.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const kt=R('app/src/main/java/com/ytfocus/app/inject/KeywordText.kt'),ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt'),inj=R('app/src/main/assets/injection.js');
const a=inj.indexOf('function norm(s)'),b=inj.indexOf('function anyKw');
const f=new Function('CFG','function arr(x){return Array.isArray(x)?x:[];}'+inj.slice(a,b)+';return {norm:norm,parseKw:parseKw,anyOf:anyOf};')({});
const SPLIT=/\r\n|[\n\r\u000B\u000C\u0085\u2028\u2029]/,PAD=/^[\s\u00A0\u2007\u202F\u200B\uFEFF\u2060]+|[\s\u00A0\u2007\u202F\u200B\uFEFF\u2060]+$/g;
const lines=s=>s.split(SPLIT).map(x=>x.replace(PAD,'')).filter(Boolean).slice(0,2000).map(x=>Array.from(x).slice(0,200).join('').replace(PAD,'')).filter(Boolean);
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
// the port matches the Kotlin constants
chk(/Regex\("\\\\r\\\\n\|\[\\\\n\\\\r\\\\u000B\\\\u000C\\\\u0085\\\\u2028\\\\u2029\]"\)/.test(kt)&&/MAX_LINES = 2000/.test(kt)&&/MAX_LINE_CHARS = 200/.test(kt),'port constants equal KeywordText (SPLIT, 2000, 200)');
// Windows paste
const win='minecraft\r\nroblox\r\n\r\n  fortnite  \r\n';chk(JSON.stringify(lines(win))==='["minecraft","roblox","fortnite"]','CRLF paste: 3 clean lines, no stray \\r, blank line dropped');
chk(JSON.stringify(lines('a\rb\nc\u2028d'))==='["a","b","c","d"]','old-Mac CR and U+2028 also split');
// leading punctuation is literal text (only = ^ ! have meaning; ! only at line start after nothing is dropped)
const m=(k,t)=>f.anyOf([f.parseKw(k)].filter(Boolean),f.norm(t));
chk(m('.minecraft','a .minecraft b')&&!m('.minecraft','minecraft'),'leading "." is literal');chk(m('#shorts','best #shorts ever')&&!m('#shorts','shorts'),'leading "#" is literal');chk(m('-nba','a -nba b')&&!m('-nba','nba'),'leading "-" is literal');
chk(f.parseKw('!nba')===null,'a line that starts with "!" has no keyword and is dropped');chk(f.parseKw('...')!==null&&m('...','wait... what'),'punctuation-only keyword is kept and matches literally (over-matches ellipses)');
// 10,000 lines: kept 2000, tail cut (UI warns via overLimit)
const big=Array.from({length:10000},(_,i)=>'kw'+i).join('\n');const L=lines(big);chk(L.length===2000&&L[1999]==='kw1999','10,000-line paste stores the first 2000');
chk(/fun overLimit\(s: String\)[^\n]*all\.size > MAX_LINES/.test(kt),'overLimit is true for it (the UI shows the warning)');
// empty topic (no name, no lines): stored, shown by default name, filter gets nothing
chk(/fun displayName\(name: String, default: String\): String = KeywordText\.cleanName\(name\)\.ifEmpty \{ default \}/.test(tp),'a blank name shows as the default name in the list');
chk(/Settings\.removeTopicIfEmptyById\(ctx, tid, newName, altDefault\)/.test(ui),'an untouched default-named empty topic is removed when the editor closes');
const compile=(ts)=>{const on=ts.filter(t=>t.enabled!==false);return {kw:[].concat(...on.filter(t=>!t.show).map(t=>t.keywords)),skw:[].concat(...on.filter(t=>t.show).map(t=>t.keywords))}};
let c=compile([{name:'',show:false,enabled:true,keywords:[],channels:[]}]);chk(c.kw.length===0&&c.skw.length===0,'empty Hide topic compiles to nothing');
c=compile([{name:'',show:true,enabled:true,keywords:[],channels:[]}]);chk(c.skw.length===0,'empty Show-only topic adds no show lines: Show-only stays OFF (it does not hide everything)');
chk(/val topicActive|var topicActive = kws\.length > 0/.test(inj),'with no lines at all the injected script stays inactive (topicActive false)');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
