/* jsdom regression on real YouTube titles captured on the rig (2026-12-05, mweb): Show-only Programming + Study presets.
   expect: title -> hidden? (observed with the filter active on the real pages) */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const pk=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const show=[];
for(const m of pk.matchAll(/Preset\("(\w+)",\s*(true|false),\s*listOf\(([\s\S]*?)\)\)/g)) if(m[2]==='true'&&(m[1]==='code'||m[1]==='study')) for(const x of m[3].matchAll(/"([^"]*)"/g)) show.push(x[1]);
const PAGES={
 channelLofi:['/@LofiGirl/videos',[["8:00:00 christmas lofi 8 hours of cozy holiday music",1],["a rainy night lofi rain for deep focus",1],["The Christmas gift that started it all (animation)",1],["cozy autumn music lofi beats to study / relax to",0],["coding music synthwave beats to program",0],["cozy spring lofi chill music to study & relax",0],["study with me [pomodoro] 3 hours of lofi",0]]],
 channelDev:['/@GoogleDevelopers/videos',[["Introducing MedGemma 2",1],["Turning code into fabric with Gemini",0]]],
 watchKotlin:['/watch',[["Full 2025 Kotlin Crash Course For Beginners",0],["Java for the Haters in 100 Seconds",0],["Learn Kotlin in 12 Minutes",0],["How C Really Works",1],["That Time a Mod Crashed Your Game on Purpose",1]]],
 watchLofi:['/watch',[["Best of lofi hip hop 2022 - beats to relax/study to",0],["Bedtime Lofi 8 hours of relaxing beats to sleep",1],["Chill Lofi Mix [chill lo-fi hip hop beats]",1]]],
 search:['/results',[["90's Chill Lofi Study Music Lofi Rain Chillhop Beats",0],["lofi hip hop radio beats to sleep/chill to",1]]]
};
(async()=>{let bad=0,n=0;
 for(const [name,[p,rows]] of Object.entries(PAGES)){
  const html='<body><div id="l">'+rows.map((r,i)=>`<ytm-compact-video-renderer id="c${i}"><h3></h3></ytm-compact-video-renderer>`).join('')+'</div></body>';
  const dom=new JSDOM(html,{url:'https://m.youtube.com'+p+(p==='/watch'?'?v=x':p==='/results'?'?search_query=lofi':''),runScripts:'outside-only',pretendToBeVisual:true});
  rows.forEach((r,i)=>{dom.window.document.querySelector('#c'+i+' h3').textContent=r[0]});
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(JSON.parse(require('fs').readFileSync(require('path').join(__dirname,'..','filters','filters.json'),'utf8')).selectors)).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:show,showOnChannels:true})));
  await new Promise(r=>setTimeout(r,500));
  rows.forEach((r,i)=>{n++;const h=dom.window.document.getElementById('c'+i).classList.contains('ytf-keyword-hidden');if(h!==!!r[1]){bad++;console.log('MISMATCH',name,JSON.stringify(r[0]),'hidden',h,'expected',!!r[1])}});
 }
 console.log(bad?`FAIL real-titles ${bad}/${n}`:`PASS real-titles ${n}/${n}`);process.exit(bad?1:0);})();
