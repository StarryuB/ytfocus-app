/* jsdom: keyword boundaries with emoji, ZWJ, variation selectors, punctuation. Cases are (kw, title, expectHidden). */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
const C=[
 ['=game','🎮game🎮 highlights',1],
 ['=game','🎮GAME🎮',1],
 ['=game','(game) night',1],
 ['=game','game, set, match',1],
 ['=game','game!!! best of',1],
 ['=game','game\uFE0F night',1],            // variation selector after the word
 ['=game','ga\u200Dme night',1],            // ZWJ inside word is stripped (Cf), same as ZWSP
 ['=game','ga\u200Bme night',1],
 ['=game','gamer night',0],
 ['=game','🎮gamer🎮',0],
 ['=game','games night',0],
 ['=code','👩\u200D💻code every day',1],      // ZWJ emoji sequence next to the word
 ['=code','👩\u200D💻 code every day',1],
 ['=code','decode this',0],
 ['=code','code\u2764\uFE0F',1],
 ['game','xx🎮game🎮xx',1],
 ['🔥hot','🔥 hot takes',0],               // emoji kw does not match when a space separates (documented behaviour)
 ['🔥hot','🔥hot takes',1],
 ['=nhạc','NHẠC🎵remix',1],
 ['=nhac','nhạc🎵remix',1],
 ['=đồ','🎮Đồ chơi',1],
 ['=do','🎮Đồ chơi',1],
 ['=game','＼(^o^)／game！',1],            // full-width punctuation around the word
 ['=game','ｇａｍｅ night',1],              // full-width letters fold via NFKD
 ['=game','game\u2019s edge',1],           // curly apostrophe is a boundary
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
console.log(bad?'FAIL kw-boundary '+bad+'/'+C.length:'PASS kw-boundary '+C.length);process.exit(bad?1:0)})();
