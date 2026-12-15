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
ck('at least 66 DEAD selectors', deadRows.length>=66, deadRows.length);
ck('every DEAD selector has a verdict', deadRows.every(s=>V[s]), deadRows.filter(s=>!V[s]).join(' , '));
const del=Object.entries(V).filter(([s,d])=>d.verdict.indexOf('(a)')===0).map(([s])=>s);
ck('at least 6 selectors are deleted as removed by YouTube', del.length>=6, del.length);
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
console.log(bad?`FAIL selector-dead-verdicts ${bad}`:`PASS selector-dead-verdicts: ${deadRows.length} DEAD selectors all with a verdict, ${del.length} deleted as removed by YouTube (none left in filters.json), the 12 merged-tree selectors covered and kept`);
process.exit(bad?1:0);
