#!/usr/bin/env python3
"""List files in tools/ that tools/README.md does not index yet, with a suggested row for each (description = first comment of the file).
Usage: python3 tools/index-add.py [--root DIR]    prints rows to paste into tools/README.md; changes nothing, exit 1 when something is missing.
A suggestion is a start: check the description, and drop wording that names branches, SHAs or versions (doc_consistency checks the README)."""
import os, re, sys, glob
root = sys.argv[sys.argv.index('--root') + 1] if '--root' in sys.argv else '.'
os.chdir(root)
TR = 'tools/README.md'
tr = open(TR, encoding='utf8').read()
dirs = re.findall(r"^\| `(tools/[^`]*/)` \|", tr, re.M)
listed = set(re.findall(r"^\| `(tools/[^`]+[^/`])` \|", tr, re.M))
code = re.compile(r'\.(js|mjs|py|sh|java)$')
RUN = ['run-node-tests.sh', 'run-parity.sh', 'run-full-tests.sh', 'run-rc.sh']
runners = {r: open('tools/' + r, encoding='utf8').read() for r in RUN if os.path.exists('tools/' + r)}
def first_comment(t):
    for l in t.split('\n')[:25]:
        s = l.strip()
        if s.startswith('#!') or not s: continue
        m = re.match(r'^(//+|#+|/\*+|\*)\s*(.*)$', s)
        if m:
            d = m.group(2).strip(' */')
            if d.strip('-= '): return d
            continue
        if s[:3] in ('"""', "'''"):
            d = s.strip('"\' ')
            if d: return d
        break
    return ''
def row(f):
    t = open(f, errors='replace').read(); b = os.path.basename(f)
    d = first_comment(t).replace('|', '/').replace('\u2014', ',')[:200] or 'TODO: describe'
    if re.search(r'\blanes?\b|branch|\b[0-9a-f]{8,}\b', d, re.I): d = 'TODO: describe (the first comment names a branch or SHA)'
    needs = []
    if 'jsdom' in t: needs.append('node + jsdom')
    elif f.endswith(('.js', '.mjs')): needs.append('node')
    if f.endswith('.py'): needs.append('python3')
    if f.endswith('.sh'): needs.append('bash')
    if f.endswith('.java'): needs.append('JDK')
    dev = bool(re.search(r'\badb\b|docker exec|localabstract|CDP_PORT', t))
    if dev: needs.append('Android rig (adb or CDP)')
    if re.search(r'gradlew|\bgradle\b', t): needs.append('gradle')
    inr = [k for k, v in runners.items() if b in v or f in v]
    run = ('listed in ' + ', '.join(inr)) if inr else ('rig only, not run here' if dev else 'no runner lists it')
    return '| `%s` | %s | %s | %s |' % (f, d, ', '.join(needs), run)
def data_row(f):
    b = os.path.basename(f); u = []
    for g in glob.glob('tools/**/*', recursive=True):
        if g != f and os.path.isfile(g) and code.search(g) and b in open(g, errors='replace').read(): u.append(os.path.basename(g))
    return '| `%s` | %s |' % (f, ', '.join(sorted(u)[:4]) or 'no tool names it')
scripts, data = [], []
for f in sorted(glob.glob('tools/**/*', recursive=True)):
    if not os.path.isfile(f) or f == TR or '__pycache__' in f or f.endswith('.pyc'): continue
    if f in listed or any(f.startswith(d) for d in dirs): continue
    (scripts if code.search(f) else data).append(f)
if scripts:
    print('## Scripts (add to the Scripts table)')
    for f in scripts: print(row(f))
if data:
    print('## Data and notes (add to the Data and notes table)')
    for f in data: print(data_row(f))
if not scripts and not data: print('tools/README.md indexes every file in tools/')
sys.exit(1 if scripts or data else 0)
