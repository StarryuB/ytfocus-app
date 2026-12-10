#!/usr/bin/env python3
r"""jvm-list-completeness: every app/src/test/**/*Test.kt must resolve to a test class the JVM gate actually runs.

Why: the coordinator's lap runs gradle :app:testDebugUnitTest (tools/run-full-tests.sh), whose default JUnit4
discovery runs every CONCRETE, non-private top-level class that has a @Test method directly in its body (or a
@RunWith). A *Test.kt that misses that shape is a test that was written but never runs, and nothing complains:
an abstract or sealed base class is skipped silently by the detector, an object or a private class dies with an
initializationError that reads as someone else's failure, and @Test methods sitting only inside a companion object
or a nested class are invisible to JUnit4. A helper file named *Test.kt with no @Test at all is the same trap.

Checks (each finding is printed as `JVM-LIST FAIL <file> <kind> <detail>`; exit 1 if any):
  no-test        the file contains no @Test anywhere (a helper named *Test.kt)
  abstract-only  every top-level class with tests is abstract or sealed (gradle skips those silently)
  private-only   every top-level class with tests is private (JUnit4 cannot run it)
  object-only    the tests live on a Kotlin object (JUnit4 cannot instantiate it)
  nested-only    @Test methods exist but none directly on a top-level class body (companion / inner / local only)
  no-class       the file declares no top-level class at all (top-level @Test functions do not run under JUnit4)
  dup-class      two files declare the same fully-qualified class (the whole test compile fails, so nothing runs)
  stale-pin      a pinned exception whose file is runnable now; remove the pin
  dead-pin       a pinned exception whose file no longer exists; remove the pin

EXCEPTIONS pins a file out of the checks with a reason (an abstract base or a helper that must keep its name).
Keep it empty unless a file genuinely cannot be runnable.

Fails also when fewer than YTF_MIN_JVM_LIST (default 700) *Test.kt files were found (empty tree is not green).
Usage: jvm-list-check.py [--root REPO] [--self-test]
"""
import argparse, os, re, shutil, sys, tempfile

EXCEPTIONS = {  # relpath from repo root -> reason the file is allowed to be non-runnable
}

MODS = ('abstract', 'open', 'sealed', 'private', 'internal', 'public', 'data', 'enum', 'final', 'inner',
        'annotation', 'companion', 'value', 'fun')
DECL = re.compile(
    r'(?P<ann>(?:\s*@[\w.]+(?:\s*\([^()]*\))?)*)\s*'
    r'(?P<mods>(?:\b(?:' + '|'.join(MODS) + r')\b\s+)*)'
    r'\b(?P<kind>class|object)\s+(?P<name>[A-Za-z_]\w*)')
TEST_ANN = re.compile(r'@(?:org\.junit\.)?Test\b')


