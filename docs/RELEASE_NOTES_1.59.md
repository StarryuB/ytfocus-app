# YTFocus 1.59 release notes (DRAFT)

Changes between the previous build and this one. versionCode 69, versionName 1.59.

## Verified
- A page the filter emptied still loads more. The infinite-scroll sentinel used to sit inside the hidden block at height 0, so YouTube never asked for the next page (0 visible cards, 27 hidden nodes, 18 s, no request). The sweep now leaves any block that holds a sentinel visible and hides its cards one by one; the same page then pulled 60 -> 155 cards, 16 -> 97 visible, over six scroll rounds. The filler keys on visible cards, not page height. (`tools/continuation-sentinel-test.js`)

## Not verified
- No device run in this tree yet; the rig run follows the build.
