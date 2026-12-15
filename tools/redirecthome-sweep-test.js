/* redirecthome-sweep: redirectHomeToSubs with the real injection.js (jsdom; Kotlin not run, no real browser navigation).
   Config flag under test: redirectHomeToSubs (no class: the toggle is read from CFG in JS).
   Pins: at "/" with the flag on there is exactly one navigation attempt (jsdom reports "Not implemented: navigation") and
   the loop guard key ytf-home-redir is written; at /results, at /feed/subscriptions, and at "/" with the flag off there
   is no attempt and no guard key. The three negative cases are the control: they show the redirect is decided by the page
   and the flag, not fired on every load. */
const {run}=require('./redirecthome-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  ck('home + flag on: exactly one navigation attempt', r.home.navigations===1, r.home.navigations);
  ck('home + flag on: the 10s loop guard key is written', r.home.guard===true);
  ck('control: /results makes no attempt', r.results.navigations===0, r.results.navigations);
  ck('control: /feed/subscriptions makes no attempt', r.subs.navigations===0, r.subs.navigations);
  ck('control: home with the flag off makes no attempt', r.homeOff.navigations===0, r.homeOff.navigations);
  ck('control: no guard key is written off home or with the flag off', !r.results.guard&&!r.subs.guard&&!r.homeOff.guard);
  console.log(bad?`FAIL redirecthome-sweep ${bad}`:'PASS redirecthome-sweep: redirect fires once on Home with the flag on, not on /results, not on /feed/subscriptions, not with the flag off');
  process.exit(bad?1:0);
})();
