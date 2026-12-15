// Every container selector in filters.json must match real captured markup, not only the synthetic tags other tests
// build: a selector that matches nothing on a real page is coverage the app claims and does not have. Reads the captured
// pages in tools/fixtures (plain and .gz). A selector that legitimately matches none of these captures (desktop-only
// markup, a surface we never captured) is listed in tools/real-markup-selectors-allow.txt with the reason.
// Run: NODE_PATH=<jsdom dir> node tools/real-markup-selector-test.js
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const root=path.join(__dirname,'..');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const containers=sel.containers;
const dir=path.join(__dirname,'fixtures');
const allowFile=path.join(__dirname,'real-markup-selectors-allow.txt');
const parse=(f)=>new Set((fs.existsSync(f)?fs.readFileSync(f,'utf8'):'').split('\n').map(l=>l.split('#')[0].trim()).filter(Boolean));
const allow=parse(allowFile);
const skipFile=path.join(__dirname,'real-markup-fixtures-skip.txt');
const skip=parse(skipFile);
const pages=[];
for(const f of fs.readdirSync(dir)){
  if(!/\.html(\.gz)?$/.test(f))continue;
  const p=path.join(dir,f);
  const buf=fs.readFileSync(p);
  const html=(f.endsWith('.gz')?zlib.gunzipSync(buf):buf).toString('utf8');
  pages.push({name:f,html});
}
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
check('captured pages present',pages.length>=6,'pages '+pages.length);
const hits={};for(const c of containers)hits[c]=0;
const perPage=[];
for(const pg of pages){
  const dom=new JSDOM(pg.html,{url:'https://m.youtube.com/'});
  const d=dom.window.document;
  let any=0;
  for(const c of containers){
    let n=0;try{n=d.querySelectorAll(c).length}catch(e){n=-1}
    if(n>0){hits[c]+=n;any+=n;}
    if(n<0){console.log('FAIL bad selector '+c);fails++;}
  }
  perPage.push(pg.name+': '+any+' container matches');
  if(skip.has(pg.name))console.log('skip '+pg.name+' holds no card container by design');
  else check('capture '+pg.name+' holds at least one card container',any>0,'matches '+any);
  dom.window.close();
}
const dead=containers.filter(c=>hits[c]===0&&!allow.has(c));
check('every container selector matches real markup (or is allowlisted)',dead.length===0,dead.length?'no match anywhere: '+dead.join(', '):containers.length+' selectors, '+Object.values(hits).reduce((a,b)=>a+b,0)+' elements');
const stale=[...allow].filter(c=>!containers.includes(c));
check('the allowlist names no selector filters.json dropped',stale.length===0,stale.length?'stale entries: '+stale.join(', '):'allowlist '+allow.size+' entries');
const staleSkip=[...skip].filter(f=>!fs.existsSync(path.join(dir,f)));
check('the fixture skip list names files that exist',staleSkip.length===0,staleSkip.length?'missing: '+staleSkip.join(', '):'skip list '+skip.size+' entries');
console.log(perPage.join(' | '));
console.log(fails?'FAIL real-markup-selectors':'PASS real-markup-selectors');process.exit(fails?1:0);

