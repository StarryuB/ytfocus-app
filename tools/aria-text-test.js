/* jsdom: keyword matching must read the visible title text, not aria-label (real desktop aria = "<title> <duration>"). */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
// [label, block kws, show kws, inner title text, aria|null, expectHidden]
const C=[
 ['kw in duration word only (real aria shape)',['minutes'],[],'Python in 100 Seconds','Python in 100 Seconds 2 minutes, 24 seconds',0],
 ['kw "hour" only in aria duration',['hour'],[],'Learn Python Fast','Learn Python Fast 1 hour, 3 minutes',0],
 ['kw digit only in aria duration',['24'],[],'Python in 100 Seconds','Python in 100 Seconds 2 minutes, 24 seconds',0],
 ['kw in title still hides, aria present',['python'],[],'Python in 100 Seconds','Python in 100 Seconds 2 minutes, 24 seconds',1],
 ['kw in channel-like aria tail ("by X") does not hide',['game'],[],'Learn Python','Learn Python by Game Dev Channel 1M views',0],
 ['VI accent kw vs real VI title with aria',['nhac tre'],[],'NHẠC TRẺ REMIX HAY','NHẠC TRẺ REMIX HAY 1 hour, 15 minutes',1],
 ['show-only: duration word does not keep card visible',[],['hour'],'Cooking pasta tonight','Cooking pasta tonight 1 hour',1],
 ['show-only: title kw keeps card visible',[],['python'],'Python in 100 Seconds','Python in 100 Seconds 2 minutes',0],
 ['empty title node: aria fallback, duration stripped (match)',['python'],[],'','Python in 100 Seconds 2 minutes, 24 seconds',1],
 ['empty title node: aria fallback, duration stripped (no match on duration)',['minutes'],[],'','Python in 100 Seconds 2 minutes, 24 seconds',0],
 ['empty title node: vi duration stripped',['phut'],[],'','Hạt Mưa Vương Vấn 4 phút, 44 giây',0],
 ['REAL vi capture: kw tieng only in aria duration (empty node)',['tieng'],[],'','Python Full Course for Beginners 2 tiếng, 2 phút',0],
 ['REAL vi capture: kw phut only in aria duration',['phut'],[],'Python Full Course for Beginners','Python Full Course for Beginners 2 tiếng, 2 phút',0],
 ['REAL vi capture: kw giay, title has none',['giay'],[],'How to teach yourself Python (THE EASY WAY)','How to teach yourself Python (THE EASY WAY) 8 phút, 18 giây',0],
 ['REAL vi capture empty node: title kw still matched after strip',['easy way'],[],'','How to teach yourself Python (THE EASY WAY) 8 phút, 18 giây',1],
 ['REAL vi capture empty node: tieng 1h24 stripped',['documentary'],[],'','The Story of Python | Python: The Documentary 1 tiếng, 24 phút',1],
];
(async()=>{let bad=0;
for(const [label,kw,show,t,aria,exp] of C){
 const html='<body><ytd-video-renderer id="c"><a id="video-title">'+t+'</a><a class="ch">Chan</a></ytd-video-renderer></body>';
 const dom=new JSDOM(html,{url:'https://www.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
 if(aria) dom.window.document.querySelector('#video-title').setAttribute('aria-label',aria);
 dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:kw,showKeywords:show,showOnChannels:true})));
 await new Promise(r=>setTimeout(r,400));
 const h=dom.window.document.getElementById('c').classList.contains('ytf-keyword-hidden');
 const ok=(h?1:0)===exp; if(!ok)bad++;
 console.log((ok?'ok   ':'FAIL ')+label+' hidden='+h+' expected='+exp);
}
console.log(bad?'FAIL aria-text '+bad:'PASS aria-text '+C.length);process.exit(bad?1:0)})();
