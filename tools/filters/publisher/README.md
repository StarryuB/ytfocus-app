# publisher/

Copies of the scripts for the root of the `ytfocus-filters` repo. The published repo (main, 531f00b) still has the older sign.sh and verify.sh: they write to fixed /tmp names, and verify.sh accepts a wrapped signature, a BOM and CR characters that the app refuses. To use these:
`cp sign.sh verify.sh ../ytfocus-filters/ && cp gitattributes ../ytfocus-filters/.gitattributes`, then commit them in that repo (needs the maintainer). `publisher-test.sh` (one level up) tests them with a throwaway key.
