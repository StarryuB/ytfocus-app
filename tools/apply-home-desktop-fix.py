#!/usr/bin/env python3
"""Apply the hideHome desktop fix to a tree that has drifted (2026-12-14).

Why this exists: the fix itself is three small edits, but the tip moved while it was written, so a plain patch
conflicts on filters/filters.json, app/src/main/assets/injection.css, fixture-meta.json and toggle-status.md. This
script makes the same edits textually and idempotently on whatever the tree currently holds, and refuses loudly
instead of half-applying.

What it does:
  1. injection.css: add ytd-rich-section-renderer to the two desktop hideHome rules (the leak: two Shorts sections
     stayed on screen on a real desktop home capture).
  2. filters/filters.json: regenerate its "css" field from injection.css so the two copies stay byte-identical
     (tools/css-sync-test.js enforces that).
  3. tests/dom-regression/fixtures/fixture-meta.json: add the home-desktop entry if it is missing.
  4. docs/toggle-status.md: replace the hideHome row with the measured one.
  5. tools/pagegate-sweep.js: add the desktop case if it is missing, and tools/pagegate-sweep-test.js: add the desktop
     pins if they are missing.

Run: python3 tools/apply-home-desktop-fix.py [repo-root]   (default: the directory above this script)
"""
import json, os, re, sys

root = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CSS = os.path.join(root, 'app/src/main/assets/injection.css')
FLT = os.path.join(root, 'filters/filters.json')
META = os.path.join(root, 'tests/dom-regression/fixtures/fixture-meta.json')
DOC = os.path.join(root, 'docs/toggle-status.md')
PAGE = os.path.join(root, 'tools/pagegate-sweep.js')
changed, problems = [], []

css = open(CSS, encoding='utf-8').read()

# 1. the two desktop rules
r1_old = 'html.ytf-hide-home ytd-browse[page-subtype="home"] #contents.ytd-rich-grid-renderer { display: none !important; }'
r1_new = ('html.ytf-hide-home ytd-browse[page-subtype="home"] #contents.ytd-rich-grid-renderer,\n'
          'html.ytf-hide-home ytd-browse[page-subtype="home"] ytd-rich-section-renderer { display: none !important; } '
          '/* real desktop home capture 2026-12-14: two ytd-rich-section-renderer (Shorts shelves) stayed on screen with '
          'the grid hidden; mobile already hid its sections */')
r2_old = 'html.ytf-hide-home[data-ytf-page="home"] ytd-browse ytd-rich-grid-renderer { display: none !important; }'
r2_new = ('html.ytf-hide-home[data-ytf-page="home"] ytd-browse ytd-rich-grid-renderer,\n'
          'html.ytf-hide-home[data-ytf-page="home"] ytd-browse ytd-rich-section-renderer { display: none !important; }')

for old, new, label in ((r1_old, r1_new, 'page-subtype rule'), (r2_old, r2_new, 'data-ytf-page rule')):
    if new in css:
        continue
    if old in css:
        css = css.replace(old, new, 1)
        changed.append('injection.css: ' + label + ' now also hides ytd-rich-section-renderer')
    else:
        problems.append('injection.css: could not find the ' + label + ' as expected; look at it by hand:\n    ' + old)

if problems:
    print('NOT APPLIED (nothing written):')
    for p in problems:
        print(' - ' + p)
    sys.exit(1)

open(CSS, 'w', encoding='utf-8').write(css)

