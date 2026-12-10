/* Channel grid cards (ytm-rich-item-renderer) without h3/known title class: title comes from the video link. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const cfg=JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:['lofi'],showKeywords:[],showOnChannels:true});
const card=(i,inner)=>`<ytm-rich-item-renderer id="c${i}"><div class="rich-item-renderer">${inner}</div></ytm-rich-item-renderer>`;
const CASES=[
 ['link title attr',`<a href="/watch?v=a1" title="Lofi beats to study"><div class="thumb"></div></a>`,1],
 ['link text in span',`<a href="/watch?v=a2"><span role="text">Deep lofi mix</span></a>`,1],
 ['link aria only + duration',`<a href="/watch?v=a3" aria-label="Chill lofi radio 3 hours, 2 minutes, 5 seconds"><div></div></a>`,1],
 ['thumb link empty, second link has text',`<a href="/watch?v=a4"><img></a><a href="/watch?v=a4"><div><span>Late night LOFI</span></div></a>`,1],
 ['non matching title stays',`<a href="/watch?v=a5" title="Kotlin crash course"></a>`,0],
 ['shorts link',`<a href="/shorts/z9"><span>lofi short</span></a>`,1],
 ['known h3 still works',`<h3 class="media-item-headline">Lofi h3</h3><a href="/watch?v=a6" title="x"></a>`,1],
 ['no link no title',`<div>nothing</div>`,0],
];
(async()=>{let bad=0;
 for(const [n,inner,exp] of CASES){
  const dom=new JSDOM('<body>'+card(0,inner)+'</body>',{url:'https://m.youtube.com/@LofiGirl/videos',runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',cfg));
  await new Promise(r=>setTimeout(r,300));
  const h=dom.window.document.getElementById('c0').classList.contains('ytf-keyword-hidden');
  if(h!==!!exp){bad++;console.log('MISMATCH',n,'hidden',h,'expected',!!exp)}
 }
 console.log(bad?`FAIL chgrid ${bad}/${CASES.length}`:`PASS chgrid ${CASES.length}/${CASES.length}`);process.exit(bad?1:0);})();
