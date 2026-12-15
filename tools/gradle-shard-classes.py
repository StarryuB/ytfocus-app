#!/usr/bin/env python3
"""Split the JVM unit tests into deterministic shards for CI.

Every class or object declared at the top level of a file under app/src/test/java goes
to exactly one shard, so `gradle testDebugUnitTest --tests <class>` per shard runs every
test class once and no class is dropped. Shards are balanced by the number of @Test
methods in the file that declares the class (a class with no @Test still travels with
its file, so a test class that inherits its @Test methods from a base is never lost).

Run from the repo root:
  tools/gradle-shard-classes.py --shard 1 --of 4 --args-out FILE [--names-out FILE]
  tools/gradle-shard-classes.py --verify [--of 4] [--names-glob GLOB] [--results-dir DIR]
  tools/gradle-shard-classes.py --list [--of 4]

--verify is the coverage guard the CI job runs after the shards: the union of the
shards' name files must equal the tree's class list exactly once, and with
--results-dir every non-abstract class whose file declares @Test must show up in the
JUnit XML the shards uploaded.

Exit: 0 ok, 1 a coverage problem, 2 usage or a tree it cannot read.
"""
import argparse
import glob
import os
import re
import sys

TEST_ROOT = os.path.join('app', 'src', 'test', 'java')
SOLO_FILE = os.path.join('tools', 'gradle-solo-classes.txt')

# A top-level declaration starts in column 0. Nested classes are indented and are run by
# their outer class, so they are deliberately not separate units.
DECL = re.compile(
    r'^(?:@[A-Za-z0-9_.]+(?:\(.*\))?\s*)?'
    r'(?P<mods>(?:(?:public|internal|private|protected|open|abstract|data|sealed|annotation|value|inline|external|enum)\s+)*)'
    r'(?:class|object)\s+(?P<name>[A-Za-z0-9_]+)'
)
TEST = re.compile(r'^\s*@Test\b')
SUITE = re.compile(r'<testsuite\b[^>]*\bname="([^"]+)"')
CASE = re.compile(r'<testcase\b')


class Unit(object):
    def __init__(self, path, package, name, abstract, weight, has_test):
        self.path = path
        self.package = package
        self.name = name
        self.abstract = abstract
        self.weight = weight
        self.has_test = has_test

    @property
    def fqcn(self):
        return (self.package + '.' + self.name) if self.package else self.name


def read_tree(root):
    """Every top-level class/object under app/src/test/java, with the @Test count of its own body."""
    base = os.path.join(root, TEST_ROOT)
    if not os.path.isdir(base):
        sys.stderr.write('gradle-shard-classes: no %s under %s\n' % (TEST_ROOT, root))
        raise SystemExit(2)
    units = []
    problems = []
    for dirpath, _dirnames, filenames in os.walk(base):
        for fn in sorted(filenames):
            if not fn.endswith('.kt'):
                continue
            path = os.path.join(dirpath, fn)
            rel = os.path.relpath(dirpath, base)
            package = '' if rel == '.' else rel.replace(os.sep, '.')
            with open(path, 'r', encoding='utf-8', errors='replace') as fh:
                lines = fh.read().splitlines()
            total_test = sum(1 for line in lines if TEST.match(line))
            # A raw string or a block comment can hold sample code whose lines start with "class": skip both.
            decls = []
            in_raw = False
            in_block = False
            for i, line in enumerate(lines):
                if line.count('"""') % 2 == 1:
                    in_raw = not in_raw
                    continue
                if in_raw:
                    continue
                if in_block:
                    if '*/' in line:
                        in_block = False
                    continue
                if '/*' in line and '*/' not in line:
                    in_block = True
                    continue
                m = DECL.match(line)
                if m:
                    decls.append((i, m.group('name'), 'abstract' in m.group('mods')))
            if total_test and not decls:
                problems.append('%s declares @Test but no top-level class/object the shard split can see' % path)
            for idx, (line_no, name, abstract) in enumerate(decls):
                end = decls[idx + 1][0] if idx + 1 < len(decls) else len(lines)
                weight = sum(1 for line in lines[line_no:end] if TEST.match(line))
                units.append(Unit(path, package, name, abstract, max(weight, 1), weight > 0))
    if problems:
        for p in problems:
            sys.stderr.write('gradle-shard-classes: %s\n' % p)
        raise SystemExit(1)
    if not units:
        sys.stderr.write('gradle-shard-classes: no test classes under %s\n' % base)
        raise SystemExit(2)
    return units


def read_solo(root):
    """Classes that run in their own job instead of a shard (one FQCN per line, # comments)."""
    path = os.path.join(root, SOLO_FILE)
    if not os.path.isfile(path):
        return []
    names = []
    with open(path, 'r', encoding='utf-8') as fh:
        for line in fh:
            name = line.split('#')[0].strip()
            if name:
                names.append(name)
    return names


def partition(units, shards):
    """Greedy longest-first balance; the same tree always produces the same split."""
    buckets = [[] for _ in range(shards)]
    totals = [0] * shards
    for unit in sorted(units, key=lambda u: (-u.weight, u.fqcn)):
        idx = min(range(shards), key=lambda k: (totals[k], k))
        buckets[idx].append(unit)
        totals[idx] += unit.weight
    for bucket in buckets:
        bucket.sort(key=lambda u: u.fqcn)
    return buckets, totals


