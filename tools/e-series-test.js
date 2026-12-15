const fs=require('fs');
const vi=fs.readFileSync('docs/GUIDE.vi.md','utf8'), en=fs.readFileSync('docs/GUIDE.md','utf8');
let bad=[];
const has=(...s)=>s.forEach(x=>{if(!vi.includes(x))bad.push('lacks: '+x.slice(0,80))});
const not=(...s)=>s.forEach(x=>{if(vi.includes(x))bad.push('still has: '+x.slice(0,80))});
has('đặt DNS riêng tư của Android là Tắt hoặc Tự động','sẽ khởi động lại bộ lọc đang chạy ở lần kiểm tra kế tiếp, chậm nhất 5 phút sau. Khi bật "Chặn các đường kết nối không qua VPN", chậm nhất 1 phút.','Ở lần đầu dịch vụ tự kết thúc, và khi bạn vuốt ứng dụng khỏi màn hình đa nhiệm, bộ lọc chạy lại sau vài giây.','hoặc dịch vụ cứ tự kết thúc lặp lại, khoảng cách tăng từ 1 phút lên 2, 4, 8 rồi 10 phút (mỗi phút khi bật "Chặn các đường kết nối không qua VPN").','Khi bạn cuộn cũng vậy: phần tải thêm của Thư viện, Lịch sử hoặc trang kênh theo quy tắc của trang bạn đang cuộn.','nên nếu khóa bị lấy thì chỉ dùng được cho youtube.com','kết quả lệnh không được lưu','Nó không lưu giá trị cũ','chờ 250 ms, rồi gấp đôi sau mỗi lần, tối đa 30 giây','Nếu danh sách loại không có "Chứng chỉ CA", hãy chọn loại chứng chỉ CA.');
not('DNS riêng của hệ thống','chậm nhất 5 phút sau (chậm nhất 1 phút','tăng dần tới 10 phút','Ẩn thắng','Ẩn được kiểm trước','Điều này vẫn đúng khi bạn cuộn','output lệnh','không ghi giá trị cũ','nghỉ 250 ms','Nếu không thấy "Chứng chỉ CA", chọn');
if((vi.match(/Ẩn được ưu tiên hơn Chỉ hiện/g)||[]).length!==2)bad.push('E5 should appear twice');
// EN is the source: the numbers of the restart text must stay (1, 2, 4, 8, 10 minutes; 5 and 1 minute checks)
if(!/gaps grow from 1 to 2, 4, 8 and then 10 minutes/.test(en))bad.push('EN restart gaps changed: re-check E2');
if(vi.split('\n').length!==en.split('\n').length)bad.push('line counts differ');
if(bad.length){bad.forEach(b=>console.log('WRONG:',b));console.log('FAIL e-series');process.exit(1)}
console.log('green: e-series pin');
