'use strict';
const M=require('./filters-remote-model.js');const {Fs,Store,update,effective,refreshGate,recordsSuccess,mk,drive,runUntil,signOf,INTERVAL_MS:DAY,OFFLINE_RETRY_MS:RETRY}=M;
const NOW=1_765_190_000_000;
const BUNDLED={version:13,css:'b',disabled:false,revoke:[]};
function seed(fs,st,v,opts={}){ // put a valid cached pair (and optionally prev) in place
  const a=mk(v,opts.extra||{});fs.f.set('/filters/filters.json',a.text);fs.f.set('/filters/filters.sig',a.sig);
  if(opts.prev){const b=mk(opts.prev);fs.f.set('/filters/filters.json.prev',b.text);fs.f.set('/filters/filters.sig.prev',b.sig);}
  if(opts.etag) fs.f.set('/filters/filters.etag',opts.etag);
}
const ver=st=>{const l=st.loadList();return l?l.version:null;};
const active=(st)=>effective(BUNDLED,st.loadList()).version;
function sc(name,setup,fetcher,o={}){
  const fs=new Fs(),st=new Store(fs);setup&&setup(fs,st);
  const before=ver(st);const calls=[];
  const cur=effective(BUNDLED,st.loadList());
  const out=update(cur,st,(u,e)=>{calls.push(u+(e?'+etag':''));return fetcher(u,e);},o.now||NOW,!!o.force,['u1','u2'],o.extra||(()=>[]));
  return {name,out,cacheBefore:before,cacheAfter:ver(st),active:active(st),stamp:fs.exists('/filters/filters.checked')?Number(fs.read('/filters/filters.checked')):null,calls,fs,st};
}
const rows=[];const bad=[];const ck=(n,c)=>{if(!c)bad.push(n);};
const row=(sit,res,lost)=>rows.push({sit,res,lost});
const good=mk(14),old=mk(13);
// ---- update outcomes
let r;
r=sc('offline',null,()=>({k:'fail'}),{});
ck('offline',r.out==='OFFLINE'&&r.cacheAfter===null&&r.stamp===NOW-(DAY-RETRY)); row('Network error on every URL','OFFLINE; nothing saved; next try in 1 h','no');
r=sc('throws',null,()=>{throw new Error('boom');},{});ck('throws',r.out==='OFFLINE'&&r.active===13);row('Fetcher throws (heap error, bug)','OFFLINE (caught); bundled stays','no');
r=sc('cached+offline',(fs,st)=>seed(fs,st,20),()=>({k:'fail'}),{});ck('cached offline',r.out==='OFFLINE'&&r.cacheAfter===20&&r.active===20);row('Offline with a cached v20 (bundled 13)','OFFLINE; cached v20 stays active','no');
const bj='{"schema":1,"version":99,';r=sc('broken',(fs,st)=>seed(fs,st,20),()=>({k:'ok',body:bj,etag:'e',sig:signOf(bj)}));
ck('broken json',r.out==='OFFLINE'&&r.cacheAfter===20&&r.stamp===NOW-(DAY-RETRY));row('Broken JSON, correct signature (never parses)','OFFLINE: a body that is not JSON at all is the network, not the list; cache untouched; retry in 1 h','no');
r=sc('badsig',(fs,st)=>seed(fs,st,20),()=>({k:'ok',body:good.text,etag:'e',sig:'sig:bad'}));ck('bad sig',r.out==='REJECTED'&&r.cacheAfter===20);row('Valid JSON, wrong signature','REJECTED; never parsed or saved','no');
const cut=good.text.slice(0,good.text.length>>1);r=sc('cut',(fs,st)=>seed(fs,st,20),()=>({k:'ok',body:cut,etag:'e',sig:good.sig}));ck('cut body',r.out==='OFFLINE'&&r.cacheAfter===20);row('Body cut short (a transfer cut in the middle)','OFFLINE: it never parses as JSON, so it is the network; cache untouched','no');
const v3=mk(3);r=sc('v3',null,()=>({k:'ok',body:v3.text,etag:'e',sig:v3.sig}));ck('v3 vs 13',r.out==='STALE'&&r.cacheAfter===null&&r.active===13&&r.stamp===NOW&&r.calls.length===2);row('Remote v3 below bundled v13 (the real remote today)','STALE; not saved; next check in 24 h; NOT a successful refresh','no');
r=sc('v3cached',(fs,st)=>seed(fs,st,20),()=>({k:'ok',body:v3.text,etag:'e',sig:v3.sig}));ck('v3 vs cached 20',r.out==='STALE'&&r.cacheAfter===20);row('Remote older than the cached list (replay by a stale mirror)','STALE; cache stays','no');
const same=mk(20);r=sc('same',(fs,st)=>seed(fs,st,20),()=>({k:'ok',body:same.text,etag:'e',sig:same.sig}));ck('same version',r.out==='UNCHANGED'&&r.cacheAfter===20);row('Remote has the same version as the cache','UNCHANGED; not rewritten','no');
const v21=mk(21);r=sc('newer',(fs,st)=>seed(fs,st,20,{etag:'old'}),()=>({k:'ok',body:v21.text,etag:'"e21"',sig:v21.sig}));
ck('newer',r.out==='UPDATED'&&r.cacheAfter===21&&r.active===21&&r.fs.read('/filters/filters.json.prev')===mk(20).text&&r.stamp===NOW);row('Remote v21 above the cached v20','UPDATED; v20 kept as .prev','no');
r=sc('304',(fs,st)=>seed(fs,st,20,{etag:'"e20"'}),(u,e)=>e?{k:'304'}:{k:'fail'});ck('304',r.out==='UNCHANGED'&&r.calls[0]==='u1+etag'&&r.calls.length===1&&r.stamp===NOW);row('304 Not Modified (cache matches its ETag)','UNCHANGED; mirrors not tried','no');
r=sc('304 no cond',null,()=>({k:'304'}));ck('304 unconditional',r.out==='OFFLINE'&&r.calls.length===2);row('304 although no conditional request was sent','treated as a failed fetch (OFFLINE)','no');
r=sc('etag but cache is the bundled version',(fs,st)=>seed(fs,st,5,{etag:'"e5"'}),(u,e)=>({k:'fail'}));ck('etag unused when cache differs from active',r.calls[0]==='u1');row('ETag on disk, but the active list is the bundled v13 (cache v5)','full download, no If-None-Match','no');
const dis=mk(30,{disabled:true});r=sc('disabled',(fs,st)=>seed(fs,st,20),()=>({k:'ok',body:dis.text,etag:'e',sig:dis.sig}));ck('disabled',r.out==='UPDATED'&&r.cacheAfter===30&&r.active===13);row('Signed list v30 with disabled=true','UPDATED and saved; NOT applied, bundled v13 is active; floor is now 30','the cached v20 is replaced, bundled applies');
{const fs=r.fs,st=r.st;const mid=mk(25);const r2=update(effective(BUNDLED,st.loadList()),st,()=>({k:'ok',body:mid.text,etag:'e',sig:mid.sig}),NOW+DAY+1,false);ck('floor after disabled',r2==='STALE'&&ver(st)===30);row('After that, a signed v25 (above bundled, below the disabled v30)','STALE; the floor is 30, so the kill switch cannot be undone except by a version above 30','no');}
r=sc('mirror2',(fs,st)=>seed(fs,st,20),(u)=>u==='u1'?{k:'ok',body:'garbage',etag:'e',sig:'sig:x'}:{k:'ok',body:v21.text,etag:'e',sig:v21.sig});ck('mirror2',r.out==='UPDATED'&&r.cacheAfter===21&&r.calls.length===2);row('First mirror serves garbage, second is good','UPDATED from the second mirror','no');
const v22=mk(22);
r=sc('stale-mirror-pinned',(fs,st)=>seed(fs,st,20),(u)=>u==='x1'?{k:'ok',body:v22.text,etag:'e',sig:v22.sig}:{k:'ok',body:same.text,etag:'e',sig:same.sig},{extra:()=>['x1']});
ck('both mirrors not newer, pinned not asked',r.out==='UNCHANGED'&&r.cacheAfter===20&&r.calls.join(',')==='u1,u2');
row('Both mirrors hold our version, the commit-pinned copy holds v22','UNCHANGED and the pinned copy is NOT asked: the mirrors answered, so main is v20','no');
r=sc('one-mirror-down-pinned',(fs,st)=>seed(fs,st,20),(u)=>u==='x1'?{k:'ok',body:v22.text,etag:'e',sig:v22.sig}:{k:'fail'},{extra:()=>['x1']});
ck('one mirror down, pinned newer',r.out==='UPDATED'&&r.cacheAfter===22&&r.calls.join(',')==='u1,u2,x1');
row('One mirror is down, the commit-pinned copy holds v22','UPDATED from the pinned copy: a failed mirror is what it exists for','no');
for(const [label,body] of [['json null','null'],['json array','[]'],['json number','42'],['json string','"x"'],['json true','true']]){
  r=sc('shape '+label,null,()=>({k:'ok',body,etag:'e',sig:null}));
  ck('shape '+label,r.out==='REJECTED'&&r.cacheAfter===null);row('A 200 whose body is '+label,'REJECTED: valid JSON that is not an object, so a body that is not a list','no');}
