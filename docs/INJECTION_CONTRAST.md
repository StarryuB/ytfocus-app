# In-page text contrast

Run: `node tools/injection-contrast-test.js`. WCAG 2.x ratios, computed from the colours in injection.js. The force-dark values are a model, not a measurement: the text lightness is inverted (255 minus the value, plus 0 to 16), fitted to one Rig reading (#909090 drawn as #777777, 4.28:1 on #0f0f0f).

| text | where | light page (#fff) | dark page (#0f0f0f) | force-dark |
|---|---|---|---|---|
| #606060 | "Filtering..." hint on a light page; notice detail line on the notice's own white | 6.29 | not drawn on dark | 7.24 to 8.74 (model) |
| #aaaaaa | "Filtering..." hint on a dark page | not drawn on light | 8.25 | not applicable (picked only when the page background reads dark) |
| #0f0f0f | notice title, on the notice's own white | 19.17 | not drawn on dark | not applicable |

The hint picks its colour from the page theme: the script reads the computed background luminance of the page and uses #606060 on a light page, #aaaaaa on a dark one. No single grey passes on both white and #0f0f0f (the best, #797979, gives 4.35 and 4.40), so a fixed colour could not fix the old #909090 hint, which read 3.19 on a light page and 4.28 under force-dark. The pick happens both when the hint is created and when it is updated, so a theme flip while the hint is up recolours it. The test pins every text colour the script draws, inline styles and returned strings alike, with these ratios.

The blocked-video icon is a non-text part (minimum 3:1). Its fill is #909090: 3.19 on a light page, 6.00 on a dark page, 3.81 to 4.79 under force-dark by the model. The slash stroke is #fff on that fill, 3.19. The play triangle inside is the fill colour at 45% opacity over the same fill, decorative, no minimum. The test pins the fill and stroke colours and these ratios.
