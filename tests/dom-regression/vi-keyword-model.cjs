const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), bIdx=src.indexOf('function anyKw'); const b=src.indexOf('}\n',src.indexOf('return false;',bIdx))+2;
const code=src.match(/function arr\(x\)[^\n]*\n/)[0]+src.slice(a,b);
function build(keywords){return new Function('CFG','return (function(){'+code+'; return {norm:norm,kws:kws,decide:function(t){return anyKw(norm(t));}};})()')({keywords,hideChannels:[],showKeywords:[],showChannels:[]});}
// independent oracle: explicit Vietnamese table, no NFD
const VI={a:'àáạảãâầấậẩẫăằắặẳẵ',e:'èéẹẻẽêềếệểễ',i:'ìíịỉĩ',o:'òóọỏõôồốộổỗơờớợởỡ',u:'ùúụủũưừứựửữ',y:'ỳýỵỷỹ',d:'đ'};
const map={};for(const k in VI)for(const ch of VI[k]){map[ch]=k;map[ch.toUpperCase()]=k}
function ofold(s){let o='';for(const ch of s.normalize('NFC')){o+=map[ch]!==undefined?map[ch]:ch}return o.toLowerCase().replace(/\p{M}/gu,'')}
const isW=c=>/[a-z0-9]/.test(c)||/[\p{L}\p{N}]/u.test(c);
function oracle(kw,title){ // kw: {mode,text,excl:[{text,word}]}
  const h=ofold(title); const has=(t,w)=>{let f=0,i;while((i=h.indexOf(t,f))>=0){if(!w||((i===0||!isW(h[i-1]))&&(i+t.length>=h.length||!isW(h[i+t.length]))))return true;f=i+1}return false};
  let ok= kw.mode==='starts'?h.startsWith(kw.text):has(kw.text,kw.mode==='word');
  if(ok)for(const e of kw.excl)if(has(e.text,e.word))return false;return ok}
module.exports={build,oracle,ofold};
