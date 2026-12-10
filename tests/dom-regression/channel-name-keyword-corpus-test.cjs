/* Keywords and presets matched against CHANNEL NAMES (injection.js: a card is hidden when a keyword matches its title OR its channel).
   Measures, on the real corpus (columns title, channel), cards that a preset keyword matches only through the channel name, and pins the current behaviour with hand cases.
   node tests/dom-regression/channel-name-keyword-corpus-test.cjs [list]   Exit 1 when a pinned behaviour or a pinned count changes. */
const fs=require('fs'),path=require('path');
const {build}=require(path.join(__dirname,'vi-keyword-model.cjs'));
const f=JSON.parse(fs.readFileSync(path.join(__dirname,'..','..','filters','filters.json'),'utf8'));
const rd=n=>fs.readFileSync(path.join(__dirname,'corpus',n),'utf8').split('\n').slice(1).filter(Boolean).map(l=>l.split('\t'));
const rows=[...rd('en-titles-20261207.tsv'),...rd('vi-titles-20261207.tsv')];
const seen=new Set(),T=[];for(const r of rows){const k=r[3]||r[4]+'|'+r[5];if(!seen.has(k)){seen.add(k);T.push({t:r[4],c:r[5]||'',lang:r[1]})}}
const chans=[...new Set(T.map(x=>x.c).filter(Boolean))];
let bad=0;const out=[];
console.log('cards',T.length,'distinct channels',chans.length);
const counts={};
for(const p of f.presets){
  let both=0,chOnly=[],tOnly=0;
  const ms=p.keywords.map(k=>[k,build([k])]);
  for(const x of T){
    let tm=null,cm=null;
    for(const [k,M] of ms){ if(!tm&&M.decide(x.t))tm=k; if(!cm&&x.c&&M.decide(x.c))cm=k; if(tm&&cm)break }
    if(tm&&cm)both++; else if(cm)chOnly.push([cm,x.c,x.t]); else if(tm)tOnly++;
  }
  counts[p.id]=chOnly.length;
  const chs=new Set(chOnly.map(a=>a[1]));
  console.log('preset',p.id,'show='+!!p.show,'channel-only matches',chOnly.length,'cards in',chs.size,'channels; title-only',tOnly,'both',both);
  for(const [k,c,t] of chOnly) out.push([p.id,k.split(' !')[0],c,t.slice(0,70)]);
}
const seenc=new Set();console.log('\nchannel-only matches, one line per (preset,keyword,channel):');
for(const o of out){const key=o.slice(0,3).join('|');if(seenc.has(key))continue;seenc.add(key);console.log(o[0].padEnd(6),('['+o[1]+']').padEnd(14),o[2].padEnd(34),'| e.g.',o[3])}
// hand pins: [keywordLine, channel, expected] -- current behaviour, not a wish
const H=[['=games','Games Workshop',true],['games','Games Done Quick',true],['=game','Game Theory',true],['=game','GameSpot',false],['game','GameSpot',true],
 ['vevo','OneRepublicVEVO',true],['=vevo','OneRepublicVEVO',false],['=vevo','VEVO',true],['=vevo','Vevo Music',true],['vevo','ADELE VEVO',true],
 ['=vtv','VTV24',false],['=vtv','VTV Digital',true],['vtv','VTV24',true],['=vtv24','VTV24',true],['=vtv','VTV - Đài Truyền hình Việt Nam',true],['=vtv','Vtv3 Entertainment',false],
 ['=tv','Sky TV',true],['=tv','GMA News TV',true],['=tv','TVBS 新聞',false],['=news','ABC News',true],['=news','NewsNation',false],
 ['=study','Study With Me',true],['=study','StudyTube',false],['=code','Code Bullet',true],['=code','Codecademy',false],['code','Codecademy',true],
 ['=react','React Team',true],['=react','Reaction Time',false],['=reaction','Reaction Time',true],['drama','KBS Drama',true],['drama','Dramatic Parrot',true],['=drama','Dramatic Parrot',false],['=drama','Drama Alert',true],
 ['prank','Prank Patrol',true],['=ai','AI Explained',true],['=ai','Fireship',false],['ai','Fireship',false],['ai','Mai Linh',true],['=ai','Mai Linh',false],
 ['=mixi','MixiGaming',false],['mixi','MixiGaming',true],['=đen','Đen Vâu',true],['=den','Đen',true],['=den','Dentist Chat',false],['=độ mixi','Độ Mixi',true],['=sơn tùng m-tp','Sơn Tùng M-TP Official',true],['=sơn tùng','Sơn Tùng M-TP Official',true],['=sơn tùng m-tp','SƠN TÙNG M-TP Official',true],
 ['=ß','Straße',false],['=bbc','BBC News',true],['=bbc','BBC',true],['=bbc','bbc.com',true],['=cnn','CNN',true],['=nba','NBA',true],['=nba','NBA on ESPN',true],['=espn','ESPN FC',true]];
for(const [k,c,e] of H){const M=build([k]);const g=M.kws[0]?M.decide(c):false;if(g!==e){bad++;console.log('PIN BROKEN ['+k+'] channel "'+c+'" expected '+e+' got '+g)}}
// forced whole word for channel LISTS (hideChannels): chanKw prefixes '=' so "vtv" as a channel entry does not hit VTV24
const src=fs.readFileSync(path.join(__dirname,'..','..','app/src/main/assets/injection.js'),'utf8');
console.log('hand pins',H.length,'broken',bad);
const exp=JSON.parse(fs.readFileSync(path.join(__dirname,'channel-name-keyword-corpus-pins.json'),'utf8'));
for(const id in exp) if(counts[id]!==exp[id]){bad++;console.log('COUNT CHANGED preset',id,'pinned',exp[id],'now',counts[id])}
console.log('counts',JSON.stringify(counts));
process.exit(bad?1:0);