r=sc('portal',null,()=>({k:'ok',body:'<html><body>Log in to Wi-Fi</body></html>',etag:'e',sig:null}));
ck('captive portal',r.out==='OFFLINE'&&r.cacheAfter===null&&r.stamp===NOW-(DAY-RETRY));row('A captive portal answers 200 with an HTML page','OFFLINE; not a rejected list, no filter-list row; next try in 1 h','no');
r=sc('gate',(fs,st)=>{seed(fs,st,20);fs.f.set('/filters/filters.checked',String(NOW-1000));},()=>({k:'fail'}));ck('gate',r.out==='SKIPPED'&&r.calls.length===0);row('Checked less than 24 h ago, not forced','SKIPPED; no request','no');
ck('recordsSuccess',recordsSuccess('UPDATED')&&recordsSuccess('UNCHANGED')&&!recordsSuccess('STALE')&&!recordsSuccess('REJECTED')&&!recordsSuccess('OFFLINE')&&!recordsSuccess('SKIPPED')&&!recordsSuccess(null));row('Which outcomes stamp lastSuccess','UPDATED and UNCHANGED only; a publisher that is behind (STALE) does not','no');
const rv=mk(22,{revoke:[20]});r=sc('revoke',(fs,st)=>seed(fs,st,20,{prev:19}),()=>({k:'ok',body:rv.text,etag:'e',sig:rv.sig}));ck('revoke',r.out==='UPDATED'&&r.cacheAfter===22&&r.fs.read('/filters/filters.json.prev')===mk(19).text);row('Remote v22 revokes the cached v20','UPDATED; v20 is not kept as .prev (the older v19 stays as .prev)','v20 on purpose');
// ---- clock
{const fs=new Fs(),st=new Store(fs);fs.f.set('/filters/filters.checked',String(NOW+10*DAY));ck('future stamp',st.lastCheckedAt(NOW)===0);row('Stamp from the future (clock was ahead when written)','counts as never checked; next page load refreshes','no');
 ck('gate forward',refreshGate(st,NOW,0,false)==='RUN');
 const fs2=new Fs(),st2=new Store(fs2);fs2.f.set('/filters/filters.checked',String(NOW-DAY-1));
 const g1=refreshGate(st2,NOW,NOW,false);const g2=refreshGate(st2,NOW-5*3600e3,NOW,false);const g3=refreshGate(st2,NOW+RETRY,NOW,false);
 ck('clock back blocks the in-process gate',g1==='SKIP'&&g2==='SKIP'&&g3==='RUN');
 row('Clock set back 5 h after an attempt (process stays alive)','non-forced refresh is skipped until the clock passes the attempt time plus 1 h; forced refresh still runs (Filters.lastAttemptMs has no lower bound)','no');}
