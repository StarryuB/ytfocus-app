/* jsdom: Vietnamese keyword matching. Rows: [keyword line, title, expectHidden, category]. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
const R=[];const add=(c,rows)=>rows.forEach(r=>R.push([...r,c]));
add('accent: unaccented kw vs accented title',[
 ['nhac','Nhạc trẻ hay nhất 2026',1],['nhac tre','NHẠC TRẺ REMIX',1],['lap trinh','Học lập trình Python từ đầu',1],
 ['hoc','Học tiếng Anh mỗi ngày',1],['truyen','Truyện ma đêm khuya',1],['bong da','Bóng đá hôm nay: Việt Nam thắng',1],
 ['tieng viet','Cách dạy con tiếng Việt',1],['do choi','Đồ chơi trẻ em',1],['duong','Đường lên đỉnh Olympia',1],
 ['phim','Phim Hàn Quốc hay nhất',1],['am nhac','Âm nhạc thế giới',1],['gai xinh','Gái xinh review',1],['dien thoai','Điện thoại mới',1]]);
/* The owner's rule (2026-12-17, "khớp đúng dấu"): a keyword that carries an accent is compared exactly, so an accented
   keyword does NOT match an unaccented title, while the same word with the same accents matches in any case or Unicode form. */
add('accent: accented kw vs unaccented title (no match)',[
 ['nhạc','nhac tre remix',0],['lập trình','hoc lap trinh co ban',0],['đồ chơi','do choi tre em',0],['điện thoại','dien thoai moi',0],
 ['bóng đá','bong da hom nay',0],['tiếng việt','day con tieng viet',0],['âm nhạc','am nhac the gioi',0],['truyện','truyen ma dem khuya',0]]);
add('accent: accented kw vs the same accents',[
 ['nhạc','Nhạc trẻ remix',1],['lập trình','Học lập trình cơ bản',1],['đồ chơi','Đồ chơi trẻ em',1],['điện thoại','Điện thoại mới',1],
 ['bóng đá','Bóng đá hôm nay',1],['tiếng việt','Dạy con tiếng Việt',1],['âm nhạc','Âm nhạc thế giới',1],['truyện','Truyện ma đêm khuya',1],
 ['nhạc','NHẠC TRẺ',1],['nhạc','Nhạc'.normalize('NFD')+' trẻ',1],['lập trình','LẬP TRÌNH'.normalize('NFD'),1]]);
add('case: upper/lower/mixed incl Đ',[
 ['nhạc','NHẠC TRẺ',1],['NHẠC','nhạc trẻ',1],['Đồ Họa','ĐỒ HỌA 3D',1],['đồ họa','đo hoa 3d',0],['do hoa','ĐỒ HỌA',1],
 ['đ','Đ',1],['ĐẠI HỌC','đại học bách khoa',1],['Việt Nam','VIỆT NAM VÔ ĐỊCH',1]]);
add('unicode form: NFC vs NFD (decomposed from Mac/phone keyboards)',[
 ['nhạc','Nhạc'.normalize('NFD')+' trẻ',1],['nhạc'.normalize('NFD'),'Nhạc trẻ',1],['đồ họa'.normalize('NFD'),'ĐỒ HỌA',1],
 ['Việt','Vie\u0323\u0302t Nam',1]]);
add('unicode form: NFD/mixed forms in every mode (Telex, VNI, Gboard, Mac)',[
 ['=tiếng'.normalize('NFD'),'Dạy con tiếng Việt',1],['=tiếng','Dạy con tie\u0302\u0301ng Việt',1],['^tiếng'.normalize('NFD'),'Tiếng Việt hay',1],
 ['^tiếng'.normalize('NFD'),'Học tiếng Việt',0],['nhạc !quảng cáo'.normalize('NFD'),'Nhạc quảng cáo',0],['nhạc !=quảng cáo'.normalize('NFD'),'Nhạc quảng cáo',0],
 ['nhạc !quảng cáo'.normalize('NFD'),'Nhạc hay',1],['ướt','Mưa ươ\u0301t'.normalize('NFD'),1],['ươ\u0301t','Mưa ướt áo',1],
 ['Đ'.normalize('NFD'),'Đại học',1],['đại học','D\u0323ai hoc'.normalize('NFD'),0],['đại học','ĐẠI HỌC'.normalize('NFD'),1],['=thơ nguyễn'.normalize('NFD'),'THƠ NGUYỄN',1]]);
