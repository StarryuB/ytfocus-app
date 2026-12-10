/* Every "!" exclusion of the code/games/drama/study presets has a row: the keyword hits okTitle, and each excluded title (carrying one exclusion token) does NOT hit.
   Coverage check: every exclusion token of the list in filters.json must appear in some excluded title. */
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'),bi=src.indexOf('function anyKw');const b=src.indexOf('}\n',src.indexOf('return false;',bi))+2;
const mk=k=>new Function('CFG','return (function(){function arr(x){return Array.isArray(x)?x:[];}'+src.slice(a,b)+';var N=norm;return {hit:function(t){return anyKw(norm(t));},norm:norm};})()')({keywords:k,hideChannels:[],showKeywords:[],showChannels:[]});
const F=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const T=[
['code','=coding','Coding for kids',['Morse coding practice']],
['code','=react','React JS tutorial',['Tom Holland React Viral Video','Foreigners React to a movie','Brits React to anthem','Indians React to songs','International students react','Does CuSO4 react with NaCl chemistry','Funny react compilation','Reaction and react video','Passersby react to a fish','React challenge trend','React cua be khi nghe nhac','React cua be khi nghe nhac']],
['code','=dart','Dart tutorial',['Dart board night','Dart boards review']],
['code','=code','Code review tips',['Code of conduct training','Dress code for a job interview','Promo code SAVE20','Discount code for shoes','Coupon code hack','QR code scanner','Morse code basics','The Da Vinci Code explained','Genetic code and DNA','DNA code of life','IELTS Speaking CHEAT CODE']],
['code','python','Python tutorial for beginners',['Monty Python best sketches','Green anaconda vs python','Python reptile care guide','Python rescued in Florida','Python snake care sheet','Ball python morph guide']],
['code','=java','Java tutorial',['Java minecraft mods','Java Edition survival','Java coffee beans','Java island trip']],
['code','algorithm','Sorting algorithm tutorial',['YouTube algorithm explained','Instagram algorithm tips','TikTok algorithm 2026']],
['code','algorithms','Graph algorithms course',['YouTube algorithms explained','Instagram algorithms tips','TikTok algorithms 2026']],
['code','software','Software architecture patterns',['Software engineer life','Software dev vlog']],
['code','=unity','Unity C# tutorial',['Unity official trailer']],
['code','=unreal','Unreal C++ tutorial',['Unreal official trailer','Unreal Tournament classic']],
['code','unreal engine','Unreal Engine 5.4 new features',['Unreal Engine 5 trailer']],
['code','android','Android Kotlin course',['Android phone comparison','Android dien thoai moi','Android review 2026','Top 5 Android 17 Features: I Swear It\'s New!','The Biggest Android Update Ever']],
['games','=game','Game night with friends',['NBA game highlights','NFL game recap','Game show finale','Game of thrones recap','Game dev vlog','Game devlog 5','Game engine from scratch','Game Unity 2D','Game Unreal 5','Game Godot basics','Game code walkthrough in C#','Game coding for kids','Game programming patterns','Lam game 2D','Game jam weekend','Game tutorial basics','How I coded a game','Python game basics','Lap trinh game co ban']],
['games','gameplay','Minecraft gameplay',['Gameplay ability system in C++','Gameplay programming talk','Gameplay code review','Gameplay coding stream','Gameplay tutorial for Unreal']],
['games','roblox','Roblox obby',['Roblox Studio basics','Roblox scripting guide','Roblox Lua intro']],
['games','^lien quan','Liên Quân Mobile rank',['Lien quan den vu an','Lien quan toi vu an']],
['games','walkthrough','Elden Ring walkthrough',['Apartment walkthrough','House walkthrough','Home walkthrough','Room walkthrough','Tour walkthrough of villa','Hotel walkthrough','Source code walkthrough of the kernel']],
['games','hades','Hades best build',['Hades Greek mythology explained']],
['games','=fifa','FIFA 24 career mode',['FIFA World Cup 2026','FIFA Cup final','FIFA WC qualifiers']],
['drama','=reaction','Reaction to the finale',['Reaction time test','The NEW Tesla Roadster: My Honest Reaction']],
['drama','=reacting','Reacting to my old videos',['Reacting time test']],
['drama','=soc','SỐC: sự thật vụ việc',['Sóc Trăng du lịch','Sóc chăm ăn','Sóc nấu cơm','Sóc bay trên cây','Sóc nhiệt độ','Sóc nặng bao nhiêu']],
['drama','=exposed','Exposed: the YouTuber who lied',['Exposed brick wall','Exposed wiring danger']],
['study','=hoc','Học toán lớp 9',['Học viện Cảnh sát','Học Đường phố ngoài trời','Vlog đi học ngày đầu năm','Giờ ra chơi hài hước của học sinh']],
['study','vat li','Vật lí 11 bài 5',['Vật lí trị liệu sau mổ']],
['study','vat ly','Vật lý lớp 12 chương 1',['Vật lý trị liệu đau lưng']],
['study','=course','Calculus full course',['Of course I love pasta']],
['study','=hoa hoc','Hóa học 11 bài 2',['Hóa học phụ gia trong bếp']],
['study','khong gian','Hình học không gian lớp 11',['Không gian du lịch Đà Lạt','Không gian vui chơi']],
];
let bad=0,n=0;const seen={};
for(const [id,base,ok,ex] of T){
  const list=F.presets.find(p=>p.id===id).keywords; const kws=list.filter(k=>k.replace(/^[\^=]/,'').startsWith(base.replace(/^[\^=]/,''))&&(k[0]===base[0]||!/^[\^=]/.test(base)));
  const kw=kws.find(k=>k.split(' !')[0]===base||k.split(' !')[0].replace(/^=/,'')===base.replace(/^=/,'')); if(!kw){console.log('NOKW',id,base);bad++;continue;}
  const m=mk([kw]);n++; if(!m.hit(ok)){console.log('FAIL hit',id,kw,'|',ok);bad++;}
  const toks=kw.split(' !').slice(1);
  for(const t of ex){n++;if(m.hit(t)){console.log('FAIL excl',id,kw,'|',t);bad++;}}
  for(const tk of toks){const w=m.norm(tk.replace(/^!?=?/,'')); n++; if(!ex.some(t=>(' '+m.norm(t)+' ').includes(w))){console.log('UNCOVERED token',id,kw,'|',tk);bad++;}}
}
// every keyword with "!" in these presets must be in the table
for(const id of ['code','games','drama','study'])for(const k of F.presets.find(p=>p.id===id).keywords)if(k.includes(' !')&&!T.some(([i,b])=>i===id&&k.split(' !')[0].replace(/^=/,'')===b.replace(/^=/,''))){console.log('NOROW',id,k);bad++;}
console.log(n+' checks, '+bad+' fail');process.exit(bad?1:0);
