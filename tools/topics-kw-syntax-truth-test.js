// Keyword box syntax truth (injection.js parseKw/anyOf, real code). Documented (README, topic_syntax_hint): plain=contains, =word, ^starts, " !x" / " !=x" exclusions. Nothing else is promised.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const inj=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=inj.indexOf('function norm(s)'),b=inj.indexOf('function anyKw');
// Use the real matcher and card decision; the only environment here is an ordinary search page.
const load=cfg=>new Function('CFG','location','ownWatch','LIB_RE',
  'function arr(x){return Array.isArray(x)?x:[];}'+inj.slice(a,b)+';return {norm,parseKw,anyOf,cardBlocked};'
)(cfg,{pathname:'/results',search:'?search_query=python'},()=>false,{test:()=>false});
const f=load({});
const hit=(kw,title)=>{const l=(Array.isArray(kw)?kw:[kw]).map(f.parseKw).filter(Boolean);return f.anyOf(l,f.norm(title))};
let bad=0,checks=0;
const check=(g,w,why)=>{checks++;if(g!==w){bad++;console.log('FAIL',why,'want',w,'got',g)}};
const chk=(w,k,t,why)=>check(hit(k,t),w,JSON.stringify(k).slice(0,40)+' vs '+JSON.stringify(t)+(why?' ('+why+')':''));
// documented
chk(true,'minecraft','Best Minecraft tips');chk(true,'=game','a game night');chk(false,'=game','gamer');chk(true,'^top 10','Top 10 songs');chk(false,'^top 10','my top 10');
chk(true,'=game !nba','game night');chk(false,'=game !nba','NBA game');chk(false,'=game !=pro','pro game');chk(true,'=game !=pro','professional game');
// not syntax: treated as literal text (so a title must contain the characters)
chk(false,'"minecraft tips"','minecraft tips');chk(true,'"minecraft tips"','the "minecraft tips" show','quotes are literal chars');
chk(false,'-nba','game night');chk(true,'-nba','a -nba clip','leading minus is literal');
chk(false,'min*craft','minecraft');chk(true,'min*craft','a min*craft x','wildcard literal');
chk(false,'a,b','a');chk(true,'a,b','a,b','comma is literal, not a separator');
chk(false,'a.c','abc');chk(true,'a.c','a.c');chk(false,'a+','aa');chk(true,'a+','a+ b');chk(true,'c++','learn c++ now');chk(true,'(x)','the (x) y');chk(true,'[x]','a [x] b');chk(true,'a?','a? b');chk(false,'.*','anything');chk(true,'.*','a .* b');
chk(false,'\\d','5');
// special strings
chk(false,'   ','anything');chk(false,'=','x');chk(false,'^','x');chk(false,'!x','x');chk(false,'""','x');chk(true,'"','say "hi"','single quote char is literal, unbalanced ok');
chk(true,'  game  ','a game');
// 2000-char keyword: parses and matches itself; never matches shorter text
const long='a'.repeat(2000);chk(true,long,'x'+long+'y');chk(false,long,'a'.repeat(1999));
// duplicates: harmless
chk(true,['game','game','=game'],'game');
// glued bang is plain text
chk(true,'remix!x','a remix!x b');
// Exercise the real cardBlocked on a search page, with Show-only active.
// A card that matches both rules must still be hidden. The controls show
// that the Show-only branch is active and can allow an otherwise clean card.
const policy=load({keywords:['spoiler'],hideChannels:['Bad Channel'],showKeywords:['python']});
const blocked=(title,channel)=>policy.cardBlocked(policy.norm(title),policy.norm(channel),false);
check(blocked('Python intro','Good Channel'),false,'Show-only match stays visible');
check(blocked('Guitar intro','Good Channel'),true,'Show-only non-match is hidden');
check(blocked('Python spoiler','Good Channel'),true,'Hide keyword wins over Show-only match');
check(blocked('Python intro','Bad Channel'),true,'Hide channel wins over Show-only match');
console.log(bad?'FAILED '+bad+'/'+checks:'PASS '+checks);process.exit(bad?1:0);
