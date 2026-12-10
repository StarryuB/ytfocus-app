// license-notices: the APK carries the licenses of the libraries it ships (BouncyCastle, SLF4J, AndroidX/Compose/Kotlin under Apache-2.0), next to the Hex and Inter notices. Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const p=path.join(R,'app/src/main/assets/licenses/third-party.txt');
const t=fs.existsSync(p)?fs.readFileSync(p,'utf8'):'';
ck('third-party.txt exists and is not empty',t.length>5000);
const gradle=fs.readFileSync(path.join(R,'app/build.gradle.kts'),'utf8'),toml=fs.readFileSync(path.join(R,'gradle/libs.versions.toml'),'utf8');
const used=[...gradle.matchAll(/implementation\(libs\.([\w.]+)\)/g)].map(m=>m[1].replace(/\./g,'-'));
ck('scanned the implementation dependencies',used.length>=8);
const has=(re)=>re.test(t);
const need={'bcprov-jdk18on':/Bouncy Castle/,'bcpkix-jdk18on':/bcpkix/,'slf4j-nop':/SLF4J/};
for(const k of Object.keys(need)) if(used.includes(k)) ck('notice for '+k,has(need[k]));
ck('every implementation dependency is covered by a notice',used.every(k=>need[k]||/^androidx-/.test(k)));
ck('no notice for a library that is not a dependency (timber)',used.includes('timber')||!has(/Timber/));
ck('Apache-2.0 text is included for AndroidX, Compose, Kotlin',has(/Apache License\s+Version 2\.0, January 2004/)&&has(/AndroidX/)&&has(/Kotlin/));
ck('Bouncy Castle copyright line and MIT text',has(/Copyright \(c\) 2000-2023 The Legion of the Bouncy Castle Inc\./)&&has(/Permission is hereby granted, free of charge/));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
