#!/usr/bin/env python3
"""Tap the centre of the first UI node whose text or content-desc equals (else contains) ARGV[1].

Used by tools/rig-on-measure.sh on the API 34 emulator: the picker rows and the wizard buttons are plain
Compose text nodes, and uiautomator's dump is the only stable way to find them without hard-coded pixels.
"""
import re
import subprocess
import sys

SERIAL = sys.argv[2] if len(sys.argv) > 2 else "emulator-5554"
ADB = ["adb", "-s", SERIAL]
want = sys.argv[1].lower()

subprocess.run(ADB + ["shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
xml = subprocess.run(ADB + ["shell", "cat", "/sdcard/ui.xml"], capture_output=True, text=True).stdout
exact, part = [], []
for m in re.finditer(r"<node[^>]*>", xml):
    node = m.group(0)
    text = (re.search(r'text="([^"]*)"', node) or [None, ""])[1]
    desc = (re.search(r'content-desc="([^"]*)"', node) or [None, ""])[1]
    box = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
    if not box:
        continue
    x1, y1, x2, y2 = map(int, box.groups())
    hit = ((x1 + x2) // 2, (y1 + y2) // 2, text or desc)
    if text.lower() == want or desc.lower() == want:
        exact.append(hit)
    elif want in text.lower() or want in desc.lower():
        part.append(hit)
hits = exact or part
if not hits:
    print("NO-NODE", sys.argv[1])
    sys.exit(2)
x, y, label = hits[0]
print("TAP", x, y, repr(label), "exact" if exact else "partial")
subprocess.run(ADB + ["shell", "input", "tap", str(x), str(y)])
