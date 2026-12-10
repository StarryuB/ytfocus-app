/* Preset false positives (critic #26): real injection.js matcher on the keyword lists in Presets.kt. [preset, title, expectedHidden] */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), bi=src.indexOf('function anyKw'); const b=src.indexOf('}\n',src.indexOf('return false;',bi))+2;
const code=src.slice(a,b);
const build=k=>new Function('CFG','return (function(){function arr(x){return Array.isArray(x)?x:[];}'+code+'; return {decide:function(t){return anyKw(norm(t));}};})()')({keywords:k,hideChannels:[],showKeywords:[],showChannels:[]});
const pk=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const preset=id=>{const m=pk.match(new RegExp('Preset\\("'+id+'",\\s*(?:true|false),\\s*listOf\\(([\\s\\S]*?)\\)\\)'));return [...m[1].matchAll(/"([^"]*)"/g)].map(x=>x[1])};
const rows=[
["code","Snake game in Python tutorial",1],["code","Monty Python sketch",0],["code","Python snake rescued in Florida",0],["drama","kdrama OST",1],["games","Hades Persephone ending explained",1],["games","Hades Greek mythology explained",0],["study","Minecraft sinh tồn tập 1",0],["study","Khóa học Lập trình Python",1],
["code","Blender scripting tutorial",1],["code","Unreal Engine 5.4 new features",1],["code","How I built an ARG with puzzles",1],["code","UE5 Blueprint tutorial",1],["code","Làm website bằng HTML CSS",1],["code","Bóc phốt KOL lừa đảo",0],["code","phuot ha giang mua lua chin",0],["code","Unreal Engine 5 official trailer",0],
["code","react cua be khi nghe bai hat moi",0],["code","React hooks tutorial",1],["code","Software engineer day in the life",0],["code","Software architecture patterns explained",1],["drama","soc nhiet khi di lam ve",0],["drama","phan ung phu cua thuoc",0],["drama","phan ung cua khan gia khi xem phim",1],
 ['games','Video liên quan hôm nay',0],['games','Tin liên quan đến vụ án',0],['games','Liên Quân Mobile mùa mới',1],['games','Liên Minh Huyền Thoại: meta mới',1],
 ['games','Liên Quân: top tướng mạnh nhất mùa mới',1],['games','Liên quan đến vụ án',0],['games','Lol Wild Rift leo rank',1],
 ['games','Minecraft tập 1',1],['games','Nấu ăn cuối tuần',0],['games','LOL that was funny',0],
 ['drama','Sóc Trăng du lịch',0],['drama','Soccer highlights',0],['drama','Social media tips',0],['drama','Socket programming',0],
 ['drama','SỐC: sự thật vụ việc',1],['drama','Drama alert: couple exposes ex',1],['drama','Creator drama EXPOSED: the full story',1],
 ['drama','Melodramatic piano cover',0],['drama','Melodrama explained: why it works',0],['drama','Melodrama movie review',0],['drama','Reality TV dramas ranked',1],['drama','Drama showbiz tuần này',1],['drama','Du lịch Sóc Trăng 2025',0],['drama','Social media tips for growth',0],['games','Những điều liên quan đến thuế 2025',0],['games','Thuế thu nhập: liên quan đến thuế',0],['drama','K-drama OST playlist',1],['drama','Phim drama Hàn Quốc hay',1],['drama','Chăm sóc da mùa đông',0],['drama','Cham soc me bau',0],['drama','Phản ứng hóa học trong bếp',0],['drama','Phản ứng của mọi người khi xem phim',1],['drama','Sóc nâu ăn hạt dẻ',0],['drama','Gây sốc: sự thật',1],
 ['study','Vật lý trị liệu đau lưng',0],['study','Vật lý lớp 12 chương 1',1],['games','FIFA World Cup 2026 highlights',0],['games','FIFA 24 career mode',1],['code','Review điện thoại Android mới',0],['code','Top 5 Android 17 Features: I Swear It\'s New!',0],['code','The Biggest Android Update Ever',0],['code','Android app development course',1],['drama','The NEW Tesla Roadster: My Honest Reaction',0],['drama','Reaction to the finale',1],['code','Android Studio tutorial',1],['code','Linux for beginners',1],['drama','Gây sốc: bóc phốt',1],
 ['study','Bài giảng toán lớp 9',1],['study','Học viện Cảnh sát',0],['study','Mèo con dễ thương',0],
 ['code','Java coffee beans from Indonesia',0],['code','Minecraft Java Edition survival #java',0],['code','Java tutorial for beginners',1],['code','Java Spring Boot crash course',1],
 ['code','Dart board game night',0],['code','Dart programming language tutorial',1],['code','Flutter and Dart: build an app',1],
 ['code','Python snake rescued in Florida',0],['code','Monty Python best sketches',0],['code','Python tutorial for beginners',1],['code','Lập trình Python cơ bản',1],
 ['games','Walkthrough of my new apartment',0],['games','House walkthrough: 4 bedroom modern home',0],['games','Hotel room walkthrough and tour',0],['games','Elden Ring boss walkthrough',1],['games','Hades II walkthrough part 1',1],['games','Zelda walkthrough part 3',1],
 ['games','Hades and Persephone: Greek mythology explained',0],['games','Hades best build guide',1],['games','Hades gameplay',1],
 ['drama','Exposed wiring danger in old houses',0],['drama','Exposed: the YouTuber who lied to fans',1],['drama','Exposed brick wall renovation',0],
];
let bad=0;
for(const [id,t,e] of rows){const g=build(preset(id)).decide(t)?1:0;if(g!==e){bad++;console.log('FAIL',id,JSON.stringify(t),'expected',e,'got',g);}}
console.log(rows.length+' rows, '+bad+' fail');process.exit(bad?1:0);
