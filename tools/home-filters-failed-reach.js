// Rejected filter list on Home: can the user reach "Try again"? Model of pickAttention with the tiers read from the source.
// Source model only, no device, Kotlin not run. Usage: node tools/home-filters-failed-reach.js
const fs=require('fs'),p=require('path');const A=p.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui/');
const flat=f=>fs.readFileSync(A+f,'utf8').replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
const ha=flat('HomeAttention.kt'),hs=flat('HomeScreen.kt');const home=hs.slice(hs.indexOf('funHomeScreen('),hs.indexOf('funBlocksPage('));
const en=ha.match(/enumclassAttn\(valtier:Int\)\{([^}]*)\}/)[1];const tier={},order=[];for(const m of en.matchAll(/([A-Z_]+)\((\d)\)/g)){tier[m[1]]=+m[2];order.push(m[1]);}
const pick=(active,max=2)=>{const shown=order.filter(a=>active.has(a)&&tier[a]<3).sort((a,b)=>tier[a]-tier[b]||order.indexOf(a)-order.indexOf(b));return{rows:shown.slice(0,max),more:Math.max(0,shown.length-max)};};
let bad=0;const L=[];const row=(n,ok)=>{L.push((ok?'GREEN ':'RED   ')+n);if(!ok)bad++;};const ok=(n,v)=>{L.push((v?'ok    ':'FAIL  ')+n);if(!v)bad++;};
const homeSetsFilters=/attentionSet\(caState,lockdownOff,notices,bg,isRunning&&proxyHits>0,isRunning&&echHits>0,filtersBad\)/.test(home);
const homeReadsFilters=home.includes('filtersBad=r.filtersBad')&&home.includes('varfiltersBadbyremember{mutableStateOf(HomeReads.last.filtersBad)}');
const homePoll=home.includes('LaunchedEffect(filtersBad){vartries=0while(filtersBad&&tries<FILTERS_POLL_MAX)');
// what Home passes to pickAttention: FILTERS_FAILED only if Home gives attentionSet the flag
const homeActive=(set)=>new Set(set.filter(a=>a!=='FILTERS_FAILED'||homeSetsFilters));
let r=pick(homeActive(['FILTERS_FAILED']));
row('R1  rejected filter list and nothing else: Home shows the row with Try again (rows '+JSON.stringify(r.rows)+', more '+r.more+')',r.rows.length===1&&r.rows[0]==='FILTERS_FAILED'&&homeReadsFilters&&homePoll);
r=pick(homeActive(['CERT_MISSING','LOCKDOWN_OFF','FILTERS_FAILED']));
row('R2  two tier 1 rows and a rejected list: the card keeps both tier 1 rows and the "Status, 1 more" row leads to the list (rows '+JSON.stringify(r.rows)+', more '+r.more+')',r.rows.join()==='CERT_MISSING,LOCKDOWN_OFF'&&r.more===1);
r=pick(homeActive(['NOTIF_OFF','FILTERS_FAILED','PROXY']));
row('R3  tier 2 rows keep declaration order, the list row last of them (rows '+JSON.stringify(r.rows)+', more '+r.more+')',r.rows.join()==='NOTIF_OFF,PROXY'&&r.more===1);
// R4/R5: after Try again the row leaves; focus that was on it moves to the main button, and the existing "filters_updated" text is announced once (Status page rule, no new string)
const hasAnn=home.includes('LaunchedEffect(filtersBad){if(!filtersBad&&retried){retried=false;if(tryHeld)runCatching{startFocus.requestFocus()};tryHeld=false;view.announceForAccessibility(filtersUpdated)}}')&&home.includes('valfiltersUpdated=stringResource(R.string.filters_updated)')&&home.includes('onRetryFilters={retried=true},rowMod=Modifier.onFocusChanged{if(filtersStillBad)tryHeld=it.hasFocus}');
{let held=true,retried=true,bad=false,focus='row',ann=0;if(hasAnn&&!bad&&retried){retried=false;if(held)focus='start';ann++;}
 row('R4  Try again on Home, the list is good again: focus that was on the row goes to the main button (focus: '+focus+')',hasAnn&&focus==='start');
 row('R5  the same moment: "Filter list was updated" (existing text) is announced once (announcements: '+ann+')',hasAnn&&ann===1);}
r=pick(homeActive(['ECH','PAGES_FILTERED','PAGE_SKIPPED']));
ok('tier 3 plain facts still never show or count (rows '+JSON.stringify(r.rows)+')',r.rows.length===0&&r.more===0);
ok('the Status page already lists the row and polls after Try again (unchanged)',hs.includes('LaunchedEffect(filtersBad){vartries=0while(filtersBad&&tries<FILTERS_POLL_MAX)'));
console.log(L.join('\n'));console.log(bad?bad+' RED/FAIL':'ALL GREEN');process.exit(bad?1:0);
