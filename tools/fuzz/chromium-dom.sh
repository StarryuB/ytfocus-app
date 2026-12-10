set -e
D=/tmp/fzdom; mkdir -p $D; cd $D
R=/data/ytfocus/lane-filters
cp $R/tools/fuzz/gen.py $R/tools/fuzz/ref.py .
cp $R/app/src/main/assets/injection.js .
S=${1:-1}
python3 gen.py $S >/dev/null
node -e "
const fs=require('fs');const src=fs.readFileSync('injection.js','utf8');
const a=src.indexOf('function norm(s)'),b=src.indexOf('function anyOf');
fs.writeFileSync('fn.js','var CFG={keywords:[]};'+src.slice(a,b)+';window.F={parseKw:parseKw,kwMatches:kwMatches,norm:norm};');
const d=fs.readFileSync('cases$S.json','utf8');fs.writeFileSync('cases.js','window.D='+d+';');
const f=new Function(fs.readFileSync('fn.js','utf8').replace('window.F=','return ').replace(/;\$/,'')+'')"  2>/dev/null || true
cat > page.html <<'H'
<!doctype html><meta charset=utf-8><body><pre id=out>PENDING</pre>
<script src="cases.js"></script><script src="fn.js"></script>
<script>
var o=[];
for(var i=0;i<D.pairs.length;i++){var t=D.pairs[i][0],k=D.pairs[i][1];var p=F.parseKw(k);o.push(p===null?'N':(F.kwMatches(p,F.norm(D.titles[t]))?'1':'0'));}
document.getElementById('out').textContent='RES:'+o.join('')+':END '+navigator.userAgent;
</script>
H
timeout 100 chromium --headless=new --no-sandbox --disable-gpu --lang=vi-VN --virtual-time-budget=60000 --dump-dom file://$D/page.html > dom.html 2>err.txt || true
node -e "
const fs=require('fs');const h=fs.readFileSync('dom.html','utf8');const m=h.match(/RES:([01N]*):END ([^<]*)/);
if(!m){console.log('NO RESULT',h.slice(0,300));process.exit(1)}
const dom=m[1];console.log('UA',m[2]);
const d=JSON.parse(fs.readFileSync('cases$S.json','utf8'));
const src=fs.readFileSync('injection.js','utf8');const a=src.indexOf('function norm(s)'),b=src.indexOf('function anyOf');
const f=new Function('var CFG={keywords:[]};'+src.slice(a,b)+'; return {parseKw,kwMatches,norm};')();
let bad=0,n=0;const ex=[];
d.pairs.forEach(([t,k],i)=>{const p=f.parseKw(k);const r=p===null?'N':(f.kwMatches(p,f.norm(d.titles[t]))?'1':'0');n++;if(r!==dom[i]){bad++;if(ex.length<5)ex.push([k,d.titles[t],r,dom[i]])}});
console.log('pairs',n,'dom_len',dom.length,'node-vs-chromium mismatches',bad,JSON.stringify(ex));
"
