#!/usr/bin/env node
// Test for tools/src-slice.js. Prints "ran N cases" and FAIL lines (tools/run-parity.sh rules). Run from the repo root.
const { fnSlice } = require('./src-slice.js');
let ran = 0, fails = 0;
const ok = (c, name, d) => { ran++; if (!c) { fails++; console.log('FAIL ' + name + (d ? ' ' + d : '')); } };
const throws = (f) => { try { f(); } catch (e) { return e.message; } return null; };
const SRC = [
  '@Composable fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit = { }) {',
  '    Row(Modifier.heightIn(min = 48.dp)) { Text("a } b") /* } */ ; val c = \'}\' }',
  '    // a comment with a } and a "quote',
  '}',
  'fun Action(x: Int) = Modifier.heightIn(min = 48.dp)',
  '    .widthIn(min = 48.dp)',
  '',
  'private fun Other() { val far = 1 }',
  'fun <T> List<T>.ext(n: Int): Int { return n }',
].join('\n');
const t = fnSlice(SRC, 'Toggle');
ok(t.startsWith('fun Toggle(') && t.endsWith('}') && t.includes('heightIn(min = 48.dp)') && !t.includes('Action'), 'block body ends at its own closing brace', t);
ok(t.includes("val c = '}'") && t.includes('comment with a }'), 'braces in strings, chars and comments do not end the body');
const a = fnSlice(SRC, 'Action');
ok(a.includes('.widthIn(min = 48.dp)') && !a.includes('Other'), 'expression body runs to the next declaration', a);
ok(!fnSlice(SRC, 'Toggle').includes('far = 1'), 'text after the function is not part of it');
ok(fnSlice(SRC, 'ext').includes('return n'), 'generic extension function is found');
const m = throws(() => fnSlice(SRC, 'Renamed')); ok(m && m.includes('fun Renamed not found'), 'a missing function throws and names it', m);
ok(throws(() => fnSlice('fun Open(x: Int) { val a = 1', 'Open')) !== null, 'an unclosed body throws instead of returning the rest of the file');
console.log('ran ' + ran + ' cases');
process.exit(fails ? 1 : 0);
