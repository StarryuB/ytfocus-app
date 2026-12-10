/* data-ytf-page is set by injection.js at runtime, so captured HTML never has it: the match check drops that gate (ATTR-GATED rows in docs/SELECTOR-AUDIT.md). */
/* Locks the selectors that matched real captured DOM at audit time: each must still be in filters.json and still match a committed capture. Regenerate with tools/selector-audit.js --write after a deliberate selector change. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const L=JSON.parse(fs.readFileSync(path.join(root,'tools/selector-locks.json'),'utf8'));
const css=fl.css.replace(/\/\*[\s\S]*?\*\//g,'');
const docs=[];
for(const d of ['tests/dom-regression/fixtures','tools/fixtures']){const p=path.join(root,d);if(!fs.existsSync(p))continue;for(const f of fs.readdirSync(p)){if(!L.captures.includes(f))continue;let b=fs.readFileSync(path.join(p,f));if(f.endsWith('.gz'))b=zlib.gunzipSync(b);docs.push(new JSDOM(b.toString()).window.document);}}
let bad=0;const t=(n,ok)=>{if(!ok){bad++;console.log('FAIL '+n)}};
t('all lock captures found ('+docs.length+'/'+L.captures.length+')',docs.length===L.captures.length);
for(const l of L.locks){
  const present=l.src==='css'?css.includes(l.full.replace(/\s+/g,' ').trim())||css.replace(/\s+/g,' ').includes(l.full.replace(/\s+/g,' ').trim()):(fl.selectors[l.src.replace('selectors.','')]||[]).includes(l.sel);
  t('present '+l.src+' '+l.sel,present);
  t('matches '+l.src+' '+l.sel,docs.some(d=>{try{return d.querySelectorAll(l.sel.replace(/\[data-ytf-page="[^"]*"\]\s*/g,'')).length>0}catch(e){return false}}));
}
console.log((bad?'FAILED ':'ALL PASS ')+L.locks.length+' locked selectors');process.exit(bad?1:0);
