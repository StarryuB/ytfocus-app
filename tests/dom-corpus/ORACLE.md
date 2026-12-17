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
