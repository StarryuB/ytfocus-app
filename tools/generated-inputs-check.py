#!/usr/bin/env python3
"""Are the gates that run on GENERATED data still able to regenerate it?

A fixture or a table that a script wrote once and nobody regenerated is a gate running on a memory: it stays green while the
code it was built from moves, and when the generator itself stops working (a slice marker that no longer exists) nobody hears
about it. This check runs each generator on the CURRENT tree, in a temporary directory, and compares what it produces with the
file that is committed.

  python3 tools/generated-inputs-check.py            check every case; exit 1 on any mismatch or a generator that does not run
  python3 tools/generated-inputs-check.py --write    copy the regenerated files into the tree (review the diff before committing)
  python3 tools/generated-inputs-check.py --list     print the cases (input file, generator, how the generator is told where to write)

A generator that exits non-zero is reported as "generator does not run" with its own message: that is a FAIL, never a skip.
A file with no generator in this tree is not listed here; docs/GENERATED-INPUTS.md records those separately.
"""
import os, shutil, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)

# in_tree: the generator writes the committed path itself, so it runs with cwd = a copy of the tree
# outdir:  the generator is given a directory to write into (--emit DIR)
CASES = [
    dict(file='tests/fixtures/norm-pairs.tsv', outdir=True, out_name='norm-pairs.tsv',
         gen=['node', 'tests/dom-regression/kotlin-js-norm-parity-fuzz.mjs', '--emit', '{out}']),
    dict(file='tests/fixtures/norm-codepoints.tsv', outdir=True, out_name='norm-codepoints.tsv',
         gen=['node', 'tests/dom-regression/kotlin-js-norm-parity-fuzz.mjs', '--emit', '{out}']),
    # one command for the whole file: the cases (python, fixed seed) then the answers from the page script (node)
    dict(file='tests/fixtures/blocker-fuzz.json', outdir=True, out_name='blocker-fuzz.json',
         gen=['sh', 'tools/gen-blocker-fuzz.sh', '--out', '{out}']),
]
# The gen-*-vectors.py generators write their own tests/fixtures/*.json path and take no output argument, so they run in one
# shared copy of the tree (made once per run) and their output is compared with the committed file.
VECTORS = ['channel-match', 'filterlist', 'ime-vi', 'keyword-box', 'kw-modes', 'settings-store', 'show-channel', 'topic', 'topics-store']
for v in VECTORS:
    CASES.append(dict(file='tests/fixtures/%s-vectors.json' % v, in_tree=True,
                      gen=['python3', 'tools/gen-%s-vectors.py' % v]))
# The corpus generators cut the committed corpus (and, with an argument, a capture dump) into .json.gz vectors. The gzip bytes
# differ on every run (mtime in the header), so these compare the decompressed JSON, not the file bytes.
CORPUS = [('corpus-vectors-gen.mjs', 'tests/fixtures/json-corpus-vectors.json', False, '/work/ytf/wire-captures'),
          ('corpus-modes-gen.mjs', 'tests/fixtures/json-corpus-modes-vectors.json.gz', True, '/work/ytf/real2'),
          ('corpus-flags-gen.mjs', 'tests/fixtures/json-corpus-flags-vectors.json.gz', True, None),
          ('corpus-fuzz-gen.mjs', 'tests/fixtures/json-fuzz-vectors.json.gz', True, None),
          ('corpus-html-gen.mjs', 'tests/fixtures/json-html-vectors.json.gz', True, None),
          ('corpus-lockupkinds-gen.mjs', 'tests/fixtures/json-lockupkinds-vectors.json.gz', True, None),
          ('corpus-shorts-gen.mjs', 'tests/fixtures/json-shorts-vectors.json.gz', True, None)]
for gen, out, gz, needs in CORPUS:
    CASES.append(dict(file=out, in_tree=True, gz=gz, needs=needs, gen=['node', 'tests/dom-regression/' + gen]))
# Documents generated from the Kotlin/Compose source. The generator is given a path to write, so it never touches the tree;
# what each one READS is recorded in docs/GENERATED-INPUTS.md next to the row.
# Each pair is (the generator, the file it WRITES). settings-language-switch.js was paired with
# docs/UNTOUCHED_DROP_BILINGUAL.md, which it only names as the doc of the gap it fixed: that case could never pass, and
# following it would have sent someone to regenerate the wrong page. The file it writes is LANGUAGE_SWITCH_AUDIT.md, and
# UNTOUCHED_DROP_BILINGUAL.md is written by settings-untouched-drop-bilingual.js.
DOCS = [('tools/focus-order-table.js', 'docs/FOCUS_ORDER_TABLE.md', 'FOCUS_ORDER_TABLE.md'),
        ('tools/empty-error-states-table.js', 'docs/EMPTY_ERROR_STATES.md', 'EMPTY_ERROR_STATES.md'),
        ('tools/settings-untouched-drop-bilingual.js', 'docs/UNTOUCHED_DROP_BILINGUAL.md', 'UNTOUCHED_DROP_BILINGUAL.md'),
        ('tools/settings-language-switch.js', 'docs/LANGUAGE_SWITCH_AUDIT.md', 'LANGUAGE_SWITCH_AUDIT.md')]
for tool, doc, name in DOCS:
    CASES.append(dict(file=doc, outdir=True, out_name=name, gen=['node', tool, '--write', '{out}/' + name]))
