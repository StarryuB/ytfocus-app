/* Keyword box with 2000 lines: compile time and match time. STAND-IN, NOT THE JVM: there is no JVM here and no Kotlin was run.
   Part A: a hand port to JS of JsonFilter.kt norm() + Kw constructor + Kw.matches (linear scan over the keywords, as the Kotlin does; it has no index).
           Same steps and regexes, but V8 String.normalize and RegExp, not java.text.Normalizer and kotlin Regex. Ranks and compares, no JVM number.
   Part B: the real injection.js in jsdom with the same 2000 lines: time of the script eval (norm + index build for the page) and a cold / warm sweep of 500 cards.
   Usage: NODE_PATH=<jsdom> node tools/keyword-box-2000-bench.js <git-rev> [lines=2000] [titles=500] [reps=15] */
const fs=require('fs'),path=require('path'),cp=require('child_process');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');const rev=process.argv[2];
if(!rev){console.log('usage: node tools/keyword-box-2000-bench.js <git-rev> [lines] [titles] [reps]');process.exit(2)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const get=p=>cp.execFileSync('git',['show',sha+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
const LINES=+(process.argv[3]||2000),TITLES=+(process.argv[4]||500),REPS=+(process.argv[5]||15);
/* ---- keyword lines: plain, =exact, ^starts, with !exclusions, Vietnamese, long ---- */
const VI=['hoạt hình','nhạc thiếu nhi','trò chơi','đố vui','phim ngắn','tập thể dục','học tiếng anh','bóng đá','nấu ăn','du lịch'];
function line(i){const k=i%8;const w='kw'+i+'x'+(i*7919%1000);
  if(k===0)return w;if(k===1)return '='+w+' word';if(k===2)return '^'+w;if(k===3)return w+' !excl'+i;if(k===4)return '='+VI[i%10]+' '+i;
  if(k===5)return VI[i%10]+' '+i+' !='+'bad'+i;if(k===6)return 'Ｆｕｌｌ Ｗｉｄｔｈ '+i+' ™';return w+' '+'long phrase with several words to match '+i;}
const lines=Array.from({length:LINES},(_,i)=>line(i));
/* ---- part A: port of JsonFilter.kt ---- */
const CF=/\p{Cf}+/gu,LONG=/\p{M}{17,}/gu,MARK_RUN=/(\P{M})(\p{M}+)|^\p{M}+/gu,KEEP=/^(?![\p{Script=Latin}\p{Script=Greek}\p{Script=Cyrillic}])\p{L}$/u;
const cut16=s=>{const a=[...s];return a.slice(0,16).join('')};
function foldMarks(t){return t.replace(MARK_RUN,(m,b,ms)=>{if(b===undefined)return '';if(KEEP.test(b)){return [...ms].length>16?b+cut16(ms):m}return b})}
function norm(s){let t=foldMarks(s.replace(CF,'').replace(/\u2122/g,'').replace(/\u2120/g,'')).normalize('NFKD');t=t.replace(CF,'');t=foldMarks(t).normalize('NFC');
  t=t.replace(/[đĐðÐ]/g,'d');return t.toLowerCase().replace(/\u00DF/g,'ss').replace(/\u03C2/g,'\u03C3').replace(/\u0131/g,'i').replace(/[\u2018\u2019\u201B\u2032]/g,"'").replace(/[\u201C\u201D\u201F]/g,'"').replace(/\s+/gu,' ').trim()}
const EXCL=/(?:^|[\t\n\u000B\f\r \u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000\uFEFF])!/;
const isWordCp=cp=>/[\p{L}\p{N}\p{M}]/u.test(String.fromCodePoint(cp));
function wordHit(text,hay){if(!text)return false;let from=0;for(;;){const at=hay.indexOf(text,from);if(at<0)return false;const end=at+text.length;
  const bef=at>0?hay.codePointAt(at-1-(at>1&&/[\uDC00-\uDFFF]/.test(hay[at-1])?1:0)):-1,aft=end<hay.length?hay.codePointAt(end):-1;
  if((at===0||!isWordCp(bef))&&(end>=hay.length||!isWordCp(aft)))return true;from=at+1}}
function Kw(raw0){const s=raw0.replace(LONG,m=>cut16(m)).replace(/\u2122/g,'').replace(/\u2120/g,'').normalize('NFKC');
  const parts=s.split(EXCL);this.excl=parts.slice(1).map(x=>{x=x.trim();const w=x.startsWith('=');if(w)x=x.slice(1);const t=norm(x);return t?{t,w}:null}).filter(Boolean);
  let r=parts[0].trim();this.mode=r.startsWith('=')?(r=r.slice(1),1):r.startsWith('^')?(r=r.slice(1),2):0;this.phrase=norm(r)}
Kw.prototype.matches=function(t){const hit=this.mode===1?wordHit(this.phrase,t):this.mode===2?t.startsWith(this.phrase):t.includes(this.phrase);
  return hit&&!this.excl.some(e=>e.w?wordHit(e.t,t):t.includes(e.t))};
const ns=()=>Number(process.hrtime.bigint())/1e6;
const pct=(a,p)=>{const s=[...a].sort((x,y)=>x-y);return +s[Math.min(s.length-1,Math.floor(p*s.length))].toFixed(1)};
const titles=Array.from({length:TITLES},(_,i)=>'Calm piano lofi video number '+i+' relaxing study music '+(i%5===0?VI[i%10]:''));
const comp=[],mat=[];let kws;
for(let r=0;r<REPS;r++){let t=ns();kws=lines.map(l=>new Kw(l));comp.push(ns()-t);
  t=ns();const nt=titles.map(norm);let hits=0;for(const x of nt)for(const k of kws)if(k.matches(x)){hits++;break}mat.push(ns()-t);}
console.log(JSON.stringify({part:'A node port of Kotlin (STAND-IN, not JVM)',tree:sha,lines:LINES,titles:TITLES,reps:REPS,
  compile_ms_first:+comp[0].toFixed(1),compile_ms_p50:pct(comp,.5),compile_ms_p95:pct(comp,.95),
  norm_titles_and_linear_match_ms_first:+mat[0].toFixed(1),match_ms_p50:pct(mat,.5),match_ms_p95:pct(mat,.95)}));
/* ---- part B: injection.js in jsdom ---- */
const src=get('app/src/main/assets/injection.js'),sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const card=i=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+titles[i%TITLES]+' '+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
(async()=>{const ev=[],cold=[],warm=[];
  for(let r=0;r<Math.min(REPS,10);r++){
    const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});const w=dom.window;
    const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:lines,showKeywords:[],showOnChannels:true}));
    let t=ns();w.eval(code);ev.push(ns()-t);await new Promise(x=>setTimeout(x,50));
    w.document.getElementById('c').innerHTML=Array.from({length:TITLES},(_,i)=>card(i)).join('');
    t=ns();w.dispatchEvent(new w.Event('yt-page-data-updated'));cold.push(ns()-t);await new Promise(x=>setTimeout(x,30));
    t=ns();w.dispatchEvent(new w.Event('yt-page-data-updated'));warm.push(ns()-t);w.close();}
  console.log(JSON.stringify({part:'B injection.js in jsdom',tree:sha,lines:LINES,cards:TITLES,reps:ev.length,script_eval_ms_first:+ev[0].toFixed(1),script_eval_ms_p50:pct(ev,.5),script_eval_ms_p95:pct(ev,.95),
    sweep_cold_ms_p50:pct(cold,.5),sweep_cold_ms_p95:pct(cold,.95),sweep_warm_ms_p50:pct(warm,.5),sweep_warm_ms_p95:pct(warm,.95)}));process.exit(0)})();