// ---- crash points of save()
function crashRun(label,setup,newv,sig=true){
  const res={label,points:0,old:0,fresh:0,none:0,regress:0,firstOld:null,detail:[]};
  const probe=new Fs(),pst=new Store(probe);setup(probe,pst);const before=ver(pst);
  let total=0;{const f=new Fs(),s=new Store(f);setup(f,s);let r=runUntil(s.saveG(newv.text,'"e"',sig?newv.sig:null),1e9);total=r.steps;}
  for(let k=0;k<total;k++){const f=new Fs(),s=new Store(f);setup(f,s);runUntil(s.saveG(newv.text,'"e"',newv.sig),k);
    const v=ver(s);res.points++;if(v===null){res.none++;res.detail.push(k);}else if(v===newv.obj.version)res.fresh++;else if(v===before)res.old++;else{res.regress++;res.detail.push(k);}}
  res.total=total;res.before=before;return res;
}
const crash=[];
crash.push(crashRun('first save, no cache',()=>{},mk(21)));
crash.push(crashRun('cache v20',(f,s)=>seed(f,s,20),mk(21)));
crash.push(crashRun('cache v20 + prev v19',(f,s)=>seed(f,s,20,{prev:19}),mk(21)));
crash.push(crashRun('v21 revokes cached v20, prev v19',(f,s)=>seed(f,s,20,{prev:19}),mk(21,{revoke:[20]})));
crash.push(crashRun('v21 revokes v20 and prev v19',(f,s)=>seed(f,s,20,{prev:19}),mk(21,{revoke:[20,19]})));
// ---- failed writes and renames
function fault(label,setup,newv,inject){const f=new Fs(),s=new Store(f);setup(f,s);inject(f);const b=ver(s);s.save(newv.text,'"e"',newv.sig);return {label,before:b,after:ver(s),tmp:['filters.json.tmp','filters.sig.tmp'].filter(n=>f.exists('/filters/'+n))};}
const faults=[
 fault('disk full on the json temp file',(f,s)=>seed(f,s,20),mk(21),f=>f.failWriteAt.add('/filters/filters.json.tmp')),
 fault('disk full on the sig temp file',(f,s)=>seed(f,s,20),mk(21),f=>f.failWriteAt.add('/filters/filters.sig.tmp')),
 fault('rename of the json fails twice',(f,s)=>seed(f,s,20,{prev:19}),mk(21),f=>f.failRename.add('/filters/filters.json.tmp>/filters/filters.json')),
 fault('rename of the json fails twice, no prev',(f,s)=>seed(f,s,20),mk(21),f=>f.failRename.add('/filters/filters.json.tmp>/filters/filters.json')),
 fault('rename of the sig fails twice',(f,s)=>seed(f,s,20,{prev:19}),mk(21),f=>f.failRename.add('/filters/filters.sig.tmp>/filters/filters.sig')),
];
// ---- torn marker files (markChecked / markSuccess, the writeText at FilterList.kt:358)
function torn(kind){const out=[];const total=3;for(let k=0;k<=total;k++){const f=new Fs(),s=new Store(f);f.f.set('/filters/success',String(NOW-DAY));f.f.set('/filters/filters.checked',String(NOW-DAY));
  runUntil(kind==='success'?s.markSuccessG(NOW):s.markCheckedG(NOW),k);out.push({k,success:s.lastSuccess(),checked:s.lastChecked(),gate:refreshGate(s,NOW+60,0,false)});}return out;}
