/* CONT_ALL against the real m.youtube.com fixtures: on every page with watch links the container selectors must match something
   (otherwise the canary would fire on a healthy page). Prints per fixture: card matches, watch links, canary-would-fire. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const dir=path.join(root,'tests','dom-regression','fixtures');
const CONT=sel.containers.join(',');
let bad=0;
const files=fs.readdirSync(dir).filter(x=>/\.html(\.gz)?$/.test(x)).sort();
if(files.length<15||!files.includes('watch.html.gz')||!files.includes('search.html.gz')){console.log('FAIL fixture dir has only '+files.length+' pages (15 known, watch+search required)');process.exit(1)}
console.log('ran '+files.length+' cases');
for(const f of files){
  const raw=fs.readFileSync(path.join(dir,f));
  const html=(f.endsWith('.gz')?zlib.gunzipSync(raw):raw).toString('utf8');
  const doc=new JSDOM(html).window.document;
  const n=doc.querySelectorAll(CONT).length, links=doc.querySelectorAll('a[href*="/watch?v="]').length;
  const fire=n===0&&links>=6;
  const byTag={};sel.containers.forEach(c=>{const k=doc.querySelectorAll(c).length;if(k)byTag[c]=k});
  console.log((fire?'FAIL ':'ok   ')+f.padEnd(34)+' cards='+n+' watchLinks='+links+' '+JSON.stringify(byTag));
  if(fire)bad++;
}
/* /results and /feed/history: no saved page for the second, so both are built from the first real card of search.html.gz repeated 12 times
   (synthetic page, real card markup). Fails if the container selectors miss the cards or the canary would fire on them. */
{
  const raw=fs.readFileSync(path.join(dir,'search.html.gz'));
  const d0=new JSDOM(zlib.gunzipSync(raw).toString('utf8')).window.document;
  const first=d0.querySelector(CONT);
  if(!first){console.log('FAIL synthetic: search.html.gz has no card to copy');bad++;}
  else{
    const one=first.outerHTML.replace(/href="\/watch\?v=[^"&]*/g,'href="/watch?v=SYN');
    for(const name of ['results (synthetic)','feed-history (synthetic)']){
      const body=Array.from({length:12},(_,i)=>one.replace('v=SYN','v=SYN'+i)).join('');
      const doc=new JSDOM('<body>'+body+'</body>').window.document;
      const n=doc.querySelectorAll(CONT).length,links=doc.querySelectorAll('a[href*="/watch?v="]').length;
      const fire=n===0&&links>=6;
      console.log((fire||n<12?'FAIL ':'ok   ')+name.padEnd(34)+' cards='+n+' watchLinks='+links);
      if(fire||n<12)bad++;
    }
  }
}
process.exit(bad?1:0);
