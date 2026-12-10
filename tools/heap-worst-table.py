#!/usr/bin/env python3
"""Worst-case heap table of docs/MEMORY.md ("Worst case by heap size"), recomputed from the constants in the code.
Theory, not measured. Each formula names the Kotlin line it copies (base bc27861d). Integer division follows Kotlin (Long)."""
import re, sys
MiB = 1024 * 1024
def flow_limit(h):   # TcpBridge.kt:68
    v = 256 - 3 * (256 - (h >> 20)) // 2
    return max(32, min(256, v))
def up_window(h):    # TcpBridge.kt:70
    return min(65535, max(16384, h // 4096))
def first_flight(h): return min(32768, up_window(h))        # :72
def read_buffer(h):  return min(16384, max(8192, h // 8192)) # :74
def tail_limit(h):   return min(16 * MiB, max(4 * MiB, h // 16))        # Http1.kt:1315
def body_limit(h):   return min(40 * MiB, max(8 * MiB, h // 5))         # Http1.kt:1328
def heap_cap(const_cap, per_byte, h):                                    # Http1.kt:1304-1308
    room = (h // 3 if h < (128 << 20) else h // 5 * 2) - 16 * MiB
    return 0 if room <= 0 else min(const_cap, room // per_byte)
DNS_QUERY_MAX = 4096
def worst(hm):
    h = hm * MiB
    lone = heap_cap(6 * MiB, 9, h) * 9                 # MAX_REWRITE 6 MiB, HTML factor 8 + 1 (Http1.kt:234,242,238)
    body = max(body_limit(h), lone)
    fl = flow_limit(h)
    per = up_window(h) + 2 * first_flight(h) + read_buffer(h) + 2 * (2 + DNS_QUERY_MAX)
    return (body + tail_limit(h) + fl * per) / MiB + 30.4 + 12.9, fl, up_window(h)
if __name__ == "__main__":
    doc = {}
    for l in open('docs/MEMORY.md'):
        m = re.match(r'\| (\d+) \| (\d+) \| (\d+) \| ([\d.]+) \| ([\d.]+)% \|', l)
        if m: doc[int(m[1])] = (int(m[2]), int(m[3]), float(m[4]), float(m[5]))
    bad = 0
    print("heap flows window  code_total code_pct | doc_total doc_pct  verdict")
    for hm in sorted(set(doc) | {96, 128, 192, 256, 512}):
        t, fl, w = worst(hm)
        d = doc.get(hm)
        v = "not in doc" if not d else ("ok" if (d[0], d[1]) == (fl, w) and abs(d[2] - t) < 0.06 and abs(d[3] - 100 * t / hm) < 0.06 else "MISMATCH")
        bad += v == "MISMATCH"
        print(f"{hm:4d} {fl:5d} {w:6d} {t:10.2f} {100*t/hm:7.1f} | {d[2] if d else '-':>9} {d[3] if d else '-':>7}  {v}")
    sys.exit(1 if bad else 0)
