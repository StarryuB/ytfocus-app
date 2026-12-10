#!/usr/bin/env python3
"""r8-reflection-audit: app/proguard-rules.pro is empty and R8 shrinks and obfuscates release AND debug. That is safe only while main code never finds app code by name.
This check scans app/src/main for the patterns R8 breaks and fails on any hit outside ALLOWED (each entry: why it is safe). Add a keep rule AND an entry when a new one is needed. Text scan only, nothing built."""
import os, re, sys
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main')
PATTERNS = [
    ('Class.forName', r'Class\.forName\s*\('),
    ('reflective member lookup', r'\.(?:getDeclared(?:Method|Field|Constructor|Fields|Methods)|getMethod|getField|getConstructor|getMethods|getFields)\s*\('),
    ('java.lang.reflect / kotlin.reflect', r'java\.lang\.reflect|kotlin\.reflect|\bmemberProperties\b|\.declaredFields\b'),
    ('ServiceLoader', r'\bServiceLoader\b'),
    ('JS interface', r'addJavascriptInterface|@JavascriptInterface'),
    ('Proxy.newProxyInstance', r'Proxy\.newProxyInstance'),
    ('enum by string', r'\benumValueOf\b|\benumValues\b|\.valueOf\(\s*"|\b[A-Z]\w*\.valueOf\(\s*\w+\s*\)'),
    ('class name as data', r'(?:::class|\.javaClass)\.(?:name|qualifiedName|canonicalName|typeName)\b|\.javaClass\.name\b'),
    ('resource by name', r'getIdentifier\s*\('),
]
# (file, pattern name, substring of the line) -> why R8 cannot hurt
ALLOWED = [
    ('vpn/YtVpnService.kt', 'reflective member lookup', 'LinkProperties::class.java.getMethod', 'framework class: R8 never renames or removes android.jar members'),
    ('proxy/Http1.kt', 'class name as data', 'e.javaClass.name', 'debug text in lastFailure only; an app exception class shows an obfuscated name (mapping.txt decodes it)'),
]
bad = []; scanned = 0
for d, _, fs in os.walk(ROOT):
    for f in fs:
        if not f.endswith('.kt'): continue
        scanned += 1
        p = os.path.join(d, f); rel = os.path.relpath(p, os.path.join(ROOT, 'java', 'com', 'ytfocus', 'app')) if '/java/com/ytfocus/app/' in p else f
        for i, line in enumerate(open(p, encoding='utf-8'), 1):
            if re.match(r'\s*(/\*|\*|//)', line): continue
            code = re.sub(r'//.*$', '', line)
            for name, rx in PATTERNS:
                if re.search(rx, code) and not any(a[0] == rel and a[1] == name and a[2] in line for a in ALLOWED):
                    bad.append('%s:%d %s: %s' % (rel, i, name, line.strip()[:100]))
MIN_FILES = int(os.environ.get('YTF_MIN_MAIN_FILES', '40'))   # a wrong ROOT scans nothing and would print ok
if scanned < MIN_FILES: bad.append('scan saw only %d main files under %s (expected >= %d): wrong path or an empty checkout' % (scanned, os.path.normpath(ROOT), MIN_FILES))
for b in bad: print('FAIL ' + b)
print('check-r8-reflection: %s' % ('FAILED (%d): add a -keep rule to app/proguard-rules.pro and an ALLOWED entry' % len(bad) if bad else 'ok'))
sys.exit(1 if bad else 0)
