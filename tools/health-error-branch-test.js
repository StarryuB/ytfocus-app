/* When the page's container query throws, the selector-health audit must claim nothing.
   hlCardsEmpty() and hlHasVideoCard() are what the audit asks before it calls a group DEAD: "are the cards
   rendered yet?" and "is there a video card on this page?". Both read document.querySelectorAll(CONT_ALL) inside a
   try. They used to answer the confident way on an error - hlCardsEmpty false ("the cards have text"), hlHasVideoCard
   true ("there is a card") - so on a page that could not be queried at all the audit still believed it had measured
   the page, could call a selector DEAD, and then rewrite TITLE_SEL / CHANNEL_SEL to a fallback. On a page we could
   not query, claim nothing: hlCardsEmpty true, hlHasVideoCard false.
   The two helpers are read out of the real source (the same technique tests/dom-regression/keyword-syntax-vs-real-titles.mjs
   uses), because the branch cannot be reached through the page: the same selector string backs both the helper and
   the group count, so stubbing it in a running page silences the whole audit instead of just the error branch.
   Red on the code before the fix (2 of 4 assertions), green after it.
   Run: node tools/health-error-branch-test.js */
const fs=require('fs'), path=require('path')
const root=path.join(__dirname,'..')
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8')
const a=src.indexOf('  function hlCardsEmpty()')
const b=src.indexOf('  function hlNoBylinePage()')
if(a<0||b<0||b<a){ console.log('FAIL could not slice the two helpers out of injection.js'); process.exit(2) }
const body=src.slice(a,b)+'\nreturn { hlCardsEmpty: hlCardsEmpty, hlHasVideoCard: hlHasVideoCard };'
const build=new Function('CONT_ALL','document',body)

/* a document whose container query throws, the way a broken selector list would */
const throwing={querySelectorAll(){ throw new SyntaxError('broken selector') }}
const okDoc={querySelectorAll(){ return [] }}
const M=build('ytm-video-with-context-renderer', throwing)
const N=build('ytm-video-with-context-renderer', okDoc)

let fail=0
const chk=(m,ok)=>{ console.log((ok?'ok   ':'FAIL ')+m); if(!ok) fail++ }
chk('a query that throws: hlCardsEmpty says "cards may be empty, do not judge" ('+M.hlCardsEmpty()+')', M.hlCardsEmpty()===true)
chk('a query that throws: hlHasVideoCard says "no evidence of a card, do not judge" ('+M.hlHasVideoCard()+')', M.hlHasVideoCard()===false)
chk('a query that works and returns nothing: hlCardsEmpty stays false ('+N.hlCardsEmpty()+')', N.hlCardsEmpty()===false)
chk('a query that works and returns nothing: hlHasVideoCard stays false ('+N.hlHasVideoCard()+')', N.hlHasVideoCard()===false)
console.log('health-error-branch-test '+(fail?fail+' FAILED':'ok'))
process.exit(fail?1:0)
