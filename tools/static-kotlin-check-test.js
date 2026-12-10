// Pins tools/static-kotlin-check.py (no gradle, no kotlinc). Source-text tool: heuristic, not a compiler.
// RED pin: the z7 TcpBridge.sendData merge bug (`want` undeclared, `val seg` reassigned) must be caught.
const { spawnSync } = require('child_process');
const path = require('path');
const fs = require('fs');
const tools = __dirname;
const root = path.dirname(tools);
const fx = path.join(tools, 'fixtures', 'static-kotlin');
let failed = 0;
function ok(c, m) { if (c) console.log('ok   ' + m); else { console.log('FAIL ' + m); failed++; } }
function run(args) {
  const r = spawnSync('python3', [path.join(tools, 'static-kotlin-check.py'), ...args], { encoding: 'utf8' });
  if (r.error) { console.log('FAIL python3 not runnable: ' + r.error.message); process.exit(1); }
  return { code: r.status, out: r.stdout || '', err: r.stderr || '' };
}
function fixture(name, allow) { return run(['--root', path.join(fx, name), '--src', '.', '--allow', allow || '/dev/null']); }

const bug = fixture('bug');
ok(bug.code === 1, 'bug fixture exits 1');
ok(/Bridge\.kt:10: \[undeclared\] 'want'/.test(bug.out), "bug fixture: 'want' undeclared at line 10");
ok(/Bridge\.kt:11: \[val-reassign\] 'seg'/.test(bug.out), "bug fixture: val 'seg' reassigned at line 11");
ok(/2 findings/.test(bug.out), 'bug fixture: exactly 2 findings');

const clean = fixture('ok');
ok(clean.code === 0 && /1 files, 0 findings/.test(clean.out), 'clean fixture: 0 findings, 1 file scanned');

const mix = fixture('mix');
for (const [re, m] of [
  [/\[bad-import\] p\.r\.Missing/, 'import of a missing project symbol'],
  [/\[dup-import\] import java\.io\.File/, 'duplicate import'],
  [/\[redeclaration\] 'x'/, 'val declared twice in one scope'],
  [/\[missing-import\] 'Helper'/, 'project class used without import'],
  [/\[missing-import\] function 'helperFun'/, 'project function used without import'],
  [/\[arg-count\] two\(\.\.\.\) is missing argument b/, 'too few arguments'],
  [/\[arg-count\] two\(\.\.\.\) takes at most 2/, 'too many arguments'],
  [/\[brackets\] unclosed '\{'/, 'unbalanced brackets'],
]) ok(re.test(mix.out), 'mix fixture: ' + m);

// test-tree classes: a test that still calls the old main API
const tt = run(['--root', path.join(fx, 'tests'), '--report', 'app/src/test', '--allow', '/dev/null']);
for (const [re, m] of [
  [/SvcTest\.kt:3: \[bad-import\] p\.Gone/, 'test imports a class that is gone'],
  [/SvcTest\.kt:18: \[arg-count\] Svc\.read\(\.\.\.\) is missing argument g/, 'test calls a main function with the old signature'],
  [/SvcTest\.kt:19: \[unknown-member\] Svc has no member 'renamed'/, 'test calls a main member that does not exist'],
  [/SvcTest\.kt:20: \[unresolved-call\] function 'helperThatIsGone'/, 'test calls a helper that does not exist'],
]) ok(re.test(tt.out), 'tests fixture: ' + m);
ok(/4 findings/.test(tt.out), 'tests fixture: exactly 4 findings (valid calls, trailing lambda, enum, extension receiver stay clean)');

