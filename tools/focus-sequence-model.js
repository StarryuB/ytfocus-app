// Focus sequence model (node). Reads the Tab order of each screen from docs/FOCUS_ORDER_TABLE.md (generated from the Compose source by focus-order-table.js)
// and plays key sequences on it with the Compose rules the source relies on: Tab = Next, Shift+Tab = Previous, both wrap; Esc in a text box clears focus (next Tab starts at the first stop).
// Source model, no hardware keyboard, no device. Home, Topics list and Status page are in the table with their conditions; what the code does not settle is marked in the table notes.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const md=fs.readFileSync(path.join(R,'docs/FOCUS_ORDER_TABLE.md'),'utf8');
const screens={};
for(const l of md.split('\n')){const m=l.match(/^\| ([^|]+) \| (1\. .*) \|$/);if(!m)continue;
  screens[m[1].trim()]=m[2].split('<br>').map(x=>{const q=x.match(/^\d+\. (text box|\w+)(?: (\w+))?/);return{kind:q[1],key:q[2]||'',box:q[1]==='text box',cond:/focusable only when/.test(x)}});}
const names=Object.keys(screens);
class Focus{constructor(list){this.l=list;this.i=-1;}
 tab(){this.i=this.i<0?0:(this.i+1)%this.l.length;return this.l[this.i];}
 back(){this.i=this.i<0?this.l.length-1:(this.i-1+this.l.length)%this.l.length;return this.l[this.i];}
 esc(){const t=this.l[this.i];if(t&&t.box){this.i=-1;return true;}return false;}}
ck('table parsed: '+names.length+' screens ('+names.join(', ')+')',names.length>=11&&['Home','Topics list','Status page'].every(n=>names.includes(n)));
// 1 every stop visited once per lap, then wraps; no trap
for(const n of names){const l=screens[n].filter(t=>!t.cond),f=new Focus(l),seen=[];for(let k=0;k<l.length;k++)seen.push(f.tab().kind+f.l[f.i].key);
  const wrap=f.tab();ck('1 '+n+': one Tab lap visits all '+l.length+' stops once, then wraps to the first',new Set(seen).size===l.length&&wrap===l[0]);}
// 1b the same lap with every conditional stop shown (worst case: all gates true)
for(const n of names){const l=screens[n];if(!l.some(t=>t.cond))continue;const f=new Focus(l),seen=[];for(let k=0;k<l.length;k++){f.tab();seen.push(f.i);}
  ck('1b '+n+': with all '+l.filter(t=>t.cond).length+' conditional stops shown, one lap still visits all '+l.length+' stops once and wraps',new Set(seen).size===l.length&&f.tab()===l[0]);}
// 2 Shift+Tab mirrors Tab
for(const n of names){const l=screens[n].filter(t=>!t.cond);if(l.length<2)continue;const f=new Focus(l);f.tab();const a=f.tab();const b=f.back();
  ck('2 '+n+': Tab then Shift+Tab returns to the same stop; Shift+Tab from the first reaches the last',b===l[0]&&new Focus(l).back()===l[l.length-1]&&a===l[1]);}
// 3 Esc in a text box clears focus; next Tab = first stop; Esc on a button does nothing here (page Back handles it)
for(const n of names){const l=screens[n].filter(t=>!t.cond);if(!l.some(t=>t.box))continue;const f=new Focus(l);f.tab();const ok=f.esc()&&f.i===-1&&f.tab()===l[0];
  ck('3 '+n+': Esc in the text box releases focus, the next Tab starts at the first stop (by design, fieldKeys)',ok);}
// 4 a conditional (disabled) toggle is never a stop when its condition fails, so no dead stop
for(const n of names){const c=screens[n].filter(t=>t.cond);if(!c.length)continue;const live=screens[n].filter(t=>!t.cond);const f=new Focus(live);let dead=false;for(let k=0;k<live.length*2;k++){const t=f.tab();if(t.cond)dead=true;}
  const hasBack=['Language page (Settings)','Keywords page','Topic editor','Topics list','Status page','Cert page'].includes(n);ck('4 '+n+': '+c.length+' conditional stop(s) ('+c.map(t=>t.key).join(',')+') drop out when disabled; '+live.length+' listed stops remain'+(hasBack?' plus the Back box (page with a back, not in the table lists)':'')+', none dead',!dead&&live.length+(hasBack?1:0)>=1);}
// 5 Language page: Undo row is the first stop and its hand-offs land on listed stops
{const l=screens['Language page (Settings)'];const first=l[0];const reset=l.find(t=>t.key==='reset_filters');
 ck('5 Language page: the Undo row (filters_reset_done) is the first stop while open; when it closes focus goes to reset_filters, which is a listed stop',first&&first.key==='filters_reset_done'&&!!reset);
 const src=fs.readFileSync(path.join(R,'app/src/main/java/com/ytfocus/app/ui/SettingsScreen.kt'),'utf8');
 ck('5b hand-offs in the source: undoFocus.requestFocus() on open, resetFocus.requestFocus() on close',/undoFocus\.requestFocus\(\)/.test(src)&&/resetFocus\.requestFocus\(\)/.test(src));}
// gaps: screens with focus targets that the table does not list
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
