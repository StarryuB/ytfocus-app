/* selector-dead-verdicts: every DEAD selector in docs/SELECTOR-AUDIT.md must carry a verdict, and every (a) verdict must be
   gone from filters.json. This is the guard against a list that quietly dies: a selector cannot sit in filters.json with no
   reason, and a "YouTube removed it" verdict cannot claim a deletion that did not happen.
   Regenerate the audit first: `node tools/selector-audit.js . --write`. */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
const md=fs.readFileSync(path.join(root,'docs/SELECTOR-AUDIT.md'),'utf8');
const V=JSON.parse(fs.readFileSync(path.join(root,'tools/selector-dead-verdicts.json'),'utf8'));
const FL=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const deadRows=[...md.matchAll(/^\| [\w.]+ \| `([^`]+)` \| DEAD \(no match in captures\)/gm)].map(m=>m[1]);
ck('the audit has DEAD rows', deadRows.length>0, deadRows.length);
/* 70 -> 66 on 2026-12-14: regenerating docs/SELECTOR-AUDIT.md against the current fixture set (selector-audit . --write)
   turned eight selectors LIVE that the stale doc still called DEAD - ytd-rich-shelf-renderer[is-shorts],
   ytd-guide-section-renderer, #guide-section-title, ytd-ticket-shelf-renderer, .ytp-ce-bottom-left-quad,
   .ytp-ce-bottom-right-quad and the two ytd-guide-entry-renderer:has(...) entries. That is the direction the audit is
   supposed to move (a selector that matches a real capture is not dead); every one of them keeps its verdict below. */
/* exact pin, not a floor: 72 on 2026-12-19, counted by this gate on main 1ff9851. A floor here would let a
   regenerated audit drop DEAD rows (a selector quietly becoming "unmeasured") without the gate noticing. */
ck('exactly 72 DEAD selectors', deadRows.length===72, deadRows.length);
ck('every DEAD selector has a verdict', deadRows.every(s=>V[s]), deadRows.filter(s=>!V[s]).join(' , '));
const del=Object.entries(V).filter(([s,d])=>d.verdict.indexOf('(a)')===0).map(([s])=>s);
/* exact pin too: 6 on 2026-12-19 */
ck('exactly 6 selectors are deleted as removed by YouTube', del.length===6, del.length);
ck('none of the deleted selectors is still in filters.json', del.every(s=>!FL.css.includes(s)&&!Object.values(FL.selectors).filter(Array.isArray).some(a=>a.includes(s))), del.filter(s=>FL.css.includes(s)).join(' , '));
ck('every kept verdict says (b) or (c)', Object.values(V).filter(d=>d.verdict.indexOf('(a)')!==0).every(d=>/^\(b\)|^\(c\)/.test(d.verdict)));
ck('every kept verdict carries a reason', Object.entries(V).filter(([s,d])=>d.verdict.indexOf('(a)')!==0).every(([s,d])=>d.reason&&d.reason.length>30));
/* the 12 selectors the merged tree reports DEAD: each must carry a verdict, and none of them may be deleted, because
   every one of them matches a real committed capture here (ytd-rich-shelf-renderer[is-shorts] and the two guide entries
   are the ones easiest to delete by mistake). */
const MERGED=[".comment-text","#guide-section-title","ytd-guide-section-renderer",".ytp-autonav-endscreen",".ytp-ce-element",".ytp-ce-covering-overlay",".ytp-ce-bottom-left-quad",".ytp-ce-bottom-right-quad","ytd-rich-shelf-renderer[is-shorts]",'ytd-guide-entry-renderer:has(a[title="Shorts"])',"ytd-ticket-shelf-renderer",'ytd-guide-entry-renderer:has(a[title="Subscriptions"])'];
ck('all 12 merged-tree DEAD selectors have a verdict', MERGED.every(s=>V[s]), MERGED.filter(s=>!V[s]).join(' , '));
ck('none of the 12 is deleted', MERGED.every(s=>V[s]&&V[s].verdict.indexOf('(a)')!==0), MERGED.filter(s=>V[s]&&V[s].verdict.indexOf('(a)')===0).join(' , '));
ck('the three dangerous ones are kept with a DO NOT DELETE reason', ["ytd-rich-shelf-renderer[is-shorts]",'ytd-guide-entry-renderer:has(a[title="Shorts"])','ytd-guide-entry-renderer:has(a[title="Subscriptions"])'].every(s=>/DO NOT DELETE/.test(V[s].reason)));
ck('the audit prints a verdict table', md.includes('## Dead selectors: why each one stays or goes'));
ck('the audit has no NO VERDICT row', !md.includes('NO VERDICT'));
/* A LIVE verdict must name a capture that is in the fixture set AND that the selector actually matches there.
   Twice on 2026-12-17 a verdict kept a stale "DEAD because ..." reason after its selector had started matching a
   committed capture; prose alone cannot catch that drift, so the name and the match are both checked. */
const FIXDIRS=[path.join(root,'tests/dom-regression/fixtures'),path.join(root,'tools/fixtures')];
function captureFile(name){ for(const d of FIXDIRS){ const p=path.join(d,name); if(fs.existsSync(p)) return p; } return null; }
function domFor(file){
  const zlib=require('zlib'), {JSDOM}=require('jsdom');
  const html=zlib.gunzipSync(fs.readFileSync(file)).toString('utf8').replace(/<style[\s\S]*?<\/style>/gi,'').replace(/<script[\s\S]*?<\/script>/gi,'');
  return new JSDOM(html).window.document;
}
function liveProblem(sel, entry, resolve){
  if(!entry || entry.status!=='LIVE') return '';
  const m=/^([\w.-]+\.html\.gz)(?::(\d+))?$/.exec(String(entry.capture||'').trim());
  if(!m) return 'LIVE without a "<capture>.html.gz:<n>" name';
  const doc=resolve(m[1]);
  if(!doc) return 'LIVE names a capture that is not in the fixture set: '+m[1];
  let n;
  try { n=doc.querySelectorAll(sel).length; } catch(e){ return 'LIVE selector does not parse: '+sel; }
  if(!n) return 'LIVE but matches 0 nodes in '+m[1];
  if(m[2] && Number(m[2])!==n) return 'LIVE says '+m[1]+':'+m[2]+' but the capture holds '+n;
  return '';
}
const realResolve=f=>{ const p=captureFile(f); return p?domFor(p):null; };
const liveEntries=Object.entries(V).filter(([,d])=>d.status==='LIVE');
ck('the verdict file has LIVE entries to check', liveEntries.length>0, liveEntries.length);
ck('every LIVE verdict is backed by a capture it matches',
   liveEntries.every(([s,d])=>!liveProblem(s,d,realResolve)),
   liveEntries.map(([s,d])=>s+' -> '+liveProblem(s,d,realResolve)).filter(x=>!/-> $/.test(x)).join(' , '));
/* the rule itself must be able to fail: a fabricated LIVE verdict has to be rejected */
const {JSDOM:FakeDom}=require('jsdom');
const fakeDoc=new FakeDom('<html><body><div class="real"></div></body></html>').window.document;
const fakeResolve=f=>f==='fake.html.gz'?fakeDoc:null;
ck('the LIVE rule rejects a capture that is not in the fixture set', !!liveProblem('.real',{status:'LIVE',capture:'nope.html.gz:1'},fakeResolve));
ck('the LIVE rule rejects a LIVE entry with no capture name', !!liveProblem('.real',{status:'LIVE'},fakeResolve));
ck('the LIVE rule rejects a selector that matches nothing', !!liveProblem('.missing',{status:'LIVE',capture:'fake.html.gz:1'},fakeResolve));
ck('the LIVE rule rejects a wrong node count', !!liveProblem('.real',{status:'LIVE',capture:'fake.html.gz:9'},fakeResolve));
ck('the LIVE rule accepts a real match', liveProblem('.real',{status:'LIVE',capture:'fake.html.gz:1'},fakeResolve)==='');
console.log(bad?`FAIL selector-dead-verdicts ${bad}`:`PASS selector-dead-verdicts: ${deadRows.length} DEAD selectors all with a verdict, ${del.length} deleted as removed by YouTube (none left in filters.json), the 12 merged-tree selectors covered and kept`);
process.exit(bad?1:0);
