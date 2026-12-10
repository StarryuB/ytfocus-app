import { createRequire } from "node:module"; const require = createRequire(import.meta.url);
const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
let fail=0;
for (const k of ['<!--<script>','<!-- <SCRIPT ','a<!--b<ScRiPt c','</script>','<script>','<!--']) {
  // same transform as Config.toJson after the fix: "<" -> \u003c
  const j=JSON.stringify({keywords:[k]}).replace(/</g,'\\u003c');
  const html='<!doctype html><html><head><script id="ytf-js">var C='+j+';window.ran=JSON.stringify(C.keywords[0]);</script></head><body><p id="x">page</p></body></html>';
  const w=new JSDOM(html,{runScripts:'dangerously'}).window;
  const ok=w.ran===JSON.stringify(k)&&!!w.document.getElementById('x'); if(!ok)fail++;
  console.log(ok?'PASS':'FAIL','script-escape',JSON.stringify(k));
}
console.log('script-escape:',fail?'FAIL':'all pass'); process.exit(fail?1:0);
