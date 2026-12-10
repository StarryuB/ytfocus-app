/* hideInaptShelves reads the shelf header only: a card of a renderer INAPT_ITEM does not list (yt-lockup-view-model, ytd-radio-renderer,
   ytd-movie-renderer, grid channel/playlist) whose title starts like a shelf header must not hide the shelf. SYNTH DOM. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const cfg=JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,hideInaptShelves:true,keywords:[],showKeywords:[],showOnChannels:true});
const card=(tag)=>`<${tag}><a href="/watch?v=abc"><div class="thumb"></div></a><h3>Latest from the front line</h3></${tag}>`;
const C=[];
for(const tag of ['yt-lockup-view-model','ytd-radio-renderer','ytd-movie-renderer','ytd-grid-channel-renderer','ytd-grid-playlist-renderer','ytm-lockup-view-model'])
  C.push([`unknown card ${tag} with a shelf-like title: shelf stays`,`<ytd-shelf-renderer id="s"><div id="dismissible"><div id="title-container"><h2 id="title">Videos</h2></div><div id="contents">${card(tag)}</div></div></ytd-shelf-renderer>`,false]);
C.push(['real header "Latest from X" still hides',`<ytd-shelf-renderer id="s"><div id="title-container"><h2 id="title">Latest from Blender</h2></div><div id="contents">${card('ytd-video-renderer')}</div></ytd-shelf-renderer>`,true]);
C.push(['header with a link inside still hides',`<ytd-shelf-renderer id="s"><div id="title-container"><h2 id="title"><a href="/@Blender">Latest from Blender</a></h2></div><div id="contents">${card('ytd-video-renderer')}</div></ytd-shelf-renderer>`,true]);
C.push(['header wrapped by a link still hides',`<ytd-shelf-renderer id="s"><a href="/@Blender"><h2 id="title">Latest from Blender</h2></a><div id="contents">${card('ytd-video-renderer')}</div></ytd-shelf-renderer>`,true]);
C.push(['B1: #contents around the shelf, header outside cards, still hides',`<div id="contents"><ytd-shelf-renderer id="s"><h2 id="title">People also search for</h2><div id="items">${card('ytd-video-renderer')}</div></ytd-shelf-renderer></div>`,true]);
(async()=>{let bad=0;
for(const [n,html,exp] of C){
 const dom=new JSDOM('<body>'+html+'</body>',{url:'https://www.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
 dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',cfg));
 await new Promise(r=>setTimeout(r,300));
 const h=dom.window.document.getElementById('s').classList.contains('ytf-inapt-hidden');
 if(h!==exp){bad++;console.log('FAIL',n,'hidden',h,'expected',exp)}else console.log('PASS',n)
}
console.log(bad?`FAIL inapt-header ${bad}`:'PASS inapt-header');process.exit(bad?1:0);})();
