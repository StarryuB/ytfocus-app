#!/usr/bin/env python3
# Test for tools/check-src-pins.py: builds a throw-away repo and runs the script on it. Prints "ran N cases" and FAIL lines (tools/run-parity.sh rules).
import os, subprocess, sys, tempfile
HERE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(HERE, 'check-src-pins.py')
fails = []; ran = 0
def run(root, *a):
    p = subprocess.run([sys.executable, SCRIPT, root] + list(a), capture_output=True, text=True)
    return p.returncode, p.stdout + p.stderr
def write(root, rel, text):
    p = os.path.join(root, rel); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, 'w').write(text)
def case(name, ok, detail=''):
    global ran; ran += 1
    if not ok: fails.append(name); print('FAIL %s %s' % (name, detail))
def repo(pin, test_body=None):
    d = tempfile.mkdtemp(prefix='srcpins-')
    write(d, 'app/src/main/java/A.kt', 'class A {\n  fun startEngine() { turnKey(); // note\n    ignite() }\n}\n')
    write(d, 'app/src/test/java/ATest.kt', 'class ATest {\n  val flat = SrcPin.flatOf("src/main/java/A.kt")\n  @Test fun t() { assertTrue(flat.contains("%s")) }\n}\n' % pin if test_body is None else test_body)
    return d
d = repo('funstartEngine(){turnKey();ignite()}')
rc, out = run(d); case('matching pin passes', rc == 0, out)
d = repo('funstopEngine(){turnKey()}')
rc, out = run(d); case('stale pin exits 1', rc == 1 and 'ATest.kt:3' in out, out)
rc, out = run(d, '--check'); case('check: one short FAIL line', rc == 1 and out.startswith('src-pins FAIL: 1 stale') and out.count('\n') == 1, out)
d2 = repo('funstartEngine(){turnKey();ignite()}')
rc, out = run(d2, '--check'); case('check: ok line, exit 0', rc == 0 and out.strip() == 'src-pins ok', out)
rc, out = run(d, '--write-allow'); case('write-allow exits 0', rc == 0, out)
rc, out = run(d); case('allow-listed pin passes', rc == 0, out)
rc, out = run(d, '--no-allow'); case('no-allow ignores the allowlist', rc == 1, out)
al = os.path.join(d, 'tools/src-pins-allow.txt')
before = open(al).read().split('\n')
write(d, 'app/src/test/java/BTest.kt', 'class BTest {\n  val f = SrcPin.flatOf("x")\n  @Test fun t() { assertTrue(flat.contains("funbrandNewThing(){}")) }\n}\n')
rc, out = run(d, '--write-allow')
after = open(al).read().split('\n')
case('write-allow merges (keeps old entries)', rc == 0 and all(l in after for l in before if l) and len([l for l in after if l and not l.startswith('#')]) == 2, '\n'.join(after))
rc, out = run(d, '--write-allow'); case('write-allow is idempotent', 'added 0' in out, out)
d3 = repo('x', 'class ATest {\n  val f = SrcPin.flatOf("x")\n  @Test fun t() { assertFalse(flat.contains("funstopEngine(){turnKey()}")) }\n}\n')
rc, out = run(d3); case('negative pin is skipped', rc == 0, out)
# a regex pin that Python cannot compile (Kotlin \\p{L}) used to be dropped without a word: nobody saw that it was never checked here
d4 = repo('x', 'class ATest {\n  val f = SrcPin.flatOf("x")\n  @Test fun t() { assertTrue(Regex(\"\"\"funstart\\p{L}+Engine\"\"\").containsMatchIn(flat)) }\n}\n')
rc, out = run(d4); case('uncompilable regex pin is reported as skipped, exit code unchanged', rc == 0 and 'skipped' in out and 'ATest.kt:3' in out, out)
rc, out = run(d4, '--check'); case('check mode stays one line when a regex pin is skipped', rc == 0 and out.strip() == 'src-pins ok', out)
# a source file this check cannot read used to be skipped without a word: its text was never searched, so a stale pin in it stayed invisible
d5 = repo('funstartEngine(){turnKey();ignite()}')
os.makedirs(os.path.join(d5, 'app/src/main/java'), exist_ok=True)
open(os.path.join(d5, 'app/src/main/java/Bad.kt'), 'wb').write(b'class Bad {\n  fun f() = "\xff\xfe"\n}\n')
rc, out = run(d5); case('an unreadable source file fails instead of being skipped', rc == 1 and 'cannot read' in out and 'Bad.kt' in out, out)
rc, out = run(d5, '--check'); case('check mode reports an unreadable source file in its one line', rc == 1 and out.startswith('src-pins FAIL') and 'could not be read' in out, out)
print('ran %d cases' % ran)
sys.exit(1 if fails else 0)
