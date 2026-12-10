'use strict';
// RED first: these asserts describe the wanted behaviour; the model is written after them.
const M=require('./settings-store-model.js');const {Disk,Store,PATH,BAK:BAKN}=M;
const bad=[];const ck=(n,c)=>{if(!c)bad.push(n);};const J=s=>{try{return JSON.parse(s);}catch(e){return null;}};
const topic=(n,k)=>({name:n,keywords:k});
function userData(d,o){const s=new Store(d,o);s.setKeywords('alpha\nbeta');s.setToggle('hideShorts',false);s.addTopic(topic('Music',['nhac','lofi']));return s;}
// A. corrupt file, no good copy (first run after install, or never reopened): defaults, original kept aside
{const d=new Disk();userData(d,{bak:true});d.files.set(PATH,'\u0000garbage');const s=new Store(d,{bak:true});const v=s.read();
 ck('A defaults when no good copy',v.topics===undefined&&v.keywords===undefined);}
// B. corrupt file with a good copy from an earlier start: the user's list comes back
{const d=new Disk();userData(d,{bak:true});const s1=new Store(d,{bak:true}); // a second start copies the good file
 d.files.set(PATH,'\u0000garbage');const s=new Store(d,{bak:true});const v=s.read();
 ck('B topics restored from the good copy',v.topics&&J(v.topics)&&J(v.topics)[0].name==='Music');
 ck('B keywords restored',v.keywords==='alpha\nbeta');
 ck('B toggle restored',v.hideShorts===false);
 ck('B the damaged bytes are still kept',[...d.files.keys()].some(k=>k.startsWith('prefs.corrupt-'))&&d.files.get([...d.files.keys()].find(k=>k.startsWith('prefs.corrupt-')))==='\u0000garbage');}
// C. edits made after the last start are not in the good copy (known limit)
{const d=new Disk();userData(d,{bak:true});new Store(d,{bak:true});const s=new Store(d,{bak:true});s.setKeywords('gamma');d.files.set(PATH,'\u0000garbage');
 const v=new Store(d,{bak:true}).read();ck('C older copy wins, newer edit lost (known limit)',v.keywords==='alpha\nbeta');}
// D. a corrupt good copy is never used and never overwritten by a corrupt file
{const d=new Disk();userData(d,{bak:true});new Store(d,{bak:true});d.files.set('prefs.bak','\u0000bad');d.files.set(PATH,'\u0000garbage');
 const v=new Store(d,{bak:true}).read();ck('D bad copy gives defaults',v.keywords===undefined);}
// E. an empty or defaults-only file never replaces a good copy
{const d=new Disk();userData(d,{bak:true});new Store(d,{bak:true});const bak=d.files.get('prefs.bak');d.files.set(PATH,'');new Store(d,{bak:true});ck('E empty file leaves the good copy',d.files.get('prefs.bak')===bak);}
// F. disk full: the edit is dropped, the file stays as it was
{const d=new Disk();const s=userData(d,{bak:true});const before=d.files.get(PATH);d.full=true;const r=s.setKeywords('new');ck('F edit refused on a full disk',r===false&&d.files.get(PATH)===before);}
// G. topics text unreadable inside a readable file: kept, edits refused
{const d=new Disk();const s=userData(d,{bak:true});const o=JSON.parse(d.files.get(PATH));o.topics='[{"name":';d.files.set(PATH,JSON.stringify(o));const r=new Store(d,{bak:true}).addTopic(topic('x',[]));
 ck('G add refused, raw text kept',r===-1&&J(d.files.get(PATH))&&J(d.files.get(PATH)).topics==='[{"name":');}

