/* Shadow DOM audit pin (read-only fixtures + injection.js). Usage: NODE_PATH=<jsdom> node tools/shadow-dom-audit-test.js
   1. No rendered mobile fixture carries a shadow-root marker (declarative <template shadowroot*>, attachShadow, shadow-root text).
   2. In every rendered mobile fixture (fixtures/*.html[.gz], app/src/test/resources) EVERY card container has a title selector hit in the LIGHT DOM (text reachable by querySelector, which is how scanCard reads it).
   3. Known limit, pinned: injection.js does not look inside shadow roots. A card whose content lives in an OPEN shadow root is NOT judged (stays visible). If shadow support is ever added this check must flip on purpose.
   NOT evidence: a serialized capture (outerHTML) never contains shadow content, so 1+2 prove "titles are in light DOM where cards exist", not "no host has a shadow root". wire/* files are un-hydrated network bodies (0 rendered cards) and are not DOM evidence. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');const S=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;const sel=JSON.stringify(S);
const CONT=S.containers.join(','),TS=S.title.join(',');let bad=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)bad++};
const dirs=[path.join(root,'tests/dom-regression/fixtures'),path.join(root,'app/src/test/resources')];let nf=0,ncards=0;
for(const dir of dirs)for(const f of fs.readdirSync(dir)){if(!/\.html(\.gz)?$/.test(f))continue;let h=fs.readFileSync(path.join(dir,f));if(f.endsWith('.gz'))h=zlib.gunzipSync(h);const t=h.toString('utf8');
 const sh=(t.match(/<template[^>]*shadowroot/gi)||[]).length+(t.match(/attachShadow|shadow-root/g)||[]).length;
 const d=new JSDOM(t).window.document;const cards=[...d.querySelectorAll(CONT)];const miss=cards.filter(c=>!c.querySelector(TS)).length;nf++;ncards+=cards.length;
 ok(sh===0&&miss===0,f+': shadow markers '+sh+', cards '+cards.length+', cards without light-DOM title '+miss)}
const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const w8=ms=>new Promise(r=>setTimeout(r,ms));
(async()=>{const dom=new JSDOM('<!doctype html><body><div id="h"></div><div id="l"><ytm-video-with-context-renderer><h3>skibidi light</h3></ytm-video-with-context-renderer></div></body>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
 const w=dom.window,d=w.document;const sr=d.getElementById('h').attachShadow({mode:'open'});sr.innerHTML='<ytm-video-with-context-renderer><h3>skibidi shadow</h3></ytm-video-with-context-renderer>';
 w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi'],showKeywords:[],showOnChannels:true})));await w8(600);
 const lh=d.querySelector('#l ytm-video-with-context-renderer').classList.contains('ytf-keyword-hidden'),sh=sr.querySelector('ytm-video-with-context-renderer').classList.contains('ytf-keyword-hidden');
 ok(lh===true&&sh===false,'known limit: light-DOM card hidden='+lh+' (want true); card inside an open shadow root hidden='+sh+' (pinned: false, NOT judged)');
 console.log('files '+nf+', cards '+ncards+(bad?' FAIL '+bad:' PASS shadow-dom-audit'));process.exit(bad?1:0)})();
