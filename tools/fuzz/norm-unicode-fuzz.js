// Seeded: injection.js norm() (JS, node/V8) vs NormReplica.java (Java replica of Kotlin JsonFilter.norm, JVM). Unicode specials: Kelvin, dotted I, sharp s, ligatures, combining, RTL, ZWJ, controls.
// Usage: node tools/fuzz/norm-unicode-fuzz.js <repo> <seed> <cases> ; needs javac/java. Synthetic strings. NOT Kotlin, NOT Android ICU.
const fs=require('fs'),path=require('path'),cp=require('child_process'),os=require('os');
const root=process.argv[2]||'.',seed=+(process.argv[3]||1),N=+(process.argv[4]||50000);
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'),b=src.indexOf('function onChannelPage');
const f=new Function('var CFG={keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};function arr(x){return Array.isArray(x)?x:[]}var location={pathname:"/"};'+src.slice(a,b)+';return {norm};')();
let st=seed>>>0||1;const rnd=n=>{st^=st<<13;st>>>=0;st^=st>>>17;st^=st<<5;st>>>=0;return st%n;};
const SP=[0x212A,0x212B,0x2126,0x130,0x131,0xDF,0x1E9E,0x3C2,0x3A3,0x3C3,0xFB00,0xFB01,0xFB03,0xFB06,0x1C4,0x1C5,0x1C8,0x132,0x149,0x17F,0x1F0,0x390,0x3B0,0x587,0x1E96,0x1E9A,0x2160,0x2460,0xFF21,0xFF41,0x1D400,0x1D41A,0x1D7CE,
 0x300,0x301,0x302,0x303,0x309,0x323,0x328,0x338,0x34F,0x20D0,0x3099,0x309A,0x93C,0xE31,0x5BF,0x64B,0x654,0x1AB0,0x1DC0,0xFE00,0xFE0F,0xE0100,
 0x5D0,0x5E9,0x627,0x628,0x644,0x200E,0x200F,0x202A,0x202B,0x202C,0x202D,0x202E,0x2066,0x2067,0x2068,0x2069,0x61C,
 0x200B,0x200C,0x200D,0x2060,0xFEFF,0xAD,0x180E,0x1F468,0x1F469,0x1F466,0x1F3FB,0x2764,0x1F600,
 0x20,0x9,0xA,0xB,0xC,0xD,0x1C,0x1D,0x1E,0x1F,0x85,0xA0,0x1680,0x2000,0x2003,0x200A,0x2028,0x2029,0x202F,0x205F,0x3000,0x0,0x7F,0x2018,0x2019,0x201B,0x201C,0x201D,0x201F,0x2032,0x111,0x110,0xF0,0xD0,
 0xAC00,0x1100,0x1161,0x11A8,0x3042,0x304B,0x3099,0xFF76,0xFF9E,0x0E01,0x0E49,0x0915,0x093C,0x1E00,0xC5,0xE9,0x65,0x41,0x61,0x6B,0x4B,0x73,0x53,0x69,0x49,0x1ECD,0x1EA0,0x1EA1];
const rcp=()=>{const k=rnd(10);if(k<7)return SP[rnd(SP.length)];if(k<9)return 0x20+rnd(0x5E);/* BMP only plus fixed old astral blocks: the JDK (Unicode 15) and V8 differ on newly assigned planes, an environment gap not an app bug */let c=rnd(0x10000);if(c>=0xD800&&c<0xE000)c=0x41;if(c>=0xE000&&c<0xF900)c=0x42;return c;};
const cases=[];for(let i=0;i<N;i++){const L=1+rnd(i%7==0?24:8);let s='';for(let j=0;j<L;j++)s+=String.fromCodePoint(rcp());cases.push(s);}
const hex=s=>{let h='';for(let i=0;i<s.length;i++)h+=s.charCodeAt(i).toString(16).padStart(4,'0');return h;};
const dir=fs.mkdtempSync(path.join(os.tmpdir(),'nf'));fs.writeFileSync(dir+'/in.txt',cases.map(hex).join('\n')+'\n');
const here=__dirname;cp.execFileSync('javac',['-d',dir,path.join(here,'NormReplica.java')]);cp.execFileSync('java',['-cp',dir,'NormReplica',dir+'/in.txt',dir+'/out.txt']);
const outs=fs.readFileSync(dir+'/out.txt','ascii').split('\n');let diffs=0;const kinds={};
const esc=s=>[...s].map(c=>{const p=c.codePointAt(0);return p>=32&&p<127?c:'\\u{'+p.toString(16)+'}'}).join('');
let skipped=0;for(let i=0;i<N;i++){if(outs[i]==='SKIP'){skipped++;continue;}const js=f.norm(cases[i]);if(hex(js)!==outs[i]){diffs++;if(diffs<=15)console.log('DIFF in='+esc(cases[i])+' js='+esc(js)+' java='+esc(String.fromCharCode(...(outs[i].match(/.{4}/g)||[]).map(h=>parseInt(h,16)))));}}
console.log('seed',seed,'cases',N,'diffs',diffs,'skipped(unassigned in JDK)',skipped);fs.rmSync(dir,{recursive:true});process.exit(diffs?1:0);
