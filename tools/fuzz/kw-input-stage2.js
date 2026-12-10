// Stage 2: stored lines (from KeywordInputFuzz) -> injection.js parseKw/norm/kwMatches. Prints JSON {line, kw, selfMatch, nfdMatch, ms}. No oracle here; compare.py does.
const fs=require('fs'), path=require('path');
const root=process.argv[2], lines=JSON.parse(fs.readFileSync(process.argv[3],'utf8'));
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), b=src.indexOf('function anyOf');
const E=new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}'+src.slice(a,b)+'; return {parseKw,kwMatches,norm};')();
const out=[]; let thrown=0;
for(const l of lines){ try{
  const kw=E.parseKw(l); const body=l.replace(/^[=^]/,'');
  const self = kw ? E.kwMatches(kw,E.norm(l.replace(/^[=^]/,'').split(/(?:^|\s)!/)[0])) : null;
  const nfd = kw ? E.kwMatches(kw,E.norm(('x '+body.split(/(?:^|\s)!/)[0]+' y').normalize('NFD'))) : null;
  out.push({l,kw,self,nfd});
 }catch(e){ thrown++; out.push({l,err:String(e)}); } }
fs.writeFileSync(process.argv[4],JSON.stringify(out));
console.log('node parsed',lines.length,'thrown',thrown);
