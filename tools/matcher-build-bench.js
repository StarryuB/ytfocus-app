/* matcher build cost (node stand-in running the real injection.js matcher code; NOT phone/Chrome; cold = first build in a fresh process, warm = 20th build in the same process).
   parse_ms = the load-time parse of the keyword lines (parseKw: NFKC normalize + norm) ; index_ms = first anyKw call, which builds the Aho-Corasick index lazily (buildIdx); second anyKw on the same list builds nothing.
   Usage: node tools/matcher-build-bench.js <git-rev> [keywords=2000] */
const path=require('path'),cp=require('child_process');
const root=path.join(__dirname,'..'),rev=process.argv[2];if(!rev){console.log('rev required');process.exit(1)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const src=cp.execFileSync('git',['show',rev+':app/src/main/assets/injection.js'],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
const a=src.indexOf('function norm(s)'),bIdx=src.indexOf('function anyKw'),b=src.indexOf('}\n',src.indexOf('return false;',bIdx))+2;
const code=src.match(/function arr\(x\)[^\n]*\n/)[0]+src.slice(a,b);
const NK=+(process.argv[3]||2000);
let seed=7;const rnd=()=>(seed=(seed*1664525+1013904223)>>>0)/4294967296;
const rw=()=>{let s='';const l=4+Math.floor(rnd()*8);for(let k=0;k<l;k++)s+='abcdefghijklmnopqrstuvwxyzăâêôơư'[Math.floor(rnd()*32)];return s};
const kws=Array.from({length:NK},(_,i)=>i%4==0?rw()+' '+rw():i%4==1?'='+rw():i%4==2?rw()+' !'+rw():i%4==3?'^'+rw()+'  ':rw());
const mk=()=>{const t0=process.hrtime.bigint();const M=new Function('CFG','return (function(){'+code+'; return {norm:norm,anyKw:anyKw,kws:kws};})()')({keywords:kws,hideChannels:[],showKeywords:[],showChannels:[],showOnChannels:true});const t1=process.hrtime.bigint();M.anyKw(M.norm('first card title of the page'));const t2=process.hrtime.bigint();M.anyKw(M.norm('second card title of the page'));const t3=process.hrtime.bigint();
 return {parse_ms:Number(t1-t0)/1e6,index_ms:Number(t2-t1)/1e6,second_call_ms:Number(t3-t2)/1e6,parsed:M.kws.length}};
const cold=mk();let w=[];for(let i=0;i<20;i++)w.push(mk());w=w.slice(10);
const med=k=>{const s=w.map(x=>x[k]).sort((x,y)=>x-y);return +s[5].toFixed(2)};
console.log(JSON.stringify({tree:sha,kw:NK,parsed:cold.parsed,cold_parse_ms:+cold.parse_ms.toFixed(1),cold_index_ms:+cold.index_ms.toFixed(1),cold_second_call_ms:+cold.second_call_ms.toFixed(3),warm_parse_ms_med:med('parse_ms'),warm_index_ms_med:med('index_ms')}));
