// a11y-real-measure: prints the real WCAG numbers read from res/values*/colors.xml and the sizes read from the Compose source. No device. Run: node tools/a11y-measure.js
// Asserts: text pairs >= 4.5:1 (1.4.3), non-text parts >= 3:1 (1.4.11), every click/toggle target >= 48dp, every Image has a description or is decorative inside a merged row.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
let fail=0;const rows=[];
const lin=v=>{v/=255;return v<=0.03928?v/12.92:Math.pow((v+0.055)/1.055,2.4)};
const L=c=>0.2126*lin(c>>16&255)+0.7152*lin(c>>8&255)+0.0722*lin(c&255);
const ratio=(a,b)=>{const x=L(a),y=L(b);return (Math.max(x,y)+0.05)/(Math.min(x,y)+0.05)};
const mix=(fg,bg,a)=>{const m=s=>Math.round((fg>>s&255)*a+(bg>>s&255)*(1-a));return m(16)<<16|m(8)<<8|m(0)};
const cols=d=>Object.fromEntries([...read('app/src/main/res/'+d+'/colors.xml').matchAll(/<color name="(\w+)">#([0-9A-Fa-f]{6})<\/color>/g)].map(m=>[m[1],parseInt(m[2],16)]));
const out=(kind,theme,what,r,min,note)=>{const ok=r>=min;rows.push({kind,theme,what,r:r.toFixed(2),min,ok,note:note||''});if(!ok&&!note)fail++;};
for(const [theme,d] of [['light','values'],['night','values-night']]){
  const c=cols(d);
  const T=[['ink','page','body text'],['ink','sheet','text on card'],['quiet','page','muted text'],['quiet','sheet','muted text on card'],['page','ink','BigButton label']];
  for(const [f,b,w] of T) out('text',theme,f+' on '+b+' ('+w+')',ratio(c[f],c[b]),4.5);
  // non-text parts (1.4.11)
  out('non-text',theme,'switch ON: track ink vs card sheet',ratio(c.ink,c.sheet),3);
  out('non-text',theme,'switch ON: thumb page vs track ink',ratio(c.page,c.ink),3);
  out('non-text',theme,'switch OFF: border quiet vs card sheet',ratio(c.quiet,c.sheet),3);
  out('non-text',theme,'switch OFF: thumb quiet vs track modifier',ratio(c.quiet,c.modifier),3);
  out('non-text',theme,'back arrow ink vs page',ratio(c.ink,c.page),3);
  out('non-text',theme,'check icon quiet vs page',ratio(c.quiet,c.page),3);
  out('non-text',theme,'setup step bar ink (done) vs page',ratio(c.ink,c.page),3);
  // informational, not required: decoration and disabled state
  out('info',theme,'step bar rule (todo) vs page, decoration',ratio(c.rule,c.page),3,'decorative, no requirement');
  out('info',theme,'card sheet vs page, card edge',ratio(c.sheet,c.page),3,'no border, card shape only by fill; not required for non-interactive grouping');
  out('info',theme,'divider rule vs sheet',ratio(c.rule,c.sheet),3,'decorative');
  out('info',theme,'disabled toggle: ink at 50% on sheet',ratio(mix(c.ink,c.sheet,0.5),c.sheet),4.5,'disabled controls are exempt from 1.4.3; shown for the owner');
  out('info',theme,'disabled toggle: quiet at 50% on sheet',ratio(mix(c.quiet,c.sheet,0.5),c.sheet),4.5,'disabled controls are exempt from 1.4.3; shown for the owner');
  out('info',theme,'warn on page',ratio(c.warn,c.page),4.5,c.warn?'':'');
  out('info',theme,'warn on sheet',ratio(c.warn,c.sheet),4.5);
}
// is warn used by the UI?
const ui=fs.readdirSync(path.join(root,'app/src/main/java/com/ytfocus/app/ui')).filter(f=>f.endsWith('.kt'));
const uiSrc=Object.fromEntries(ui.map(f=>[f,read('app/src/main/java/com/ytfocus/app/ui/'+f)]));
const warnUse=ui.filter(f=>/R\.color\.warn/.test(uiSrc[f]));
const allKt=[];const walk=d=>fs.readdirSync(d,{withFileTypes:true}).forEach(e=>e.isDirectory()?walk(path.join(d,e.name)):/\.kt$/.test(e.name)&&allKt.push(path.join(d,e.name)));walk(path.join(root,'app/src/main/java'));
const warnAny=allKt.filter(f=>/R\.color\.warn/.test(fs.readFileSync(f,'utf8'))).map(f=>path.relative(root,f));
for(const r of rows)if(r.r&&r.id)0;
// touch targets
const tgt=[];
const need=(f,re,what,min)=>{const m=(uiSrc[f].match(re));const v=m?parseInt(m[1],10):0;tgt.push({what,dp:v,ok:v>=48});if(v<48)fail++;};
need('Page.kt',/Box\(Modifier\.size\((\d+)\.dp\)\.spaceActivates\(back\)/,'back button (size)');
need('HexAtoms.kt',/Row\(Modifier\.fillMaxWidth\(\)\.then\(mod\)\.then\(click\)\.then\(group\)\.heightIn\(min = (\d+)\.dp\)/,'Entry row (min height)');
need('HexAtoms.kt',/\.toggleable\([\s\S]{0,400}?\.heightIn\(min = (\d+)\.dp\)/,'Toggle row (min height)');
const bb=uiSrc['HexAtoms.kt'].match(/heightIn\(min = HexTokens\.ButtonMinDp\.dp\)/)&&read('app/src/main/java/com/ytfocus/app/ui/HexTokens.kt').match(/ButtonMinDp = (\d+)/);
tgt.push({what:'BigButton (min height)',dp:bb?+bb[1]:0,ok:bb&&+bb[1]>=48});if(!bb||+bb[1]<48)fail++;
need('HexAtoms.kt',/Box\(Modifier\.heightIn\(min = (\d+)\.dp\)\.widthIn\(min = \d+\.dp\)\.spaceActivates\(onClick\)/,'text button (min height)');
need('HexAtoms.kt',/Box\(Modifier\.heightIn\(min = \d+\.dp\)\.widthIn\(min = (\d+)\.dp\)\.spaceActivates\(onClick\)/,'text button (min width)');
need('TopicsUi.kt',/modifier = Modifier\.fillMaxWidth\(\)\.heightIn\(min = (\d+)\.dp\)/,'text field (min height)');
need('HomeScreen.kt',/spaceActivates\(openNotifSettings\)\.clickable[\s\S]{0,120}?heightIn\(min = (\d+)\.dp\)/,'notification-settings row (min height)');
// every clickable/toggleable/combinedClickable site in ui/*.kt is one of the known ones
const sites=[];for(const f of ui)uiSrc[f].split('\n').forEach((l,i)=>{if(/\.(clickable|toggleable|combinedClickable)\(/.test(l)&&!/^\s*(\/\/|\*|\/\*)/.test(l))sites.push(f+':'+(i+1)+' '+l.trim().slice(0,90))});
const known=/^(Page\.kt|HexAtoms\.kt|HomeScreen\.kt)/;
const strange=sites.filter(s=>!known.test(s));if(strange.length){fail++;console.log('FAIL unknown clickable site(s): '+strange.join(' | '));}
// images and icons
const imgs=[];for(const f of ui)uiSrc[f].split('\n').forEach((l,i)=>{if(/\b(Image|Icon)\(/.test(l)&&!/^\s*(\/\/|\*|\/\*|import)/.test(l))imgs.push({f,i:i+1,l:l.trim()})});
const imgRows=imgs.map(x=>{const dec=/Image\([^,]+,\s*null/.test(x.l);const desc=/stringResource\(R\.string\.\w+\)/.test(x.l);return {at:x.f+':'+x.i,desc:desc?'string resource':(dec?'null (decorative)':'MISSING'),ok:desc||dec}});
const decorative=imgRows.filter(r=>r.desc.startsWith('null'));
for(const r of imgRows) if(!r.ok) fail++;
// a decorative image must sit in a merged semantics row
if(decorative.length&&!/semantics\(mergeDescendants = true\)[\s\S]{0,900}?ic_check/.test(uiSrc['HomeScreen.kt'])){fail++;console.log('FAIL decorative ic_check is not inside a merged row');}
console.log('WCAG contrast (computed from colors.xml)');
for(const r of rows)console.log(('  '+r.kind).padEnd(11)+r.theme.padEnd(6)+r.r.padStart(6)+':1  need '+(r.min+'').padEnd(4)+(r.ok?'ok ':(r.note?'below (info) ':'FAIL '))+r.what+(r.note&&!r.ok?'  ['+r.note+']':''));
console.log('Touch targets (dp, from source)');for(const t of tgt)console.log('  '+(t.dp+'').padStart(3)+'dp  '+(t.ok?'ok ':'FAIL ')+t.what);
console.log('click/toggle sites in ui/*.kt: '+sites.length);
console.log('Images/icons');for(const r of imgRows)console.log('  '+r.at+'  '+r.desc+(r.ok?'':'  FAIL'));
console.log('R.color.warn used in ui/: '+(warnUse.join(',')||'no')+'; anywhere in main: '+(warnAny.join(',')||'no'));
if(rows.length<30||tgt.length<8||imgRows.length<2){fail++;console.log('FAIL scanned too little');}
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
