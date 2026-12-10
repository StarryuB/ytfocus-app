// Keyword box caps. Answers (read from source): a 500-line paste is accepted whole (MAX_LINES 2000); lines are cut at 200 code points on save and KeywordWarnings shows kw_truncated (overLimit);
// a 10k-char line is cut to 200 on save (never stored whole, never fed to the matcher); Topics.parse re-cuts on read; MAX_TOPICS 100.
// DEFECT: the box caps allow 2000 lines x 200 chars = 2000*(200+3) = 406,000 chars, but Topics.compile keeps only MAX_COMPILED_CHARS = 262,144 per list (capChars):
// ONE topic with 2000 long lines is saved whole, shows NO warning, and the filter silently ignores the last ~35% of it. Fix: the box budget is the compile budget, so the cut happens at save and overLimit warns.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const kt=R('app/src/main/java/com/ytfocus/app/inject/KeywordText.kt'),tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt'),ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
const num=(s,re)=>+(re.exec(s)[1].replace(/_/g,''));
const ML=num(kt,/MAX_LINES = ([\d_]+)/),MC=num(kt,/MAX_LINE_CHARS = ([\d_]+)/),CC=256*1024,CL=num(tp,/MAX_COMPILED = ([\d_]+)/),MT=num(tp,/MAX_TOPICS = ([\d_]+)/);
console.log('box caps',ML,'lines x',MC,'chars; compile caps',CL,'lines,',CC,'chars; topics',MT);
chk(ML===2000&&MC===200&&MT===100,'caps are pinned: 2000 lines, 200 code points per line, 100 topics');
chk(/fun lines\(s: String\): List<String> =[^\n]*\.take\(MAX_LINES\)[^\n]*cut\(it\)/.test(kt)||/MAX_COMPILED_CHARS/.test(kt),'lines(): split, trim, drop empty, take MAX_LINES, cut each (a 10k-char line is stored as 200)');
chk(/fun overLimit/.test(kt)&&/stringResource\(R\.string\.kw_truncated/.test(ui),'the UI warns (kw_truncated) when lines() would drop or cut');
// the defect, as arithmetic the code must satisfy: the worst box (2000 lines of 200) must fit the compile budget, or the box must be cut/warned earlier
const worst=ML*(MC+3);
chk(/budget|MAX_BOX_CHARS|MAX_COMPILED_CHARS/.test(kt),'KeywordText cuts a box to the compile char budget at save ('+worst+' > '+CC+' otherwise)');
chk(/fun overLimit[^\n]*(MAX_BOX_CHARS|MAX_COMPILED_CHARS)/.test(kt),'overLimit also warns when the box exceeds that budget');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
