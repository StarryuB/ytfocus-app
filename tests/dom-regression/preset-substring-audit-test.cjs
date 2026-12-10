/* Substring audit of preset code/study/games (docs/vi-proposals.md K4). 57 titles are SYNTHETIC (mine), plus the real 2038-card corpus. node, not a phone. */
const fs=require('fs'),path=require('path');const {build}=require('./vi-keyword-model.cjs');const R=path.join(__dirname,'..','..')+'/';
const L=JSON.parse(fs.readFileSync(R+'filters/filters.json','utf8'));
const P=L.presets.filter(p=>p.id!=='drama');const base=P.flatMap(p=>p.keywords);
// [title, channel, shouldHide]
const T=[
['Học React của Khoa Phạm: hooks cơ bản','Khoa Phạm',1],['React của mình: xây app todo từ đầu','Dev Việt',1],
['Zelda Tears of the Kingdom walkthrough phần 3 codex','Game Hay',1],['Elden Ring walkthrough: decoded boss patterns','Souls Fan',1],
['Android Studio tutorial: build a phone book app','Kotlin Dev',1],['Lập trình Android: gọi điện thoại bằng Intent','Lập Trình Mobile',1],
['Android code review: Kotlin tips','Kotlin Dev',1],['Unreal Engine 5 tutorial: trailer scene sequencer','UE Learn',1],
['Bài toán thực tế: du lịch trong không gian Oxyz lớp 12','Toán Thầy Hùng',1],
['Clean code: address validation example','Code Better',1],['Promoting code reuse in monorepos','Eng Talks',1],
['FIFA 25 Ultimate Team: Best Worldwide Players SBC','FUT Daily',1],['Walkthrough Homeworld 3 mission 1','Strategy Games',1],
['Backrooms game walkthrough part 1','Horror Games',1],['Alan Wake 2 walkthrough Lighthouse chapter','Story Games',1],
['Learn Python in 1 hour','Code Academy',1],['Hades walkthrough tips for beginners','Roguelike Daily',1],
['Vật lý 11 bài 1: dao động điều hòa','Thầy Hùng',1],['Ôn thi THPT quốc gia môn Toán 2026','Luyện Thi',1],
['Vector trong không gian lớp 12','Toán 12',1],['FIFA 25 Ultimate Team packs','FUT Daily',1],['Lập trình C++ cơ bản bài 1','IT Học',1],
['Giải thuật sắp xếp nổi bọt','Học Giải Thuật',1],['Cấu trúc dữ liệu stack và queue','UIT',1],['Genshin Impact Nahida build','Genshin VN',1],
['PUBG Mobile: rank push tips','PUBG VN',1],['Cách học toán bằng bàn tay','Toán Mẹo',1],['Java Spring Boot REST API tutorial','Java Brains',1],
['Introduction to physics lecture 1','MIT',1],['Rust compiler errors explained','Rustacean',1],
['Món Thịt Chưng Tôm Trứng - Món Ăn Ngon','Bếp Nhà',0],['Nấu ăn: món thịt kho tàu','Bếp Nhà',0],['Con thiên nga trắng bơi trên hồ','Thiên Nhiên',0],
['Ca sĩ Sơn Thị Hoa hát live','Âm Nhạc',0],['Phương pháp giáo dục học toàn diện cho bé','Nuôi Dạy Con',0],['Instagram algorithm explained: grow followers','Social Tips',0],
['Algorithmic trading strategy forex','Trader',0],['Vật lý trị liệu phục hồi chức năng','Y Tế',0],['Du lịch không gian Đà Lạt 3 ngày','Đi Đâu Ăn Gì',0],
['Android phone review: Galaxy S25','Tech Review',0],['Python snake care guide for pet owners','Reptile Pets',0],['Morse code for beginners','Ham Radio',0],
['Da Vinci Code film review','Phim Hay',0],['QR code promo discount coupon haul','Deals',0],['Dress code for a wedding guest','Fashion',0],
['Walkthrough: apartment tour in Tokyo','Home Tour',0],['Hotel walkthrough room tour Las Vegas','Travel',0],['Game of Thrones season 1 recap','Phim Series',0],
['NBA game highlights Lakers vs Celtics','Sports',0],['FIFA World Cup 2026 groups explained','Football',0],['Minecraft Java edition survival','Minecraft VN',0],
['Learning English with songs','Học Tiếng Anh',0],['Cooking pasta in 10 minutes','Chef',0],['Lễ hội pháo hoa Đà Nẵng 2026','Tin Tức',0],
['Review iPhone 17 Pro sau 1 tháng','Tinh Tế',0],['Tiktok trend dance challenge','Dance',0],['Hài hước: mẹ chồng nàng dâu','Hài',0]];
const rewrite=(k,mode)=>{let s=k;
  if(mode==='blanket')s=s.replace(/(^|\s)!(?!=)/g,'$1!=');
  if(mode==='targeted')for(const w of ['cua','code','home','house','room','world','dress','promo','phone','review','trailer'])s=s.replace(new RegExp('(\\s)!'+w+'(?=\\s|$)','g'),'$1!='+w);
  if(mode!=='orig')s=s.replace(/^on thi$/,'=on thi').replace(/^hoc toan$/,'=hoc toan');return s};