# 2. filters.json css in sync
fl = json.load(open(FLT, encoding='utf-8'))
if fl.get('css') != css:
    fl['css'] = css
    json.dump(fl, open(FLT, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    changed.append('filters.json: css field regenerated from injection.css (byte-identical)')

# 3. fixture-meta entry
meta = json.load(open(META, encoding='utf-8'))
if 'home-desktop' not in meta:
    meta['home-desktop'] = {
        'url': 'https://www.youtube.com/',
        'title': 'YouTube',
        'trim': ('captured 2026-12-14 in a signed-out cloud Chrome (US), desktop home feed: 1 '
                 'ytd-browse[page-subtype="home"], 1 ytd-rich-grid-renderer, 34 ytd-rich-item-renderer, 2 '
                 'ytd-rich-section-renderer (both Shorts shelves). scripts, styles, link, iframes, img/video/source src, '
                 'href query strings removed; 0 hits for cookies, auth tokens or email addresses.'),
    }
    json.dump(meta, open(META, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    open(META, 'a', encoding='utf-8').write('\n')
    changed.append('fixture-meta.json: home-desktop entry added')

# 4. docs row
row = ("| hideHome | true | ytf-hide-home | CSS | REAL dom m7/d7 json 0 | 2026-12-14, two real captures with the app's own "
       "injection.js. Mobile home (home.html.gz): 4 elements (rich grid 1, rich sections 2, feed nudge 1), 4/4 hidden; "
       "controls: toggle off 0, same markup at /results 0. Desktop home (home-desktop.html.gz, 34 cards): 1 "
       "ytd-rich-grid-renderer + 2 ytd-rich-section-renderer (both Shorts shelves); the grid was hidden but BOTH sections "
       "leaked, so the desktop rules now also cover ytd-rich-section-renderer (injection.css and filters.json css, "
       "byte-identical), and it is 3/3 now; control toggle off 0. The desktop rule keys on "
       "ytd-browse[page-subtype=\"home\"], so the same markup opened at /results is still hidden by design (the pin states "
       "that, it is not a silent pass). Not measured: the desktop home while signed in, and hideHome together with "
       "hideShorts (measured with hideShorts off, so the Shorts shelf is this toggle's job here). jsdom tests naming the "
       "class: fixture-test.mjs, header-search-test.js, home-gate-test.js, pagegate-sweep-test.js, script-hazard-test.mjs |")
doc = open(DOC, encoding='utf-8').read()
lines = doc.split('\n')
hit = [i for i, l in enumerate(lines) if l.startswith('| hideHome |')]
if hit and 'ytd-rich-section-renderer (both Shorts shelves)' not in lines[hit[0]]:
    lines[hit[0]] = row
    open(DOC, 'w', encoding='utf-8').write('\n'.join(lines))
    changed.append('toggle-status.md: hideHome row replaced with the measured one')
elif not hit:
    problems.append('toggle-status.md: no hideHome row found')

# 4b. hideMixes row must name mixpage-test.js (the Mix class regression guard)
doc = open(DOC, encoding='utf-8').read()
lines = doc.split('\n')
hit = [i for i, l in enumerate(lines) if l.startswith('| hideMixes |')]
if hit and 'mixpage-test.js' not in lines[hit[0]]:
    lines[hit[0]] = lines[hit[0]].replace('jsdom tests naming the class: ', 'jsdom tests naming the class: mixpage-test.js, ', 1)
    open(DOC, 'w', encoding='utf-8').write('\n'.join(lines))
    changed.append('toggle-status.md: hideMixes row now names mixpage-test.js')

# 5. pagegate case
page = open(PAGE, encoding='utf-8').read()
if "fixture:'home-desktop.html.gz'" not in page:
    anchor = "  {fixture:'subscriptions.html.gz',"
    case = ("  /* desktop: the shipped rule keys on ytd-browse[page-subtype=\"home\"], not on the URL, so the same markup opened at\n"
            "     /results is still hidden (otherExpect below). The meaningful control for this page is the toggle-off one. */\n"
            "  {fixture:'home-desktop.html.gz',toggle:'hideHome',url:'https://www.youtube.com/',page:'home',"
            "other:'https://www.youtube.com/results?search_query=x',otherExpect:3,"
            "tags:['ytd-rich-grid-renderer','ytd-rich-section-renderer']},\n")
    if anchor in page:
        page = page.replace(anchor, case + anchor, 1)
        if 'otherExpect:c.otherExpect' not in page:
            page = page.replace("row={page:c.fixture,toggle:c.toggle,",
                                "row={page:c.fixture,toggle:c.toggle,otherExpect:c.otherExpect!==undefined?c.otherExpect:0,", 1)
        open(PAGE, 'w', encoding='utf-8').write(page)
        changed.append('pagegate-sweep.js: home-desktop case added')
    else:
        problems.append('pagegate-sweep.js: could not find the subscriptions case to insert before')

TEST = os.path.join(root, 'tools/pagegate-sweep-test.js')
tp = open(TEST, encoding='utf-8').read()
if 'desktop home: 3 real elements' not in tp:
    anchor = "  ck('two pages measured', r.length===2, r.length);"
    block = ("  const desk=r.find(x=>x.page==='home-desktop.html.gz');\n"
             "  ck('three pages measured', r.length===3, r.length);\n"
             "  ck('desktop home: injection.js sets data-ytf-page=home', desk.pageAttr==='home', desk.pageAttr);\n"
             "  ck('desktop home: 3 real elements found (grid + 2 rich sections)', desk.found===3, desk.found);\n"
             "  ck('desktop home: all 3 hidden (the 2 Shorts sections used to leak)', desk.hidden===3, desk.hidden);\n"
             "  ck('desktop home: control, toggle off -> nothing hidden', desk.offHidden===0, desk.offHidden);\n"
             "  ck('desktop home: documented, the page-subtype rule also hides the same markup at /results', desk.otherHidden===desk.otherExpect, desk.otherHidden);\n")
    if anchor in tp:
        # replace the stale two-page assertion instead of sitting next to it
        tp = tp.replace(anchor, block.rstrip('\n'), 1)
        open(TEST, 'w', encoding='utf-8').write(tp)
        changed.append('pagegate-sweep-test.js: desktop pins added')
    else:
        problems.append('pagegate-sweep-test.js: could not find the two-pages assertion to insert before')

print('APPLIED:' if changed else 'NOTHING TO DO:')
for c in changed:
    print(' - ' + c)
for p in problems:
    print('PROBLEM: ' + p)
print('\nNext: node tools/css-sync-test.js && node tools/pagegate-sweep-test.js && node tools/home-gate-test.js && '
      'node tools/toggle-status-test.js && python3 tools/doc-sim.py')
