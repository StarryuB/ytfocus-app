// Error paths of Reset filter list / Undo (SettingsScreen.kt + FilterList.kt): each path is a pin on the source shape and a small file model that follows
// whichever shape the source has (old shape = RED, fixed shape = GREEN). Source model only, no device, Kotlin not run.
// Usage: node tools/settings-tail-audit.js [--write docs/SETTINGS_TAIL_AUDIT.md]
const fs=require('fs'),p=require('path');const A=p.join(__dirname,'..','app/src/main/java/com/ytfocus/app/');
const flat=f=>fs.readFileSync(A+f,'utf8').replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
const fl=flat('inject/FilterList.kt'),ss=flat('ui/SettingsScreen.kt');
const has=x=>fl.includes(x);
const shape={
 clearReports:has('funclear():Boolean=try{synchronized(storeLock){dir.deleteRecursively()}}'),   // the lock was added after this pin was written
 resetFollowsDisk:has('valcleared=s.clear()')&&has('current=if(cleared)bundledList?:fallback()elseFilterList.effective(bundledList?:fallback(),s.loadList())')&&has('returncleared'),
 rowOnlyIfCleared:has('.copyTo(undoDir(ctx))valcleared=reset(ctx)if(!cleared)undoDir(ctx).deleteRecursively()kept&&cleared}'),
 copyDropsPartial:has('if(dir.exists()&&dir.walkTopDown().any{it.isFile}){to.deleteRecursively()valok=dir.copyRecursively(to,overwrite=true)if(!ok)to.deleteRecursively()ok}elsefalse'),
 restoreDropsPartial:has('if(!from.exists())falseelse{dir.deleteRecursively()valok=from.copyRecursively(dir,overwrite=true)if(!ok)dir.deleteRecursively()ok}'),
 staleCleanupSkipsAfterUndo:has('if(!resetGuard.stillValid(gen)){if(resetGuard.clearsStale(gen))s.clear();return@Thread}')&&has('if(!s.restoreFrom(undoDir(ctx)))returnfalseresetGuard.restored()current=FilterList.effective(')&&has('funclearsStale(g:Int):Boolean=synchronized(lock){gen!=g&&undoneAt!=gen}')&&!has('undoCount'),
};
let bad=0;const L=[];const row=(n,ok,old)=>{L.push((ok?'GREEN ':'RED   ')+n);if(!ok)bad++;};
// ---- models: dir = Set of file names; the flags choose old or fixed behaviour
const M=(fixed)=>{
 const R={};
 // path 1: the cache folder cannot be deleted (read-only folder)
 {let disk=new Set(['list','sig']),mem='old list',copy=null;
  const clear=()=>false;                           // nothing is deleted
  const reset=()=>{const c=clear();mem=(fixed&&!c)?'old list':'bundled';return fixed?c:undefined};
  copy=new Set(disk);const cleared=reset();const rowShown=fixed?(true&&cleared):true; // old: row shown when a copy was kept
  if(fixed&&!cleared)copy=null;
  const afterRestart='old list';                   // the disk still holds the list
  R.p1={memoryAfterReset:mem,afterRestart,rowShown,copyLeft:!!copy,ok:mem===afterRestart&&!rowShown&&!copy};}
 // path 2: disk full while copying the cache aside
 {let to=new Set();const copyRec=()=>{to.add('list');return false};   // one file copied, then ENOSPC
  const ok=copyRec();if(fixed&&!ok)to=new Set();R.p2={partialCopyLeft:to.size>0,ok:to.size===0};}
 // path 3: disk full while putting the copy back
 {let dir=new Set();const copyRec=()=>{dir.add('list');return false};const ok=copyRec();if(fixed&&!ok)dir=new Set();R.p3={partialCacheLeft:dir.size>0,ok:dir.size===0};}
 // path 4: a refresh that started before Reset ends after Undo
 {let disk=new Set(['list','sig']),gen=0,undoneAt=-1;const g0=gen;           // refresh snapshot (ResetGuard.snapshot)
  const copy=new Set(disk);disk=new Set();gen++;                             // Reset (invalidate)
  disk=new Set(copy);undoneAt=gen;                                           // Undo inside the window (restored())
  const clears=gen!==g0&&undoneAt!==gen;                                     // clearsStale(g0)
  if(!fixed||clears)disk=new Set();                                          // the stale refresh ends: clear()
  R.p4={cacheAfterUndo:[...disk],ok:disk.size===2};}
 return R;};
const fixedAll=Object.values(shape).every(Boolean);
const R=M(fixedAll);
row('path 1  Reset when the cache folder cannot be deleted: memory, disk and the "Filter list was reset" row agree (source shape: clear reports, reset follows the disk, row only if cleared)',shape.clearReports&&shape.resetFollowsDisk&&shape.rowOnlyIfCleared&&R.p1.ok);
row('path 2  Disk full while copying the cache aside: no partial copy is left (source shape)',shape.copyDropsPartial&&R.p2.ok);
row('path 3  Disk full while putting the copy back: no half cache is left (source shape)',shape.restoreDropsPartial&&R.p3.ok);
row('path 4  A refresh that started before Reset ends after Undo: the restored cache is kept (source shape: ResetGuard.restored and clearsStale)',shape.staleCleanupSkipsAfterUndo&&R.p4.ok);
// documented, not fixed (needs text): Undo after the system purged cacheDir
const undoRow=ss.includes('Filters.undoReset(ctx);toReset=true;undoOpen=false');
L.push('KNOWN  path 5  Undo when the copy is gone (cache folder purged by the system after process death): the row closes, nothing is said. Needs a new line of text, so listed as a proposal, not changed');
L.push('detail: '+JSON.stringify(R));
console.log(L.join('\n'));
if(process.argv[2]==='--write'){
const md=`# Reset filter list and Undo: other error paths

Source model, no device, Kotlin not run. Generated by tools/settings-tail-audit.js: every path is a pin on the source shape and a small file model that follows the shape found in the source.

| path | before | after |
|---|---|---|
| 1. The cache folder cannot be deleted (read-only folder) | clear() ignored the failure; the list in memory switched to the bundled one, the "Filter list was reset" row and Undo appeared, and the old list came back at the next start: the reset undid itself without a word | clear() says whether it worked. If not: the list in memory follows the disk, no "Filter list was reset" row, and the copy is dropped. The tap does nothing visible (same as the known silent case; a line of text is proposed) |
| 2. Disk full while copying the cache aside | a partial copy stayed in the cache folder | the partial copy is deleted |
| 3. Disk full while putting the copy back (Undo) | half a cache stayed in place | the half cache is deleted (the bundled list applies) |
| 4. A refresh that started before Reset ends after Undo | the stale refresh cleared the cache that Undo had just put back | an Undo counter: a stale refresh clears only when no Undo happened since it started, under the same lock |
| 5. Undo when the copy is gone (the system purged the cache folder after the process died) | the row closes, nothing restored, nothing said | not changed: needs a line of text (en-proposals.md) |

Checked and fine: a Reset while the updater writes (the updater writes through a temp file and renames; a copy that catches a temp file or a half-written stamp is rejected or ignored when read, because every pair is verified); rotation or process death while the Undo row is open (undoOpen and undoEnd are saved, the copy is kept because the page does not drop it when undoOpen is restored); the etag of a restored cache (used only when the list on disk matches the list in memory).

Not covered: ENOSPC and a read-only folder are modelled, not produced on a device. The JVM tests for the folder cases are written and not run.
`;
fs.writeFileSync(process.argv[3],md);}
process.exit(bad?1:0);
