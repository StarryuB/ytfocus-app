// filters-remote-model: a node port of FilterStore (save, readPair, loadList), FilterUpdater.update and the refresh gate in
// app/src/main/java/com/ytfocus/app/inject/FilterList.kt, run over an in-memory file system that can stop (crash) before any single
// file step. Not the Kotlin itself: the port is read from the code and NOT compiled or run against it. Parse and signature are stubs
// (the model checks the file and update logic; the strict parse rules are listed in docs/FILTER_REMOTE_PATHS.md from the source).
'use strict';
const INTERVAL_MS=24*3600e3, OFFLINE_RETRY_MS=3600e3;
class Crash extends Error{}
/* Fs: files are path -> string. Every file step is a generator yield: a caller can stop after any step (a crash) or alternate two writers (an overlap). */
class Fs{
  constructor(){this.f=new Map();this.failRename=new Set();this.failWriteAt=new Set();this.n=0;}
  exists(p){return this.f.has(p);} read(p){ if(!this.f.has(p)) throw new Error('ENOENT '+p); return this.f.get(p); }
  *writeText(p,t){ yield; if(this.failWriteAt.has(p)) throw new Error('IOException'); this.f.set(p,''); yield; this.f.set(p,t.slice(0,t.length>>1)); yield; this.f.set(p,t); }  /* truncate, half, rest: a stop between leaves a torn file */
  *copyTo(a,b){ const t=this.read(a); yield* this.writeText(b,t); }
  *delete(p){ yield; this.f.delete(p); }
  *renameTo(a,b){ yield; if(this.failRename.has(a+'>'+b)||!this.f.has(a)) return false; this.f.set(b,this.f.get(a)); this.f.delete(a); return true; }
}
const drive=g=>{ let r=g.next(); while(!r.done) r=g.next(); return r.value; };
const runUntil=(g,k)=>{ let i=0; for(;;){ const r=g.next(); if(r.done) return {done:true,steps:i}; if(i++>=k) return {done:false,steps:i}; } };  /* k steps happen, then stop */
const h=s=>{let x=5381;for(const c of s)x=((x*33)^c.charCodeAt(0))>>>0;return x.toString(16);};
const signOf=t=>'sig:'+h(t);
const verify=(t,sg)=>sg!=null&&sg===signOf(t);
function parse(text){ // stub of FilterList.parse: schema, version range, css not blank, disabled, revoke
  if(text==null||text.length>1_000_000) return null;
  try{ const o=JSON.parse(text); if(o.schema!==1) return null; if(!Number.isInteger(o.version)||o.version<1||o.version>1_000_000) return null;
    if(typeof o.css!=='string'||!o.css.trim()) return null; if('disabled' in o&&typeof o.disabled!=='boolean') return null;
    const rv=o.revoke||[]; if(!Array.isArray(rv)||rv.length>50||rv.some(v=>!Number.isInteger(v)||v<1||v>1_000_000)) return null;
    return {version:o.version,css:o.css,disabled:!!o.disabled,revoke:rv}; }catch(e){return null;} }
class Store{
  constructor(fs,tag=''){this.fs=fs;this.d='/filters/';this.tag=tag;}  /* tag: a per-writer suffix on the temp names; the Kotlin code has none (proposed fix, model only) */
  p(n){return this.d+n;}
  readPair(j,sg){ try{ if(!this.fs.exists(j)) return null; const text=this.fs.read(j); const sig=this.fs.exists(sg)?this.fs.read(sg).trim():null; return (!verify(text,sig))?null:parse(text);}catch(e){ return null; } }
  loadList(){ return this.readPair(this.p('filters.json'),this.p('filters.sig'))||this.readPair(this.p('filters.json.prev'),this.p('filters.sig.prev')); }
  validEtag(e){return e.length>0&&e.length<=200&&[...e].every(c=>c.charCodeAt(0)>=0x20&&c.charCodeAt(0)<=0x7E);}
  etag(){ try{ if(!this.fs.exists(this.p('filters.etag'))) return null; const t=this.fs.read(this.p('filters.etag')).trim(); return this.validEtag(t)?t:null;}catch(e){return null;} }
  lastChecked(){ const f=this.p('filters.checked'); if(!this.fs.exists(f)) return 0; const t=this.fs.read(f).trim(); return /^-?\d+$/.test(t)?Number(t):0; }
  lastCheckedAt(now){ const v=this.lastChecked(); return v>now?0:v; }
  lastSuccess(){ const f=this.p('success'); if(!this.fs.exists(f)) return 0; const t=this.fs.read(f).trim(); return /^-?\d+$/.test(t)?Number(t):0; }
  *markCheckedG(now){ yield* this.fs.writeText(this.p('filters.checked'),String(now)); }
  markChecked(now){ drive(this.markCheckedG(now)); }
  *markSuccessG(now){ yield* this.fs.writeText(this.p('success'),String(now)); }
  save(text,etag,sig){ drive(this.saveG(text,etag,sig)); }
  *saveG(text,etag,sig){ try{ yield* this.saveUnsafe(text,etag,sig); }catch(e){ yield* this.cleanTmp(); } }  /* IOException: tmp files go, the cache stays */
  *cleanTmp(){ yield* this.fs.delete(this.p('filters.json.tmp'+this.tag)); yield* this.fs.delete(this.p('filters.sig.tmp'+this.tag)); }
  *saveUnsafe(text,etag,sig){
    const fs=this.fs,P=n=>this.p(n); const list=P('filters.json'),sigF=P('filters.sig'),prev=P('filters.json.prev'),prevS=P('filters.sig.prev'),jt=P('filters.json.tmp'+this.tag),st=P('filters.sig.tmp'+this.tag);
    yield* fs.writeText(jt,text); if(sig!=null) yield* fs.writeText(st,sig.trim()); else yield* fs.delete(st);
    const p=parse(text); const revoked=p?p.revoke:[]; const cur=this.readPair(list,sigF);
    if(cur&&!revoked.includes(cur.version)){ yield* fs.copyTo(list,prev); if(fs.exists(sigF)) yield* fs.copyTo(sigF,prevS); else yield* fs.delete(prevS); }
    const pv=this.readPair(prev,prevS); if(pv&&revoked.includes(pv.version)){ yield* fs.delete(prev); yield* fs.delete(prevS); }
    if(!(yield* fs.renameTo(jt,list))){ yield* fs.delete(list); yield* fs.renameTo(jt,list); }
    if(sig!=null){ if(!(yield* fs.renameTo(st,sigF))){ yield* fs.delete(sigF); yield* fs.renameTo(st,sigF);} } else yield* fs.delete(sigF);
    if(etag!=null&&this.validEtag(etag.trim())) yield* fs.writeText(P('filters.etag'),etag.trim()); else yield* fs.delete(P('filters.etag'));
  }
}
/* shapeOf, the model of FilterList.shapeOf: not-json (a portal page, a proxy line, an empty body, over the cap, a cut transfer),
   not-a-list (valid JSON that is not an object) or list. JSON.parse is strict here, so a bare word or trailing text throws. */
