#!/usr/bin/env python3
"""Add the per-test deadline rule to every test class that has none.

  python3 tools/add-test-timeout.py            # edit files under app/src/test/java in place
  python3 tools/add-test-timeout.py --check    # change nothing, exit 1 if a class still lacks the rule
  python3 tools/add-test-timeout.py --root DIR # another test source root

A top-level class that contains @Test and none of ProcessStateRule(, ProxyStateRule( or TestTimeoutRule( gets, as the first line of its body:
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
Classes that already have one of the three are not touched, so running it twice changes nothing. A class whose header does not end the line with '{' is
reported as UNHANDLED (exit 2): add the rule by hand. The rule files and ProcessStateRulePinTest are skipped. Run it last, after every lane is merged.
"""
import os, re, sys

RULE = '    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()'
HAS = re.compile(r'\b(ProcessStateRule|ProxyStateRule|TestTimeoutRule)\s*\(')
HDR = re.compile(r'(?m)^((?:internal |open )?class \w+[^\n{]*\{)[ \t]*$')
START = re.compile(r'(?m)^(?:internal |open |abstract |private )?(?:class|object) ')
EXEMPT = {'ProcessStateRule.kt', 'ProcessStateRuleTest.kt', 'ProcessStateRulePinTest.kt', 'ProxyStateRule.kt', 'ProxyStateRuleTest.kt',
          'IsolatedFilterState.kt', 'TestTimeoutRule.kt', 'TestTimeoutRuleTest.kt'}


def process(text):
    """Returns (new_text, classes_changed, unhandled_class_headers)."""
    starts = [m.start() for m in START.finditer(text)] + [len(text)]
    out, last, changed, left = [], 0, 0, []
    for a, b in zip(starts, starts[1:]):
        seg = text[a:b]
        if '@Test' in seg and not HAS.search(seg):
            m = HDR.match(seg)
            if m:
                seg = m.group(1) + '\n' + RULE + seg[m.end(1):]
                changed += 1
            else:
                left.append(seg.split('\n')[0][:80])
        out.append(text[last:a]); out.append(seg); last = b
    out.append(text[last:])
    return ''.join(out), changed, left


def main(argv):
    check = '--check' in argv
    root = 'app/src/test/java'
    if '--root' in argv:
        root = argv[argv.index('--root') + 1]
    if not os.path.isdir(root):
        print('no such directory: ' + root + ' (run from the repository root)'); return 3
    files = classes = 0; unhandled = []
    for dp, _, fs in sorted(os.walk(root)):
        for f in sorted(fs):
            if not f.endswith('.kt') or f in EXEMPT:
                continue
            p = os.path.join(dp, f)
            with open(p, encoding='utf-8') as fh: s = fh.read()
            if '@Test' not in s:
                continue
            s2, n, left = process(s)
            unhandled += [f + ': ' + h for h in left]
            if n:
                files += 1; classes += n
                if not check:
                    with open(p, 'w', encoding='utf-8') as fh: fh.write(s2)
    verb = 'would change' if check else 'changed'
    print('%s %d classes in %d files; unhandled %d' % (verb, classes, files, len(unhandled)))
    for u in unhandled: print('UNHANDLED ' + u)
    if unhandled: return 2
    return 1 if (check and classes) else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
