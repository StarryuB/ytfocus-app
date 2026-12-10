#!/usr/bin/env node
/* dom-census.js: list candidate selectors for toggles whose selectors are not measured yet.
   Usage: NODE_PATH=<node_modules> node tools/dom-census.js <fixture.html|.html.gz> [more fixtures...] [--json out.json]
   For each toggle it (1) says how many elements the CURRENT injection.css rules for that toggle match in each fixture,
   (2) lists tag names, ids and classes that contain the toggle's keywords, with counts and a sample parent chain.
   Candidates are leads from names only, not verified selectors: check each one on the page (what it covers, whether it
   also covers real results) and add a test before using it. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8').replace(/\/\*[\s\S]*?\*\//g,'');
const KEYS={
  'ytf-hide-mixes':['radio','mix'],'ytf-hide-endscreen':['endscreen','end-screen','endscreen'],'ytf-hide-endcards':['endcard','end-card','ytp-ce','cards-teaser','card-teaser'],
  'ytf-hide-merch':['merch','product','shopping','offer'],'ytf-hide-fundraiser':['fundrais','donat','charit'],'ytf-hide-playlist':['playlist-panel','playlist','queue'],
  'ytf-hide-chat':['live-chat','livechat','chat'],'ytf-hide-sidebar':['secondary','related','watch-next','sidebar'],'ytf-hide-notifications':['notification','bell'],
  'ytf-disable-annotations':['annotation','iv-','ytp-ce'],'ytf-hide-description':['description','expander','snippet'],'ytf-hide-comment-avatars':['comment','avatar','author-thumbnail','profile-icon'],
  'ytf-hide-inapt':['ad-slot','promoted','sparkles','ad-','-ad','sponsor','companion'],'ytf-hide-comments':['comment'],'ytf-hide-videoinfo':['structured-description','video-info','metadata']
};
const args=process.argv.slice(2);let jsonOut=null;const files=[];
for(let i=0;i<args.length;i++){if(args[i]==='--json'){jsonOut=args[++i]}else files.push(args[i])}
if(!files.length){console.error('usage: node tools/dom-census.js fixture [...] [--json out.json]');process.exit(2)}
const rules={};
{const re=/([^{}]+)\{[^{}]*\}/g;let m;while((m=re.exec(css))){for(const s of m[1].split(',')){const mm=s.trim().match(/^html\.(ytf-[a-z-]+)(\[[^\]]+\])?\s+(.*)$/);if(mm)(rules[mm[1]]=rules[mm[1]]||[]).push(mm[3])}}}
const load=f=>{let b=fs.readFileSync(f);if(/\.gz$/.test(f))b=zlib.gunzipSync(b);return new JSDOM(b.toString('utf8'),{virtualConsole:new VirtualConsole()}).window.document};
const chain=e=>{const r=[];let p=e.parentElement;for(let i=0;p&&i<4;i++,p=p.parentElement)r.push(p.tagName.toLowerCase()+(p.id?'#'+p.id:''));return r.join(' < ')};
const out={};
for(const f of files){
  const doc=load(f),name=path.basename(f),all=[...doc.querySelectorAll('*')];
  const tags={},ids={},cls={},sample={};
  for(const e of all){const tg=e.tagName.toLowerCase();tags[tg]=(tags[tg]||0)+1;if(!sample[tg])sample[tg]=chain(e);
    if(e.id){ids[e.id]=(ids[e.id]||0)+1}
    for(const c of (e.getAttribute('class')||'').split(/\s+/).filter(Boolean))cls[c]=(cls[c]||0)+1}
  console.log('=== '+name+' ('+all.length+' elements)');
  out[name]={};
  for(const [flag,keys] of Object.entries(KEYS)){
    const cur=(rules[flag]||[]).map(s=>{try{return doc.querySelectorAll(s).length}catch(e){return 0}}).reduce((a,b)=>a+b,0);
    const has=s=>keys.some(k=>s.toLowerCase().indexOf(k)>=0);
    const cand={tags:Object.entries(tags).filter(([k])=>has(k)).map(([k,v])=>[k,v,sample[k]]),ids:Object.entries(ids).filter(([k])=>has(k)),classes:Object.entries(cls).filter(([k])=>has(k)).slice(0,25)};
    out[name][flag]={currentRuleMatches:cur,candidates:cand};
    const n=cand.tags.length+cand.ids.length+cand.classes.length;
    console.log((cur?'  MEASURED ':'  not measured ')+flag+': current rules match '+cur+'; candidates '+n);
    for(const [k,v,p] of cand.tags)console.log('      tag   <'+k+'> x'+v+'   in: '+p);
    for(const [k,v] of cand.ids)console.log('      id    #'+k+' x'+v);
    for(const [k,v] of cand.classes)console.log('      class .'+k+' x'+v);
  }
}
if(jsonOut){fs.writeFileSync(jsonOut,JSON.stringify(out,null,1));console.log('wrote '+jsonOut)}