// type-ish classes: visibility, nullable returns, named args, non-exhaustive when expressions
const ty = run(['--root', path.join(fx, 'types'), '--report', 'app/src/test', '--allow', '/dev/null']);
for (const [re, m] of [
  [/CoreTest\.kt:23: \[nullable-use\] Reads\.read/, 'nullable result used with a plain dot'],
  [/CoreTest\.kt:25: \[nullable-use\] 's'/, 'nullable val whose first use is a plain dot'],
  [/CoreTest\.kt:26: \[visibility\] Reads\.hidden/, 'private function used from another file'],
  [/CoreTest\.kt:27: \[visibility\] Reads\.token/, 'private property used from another file'],
  [/CoreTest\.kt:28: \[named-arg\] Cfg\(\.\.\.\) has no parameter named 'hostname'/, 'constructor named argument that does not exist'],
  [/CoreTest\.kt:29: \[(arg-count|named-arg)\] Reads\.opened\(\.\.\.\) has no parameter named/, 'member function named argument that does not exist'],
  [/CoreTest\.kt:30: \[when-missing-branch\] when on enum Mode .* Auto/, 'enum when expression without a branch'],
  [/CoreTest\.kt:31: \[when-missing-branch\] when on sealed Ev .* Tick/, 'sealed when expression without a branch'],
  [/HolderTest\.kt:20: \[smart-cast\] smart cast to non-null is impossible: 'cur'/, 'smart cast on a var property after != null'],
  [/HolderTest\.kt:21: \[smart-cast\]/, 'smart cast on a var property inside an && chain'],
  [/HolderTest\.kt:23: \[smart-cast\]/, 'smart cast on a var property after an early return on == null'],
  [/HolderTest\.kt:24: \[nullable-assign\] 'u' is declared non-null/, 'val x: T = fn() where fn returns T?'],
  [/HolderTest\.kt:25: \[when-missing-branch\] when on enum Mode .* Auto/, 'non-exhaustive when statement on an enum'],
]) ok(re.test(ty.out), 'types fixture: ' + m);
ok(/13 findings/.test(ty.out), 'types fixture: exactly 13 findings (?. / !! / let / internal / else / full when stay clean)');

// shape fixture: call arity over overloads/constructors, override signatures, val/private-set assignment, unimplemented abstract members
const sh = run(['--root', path.join(fx, 'shape'), '--report', 'app/src/test', '--allow', '/dev/null']);
for (const [re, m] of [
  [/ShapeTest\.kt:3: \[not-implemented\] FakeSink does not implement abstract Sink\.close/, 'class that leaves an interface function out'],
  [/ShapeTest\.kt:8: \[not-implemented\] BadOverride does not implement abstract Base\.exec/, 'class whose override has the wrong arity leaves the abstract function open'],
  [/ShapeTest\.kt:9: \[overrides-nothing\] override fun exec takes 2/, 'override with another parameter count'],
  [/ShapeTest\.kt:10: \[overrides-nothing\] 'gone'/, 'override of a name no supertype declares'],
  [/ShapeTest\.kt:14: \[overrides-nothing\] override fun exec\(String\)/, 'override with another builtin parameter type'],
  [/ShapeTest\.kt:19: \[arg-count\] mk\(\.\.\.\) is called with 0 positional/, 'overloaded top-level function called with too few arguments'],
  [/ShapeTest\.kt:20: \[arg-count\] mk\(\.\.\.\) is called with 3 positional/, 'overloaded top-level function called with too many arguments'],
  [/ShapeTest\.kt:23: \[arg-count\] Box\(\.\.\.\) is called with 0 positional/, 'constructor without its required argument'],
  [/ShapeTest\.kt:24: \[arg-count\] Box\(\.\.\.\) is called with 3 positional/, 'constructor with an extra argument'],
  [/ShapeTest\.kt:29: \[val-assign\] Hold\.fixed/, 'assignment to a val member'],
  [/ShapeTest\.kt:30: \[private-set\] Hold\.guarded/, 'assignment to a private-set property from another file'],
  [/ShapeTest\.kt:33: \[not-implemented\] object : Base/, 'anonymous object that leaves an abstract function open'],
]) ok(re.test(sh.out), 'shape fixture: ' + m);
ok(/12 findings/.test(sh.out), 'shape fixture: exactly 12 findings (valid overloads, defaults, trailing lambda, var and ++ stay clean)');

