/* matcher memo churn bench (node stand-in, real injection.js matcher code, NOT phone/Chrome). 2000 keyword lines; per-call anyKw(norm(title)) ms.
   Cases: repeat (pool 1000 titles, memo hits), unique (every title new, memo full and cleared every 4097 calls), cycle6000 (6000-title loop: clear-all gives 0% hits), each at memo cap 4096 (as shipped), no clear (cap huge), no memo (cap 0).
   Usage: node tools/matcher-memo-churn-bench.js <git-rev> [calls=60000] */
const path=require('path'),cp=require('child_process');
const root=path.join(__dirname,'..'),rev=process.argv[2];if(!rev){console.log('rev required');process.exit(1)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const src=cp.execFileSync('git',['show',rev+':app/src/main/assets/injection.js'],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
const a=src.indexOf('function norm(s)'),bIdx=src.indexOf('function anyKw'),b=src.indexOf('}\n',src.indexOf('return false;',bIdx))+2;
const arr=src.match(/function arr\(x\)[^\n]*\n/)[0];
const cap='if (ix.memo.size >= 4096) ix.memo.clear();';if(src.split(cap).length!==2){console.log('FAIL cap anchor');process.exit(1)}
const N=+(process.argv[3]||60000);
let seed=7;const rnd=()=>(seed=(seed*1664525+1013904223)>>>0)/4294967296;
const W=Array.from({length:3000},(_,i)=>{let s='';const l=3+Math.floor(rnd()*6);for(let k=0;k<l;k++)s+='abcdefghijklmnopqrstuvwxyz'[Math.floor(rnd()*26)];return s});
const title=i=>{let t='';for(let k=0;k<8+(i%6);k++)t+=W[Math.floor(rnd()*W.length)]+' ';return t+i};
const K=Array.from({length:2100},()=>{let s='';const l=9+Math.floor(rnd()*4);for(let k=0;k<l;k++)s+='abcdefghijklmnopqrstuvwxyz'[Math.floor(rnd()*26)];return s});
/* keywords are 9-12 letter strings so random titles do not match (full scan, no early exit); the hidden count in each row proves it */
const kws=Array.from({length:2000},(_,i)=>i==0?'skibidi':i%4==0?K[i]+' '+K[i+1]:i%4==1?'='+K[i]:i%4==2?K[i]+' !'+K[i+7]:K[i]);
function build(capTxt){const code=arr+src.slice(a,b).replace(cap,capTxt);
 return new Function('CFG','return (function(){'+code+'; return {norm:norm,anyKw:anyKw,kws:kws};})()')({keywords:kws,hideChannels:[],showKeywords:[],showChannels:[],showOnChannels:true})}
const pct=(s,p)=>s[Math.min(s.length-1,Math.floor(p*s.length))];
const pool1000=Array.from({length:1000},(_,i)=>title(i)),pool6000=Array.from({length:6000},(_,i)=>title(i));
console.log('tree '+sha+', keywords 2000, calls '+N);
for(const [cn,capTxt] of [['cap4096(shipped)',cap],['noclear','if (ix.memo.size >= 1e9) ix.memo.clear();'],['nomemo','if (true) ix.memo.clear();']])
 for(const kind of ['repeat','unique','cycle6000']){
  const M=build(capTxt);try{M.anyKw(M.norm('warm up'))}catch(e){console.log('ERR '+e.message);process.exit(1)}
  const T=new Array(N);for(let i=0;i<N;i++)T[i]=M.norm(kind=='repeat'?pool1000[i%1000]:kind=='cycle6000'?pool6000[i%6000]:title(100000+i));
  for(let i=0;i<3000;i++)M.anyKw(T[i%N]);  // warm JIT (also partly fills memo)
  const t=new Float64Array(N);let hid=0;
  for(let i=0;i<N;i++){const s=process.hrtime.bigint();if(M.anyKw(T[i]))hid++;t[i]=Number(process.hrtime.bigint()-s)/1e6}
  const s=Float64Array.from(t).sort(),mean=t.reduce((x,y)=>x+y,0)/N;
  /* spike check: slowest 5 calls and the mean over every 4097-call window */
  let mi=0;for(let i=1;i<N;i++)if(t[i]>t[mi])mi=i;
  console.log(JSON.stringify({cap:cn,kind,hidden:hid,mean_ms:+mean.toFixed(4),p50:+pct(s,.5).toFixed(4),p95:+pct(s,.95).toFixed(4),p99:+pct(s,.99).toFixed(4),p999:+pct(s,.999).toFixed(4),max:+s[N-1].toFixed(3),max_at:mi,total_ms:+t.reduce((x,y)=>x+y,0).toFixed(0)}));
 }
