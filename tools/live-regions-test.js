// a11y-live-regions: (1) the Status page start-error line is a polite live region like the same line on Home; (2) rows whose text is a counter or a clock ("N more", "N min ago") are not live regions on the Status page: the page re-reads them every 5 s and TalkBack would speak every increment.
const fs=require('fs'),path=require('path');const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const hs=rd('HomeScreen.kt'),ha=rd('HomeAttention.kt');
const sp=hs.slice(hs.indexOf('fun StatusPage('));
const spEnd=sp.indexOf('/** One row of the Home Attention card');
const page=sp.slice(0,spEnd>0?spEnd:undefined);
ck('Home start-error line is polite (kept)',/startError\?\.let \{ Label\([^\n]*liveRegion = LiveRegionMode\.Polite/.test(hs));
ck('Status start-error line is polite',/statusError\?\.let \{ Label\([^\n]*liveRegion = LiveRegionMode\.Polite/.test(page));
ck('a pure counter predicate exists',/internal fun attnIsCounter\(a: Attn\): Boolean/.test(ha));
const fnm=ha.match(/internal fun attnIsCounter\(a: Attn\): Boolean[^\n]*/);
const body=fnm?fnm[0]:'';
for(const k of ['ECH','PAGES_FILTERED','PAGE_SKIPPED','DOH_BLOCKED','JSON_SKIPPED'])ck('counter row '+k,new RegExp('Attn\\.'+k+'\\b').test(body));
ck('state row FILTERS_FAILED stays live',fnm!==null&&!/FILTERS_FAILED/.test(body));
ck('Status page rows are quiet when they are counters',/AttentionLive\(quiet = attnIsCounter\(a\)\)/.test(page));
ck('Home card keeps its own quiet rule (cert rows)',/AttentionLive\(quiet = statusLine == StatusLine\.NEEDS_CERT/.test(hs));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
