// Mode interplay (Hide / Show-only topics + global box). Uses the REAL parseKw/anyOf/norm and the real cardBlocked text order (pinned), with a JS port of Topics.compile (SIMULATION of Kotlin: NOT COMPILED, NOT RUN there).
// Answers: several Show-only topics = UNION (a video stays if it matches ANY show line, keyword or channel); Hide of any kind (global box, Hide topic, hide channel) wins over Show-only; a Show-only line with "!x" only narrows what qualifies to stay;
// a mode flip or On/Off re-compiles from the stored list on the next prefs emission (Settings.toConfig), so a flipped topic leaves its old list at once; a disabled topic contributes nothing; no combination lets a Hide match stay.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const inj=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=inj.indexOf('function norm(s)'),b=inj.indexOf('function anyKw');
const f=new Function('CFG','function arr(x){return Array.isArray(x)?x:[];}'+inj.slice(a,b)+';return {norm:norm,parseKw:parseKw,chanKw:chanKw,anyOf:anyOf};')({});
const compile=(global,topics)=>{const on=topics.filter(t=>t.enabled!==false),h=on.filter(t=>!t.show),s=on.filter(t=>t.show);const fl=x=>[].concat(...x);
  return {kw:global.concat(fl(h.map(t=>t.keywords||[]))),hch:fl(h.map(t=>t.channels||[])),skw:fl(s.map(t=>t.keywords||[])),sch:fl(s.map(t=>t.channels||[]))}};
// blocked(): same order as injection.js cardBlocked (non-channel page, no ownWatch)
const blocked=(c,title,chan)=>{const kws=c.kw.map(f.parseKw).filter(Boolean),hch=f.chanKw(c.hch),skw=c.skw.map(f.parseKw).filter(Boolean),sch=f.chanKw(c.sch);const T=f.norm(title),C=f.norm(chan);
  if(f.anyOf(kws,T)||f.anyOf(kws,C)||f.anyOf(hch,C))return true;
  if(skw.length||sch.length){return !(f.anyOf(skw,T)||f.anyOf(skw,C)||f.anyOf(sch,C))}
  return false};
let bad=0;const chk=(w,c,t,ch,why)=>{const g=blocked(c,t,ch);if(g!==w){bad++;console.log('FAIL',why,'want blocked',w,'got',g)}};
const A={name:'A',show:true,keywords:['python'],channels:['TED']},B={name:'B',show:true,keywords:['guitar'],channels:[]},H={name:'H',show:false,keywords:['spoiler'],channels:['BadChan']};
// union of two show topics
let c=compile([],[A,B]);chk(false,c,'python basics','X','A line stays');chk(false,c,'guitar intro','X','B line stays');chk(true,c,'cooking','X','neither -> hidden');chk(false,c,'cooking','TED Talks','A channel stays');
// flip A to Hide: leaves the show set at once, becomes a hide set
c=compile([],[{...A,show:false},B]);chk(true,c,'python basics','X','A now hides python');chk(false,c,'guitar intro','X','B still shows');chk(true,c,'cooking','X','still only B shows');
// flip B too: no show topic left -> nothing is "show-only"
c=compile([],[{...A,show:false},{...B,show:false}]);chk(false,c,'cooking','X','no show-only left: unrelated stays');chk(true,c,'guitar intro','X','B hides guitar');
// Hide beats Show-only
c=compile([],[A,H]);chk(true,c,'python spoiler','X','hide topic wins');chk(true,c,'python','BadChan','hide channel wins');
c=compile(['python'],[B]);chk(true,c,'python guitar','X','plain global keyword wins over show-only');chk(false,c,'guitar','X','global keyword absent: show stays');
c=compile(['=game !nba'],[{name:'S',show:true,keywords:['game'],channels:[]}]);chk(false,c,'NBA game guitar'.replace('guitar',''),'X','global exclusion spares NBA game; show "game" keeps it');chk(true,c,'game night','X','global =game hides, even though show matches');
// show line with exclusion only narrows
c=compile([],[{name:'S',show:true,keywords:['game !nba'],channels:[]}]);chk(false,c,'game night','X','stays');chk(true,c,'nba game','X','excluded from the show set -> hidden');
// disabled topics contribute nothing
c=compile([],[{...A,enabled:false},H]);chk(false,c,'cooking','X','disabled show topic: no show-only');c=compile([],[{...H,enabled:false}]);chk(false,c,'spoiler','X','disabled hide topic hides nothing');
// source pins
const tp=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Topics.kt'),'utf8'),st=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/data/Settings.kt'),'utf8');
const ok=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};
ok(/val on = topics\.filter \{ it\.enabled \}/.test(tp)&&/val show = on\.filter \{ it\.show \}/.test(tp)&&/val hide = on\.filter \{ !it\.show \}/.test(tp),'compile splits enabled topics by mode');
ok(/Topics\.compile\(c\.copy\(keywords = kw, whitelist = wl\), Topics\.fromJson\(p\.str\(TOPICS\)\)\)/.test(st),'config recompiled from stored topics on each prefs emission');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
