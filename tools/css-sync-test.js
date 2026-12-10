/* filters.json (bundled) css must equal injection.css byte for byte; the bundled copy is parsed, not signature-checked. */
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const a=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const f=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).css;
if(a===f){console.log('PASS css-sync injection.css == filters.json css ('+a.length+' bytes)');process.exit(0)}
let i=0;while(i<a.length&&a[i]===f[i])i++;
console.log('FAIL css-sync: differ at byte '+i+' (injection.css '+a.length+' vs filters.json '+f.length+')\n  injection.css: '+JSON.stringify(a.slice(Math.max(0,i-40),i+80))+'\n  filters.json : '+JSON.stringify(f.slice(Math.max(0,i-40),i+80)));process.exit(1);
