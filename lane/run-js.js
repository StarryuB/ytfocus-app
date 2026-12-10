// Parity runner: evaluates the REAL injection.js in a stub sandbox and runs kwMatches over corpus.json
const fs=require('fs'), vm=require('vm');
const injPath=process.argv[2], corpusPath=process.argv[3], outPath=process.argv[4];
let src=fs.readFileSync(injPath,'utf8');
const cfg={keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};
src=src.replace('__YTF_SELECTORS__',JSON.stringify(JSON.parse(require('fs').readFileSync(require('path').join(__dirname,'..','filters','filters.json'),'utf8')).selectors)).replace('__YTF_CONFIG__', JSON.stringify(cfg));
const i=src.lastIndexOf('})();');
if(i<0){console.error('hook point not found');process.exit(2);}
src=src.slice(0,i)+';globalThis.__ytf={norm:norm,parseKw:parseKw,kwMatches:kwMatches};'+src.slice(i);
function makeProx(){
  const f=function(){};
  return new Proxy(f,{
    get:(t,p)=>{ if(p===Symbol.toPrimitive) return ()=>''; if(p==='length') return 0; return prox; },
    apply:()=>prox, construct:()=>prox, set:()=>true, has:()=>true
  });
}
const prox=makeProx();
class MO { observe(){} disconnect(){} }
const sandbox={document:prox, window:prox, location:{pathname:'/results',search:'',replace(){}},
  history:{pushState(){},replaceState(){}}, MutationObserver:MO,
  setTimeout:()=>0, setInterval:()=>0, clearTimeout:()=>0, URLSearchParams, console};
sandbox.window.addEventListener=()=>{};
vm.createContext(sandbox);
vm.runInContext(src, sandbox);
const {norm,parseKw,kwMatches}=sandbox.__ytf || vm.runInContext('globalThis.__ytf', sandbox);
const corpus=JSON.parse(fs.readFileSync(corpusPath,'utf8'));
const out=corpus.map(({kw,text})=>{
  const p=parseKw(kw);
  if(!p) return {kw,text,skip:true};
  return {kw,text,n:norm(text),m:kwMatches(p,norm(text))};
});
fs.writeFileSync(outPath, JSON.stringify(out));
console.log('js done', out.length);