const tornS=torn('success'),tornC=torn('checked');
// ---- overlap of two saves (same temp names, no lock in FilterStore)
function overlap(n){let seedv=12345;const rnd=()=>(seedv=(seedv*1103515245+12345)&0x7fffffff)/0x7fffffff;const A=mk(21),B=mk(22);let none=0,regress=0,a=0,b=0,o=0,tornApplied=0;
  for(let i=0;i<n;i++){const f=new Fs(),s=new Store(f);seed(f,s,20,{prev:19});const g1=s.saveG(A.text,'"a"',A.sig),g2=s.saveG(B.text,'"b"',B.sig);let d1=false,d2=false;
    while(!d1||!d2){const pick=(!d1&&(d2||rnd()<.5))?1:2;const r=(pick===1?g1:g2).next();if(r.done){if(pick===1)d1=true;else d2=true;}}
    const v=ver(s);if(v===null)none++;else if(v===21)a++;else if(v===22)b++;else if(v===20)o++;else regress++;}
  return {n,none,regress,a,b,o};}
const ov=overlap(20000);
function overlapFix(n){let sd=12345;const rnd=()=>(sd=(sd*1103515245+12345)&0x7fffffff)/0x7fffffff;const A=mk(21),B=mk(22);let none=0;
  for(let i=0;i<n;i++){const f=new Fs();const sa=new Store(f,'.a'),sb=new Store(f,'.b');seed(f,sa,20,{prev:19});const g1=sa.saveG(A.text,'"a"',A.sig),g2=sb.saveG(B.text,'"b"',B.sig);let d1=false,d2=false;
    while(!d1||!d2){const p=(!d1&&(d2||rnd()<.5))?1:2;const r=(p===1?g1:g2).next();if(r.done){if(p===1)d1=true;else d2=true;}}
    if(ver(sa)===null)none++;}
  return none;}
