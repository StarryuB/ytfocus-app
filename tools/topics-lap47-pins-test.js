// TopicsTailTest.kt source pins, checked in node (no JVM on the rig): every ui.contains("...") / store.contains("...") needle must be in the source as SrcPin.flatOf makes it (comments dropped, strings kept, all whitespace removed).
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');const TQ='"'.repeat(3);
function strip(src){let o='',i=0;const n=src.length;while(i<n){const c=src[i];
  if(src.startsWith('//',i)){while(i<n&&src[i]!=='\n')i++}
  else if(src.startsWith('/*',i)){let d=1;i+=2;while(i<n&&d>0){if(src.startsWith('/*',i)){d++;i+=2}else if(src.startsWith('*/',i)){d--;i+=2}else i++}}
  else if(src.startsWith(TQ,i)){let e=src.indexOf(TQ,i+3);if(e<0)e=n-3;o+=src.slice(i,e+3);i=e+3}
  else if(c==='"'||c==="'"){o+=c;i++;while(i<n&&src[i]!==c){if(src[i]==='\\'&&i+1<n){o+=src[i];i++}o+=src[i];i++}if(i<n){o+=c;i++}}
  else{o+=c;i++}}return o}
const flat=s=>strip(s).replace(/\s+/g,'');
const kt=R('app/src/test/java/com/ytfocus/app/ui/TopicsTailTest.kt');
const src={ui:flat(R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt')),store:flat(R('app/src/main/java/com/ytfocus/app/data/Settings.kt'))};
let bad=0,n=0;
for(const m of kt.matchAll(/(ui|store)\.contains\("((?:[^"\\]|\\.)*)"\)/g)){const needle=m[2].replace(/\\"/g,'"').replace(/\\\\/g,'\\');n++;if(!src[m[1]].includes(needle)){bad++;console.log('FAIL',m[1],'needle not in source:',needle.slice(0,110))}}
console.log(bad?'FAILED '+bad+' of '+n:'PASS '+n+' needles');process.exit(bad?1:0);