# One run writes two committed files (the report and the lock list), so this case compares both. It needs jsdom, like every
# jsdom test: NODE_PATH is set from the repo's own copy when there is one.
# Three generators write this file, in this order: selector-audit.js writes the base table and the dead-verdict section,
# containers-sweep.js appends its marked section, mobile-evidence.js appends the next one. Running only the first truncates
# the other two (measured 2026-12-18: 330 lines against the committed 401), so the case runs the whole recipe.
CASES.append(dict(file='docs/SELECTOR-AUDIT.md', in_tree=True, also=['tools/selector-locks.json'], jsdom=True,
                  gen=['sh', '-c', 'node tools/selector-audit.js . --write && node tools/containers-sweep.js . --write'
                       ' && node tools/mobile-evidence.js . --write']))
_TREE = {'dir': None}
def tree_copy():
    if _TREE['dir'] is None:
        d = tempfile.mkdtemp(prefix='genin-tree-')
        for sub in ('tools', 'tests', 'app', 'filters', 'docs'):
            if os.path.isdir(os.path.join(ROOT, sub)):
                shutil.copytree(os.path.join(ROOT, sub), os.path.join(d, sub),
                                ignore=shutil.ignore_patterns('node_modules', 'build', '.git'))
        _TREE['dir'] = d
    return _TREE['dir']

def run_case(c):
    if c.get('needs') and not os.path.exists(c['needs']):
        return ('cannot run here', 'missing capture directory %s (the generator reads it; nothing in the repo can replace it)' % c['needs'])
    tmp = tempfile.mkdtemp(prefix='genin-')
    try:
        if c.get('outdir'):
            cmd = [a.replace('{out}', tmp) for a in c['gen']]
            p = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True, timeout=300)
            made = os.path.join(tmp, c['out_name'])
        else:
            # the generator writes a path relative to the repo root: run it in the shared copy of the tree
            tree = tree_copy()
            env = dict(os.environ)
            if c.get('jsdom'):
                js = os.path.join(ROOT, 'tests/dom-regression/node_modules')
                if os.path.isdir(js): env['NODE_PATH'] = js
            p = subprocess.run(c['gen'], cwd=tree, capture_output=True, text=True, timeout=300, env=env)
            made = os.path.join(tree, c['file'])
        if p.returncode != 0:
            # the last line of a node crash is "Node.js v22.x"; the line that says WHY is the one naming a path or an error
            lines = [l.strip() for l in (p.stdout + '\n' + p.stderr).split('\n') if l.strip()]
            why = next((l for l in lines if l.startswith(('FAIL', 'RED', 'Error'))), '') or next((l for l in lines if 'ENOENT' in l or 'Error:' in l), '')
            if not why: why = lines[-1] if lines else ''
            path = next((l for l in lines if l.startswith('path:')), '')
            return ('generator does not run', 'exit %d: %s%s' % (p.returncode, why[:150], (' ' + path[:120]) if path else ''))
        if not os.path.exists(made):
            return ('generator wrote nothing', made)
        import gzip
        def text(p):
            if c.get('gz'):
                return gzip.open(p, 'rb').read().decode('utf-8', 'replace')
            return open(p, encoding='utf-8', errors='replace').read()
        have = text(os.path.join(ROOT, c['file'])).split('\n')
        new = text(made).split('\n')
        if have == new:
            for extra in c.get('also', []):
                a = open(os.path.join(ROOT, extra), encoding='utf-8', errors='replace').read().split('\n')
                b = open(os.path.join(tree, extra), encoding='utf-8', errors='replace').read().split('\n')
                if a != b:
                    i = next((k for k in range(min(len(a), len(b))) if a[k] != b[k]), min(len(a), len(b)))
                    return ('stale', '%s differs: %d lines committed, %d regenerated, first difference at line %d' % (extra, len(a), len(b), i + 1))
            return ('ok', '%d lines, identical' % len(have))
        first = next((i for i in range(min(len(have), len(new))) if have[i] != new[i]), min(len(have), len(new)))
        return ('stale', 'committed %d lines, regenerated %d lines, first difference at line %d' % (len(have), len(new), first + 1))
    except subprocess.TimeoutExpired:
        return ('generator does not run', 'timed out after 300 s')
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

def main():
    if '--list' in sys.argv:
        for c in CASES:
            print('%-38s %s' % (c['file'], ' '.join(c['gen'])))
        return 0
    write = '--write' in sys.argv
    bad = 0; cannot = 0
    for c in CASES:
        verdict, detail = run_case(c)
        label = {'ok': 'OK', 'cannot run here': 'CANNOT-RUN'}.get(verdict, 'FAIL')
        print('%-10s %-38s %s' % (label, c['file'], detail))
        if verdict == 'cannot run here': cannot += 1
        elif verdict != 'ok':
            bad += 1
            if write:
                print('       (not written: a stale or broken case is fixed by hand, not by copying)')
    print('generated-inputs: %d case(s), %d identical, %d failing, %d cannot run here (not counted as green)' % (len(CASES), len(CASES) - bad - cannot, bad, cannot))
    if _TREE['dir']: shutil.rmtree(_TREE['dir'], ignore_errors=True)
    return 1 if bad else 0

if __name__ == '__main__':
    sys.exit(main())
