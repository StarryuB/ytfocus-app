// a11y-esc-keyup: one Esc press does one thing. A text box releases focus on Esc KeyDown; the KeyUp of that same press must not also go back. State-machine model plus source pins. Hardware keyboard NOT tried.
const fs=require('fs'),path=require('path');
const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const fr=fs.readFileSync(path.join(ui,'FocusRing.kt'),'utf8'),pg=fs.readFileSync(path.join(ui,'Page.kt'),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
// model of the shipped rule: field consumes KeyDown and raises the gate; Page swallows one KeyUp while the gate is up; Page KeyDown lowers it
function run(seq){let focused=true,gate=false,backs=0;
  for(const e of seq){
    if(e==='down'){ if(focused){focused=false;gate=true;} else gate=false; }
    else if(e==='up'){ if(gate)gate=false; else backs++; }
  } return backs;}
ck('model: Esc in a focused box releases and does not go back',run(['down','up'])===0);
ck('model: second Esc goes back once',run(['down','up','down','up'])===1);
ck('model: lost KeyUp does not swallow the next real Esc',run(['down','down','up'])===1);
ck('model: Esc with no box focused goes back',(()=>{let f=false,g=false,b=0;for(const e of ['down','up']){if(e==='down'){if(f){}else g=false;}else{if(g)g=false;else b++;}}return b===1;})());
// source
ck('FocusRing has a one-shot Esc gate object',/internal object EscGate \{\s*var released = false\s*\}/.test(fr));
ck('fieldKeys raises the gate before clearing focus',/Key\.Escape -> \{ EscGate\.released = true; focus\.clearFocus\(\); true \}/.test(fr));
ck('Page swallows the KeyUp while the gate is up',/KeyEventType\.KeyUp\) \{ if \(EscGate\.released\) \{ EscGate\.released = false; true \} else \{ back\(\); true \} \}/.test(pg.replace(/androidx\.compose\.ui\.input\.key\./g,'')));
ck('Page KeyDown of Esc lowers the gate and is not consumed',/KeyEventType\.KeyDown\) EscGate\.released = false/.test(pg.replace(/androidx\.compose\.ui\.input\.key\./g,'')));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