def mask(src):
    """Blank comments and string/char contents, newlines kept. Kotlin-aware: nested block comments,
    raw strings with greedy quote runs (a run of 3+ quotes closes at its end), and ${ } templates
    whose expressions may hold strings of their own."""
    n = len(src)
    out = []

    def blank(t):
        return re.sub(r'[^\n]', ' ', t)

    def line_comment(j):
        k = src.find('\n', j)
        return n if k < 0 else k

    def block_comment(j):
        d, k = 1, j + 2
        while k < n and d:
            if src.startswith('/*', k):
                d += 1; k += 2
            elif src.startswith('*/', k):
                d -= 1; k += 2
            else:
                k += 1
        return k

    def braces(j):  # src[j] == '{': past the matching '}'
        d = 0
        while j < n:
            c = src[j]
            if c == '{':
                d += 1; j += 1
            elif c == '}':
                d -= 1; j += 1
                if d == 0:
                    return j
            elif src.startswith('//', j):
                j = line_comment(j)
            elif src.startswith('/*', j):
                j = block_comment(j)
            elif src.startswith('"""', j):
                j = triple(j)
            elif c == '"':
                j = string(j)
            elif c == "'":
                j = char(j)
            else:
                j += 1
        return j

    def string(j):  # src[j] == '"': past the closing quote
        j += 1
        while j < n:
            c = src[j]
            if c == '\\':
                j += 2
            elif c == '"':
                return j + 1
            elif c == '$' and j + 1 < n and src[j + 1] == '{':
                j = braces(j + 1)
            else:
                j += 1
        return j

    def triple(j):  # src[j:j+3] == '"""': past the closing run (greedy: run of 3+ closes at its end)
        j += 3
        while j < n:
            if src[j] == '"':
                run = 0
                while j + run < n and src[j + run] == '"':
                    run += 1
                if run >= 3:
                    return j + run
                j += run
            elif src[j] == '$' and j + 1 < n and src[j + 1] == '{':
                j = braces(j + 1)
            else:
                j += 1
        return j

    def char(j):
        j += 1
        while j < n:
            if src[j] == '\\':
                j += 2
            elif src[j] == "'":
                return j + 1
            else:
                j += 1
        return j

    i = 0
    while i < n:
        if src.startswith('//', i):
            j = line_comment(i); out.append(blank(src[i:j])); i = j
        elif src.startswith('/*', i):
            j = block_comment(i); out.append(blank(src[i:j])); i = j
        elif src.startswith('"""', i):
            j = triple(i); out.append('"""' + blank(src[i + 3:j - 3]) + '"""'); i = j
        elif src[i] == '"':
            j = string(i); out.append('"' + blank(src[i + 1:j - 1]) + '"'); i = j
        elif src[i] == "'":
            j = char(i); out.append("'" + blank(src[i + 1:j - 1]) + "'"); i = j
        else:
            out.append(src[i]); i += 1
    return ''.join(out)


def depth_at(code, pos):
    return code.count('{', 0, pos) - code.count('}', 0, pos)


def body_span(code, open_brace):
    d, e = 0, open_brace
    while e < len(code):
        if code[e] == '{':
            d += 1
        elif code[e] == '}':
            d -= 1
            if d == 0:
                return e
        e += 1
    return len(code)


def class_decls(code):
    """Top-level class/object declarations with their modifiers, annotations and direct-@Test flag."""
    decls = []
    for m in DECL.finditer(code):
        if depth_at(code, m.start('kind')) != 0:
            continue
        b = code.find('{', m.end())
        direct = False
        if b >= 0 and depth_at(code, b) == 0:
            e = body_span(code, b)
            body = code[b + 1:e]
            dd = 0
            for mm in re.finditer(r'@(?:org\.junit\.)?Test\b|\{|\}', body):
                t = mm.group(0)
                if t == '{':
                    dd += 1
                elif t == '}':
                    dd -= 1
                elif dd == 0:
                    direct = True
                    break
        mods = m.group('mods') or ''
        decls.append({
            'name': m.group('name'),
            'kind': m.group('kind'),
            'abstract': 'abstract' in mods or 'sealed' in mods,
            'priv': 'private' in mods,
            'obj': m.group('kind') == 'object',
            'direct': direct,
            'runwith': '@RunWith' in (m.group('ann') or ''),
        })
    return decls


def package_of(code):
    m = re.search(r'^\s*package\s+([\w.]+)', code, re.M)
    return m.group(1) if m else ''