const ovFixNone=overlapFix(20000);

// ---- asserts on the crash, fault, torn and overlap results
const cr=Object.fromEntries(crash.map(c=>[c.label,c]));
ck('crash: first save',cr['first save, no cache'].points===11&&cr['first save, no cache'].none===8&&cr['first save, no cache'].fresh===3);
for(const l of ['cache v20','cache v20 + prev v19']) ck('crash: '+l,cr[l].points===17&&cr[l].old===14&&cr[l].fresh===3&&cr[l].none===0&&cr[l].regress===0);
ck('crash: revoke v20',cr['v21 revokes cached v20, prev v19'].points===11&&cr['v21 revokes cached v20, prev v19'].regress===1&&cr['v21 revokes cached v20, prev v19'].none===0);
ck('crash: revoke both',cr['v21 revokes v20 and prev v19'].points===13&&cr['v21 revokes v20 and prev v19'].none===1);
ck('faults keep v20',faults.every(f=>f.after===20));
ck('torn success is a small number',tornS.some(t=>t.success>0&&t.success<NOW/1000)&&tornS.some(t=>t.success===0));
ck('torn checked opens the gate',tornC.every(t=>t.gate==='RUN'||t.k===3));
ck('overlap loses the list without per-writer temp names',ov.none>0&&ov.regress===0);
ck('per-writer temp names: no loss',ovFixNone===0);
const crashTable=()=>crash.map(c=>`| ${c.label} | ${c.points} | ${c.old} | ${c.fresh} | ${c.regress} | ${c.none} |`).join('\n');
const table=()=>'| Situation | Result | Is the good list lost? |\n|---|---|---|\n'+rows.map(r=>`| ${r.sit} | ${r.res} | ${r.lost} |`).join('\n');
const section=(b,e,t)=>`<!-- ${b} -->\n${t}\n<!-- ${e} -->`;
const docBlocks=()=>[section('table:begin','table:end',table()),section('crash:begin','crash:end','| Save | Crash points | Keeps the old list | Gets the new list | Falls back to an older list | No list |\n|---|---|---|---|---|---|\n'+crashTable()),
  section('overlap:begin','overlap:end',`Two saves interleaved at every file step, ${ov.n} random orders, cache v20 and .prev v19: no list ${ov.none}, v20 ${ov.o}, v21 ${ov.a}, v22 ${ov.b}. With a per-writer suffix on the temp names: no list ${ovFixNone}.`)];
module.exports={rows,bad,crash,faults,tornS,tornC,ov,ovFixNone,docBlocks,ck};
if(require.main===module){
  const fsx=require('fs'),path=require('path');const doc=path.join(__dirname,'..','docs','FILTER_REMOTE_PATHS.md');
  let t=fsx.existsSync(doc)?fsx.readFileSync(doc,'utf8'):'';
  if(process.argv.includes('--write-doc')){for(const b of docBlocks()){const m=b.match(/<!-- (\w+):begin -->/)[1];const re=new RegExp(`<!-- ${m}:begin -->[\\s\\S]*?<!-- ${m}:end -->`);t=t.replace(re,()=>b);}fsx.writeFileSync(doc,t);console.log('doc written');}
  for(const b of docBlocks()) ck('doc block matches the model: '+b.split('\n')[0],t.includes(b));
  console.log(`rows ${rows.length}, crash ${crash.length}, overlap none ${ov.none}/${ov.n}, fixed ${ovFixNone}`);
  if(bad.length){console.log('FAIL: '+bad.join(' | '));process.exit(1);}console.log('ok');}
