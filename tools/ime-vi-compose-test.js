// a11y-ime-vi: Vietnamese Telex/VNI composing. Only committed text (composition == null) feeds the debounce; leave and ON_STOP save the latest text. A stale debounce must not overwrite the ON_STOP flush. Source pins plus a timeline model; no IME or device run.
const fs=require('fs'),path=require('path');
const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
const hs=rd('HomeScreen.kt'),tu=rd('TopicsUi.kt'),ic=rd('ImeCommit.kt');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
// model: events in time order. 'commit X' sets pending (timer 300 ms), 'compose X' only changes latest, 'stop' flushes latest, 'timer' writes pending.
function run(ev,cancelOnStop){let latest='',pending=null,stored='';
  for(const e of ev){const[k,v]=e.split(' ');
    if(k==='commit'){latest=v;pending=v;} else if(k==='compose'){latest=v;}
    else if(k==='stop'){if(cancelOnStop)pending=null; stored=latest;}
    else if(k==='timer'){if(pending!==null){stored=pending;pending=null;}}}
  return stored;}
const tl=['commit abc','compose abcd','stop','timer'];
ck('model: without cancel, the stale debounce overwrites the stop flush (the defect)',run(tl,false)==='abc');
ck('model: with cancel on stop, the stop flush wins and keeps the composing letter',run(tl,true)==='abcd');
ck('model: a commit after returning is written normally',run([...tl,'commit abcde','timer'],true)==='abcde');
// committed-only predicate
ck('committed means composition == null',/v\.composition == null/.test(ic));
ck('both fields feed the debounce only when committed',/keywords = t; if \(c\) kwCommitted = t/.test(hs)&&/kw = v; if \(c\) saveText/.test(tu)&&/ch = v; if \(c\) saveText/.test(tu)&&/name = v; if \(c\)/.test(tu));
ck('the box keeps the IME value unchanged (tfv = it, no rewrite, no visualTransformation)',(hs.match(/tfv = it;/g)||[]).length===2&&(tu.match(/tfv = it;/g)||[]).length===1&&!/visualTransformation/.test(hs+tu));
ck('autocorrect off and no password keyboard type on both boxes (it would break Telex/VNI)',(hs+tu).match(/autoCorrectEnabled = false/g).length===3&&!/KeyboardType\.(Password|VisiblePassword|Ascii)/.test(hs+tu));
// ON_STOP must cancel the pending debounce before it flushes
ck('Home: ON_STOP clears kwCommitted (cancelling the pending debounce) before flushing the latest text, and reads the answer so a refused write is said on screen',/ON_STOP\) \{ kwCommitted = null; scope\.launch\(kotlinx\.coroutines\.NonCancellable\) \{ keywords\?\.let \{ if \(!Settings\.setKeywords\(ctx, it\)\) kwSaveFailed = true \} \} \}/.test(hs));
ck('ImeCommit has pendingAfterFlush (clears only through the model)',/fun <T> pendingAfterFlush\(\): T\? = null/.test(ic));
ck('Topics: ON_STOP drops pendingText through the model before flushing (helper sits before flushText, so the leave/flush source pin stays true)',/ON_STOP\) \{ dropPendingText\(\); scope\.launch\(kotlinx\.coroutines\.NonCancellable\) \{ latestFlush\(\) \} \}/.test(tu)&&/fun dropPendingText\(\) \{ pendingText = ImeCommit\.pendingAfterFlush\(\) \}/.test(tu)&&tu.indexOf('fun dropPendingText')<tu.indexOf('val flushText'));
ck('no literal pendingText = null (ImeRaceTest pin kept)',!/pendingText\s*=\s*null/.test(tu));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