// recv fixture: members looked up through a constructor call or a variable with a declared project type
const rc = run(['--root', path.join(fx, 'recv'), '--report', 'app/src/test', '--allow', '/dev/null']);
for (const [re, m] of [
  [/RecvTest\.kt:4: \[unknown-member\] Lim has no member 'activeCount'/, 'unknown member on a constructor call result'],
  [/RecvTest\.kt:5: \[unknown-member\] Lim has no member 'tryAcquireX'/, 'unknown member on a typed parameter'],
  [/RecvTest\.kt:8: \[unknown-member\] Lim has no member 'nope'/, 'unknown member on a local whose initializer is the constructor call'],
]) ok(re.test(rc.out), 'recv fixture: ' + m);
ok(/3 findings/.test(rc.out), 'recv fixture: exactly 3 findings (safe call, chained initializer, vararg, qualified Java supertype, known members stay clean)');

// nulls fixture: return null in a non-null function, nullable parameter passed on, suspend call outside a coroutine
const nl = run(['--root', path.join(fx, 'nulls'), '--report', 'app/src/test', '--allow', '/dev/null']);
for (const [re, m] of [
  [/NullsTest\.kt:5: \[null-return\] function 'badReturn'/, 'return null in a function with a non-null return type'],
  [/NullsTest\.kt:8: \[null-return\] function 'badExpr'/, 'expression body null in a non-null function'],
  [/NullsTest\.kt:18: \[nullable-arg\] 'c' is Conf\?/, 'nullable parameter passed to a project function wanting the non-null type'],
  [/NullsTest\.kt:28: \[suspend-call\] suspend function 'fetchAll'/, 'suspend call from a plain function'],
  [/NullsTest\.kt:31: \[suspend-call\] suspend function 'load'/, 'suspend member through the object name'],
  [/NullsTest\.kt:32: \[suspend-call\] suspend function 'fetchAll' .*badSuspend2/, 'suspend call inside an if block of a plain function'],
]) ok(re.test(nl.out), 'nulls fixture: ' + m);
ok(/6 findings/.test(nl.out), 'nulls fixture: exactly 6 findings (nullable return type, nested anonymous fun, guarded or elvis argument, suspend fun, builder and lambda stay clean)');