const shapeOf=b=>{ if(typeof b!=='string'||b.length>1_000_000) return 'not-json';
  const t=b.replace(/^[\uFEFF\s]+/,''); if(!t) return 'not-json';
  let v; try{ v=JSON.parse(t); }catch(e){ return 'not-json'; }
  return (v!==null&&typeof v==='object'&&!Array.isArray(v))?'list':'not-a-list'; };
const effective=(bundled,cand)=>(cand==null||cand.disabled||cand.version<=bundled.version)?bundled:cand;
// FilterUpdater.update. fetcher(url,etag) -> {k:'ok',body,etag,sig} | {k:'304'} | {k:'fail'} | throws
function update(current,store,fetcher,now,force,urls=['u1','u2'],extra=()=>[],onNew=()=>{}){
  if(!force&&now-store.lastCheckedAt(now)<INTERVAL_MS) return 'SKIPPED';
  let sawRejected=false,sawNM=false,sawSame=false,sawOlder=false,sawFailure=false;  /* sawSame/sawOlder: a mirror that is not newer does not end the chain (the next mirror, then the pinned copy, may have the newer list) */
  const cached=store.loadList(); const etag=(store.etag()&&cached&&cached.version===current.version)?store.etag():null;
  const floor=Math.max(current.version,cached?cached.version:0);
  const attempt=us=>{ for(const u of us){ let got; try{got=fetcher(u,etag);}catch(e){ got={k:'fail'}; }
      if(got.k==='304'){ if(etag==null) continue; sawNM=true; return null; }
      if(got.k==='fail'){ sawFailure=true; continue; }
      const shape=shapeOf(got.body);
      if(shape==='not-json'){ sawFailure=true; continue; }            /* a captive portal or a proxy page: the network's answer, not a rejection */
      if(shape==='not-a-list'){ sawRejected=true; continue; }  /* JSON, but not an object: a body that is not a list */
      if(!verify(got.body,got.sig)){ sawRejected=true; continue; }
      const parsed=parse(got.body);
      if(parsed==null){ sawRejected=true; continue; }
      if(parsed.version<=floor){ if(parsed.version<floor) sawOlder=true; else sawSame=true; continue; }
      store.save(got.body,got.etag,got.sig); store.markChecked(now); onNew(parsed); return 'UPDATED'; }
    return null; };
  let r=attempt(urls); if(r) return r;
  if(!sawNM&&(sawFailure||sawRejected)){ r=attempt(extra()); if(r) return r; }  /* the pinned copy only when a mirror could not say what main holds */
  if(sawNM||sawSame){ store.markChecked(now); return 'UNCHANGED'; }
  if(sawOlder){ store.markChecked(now); return 'STALE'; }  /* the publisher is behind: nothing was delivered */
  if(sawRejected){ store.markChecked(now-(INTERVAL_MS-OFFLINE_RETRY_MS)); return 'REJECTED'; }
  store.markChecked(now-(INTERVAL_MS-OFFLINE_RETRY_MS)); return 'OFFLINE';
}
// Filters.refresh gate (non-forced): the stamp gate and the in-process attempt gate
const refreshGate=(store,now,lastAttemptMs,force)=>force?'RUN':((now-store.lastCheckedAt(now)<INTERVAL_MS||now-lastAttemptMs<OFFLINE_RETRY_MS)?'SKIP':'RUN');
const mk=(version,extra={})=>{const o=Object.assign({schema:1,version,css:'a{display:none}'},extra);const t=JSON.stringify(o);return {text:t,sig:signOf(t),obj:o};};
/* Filters.refresh stamps lastSuccess only for these: STALE (the publisher is behind) is not a success, or the 14 day staleness row could never appear */
const recordsSuccess=o=>o==='UPDATED'||o==='UNCHANGED';
module.exports={drive,runUntil,Fs,Store,Crash,update,effective,refreshGate,recordsSuccess,shapeOf,parse,verify,signOf,mk,INTERVAL_MS,OFFLINE_RETRY_MS};

