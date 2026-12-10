const fs=require('fs'),p=require('path');
const s=fs.readFileSync(p.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui/SettingsScreen.kt'),'utf8').replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
let bad=0;const t=(n,ok)=>{console.log(ok?'ok':'FAIL',n);if(!ok)bad++;};
const i=s.indexOf('LaunchedEffect(Unit){if(!undoOpen)');
t('page open drops an orphan copy',i>=0&&s.slice(i,s.indexOf('}}',i)).includes('dropUndoCopy(ctx)'));
t('undoOpen is saved across rotation',s.includes('varundoOpenbyrememberSaveable'));
t('window restart still true (no saved deadline): proposal stays RED',!/undo(Until|Deadline|End)\w*byrememberSaveable/.test(s));
process.exit(bad?1:0);
