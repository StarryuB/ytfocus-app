/* Parser test for heap-probe-parse.js on SYNTHETIC text shaped like `dumpsys meminfo` (written from memory, not captured from a device). */
const assert = require('assert');
const { parseMeminfo, report } = require('./heap-probe-parse.js');
const sample = `Applications Memory Usage (in Kilobytes):
Uptime: 1000 Realtime: 1000

** MEMINFO in pid 12345 [com.ytfocus.app] **
                   Pss  Private  Private  SwapPss      Rss     Heap     Heap     Heap
                 Total    Dirty    Clean    Dirty    Total     Size    Alloc     Free
                ------   ------   ------   ------   ------   ------   ------   ------
  Native Heap    20000    19900       50        0    20500    30000    21000     9000
  Dalvik Heap    30000    29000      100        0    31000    65536    52000    13536
 Dalvik Other     1000      900        0        0     1200
        Stack      300      300        0        0      310

 App Summary
                       Pss(KB)                        Rss(KB)
                        ------                         ------
           Java Heap:    29100                          31000
         Native Heap:    19900                          20500
                Code:     5000                           9000
               Stack:      300                            310
            Graphics:        0                              0

           TOTAL PSS:   120000            TOTAL RSS:   150000       TOTAL SWAP PSS:        0

 Objects
               Views:        0         ViewRootImpl:        0
         Local Binders:       12        Proxy Binders:       30
     OpenSSL Sockets:        7
`;
const o = parseMeminfo(sample);
assert.strictEqual(o.javaHeapKb, 29100); assert.strictEqual(o.nativeHeapKb, 19900);
assert.strictEqual(o.dalvikSizeKb, 65536); assert.strictEqual(o.dalvikAllocKb, 52000); assert.strictEqual(o.dalvikFreeKb, 13536);
assert.strictEqual(o.nativeAllocKb, 21000); assert.strictEqual(o.totalPssKb, 120000); assert.strictEqual(o.openSslSockets, 7);
/* 7-column older layout: no Rss column */
const old = sample.replace('Dalvik Heap    30000    29000      100        0    31000    65536    52000    13536', 'Dalvik Heap    30000    29000      100        0    65536    52000    13536');
assert.strictEqual(parseMeminfo(old).dalvikAllocKb, 52000);
/* report */
const mk = (phase, tabs, alloc, th, fd) => JSON.stringify({ phase, tabs, dalvikAllocKb: alloc * 1024, dalvikSizeKb: 200 * 1024, nativeAllocKb: 20 * 1024, totalPssKb: 100 * 1024, threads: th, fds: fd });
const rep = report([mk('baseline', 0, 30, 120, 150), mk('tabs', 20, 90, 900, 800), mk('after', 0, 35, 130, 155)], 256);
assert.ok(/PASS java alloc peak 90.0 MiB vs 102.4 MiB/.test(rep), rep);
assert.ok(/PASS threads peak 900 vs 1000/.test(rep)); assert.ok(/PASS fds peak 800 vs 1008/.test(rep));
assert.ok(/PASS java alloc after closing the tabs minus baseline: 5.0 MiB/.test(rep), rep);
const bad = report([mk('baseline', 0, 30, 120, 150), mk('tabs', 20, 120, 1100, 1100)], 256);
assert.ok(/FAIL java alloc peak/.test(bad) && /FAIL threads/.test(bad) && /FAIL fds/.test(bad), bad);
console.log('heap-probe-parse: ok (synthetic input only)');
