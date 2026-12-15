/* redirecthome-sweep: redirectHomeToSubs at the JS level, with the real injection.js (jsdom).
   Config flag: redirectHomeToSubs. injection.js calls location.replace('/feed/subscriptions') once per Home visit, with a
   10-second sessionStorage loop guard. jsdom cannot navigate, so the measurement is two side effects of that call: jsdom
   reports "Not implemented: navigation" on the virtual console, and the code writes the guard key ytf-home-redir into
   sessionStorage. Both are read here; a case with no redirect shows neither.
   Pages: "/" (home, must redirect), "/results?search_query=x" (must not), "/feed/subscriptions" (must not), and "/" with
   the flag off (must not). Exports run() for tools/redirecthome-sweep-test.js. */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const SRC=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const FL=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const HTML='<!DOCTYPE html><html><head></head><body><ytd-app></ytd-app></body></html>';
async function load(url,on){
  const nav=[];
  const vc=new VirtualConsole();
  vc.on('jsdomError',e=>{if(/Not implemented: navigation/.test(e.message||''))nav.push(e.message)});
  vc.on('error',()=>{});
  const dom=new JSDOM(HTML,{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  const cfg={redirectHomeToSubs:on,hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:true};
  dom.window.eval(SRC.replace('__YTF_SELECTORS__',JSON.stringify(FL.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  await new Promise(r=>setTimeout(r,400));
  let guard=null;
  try{guard=dom.window.sessionStorage.getItem('ytf-home-redir')}catch(e){}
  return {navigations:nav.length,guard:guard!==null};
}
async function run(){
  return {
    home:await load('https://www.youtube.com/',true),
    results:await load('https://www.youtube.com/results?search_query=x',true),
    subs:await load('https://www.youtube.com/feed/subscriptions',true),
    homeOff:await load('https://www.youtube.com/',false)
  };
}
module.exports={run};
if(require.main===module)run().then(r=>console.log(JSON.stringify(r)));
