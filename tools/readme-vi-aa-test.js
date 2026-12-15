const fs=require('fs');
const en=fs.readFileSync('docs/GUIDE.md','utf8').split('\n'), vi=fs.readFileSync('docs/GUIDE.vi.md','utf8').split('\n');
let bad=[];
const at=(a,re,n)=>{const m=a.filter(l=>re.test(l));if(m.length!==1){bad.push(n+': expected 1 line starting with '+re+', found '+m.length);return ''}return m[0]};
const enC=at(en,/^2\. \*\*Certificate\./,'EN cert item'),viC=at(vi,/^2\. \*\*Chứng chỉ\./,'VI cert item');
const chk=(c,m)=>{if(!c)bad.push(m)};
chk(en.length===vi.length,'line counts differ '+en.length+' vs '+vi.length);
// line 31: Android 11+ opens Security settings, installer only on Android 10 and earlier
chk(/Android 11 and later/.test(enC)&&/Android 10 and earlier/.test(enC),'EN 31 lacks the Android 11 / 10 split');
chk(/Android 11 trở lên/.test(viC)&&/Android 10 trở xuống/.test(viC)&&/Cài đặt bảo mật/.test(viC),'VI 31 lacks the Android 11 / 10 split');
chk(!/mở trình cài\)/.test(viC),'VI 31 still says it opens the installer with no version');
// line 145: Chrome can use ECH (117), the filter removes the keys
chk(/Chrome can use ECH/.test(en.find(l=>/Chrome can use ECH/.test(l)))&&/117/.test(en.find(l=>/Chrome can use ECH/.test(l))),'EN 145 lacks Chrome ECH 117');
chk(/Chrome có thể dùng ECH/.test(vi.find(l=>/Chrome có thể dùng ECH/.test(l)))&&/117/.test(vi.find(l=>/Chrome có thể dùng ECH/.test(l)))&&/khóa ECH/.test(vi.find(l=>/Chrome có thể dùng ECH/.test(l))),'VI 145 lacks Chrome ECH 117');
chk(!/Chrome và Cromite không làm vậy/.test(vi.find(l=>/Chrome có thể dùng ECH/.test(l))),'VI 145 still says Chrome and Cromite do not do this');
if(bad.length){bad.forEach(b=>console.log('WRONG:',b));console.log('FAIL readme-vi-aa');process.exit(1)}
console.log('green: readme-vi-aa pin');
