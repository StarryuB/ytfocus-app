// Writes app/src/main/assets/injection.css from filters/filters.json (the css field is the source of truth).
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','..');
const j=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
fs.writeFileSync(path.join(root,'app/src/main/assets/injection.css'),j.css);
console.log('wrote injection.css',j.css.length,'bytes, filters version',j.version);
