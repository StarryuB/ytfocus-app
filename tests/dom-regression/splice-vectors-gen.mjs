// Writes tests/fixtures/splice-vectors.json from the replica; SpliceVectorsTest.kt (app/src/test/.../inject) checks the Kotlin against the same file.
// Run: node tests/dom-regression/splice-vectors-gen.mjs            (writes)   |   --check   (fails when the file is stale)
import { writeFileSync, readFileSync } from 'node:fs';
import { splice, headClose, doctypeEnd, utf8Rewritable } from './splice-replica.mjs';
const HERE = new URL('.', import.meta.url).pathname;
const OUT = HERE + '../fixtures/splice-vectors.json';
const D = '<!doctype html>';
const hand = [
  '', '<html><body>b</body></html>', D + '<html><head><title>t</title></head><body></body></html>',
  D + '<html><head><script>var s="</head>";</script></head><body></body></html>',
  D + '<html><head><!-- </head> --></head><body></body></html>',
  '\uFEFF' + D + '<html><body>b</body></html>', '\uFEFF<body>x', '<!-- c -->' + D + '<html><body></body></html>',
  '\uFEFF' + D + '<html><head></head><body></body></html>',
  D + '<html><head><!--><title>t</title></head><body><!-- x --></body></html>',
  D + '<html><head><!---><title>t</title></head><body></body></html>',
  D + '<html><head><!-- a --!><title>t</title></head><body><!-- x --></body></html>',
  D + '<html><head><!-- a --!></head><body></body></html>',
  D + '<html><head><script><!--<script>x</script>y</script></head><body><!-- z --></body></html>',
  D + '<html><head><script><!--\nvar a=1;\n--></script></head><body></body></html>',
  D + '<html><head><script><!--<script>var a=1;</script>"</head>";</script></head><body></body></html>',
  D + '<html><head><script>var a="<!--";</script></head><body></body></html>',
  D + '<html><head></head/><body></body></html>', D + '<html><head></head\u00A0><body></body></html>', D + '<html><head></HEAD ><body></body></html>',
  D + '<html><body><noembed></head></noembed></body></html>', D + '<html><body><xmp></head></xmp></body></html>',
  D + '<html><body><iframe></head></iframe></body></html>', D + '<html><body><noframes></head></noframes></body></html>',
  D + '<html><body><textarea></head></textarea></body></html>', D + '<html><head><title></head></title></head></html>',
  D + '<html><head><meta content="x></head><body></body></html>', D + '<html><head><meta content="a>b"></head><body></body></html>',
  D + '<html><head></head><head></head><body></body></html>',
  D + '<html><head><?xml </head></head><body></body></html>', D + '<html><head><!x </head></head></html>',
  D + '<html><head><![CDATA[ </head> ]]></head></html>', D + '<html><head></ x </head></head></html>',
  D + '<html><head></div title="</head>"></head></html>', D + '<html><head></div></head></html>', D + '<html><head></></head></html>',
  D + '<html><head></ ></head></html>', D + '<html><head><a b=</head>><body>', D + '<html><head><a b= "</head>"></head>',
  D + '<html><head><scripts>x</head></scripts></head>', D + '<html><head><script/>x</head></script></head>',
  D + '<html><head><SCRIPT >a</ScRiPt ></head>', D + '<html><head><script>a</script', D + '<html><head><style>a{}</style></head>',
  '<!-- unterminated', '<!--->', D, D + '<!-- c', '<!-- c ' + D, '  \n\t' + D + '<p>', '<!DOCTYPE', '<', '</', '</head', '<head', '</head>',
  D + '<html><head><meta charset=utf-8><custom-style></custom-style></head><body></body></html>',
  D + '<html><head><title>t</title><link rel=a><iron-iconset-svg name=x><svg></svg></iron-iconset-svg><meta name=v></head><body></body></html>',
  D + '<html><head><noscript><div>x</div></noscript><meta></head><body></body></html>',
  D + '<html><head><noscript><div>x</div><meta></head><body></body></html>',
  D + '<html><head><template><div>x</div><template><p>y</p></template><b>z</b></template><meta></head><body></body></html>',
  D + '<html><head><meta><div>x</div></head><body></body></html>', D + '<html><head><meta><div>x</div><body></body></html>',
  D + '<html><head>-<meta><div>x</div></head><body></body></html>', D + '<html><meta><div>x</div></head><body></body></html>',
  D + '<html><head><style>a{}</style><SCRIPT>1</SCRIPT><base href=/><x-y></x-y></head><body></body></html>',
  D + '<html><head><head><meta><html lang=en><span></span></head><body></body></html>', D + '<html><head><meta><headx></headx></head>',
  '\u2028' + D + '<p>', '\uFEFF\uFEFF' + D, D + '\uFEFF</head>',
];
let seed = 12345; const rnd = n => { seed = (seed * 1103515245 + 12345) & 0x7fffffff; return seed % n; };
const frag = ['<!--', '-->', '--!>', '<!-->', '<!--->', '<script>', '<script', '</script>', '</script', '<style>', '</style>', '<title>', '</title>', '<xmp>', '</xmp>', '<iframe>', '</iframe>',
  '<noembed>', '</noembed>', '<textarea>', '</textarea>', '</head>', '</head', '</HEAD >', '<head>', '<html>', '<body>', '</body>', '<p class="a>b">', '<a href=\'</head>\'>', '<a b=', '"', "'", '=', '>',
  '<?', '<!x', '</ ', '</a ', '</', '<', ' ', '\n', '\uFEFF', '\u00A0', 'x', '-', '--', D, '<![CDATA[', ']]>', '<meta charset=utf-8>', '/', '<scripts>'];