const f=r=>r[0]+' '+r[1];
const rows=['vi','en'].flatMap(l=>fs.readFileSync(R+'tests/dom-regression/corpus/'+l+'-titles-20261207.tsv','utf8').split('\n').slice(1).filter(Boolean).map(x=>x.split('\t')));
const fc=r=>(r[4]||'')+' '+(r[5]||'');
const res={};console.log('variant'.padEnd(10),'synthetic: should-hide hidden /'+T.filter(t=>t[2]).length,'| should-keep hidden /'+T.filter(t=>!t[2]).length,'| corpus preset hits');
for(const mode of ['orig','targeted','blanket']){const e=build(base.map(k=>rewrite(k,mode)));
 const h=T.filter(t=>t[2]&&e.decide(f(t))).length,fp=T.filter(t=>!t[2]&&e.decide(f(t))).length,ch=rows.filter(r=>e.decide(fc(r)));
 res[mode]={h,fp,ch:ch.length,set:new Set(ch.map(r=>r[3]+r[0])),e};console.log(mode.padEnd(10),String(h).padStart(24),String(fp).padStart(32),String(ch.length).padStart(18))}
for(const mode of ['targeted','blanket']){const o=res.orig.set,n=res[mode].set;
 console.log(mode,'corpus: newly hidden',rows.filter(r=>n.has(r[3]+r[0])&&!o.has(r[3]+r[0])).length,'newly kept',rows.filter(r=>!n.has(r[3]+r[0])&&o.has(r[3]+r[0])).length);
 for(const r of rows.filter(r=>!n.has(r[3]+r[0])&&o.has(r[3]+r[0])).slice(0,5))console.log('   kept now:',r[4].slice(0,70),'|',r[5])}
console.log('synthetic should-hide that ORIG misses:');for(const t of T)if(t[2]&&!res.orig.e.decide(f(t)))console.log('   ',t[0],'->targeted',res.targeted.e.decide(f(t)),'blanket',res.blanket.e.decide(f(t)));
console.log('synthetic should-keep that ORIG hides:');for(const t of T)if(!t[2]&&res.orig.e.decide(f(t)))console.log('   ',t[0],'->targeted',res.targeted.e.decide(f(t)),'blanket',res.blanket.e.decide(f(t)));
console.log('should-hide still missed by targeted:');for(const t of T)if(t[2]&&!res.targeted.e.decide(f(t)))console.log('   ',t[0]);
console.log('per-entry (entry alone, synthetic + corpus), only entries that change under targeted rewrite:');
console.log('preset entry | synth should-hide hit orig->new | synth should-keep hit orig->new | corpus hits orig->new');
for(const p of P)for(const k of p.keywords){const k2=rewrite(k,'targeted');if(k2===k)continue;const a=build([k]),b=build([k2]);
 const c=(e,v)=>T.filter(t=>t[2]===v&&e.decide(f(t))).length,cc=e=>rows.filter(r=>e.decide(fc(r))).length;
 console.log(p.id.padEnd(6),k.slice(0,48).padEnd(48),'|',c(a,1),'->',c(b,1),'|',c(a,0),'->',c(b,0),'|',cc(a),'->',cc(b))}
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};
chk(res.targeted.h>res.orig.h,'targeted must recover some should-hide titles');chk(res.targeted.fp<=res.orig.fp,'targeted must not add false hides');
chk(res.targeted.ch>=res.orig.ch-4,'targeted must lose at most the 4 known false hides (hoc toan x1, on thi x3) on the corpus');console.log(bad?'FAIL':'ok');process.exit(bad?1:0);
