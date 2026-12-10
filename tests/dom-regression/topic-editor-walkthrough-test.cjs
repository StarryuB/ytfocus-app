/* Topic editor walkthrough: five Vietnamese topics a user would type, compiled like Topics.compile (hide topics -> keywords/hideChannels, show topics -> showKeywords/showChannels) and run through
   the REAL cardBlocked/anyOf/norm code of injection.js on the real vi titles+channels. Reports per-topic counts, overlaps, who wins, and pins the behaviour README.md states.
   node tests/dom-regression/topic-editor-walkthrough-test.cjs [-v]   Exit 1 when a pinned number or a documented claim fails. */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), bIdx=src.indexOf('function anyKw'); const b=src.indexOf('}\n',src.indexOf('return false;',bIdx))+2;
const code=src.match(/function arr\(x\)[^\n]*\n/)[0]+src.slice(a,b);
function engine(cfg,pathname){return new Function('CFG','location','ownWatch','LIB_RE','return (function(){'+code+'; return {blocked:function(t,c,n){return cardBlocked(norm(t),norm(c),n)},kws:kws};})()')(cfg,{pathname:pathname||'/',search:''},()=>false,/^\/(feed\/(library|history|playlists|you)|playlist)(?:[\/?#]|$)/)}
function compile(topics,extra){const on=topics.filter(t=>t.enabled!==false),hide=on.filter(t=>!t.show),show=on.filter(t=>t.show);
  const uniq=l=>[...new Set(l)];
  return Object.assign({keywords:uniq(hide.flatMap(t=>t.keywords)),hideChannels:uniq(hide.flatMap(t=>t.channels||[])),showKeywords:uniq(show.flatMap(t=>t.keywords)),showChannels:uniq(show.flatMap(t=>t.channels||[]))},extra||{})}
const rows=fs.readFileSync(path.join(__dirname,'corpus','vi-titles-20261207.tsv'),'utf8').split('\n').slice(1).filter(Boolean).map(l=>l.split('\t'));
const seen=new Set(),T=[];for(const r of rows){if(!seen.has(r[3])){seen.add(r[3]);T.push({t:r[4],c:r[5]||''})}}
const TOP={hoc:{name:'học',keywords:['học','bài giảng','ôn thi','=toán','lớp 12','ielts','đại học'],channels:[]},
 game:{name:'game',keywords:['game','liên quân','pubg','free fire','minecraft','gameplay'],channels:['Garena Liên Quân Mobile']},
 nhac:{name:'nhạc',keywords:['nhạc','mv','official','lofi','remix','bolero','beat'],channels:['Sơn Tùng M-TP Official','VEVO']},
 tin:{name:'tin tức',keywords:['tin tức','thời sự','bản tin','tin nóng','tin mới'],channels:['VTV','VTV24','THVL']},
 nau:{name:'nấu ăn',keywords:['nấu ăn','món ngon','công thức','cách nấu','phở','bánh'],channels:[]}};
const ids=Object.keys(TOP);
const R={alone:{}};let bad=0;const pin=(n,got,exp)=>{if(got!==exp){bad++;console.log('PIN BROKEN',n,'expected',exp,'got',got)}};
// per topic alone, as Hide and as Show-only (cards that are blocked / kept)
const alone={};console.log('cards',T.length,'\n\nper topic alone: Hide removes N cards; Show-only keeps N cards');
for(const id of ids){
  const h=engine(compile([Object.assign({show:false},TOP[id])]));const s=engine(compile([Object.assign({show:true},TOP[id])]));
  const hit=T.filter(x=>h.blocked(x.t,x.c,false)).length; const kept=T.filter(x=>!s.blocked(x.t,x.c,false)).length;
  const viaCh=T.filter(x=>!h.blocked(x.t,'',false)&&h.blocked(x.t,x.c,false)).length;
  alone[id]={hit,kept,viaCh};R.alone[id]={hit,kept};console.log(TOP[id].name.padEnd(9),'hide',String(hit).padStart(4),'(via channel only '+viaCh+')  show-only keeps',String(kept).padStart(4));
}
// overlap matrix on titles+channels (a card matches a topic when it would be hidden by it)
const match={};for(const id of ids){const h=engine(compile([Object.assign({show:false},TOP[id])]));match[id]=T.map(x=>h.blocked(x.t,x.c,false))}
console.log('\noverlap (cards matching both):');console.log(' '.repeat(10)+ids.map(i=>TOP[i].name.padStart(9)).join(''));
const ov={};for(const i of ids){let line=TOP[i].name.padEnd(10);for(const j of ids){const n=T.filter((x,k)=>match[i][k]&&match[j][k]).length;ov[i+'|'+j]=n;line+=String(n).padStart(9)}console.log(line)}
// scenario A: learn/music/cook = Show-only, game/news = Hide
function scenario(name,modes,expect){
  const tp=ids.map(id=>Object.assign({},TOP[id],{show:modes[id]}));const E=engine(compile(tp));
  const blocked=T.map(x=>E.blocked(x.t,x.c,false));const vis=blocked.filter(v=>!v).length;
  // who blocked: hidden by a hide topic, or hidden for matching no show topic
  const hideOnly=engine(compile(tp.filter(t=>!t.show)));const hid=T.map(x=>hideOnly.blocked(x.t,x.c,false));
  const showE=engine(compile(tp.filter(t=>t.show)));const showKeeps=T.map(x=>!showE.blocked(x.t,x.c,false));
  const nHide=hid.filter(Boolean).length, showNo=T.filter((x,k)=>!hid[k]&&!showKeeps[k]).length;
  const both=T.filter((x,k)=>hid[k]&&showKeeps[k]&&tp.some(t=>t.show));
  console.log('\nscenario',name,'visible',vis,'of',T.length,'| hidden by a Hide topic',nHide,'| hidden for matching no Show-only topic',showNo,'| matched a Show topic AND a Hide topic (Hide wins)',both.length);
  if(process.argv.includes('-v'))for(const x of both.slice(0,8))console.log('   both:',x.t.slice(0,80),'|',x.c);
  pin('scenario '+name+' visible',vis,expect.vis);pin('scenario '+name+' hide-and-show conflicts',both.length,expect.both);
  for(let k=0;k<T.length;k++) if(hid[k]&&showKeeps[k]&&tp.some(t=>t.show)&&!blocked[k]){bad++;console.log('HIDE DID NOT WIN',T[k].t)}
  R[name[0]]={vis,both:both.length};
  return {vis,both};
}
const modes=(h,s)=>Object.fromEntries(ids.map(i=>[i,s.includes(i)]));
const S=JSON.parse(fs.readFileSync(path.join(__dirname,'topic-editor-walkthrough-pins.json'),'utf8'));
scenario('A show:hoc,nhac,nau hide:game,tin',modes([],['hoc','nhac','nau']),S.A);
scenario('B all hide',modes(ids,[]),S.B);
scenario('C all show-only',modes([],ids),S.C);
scenario('D show:hoc, hide:the other four',modes([],['hoc']),S.D);
for(const id of ids){pin('alone hide '+id,alone[id].hit,S.alone[id].hit);pin('alone show keeps '+id,alone[id].kept,S.alone[id].kept)}
{const e=engine(compile([{show:false,keywords:['phở'],channels:[]}]));pin('keyword phở hits (accent-insensitive: also phốt, phone, photo)',T.filter(x=>e.blocked(x.t,x.c,false)).length,131);const w=engine(compile([{show:false,keywords:['=phở'],channels:[]}]));pin('keyword =phở hits',T.filter(x=>w.blocked(x.t,x.c,false)).length,61)}
// documented claims (README.md Topics)
const t1=engine(compile([{show:true,keywords:[],channels:['TED']}]));
const claim=(n,ok)=>{if(!ok){bad++;console.log('README CLAIM FAILS:',n)}};
claim('channel "TED" also matches "TED-Ed" and "TED Talks"',!t1.blocked('x','TED-Ed',false)&&!t1.blocked('x','TED Talks',false)&&!t1.blocked('x','TED',false));
claim('channel "TED" does not match "TEDx Talks" or "Ted" typo-free whole word "Wanted"',t1.blocked('x','TEDx Talks',false)&&t1.blocked('x','Wanted',false));
const mix=engine(compile([{show:true,keywords:['học'],channels:[]},{show:false,keywords:['game'],channels:[]}]));
claim('Hide wins over Show only',mix.blocked('học làm game','c',false)===true&&mix.blocked('học toán','c',false)===false);
claim('a video stays only if it matches a Show-only topic',mix.blocked('nấu ăn','c',false)===true);
const onCh=engine(compile([{show:true,keywords:['học'],channels:[]}]),'/@abc'); claim('Show-only skipped on channel pages',onCh.blocked('nấu ăn','c',false)===false);
const onChOn=engine(compile([{show:true,keywords:['học'],channels:[]}],{showOnChannels:true}),'/@abc'); claim('Show-only applies on channel pages when the toggle is on',onChOn.blocked('nấu ăn','c',false)===true);
const lib=engine(compile([{show:true,keywords:['học'],channels:[]}]),'/feed/history'); claim('Show-only skipped on History',lib.blocked('nấu ăn','c',false)===false);
const hideCh=engine(compile([{show:false,keywords:[],channels:['VTV']}]),'/@abc'); claim('Hide still applies on channel pages',hideCh.blocked('x','VTV',false)===true);
if(process.env.PIN_GEN)console.log('PINS '+JSON.stringify(R));
// per keyword breakdown (each topic alone, Hide): which keywords carry the topic
for(const id of ids){const rowsK=TOP[id].keywords.map(k=>{const e=engine(compile([{show:false,keywords:[k],channels:[]}]));return k+':'+T.filter(x=>e.blocked(x.t,x.c,false)).length});const eC=TOP[id].channels.map(c=>{const e=engine(compile([{show:false,keywords:[],channels:[c]}]));return '['+c+']:'+T.filter(x=>e.blocked(x.t,x.c,false)).length});console.log(TOP[id].name.padEnd(9),rowsK.concat(eC).join('  '))}
console.log('\nproblems',bad);process.exit(bad?1:0);
