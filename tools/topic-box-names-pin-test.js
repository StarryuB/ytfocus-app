/* The three boxes of the Topic editor have no accessible name of their own, on purpose and for now (docs/A11Y.md, 2026-12-10).
   TalkBack reads each one as "edit box" with no name: the caption is a Section heading above the Card, which is its own stop, and
   the editable node is a merge boundary, so wrapping caption+card in a merged parent leaves the box unnamed. The only real fix
   in Compose draws the caption inside the field's decoration box, which moves it from above the card into the card: a visible
   layout change on a page whose layout was already approved, so it waits for the owner. Nobody may "fix" this by hanging a
   contentDescription on an editable node - that fakes a name for a text field and reads the wrong thing while typing.
   This pin holds the current shape until that decision is made. Run: node tools/topic-box-names-pin-test.js */
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const R = p => fs.readFileSync(path.join(root, p), 'utf8');
const ui = R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
const doc = R('docs/A11Y.md');
let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };

/* 1. the field helper is private and never names itself */
ok(/private fun Field\(/.test(ui), 'Field() is private to the Topic editor');
ok(!/contentDescription/.test(ui), 'no contentDescription is hung on any editable node in the file');

/* 2. each caption is a Section above its own Card: two nodes, not one */
for (const [key, title] of [['topic_name', 'name'], ['topic_keywords', 'keywords'], ['topic_channels', 'channels']]) {
  const sec = 'Section(stringResource(R.string.' + key + '))';
  ok(ui.includes(sec), 'the ' + title + ' box still sits under its own Section heading (' + key + ')');
  const card = new RegExp('Section\\(stringResource\\(R\\.string\\.' + key + '\\)\\)\\s*\\{\\s*Card \\{ Field\\(stringResource\\(R\\.string\\.' + key + '\\)');
  ok(card.test(ui), 'the ' + title + ' caption is drawn outside the field, not inside it');
}

/* 3. the field's decoration box draws only the field itself (a caption there would be the layout change) */
const deco = (ui.match(/decorationBox = \{ inner ->[\s\S]*?\}\)/) || [''])[0];
ok(deco.length > 0, 'BasicTextField keeps an explicit decorationBox');
ok(/inner\(\)/.test(deco) && !/Label\(/.test(deco), 'the decoration box draws inner() only, no caption inside the field');

/* 4. the open item stays written down with its reason, so the pin and the doc cannot drift apart */
ok(/## The three boxes of the Topic editor have no name of their own/.test(doc), 'docs/A11Y.md keeps the open item');
ok(/decoration box/.test(doc) && /waiting for that decision/.test(doc), 'the doc still says why it is open and what the fix costs');

console.log(bad ? 'FAIL topic-box-names-pin: ' + bad : 'PASS topic-box-names-pin');
process.exit(bad ? 1 : 0);
