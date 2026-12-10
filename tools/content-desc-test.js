// a11y-content-desc: every icon element in the Compose UI either names its action or is provably decorative. Source model; no TalkBack run, nothing measured on a device.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const ui=path.join(root,'app/src/main/java/com/ytfocus/app/ui'),res=path.join(root,'app/src/main/res');
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
const raw=Object.fromEntries(files.map(f=>[f,fs.readFileSync(path.join(ui,f),'utf8')]));
const all=files.map(f=>raw[f]).join('\n');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
// inventory: every Image/Icon call in the UI layer, with its drawable and its description argument
const imgs=[...all.matchAll(/Image\(painterResource\(R\.drawable\.(\w+)\),\s*([^,\n]+)/g)].map(m=>({d:m[1],cd:m[2].trim()}));
ck('the UI draws exactly 2 Image() calls and no Icon() composable ('+imgs.map(i=>i.d).join(', ')+'); a new icon needs its spoken story pinned here',imgs.length===2&&!(/\bIcon\(/.test(all)));
// the only two audited shapes: Back names its action, the check mark is decorative (the status text carries the state)
const BACK=/Image\(painterResource\(R\.drawable\.ic_back\), stringResource\(R\.string\.back_label\),/;
const CHECK=/Image\(painterResource\(R\.drawable\.ic_check\), null,/;
ck('Back: contentDescription is the back_label string, so TalkBack reads the action, not "button"',BACK.test(raw['Page.kt']));
ck('the status check icon has a null description (decorative; the status Label next to it is read)',CHECK.test(raw['HomeScreen.kt']));
ck('Back sits in a 48.dp Box with clickable(role = Role.Button)',/Box\(Modifier\.size\(48\.dp\)[\s\S]{0,220}?clickable\(role = Role\.Button, onClick = back\)/.test(raw['Page.kt']));
const S=['values','values-vi'].map(d=>fs.readFileSync(path.join(res,d,'strings.xml'),'utf8'));
const str=(k,i)=>{const m=new RegExp('<string name="'+k+'">([^<]*)</string>').exec(S[i]);return m&&m[1];};
ck('back_label is a real action word in EN ("'+str('back_label',0)+'") and exists in VI ("'+str('back_label',1)+'")',str('back_label',0)==='Back'&&!!str('back_label',1));
// the "!" cert marker is a glyph, not a button: it clears its semantics so the cert-needed text is read instead
ck('the "!" cert marker clears its semantics (Modifier.clearAndSetSemantics on the Label)',/Label\("!", size = HexTokens\.StatusSp, muted = false, lines = 1, mod = Modifier\.clearAndSetSemantics \{ \}\)/.test(raw['HomeScreen.kt']));
// the only Image inside a clickable is Back, and it is the one with a description
const inClick=f=>{const s=raw[f];return [...s.matchAll(/clickable[\s\S]{0,400}?Image\(painterResource/g)].map(m=>m[0]);};
const clickImgs=files.flatMap(f=>inClick(f).map(m=>f));
ck('Back is the only Image reachable inside a clickable ('+clickImgs.join(', ')+')',clickImgs.length===1&&clickImgs[0]==='Page.kt');
// self-test: the pins above reject the broken shapes, so they cannot pass vacuously
ck('self-test: Back with a null description is rejected',!BACK.test('Image(painterResource(R.drawable.ic_back), null,'));
ck('self-test: the check icon with a description is rejected',!CHECK.test('Image(painterResource(R.drawable.ic_check), stringResource(R.string.back_label),'));
ck('self-test: a third Image call fails the inventory',[...all.matchAll(/Image\(painterResource/g)].length+1!==2);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
