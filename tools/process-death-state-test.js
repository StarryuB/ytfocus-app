// process-death-state: text typed on the Keywords page and the topic editor is also saved when the app stops (Home, recents swipe), not only on Back and after the 300 ms debounce: a word the IME still composes is never "committed", so it would be lost. Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const hs=rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'),tu=rd('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
const body=(s,start,end)=>{const a=s.indexOf(start);const b=s.indexOf(end,a+1);return a<0?'':s.slice(a,b<0?undefined:b);};
const kw=body(hs,'fun KeywordsPage(','/** One notice as a quiet note line'),te=body(tu,'fun TopicEditPage(','private fun Field(');
ck('scanned the Keywords page body',kw.length>500);ck('scanned the topic editor body',te.length>500);
ck('Keywords page flushes on ON_STOP',/Lifecycle\.Event\.ON_STOP[^]*?Settings\.setKeywords\(ctx, /.test(kw));
ck('Keywords stop flush sits before the loading early return',kw.indexOf('Lifecycle.Event.ON_STOP')>0&&kw.indexOf('Lifecycle.Event.ON_STOP')<kw.indexOf('if (rawKw == null)'));
ck('topic editor flushes on ON_STOP with the same leave logic',/Lifecycle\.Event\.ON_STOP[^]*?latestFlush\(\)/.test(te)&&/rememberUpdatedState\(flushText\)/.test(te)&&/val flushText: suspend \(\) -> Unit = \{[^]*?ImeCommit\.unsavedOnLeave/.test(te));
ck('topic editor leave uses flushText too (one save path)',/val leave: \(\) -> Unit = \{\s*scope\.launch \{\s*flushText\(\)/.test(te));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