// flow fixture: missing return, generic argument mismatch, map key type, uninitialized read, break/continue and labels
const fl = run(['--root', path.join(fx, 'flow'), '--report', 'app/src/test', '--allow', '/dev/null']);
for (const [re, m] of [
  [/FlowTest\.kt:4: \[missing-return\] function 'noReturn'/, 'block body with a return type and no return'],
  [/FlowTest\.kt:22: \[generic-mismatch\] 'names' is List<String> but sumAll\(\.\.\.\) takes List<Int>/, 'List<String> passed to List<Int>'],
  [/FlowTest\.kt:28: \[map-key\] 'm' is Map<String, Int>/, 'Int literal key on Map<String, _>'],
  [/FlowTest\.kt:33: \[map-key\] 'm' is Map<Int, String>/, 'String literal key on Map<Int, _>'],
  [/FlowTest\.kt:37: \[uninitialized\] 'v'/, 'val read before it is assigned'],
  [/FlowTest\.kt:60: \[bad-label\] 'continue@zzz'/, 'continue with a label no loop has'],
  [/FlowTest\.kt:56: \[loop-jump\] 'break' is outside/, 'break outside a loop'],
  [/FlowTest\.kt:61: \[bad-label\] 'return@nowhere'/, 'return with a label that is not a function or label'],
  [/FlowTest\.kt:64: \[map-key\] 'm' is Map<String, Int>/, 'map key literal in an expression-body function'],
  [/FlowTest\.kt:67: \[generic-mismatch\] 'names'/, 'generic mismatch in an expression-body function'],
  [/FlowTest\.kt:69: \[when-missing-branch\] when on enum Mode .* Auto/, 'enum when expression without a branch (expression body)'],
  [/FlowTest\.kt:74: \[when-missing-branch\] when on enum Mode .* On/, 'enum when statement without a branch'],
  [/FlowTest\.kt:80: \[when-missing-branch\] when on sealed Ev .* Tick/, 'sealed when returned from a function without a branch'],
  [/FlowTest\.kt:91: \[arg-count\] sumAll\(\.\.\.\) takes at most 1 arguments, called with 2/, 'too many arguments'],
  [/FlowTest\.kt:91: \[arg-count\] sumAll\(\.\.\.\) is missing argument xs/, 'missing argument'],
]) ok(re.test(fl.out), 'flow fixture: ' + m);
ok(/15 findings/.test(fl.out), 'flow fixture: exactly 15 findings (full when, else branch, shadowing lambda parameter, return/throw/loop bodies, Unit, matching generics, assigned val, labelled loops and lambdas, braceless loop bodies stay clean)');
// imports fixture: library symbols used without import, unused imports (opt-in), @Composable called from a plain function
const im = run(['--root', path.join(fx, 'imports'), '--report', 'app/src/test', '--allow', '/dev/null', '--unused']);
for (const [re, m] of [
  [/ImportsTest\.kt:3: \[unused-import\] import java\.io\.IOException/, 'unused import'],
  [/ImportsTest\.kt:4: \[unused-import\] import java\.util\.Base64/, 'second unused import'],
  [/ImportsTest\.kt:11: \[missing-import\] 'File' is used but not imported \(java\.io\.File\)/, 'java.io.File used without an import'],
  [/ImportsTest\.kt:14: \[missing-import\] 'thread'/, 'kotlin.concurrent.thread used without an import'],
  [/ImportsTest\.kt:13: \[missing-import\] 'KeyManagerFactory' is used but not imported \(javax\.net\.ssl\.KeyManagerFactory\)/, 'javax.net.ssl.KeyManagerFactory used without an import'],
  [/ImportsTest\.kt:19: \[composable-call\] @Composable function 'Title' is called from 'b'/, '@Composable function called from a plain function'],
]) ok(re.test(im.out), 'imports fixture: ' + m);
ok(/6 findings/.test(im.out), 'imports fixture: exactly 6 findings (imported AtomicInteger, qualified java.io.File, getValue, star import, @Composable caller, lambda caller stay clean)');
const imd = run(['--root', path.join(fx, 'imports'), '--report', 'app/src/test', '--allow', '/dev/null']);
ok(!/unused-import/.test(imd.out), 'imports fixture: unused-import only with --unused');

// whitelist works: allowing a name silences it
const allowFile = path.join(require('os').tmpdir(), 'skc-allow-' + process.pid + '.txt');
fs.writeFileSync(allowFile, 'want\n');
ok(!/'want'/.test(fixture('bug', allowFile).out), 'allow file silences a name');
fs.unlinkSync(allowFile);

// real tree: the app sources must have no findings (this is the gate in run-parity)
const src = path.join(root, 'app/src/main/java');
if (fs.existsSync(src)) {
  const real = run(['--root', root, '--allow', path.join(tools, 'static-kotlin-check.allow')]);
  const m = /static-kotlin-check: (\d+) files/.exec(real.out);
  const hasTests = fs.existsSync(path.join(root, 'app/src/test/java'));
  ok(m && +m[1] > (hasTests ? 200 : 20), 'app tree: scanned ' + (m ? m[1] : 0) + ' files (> 20)');
  const realU = run(['--root', root, '--allow', path.join(tools, 'static-kotlin-check.allow'), '--unused']);
  const lines = real.out.split('\n').concat(realU.out.split('\n')).filter(l => /: \[[a-z-]+\] /.test(l));
  lines.forEach(l => console.log('FAIL app tree: ' + l));
  failed += lines.length;
  if (!lines.length) console.log('ok   app tree: 0 findings (also with --unused)');
}
console.log(failed ? 'static-kotlin-check-test: ' + failed + ' FAILED' : 'static-kotlin-check-test: all ok');
process.exit(failed ? 1 : 0);
