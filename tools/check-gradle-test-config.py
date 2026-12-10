#!/usr/bin/env python3
"""gradle-config-audit: structural check of the test configuration in app/build.gradle.kts and gradle.properties. Text only, nothing is compiled or run.
Fails when the test task loses a setting the RC relies on: heap, fork policy, XML reports, readable failures, a skip summary, no cached test results.
Since node-assert-gate it parses the braces: the settings must sit as direct statements of the top-level `tasks.withType<Test>().configureEach { }` block
(not inside an if/afterEvaluate/other closure, not in a comment), and the block must not switch tests off (enabled = false, onlyIf, exclude, ignoreFailures)."""
import os, re, sys
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
def rd(p):
    q = os.path.join(ROOT, p)
    return open(q, encoding='utf-8').read() if os.path.exists(q) else ''

def mask(src):
    """(code, masked): code = comments blanked, strings kept; masked = comments blanked and string contents blanked too, same length, newlines kept."""
    code = []; msk = []; i = 0; n = len(src)
    def blank(s): return re.sub(r'[^\n]', ' ', s)
    while i < n:
        if src.startswith('//', i):
            j = src.find('\n', i); j = n if j < 0 else j
            code.append(blank(src[i:j])); msk.append(blank(src[i:j])); i = j
        elif src.startswith('/*', i):
            j = src.find('*/', i + 2); j = n if j < 0 else j + 2
            code.append(blank(src[i:j])); msk.append(blank(src[i:j])); i = j
        elif src.startswith('"""', i):
            j = src.find('"""', i + 3); j = n if j < 0 else j + 3
            code.append(src[i:j]); msk.append('"""' + blank(src[i + 3:j - 3]) + '"""' if j - i >= 6 else blank(src[i:j])); i = j
        elif src[i] == '"':
            j = i + 1
            while j < n and src[j] != '"':
                j += 2 if src[j] == '\\' else 1
            j = min(n, j + 1)
            code.append(src[i:j]); msk.append('"' + blank(src[i + 1:j - 1]) + '"'); i = j
        else:
            code.append(src[i]); msk.append(src[i]); i += 1
    return ''.join(code), ''.join(msk)

def block_after(msk, start):
    """index of the '{' at/after start and its matching '}' on the masked text."""
    o = msk.find('{', start)
    if o < 0: return None
    d = 0
    for k in range(o, len(msk)):
        if msk[k] == '{': d += 1
        elif msk[k] == '}':
            d -= 1
            if d == 0: return o, k
    return None

def depth_at(msk, pos):
    return msk.count('{', 0, pos) - msk.count('}', 0, pos)

def direct(code, msk, lo, hi):
    """text of the block body with every nested {...} removed (its direct statements only), using the masked text for structure."""
    out = []; d = 0
    for k in range(lo + 1, hi):
        c = msk[k]
        if c == '{': d += 1; out.append(' ')
        elif c == '}': d -= 1; out.append(' ')
        elif d == 0: out.append(code[k])
        else: out.append(' ')
    return ''.join(out)

