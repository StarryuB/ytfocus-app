const fs=require('fs'),zlib=require('zlib');
const [i,o]=process.argv.slice(2);
let h=fs.readFileSync(i,'utf8').replace(/<script[\s\S]*?<\/script>/gi,'').replace(/<style[\s\S]*?<\/style>/gi,'').replace(/<link[^>]*>/gi,'').replace(/<noscript[\s\S]*?<\/noscript>/gi,'').replace(/(<html[^>]*?)\sclass="[^"]*"/i,'$1').replace(/\sstyle="[^"]*"/g,'');
fs.writeFileSync(o,zlib.gzipSync(h,{level:9}));console.log(o,h.length,fs.statSync(o).size);
