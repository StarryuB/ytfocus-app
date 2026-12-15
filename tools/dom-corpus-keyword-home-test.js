/* CI entry: one keyword case on the mobile home feed the corpus used to lack.
 * Until now every home capture was the first-open shell (0 cards), so the keyword
 * layer was never measured on a real mobile feed. This capture was taken in a real
 * mobile Chromium viewport (iPhone UA, 390x844) after scrolling until the feed
 * rendered, and the case below runs the real injection.js on it.
 * Run: node tools/dom-corpus-keyword-home-test.js */
const C = require('../tests/dom-corpus/lib/corpus');
const H = require('../tests/dom-corpus/lib/harness');

let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };

const row = C.rows().find(r => r.file.indexOf('home-root-m20-') >= 0);

(async () => {
  ok(!!row, 'the mobile home capture with a real feed is in the corpus');
  if (!row) { console.log('FAIL dom-corpus-keyword-home'); process.exit(1); }

  const before = C.makeDom(row).window.document;
  const cardsBefore = [...H.cards(before)];
  ok(cardsBefore.length >= 20, 'capture holds at least 20 cards: ' + cardsBefore.length);

  /* The keyword is taken from the page itself: the longest word of the first card's
     title. Nothing is hardcoded, so a re-capture with different videos still tests. */
  const firstTitle = H.cardText(cardsBefore[0]).title || '';
  const kw = (firstTitle.split(/\s+/).map(w => H.norm(w).replace(/[^\p{L}\p{N}]/gu, '')).find(w => w.length >= 5)) || '';
  ok(kw.length >= 5, 'keyword taken from the page text: "' + kw + '"');
  if (kw.length < 5) { console.log('FAIL dom-corpus-keyword-home'); process.exit(1); }

  const run = await H.runInjection(row, { keywords: [kw] }, { settle: 300 });
  const doc = run.doc;
  const cards = [...H.cards(doc)];
  const hidden = new Set([...doc.querySelectorAll('.ytf-keyword-hidden')]);
  const kwNorm = H.norm(kw);
  const should = c => { const t = H.cardText(c); return H.norm(t.title).includes(kwNorm) || H.norm(t.channel).includes(kwNorm); };
  const expected = cards.filter(should);
  const missed = expected.filter(c => !H.cardHidden(c, hidden));
  const wrong = cards.filter(c => H.cardHidden(c, hidden) && !should(c));

  ok(expected.length >= 1, 'the keyword appears in at least one card (' + expected.length + ' of ' + cards.length + ')');
  ok(expected.length < cards.length, 'and not in every card, so the case can fail');
  ok(missed.length === 0, 'every card whose own text carries the keyword is hidden: ' + (missed.length ? 'missed ' + missed.length + ' ("' + H.cardText(missed[0]).title.slice(0, 50) + '")' : 'none missed'));
  ok(wrong.length === 0, 'no card without the keyword is hidden: ' + (wrong.length ? 'hid ' + wrong.length + ' ("' + H.cardText(wrong[0]).title.slice(0, 50) + '")' : 'none hidden'));

  const app = doc.querySelector('ytm-app');
  ok(!!app && !hidden.has(app) && !H.isInsideAny(app, hidden), 'the app root stays');
  const box = doc.querySelector('input#search, ytm-searchbox, form[action*="results"]');
  ok(!box || (!hidden.has(box) && !H.isInsideAny(box, hidden)), 'the search box stays');

  ok(run.errors.length === 0, 'injection.js ran without errors' + (run.errors.length ? ': ' + run.errors[0] : ''));

  if (bad) { console.log('FAIL dom-corpus-keyword-home ' + bad); process.exit(1); }
  console.log('PASS dom-corpus-keyword-home ' + cards.length + ' cards, keyword "' + kw + '", ' + expected.length + ' hidden');
})();
