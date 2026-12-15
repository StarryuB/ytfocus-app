// vi-diacritics-render: Vietnamese stacked tone marks (A-circumflex-tilde, E-circumflex-dot, ...) against the line box the app gives them.
// The app does not use a system font: every text style is the bundled Inter variable font (res/font/inter_variable.ttf). This test parses that
// font (python stdlib, no fontTools) and compares the tallest/lowest of the 67 capital Vietnamese glyphs with the line height the source sets
// (lineHeight = size + LineExtraSp). Source and font-metric model; no device, no render. Compose draws text without clipping it to its own line box,
// so the check that matters is the space above the first line of each container that clips (Card / BigButton rounded clip, the scroll column).
const fs=require('fs'),path=require('path'),{spawnSync}=require('child_process');
const root=path.join(__dirname,'..'),ui=path.join(root,'app/src/main/java/com/ytfocus/app/ui');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
const code=s=>s.replace(/\/\*[\s\S]*?\*\//g,m=>m.replace(/[^\n]/g,' ')).split('\n').filter(l=>!/^\s*(import|\/\/|\*)/.test(l)).join('\n');
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));const src=Object.fromEntries(files.map(f=>[f,code(rd(f))]));const all=Object.values(src).join('\n');
let fail=0;const ck=(n,ok,x)=>{if(!ok){fail++;console.log('FAIL',n,x||'');}else console.log('ok',n);};
const PY=`
import struct,sys
d=open(sys.argv[1],'rb').read()
n=struct.unpack('>H',d[4:6])[0];T={}
for i in range(n):
    tag,_,off,ln=struct.unpack('>4sIII',d[12+16*i:28+16*i]);T[tag.decode()]=off
u=lambda f,o:struct.unpack(f,d[o:o+struct.calcsize(f)])
upm=u('>H',T['head']+18)[0];lf=u('>h',T['head']+50)[0];asc,desc,gap=u('>hhh',T['hhea']+4)
co=T['cmap'];nt=u('>H',co+2)[0];sub=None
for i in range(nt):
    p,e,o=u('>HHI',co+4+8*i);f=u('>H',co+o)[0]
    if f==12 and sub is None: sub=(12,co+o)
    if f==4 and (p,e) in((3,1),(0,3)) and (sub is None or sub[0]!=12): sub=(4,co+o)
fmt,so=sub
def gid(c):
    if fmt==12:
        for g in range(u('>I',so+12)[0]):
            s,e,st=u('>III',so+16+12*g)
            if s<=c<=e: return st+c-s
        return 0
    sc=u('>H',so+6)[0]//2;ends=so+14;starts=ends+2*sc+2;dl=starts+2*sc;ro=dl+2*sc
    for i in range(sc):
        e=u('>H',ends+2*i)[0];s=u('>H',starts+2*i)[0]
        if s<=c<=e:
            x=u('>h',dl+2*i)[0];r=u('>H',ro+2*i)[0]
            if r==0: return (c+x)&0xffff
            g=u('>H',ro+2*i+r+2*(c-s))[0];return (g+x)&0xffff if g else 0
    return 0
def loc(g):
    w=2 if lf==0 else 4;f='>H' if lf==0 else '>I'
    a=u(f,T['loca']+g*w)[0];b=u(f,T['loca']+(g+1)*w)[0]
    return (a*2,b*2) if lf==0 else (a,b)
vi='ÀÁẢÃẠĂẰẮẲẴẶÂẦẤẨẪẬĐÈÉẺẼẸÊỀẾỂỄỆÌÍỈĨỊÒÓỎÕỌÔỒỐỔỖỘƠỜỚỞỠỢÙÚỦŨỤƯỪỨỬỮỰỲÝỶỸỴ'
top=-9999;bot=9999;found=0
for ch in vi:
    g=gid(ord(ch))
    if not g: continue
    a,b=loc(g)
    if a==b: continue
    ymin,ymax=u('>hh',T['glyf']+a+4)[0],u('>hh',T['glyf']+a+4)[1]
    ymin=u('>h',T['glyf']+a+4)[0];ymax=u('>h',T['glyf']+a+8)[0]
    found+=1;top=max(top,ymax);bot=min(bot,ymin)
print(upm,asc,desc,top,bot,found)
`;
const fontPath=path.join(root,'app/src/main/res/font/inter_variable.ttf');
ck('the bundled font file exists (the app does not rely on a system font)',fs.existsSync(fontPath));
const r=spawnSync('python3',['-c',PY,fontPath],{encoding:'utf8'});
const [upm,asc,desc,top,bot,found]=(r.stdout||'0 0 0 0 0 0').trim().split(/\s+/).map(Number);
ck('font metrics parsed: all 67 capital Vietnamese letters have glyphs ('+found+')',r.status===0&&found===67,r.stderr);
const em=x=>x/upm;
console.log('Inter: ascent '+em(asc).toFixed(3)+' em, descent '+em(-desc).toFixed(3)+' em, tallest VI mark '+em(top).toFixed(3)+' em, lowest '+em(bot).toFixed(3)+' em');
// --- source: one style source, in Inter, nothing that tightens or trims the line
const th=rd('Theme.kt');
ck('Theme: the app typography is rebuilt in Inter (fontFamily = inter)',/fun TextStyle\.inInter\(\) = copy\(fontFamily = inter/.test(th)&&/R\.font\.inter_variable/.test(th));
const sty=[...all.matchAll(/TextStyle\(([^)]*(?:\([^)]*\)[^)]*)*)\)/g)].map(m=>m[1]);
ck('every app TextStyle( ) names fontFamily = inter ('+sty.length+' styles)',sty.length>=5&&sty.every(s=>/fontFamily = inter/.test(s)));
ck('no letterSpacing, no includeFontPadding, no LineHeightStyle / trim, no baselineShift, no negative or em lineHeight anywhere in ui/',!/letterSpacing|includeFontPadding|LineHeightStyle|LineHeightStyle\.Trim|baselineShift|lineHeight = -|lineHeight = [\d.]+\.em/.test(all));
const lh=[...all.matchAll(/lineHeight = (\([^()]*\)\.sp|[^,)\n]+)/g)].map(m=>m[1].trim());
ck('every lineHeight is (size + HexTokens.LineExtraSp).sp ('+lh.length+' sites)',lh.length>=5&&lh.every(x=>/^\(.*\+ HexTokens\.LineExtraSp\)\.sp$/.test(x)));
const tk=rd('HexTokens.kt');const extra=+(tk.match(/LineExtraSp = (\d+)/)||[])[1];
// --- model: extra leading per size, and the part of the tallest mark that sticks above the line's ascent area
const sizes=[+(tk.match(/TitleSp = (\d+)/)||[])[1],+(tk.match(/CaptionSp = (\d+)/)||[])[1],+(tk.match(/BodySp = (\d+)/)||[])[1],+(tk.match(/ValueSp = (\d+)/)||[])[1],+(tk.match(/StatusSp = (\d+)/)||[])[1],+(tk.match(/InputSp = (\d+)/)||[])[1],+(tk.match(/NoteSp = (\d+)/)||[])[1]];
ck('sizes read from HexTokens (title, caption, body, value, status, input, note)',sizes.every(x=>x>0),sizes.join(','));
const over=sz=>{const line=sz+extra,slack=(line-em(asc-desc)*sz)/2;return em(top)*sz-(em(asc)*sz+slack);};
const under=sz=>{const line=sz+extra,slack=(line-em(asc-desc)*sz)/2;return -em(bot)*sz-(em(-desc)*sz+slack);};
/* The body sizes are the ones that wrap, so their line box must hold Inter's content area. The page title is one
   line (Hex draws it the same way: lineHeight = size + 5, HexSettings.kt line 399-400), and what it spills above its
   line box is covered by the page's top padding, which the check further down measures in dp at font 2.0. */
