// page-dark-sample.py self-test: reads synthetic PNGs (RGB and RGBA), measures the colours and the WCAG ratio, flags a box with no text and a box outside the image.
const cp=require('child_process'),path=require('path');
const r=cp.spawnSync('python3',[path.join(__dirname,'page-dark-sample.py'),'--selftest'],{encoding:'utf8'});
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n)}else console.log('ok',n)};
ck('selftest exits 0',r.status===0);
ck('10 checks ok, 0 fail',/selftest: 10 ok, 0 fail/.test(r.stdout));
ck('dark text on dark page measured: #909090 on #0f0f0f = 6.00',/ratio 6\.00 as computed/.test(r.stdout));
console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
