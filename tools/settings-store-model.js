// settings-store-model: a node port of the DataStore handling in app/src/main/java/com/ytfocus/app/data/Settings.kt (corruption handler,
// guarded edits, Topics edits refused on unreadable text) over an in-memory disk. Read from the Kotlin, NOT run against it. The protobuf file
// is a JSON text here (any text that does not parse is "corrupt"); an empty file is a valid empty store, as with DataStore.
'use strict';
const PATH='prefs',BAK='prefs.bak';
class Disk{constructor(){this.files=new Map();this.full=false;this.now=1000;}
  write(p,t){ if(this.full) throw new Error('IOException: ENOSPC'); this.files.set(p,t); } }
const parse=t=>{ if(t===''||t==null) return {}; try{ const o=JSON.parse(t); return (o&&typeof o==='object'&&!Array.isArray(o))?o:null; }catch(e){ return null; } };
class Store{
  constructor(d,o={}){ this.d=d; this.bak=!!o.bak;   /* o.bak false: the old behaviour, a corrupt file starts over from defaults */ if(this.bak) this.keepGoodCopy(); }
  /* at open: a readable, non-empty file is copied (tmp, then rename) to prefs.bak; a corrupt or empty file never replaces it */
  keepGoodCopy(){ const t=this.d.files.get(PATH); if(t==null||t===''||parse(t)===null) return; try{ this.d.write(BAK+'.tmp',t); this.d.files.set(BAK,this.d.files.get(BAK+'.tmp')); this.d.files.delete(BAK+'.tmp'); }catch(e){ this.d.files.delete(BAK+'.tmp'); } }
  keepCorruptCopy(t){ if(t===''||t==null) return; try{ this.d.write('prefs.corrupt-'+(this.d.now++),t); }catch(e){}
    const c=[...this.d.files.keys()].filter(k=>k.startsWith('prefs.corrupt-')).sort((a,b)=>Number(b.slice(14))-Number(a.slice(14))); c.slice(3).forEach(k=>this.d.files.delete(k)); }
  /* ReplaceFileCorruptionHandler: the damaged bytes stay aside; the new content is the good copy when it reads, else empty */
  load(){ const t=this.d.files.get(PATH); const p=parse(t); if(p!==null) return p;
    this.keepCorruptCopy(t); const b=this.bak?parse(this.d.files.get(BAK)):null; const st=(b&&Object.keys(b).length)?b:{};
    try{ this.d.write(PATH,JSON.stringify(st)); }catch(e){} return st; }
  read(){ return Object.assign({},this.load()); }
  edit(fn){ try{ const p=this.load(); const r=fn(p); this.d.write(PATH,JSON.stringify(p)); return r===undefined?true:r; }catch(e){ return false; } }   /* guarded: a failed write is logged, never thrown */
  setKeywords(t){ return this.edit(p=>{p.keywords=t;}); }
  setToggle(k,v){ return this.edit(p=>{p[k]=v;}); }
  unreadableTopics(s){ if(s==null||s.trim()==='') return false; try{ return !Array.isArray(JSON.parse(s)); }catch(e){ return true; } }
  addTopic(t){ let n=-1; const ok=this.edit(p=>{ if(this.unreadableTopics(p.topics)) return -1; const l=p.topics?JSON.parse(p.topics):[]; if(l.length>=100) return -1; l.push(t); p.topics=JSON.stringify(l); return l.length-1; }); return ok===false?-1:ok; }
}
module.exports={Disk,Store,PATH,BAK};
