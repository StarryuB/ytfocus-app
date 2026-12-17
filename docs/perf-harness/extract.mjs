/* Cut real card markup out of a capture, so the scroll harness replays cards that cost what real cards cost.
 * Usage: node extract.mjs   (HOME_CAPTURE overrides the capture path) */
import fs from 'node:fs';
import zlib from 'node:zlib';

const CAP = process.env.HOME_CAPTURE || '/tmp/m80/tests/dom-regression/fixtures/home-desktop.html.gz';
const OUT = process.env.CARDS_OUT || '/tmp/perf80/cards.json';
const html = zlib.gunzipSync(fs.readFileSync(CAP)).toString();
const parts = html.split(/(?=<ytd-rich-item-renderer)/).slice(1);
const cards = [];
for (const p of parts) {
  const end = p.indexOf('</ytd-rich-item-renderer>');
  if (end < 0) continue;
  const c = p.slice(0, end + 26);
  if (c.length > 1500 && c.length < 40000) cards.push(c);
}
const uniq = [...new Set(cards)];
fs.mkdirSync(OUT.replace(/\/[^/]+$/, ''), {recursive: true});
fs.writeFileSync(OUT, JSON.stringify(uniq.slice(0, 40)));
console.log('cards', uniq.length, 'kept', Math.min(40, uniq.length), 'avg bytes', Math.round(uniq.reduce((a, c) => a + c.length, 0) / uniq.length));