def check_tree(root):
    """Return (violations, file_count): violations are (relpath, kind, detail)."""
    base = os.path.join(root, 'app', 'src', 'test')
    findings = []
    files = []
    for dirpath, _dirnames, filenames in os.walk(base):
        for fn in filenames:
            if fn.endswith('Test.kt'):
                files.append(os.path.join(dirpath, fn))
    files.sort()
    seen = {}  # fqcn -> relpath
    for path in files:
        rel = os.path.relpath(path, root)
        code = mask(open(path, encoding='utf-8').read())
        pkg = package_of(code)
        for d in class_decls(code):
            fqcn = (pkg + '.' if pkg else '') + d['name']
            if fqcn in seen and seen[fqcn] != rel:
                findings.append((rel, 'dup-class', '%s also declared in %s (the test compile fails, nothing runs)' % (fqcn, seen[fqcn])))
            else:
                seen.setdefault(fqcn, rel)
        if rel in EXCEPTIONS:
            continue
        decls = class_decls(code)
        if not TEST_ANN.search(code):
            findings.append((rel, 'no-test', 'no @Test anywhere: a helper named *Test.kt never runs'))
            continue
        if not decls:
            findings.append((rel, 'no-class', 'no top-level class: top-level @Test functions do not run under JUnit4'))
            continue
        runnable = [d for d in decls if (d['direct'] or d['runwith']) and not d['abstract'] and not d['priv'] and not d['obj']]
        if runnable:
            continue
        with_tests = [d for d in decls if d['direct'] or d['runwith']]
        if not with_tests:
            findings.append((rel, 'nested-only', '@Test methods sit only inside a companion object or a nested class: JUnit4 never sees them'))
        elif all(d['abstract'] for d in with_tests):
            findings.append((rel, 'abstract-only', 'only abstract/sealed test classes: gradle skips them silently'))
        elif all(d['priv'] for d in with_tests):
            findings.append((rel, 'private-only', 'only private test classes: JUnit4 cannot run them'))
        else:
            findings.append((rel, 'object-only', 'tests live on a Kotlin object: JUnit4 cannot instantiate it'))
    for rel in EXCEPTIONS:
        path = os.path.join(root, rel)
        if not os.path.isfile(path):
            findings.append((rel, 'dead-pin', 'pinned exception but the file does not exist; remove the pin'))
        else:
            code = mask(open(path, encoding='utf-8').read())
            decls = class_decls(code)
            if TEST_ANN.search(code) and any((d['direct'] or d['runwith']) and not d['abstract'] and not d['priv'] and not d['obj'] for d in decls):
                findings.append((rel, 'stale-pin', 'pinned exception but the file is runnable now; remove the pin'))
    return findings, len(files)


def run_check(root):
    findings, count = check_tree(root)
    minimum = int(os.environ.get('YTF_MIN_JVM_LIST', '700'))
    for rel, kind, detail in findings:
        print('JVM-LIST FAIL %s %s %s' % (rel, kind, detail))
    if count < minimum:
        print('JVM-LIST FAIL found only %d *Test.kt files, expected at least %d (YTF_MIN_JVM_LIST): empty tree is not green' % (count, minimum))
    if findings or count < minimum:
        return 1
    print('JVM-LIST OK %d *Test.kt files, %d pinned exceptions' % (count, len(EXCEPTIONS)))
    return 0


SELFTEST_TREE = {
    'app/src/test/java/com/x/app/GoodTest.kt':
        'package com.x.app\nimport org.junit.Test\nclass GoodTest {\n    @Test fun a() {}\n    @Test fun `b c`() { assert("{ }" == "{ }") }\n}\n',
    'app/src/test/java/com/x/app/RawStringTest.kt':
        'package com.x.app\nimport org.junit.Test\nclass RawStringTest {\n'
        '    private val r = Regex(""""(\\w+)"""")\n'
        '    private val t = "${if (true) "{\\"runs\\":[]}" else ""}"\n'
        '    @Test fun a() { assert(r.pattern.isNotEmpty() && t.isNotEmpty()) }\n}\n',
    'app/src/test/java/com/x/app/RunWithTest.kt':
        'package com.x.app\nimport org.junit.Test\nimport org.junit.runner.RunWith\n'
        '@RunWith(org.junit.runners.Parameterized::class)\nclass RunWithTest {\n    @Test fun a() {}\n}\n',
}
SELFTEST_BAD = {
    'abstract-only': ('app/src/test/java/com/x/app/BaseTest.kt',
                      'package com.x.app\nimport org.junit.Test\nabstract class BaseTest {\n    @Test fun a() {}\n}\n'),
    'nested-only': ('app/src/test/java/com/x/app/CompanionTest.kt',
                    'package com.x.app\nimport org.junit.Test\nclass CompanionTest {\n    companion object {\n        @Test fun a() {}\n    }\n}\n'),
    'object-only': ('app/src/test/java/com/x/app/ObjectTest.kt',
                    'package com.x.app\nimport org.junit.Test\nobject ObjectTest {\n    @Test fun a() {}\n}\n'),
    'private-only': ('app/src/test/java/com/x/app/HiddenTest.kt',
                     'package com.x.app\nimport org.junit.Test\nprivate class HiddenTest {\n    @Test fun a() {}\n}\n'),
    'no-test': ('app/src/test/java/com/x/app/HelperTest.kt',
                'package com.x.app\nclass HelperTest {\n    fun helper() {}\n}\n'),
    'no-class': ('app/src/test/java/com/x/app/FuncsTest.kt',
                 'package com.x.app\nimport org.junit.Test\n@Test fun topLevel() {}\n'),
}