ck('every body size: the line is at least the font content area (1.21 em), so lines never overlap by design',sizes.slice(1).every(s=>(s+extra)>=em(asc-desc)*s));
const row=sz=>sz+': mark rises '+over(sz).toFixed(2)+' sp above the line top, descender '+under(sz).toFixed(2)+' sp below the bottom';
sizes.forEach(s=>console.log('  '+row(s)));
// worst overshoot at the system font scale 2.0 (dp per sp) must fit in the padding above the first line of each clipping container
const SC=2.0,worst=Math.max(...sizes.map(over))*SC;
/* the tightest vertical padding inside a clipping container is a row's: HexTokens.RowPadDp */
const rowPad=+(tk.match(/RowPadDp = (\d+)/)||[])[1], topPad=+(tk.match(/PageTopDp = (\d+)/)||[])[1], titleSp=+(tk.match(/TitleSp = (\d+)/)||[])[1];
ck('model: worst overshoot at font 2.0 is '+worst.toFixed(2)+' dp, under the '+rowPad+' dp row padding',worst<rowPad);
const pg=src['Page.kt'];
ck('page scroll content starts '+topPad+' dp below the scroll edge (padding(top = HexTokens.PageTopDp.dp) after verticalScroll): the '+titleSp+' sp title mark has '+(topPad-over(titleSp)*SC).toFixed(2)+' dp spare at 2.0',/verticalScroll\([\s\S]{0,600}?\)\s*\.padding\(horizontal = HexTokens\.PageMarginDp\.dp\)\.padding\(top = HexTokens\.PageTopDp\.dp/.test(pg)&&over(titleSp)*SC<topPad);
const hx=src['HexAtoms.kt'];
ck('rows inside a clipped Card keep the '+rowPad+' dp row padding (Entry, Toggle) so a mark never meets the card edge',/heightIn\(min = HexTokens\.RowMinDp\.dp\)\.padding\(horizontal = 16\.dp, vertical = HexTokens\.RowPadDp\.dp\)/.test(hx)&&(hx.match(/vertical = HexTokens\.RowPadDp\.dp/g)||[]).length>=2);
ck('BigButton (rounded clip) centres its text with 8 dp vertical padding inside >= 52 dp',/clip\(RoundedCornerShape[\s\S]{0,400}heightIn\(min = HexTokens\.ButtonMinDp\.dp\)\.padding\(horizontal = 16\.dp, vertical = 8\.dp\)[\s\S]{0,60}contentAlignment = Alignment\.Center/.test(hx)&&+(tk.match(/ButtonMinDp = (\d+)/)||[])[1]>=52);
const clips=Object.entries(src).flatMap(([f,s])=>s.split('\n').map((l,n)=>[f,n+1,l]).filter(x=>/\.clip\(|clipToBounds|drawWithContent/.test(x[2])));
const clipKey=JSON.stringify(clips.map(c=>c[0]).sort());
ck('only 3 clip sites in ui/ (Card column and BigButton in HexAtoms, the 4 dp step bar in SetupScreen): none on text, none new ('+clips.map(c=>c[0]).join(', ')+')',clipKey===JSON.stringify(['HexAtoms.kt','HexAtoms.kt','SetupScreen.kt'])&&!clips.some(c=>/BasicText|Label\(/.test(c[2])));
ck('no Label or text box sets maxHeight or a fixed height (nothing cuts a mark at the line box)',!/Label\([^\n]*(maxHeight|\.height\()|BasicText\([^\n]*(maxHeight|\.height\()/.test(all));
const ft=(tk.match(/FieldPadDp = (\d+)/)||[])[1];
ck('text boxes pad their text '+ft+' dp (>= 8) all round',+ft>=8);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