def audit(gradle_text, props_text):
    bad = []
    code, msk = mask(gradle_text)
    m = re.search(r'tasks\.withType<Test>\(\)\.configureEach\s*\{', msk)
    if not m: return ['app/build.gradle.kts: no tasks.withType<Test>().configureEach { } block (the test task settings are not applied)']
    bl = block_after(msk, m.start())
    if not bl: return ['app/build.gradle.kts: the Test configureEach block is not closed']
    lo, hi = bl
    if depth_at(msk, m.start()) != 0: bad.append('app/build.gradle.kts: the Test block is nested inside another block (if/afterEvaluate/...): it may not run')
    line_start = msk.rfind('\n', 0, m.start()) + 1
    if re.search(r'\b(if|else|when|while|for)\b|\?:', msk[line_start:m.start()]): bad.append('app/build.gradle.kts: the Test block is conditional')
    body = code[lo:hi]; mbody = msk[lo:hi]
    top = re.sub(r'[ \t]+', ' ', direct(code, msk, lo, hi))
    flat_top = re.sub(r'\s+', '', top)
    def need_top(pat, name, why):
        if pat not in flat_top: bad.append('app/build.gradle.kts: Test block must set %s as a direct statement (%s)' % (name, why))
    need_top('maxHeapSize="1536m"', 'maxHeapSize = "1536m"', 'test JVM heap: the relay tests hold 16-70 MB bodies')
    mf = re.search(r'forkEvery=(\d+)', flat_top)
    if not mf or not 1 <= int(mf.group(1)) <= 100: bad.append('app/build.gradle.kts: Test block must set forkEvery between 1 and 100 (fresh JVM every N classes; 0 or missing = one JVM, leaked state)')
    mp = re.search(r'maxParallelForks=(\d+)', flat_top)
    if not mp or int(mp.group(1)) != 1: bad.append('app/build.gradle.kts: Test block must set maxParallelForks = 1 (process-wide relay state)')
    ci = re.search(r'outputs\.cacheIf\s*\{\s*false\s*\}', body)
    if not ci or depth_at(mbody, ci.start()) != 1: bad.append('app/build.gradle.kts: Test block must set outputs.cacheIf { false } as a direct statement (a cached result must not stand in for a run)')
    need_top('reports.junitXml.required.set(true)', 'reports.junitXml.required.set(true)', 'XML results always on (the RC counts <skipped)')
    # testLogging: its own nested block, direct statements
    tl = re.search(r'testLogging\s*\{', mbody)
    if not tl or depth_at(mbody, tl.start()) != 1: bad.append('app/build.gradle.kts: Test block has no direct testLogging { } block')
    else:
        tb = block_after(mbody, tl.start()); ttop = re.sub(r'\s+', '', direct(body, mbody, tb[0], tb[1]))
        if 'events("failed","skipped")' not in ttop: bad.append('app/build.gradle.kts: testLogging must print events("failed", "skipped")')
        if 'exceptionFormat=org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL' not in ttop: bad.append('app/build.gradle.kts: testLogging exceptionFormat must be FULL')
    # afterSuite closure prints the summary for the root suite
    asu = re.search(r'afterSuite\s*\(', mbody)
    if not asu or depth_at(mbody, asu.start()) != 1: bad.append('app/build.gradle.kts: Test block has no direct afterSuite(...) closure')
    else:
        ab = block_after(mbody, asu.start())
        seg = re.sub(r'\s+', '', body[ab[0]:ab[1]]) if ab else ''
        if 'desc.parent==null' not in seg or 'println("TESTSUMMARYtests=${res.testCount}' not in seg: bad.append('app/build.gradle.kts: afterSuite must print "TEST SUMMARY tests=... failed=... skipped=..." for the root suite (desc.parent == null)')
    # things that switch tests off, anywhere in the block
    off = [(r'\benabled\s*=\s*false', 'enabled = false'), (r'\bonlyIf\b', 'onlyIf'), (r'\bignoreFailures\s*=\s*true', 'ignoreFailures = true'),
           (r'\bexclude\s*\(', 'exclude(...)'), (r'\bexcludeTestsMatching\b', 'excludeTestsMatching'), (r'\binclude\s*\(', 'include(...) filter'),
           (r'\bfilter\s*\{', 'filter { }'), (r'\bsetTestNameIncludePatterns\b|\btestNameIncludePatterns\b', 'include patterns'), (r'\bdryRun\b', 'dryRun')]
    for rx, nm in off:
        if re.search(rx, mbody): bad.append('app/build.gradle.kts: Test block contains %s (tests can be switched off or filtered)' % nm)
    # unit-test options elsewhere in the file
    if re.search(r'isReturnDefaultValues\s*=\s*true', code): bad.append('app/build.gradle.kts: unitTests.isReturnDefaultValues = true hides unmocked Android calls (a missing mock reads as green)')
    if not re.search(r'unitTests\.isIncludeAndroidResources\s*=\s*true', code): bad.append('app/build.gradle.kts: testOptions unitTests.isIncludeAndroidResources = true missing (Robolectric tests need resources)')
    if re.search(r'tasks\.(named|getByName|withType)<?[^\n]*?(testDebugUnitTest|test)\b[^\n]*\{[^}]*enabled\s*=\s*false', code): bad.append('app/build.gradle.kts: a unit-test task is disabled')
    # properties
    mj = re.search(r'org\.gradle\.jvmargs\s*=.*?-Xmx(\d+)([mMgG])', props_text)
    if not mj: bad.append('gradle.properties: org.gradle.jvmargs with -Xmx missing')
    elif int(mj.group(1)) * (1024 if mj.group(2) in 'gG' else 1) < 1024: bad.append('gradle.properties: -Xmx below 1024m')
    if re.search(r'(?m)^\s*(?!#)\S*ignoreFailures\s*=\s*true', props_text): bad.append('gradle.properties: a property sets ignoreFailures')
    if re.search(r'\bcurrentTimeMillis|\bDate\(|buildTime|LocalDateTime|Instant\.now', code): bad.append('app/build.gradle.kts: a timestamp in the build breaks reproducible output')
    return bad

if __name__ == '__main__':
    root_files = [f for f in ('build.gradle.kts', 'settings.gradle.kts') if os.path.exists(os.path.join(ROOT, f))]
    bad = audit(rd('app/build.gradle.kts'), rd('gradle.properties'))
    for f in root_files:
        t = mask(rd(f))[0]
        if re.search(r'\bignoreFailures\s*=\s*true|\bwithType<Test>[^\n]*\n?[^}]*enabled\s*=\s*false', t): bad.append('%s: configures the Test tasks to ignore failures or to be disabled' % f)
    for b in bad: print('FAIL ' + b)
    print('check-gradle-test-config: %s' % ('FAILED (%d)' % len(bad) if bad else 'ok'))
    sys.exit(1 if bad else 0)