add('compound words / multi-word keyword',[
 ['hoc tieng anh','Học Tiếng Anh giao tiếp',1],['hoc tieng anh','Học tiếng Nhật',0],['tieng anh','Tiếng Anh lớp 5',1],
 ['nhac tre','Nhạc không lời',0],['nhac tre','Trẻ em hát nhạc',0],['nhac   tre','Nhạc  trẻ',1],['nhac tre','nhạc\u00a0trẻ',1],
 ['lap trinh vien','Lập trình viên làm gì',1],['lap trinh vien','Lập trình web',0],['con trai','Con trai tôi đi học',1],['con trai','Con gái tôi',0]]);
add('word boundary: plain kw is substring BY DESIGN',[
 ['remix','Premix cà phê',1],['remix','Remix lofi',1],['game','Gamer life',1],['nhac','Nhacc',1]]);
add('word boundary: =kw exact word',[
 ['=remix','Premix cà phê',0],['=remix','Remix lofi 2026',1],['=remix','Nhạc remix hay',1],['=remix','remixes only',0],['=remix','(Remix)',1],
 ['=nhac','Nhạc trẻ',1],['=nhac','Nhạc',1],['=nhac','Nhạcc',0],['=nhac','Âm nhạc',1],['=nhac','nhac-remix',1],
 ['=do','Đồ chơi',1],['=do','Đồ họa',1],['=do','Đồng hồ',0],['=do','Độc lạ',0],['=dien','Điện thoại',1],['=dien','Điện ảnh',1],['=dien','Điển hình',1],
 ['=ma','Ma ám',1],['=ma','Mạnh mẽ',0],['=ma','Phim ma 2026',1]]);
add('exclusions',[
 ['=game !=nba','NBA game highlights',0],['=game !=nba','Game hay nhất',1],['nhac !remix','Nhạc remix',0],['nhac !remix','Nhạc vàng',1],
 ['nhac !=remix','Nhạc premix',1],['nhac !=remix','Nhạc Remix',0],['phim !hoat hinh','Phim hoạt hình',0],['phim !hoat hinh','Phim hành động',1]]);
/* The other half of the same rule: an accented keyword is exact, so another tone is another word; an unaccented keyword
   still matches every tone, because that is how the user types. */
add('tone: accented kw is exact, unaccented kw matches every tone',[
 ['má','Ma ám',0],['mà','Mạ vàng',0],['ma','Mả tổ',1],['tay','Tây Ban Nha',1],['tây','Tay nghề cao',0],['đi','di chuyển',0],
 ['má','MÁ',1],['má','má',1],['ma','má',1],['đi','Đi học',1],['đi','đi học',1],['đi','ĐÍ',0]]);
const KNOWN=new Set([]);
(async()=>{let bad=0,n=0;const cat={};
for(const [kw,t,exp,c] of R){
 const dom=new JSDOM('<body><ytd-video-renderer id="c"><a id="video-title"></a></ytd-video-renderer></body>',{url:'https://www.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
 dom.window.document.querySelector('#video-title').textContent=t;
 dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[kw],showKeywords:[],showOnChannels:true})));
 await new Promise(r=>setTimeout(r,200));
 const h=dom.window.document.getElementById('c').classList.contains('ytf-keyword-hidden');
 const ok=(h?1:0)===exp;n++;cat[c]=cat[c]||[0,0];cat[c][1]++;if(ok)cat[c][0]++;
 if(!ok){bad++;console.log('FAIL ['+c+'] kw=%j title=%j hidden=%s expected=%s',kw,t,h,exp)}
}
for(const [c,[o,t]] of Object.entries(cat))console.log((o===t?'ok   ':'FAIL ')+o+'/'+t+'  '+c);
console.log(bad?'FAIL vi-kw '+bad+'/'+n:'PASS vi-kw '+n+'/'+n);process.exit(bad?1:0)})();
