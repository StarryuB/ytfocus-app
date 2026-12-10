# Force-dark pixel measure: status

Not measured yet. The estimate in docs/CONTRAST_ALL_SURFACES.md (force-dark column) is a model fitted to one Rig reading (#909090 drawn as #777777, 4.28:1); no screenshot of the "Filtering..." hint or the empty-search note was found on the shared machines (searched /data/shared, the screenshot folders and the repo docs).

Needed from the Rig (one Cromite or Chrome page each, then read with `python3 tools/pixel-contrast.py shot.png X0 Y0 X1 Y1`):
1. "Filtering..." hint: m.youtube.com search page (https://m.youtube.com/results?search_query=zzqx) with the keyword "zzqx" blocked, while the first cards are all hidden and the hint is on screen (the hint shows only while every card is hidden and more are being fetched, so capture within the first seconds). Three shots: system light with no force-dark, system dark (YouTube dark page), and force-dark on a light page.
2. Empty-search note ("Hidden by YTFocus filter"): the same page after the filter has hidden everything and the note is drawn. The same three modes.
3. Blocked notice (query contains a blocked word): the same three modes.
Each shot at 1x scale, full width, PNG, not resized, with the page language noted (the text differs in Vietnamese and English).

Tool: tools/pixel-contrast.py (Pillow). Its self test reproduces the 4.28 reading: `python3 tools/pixel-contrast.py --selftest`.
