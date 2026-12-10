#!/bin/sh
# Median and p95 of the leaf-forge time ("TTFB forge <host> <ms>ms") from a DEBUGGABLE build's logcat.
# Usage:  tools/rig-forge-stats.sh [logfile]      (no argument: reads `adb logcat -d -s YTF-TTFB`, so ADB may be set to e.g. "adb -s SERIAL")
# Run it after a cold start of the filter (fresh process) and a few YouTube pages: the first visit to each host forges a leaf, later visits hit the cache and log nothing.
# Output: n, min, median, p95, max in ms, plus the five slowest hosts. Numbers are what the rig measured, nothing is estimated here.
ADB=${ADB:-adb}
if [ -n "$1" ]; then SRC=$(cat "$1"); else SRC=$($ADB logcat -d -s YTF-TTFB 2>/dev/null); fi
printf '%s\n' "$SRC" | awk '
  /TTFB forge / {
    for (i = 1; i <= NF; i++) if ($i == "forge") { h = $(i + 1); v = $(i + 2); sub(/ms$/, "", v); if (v ~ /^[0-9.]+$/) { n++; a[n] = v + 0; host[n] = h } }
  }
  END {
    if (n == 0) { print "no \"TTFB forge\" lines (release build logs none; restart the filter: the leaf cache is in memory)"; exit 1 }
    for (i = 2; i <= n; i++) { x = a[i]; hx = host[i]; j = i - 1; while (j >= 1 && a[j] > x) { a[j + 1] = a[j]; host[j + 1] = host[j]; j-- } a[j + 1] = x; host[j + 1] = hx }
    med = (n % 2) ? a[(n + 1) / 2] : (a[n / 2] + a[n / 2 + 1]) / 2
    k = int(0.95 * n); if (k < 0.95 * n) k++; if (k < 1) k = 1
    printf "n=%d min=%.1f median=%.1f p95=%.1f max=%.1f (ms)\n", n, a[1], med, a[k], a[n]
    print "slowest:"
    for (i = n; i >= 1 && i > n - 5; i--) printf "  %s %.1f ms\n", host[i], a[i]
  }'