def main(argv):
    ap = argparse.ArgumentParser(add_help=True)
    ap.add_argument('--root', default='.')
    ap.add_argument('--of', type=int, default=4)
    ap.add_argument('--shard', type=int)
    ap.add_argument('--args-out')
    ap.add_argument('--names-out')
    ap.add_argument('--list', action='store_true')
    ap.add_argument('--solo', action='store_true')
    ap.add_argument('--verify', action='store_true')
    ap.add_argument('--names-glob')
    ap.add_argument('--results-dir')
    args = ap.parse_args(argv)

    if args.of < 1:
        sys.stderr.write('gradle-shard-classes: --of must be at least 1\n')
        return 2
    if args.shard is not None and not (1 <= args.shard <= args.of):
        sys.stderr.write('gradle-shard-classes: --shard must be between 1 and --of\n')
        return 2

    units = read_tree(args.root)
    solo_names = read_solo(args.root)
    known = set(u.fqcn for u in units)
    unknown = [n for n in solo_names if n not in known]
    if unknown:
        sys.stderr.write('gradle-shard-classes: %s names classes this tree does not have: %s\n'
                         % (SOLO_FILE, ', '.join(unknown)))
        raise SystemExit(1)
    solo_set = set(solo_names)
    solo_units = sorted((u for u in units if u.fqcn in solo_set), key=lambda u: u.fqcn)
    shard_units = [u for u in units if u.fqcn not in solo_set]
    buckets, totals = partition(shard_units, args.of)
    expected = set(u.fqcn for u in units)

    if args.solo:
        for unit in solo_units:
            print(unit.fqcn)
        return 0

    if args.list:
        for bucket in buckets:
            for unit in bucket:
                print(unit.fqcn)
        for unit in solo_units:
            print(unit.fqcn)
        return 0

    if args.shard is not None:
        mine = buckets[args.shard - 1]
        if args.args_out:
            with open(args.args_out, 'w', encoding='utf-8') as fh:
                for unit in mine:
                    fh.write(unit.fqcn + '\n')
        if args.names_out:
            with open(args.names_out, 'w', encoding='utf-8') as fh:
                for unit in mine:
                    fh.write(unit.fqcn + '\n')
        print('shard %d/%d: %d classes, %d @Test methods' % (args.shard, args.of, len(mine), totals[args.shard - 1]))
        return 0

    if not args.verify:
        sys.stderr.write('gradle-shard-classes: pick --shard N, --list or --verify\n')
        return 2

    bad = 0
    for i, bucket in enumerate(buckets, 1):
        print('shard %d/%d: %d classes, %d @Test methods' % (i, args.of, len(bucket), totals[i - 1]))
    print('solo: %d classes, %d @Test methods (%s)' % (len(solo_units), sum(u.weight for u in solo_units), SOLO_FILE))

    if args.names_glob:
        ran = []
        for path in sorted(glob.glob(args.names_glob)):
            with open(path, 'r', encoding='utf-8') as fh:
                ran.extend(line.strip() for line in fh if line.strip())
        seen = {}
        for fqcn in ran:
            seen[fqcn] = seen.get(fqcn, 0) + 1
        missing = sorted(expected - set(seen))
        extra = sorted(set(seen) - expected)
        twice = sorted(k for k, v in seen.items() if v > 1)
        print('classes: %d expected, %d assigned by the shard runs' % (len(expected), len(seen)))
        for label, items in (('missing from every shard', missing), ('not a test class in this tree', extra), ('assigned more than once', twice)):
            if items:
                bad = 1
                print('FAIL %s: %d' % (label, len(items)))
                for item in items[:20]:
                    print('      ' + item)
    else:
        print('note: no --names-glob, so the shard runs were not compared against the tree')

    if args.results_dir:
        if not os.path.isdir(args.results_dir):
            print('FAIL no test results at %s (a shard did not run)' % args.results_dir)
            bad = 1
        else:
            suites = set()
            cases = 0
            for path in glob.glob(os.path.join(args.results_dir, '*.xml')):
                with open(path, 'r', encoding='utf-8', errors='replace') as fh:
                    text = fh.read()
                suites.update(SUITE.findall(text))
                cases += len(CASE.findall(text))
            print('executed: %d test cases in %d suites' % (cases, len(suites)))
            # A concrete class whose file declares @Test must have run. Abstract bases and
            # support classes are not required: they run through the class that extends them.
            need = sorted(u.fqcn for u in units if u.has_test and not u.abstract)
            # a test declared in a nested class reports its own suite (Outer$Inner), so the outer class
            # counts as having run when any suite under it did
            def ran(fqcn):
                return fqcn in suites or any(s.startswith(fqcn + '$') for s in suites)
            absent = [fqcn for fqcn in need if not ran(fqcn)]
            if absent:
                bad = 1
                print('FAIL %d test classes produced no result: %s' % (len(absent), ', '.join(absent[:20])))
    else:
        print('note: no --results-dir, so executed test classes were not checked')

    print('GRADLE SHARDS OK' if not bad else 'GRADLE SHARDS FAILED')
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
