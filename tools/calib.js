/* Machine speed for the jsdom timing tests, measured in the same run. A fixed jsdom workload (500 nodes: build, 40 x querySelectorAll + classList toggles + textContent reads), best of 7.
   slow = max(1, ms / BASE_MS): the absolute budgets of sweep-budget, inject-perf, sweep-real and dom-fuzz are multiplied by it, so a loaded or shared box moves the budget, while a regression in the page script moves only the measured side.
   BASE_MS is the best of 40 runs on rig-a, twice (see CHANGELOG / the lane notes). Usage: const {slow}=require('./calib'); */
const {JSDOM}=require('jsdom');
const BASE_MS=34;
function once(){
  const w=new JSDOM('<!doctype html><div id=c></div>').window,d=w.document,c=d.getElementById('c');
  const t=process.hrtime.bigint();
  for(let i=0;i<500;i++){const e=d.createElement('div');e.className='a b'+(i%7);e.textContent='card '+i+' title text for the calibration';c.appendChild(e);}
  let h=0;for(let r=0;r<40;r++){const l=d.querySelectorAll('div.a');for(let i=0;i<l.length;i++){l[i].classList.toggle('x',(i+r)%3===0);h+=l[i].textContent.length;}}
  const ms=Number(process.hrtime.bigint()-t)/1e6;w.close();if(h<0)throw 0;return ms;
}
function measure(n){let best=Infinity;for(let i=0;i<n;i++)best=Math.min(best,once());return best;}
const ms=measure(7);
const slow=Math.max(1,ms/BASE_MS);
const load1=()=>require('os').loadavg()[0];
module.exports={ms,base:BASE_MS,slow,measure,once,load1,log:(who)=>console.log('  calib['+who+']: jsdom workload '+ms.toFixed(0)+' ms (base '+BASE_MS+'), budgets x'+slow.toFixed(2))};