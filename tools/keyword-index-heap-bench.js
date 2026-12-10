/* Heap of the keyword index: injection.js with 2000 lines vs 0 lines (and 200). STAND-IN: V8 heap in jsdom on node, not Chrome, not a phone.
   One configuration per process, gc before every reading. Reads heapUsed after jsdom is built (base), after the script eval, and after the first scan of N cards that forces the index to build.
   The cost of the index is (heap with L lines) - (heap with 0 lines) at the same stage.
   Usage: NODE_PATH=<jsdom> node --expose-gc tools/keyword-index-heap-bench.js <git-rev> <lines> [cards=200] */
const cp=require('child_process'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');const rev=process.argv[2];
if(!rev||!process.argv[3]||!global.gc){console.log('usage: node --expose-gc tools/keyword-index-heap-bench.js <git-rev> <lines> [cards]');process.exit(2)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const get=p=>cp.execFileSync('git',['show',sha+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
const src=get('app/src/main/assets/injection.js'),sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const L=+process.argv[3],NC=+(process.argv[4]||200);
const VI=['hoạt hình','nhạc thiếu nhi','trò chơi','đố vui','phim ngắn','tập thể dục','học tiếng anh','bóng đá','nấu ăn','du lịch'];
const lines=Array.from({length:L},(_,i)=>{const k=i%4;const w='kw'+i+'x'+(i*7919%1000)+' term';return k===0?w:k===1?'='+w:k===2?VI[i%10]+' '+i+' !excl'+i:w+' long phrase with several words '+i});
const mb=()=>{global.gc();global.gc();return process.memoryUsage().heapUsed/1048576};
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
(async()=>{
  const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});const w=dom.window;
  const m0=mb();
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:lines,showKeywords:[],showOnChannels:true})));
  await sleep(100);const m1=mb();
  const c=w.document.getElementById('c');
  c.innerHTML=Array.from({length:NC},(_,i)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>calm piano lofi video '+i+' relaxing study music</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>').join('');
  await sleep(1500);const m2=mb();
  const f=x=>+x.toFixed(2);
  console.log(JSON.stringify({tree:sha,lines:L,cards:NC,heap_mb_base_jsdom:f(m0),heap_mb_after_eval:f(m1),heap_mb_after_first_scan:f(m2),eval_delta_mb:f(m1-m0),scan_delta_mb:f(m2-m1),total_delta_mb:f(m2-m0)}));
  process.exit(0);
})();
