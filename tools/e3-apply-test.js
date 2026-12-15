const fs=require('fs');
const vi=fs.readFileSync('docs/GUIDE.vi.md','utf8'), kt=fs.readFileSync('app/src/test/java/com/ytfocus/app/ui/ViReadmeEdApplyTest.kt','utf8');
let bad=[];
const e3="Android bắt buộc bạn tự cài, một lần. Trong ứng dụng, chạm Chứng chỉ > Cài chứng chỉ trong cài đặt: trên Android 11 trở lên nút mở Cài đặt bảo mật của Android, trên Android 10 trở xuống nút mở trình cài:";
const e4="tắt Tự động chặn (Auto Blocker) tại Cài đặt > Bảo mật và quyền riêng tư > Tự động chặn, rồi cài lại.";
if(!vi.includes(e3))bad.push('README.vi lacks E3 with the Android 11/10 split');
if(!vi.includes(e4))bad.push('README.vi lacks E4');
if(vi.includes('một lần (Chứng chỉ >'))bad.push('README.vi still has the old E3 parenthesis');
if(vi.includes('để mở trình cài:'))bad.push('README.vi still says the button always opens the installer');
if(!kt.includes(e3))bad.push('ViReadmeEdApplyTest does not pin the new E3');
if(kt.includes('để mở trình cài:",'))bad.push('ViReadmeEdApplyTest still pins the outdated E3');
if(!kt.includes('"để mở trình cài:")'))bad.push('ViReadmeEdApplyTest does not forbid the outdated E3');
if(bad.length){bad.forEach(b=>console.log('WRONG:',b));console.log('FAIL e3-apply');process.exit(1)}
console.log('green: e3-apply pin');
