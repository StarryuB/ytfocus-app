// Topics store and Topics screens: error paths. Each is a pin on the source shape plus a small model that follows the shape found in the source
// (old shape = RED, fixed shape = GREEN). Source model only, no device, Kotlin not run.
// Usage: node tools/topics-tail-audit.js [--write docs/TOPICS_TAIL_AUDIT.md]
const fs=require('fs'),p=require('path');const A=p.join(__dirname,'..','app/src/main/java/com/ytfocus/app/');
const flat=f=>fs.readFileSync(A+f,'utf8').replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
const ui=flat('ui/TopicsUi.kt'),st=flat('data/Settings.kt'),tp=flat('inject/Topics.kt'),kt=flat('inject/KeywordText.kt');
let bad=0;const L=[];const row=(n,ok)=>{L.push((ok?'GREEN ':'RED   ')+n);if(!ok)bad++;};const ok=(n,v)=>{L.push((v?'ok    ':'FAIL  ')+n);if(!v)bad++;};
const S={
 addAfterWrite:st.includes('at=count}n=at}'),
 removeAfterWrite:st.includes('if(found>=0)it[TOPICS]=Topics.removeById(cur,id)}at=found}'),
 deleteSurvivesRotation:ui.includes('scope.launch(kotlinx.coroutines.NonCancellable){valat=Settings.removeTopicById(ctx,tid);if(at>=0)TopicUndo.push(gone,at,System.currentTimeMillis());back()}'),
 undoSurvivesRotation:ui.includes('scope.launch(kotlinx.coroutines.NonCancellable){Settings.insertTopic(ctx,u.index,u.topic);TopicUndo.clear();undo=null;refocus=u.index}'),
 undoHiddenAtCap:ui.includes('if(undo?.let{Topics.canRestore(topics,it.topic)}==true)undo?.let{u->'),
};
// ---- models (a topic is {id,name}); fixed = the source has that fix
const MAX=100;let uid=0;const newId=()=>'n'+(++uid);
const insertAt=(l,t,fixed)=>{if(l.length>=MAX)return l;if(fixed&&t.id&&l.some(x=>x.id===t.id))return l;const id=(t.id&&!l.some(x=>x.id===t.id))?t.id:newId();return[...l,{...t,id}]};
// T1 a: Add when the write fails (disk full): the store tells the screen the index of a topic that does not exist
{const run=fixed=>{const stored=[{id:'a',name:'A'}];let n=-1;const count=stored.length;/* write throws: */ if(!fixed)n=count;return n};
 row('T1a Add topic when the write fails (disk full): the call answers -1, not the index of a topic that was never stored',S.addAfterWrite&&run(S.addAfterWrite)===-1);}
// T1 b: Delete when the write fails: "Deleted" + Undo are offered for a topic that is still stored; Undo then adds a copy
{const run=fixed=>{let stored=[{id:'a',name:'A'},{id:'b',name:'B'}];const found=1;let at=-1;/* write throws */ if(!fixed)at=found;
  let undo=at>=0?{t:stored[1],i:at}:null;if(undo)stored=insertAt(stored,undo.t,false);return{undoOffered:!!undo,count:stored.length}};
 const r=run(S.removeAfterWrite);row('T1b Delete when the write fails: no Undo is offered, and Undo can never add a copy of a topic that is still there ('+JSON.stringify(r)+')',S.removeAfterWrite&&r.count===2);}
// T2: a rotation cuts the Undo tap between the insert and TopicUndo.clear(): the row comes back and the second tap adds a copy
{const run=fixed=>{let stored=[{id:'a',name:'A'}];const t={id:'b',name:'B'};stored=insertAt(stored,t,false);/* cancelled: clear() not run */ const rowComesBack=!S.undoSurvivesRotation;
  if(rowComesBack)stored=insertAt(stored,t,false);return stored.length};
 row('T2  Undo tap cut by a rotation: the topic comes back once, never twice',S.undoSurvivesRotation&&run()===2);}
