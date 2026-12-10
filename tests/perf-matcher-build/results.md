# matcher build cost (node stand-in running the real injection.js matcher, NOT phone/Chrome/JVM). Tree abf17af6.
Bench: tools/matcher-build-bench.js <rev> [keywords]. Mixed lines (plain, =exact, ^starts, !excl, accented). cold = first build in a fresh process (includes engine compile of the matcher code), warm = median of builds 11-20 in one process. 3 fresh processes per size.
parse = load-time parseKw of every line (NFKC + norm); index = first anyKw call, which builds the Aho-Corasick index lazily; the second call builds nothing (0.02-0.04 ms).
| keywords | cold parse | cold index | warm parse | warm index |
| 200 | 4.2-7.5 ms | 1.0-1.1 | 0.34 | 0.18 |
| 2000 | 8.1-9.4 | 6.5-9.3 | 4.4 | 3.8-4.4 |
| 20000 | 47-49 | 111-113 | 44-46 | 98-117 |
2000 keywords: ~15-19 ms cold once per page document on a desktop-class CPU (phone slower; not measured).

Code check (abf17af6):
- injection.js: `kws`/`showKw`/`hideCh`/`showCh` are parsed ONCE at script load (line 169-171). The index is built lazily by anyOf on first use and cached on the list (`list._ytfIx`, rebuilt only if list length changes, which never happens: lists are built once). No regex is compiled per keyword (matching is Aho-Corasick + indexOf). Per card, nothing is rebuilt. SPA navigation (script stays) rebuilds nothing.
- Per page load (each HTML document gets a fresh JS context): parse + index again. Unavoidable inside JS (no state survives a document) unless persisted, which is not worth ~15 ms.
- Config change: CFG is baked into the script text, so the new config applies on the next document load; rebuild then = the numbers above.
- Kotlin side PageInjector.payload(): cached by FilterConfig.version (VersionedCache), so toJson of the keyword list + String.replace on the 55 KB template run once per config version, not per page. Not measured (not run).
Conclusion: no unnecessary rebuild found. No RED, no cache proposal. Not measured: phone/Chrome time, Kotlin build() time.
