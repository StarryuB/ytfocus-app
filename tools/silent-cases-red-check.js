// Shows which proposal gaps are still open (source model, node stand-in for SrcPin). One of the three closed on 2026-12-17.
const fs=require('fs'),p=require('path');const A=p.join(__dirname,'..','app/src/main/java/com/ytfocus/app/');
const flat=f=>fs.readFileSync(A+f,'utf8').replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
const t=flat('ui/TopicsUi.kt'),s=flat('data/Settings.kt');
const btw=(x,a,b)=>{const i=x.indexOf(a);if(i<0)throw Error('marker '+a);const j=x.indexOf(b,i+a.length);if(j<0)throw Error('end '+b);return x.slice(i,j)};
let bad=0;const red=(n,ok)=>{console.log(ok?'RED (as intended)':'UNEXPECTED GREEN',n);if(!ok)bad++;};
/* Closed 2026-12-17: the page now raises addFailed when addTopic answers -1 and shows topics_add_failed. The other two
   proposal gaps below are still open, so they still read RED. */
{const h=btw(t,'vali=Settings.addTopic(ctx,Topic(newName));','}}');const closed=h.includes('addFailed=true');
 console.log((closed?'GREEN (closed 2026-12-17)':'RED (as intended)'),'addTopicThatReturnsMinusOneGivesFeedback');if(!closed)bad++;}
const g=btw(s,'privatesuspendfunguarded(','privatefun');
red('failedPrefsWriteIsReportedNotOnlyLogged',!g.includes('):Boolean'));
red('noSavedLineAfterFailedWrite',!g.includes('):Boolean'));
process.exit(bad?1:0);
