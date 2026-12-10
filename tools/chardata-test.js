// Show-only: YT recycles a card and rewrites its title text node in place (characterData). Must re-evaluate.
const fs=require('fs'),path=require('path');
const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(root+'/app/src/main/assets/injection.js','utf8');
const F=JSON.parse(fs.readFileSync(root+'/filters/filters.json','utf8'));const S=F.selectors;
const p=F.presets.find(x=>x.id==='code');
const html='<ytm-video-with-context-renderer><ytm-media-item><div class="media-item-details"><h3 class="media-item-headline"></h3></div></ytm-media-item></ytm-video-with-context-renderer>';
(async()=>{
 const dom=new JSDOM('<html><body><ytm-search><lazy-list></lazy-list></ytm-search></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
 const cfg={hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:p.keywords,showOnChannels:false};
 dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(S)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
 const d=dom.window.document;const tmp=d.createElement('div');tmp.innerHTML=html;const el=tmp.firstElementChild;
 const t=el.querySelector('h3');const tn=d.createTextNode('Learn Python programming');t.appendChild(tn);
 d.querySelector('lazy-list').appendChild(el);
 await new Promise(r=>setTimeout(r,500));
 const a=el.classList.contains('ytf-keyword-hidden');
 tn.data='The Trust | Official Trailer | Netflix';
 await new Promise(r=>setTimeout(r,800));
 const b=el.classList.contains('ytf-keyword-hidden');
 console.log((!a?'PASS':'FAIL')+' matching title shown');console.log((b?'PASS':'FAIL')+' recycled non-matching title hidden after text node rewrite');
 tn.data='Why Anthropic Switched From Python to Rust';
 await new Promise(r=>setTimeout(r,800));
 const c=!el.classList.contains('ytf-keyword-hidden');
 console.log((c?'PASS':'FAIL')+' recycled matching title unhidden after text node rewrite');
 process.exit(!a&&b&&c?0:1);
})();
