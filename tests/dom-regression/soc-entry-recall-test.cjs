/* Recall test for the drama "=soc" entry (docs/vi-proposals.md K). The 40 titles are SYNTHETIC (written by me in typical YouTube Vietnamese style), NOT from the real corpus: the real corpus has no title with whole-word soc/sốc. */
const fs=require('fs');const R=__dirname+'/../../';const {build}=require('./vi-keyword-model.cjs');
const L=JSON.parse(fs.readFileSync(R+'filters/filters.json','utf8'));
const dr=L.presets.find(p=>p.id==='drama').keywords;const SOC='=soc !=trang !=cham !=nau !=bay !=nhiet !=nang';
const other=dr.filter(k=>k!==SOC);
const drama=[ // [title, channel] drama/clickbait with sốc: should be hidden by a drama preset
['SỐC: Chồng bỏ vợ giữa đám cưới vì sự thật ai cũng bất ngờ','Phim Ngắn Việt'],['Cả nhà sốc nặng khi biết con dâu là người này','Chuyện Gia Đình'],['Sốc! Mẹ chồng giấu bí mật 20 năm','Tâm Sự Đêm Khuya'],
['Nữ chính SỐC khi mở hộp quà của chồng','Kể Chuyện Đêm'],['Khoảnh khắc sốc nhất đám cưới năm nay','Hóng Showbiz'],['Biết sự thật, cô gái sốc toàn tập','Truyện Ngắn Cảm Động'],
['Cô dâu sốc vì chú rể bỏ trốn ngay trước giờ G','Tin Nóng Mỗi Ngày'],['Sốc: nam diễn viên bị bóc phốt trên mạng','Drama 24h'],['Màn tỏ tình khiến cả lớp sốc','Học Đường TV'],
['Cái kết sốc cho kẻ phản bội','Phim Tâm Lý Xã Hội'],['Chị dâu sốc khi thấy tin nhắn trong điện thoại anh trai','Chuyện Nhà Mình'],['Bố mẹ chồng SỐC trước hành động của nàng dâu','Gia Đình Là Số 1'],
['Sự thật sốc phía sau cuộc hôn nhân hào môn','Hào Môn Drama'],['Sốc nặng! Cô giáo bị học sinh làm điều này','Tin Xã Hội'],['Tập 12: Sốc, cô ấy chính là con gái thất lạc','Phim Bộ Hay'],
['Cả phố sốc khi thấy đại gia đi chợ như này','Đời Sống Việt'],['Mẹ ruột xuất hiện, cả nhà SỐC','Review Phim Ngắn'],['Vợ sốc khi chồng đưa người lạ về nhà','Truyện Đêm'],
['Phản ứng sốc của khán giả khi xem tập cuối','Phim Hay Mỗi Ngày'],['Anh trai sốc vì em gái giấu chuyện lớn','Chuyện Gia Đình Việt']];
const unrel=[['Sóc nâu ăn hạt dẻ trong vườn','Thiên Nhiên Hoang Dã'],['Sốc nhiệt ở trẻ em: cách sơ cứu đúng','Bác Sĩ Gia Đình'],['Sóc bay đáp xuống cành cây','Động Vật Hoang Dã'],
['Du lịch Sóc Trăng: chùa Dơi và chợ nổi Ngã Năm','Đi Đâu Ăn Gì'],['Cách nuôi sóc cảnh tại nhà','Thú Cưng Việt'],['Sóc chuột Chipmunk dễ thương','Cute Animals'],
['Sốc nhiệt khi tập gym mùa hè và cách phòng tránh','Fitness VN'],['SOC analyst là gì? Lộ trình học an ninh mạng','CyberSec Việt'],['Snapdragon SoC mới có gì khác','Tinh Tế Review'],
['Sóc Sơn: ẩm thực và cảnh đẹp Hà Nội','Hà Nội Ngày Nay'],['Đảo sóc Nhật Bản: nơi hàng nghìn chú sóc','Thế Giới Động Vật'],['Cho sóc ăn ở công viên','Vlog Cuối Tuần'],
['Sóc nâu và sóc xám khác nhau thế nào','Khám Phá Thiên Nhiên'],['Sốc phản vệ: dấu hiệu và cấp cứu','Y Học Cơ Bản'],['Sốc điện là gì và cách xử lý','Kiến Thức An Toàn'],
['Sóc chạy bánh xe quay','Funny Pets'],['Phở Sóc Trăng hủ tiếu','Ẩm Thực Miền Tây'],['Hướng dẫn cài SoC cho mạch điện tử','Điện Tử Cơ Bản'],
['Tập thể dục chống sốc nhiệt ban đêm','Sống Khỏe'],['Cách phân biệt sóc trăng và sóc nâu','Động Vật Việt']];
const variants={'A current':SOC,'B drop =soc':null,'C +!aov !game':SOC+' !aov !game','D +!aov !game !lien !quan !mobile !arena':SOC+' !aov !game !lien !quan !mobile !arena'};
const f=r=>r[0]+' '+r[1];let rows=[];
for(const v in variants){const eSoc=variants[v]?build([variants[v]]):null;const ePre=build(variants[v]?[...other,variants[v]]:other);
 const cnt=(set,e)=>e?set.filter(r=>e.decide(f(r))).length:0;
 rows.push({v,dEntry:cnt(drama,eSoc),dPreset:cnt(drama,ePre),uEntry:cnt(unrel,eSoc),uPreset:cnt(unrel,ePre)});
}
console.log('variant'.padEnd(44),'drama hidden by entry /20','by whole preset /20','unrelated hidden by entry /20','by whole preset /20');
for(const r of rows)console.log(r.v.padEnd(44),String(r.dEntry).padStart(10),String(r.dPreset).padStart(22),String(r.uEntry).padStart(28),String(r.uPreset).padStart(20));
const e0=build([SOC]);console.log('unrelated titles that the CURRENT entry hides:');for(const r of unrel)if(e0.decide(f(r)))console.log('   ',r[0],'|',r[1]);
console.log('drama titles the current entry MISSES:');for(const r of drama)if(!e0.decide(f(r)))console.log('   ',r[0],'|',r[1]);
const A=rows[0],C=rows[2];let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};
chk(A.dEntry>=15,'current entry should hide most synthetic drama');chk(C.dEntry===A.dEntry||C.dEntry>=A.dEntry-2,'C must not lose more than 2 drama titles vs A');chk(C.uEntry<=A.uEntry,'C must not over-match more than A');
console.log(bad?'FAIL':'ok');process.exit(bad?1:0);
