# Publishing gate

This repo is private. The public repo is a one-time snapshot that was scrubbed by hand. The next
sync must not be a push of this history: the history carries people's names, the build machine's
identifiers, and fixture files that only show their content after decompression. The rule the app's
owner set is simple: nothing secret and nothing personal leaves this repo.

`tools/publish-gate.js` is that rule as a check. It is one command, it fails closed, and it is what
makes the sync repeatable instead of a thing someone has to remember.

## The export

1. Cut a clean tree from the private commit, without history:
   `git -C <private> archive <commit> | tar -x -C <export>` (no `.git`, no worktree files).
   Or `rsync -a --exclude .git --exclude node_modules --exclude build --exclude .gradle <private>/ <export>/`.
2. Do not carry build outputs, `node_modules`, `local.properties` or anything from the signing setup.
3. Run the gate on the export (below). Any finding stops the sync: fix the source, cut a new export.
4. Only on `GATE PASS`, copy the export into the public repo and push it.
5. Record both commits: the private commit the export was cut from, and the public commit that
   resulted. The manifest (`--manifest`) holds both.

Fixtures are the part a hand check misses: every `.gz` file in the tree is decompressed and scanned,
and a `.gz` that will not decompress is a finding, not a skip.

## What it scans

Every file in the tree, after decompression where the name says gzip. Binary files that are not build
outputs are counted and skipped, not read.

| Rule | What it means |
|---|---|
| `phone-vn` | a mobile number in the local format |
| `home-path` | a path under the private build machine's home or shared directories |
| `machine-name` | a private machine name |
| `private-repo` | this repo's owner/name |
| `token-shape` | something shaped like a GitHub or AWS access token |
| `private-key` | a private key block |
| `keystore` | a signing keystore reference or a store/key password assignment |
| `personal-email` | a personal mail domain |
| `person-name` | a person's name |
| `build-output` | a file under a `build/` directory, or an apk, aab, jar, jks, keystore, p12, dex, class or so |
| `unreadable-fixture` | a `.gz` that does not decompress |
| `unreadable-metadata` | `git log` failed on a tree that has history |

Commit metadata is scanned too: with `.git` present, every commit's author, committer and subject
line goes through the same rules. A snapshot that carries this history fails on the first commit.

## Running it

```
node tools/publish-gate.js --tree <export> --private-sha <private commit> \
     [--public-sha <public commit>] [--compare <previous public tree>] [--manifest <file>] [--json]
```

- `--private-sha` is required. `--public-sha` is recorded when the push has happened; without it the
  run prints a WARN and the manifest says `unrecorded`.
- `--compare DIR` scans only the files whose bytes differ from that tree, so an incremental sync
  checks the diff it is about to push and nothing else.
- Exit codes: `0` clean, `1` findings, `2` bad usage or an unreadable input. A missing argument is
  `2`, never `0`.

Each finding prints the path, the line, the rule id and a masked match. The match is masked because
the gate runs in logs; the line number is what the operator needs to open the file.

## The pin that keeps it honest

`tools/publish-gate-test.js` plants samples in throw-away trees: a number in a text file, a build-box
path inside a `.gz`, a token shape, a build output, a broken fixture, a changed file under
`--compare`. Each must exit non-zero, and a clean tree must exit 0. It also requires the gate, its
test and this document to scan clean, so the gate cannot red every sync of its own repo.

## Limits, stated plainly

The gate reads text. It does not look inside images, PDFs or archives other than gzip, it cannot tell
a planted sample from a real number, and it does not know whether a name is a person's. A `GATE PASS`
means nothing on the rule list is in the tree. It does not replace reading the diff before a push.
