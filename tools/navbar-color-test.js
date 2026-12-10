// a11y-navbar-color: minSdk 30, targetSdk 36. From Android 15 (API 35) the bars are edge-to-edge and the system draws the navigation bar; on API 30..34 the theme draws it, and a Material theme without navigationBarColor gives a black bar with white icons whatever the app theme is. Both themes set the navigation bar to the page colour with matching icon contrast.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const res=path.join(R,'app/src/main/res');
const rd=p=>fs.readFileSync(p,'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const gr=rd(path.join(R,'app/build.gradle.kts'));
const min=+(gr.match(/minSdk = (\d+)/)||[])[1];
ck('minSdk '+min+' >= 27 (windowLightNavigationBar exists, so the plain theme file needs no version folder)',min>=27);
for(const [d,light] of [['values','true'],['values-night','false']]){const t=rd(path.join(res,d,'themes.xml'));
  ck(d+': navigationBarColor is @color/page (same as the window)',/android:navigationBarColor">@color\/page</.test(t));
  ck(d+': windowLightNavigationBar='+light+' (icons '+(light==='true'?'dark':'light')+' on the '+(light==='true'?'light':'dark')+' bar)',new RegExp('android:windowLightNavigationBar">'+light+'<').test(t));
  ck(d+': same flag as the status bar icons',new RegExp('windowLightStatusBar">'+light+'<').test(t));
  ck(d+': contrast enforcement left at the system default (3-button bar keeps its scrim)',!/enforceNavigationBarContrast|enforceStatusBarContrast/.test(t));}
// the page colour and its icons: contrast of the icon colour (dark icons on light, light on dark) against the bar
const col=f=>Object.fromEntries([...rd(path.join(res,f)).matchAll(/<color name="(\w+)">#([0-9A-Fa-f]{6})</g)].map(m=>[m[1],parseInt(m[2],16)]));
const lum=c=>{const ch=v=>{v/=255;return v<=0.03928?v/12.92:((v+0.055)/1.055)**2.4};return 0.2126*ch(c>>16&255)+0.7152*ch(c>>8&255)+0.0722*ch(c&255)};
const ratio=(a,b)=>{const x=lum(a),y=lum(b);return (Math.max(x,y)+0.05)/(Math.min(x,y)+0.05)};
for(const [f,icon] of [['values/colors.xml',0x000000],['values-night/colors.xml',0xFFFFFF]]){const c=col(f);const r=ratio(icon,c.page);ck(f+': system icon (#'+icon.toString(16).padStart(6,'0')+') on the page colour is '+r.toFixed(2)+':1 (>= 3)',r>=3);}
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
