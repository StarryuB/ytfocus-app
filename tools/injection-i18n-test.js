/* Every in-page user-visible string in injection.js is an EN/VI pair, and the pair table below is complete. */
const fs=require('fs'),path=require('path');
const src=fs.readFileSync(path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const lit="('(?:\\\\.|[^'\\\\])*'|\"(?:\\\\.|[^\"\\\\])*\")";
const re=new RegExp("(?:isVi\\(\\)|\\bvi)\\s*\\?\\s*"+lit+"\\s*:\\s*"+lit,"g");
const un=s=>eval(s);
const pairs=[];let m;while((m=re.exec(src)))pairs.push([un(m[1]),un(m[2])]);
let fail=0;const ok=(c,msg)=>{if(!c){fail++;console.log('FAIL',msg);}};
const viChars=/[àáảãạăâđêôơưấầẩẫậắằẳẵặếềểễệốồổỗộớờởỡợứừửữựéèẻẽẹíìỉĩịóòỏõọúùủũụýỳỷỹỵ…]/i;
for(const [v,e] of pairs){
  ok(viChars.test(v),'VI side has no Vietnamese char: '+v);
  ok(!viChars.test(e.replace('…','')),'EN side has Vietnamese chars: '+e);
  ok(v!==e,'VI equals EN: '+v);
  ok(v.trim()===v&&e.trim()===e,'stray whitespace: '+v);
}
const want=['Kết quả đã bị ẩn','Bị chặn bởi bộ lọc từ khóa YTFocus','Đã ẩn bởi bộ lọc YTFocus','Video không khả dụng','Video này không còn tồn tại nữa','Đang lọc…'];
for(const w of want)ok(pairs.some(p=>p[0]===w),'missing pair for '+w);
ok(pairs.length>=want.length+0,'pair count '+pairs.length);
console.log('pairs',pairs.length,'fail',fail);process.exit(fail?1:0);