const fuzz = [];
for (let n = 0; n < 600; n++) { let s = ''; const k = 1 + rnd(9); for (let j = 0; j < k; j++) s += frag[rnd(frag.length)]; fuzz.push(s); }
const PAY = '<style id="ytf-css">x{}</style><script id="ytf-js">window.__ran=1</script>';
const splices = [...hand, ...fuzz].map(html => ({ html, headClose: headClose(html), doctypeEnd: doctypeEnd(html), splice: splice(html, PAY) }));
const b = (...a) => Buffer.from(a);
const enc = (s, e = 'utf8') => Buffer.from(s, e);
const bodies = [
  ['utf8 plain', 'text/html', enc('<!doctype html><html><body>nhạc</body></html>')],
  ['utf8 header', 'text/html; charset=utf-8', enc('<html>nhạc')], ['UTF8 header quoted', 'text/html; charset="UTF8"', enc('<html>')], ['ascii header', 'text/html;charset=us-ascii', enc('<html>')],
  ['latin1 header', 'text/html; charset=iso-8859-1', enc('<html>')], ['gbk header', 'text/html; charset=gbk', enc('<html>')],
  ['meta gbk, no header', 'text/html', enc('<meta charset="gbk"><p>')], ['meta shift_jis unquoted', 'text/html', enc('<meta charset=shift_jis>')],
  ['meta http-equiv iso-8859-1', 'text/html', enc('<meta http-equiv="Content-Type" content="text/html; charset=iso-8859-1">')],
  ['meta utf-8', 'text/html', enc('<meta charset=utf-8>')], ['meta UTF8 single-quoted', 'text/html', enc("<meta charset='UTF8'>")],
  ['meta gbk but header utf-8 (header wins)', 'text/html; charset=utf-8', enc('<meta charset="gbk">')],
  ['meta gbk after 2048 bytes', 'text/html', Buffer.concat([enc('<html>' + ' '.repeat(2100)), enc('<meta charset="gbk">')])],
  ['meta gbk starts before 2048 ends after', 'text/html', Buffer.concat([enc('<html>' + ' '.repeat(2030)), enc('<meta charset="gbk">')])],
  ['meta charset= with space', 'text/html', enc('<meta  charset = "gbk" >')], ['meta uppercase', 'text/html', enc('<META CHARSET=BIG5>')],
  ['bare charset in a <p>, not meta', 'text/html', enc('<p>charset=gbk</p>')],
  ['invalid utf8 byte', 'text/html', b(0x3c, 0x70, 0x3e, 0xff, 0x3c, 0x2f, 0x70, 0x3e)], ['truncated 2-byte seq', 'text/html', b(0x3c, 0xc3)],
  ['overlong C0 80', 'text/html', b(0xc0, 0x80)], ['surrogate ED A0 80', 'text/html', b(0xed, 0xa0, 0x80)], ['4-byte emoji', 'text/html', enc('<p>🎮</p>')],
  ['UTF-8 BOM', 'text/html', Buffer.concat([b(0xef, 0xbb, 0xbf), enc('<p>x')])],
  ['UTF-16LE BOM', 'text/html', b(0xff, 0xfe, 0x3c, 0x00)], ['UTF-16BE BOM', 'text/html', b(0xfe, 0xff, 0x00, 0x3c)], ['empty', 'text/html', Buffer.alloc(0)], ['one byte', 'text/html', b(0x41)],
  ['no ctype', '', enc('<html>')], ['charset in ctype with ; after', 'text/html; charset=utf-8; boundary=x', enc('<html>')],
];
const utf8 = bodies.map(([name, ctype, body]) => ({ name, ctype, bodyB64: body.toString('base64'), rewritable: utf8Rewritable(ctype, new Uint8Array(body)) }));
const out = JSON.stringify({ _: 'GENERATED by tests/dom-regression/splice-vectors-gen.mjs from splice-replica.mjs. Do not edit by hand.', payload: PAY, splices, utf8 }, null, 0).replace(/\},\{/g, '},\n{');
if (process.argv.includes('--check')) { const cur = readFileSync(OUT, 'utf8'); if (cur !== out + '\n') { console.error('splice-vectors.json is stale'); process.exit(1); } console.log('splice-vectors.json up to date'); }
else { writeFileSync(OUT, out + '\n'); console.log('wrote', splices.length, 'splice and', utf8.length, 'utf8 vectors'); }