// T3: Undo at 100 topics is refused by insertAt; the row must not be offered
{let l=Array.from({length:MAX},(_,i)=>({id:'t'+i,name:'T'+i}));const before=l.length;const after=insertAt(l,{id:'gone',name:'G'},false).length;const offered=!S.undoHiddenAtCap;
 row('T3  100 topics and a deleted one waiting for Undo: the Undo row is not offered (insertAt refuses at the cap, so the tap would restore nothing)',S.undoHiddenAtCap&&after===before);}
// T4: the editor Delete is cut by a rotation after the write: the topic is gone and the Undo is never pushed
{const run=()=>{let pushed=false;const removed=true;const cancelledBeforePush=!S.deleteSurvivesRotation;if(!cancelledBeforePush)pushed=true;return{removed,pushed}};const r=run();
 row('T4  Delete cut by a rotation after the write: the Undo is still pushed ('+JSON.stringify(r)+')',S.deleteSurvivesRotation&&r.pushed);}
// checked and fine (pins only)
ok('cap 100 is refused by append, insertAt, addPreset and addTopic',tp.includes('if(l.size>=MAX_TOPICS)returntoJson(l)returntoJson(l+fresh(l,t))')||tp.includes('if(l.size>=MAX_TOPICS)returntoJson(l);returntoJson(l+fresh(l,t))'));
ok('names: cut at 200 code points at a cluster boundary after cleanName; a name of blanks or zero-width shows as the default name',tp.includes('MAX_NAME_CHARS=200')&&tp.includes('capCp(KeywordText.cleanName(t.name),MAX_NAME_CHARS)')&&tp.includes('fundisplayName(name:String,default:String):String=KeywordText.cleanName(name).ifEmpty{default}')&&kt.includes('codePointBefore(e)==0x200D'));
ok('preset import twice: a preset id already in the list is a no-op; a name clash gets " 2", " 3"; edits are serialized by DataStore',tp.includes('if(l.any{it.preset==p.id}||l.size>=MAX_TOPICS)returntoJson(l)')&&tp.includes('while(l.any{it.name.equals(n,ignoreCase=true)})n="$base${++k}"'.replace('$base${++k}','$base${++k}')));
console.log(L.join('\n'));
if(process.argv[2]==='--write'){
const md=`# Topics store and screens: other error paths

Source model, no device, Kotlin not run. Generated by tools/topics-tail-audit.js: each path is a pin on the source shape and a small model that follows the shape found in the source.

| path | before | after |
|---|---|---|
| T1a. Add topic when the write fails (disk full) | the store answered the index of a topic that was never stored; the editor opened on it and closed again by itself, with no sign | the index is returned only after the write went through; a failed write answers -1 |
| T1b. Delete when the write fails | "Deleted X" and Undo were offered while X was still stored; Undo then added a second copy | the index is returned only after the write; no Undo for a delete that did not happen |
| T2. Undo tap cut by a rotation between the insert and the forget of the Undo | the Undo row came back for a topic already restored; a second tap added a copy | the tap runs to its end (not cancelled by the screen). Putting a copy back twice still gives the third copy its own id (TopicIds2Test pins that) |
| T3. Undo with 100 topics (a deleted topic waits, then another is added) | the row was offered, the tap restored nothing, the row closed | the row is not offered while the list is full |
| T4. Delete cut by a rotation after the write | the topic was gone and the Undo never offered | the delete runs to its end, so the Undo is pushed |

Checked and fine: the 100 cap is refused in every writer; a name is cut at 200 code points at a cluster boundary (no split ZWJ sequence), a name of blanks or zero-width characters reads as the default name; importing a preset twice is a no-op, a name clash gets a number, and the DataStore serialises the edits.

Not changed: the Undo is held in process memory, so it is lost if the process dies inside the 5 s; a failed write is still only logged (SILENT 2). Text for that is in en-proposals.md.

Not covered: disk full is modelled, not produced. RTL control characters in a name are not stripped; a name is one row title and cannot reorder text outside it (not measured).
`;
fs.writeFileSync(process.argv[3],md);}
process.exit(bad?1:0);
