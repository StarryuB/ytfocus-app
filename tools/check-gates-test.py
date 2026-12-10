#!/usr/bin/env python3
# Test for the vacuous-green guards of the static gates: run each check on an EMPTY app tree and expect a failure, not "ok". Prints "ran N cases".
import os, shutil, subprocess, sys, tempfile
HERE = os.path.dirname(os.path.abspath(__file__))
ran = 0; fails = []
def case(name, ok, detail=''):
    global ran; ran += 1
    if not ok: fails.append(name); print('FAIL %s %s' % (name, detail))
def run_in_empty(script, *a, env=None):
    root = tempfile.mkdtemp(prefix='gates-')
    os.makedirs(os.path.join(root, 'tools')); os.makedirs(os.path.join(root, 'app/src/test')); os.makedirs(os.path.join(root, 'app/src/main'))
    shutil.copy(os.path.join(HERE, script), os.path.join(root, 'tools', script))
    e = dict(os.environ); e.update(env or {})
    p = subprocess.run([sys.executable, os.path.join(root, 'tools', script)] + list(a), capture_output=True, text=True, env=e)
    return p.returncode, p.stdout + p.stderr, root
rc, out, _ = run_in_empty('check-test-skips.py'); case('check-test-skips fails on an empty tree', rc == 1 and 'saw only 0' in out, out)
rc, out, _ = run_in_empty('check-r8-reflection.py'); case('check-r8-reflection fails on an empty tree', rc == 1 and 'saw only 0' in out, out)
rc, out, r = run_in_empty('check-test-skips.py', env={'YTF_MIN_TEST_FILES': '1'})
open(os.path.join(r, 'app/src/test/AATest.kt'), 'w').write('class AATest\n')
p = subprocess.run([sys.executable, os.path.join(r, 'tools/check-test-skips.py')], capture_output=True, text=True, env=dict(os.environ, YTF_MIN_TEST_FILES='1'))
case('check-test-skips passes when the minimum is met', p.returncode == 0 and 'ok (1 files scanned)' in p.stdout, p.stdout)
s = open(os.path.join(HERE, 'run-parity.sh')).read()
case('run-parity has a minimum-gates guard', 'PARITY_MIN_PASS' in s and 'only $pass gates ran' in s)
case('run-rc rejects empty capture dirs', 'has no files' in open(os.path.join(HERE, 'run-rc.sh')).read())
f = open(os.path.join(HERE, 'run-full-tests.sh')).read()
case('run-full-tests asserts BUILD SUCCESSFUL, test count and the exit code', 'BUILD SUCCESSFUL' in f and 'YTF_MIN_JVM_TESTS' in f and f.rstrip().endswith('[ $jvm_ok -eq 1 ] && [ $prc -eq 0 ]'))

# ---- lint-gates: probe_lint must not be green on an empty tree
_r = tempfile.mkdtemp(prefix='gates-pl-'); os.makedirs(_r + '/app/src/main'); os.makedirs(_r + '/probes')
_p = subprocess.run([sys.executable, os.path.join(HERE, 'rig-qa/probe_lint.py'), '--root', _r, '--probes', _r + '/probes', '--extra'], capture_output=True, text=True)
case('probe_lint fails on an empty tree (vacuous-green guard)', _p.returncode == 1 and 'saw only 0' in _p.stdout, _p.stdout + _p.stderr)
_p = subprocess.run([sys.executable, os.path.join(HERE, 'rig-qa/probe_lint.py')], capture_output=True, text=True)
case('probe_lint is clean on the real tree', _p.returncode == 0 and 'no drift' in _p.stdout, _p.stdout + _p.stderr)
case('run-parity runs probe_lint and its self-test', 'tools/rig-qa/probe_lint.py --self-test' in s and 'python3 tools/rig-qa/probe_lint.py 2>&1' in s)

# ---- node-assert-gate: node tests that can only pass, gradle test block that is not really applied
import importlib.util
def load(name, fn):
    sp = importlib.util.spec_from_file_location(name, os.path.join(HERE, fn)); m = importlib.util.module_from_spec(sp); sp.loader.exec_module(m); return m
cna = load('cna', 'check-node-asserts.py')
def node_repo(files, allow=''):
    r = tempfile.mkdtemp(prefix='nodeassert-')
    os.makedirs(os.path.join(r, 'tools'))
    for n, t in files.items(): open(os.path.join(r, 'tools', n), 'w').write(t)
    open(os.path.join(r, 'tools/node-noassert-allow.txt'), 'w').write(allow)
    return r
