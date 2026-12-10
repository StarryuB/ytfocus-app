// Contrast of the text YTFocus injects into YouTube pages, computed from the real colours in injection.js (WCAG 2.x).
// Pages assumed: light #fff (the notices' own background). Dark page #0f0f0f is NOT in the repo; it is an assumption, listed as such.
const fs=require('fs'),path=require('path');
const js=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const css=fs.readFileSync(path.join(__dirname,'..','app/src/main/assets/injection.css'),'utf8');
const lum=h=>{const c=[1,3,5].map(i=>parseInt(h.substr(i,2),16)/255).map(v=>v<=0.03928?v/12.92:Math.pow((v+0.055)/1.055,2.4));return 0.2126*c[0]+0.7152*c[1]+0.0722*c[2]};
const cr=(a,b)=>{const x=lum(a),y=lum(b);return (Math.max(x,y)+0.05)/(Math.min(x,y)+0.05)};
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
// element, anchor in source, own background (null = inherits the page)
const els=[
 ['Filtering placeholder','h.id = \'ytf-filtering\'','color:#909090;',null],
 ['Results hidden heading','font-size:16px;font-weight:500;color:#0f0f0f;','#0f0f0f','#ffffff'],
 ['Results hidden subtext','margin-top:6px;font-size:13px;color:#606060;','#606060','#ffffff'],
 ['Hidden by YTFocus filter','font-size:13px;color:#606060;\';\n    n.textContent','#606060',null],
 ['Video unavailable heading','font-size:20px;font-weight:500;color:#0f0f0f;','#0f0f0f','#ffffff'],
 ['Video unavailable subtext','margin:0;font-size:14px;color:#606060;','#606060','#ffffff']];
const FG={'Filtering placeholder':'#909090'};
console.log('injection.css colour rules: '+(css.match(/(^|[;{\s])(color|background(-color)?)\s*:/g)||[]).length);
ok(!/(^|[;{\s])(color|background(-color)?)\s*:/.test(css),'injection.css sets no colours (all injected colours are inline in injection.js)');
const rows=[];
for(const [n,a,fg,bg] of els){
  ok(js.indexOf(a)>=0,'anchor found: '+n);
  const f=FG[n]||fg;
  if(bg){const r=cr(f,bg);rows.push([n,f,bg,r]);ok(r>=4.5,n+' '+f+' on '+bg+' = '+r.toFixed(2)+':1 >= 4.5')}
  else{for(const b of ['#ffffff','#0f0f0f']){const r=cr(f,b);rows.push([n,f,b+' (page)',r])}}
}
// known limits: no own background, so they depend on the page. Pinned at the measured values so a colour change is noticed.
const near=(a,b)=>Math.abs(a-b)<0.01;
ok(near(cr('#909090','#ffffff'),3.19),'KNOWN LIMIT placeholder #909090 on light page = 3.19:1 (< 4.5)');
ok(near(cr('#909090','#0f0f0f'),6.0)||cr('#909090','#0f0f0f')>=4.5,'placeholder on dark page assumption #0f0f0f = '+cr('#909090','#0f0f0f').toFixed(2));
ok(cr('#606060','#ffffff')>=4.5,'empty-notice #606060 on light page = '+cr('#606060','#ffffff').toFixed(2));
ok(cr('#606060','#0f0f0f')<4.5,'KNOWN LIMIT empty-notice #606060 on dark page assumption = '+cr('#606060','#0f0f0f').toFixed(2)+' (< 4.5)');
ok(cr('#909090','#ffffff')>=3,'icon #909090 on #ffffff = '+cr('#909090','#ffffff').toFixed(2)+' >= 3 (non-text)');
// live regions: only the Filtering line has role=status
ok(/h\.setAttribute\('role', 'status'\)/.test(js),'Filtering line has role=status');
for(const id of ['ytf-blocked-notice','ytf-empty-notice','ytf-unavailable']){
  const i=js.indexOf("'"+id+"'")>=0?js.indexOf("'"+id+"'"):js.indexOf(id);
  const seg=js.slice(i,i+1500).split('function ')[0];
  console.log('info '+id+': role/aria-live in its builder = '+/role|aria-live/.test(seg));
}
console.log('--- table'); for(const r of rows) console.log(r[0]+' | '+r[1]+' on '+r[2]+' | '+r[3].toFixed(2)+':1');
console.log(fail?'FAILED '+fail:'ALL OK');process.exit(fail?1:0);
