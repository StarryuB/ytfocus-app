#!/usr/bin/env python3
"""Read one switch row out of a uiautomator dump and say whether it needs a tap.

The Blocks page draws each toggle as a checkable View whose bounds cover the whole row,
with the label in a sibling node inside those bounds. So a row is found by looking for a
checkable node that contains a node carrying the label, never by the label's own
`checked` attribute (uiautomator writes checked="false" on nodes that cannot be checked).

Usage: emu_toggle.py <ui.xml> <label> <off|on>
Prints state=... and one of OK / TAP <x> <y> / NOTFOUND / UNKNOWN.
"""
import re
import sys


def attr(node, key):
    m = re.search(key + r'="([^"]*)"', node)
    return m.group(1) if m else None


def bounds(node):
    b = attr(node, 'bounds')
    if not b:
        return None
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', b)
    return tuple(map(int, m.groups())) if m else None


def inside(inner, outer):
    return (inner and outer and inner[0] >= outer[0] and inner[1] >= outer[1]
            and inner[2] <= outer[2] and inner[3] <= outer[3])


def main():
    xml, label, want = sys.argv[1], sys.argv[2], sys.argv[3]
    rx = re.compile(re.escape(label), re.I)
    try:
        text = open(xml, encoding='utf-8', errors='replace').read()
    except OSError:
        print('NOTFOUND')
        return 3
    nodes = []
    for m in re.finditer(r'<node [^>]*?>', text):
        n = m.group(0)
        nodes.append({'text': attr(n, 'text'), 'desc': attr(n, 'content-desc'),
                      'cls': attr(n, 'class'), 'checkable': attr(n, 'checkable'),
                      'checked': attr(n, 'checked'), 'bounds': bounds(n)})
    labelled = [nd for nd in nodes
                if ((nd['text'] and rx.search(nd['text'])) or (nd['desc'] and rx.search(nd['desc'])))
                and nd['bounds']]
    if not labelled:
        print('NOTFOUND')
        return 3
    row = None
    for nd in nodes:
        if nd['checkable'] != 'true' or not nd['bounds']:
            continue
        if any(inside(lb['bounds'], nd['bounds']) for lb in labelled):
            row = nd
            break
    if row is None:
        print('UNKNOWN no checkable row around %r' % label)
        return 4
    state = 'on' if row['checked'] == 'true' else 'off'
    b = row['bounds']
    print('state=%s checked=%s bounds=%s label=%r'
          % (state, row['checked'], b, (labelled[0]['text'] or labelled[0]['desc'] or '')[:40]))
    if state == want:
        print('OK')
        return 0
    print('TAP %d %d' % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    return 0


if __name__ == '__main__':
    sys.exit(main())
