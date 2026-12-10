/* Vietnamese keyword box on the real title corpus: injection.js norm+match (real code) vs an independent oracle (explicit Vietnamese table, no NFD) and vs hand-labelled titles.
   node tests/dom-regression/vi-keyword-real-corpus-test.cjs  (needs NODE_PATH only for none; corpus: tests/dom-regression/corpus/vi-titles-20261207.tsv)  Exit 1 on any mismatch. */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','..');
const {build,oracle,ofold}=require(path.join(__dirname,'vi-keyword-model.cjs'));
const rows=fs.readFileSync(path.join(__dirname,'corpus','vi-titles-20261207.tsv'),'utf8').split('\n').slice(1).filter(Boolean).map(l=>l.split('\t'));
const titles=[...new Set(rows.map(r=>r[4]))];
const KW=['bóc phốt','boc phot','đồ ăn','do an','ĐỒ ĂN','=ai','ai','=tv','=vn','vn','=mv','=hlv','^nhạc','^nhac','sơn tùng','son tung','=sơn tùng','đen vâu','=đen','=den','đ','=đ','tiktok','bóng đá','bong da','=bóng đá','=ơ','=o','mixigaming','độ mixi','!bad','phản ứng !reaction','=phản ứng','giá !=vàng','thế giới','=lol','Đồng'];
let bad=0,total=0,sums=[];
function variants(t){return [['orig',t],['NFD',t.normalize('NFD')],['noaccent',t.normalize('NFD').replace(/\p{M}/gu,'').replace(/[đĐ]/g,'d')],['UPPER',t.toUpperCase()]]}
for(const k of KW){
  const M=build([k]); const kw=M.kws[0]; if(!kw){console.log('kw dropped by parse:',JSON.stringify(k));continue}
  let hit=0,miss=[],extra=[],inc=[];
  for(const t of titles){
    const exp=oracle(kw,t), got=M.decide(t); total++; if(exp)hit++;
    if(exp&&!got)miss.push(t); if(!exp&&got)extra.push(t);
    const base=M.decide(t);
    for(const [n,v] of variants(t)){ if(M.decide(v)!==base && n!=='UPPER') inc.push(n+': '+t); if(n==='UPPER'&&M.decide(v)!==base) inc.push('UPPER: '+t) }
  }
  sums.push(k.padEnd(18)+' oracle-hits='+String(hit).padStart(4)+' missing='+miss.length+' extra='+extra.length+' accent/NFD/case-inconsistent='+inc.length);
  for(const m of miss.slice(0,3))console.log('MISSING  ['+k+']',m); for(const m of extra.slice(0,3))console.log('EXTRA    ['+k+']',m); for(const m of inc.slice(0,3))console.log('INCONSIST['+k+']',m);
  bad+=miss.length+extra.length+inc.length;
}
console.log(sums.join('\n'));
// hand-labelled: [keyword, title, expected]
const H=[['=ai','AI tạo ra video',true],['=ai','Hai người bạn',false],['ai','Hai người bạn',true],['=ai','Ai là triệu phú?',true],['=tv','Smart TV giá rẻ',true],['=tv','Tvxq live',false],['=vn','VN-Index hôm nay',true],['=vn','Việt Nam vô địch',false],['=vn','VNPT',false],
 ['=đ','Đ là gì',true],['đ','đường',true],['d','đường',true],['=den','Đen Vâu - Bài này chill phết',true],['=đen','Den Vau mới',true],['=o','Ơ kìa',true],['=ơ','O kìa',true],['ơ','Mơ ước',true],['o','Mơ ước',true],
 ['đồ ăn','DO AN NGON',true],['đồ ăn','Đồ Ăn',true],['do an','ĐỒ ĂN VẶT',true],['do an','đỗ an',true],['phở','pho',true],['pho','Phở bò',true],['=pho','Pho mát',true],['=pho','Phở',true],
 ['ngô','ngo',true],['ngo','Ngô Kiến Huy',true],['sơn tùng','SON TUNG M-TP',true],['tùng','tung',true],['bóng đá','BÓNG ĐÁ',true],['bóng đá','Bong Da',true],
 ['cà phê','ca phe',true],['ca phe','Cà Phê Sữa',true],['việt nam','VIỆT NAM',true],['việt nam','Viet Nam',true],['việt nam','Việt Nam',true],['việt nam','Viê\u0323t Nam',true],['Việt Nam','Việt Nam',true],['hà nội','Ha Noi',true]];
for(const [k,t,e] of H){const M=build([k]);const g=M.decide(t);total++;if(g!==e){bad++;console.log('HAND  ['+k+'] on "'+t+'" expected '+e+' got '+g)}}
console.log('cases '+total+' problems '+bad); process.exit(bad?1:0);
