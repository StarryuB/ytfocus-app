// Channel box in the topic editor. Source pins (NOT COMPILED, NOT RUN: no JVM) + real chanKw/anyOf (injection.js).
// Answers: (1) any text is accepted and stored: Topics.mergeText -> KeywordText.line (trim, cut at 200 cp), blank lines dropped, 2000 lines max. (2) case and accents are kept as typed; only matching folds (the editor shows what you typed, so there is nothing to misread;
// "TED" and "ted" are the same entry to the filter). (3) duplicates are stored as typed (2 lines) and counted once by compile (dedupeKey: NFKC, case, spaces; accents stay distinct). (4) the channel box shows NO lint (KeywordWarnings(ch, max = 0)): only the over-limit notice;
// a pasted URL, @handle or UC id is saved verbatim and never matches a display name, silently (known from channel-matching; a warning needs a new string = the owner's decision, so this is a proposal, not a RED).
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt'),kt=R('app/src/main/java/com/ytfocus/app/inject/KeywordText.kt'),inj=R('app/src/main/assets/injection.js');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
chk(/channels = t\.channels\.map \{ KeywordText\.line\(it\) \}\.filter \{ it\.isNotEmpty\(\) \}\.take\(KeywordText\.MAX_LINES\)/.test(tp),'save: each channel line trimmed and cut, blanks dropped, 2000 max; no case/accent folding on save');
chk(!/lowercase|normalize/i.test(tp.slice(tp.indexOf('fun mergeText'),tp.indexOf('fun mergeText')+600)),'mergeText does not fold case or accents');
chk(/KeywordWarnings\(ch, max = 0\)/.test(ui),'channel box: lint disabled (max = 0), over-limit notice only');
chk(!/URL|handle|youtube\.com|@/.test(R('app/src/main/java/com/ytfocus/app/inject/KeywordLint.kt').replace(/\/\*[\s\S]*?\*\//g,'').replace(/\/\/.*/g,'')),'KeywordLint has no URL/@handle check');
chk(/distinctBy \{ dedupeKey\(it\) \}/.test(kt)&&/\.lowercase\(\)/.test(kt)&&/cap\(show\.asSequence\(\)\.flatMap \{ it\.channels\.asSequence\(\) \}\)/.test(tp),'compile dedupes channel lines by dedupeKey (case-insensitive, accents distinct)');
// real matcher: duplicates and case do not change the result
const a=inj.indexOf('function norm(s)'),b=inj.indexOf('function anyKw');
const f=new Function('CFG','function arr(x){return Array.isArray(x)?x:[];}'+inj.slice(a,b)+';return {norm:norm,chanKw:chanKw,anyOf:anyOf};')({});
const hit=(e,c)=>f.anyOf(f.chanKw(e),f.norm(c));
chk(hit(['TED','ted','Ted'],'TED Talks')===hit(['TED'],'TED Talks'),'duplicate / re-cased entries give the same result as one');
chk(hit(['Sơn Tùng M-TP'],'son tung m-tp')&&hit(['son tung'],'Sơn Tùng M-TP'),'stored as typed, matched folded (accents either way)');
chk(!hit(['https://www.youtube.com/@ted'],'TED')&&!hit(['@ted'],'TED')&&!hit(['UCsT0YIqwnpJCM-mx7-gSA4Q'],'TED'),'URL, @handle and UC id are accepted and saved but never match a display name');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
