// Per-toggle mobile evidence from COMMITTED fixtures only. mobile = fixture name without "desktop".
// One fixture is parsed at a time and dropped before the next one: the whole corpus never sits in RAM together
// (86 fixtures expanded to 86 live jsdom documents needed more than the default heap and aborted the node suite).
const fs=require('fs'),zlib=require('zlib'),path=require('path');
const BEGIN='<!-- mobile-evidence:begin -->',END='<!-- mobile-evidence:end -->';
// user visibility rank (manual, per main 10:23): Home, Shorts, Comments, Watch next first
const RANK=['hideHome','hideShorts','hideComments','hideCommentAvatars','hideRecommended','hideInapt','hideSubscriptions','hideExplore','hideEndscreen','hideEndcards','hidePlaylist','hideMixes','hideActionBar','hideChannelBar','hideVideoInfo','hideDescription','hideHeader','hideSidebar','hideNotifications','hideChat','hideMerch','hideFundraiser','disableAnnotations'];
const CLASS={hideActionBar:'hide-actionbar',hideChannelBar:'hide-channelbar',hideVideoInfo:'hide-videoinfo',hideCommentAvatars:'hide-comment-avatars'};
function fixtureFiles(root){
  const files=[];
  for(const d of ['tests/dom-regression/fixtures','tools/fixtures']){const p=path.join(root,d);if(fs.existsSync(p))for(const f of fs.readdirSync(p).sort())if(/\.html(\.gz)?$/.test(f))files.push(path.join(p,f));}
  return files;
}
/* the selectors each toggle's rule uses, read from the stylesheet: no DOM needed */
function selectorsFor(root){
  const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8').replace(/\/\*[\s\S]*?\*\//g,'');
  return RANK.map(t=>{
    const cls='html.ytf-'+(CLASS[t]||t.replace(/[A-Z]/g,c=>'-'+c.toLowerCase()))+' ';
    const sels=new Set();
    for(const m of css.matchAll(/([^{}]+)\{[^}]*\}/g))for(const p of m[1].split(',')){const q=p.trim();if(q.startsWith(cls.replace(/ $/,''))&&/[ .:[>]/.test(q.charAt(cls.replace(/ $/,'').length)))sels.add(q.slice(cls.length).trim());}
    return {toggle:t,sels};
  });
}
/* one pass per tree, whatever the caller asks for (the test asks for the rows and then for the section): a second
   pass would hold the first pass's garbage against a small heap and abort again */
const CACHE=new Map();
function rows(root){
  const key=path.resolve(root);
  if(CACHE.has(key))return CACHE.get(key);
  const {JSDOM}=require('jsdom');
  const per=selectorsFor(root);
  /* per selector: did any mobile fixture match, did any desktop one (the counters are all that survive a fixture) */
  const hit=per.map(p=>new Map([...p.sels].map(s=>[s,{mob:false,desk:false}])));
  for(const f of fixtureFiles(root)){
    let buf=fs.readFileSync(f);
    if(f.endsWith('.gz'))buf=zlib.gunzipSync(buf);
    const dom=new JSDOM(buf.toString());
    buf=null;                                   /* the bytes are not needed once the DOM is built */
    const doc=dom.window.document, desktop=/desktop/.test(path.basename(f));
    per.forEach((p,i)=>{for(const [sel0,st] of hit[i]){if(st.mob)continue; /* a mobile hit settles this selector */
      const sel=sel0.replace(/\[(page-subtype|data-ytf-page)="[a-z]*"\]/g,'').trim();
      let n=0;try{n=doc.querySelectorAll(sel).length}catch(e){}
      if(n){if(desktop)st.desk=true;else st.mob=true;}}});
    try{dom.window.close()}catch(e){}          /* release the window (timers, listeners) before the next fixture */
  }
  const out=per.map((p,i)=>{
    const total=p.sels.size;
    let mob=0,desk=0;
    for(const [,st] of hit[i]){if(st.mob)mob++;else if(st.desk)desk++;}
    const verdict=!total?'NO CSS RULE':mob===0?(desk?'DESKTOP ONLY':'NO EVIDENCE'):mob===total?'MOBILE COMPLETE':'MOBILE PARTIAL';
    return {rank:i+1,toggle:p.toggle,total,mob,desk,verdict};
  });
  CACHE.set(key,out);
  return out;
}
const CAPTURES=[
 ['hideHome','https://m.youtube.com/ (anon, home feed)'],
 ['hideShorts','https://m.youtube.com/shorts/<id from channel-shorts> ; https://m.youtube.com/@MKBHD/shorts'],
 ['hideComments, hideCommentAvatars','a mobile watch page with a real video (anonymous gets "Video unavailable" on the rig IP: not measured; needs another rig IP or a signed-in run)'],
 ['hideRecommended, hideEndscreen, hideEndcards, hidePlaylist, hideMixes','mobile watch?v=<id>&list=RD<id> (same anonymous watch limit); results?search_query=taylor+swift+mix (anonymous: 0 results, tried)'],
 ['hideSubscriptions, hideExplore','https://m.youtube.com/feed/subscriptions ; https://m.youtube.com/feed/explore ; https://m.youtube.com/feed/trending'],
 ['hideActionBar, hideChannelBar, hideVideoInfo, hideDescription','mobile watch (as above); https://m.youtube.com/@MKBHD/about'],
 ['hideHeader, hideSidebar, hideNotifications','https://m.youtube.com/ after opening the menu/guide; https://m.youtube.com/feed/notifications'],
 ['hideChat, hideMerch, hideFundraiser','mobile watch of a live with chat/merch (live-nasa hits a bot check on the rig; another live URL is needed); https://m.youtube.com/@MKBHD/store']
];
function section(root){
  let s=BEGIN+'\n## Mobile evidence per toggle (committed fixtures only)\n\nmobile = a fixture without "desktop" in its name. Rank = how visible the row is to a user (Home, Shorts, Comments, Watch next first). Selector column: total / matching on mobile / matching on desktop only. The page-subtype/data-ytf-page attribute is dropped when counting (the structure matches, the page attribute is not checked). Generated by `node tools/mobile-evidence.js . --write`. No JS-only toggle here (see toggle-status.md).\n\n| rank | toggle | selector | mobile | desktop only | verdict |\n|---|---|---|---|---|---|\n';
  for(const r of rows(root))s+='| '+r.rank+' | '+r.toggle+' | '+r.total+' | '+r.mob+' | '+r.desk+' | '+r.verdict+' |\n';
  s+='\n### Captures to take on the rig next (proposed, URLs not checked on the rig; anonymous first)\n\n';
  CAPTURES.forEach(([t,u],i)=>{s+=(i+1)+'. '+t+': '+u+'\n';});
  return s+END+'\n';
}
module.exports={rows,section,BEGIN,END};
if(require.main===module){const root=process.argv[2]||'.';const s=section(root);
  if(process.argv.includes('--write')){const p=path.join(root,'docs/SELECTOR-AUDIT.md');let md=fs.readFileSync(p,'utf8');const a=md.indexOf(BEGIN),b=md.indexOf(END);
    if(a>=0&&b>a)md=md.slice(0,a)+s+md.slice(b+END.length);else md=md.replace(/\n*$/,'\n\n')+s;fs.writeFileSync(p,md);}
  else process.stdout.write(s);}