good = "const ok = 1 === 1; console.log(ok ? 'PASS a' : 'FAIL a'); process.exit(ok ? 0 : 1);"
case('node gate: a real test passes', cna.audit(node_repo({'a-test.js': good}), min_files=1) == [])
b = cna.audit(node_repo({'a-test.js': "console.log('PASS a'); process.exit(0);"}), min_files=1)
case('node gate: exit(0) with output only is flagged', len(b) == 1 and 'no failure path' in b[0], b)
b = cna.audit(node_repo({'a-test.js': "if (x) process.exit(1); console.log('done 3 rows');"}), min_files=1)
case('node gate: no verdict line is flagged', len(b) == 1 and 'no verdict' in b[0], b)
b = cna.audit(node_repo({'a-test.js': "console.log('hi'); process.exit(0);"}, 'tools/a-test.js\tprobe\tdump\n'), min_files=1)
case('node gate: probe in the allowlist is accepted', b == [], b)
b = cna.audit(node_repo({'a-test.js': good}, 'tools/a-test.js\tprobe\tx\n'), min_files=1)
case('node gate: a probe that can fail is flagged', len(b) == 1 and 'has a failure path' in b[0], b)
b = cna.audit(node_repo({'a-test.js': good}, 'tools/gone-test.js\tprobe\tx\n'), min_files=1)
case('node gate: stale allowlist entry is flagged', len(b) == 1 and 'no longer exists' in b[0], b)
b = cna.audit(node_repo({'a-test.js': "/* process.exit(1) assert */ console.log('PASS'); process.exit(0);"}), min_files=1)
case('node gate: failure path inside a comment does not count', len(b) == 1, b)
b = cna.audit(node_repo({}), min_files=5)
case('node gate: too few files is flagged', len(b) == 1 and 'only 0' in b[0], b)
case('node gate: the real tree is clean', cna.audit() == [], cna.audit()[:3])
cg = load('cg', 'check-gradle-test-config.py')
real = open(os.path.join(HERE, '..', 'app/build.gradle.kts'), encoding='utf-8').read()
props = open(os.path.join(HERE, '..', 'gradle.properties'), encoding='utf-8').read()
case('gradle gate: the real files pass', cg.audit(real, props) == [], cg.audit(real, props))
def mut(old, new, name, expect):
    assert old in real, old
    r = cg.audit(real.replace(old, new, 1), props)
    case('gradle gate: ' + name, any(expect in x for x in r), r)
mut('forkEvery = 60', '// forkEvery = 60', 'commented-out forkEvery', 'forkEvery')
mut('maxParallelForks = 1', 'if (project.hasProperty("x")) { maxParallelForks = 1 }', 'setting nested in an if', 'maxParallelForks')
mut('maxHeapSize = "1536m"', 'afterEvaluate { maxHeapSize = "1536m" }', 'heap set inside another closure', 'maxHeapSize')
mut('outputs.cacheIf { false }', 'outputs.cacheIf { true }', 'cache re-enabled', 'cacheIf')
mut('forkEvery = 60', 'forkEvery = 60\n    ignoreFailures = true', 'ignoreFailures', 'ignoreFailures')
mut('forkEvery = 60', 'forkEvery = 60\n    exclude("**/*Slow*")', 'exclude filter', 'exclude')
mut('forkEvery = 60', 'forkEvery = 60\n    onlyIf { false }', 'onlyIf', 'onlyIf')
mut('if (desc.parent == null)', 'if (desc.parent != null)', 'summary not for the root suite', 'afterSuite')
mut('unitTests.isIncludeAndroidResources = true', 'unitTests.isIncludeAndroidResources = true\n        unitTests.isReturnDefaultValues = true', 'returnDefaultValues', 'isReturnDefaultValues')
r = cg.audit(real.replace('tasks.withType<Test>().configureEach {', 'if (true) tasks.withType<Test>().configureEach {', 1), props)
case('gradle gate: conditional Test block', any('conditional' in x for x in r), r)
r = cg.audit(real.replace('tasks.withType<Test>().configureEach', 'tasks.withType<JavaCompile>().configureEach', 1), props)
case('gradle gate: no Test block at all', any('no tasks.withType<Test>' in x for x in r), r)

print('ran %d cases' % ran)
sys.exit(1 if fails else 0)
