#!/usr/bin/env python3
"""The string table: every app string in every language it ships, side by side, generated from res/values*/strings.xml.
Writes docs/I18N-STRINGS.md; --check compares instead of writing (exit 1 when the file is stale).

Languages come from Languages.all in app/src/main/java/com/ytfocus/app/Languages.kt, so a third language adds a column
here without touching this script. A plural row is the longest of its quantities: the worst case for a column.

Usage (repo root): python3 tools/i18n-table.py [--check]
"""
import html, os, re, sys

ROOT = next((a for a in sys.argv[1:] if not a.startswith('--')), '.')
CHECK = '--check' in sys.argv
OUT = 'docs/I18N-STRINGS.md'
LANGS_KT = 'app/src/main/java/com/ytfocus/app/Languages.kt'


def p(*parts):
    return os.path.join(ROOT, *parts)


def tags():
    src = open(p(LANGS_KT), encoding='utf-8').read()
    src = re.sub(r'/\*[\s\S]*?\*/', '', src)
    src = re.sub(r'//[^\n]*', '', src)
    found = re.findall(r'Lang\("([a-z]{2,3})"', src)
    if not found:
        sys.exit('i18n-table: no Lang("xx") entry in ' + LANGS_KT)
    return found


def strings_file(tag):
    return p('app/src/main/res/values/strings.xml') if tag == 'en' else p('app/src/main/res/values-%s/strings.xml' % tag)


def un(text):
    text = html.unescape(text).replace("\\'", "'").replace('\\"', '"')
    return text.replace('\n', '\\n')


def load(tag):
    x = open(strings_file(tag), encoding='utf-8').read()
    out = {}
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>([\s\S]*?)</string>', x):
        out[m.group(1)] = un(m.group(2))
    for m in re.finditer(r'<plurals name="([^"]+)">([\s\S]*?)</plurals>', x):
        items = [un(i.group(1)) for i in re.finditer(r'<item quantity="\w+">([\s\S]*?)</item>', m.group(2))]
        if items:
            out[m.group(1)] = max(items, key=len)
    return out


def cell(text):
    return text.replace('|', '\\|')


def build():
    langs = tags()
    tables = {t: load(t) for t in langs}
    keys = sorted(tables['en'])
    lines = []
    lines.append('# String table')
    lines.append('')
    lines.append('Every string the app shows or speaks, in every language it ships. Generated from')
    lines.append('`app/src/main/res/values*/strings.xml` by `tools/i18n-table.py`; `tools/i18n-table-test.js` fails when')
    lines.append('this file is out of date, so it is never edited by hand.')
    lines.append('')
    lines.append('Languages come from `Languages.all` (`app/src/main/java/com/ytfocus/app/Languages.kt`): '
                 + ', '.join('`%s`' % t for t in langs) + '.')
    lines.append('%d rows. A plural row is the longest of its quantities, which is the worst case for a column.'
                 % len(keys))
    lines.append('')
    lines.append('| key | ' + ' | '.join(langs) + ' | chars ' + ' / '.join(langs) + ' |')
    lines.append('|' + '---|' * (len(langs) + 2))
    missing = 0
    for k in keys:
        row = [k]
        lens = []
        for t in langs:
            v = tables[t].get(k)
            if v is None:
                missing += 1
                row.append('(missing)')
                lens.append('0')
            else:
                row.append(cell(v))
                lens.append(str(len(v)))
        lines.append('| ' + ' | '.join(row) + ' | ' + ' / '.join(lens) + ' |')
    lines.append('')
    if missing:
        lines.append('Missing cells: %d (a language is incomplete; LanguagesResourceParityTest and' % missing)
        lines.append('`tools/strings-xml-audit-test.js` fail on the same thing).')
        lines.append('')
    return '\n'.join(lines)


def main():
    text = build()
    target = p(OUT)
    if CHECK:
        current = open(target, encoding='utf-8').read() if os.path.isfile(target) else ''
        if current != text:
            print('i18n-table: %s is out of date; run python3 tools/i18n-table.py' % OUT)
            return 1
        print('i18n-table: %s is current' % OUT)
        return 0
    os.makedirs(os.path.dirname(target) or '.', exist_ok=True)
    open(target, 'w', encoding='utf-8').write(text)
    print('i18n-table: wrote %s (%d lines)' % (OUT, text.count('\n') + 1))
    return 0


if __name__ == '__main__':
    sys.exit(main())