// H. a corrupt file with no good copy: the old behaviour, pinned as the known silent loss (the damaged bytes stay aside)
{const d=new Disk();userData(d,{});d.files.set(PATH,'\u0000garbage');const v=new Store(d,{}).read();ck('H old behaviour: all of it is gone',v.topics===undefined&&v.keywords===undefined&&[...d.files.keys()].some(k=>k.startsWith('prefs.corrupt-')));}
// I. third and fourth corruption: the newest 3 damaged copies stay
{const d=new Disk();const s=userData(d,{bak:true});for(let i=0;i<5;i++){d.files.set(PATH,'\u0000bad'+i);new Store(d,{bak:true}).read();}ck('I newest 3 damaged copies',[...d.files.keys()].filter(k=>k.startsWith('prefs.corrupt-')).length===3);}
// ---- table rows computed from the model
const rows=[];const row=(sit,what,sees,lost)=>rows.push({sit,what,sees,lost});
const has=(v)=>v.topics!==undefined||v.keywords!==undefined;
{let d=new Disk();userData(d,{});d.files.set(PATH,'\u0000x');let v=new Store(d,{}).read();
 row('Settings file damaged, no good copy (first start after install, or before this change)',`defaults load; damaged bytes kept as prefs.corrupt-N (newest 3); topics ${v.topics===undefined?'gone':'kept'}, keywords ${v.keywords===undefined?'gone':'kept'}`,'empty topics and keywords, toggles at their defaults, no message',has(v)?'no':'YES, all of it');}
{let d=new Disk();userData(d,{bak:true});new Store(d,{bak:true});d.files.set(PATH,'\u0000x');let v=new Store(d,{bak:true}).read();
 row('Settings file damaged, good copy from an earlier start exists',`the good copy is loaded and written back; damaged bytes kept as prefs.corrupt-N; topics ${v.topics===undefined?'gone':'back'}, keywords ${v.keywords===undefined?'gone':'back'}`,'the settings as of the last app start',has(v)?'only edits since the last start':'YES');}
{let d=new Disk();userData(d,{bak:true});new Store(d,{bak:true});d.files.set(PATH,'\u0000x');d.files.set(BAKN,'\u0000y');let v=new Store(d,{bak:true}).read();
 row('Settings file and good copy both damaged',`defaults load; the bad copy is not used and not overwritten by a damaged file`,'empty topics and keywords, no message',has(v)?'no':'YES, all of it');}
{let d=new Disk();userData(d,{bak:true});new Store(d,{bak:true});const b=d.files.get(BAKN);d.files.set(PATH,'');new Store(d,{bak:true});
 row('Settings file empty (0 bytes)',`valid empty store, no damaged copy is made; the good copy is not overwritten (${d.files.get(BAKN)===b?'checked':'CHANGED'})`,'defaults','no, the good copy stays');}
{let d=new Disk();const s=userData(d,{bak:true});const before=d.files.get(PATH);d.full=true;const r=s.setKeywords('new text');
 row('Disk full or read-only on an edit',`the edit is dropped and logged, nothing thrown; file unchanged (${d.files.get(PATH)===before?'checked':'CHANGED'}); returns ${r}`,'the old value on the next read, no message','the new edit only');}
{let d=new Disk();const s=userData(d,{bak:true});const o=JSON.parse(d.files.get(PATH));o.topics='[{"name":';d.files.set(PATH,JSON.stringify(o));const r=new Store(d,{bak:true}).addTopic(topic('x',[]));
 row('Topics text unreadable inside a readable file',`reads as no topics; add/edit/remove refused (add returns ${r}); raw text kept untouched`,'no topics, and new topics cannot be added, no message','no, but invisible and blocked');}
{let d=new Disk();const s=userData(d,{bak:true});for(let i=0;i<5;i++){d.files.set(PATH,'\u0000bad'+i);new Store(d,{bak:true}).read();}
 row('Damaged five times in a row',`${[...d.files.keys()].filter(k=>k.startsWith('prefs.corrupt-')).length} damaged copies kept (newest 3)`,'defaults or the good copy','older damaged copies');}
module.exports={bad,rows};
const table=()=>'| Situation | Behaviour | What the user sees | Data lost? |\n|---|---|---|---|\n'+rows.map(r=>`| ${r.sit} | ${r.what} | ${r.sees} | ${r.lost} |`).join('\n');
if(require.main===module){
  const fsx=require('fs'),path=require('path');const doc=path.join(__dirname,'..','docs','SETTINGS_STORE_PATHS.md');let x=fsx.existsSync(doc)?fsx.readFileSync(doc,'utf8'):'';
  const blk='<!-- table:begin -->\n'+table()+'\n<!-- table:end -->';
  if(process.argv.includes('--write-doc')){x=x.replace(/<!-- table:begin -->[\s\S]*?<!-- table:end -->/,()=>blk);fsx.writeFileSync(doc,x);console.log('doc written');}
  ck('doc table matches the model',x.includes(blk));
  if(bad.length){console.log('FAIL: '+bad.join(' | '));process.exit(1);}console.log('ok, rows '+rows.length);}
