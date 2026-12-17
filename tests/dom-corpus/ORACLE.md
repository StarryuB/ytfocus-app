# The over-hide oracle

`tests/dom-corpus/oracle-sweep.js` measures one question over the whole captured corpus: how
many real content cards does the filter hide that it should not, and how many does it leave
that it should hide. It is a measuring tool, not a test: it prints numbers and never fails a
build.

## What the oracle decides, and who decides it

A rule decides, not a person, so the same page always scores the same way. The rules are:

- **Real content card**: an element matching `selectors.containers` in the rendered page that
  also carries a readable title or channel name (`lib/harness.js`, `cards()`). A card drawn by
  a renderer that is not in `containers` is not counted at all.
- **Hidden**: the element carries `.ytf-keyword-hidden`, or an ancestor or a descendant of it
  does (`cardHidden()`).
- **Keyword for a page**: one keyword that must match nothing (`zzq` + the page hash) and the
  first card's own title, first 60 characters. Both come from the page itself, never from a
  list written by hand.
- **Should be hidden**: the card's title or channel contains a keyword, compared as a
  substring, the way the matcher runs.
- **Exception**: a `/results` page whose query contains a blocked word hides the whole result
  set on purpose (README, "How it works"). There the oracle flips: every card hidden is
  correct and any card left visible is not.

## Where the oracle is vague, stated instead of rounded away

- A card whose renderer is missing from `selectors.containers` is invisible to the count. If
  YouTube ships a new card shape, this measurement will read clean while the filter is wrong
  about that shape.
- Only the title and the channel are read. A keyword that appears only in a description, a
  topic or an overlay is not part of the "should hide" decision.
- The keyword layer is measured with the card toggles off, so a hide caused by a toggle cannot
  be mistaken for a keyword hide, and a toggle's over-hide is not measured here.

## Running it

A full corpus does not fit in one process (jsdom does not release page documents), so run it
in shards and merge:

    for i in $(seq 0 39); do node tests/dom-corpus/oracle-sweep.js --shard $i/40 > /tmp/or-$i.json; done
    node tests/dom-corpus/oracle-sweep.js --merge /tmp/or-*.json

One shard of 40 is about 29 pages and 8 s on a 1 vCPU box; the whole 1,155-page corpus is
about 330 s. The merge prints one line per page type plus the totals the report quotes.

## The keyword is not a keyword a person typed

The measurement takes the keyword from the page's own first card title, and a title is not a
query a user wrote: `" !"` is the exclusion operator (`parseKw`, `injection.js`), and `‼` (U+203C
plus U+FE0F) becomes `!!` under NFKC. A title like "Best Of !! Part 2" would therefore carry an
exclusion that removes the very card the oracle expects to see hidden, and the page would be
scored as an under-hide that is not one.

So the sweep cuts the prefix at the first `\s+[!‼]` after NFKC, refuses a prefix that starts with
`=` or `^` (the other operators), and keeps the first 60 characters. The oracle must avoid the
keyword syntax before it can expect a literal match. Measured before this fix: 7 under-hide;
after it: 1 (2026-12-17).

## A blocked page is not scored

When the watched video matches a keyword the app hides the whole page with CSS: `html` gets
`ytf-blocked` and an `#ytf-unavailable` panel replaces the body. Every card on that page is then
hidden by the stylesheet, and **no card carries `.ytf-keyword-hidden`**, so scoring by card class
would read the page as "hid nothing" and count its related cards as real cards showing.

Such a page is therefore not scored at all: the video matched the keyword, the related cards are
hidden by rule, and they are neither "cards showing" nor an over-hide. The sweep records the file
in `blockedPages` and the merge prints the count. Measured 2026-12-17 over 1,155 pages: 1 blocked
page, `watch-comments/watch-comments-08-d11e120e049cbc2c.html.gz`, and it was the single
under-hide the run reported before this rule; with the rule the run reads 0 over-hide and 0
under-hide.