def self_test(root):
    ok = True

    def expect(cond, label):
        nonlocal ok
        if cond:
            print('ok %s' % label)
        else:
            ok = False
            print('FAIL %s' % label)

    def build(extra):
        d = tempfile.mkdtemp(prefix='jvmlist-')
        tree = dict(SELFTEST_TREE)
        tree.update(extra)
        for rel, content in tree.items():
            p = os.path.join(d, rel)
            os.makedirs(os.path.dirname(p), exist_ok=True)
            open(p, 'w').write(content)
        return d

    d = build({})
    findings, count = check_tree(d)
    expect(not findings and count == 3, 'clean tree with raw strings and templates is green (%d findings)' % len(findings))
    shutil.rmtree(d)

    for kind, (rel, content) in sorted(SELFTEST_BAD.items()):
        d = build({rel: content})
        findings, _ = check_tree(d)
        kinds = [k for _r, k, _d2 in findings]
        expect(rel in [r for r, _k, _d2 in findings] and kinds == [kind], '%s flagged as %s (got %s)' % (rel, kind, kinds))
        shutil.rmtree(d)

    dup_src = ('package com.x.app\nimport org.junit.Test\n'
               'class GoodTest {\n    @Test fun again() {}\n}\n')
    d = build({'app/src/test/java/com/x/app/DupTest.kt': dup_src})
    findings, _ = check_tree(d)
    expect(any(k == 'dup-class' for _r, k, _d2 in findings), 'duplicate class flagged as dup-class (got %s)' % findings)
    shutil.rmtree(d)

    saved = dict(EXCEPTIONS)
    try:
        rel, content = SELFTEST_BAD['no-test']
        EXCEPTIONS.clear(); EXCEPTIONS[rel] = 'self-test: helper on purpose'
        d = build({rel: content})
        findings, _ = check_tree(d)
        expect(not findings, 'pinned helper is green (got %s)' % findings)
        shutil.rmtree(d)

        EXCEPTIONS.clear(); EXCEPTIONS['app/src/test/java/com/x/app/GoodTest.kt'] = 'self-test: stale'
        d = build({})
        findings, _ = check_tree(d)
        expect(any(k == 'stale-pin' for _r, k, _d2 in findings), 'pin on a runnable file flagged as stale-pin (got %s)' % findings)
        shutil.rmtree(d)

        EXCEPTIONS.clear(); EXCEPTIONS['app/src/test/java/com/x/app/GoneTest.kt'] = 'self-test: dead'
        d = build({})
        findings, _ = check_tree(d)
        expect(any(k == 'dead-pin' for _r, k, _d2 in findings), 'pin on a missing file flagged as dead-pin (got %s)' % findings)
        shutil.rmtree(d)
    finally:
        EXCEPTIONS.clear(); EXCEPTIONS.update(saved)
    return ok


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default=os.path.normpath(os.path.join(here, '..')))
    ap.add_argument('--self-test', action='store_true')
    args = ap.parse_args()
    if args.self_test:
        if self_test(args.root):
            print('jvm-list-check self-test ok')
            return 0
        print('jvm-list-check self-test FAILED')
        return 1
    return run_check(args.root)


if __name__ == '__main__':
    sys.exit(main())
