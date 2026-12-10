// Fuzz/probe of PageInjector.splice + headClose. JS PORT (replica) of the Kotlin in
// app/src/main/java/com/ytfocus/app/inject/PageInjector.kt (read at 0cca076); the JVM could not be run (gradle paused).
// Oracle: parse5 via jsdom. A page is OK when the payload lands in <head>, its script runs, and a doctype page stays in standards mode.
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');

import { splice as spliceFixed, headClose } from './splice-replica.mjs';   // line-by-line port of the current Kotlin (see splice-vectors-gen.mjs)
const FIXED = true; const splice = spliceFixed;
const PAY = '<style id="ytf-css">x{}</style><script id="ytf-js">window.__ran=1</script>';
const cases = [
  ['control: normal page', '<!doctype html><html><head><title>t</title></head><body>b</body></html>'],
  ['control: </head> inside inline script', '<!doctype html><html><head><script>var s="</head>";</script></head><body></body></html>'],
  ['control: </head> in comment', '<!doctype html><html><head><!-- </head> --></head><body></body></html>'],
  ['control: no </head>, doctype kept first', '<!doctype html><html><body>b</body></html>'],
  ['uppercase tags', '<!DOCTYPE html><HTML><HEAD><TITLE>t</TITLE></HEAD><BODY></BODY></HTML>'],
  ['BOM + doctype, no </head>', '\uFEFF<!doctype html><html><body>b</body></html>'],
  ['comment before doctype, no </head>', '<!-- c --><!doctype html><html><body>b</body></html>'],
  ['BOM + doctype with </head>', '\uFEFF<!doctype html><html><head></head><body></body></html>'],
  ['comment <!--> in head', '<!doctype html><html><head><!--><title>t</title></head><body><!-- x --></body></html>'],
  ['comment closed by --!>', '<!doctype html><html><head><!-- a --!><title>t</title></head><body><!-- x --></body></html>'],
  ['script string "<!--" then </script>, </head> after (control)', '<!doctype html><html><head><script>var a="<!--";</script></head><body></body></html>'],
  ['double-escaped closes, then real </head>', '<!doctype html><html><head><script><!--<script>x</script>y</script></head><body><!-- z --></body></html>'],
  ['escaped by <!-- and closed by -->', '<!doctype html><html><head><script><!--\nvar a=1;\n--></script></head><body></body></html>'],
  ['double-escaped script holds </head>' /* needs a script-data state machine: not fixed */, '<!doctype html><html><head><script><!--<script>var a=1;</script>"</head>";</script></head><body></body></html>'],
  ['<!--> empty comment in head', '<!doctype html><html><head><!--><title>t</title></head><body><!-- x --></body></html>'],
  ['<!---> empty comment in head', '<!doctype html><html><head><!---><title>t</title></head><body></body></html>'],
  ['<?pi </head> ?> bogus comment', '<!doctype html><html><head><?xml </head></head><body></body></html>'],
  ['<!x </head>> bogus comment', '<!doctype html><html><head><!x </head></head><body></body></html>'],
  ['</div title="</head>"> end tag attrs', '<!doctype html><html><head></div title="</head>"></head><body></body></html>'],
  ['</ x </head>> bogus end tag', '<!doctype html><html><head></ x </head></head><body></body></html>'],
  ['</head with nbsp', '<!doctype html><html><head></head\u00A0><body></body></html>'],
  ['</head/>', '<!doctype html><html><head></head/><body></body></html>'],
  ['noembed holds </head>, no real one', '<!doctype html><html><body><noembed></head></noembed></body></html>'],
  ['xmp holds </head>, no real one', '<!doctype html><html><body><xmp></head></xmp></body></html>'],
  ['iframe text holds </head>, no real one', '<!doctype html><html><body><iframe></head></iframe></body></html>'],
  ['unterminated quote in attribute', '<!doctype html><html><head><meta content="x></head><body></body></html>'],
  ['attr with > in quoted value', '<!doctype html><html><head><meta content="a>b"></head><body></body></html>'],
  ['two <head>, </head> between', '<!doctype html><html><head></head><head></head><body></body></html>'],
  ['no head, no doctype', '<html><body>b</body></html>'],
  ['empty', ''],
];
let bad = 0;
for (const [name, html] of cases) {
  const out = FIXED ? spliceFixed(html, PAY) : splice(html, PAY);
  const dom = new JSDOM(Buffer.from(out, 'utf8'), { contentType: 'text/html; charset=utf-8', runScripts: 'dangerously' });
  const d = dom.window.document;
  const css = d.getElementById('ytf-css'), js = d.getElementById('ytf-js');
  const inHead = !!css && css.parentNode === d.head;
  const ran = dom.window.__ran === 1;
  const hadDoctype = /^[\s\uFEFF]*(<!--[\s\S]*?-->\s*)*<!doctype/i.test(html);
  const std = !hadDoctype || d.compatMode === 'CSS1Compat';
  const ok = inHead && ran && std;
  const known = false;
  if (!ok && !known) bad++;
  console.log((ok ? 'PASS ' : known ? 'KNOWN-UNFIXED ' : 'FAIL ') + name + (ok ? '' : `  [inHead=${inHead} ran=${ran} standards=${std}${js ? '' : ' (script element gone)'}]`));
}
console.log(bad ? `html-splice: ${bad} FAIL of ${cases.length}` : 'html-splice: all pass');
process.exit(bad ? 1 : 0);
