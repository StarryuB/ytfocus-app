/* jsdom: accent folding is limited to Latin/Greek/Cyrillic (parity with JsonFilter.norm). Cases are (kw, title, expectHidden). */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
const C=[
 ["하","한국 여행",0],['한','한국 여행',1],['=하','한국 여행',0],
 ['か','がっこう',0],['が','がっこう',1],['=は','ばか',0],
 ['=ห','หู',0],['=หู','หู ใหญ่',1],
 ['cafe','Café du monde',1],['bong da','Bóng Đá hôm nay',1],['=game','g\u0336a\u0336m\u0336e\u0336 night',1],
];
(async()=>{let bad=0;
for(const [kw,t,exp] of C){
 const dom=new JSDOM('<body><ytd-video-renderer id="c"><a id="video-title"></a></ytd-video-renderer></body>',{url:'https://www.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
 dom.window.document.querySelector('#video-title').textContent=t;
 dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[kw],showKeywords:[],showOnChannels:true})));
 await new Promise(r=>setTimeout(r,300));
 const h=dom.window.document.getElementById('c').classList.contains('ytf-keyword-hidden');
 if((h?1:0)!==exp){bad++;console.log('FAIL kw=%j title=%j hidden=%s expected=%s',kw,t,h,exp)}
}
console.log(bad?'FAIL kw-script '+bad+'/'+C.length:'PASS kw-script '+C.length);process.exit(bad?1:0)})();
