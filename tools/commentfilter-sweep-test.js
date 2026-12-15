/* commentfilter-sweep: filterComments with the real injection.js on the real comments capture (jsdom; Kotlin not run).
   Config flags under test: filterComments + a keyword list (no class: the toggle is read from CFG in JS).
   Pins: 20 real comment threads; with the keyword "rick" exactly the threads whose own text contains "rick" are hidden
   (10 of 20) and every thread that does not contain it stays visible, so both a miss and an over-hit fail the test.
   Controls: the same page with the flag off hides 0, and with the flag on but no keywords hides 0 (the filter must not
   fire without keywords). */
const {run}=require('./commentfilter-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  const kw=r.kw[0];
  ck('20 real comment threads', r.on.total===20, r.on.total);
  ck('with the keyword, 10 threads are hidden', r.on.hiddenCount===10, r.on.hiddenCount);
  const shouldHide=r.on.rows.filter(x=>x.body.toLowerCase().includes(kw)).length;
  ck('exactly the threads that contain the keyword are hidden (no miss)', r.on.rows.every(x=>x.hidden===(x.body.toLowerCase().includes(kw))), JSON.stringify({shouldHide,hidden:r.on.hiddenCount}));
  ck('every hidden thread really contains the keyword', r.on.rows.filter(x=>x.hidden).every(x=>x.body.toLowerCase().includes(kw)));
  ck('every visible thread really lacks the keyword', r.on.rows.filter(x=>!x.hidden).every(x=>!x.body.toLowerCase().includes(kw)));
  ck('control: flag off -> 0 hidden', r.off.hiddenCount===0, r.off.hiddenCount);
  ck('control: flag on with no keywords -> 0 hidden', r.noKw.hiddenCount===0, r.noKw.hiddenCount);
  console.log(bad?`FAIL commentfilter-sweep ${bad}`:`PASS commentfilter-sweep: keyword "${kw}" hides exactly the 10 of 20 matching threads, controls clean (off 0, no keywords 0)`);
  process.exit(bad?1:0);
})();
