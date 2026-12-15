/* morefrom-sweep: hideMoreFromYouTube with the real injection.js on the real Trending capture (jsdom; Kotlin not run).
   Config flag under test: hideMoreFromYouTube (no class: the toggle is read from CFG in JS).
   Pins: the capture's guide has 4 sections, one titled "More from YouTube"; with the flag on that section is
   display:none and the other 3 stay visible; with the flag off all 4 stay visible. The control is what makes the first
   line mean something: without it, "hidden" could be YouTube's own hiding. */
const {run}=require('./morefrom-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  const t=on=>on.find(s=>s.title==='More from YouTube');
  ck('the guide has 4 sections', r.on.length===4, r.on.length);
  ck('one section is titled "More from YouTube"', !!t(r.on), JSON.stringify(r.on.map(s=>s.title)));
  ck('flag on -> that section is display:none', !!t(r.on)&&t(r.on).hidden===true, t(r.on)&&t(r.on).hidden);
  ck('flag on -> the other 3 sections stay visible', r.on.filter(s=>s.title!=='More from YouTube').every(s=>!s.hidden), JSON.stringify(r.on));
  ck('control: flag off -> the section is visible', !!t(r.off)&&t(r.off).hidden===false, t(r.off)&&t(r.off).hidden);
  ck('control: flag off -> all 4 sections visible', r.off.every(s=>!s.hidden), JSON.stringify(r.off));
  ck('the "Explore" section is not touched by this toggle', r.on.find(s=>s.title==='Explore').hidden===false);
  console.log(bad?`FAIL morefrom-sweep ${bad}`:'PASS morefrom-sweep: "More from YouTube" section hidden with the flag on, visible with it off, other sections untouched');
  process.exit(bad?1:0);
})();
