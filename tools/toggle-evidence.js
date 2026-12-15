// toggle-evidence: per toggle, how many elements the rule really targets in the COMMITTED real captures. Static + jsdom (no Kotlin).
// real HTML = tests/dom-regression/fixtures/*.html(.gz) and fixtures/wire/*.html.gz (curl captures, anonymous); real JSON = tests/fixtures/json-corpus/* except synthetic-*.
// mobile = file name without "desk". Count = elements matched by the toggle's CSS selectors (injection.css, rules under its FLAGS class) summed over fixtures.
const fs=require('fs'),zlib=require('zlib'),path=require('path');
function compute(root){
  const {JSDOM}=require('jsdom');
  const rd=p=>fs.readFileSync(path.join(root,p),'utf8');
  const ls=d=>fs.existsSync(path.join(root,d))?fs.readdirSync(path.join(root,d)).sort().map(f=>d+'/'+f):[];
  const raw=f=>{let b=fs.readFileSync(path.join(root,f));if(f.endsWith('.gz'))b=zlib.gunzipSync(b);return b.toString();};
  const htmlFiles=ls('tests/dom-regression/fixtures').concat(ls('tests/dom-regression/fixtures/wire')).filter(f=>/\.html(\.gz)?$/.test(f));
  const docs=htmlFiles.map(f=>({name:path.basename(f).replace(/\.html(\.gz)?$/,''),desk:/desk/.test(path.basename(f)),doc:new JSDOM(raw(f)).window.document}));
  const jsonFiles=ls('tests/fixtures/json-corpus').filter(f=>/\.json\.gz$/.test(f)&&!/synthetic/.test(f)).map(f=>({name:path.basename(f).replace(/\.json\.gz$/,''),text:raw(f)}));
  const css=rd('app/src/main/assets/injection.css').replace(/\/\*[\s\S]*?\*\//g,'');
  const J=rd('app/src/main/assets/injection.js');
  const FL=Object.fromEntries([...J.match(/var FLAGS = \{([\s\S]*?)\};/)[1].matchAll(/(\w+):\s*'([\w-]+)'/g)].map(m=>[m[1],m[2]]));
  const JSONRE={hideShorts:/"shortsLockupViewModel":/g,hidePlaylist:/"gridPlaylistRenderer":|LOCKUP_CONTENT_TYPE_(?:PLAYLIST|COURSE|PODCAST)/g,hideMixes:/"compactRadioRenderer":|LOCKUP_CONTENT_TYPE_MIX/g,
    hideEndscreen:/"endScreen":/g,disableAutoplay:/"autoplay":/g,};
  const K=rd('app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt');
  const TF=[...K.match(/val TOGGLE_FIELDS = listOf\(([\s\S]*?)\n        \)/)[1].matchAll(/"(\w+)"/g)].map(m=>m[1]);
  const testFiles=['tools','tests','app/src/test'].flatMap(function w(d){return fs.existsSync(path.join(root,d))?fs.readdirSync(path.join(root,d),{withFileTypes:true}).flatMap(e=>e.isDirectory()?(e.name==='node_modules'?[]:w(d+'/'+e.name)):[d+'/'+e.name]):[];})
    .filter(f=>/test/i.test(path.basename(f))&&/\.(js|mjs|kt)$/.test(f)&&!/(toggle-status|toggle-evidence|config-roundtrip|default-matrix|toggle-effect|mobile-evidence)-?[Tt]est/.test(f));
  const out={};
  for(const t of TF){
    const cls=FL[t];const sels=new Set();
    if(cls)for(const m of css.matchAll(/([^{}]+)\{[^}]*\}/g))for(const p of m[1].split(',')){const q=p.trim();if(q.startsWith('html.'+cls)&&/[ .:[>]/.test(q.charAt(('html.'+cls).length)))sels.add(q.slice(('html.'+cls).length).trim());}
    let m=0,d=0,bad=0;const hit={};
    for(const s0 of sels){const s=s0.replace(/\[(page-subtype|data-ytf-page)="[a-z]*"\]/g,'').trim();
      for(const x of docs){let n=0;try{n=x.doc.querySelectorAll(s).length;}catch(e){bad++;}if(n){if(x.desk)d+=n;else m+=n;hit[x.name]=(hit[x.name]||0)+n;}}}
    let js=0;const re=JSONRE[t];if(re){for(const f of jsonFiles)js+=(f.text.match(re)||[]).length;}
    const synth=testFiles.some(f=>fs.readFileSync(path.join(root,f),'utf8').includes(t)||(cls&&fs.readFileSync(path.join(root,f),'utf8').includes(cls)));
    if(t==='hideInaptShelves'){   /* JS rule: shelf elements whose header text matches INAPT_SHELF (the shipped regex); mobile/desktop by file name */
      const SH=J.match(/var shelves = document\.querySelectorAll\('([^']+)'\)/)[1],HD=J.match(/var heads = el\.querySelectorAll\('([^']+)'\)/)[1];
      const RE=new RegExp(J.match(/var INAPT_SHELF = \/(.*)\/[a-z]*;/)[1]);const nm=s=>s.normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/đ/g,'d').toLowerCase().replace(/\s+/g,' ').trim();
      for(const x of docs)for(const s of x.doc.querySelectorAll(SH))if([...s.querySelectorAll(HD)].some(h=>RE.test(nm(h.textContent||'')))){if(x.desk)d++;else m++;}
    }
    const real=m+d+js>0;
    out[t]={sels:sels.size,m,d,js,bad,files:Object.keys(hit).length,evidence:real?'REAL':(synth?'SYNTH':'NONE'),cell:(real?'REAL':synth?'SYNTH':'NONE')+' dom m'+m+'/d'+d+' json '+js};
  }
  return out;
}
module.exports={compute};
if(process.argv[2]==='--print'){const o=compute(path.join(__dirname,'..'));console.log(JSON.stringify(Object.fromEntries(Object.entries(o).map(([k,v])=>[k,v.cell]))));process.exit(0);}
if(require.main===module){const o=compute(path.join(__dirname,'..'));for(const [k,v] of Object.entries(o))console.log(k.padEnd(20),v.cell.padEnd(34),'sels',v.sels,'files',v.files,'unparsable',v.bad);}
