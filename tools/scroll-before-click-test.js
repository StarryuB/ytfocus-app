// scroll-before-click: a UI test must bring a node into view before it taps it. A click whose centre
// falls outside the test window is injected and then dropped: nothing receives it, no error is raised,
// and the test only passes because the target happened to be on screen. That is how the Hex page rhythm
// in PR #9 turned KeywordsHelpTest red on main while the app itself was right: the "Keyword syntax" row
// moved to y=1303..1407 px in a 1280 px window, so the tap landed nowhere.
// So every .performClick()/.performTouchInput in a test must sit in a statement that first scrolls the
// same node (.performScrollTo()/.performScrollToNode()), or the statement must say why it cannot:
// `// noscroll: <reason>` (a dialog or a surface with no scrollable ancestor).
// Text entry is not checked: performTextInput/performTextReplacement invoke a semantics action and
// fail loudly when the node is missing, so a node off screen cannot pass quietly.
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const TEST_ROOTS = ['app/src/test/java', 'app/src/androidTest/java'];
const CALL = /\.perform(?:Click|TouchInput)\s*[({]/;
const GUARD = /\.performScrollTo(?:Node)?\s*\(/;
const ESCAPE = /\/\/\s*noscroll:/i;

function walk(dir, out) {
  if (!fs.existsSync(dir)) return out;
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, out); else if (e.name.endsWith('.kt')) out.push(p);
  }
  return out;
}

/* A "(" inside a string literal or a comment must not unbalance the statement split. */
function bare(line) {
  return line.replace(/"(?:\\.|[^"\\])*"/g, '""').replace(/\/\/.*$/, '');
}

/* One Kotlin statement per entry, with the line it starts on: a chained call may span several lines. */
function statements(src) {
  const out = []; let buf = '', depth = 0, start = 1;
  const lines = src.split('\n');
  /* a line that starts with "." continues the call above it even at depth 0 */
  const continues = t => /^\s*(\?\.|!!\.|\.)/.test(t);
  for (let i = 0; i < lines.length; i++) {
    if (!buf) start = i + 1;
    buf += (buf ? '\n' : '') + lines[i];
    for (const ch of bare(lines[i])) {
      /* only brackets continue a statement: a "{ ... }" body holds several statements, one per line */
      if (ch === '(' || ch === '[') depth++;
      else if (ch === ')' || ch === ']') depth--;
    }
    if (depth <= 0 && !(i + 1 < lines.length && continues(lines[i + 1]))) {
      out.push({ text: buf, line: start }); buf = ''; depth = 0;
    }
  }
  if (buf.trim()) out.push({ text: buf, line: start });
  return out;
}

/* files: [{name, src}] -> ["name:line: message"] */
function scan(files) {
  const bad = [];
  for (const f of files) {
    for (const s of statements(f.src)) {
      const code = bare(s.text);          /* a call written inside a string literal is not a call */
      if (!CALL.test(code)) continue;
      if (GUARD.test(code)) continue;
      if (ESCAPE.test(s.text)) continue;  /* the escape is a comment, so it is read from the raw text */
      bad.push(f.name + ':' + s.line + ': a tap without performScrollTo (add .performScrollTo(), or "// noscroll: <why>")');
    }
  }
  return bad;
}

let fail = 0, ok = 0;
const ck = (n, good) => { if (good) { ok++; console.log('ok', n); } else { fail++; console.log('FAIL', n); } };

const files = [];
for (const r of TEST_ROOTS) for (const p of walk(path.join(root, r), [])) files.push({ name: path.relative(root, p), src: fs.readFileSync(p, 'utf8') });
const real = scan(files);
ck('real tree: ' + files.length + ' test files, every tap scrolls first' + (real.length ? ' -> ' + real.slice(0, 8).join(' | ') : ''), real.length === 0);
ck('real tree: at least 15 taps are guarded (the check is looking at the tests it should)', files.reduce((n, f) => n + (f.src.match(/\.performScrollTo\(\)\.performClick\(\)/g) || []).length, 0) >= 15);

const one = src => scan([{ name: 'X.kt', src }]);
const mut = (name, src, wantCaught) => { const r = one(src); ck('mutation: ' + name + ' -> ' + (r.length ? 'caught' : 'not caught'), wantCaught ? r.length > 0 : r.length === 0); };
mut('a bare tap is caught', 'rule.onNodeWithText(t).performClick()', true);
mut('a tap after a scroll passes', 'rule.onNodeWithText(t).performScrollTo().performClick()', false);
mut('a scroll on the line above, chained, passes', 'rule.onNodeWithText(t)\n    .performScrollTo()\n    .performClick()', false);
mut('a scroll for one node and a tap on another in one statement is still a tap', 'rule.onNodeWithText(a).performScrollTo()\nrule.onNodeWithText(b).performClick()', true);
mut('a touch gesture without a scroll is caught', 'rule.onNodeWithText(t).performTouchInput { click() }', true);
mut('a documented no-scroll tap passes', 'rule.onNodeWithText(t).performClick()   // noscroll: dialog button, no scrollable ancestor', false);
mut('a tap inside a string literal is not a tap', 'println(".performClick()")', false);
mut('text entry alone is not a tap', 'rule.onNodeWithText(t).performTextInput("x")', false);

console.log((fail ? 'FAIL ' : 'OK ') + (ok + fail));
process.exit(fail ? 1 : 0);
