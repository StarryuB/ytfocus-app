#!/usr/bin/env python3
# Test for tools/doc-line-refs.py: builds a throw-away repo and runs the script on it. Prints "ran N cases" and FAIL lines (tools/run-parity.sh rules).
import os, subprocess, sys, tempfile
HERE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(HERE, 'doc-line-refs.py')
fails = []; ran = 0
def run(root, *a):
    p = subprocess.run([sys.executable, SCRIPT, root] + list(a), capture_output=True, text=True)
    return p.returncode, p.stdout + p.stderr
def write(root, rel, text):
    p = os.path.join(root, rel); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, 'w').write(text)
def read(root, rel): return open(os.path.join(root, rel)).read()
def case(name, ok, detail=''):
    global ran; ran += 1
    if not ok: fails.append(name); print('FAIL %s %s' % (name, detail))
SRC = 'package a\n' + '\n' * 9 + 'object Certs {\n    const val CA_VALIDITY_MS = 5L\n    fun renew() {}\n}\n'   # CA_VALIDITY_MS on line 12, renew on 13
def repo(en, vi=None):
    d = tempfile.mkdtemp(prefix='docrefs-')
    write(d, 'app/src/main/java/a/Certs.kt', SRC)
    write(d, 'docs/X.md', 'one\n' + en + '\ntwo\n')
    write(d, 'docs/X.vi.md', 'mot\n' + (vi if vi is not None else en) + '\nhai\n')
    return d
OK = 'Validity is `Certs.kt:12 (CA_VALIDITY_MS)`.'
BAD = 'Validity is `Certs.kt:40 (CA_VALIDITY_MS)`.'
d = repo(OK); rc, out = run(d, '--check'); case('check: current refs pass', rc == 0 and out.strip() == 'doc-line-refs ok', out)
d = repo('Validity is `Certs.kt:14 (CA_VALIDITY_MS)`.'); rc, out = run(d, '--check'); case('check: within 2 lines still passes', rc == 0, out)
d = repo(BAD); rc, out = run(d, '--check')
case('check: stale ref exits 1 with one short FAIL line', rc == 1 and out.startswith('doc-line-refs FAIL: 2 stale') and 'docs/X.md:2' in out, out)
case('check does not write', read(d, 'docs/X.md').count('Certs.kt:40') == 1)
rc, out = run(d, '--fix', '--dry-run'); case('dry-run prints a diff and writes nothing', rc == 0 and 'Certs.kt:40' in out and 'Certs.kt:12' in out and read(d, 'docs/X.md').count(':40') == 1, out)
before_md = read(d, 'docs/X.md'); before_vi = read(d, 'docs/X.vi.md')
rc, out = run(d, '--fix'); case('fix exits 0', rc == 0, out)
case('fix rewrites only N in EN', read(d, 'docs/X.md') == before_md.replace(':40 (', ':12 ('), read(d, 'docs/X.md'))
case('fix keeps EN and VI in step', read(d, 'docs/X.vi.md') == before_vi.replace(':40 (', ':12 ('), read(d, 'docs/X.vi.md'))
rc, out = run(d, '--check'); case('check passes after fix', rc == 0, out)
rc, out = run(d, '--fix'); case('fix is idempotent', rc == 0 and 'fixed 0' in out, out)
d = repo('Gone `Certs.kt:5 (NO_SUCH_SYMBOL)`.'); rc, out = run(d, '--fix')
case('fix leaves a missing symbol alone and exits 1', rc == 1 and 'NO_SUCH_SYMBOL' in out and ':5 (' in read(d, 'docs/X.md'), out)
USES = SRC + '\n' * 15 + 'val use = CA_VALIDITY_MS\n'   # hits on lines 12 and 30
d = repo('Use `Certs.kt:33 (CA_VALIDITY_MS)`.'); write(d, 'app/src/main/java/a/Certs.kt', USES); rc, out = run(d, '--fix')
case('fix picks the hit closest to the old N, not the declaration', rc == 0 and ':30 (CA_VALIDITY_MS)' in read(d, 'docs/X.md'), out + read(d, 'docs/X.md'))
d = repo('Use `Certs.kt:21 (CA_VALIDITY_MS)`.'); write(d, 'app/src/main/java/a/Certs.kt', USES); rc, out = run(d, '--fix')
case('fix leaves an ambiguous symbol (equally close hits) alone and exits 1', rc == 1 and 'ambiguous' in out and ':21 (' in read(d, 'docs/X.md'), out)
d = repo('Plain text `Certs.kt` and Certs.kt:99 outside a ref.'); rc, out = run(d, '--fix')
case('fix ignores text that is not a File.kt:N (symbol) ref', rc == 0 and read(d, 'docs/X.md') == 'one\nPlain text `Certs.kt` and Certs.kt:99 outside a ref.\ntwo\n', out)
SH = '#!/bin/sh\nrun_gate a apk_cert_matches "$APK"\necho one\nskip_gate a "no pin"\nskip_gate a "no pin either"\n'   # the symbol sits on line 2, skip_gate on lines 4 and 5
def repo_sh(ref, sh=SH):
    d = tempfile.mkdtemp(prefix='docrefs-')
    write(d, 'tools/release/g.sh', sh)
    write(d, 'docs/X.md', 'one\n' + ref + '\ntwo\n')
    return d
d = repo_sh('Pin `tools/release/g.sh:2 (run_gate a apk_cert_matches)`.')
rc, out = run(d, '--check'); case('script ref: symbol on that exact line passes', rc == 0 and out.strip() == 'doc-line-refs ok', out)
d = repo_sh('Pin `tools/release/g.sh:4 (run_gate a apk_cert_matches)`.')
rc, out = run(d, '--check'); case('script ref: a line number that does not hold the symbol exits 1', rc == 1 and out.startswith('doc-line-refs FAIL'), out)
rc, out = run(d, '--fix'); case('script ref: --fix moves it onto the line that holds the symbol', rc == 0 and ':2 (run_gate a apk_cert_matches)' in read(d, 'docs/X.md'), out)
d = repo_sh('Pin `tools/release/g.sh:4 (skip_gate a)`.')
rc, out = run(d, '--check'); case('script ref: a symbol on two lines is reported, not accepted', rc == 1 and 'name more of the line' in out, out)
d = repo_sh('Pin `tools/release/g.sh:4 (skip_gate a "no pin")`.')
rc, out = run(d, '--check'); case('script ref: naming more of the line makes it pass', rc == 0, out)
d = repo_sh('Pin `tools/release/gone.sh:2 (run_gate a apk_cert_matches)`.')
rc, out = run(d, '--check'); case('script ref: a file that is not in the tree is reported', rc == 1 and 'not found' in out, out)
d = repo_sh('Pin `tools/release/g.sh:99 (run_gate a apk_cert_matches)`.')
rc, out = run(d, '--check'); case('script ref: a line past the end is reported, not moved', rc == 1 and 'out of range' in out, out)
d = tempfile.mkdtemp(prefix='docrefs-')
write(d, 'tools/x.py', 'import os\nVALUE = 1\n')
write(d, 'tools/y.mjs', 'export const a = 1;\n')
write(d, 'docs/X.md', 'one\nPy `tools/x.py:2 (VALUE = 1)` and mjs `tools/y.mjs:1 (export const a)`.\ntwo\n')
rc, out = run(d, '--check'); case('.py and .mjs refs are checked the same way', rc == 0, out)
print('ran %d cases' % ran)
sys.exit(1 if fails else 0)
