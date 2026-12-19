#!/usr/bin/env bash
# Merge one PR, the whole way, in one place.
#
#   tools/merge-pr.sh <pr-number> <head-sha> [--dry-run]
#
# Every step below used to be typed by hand, and twice on 2026-12-19 a hand-typed chain skipped a step
# silently: once the merge-tree check never ran and the merge went through anyway, once the merge-log row was
# never written. A step that cannot run must kill the script, not be skipped, so this file runs with
# `set -euo pipefail` and checks its own preconditions before it touches anything.
#
# What it does, in order:
#   1. checks the arguments and that <head-sha> really is the PR's head (40 characters, exact match)
#   2. requires every CI check on that sha to be SUCCESS and no review to be open
#   3. fetches the branch under the exact refspec (never trusting a ref that happens to be there)
#   4. merge-tree check in the merge worktree: reset to origin/main, merge --no-commit --no-ff, assert no
#      conflicts, run tools/doc-line-refs.py --check, abort. Prints "CHECK COMPLETE" only after all of that.
#   5. merges with --match-head-commit <the same sha>
#   6. writes the merge-log row itself, as `pending`, and prints the merge commit
#
# Environment:
#   MERGE_WT    the worktree used for the merge-tree check   (default /data/home/wtM)
#   MERGE_LOG   the merge log to append the row to           (default /data/home/merge-log.md)
#   MERGE_REMOTE  the git remote                             (default origin)
#
# The CI-on-main result is NOT this script's job: it cannot know it yet. Flip the row to success once the run
# on main for the printed merge commit is green.

set -euo pipefail

die() { printf 'merge-pr: %s\n' "$*" >&2; exit 1; }

[ $# -ge 2 ] || die "usage: tools/merge-pr.sh <pr-number> <head-sha> [--dry-run]"
PR=$1
SHA=$2
DRY=no
[ "${3:-}" = "--dry-run" ] && DRY=yes

case "$PR" in ''|*[!0-9]*) die "pr number must be digits, got '$PR'";; esac
[ "${#SHA}" -eq 40 ] || die "head sha must be 40 characters (got ${#SHA}): --match-head-commit needs the full sha"
case "$SHA" in *[!0-9a-f]*) die "head sha must be lowercase hex: '$SHA'";; esac

MERGE_WT=${MERGE_WT:-/data/home/wtM}
MERGE_LOG=${MERGE_LOG:-/data/home/merge-log.md}
REMOTE=${MERGE_REMOTE:-origin}

[ -d "$MERGE_WT/.git" ] || [ -f "$MERGE_WT/.git" ] || die "merge worktree '$MERGE_WT' is not a git worktree (set MERGE_WT)"
[ -f "$MERGE_LOG" ] || die "merge log '$MERGE_LOG' does not exist (set MERGE_LOG); refusing to merge without somewhere to record it"

# ---- 1. the sha must be the PR's head --------------------------------------------------------------------
read -r HEAD_SHA BRANCH TITLE <<EOF
$(gh pr view "$PR" --json headRefOid,headRefName,title -q '.headRefOid + " " + .headRefName + " " + .title')
EOF
[ -n "${HEAD_SHA:-}" ] || die "cannot read PR #$PR"
[ "$HEAD_SHA" = "$SHA" ] || die "PR #$PR head is $HEAD_SHA, not $SHA: if the head moved, its CI is not this CI"

# ---- 2. every check green, no review open ---------------------------------------------------------------
STATES=$(gh pr checks "$PR" --json state -q '.[].state' | sort -u | tr '\n' ' ')
[ -n "$STATES" ] || die "PR #$PR has no checks; nothing proves it"
case "$STATES" in
  "SUCCESS "*) ;;
  *) die "PR #$PR checks are not all green: $STATES";;
esac
COUNT=$(gh pr checks "$PR" --json state -q 'length')
SUCCESSES=$(gh pr checks "$PR" --json state -q '[.[]|select(.state=="SUCCESS")]|length')
[ "$COUNT" = "$SUCCESSES" ] || die "PR #$PR has $SUCCESSES of $COUNT checks green"
DECISION=$(gh pr view "$PR" --json reviewDecision -q '.reviewDecision // ""')
case "$DECISION" in ''|APPROVED) ;; *) die "PR #$PR review decision is $DECISION";; esac
echo "merge-pr: PR #$PR head $SHA, $SUCCESSES/$COUNT checks green, no open review"

# ---- 3. fetch the exact refspec --------------------------------------------------------------------------
git -C "$MERGE_WT" fetch -q "$REMOTE" "+refs/heads/$BRANCH:refs/remotes/$REMOTE/$BRANCH"
git -C "$MERGE_WT" rev-parse --verify --quiet "refs/remotes/$REMOTE/$BRANCH" >/dev/null \
  || die "fetch did not produce refs/remotes/$REMOTE/$BRANCH"
FETCHED=$(git -C "$MERGE_WT" rev-parse "refs/remotes/$REMOTE/$BRANCH")
[ "$FETCHED" = "$SHA" ] || die "$REMOTE/$BRANCH is $FETCHED, not $SHA"

# ---- 4. merge-tree check ---------------------------------------------------------------------------------
git -C "$MERGE_WT" fetch -q "$REMOTE" main
git -C "$MERGE_WT" reset -q --hard "$REMOTE/main"
BASE=$(git -C "$MERGE_WT" rev-parse --short HEAD)
echo "merge-pr: merge-tree check against $REMOTE/main at $BASE"

# any failure between here and the abort leaves the worktree mid-merge, so clean up on the way out
cleanup() {
  if git -C "$MERGE_WT" rev-parse -q --verify MERGE_HEAD >/dev/null 2>&1; then
    git -C "$MERGE_WT" merge --abort >/dev/null 2>&1 || true
  fi
}
trap cleanup EXIT

git -C "$MERGE_WT" merge --no-commit --no-ff "$REMOTE/$BRANCH" >/dev/null 2>&1 || true
CONFLICTS=$(git -C "$MERGE_WT" status --porcelain | grep -cE '^(UU|AA|DU|UD|AU|UA|DD)' || true)
[ "$CONFLICTS" = "0" ] || die "merge would conflict in $CONFLICTS file(s); rebase the branch, do not resolve it here"
if ! git -C "$MERGE_WT" rev-parse -q --verify MERGE_HEAD >/dev/null 2>&1; then
  die "the merge did not start (already up to date?); nothing was checked"
fi
( cd "$MERGE_WT" && python3 tools/doc-line-refs.py --check ) || die "doc-line-refs is red on the merged tree"
git -C "$MERGE_WT" merge --abort
trap - EXIT
echo "CHECK COMPLETE: no conflicts, doc-line-refs ok on the merged tree"

if [ "$DRY" = yes ]; then
  echo "merge-pr: dry run, not merging"
  exit 0
fi

# ---- 5. merge ---------------------------------------------------------------------------------------------
gh pr merge "$PR" --merge --match-head-commit "$SHA" >/dev/null
git -C "$MERGE_WT" fetch -q "$REMOTE" main
MERGE_SHA=$(git -C "$MERGE_WT" rev-parse "$REMOTE/main")
git -C "$MERGE_WT" log -1 --format='%s' "$MERGE_SHA" | grep -q "Merge pull request #$PR " \
  || die "origin/main is at $MERGE_SHA, which is not the merge of #$PR; check by hand"
echo "merge-pr: merged #$PR as $MERGE_SHA"

# ---- 6. the merge-log row, written here so it cannot be forgotten ------------------------------------------
WHEN=$(TZ=Asia/Ho_Chi_Minh date +%Y-%m-%dT%H:%M:%S%:z)   # the merge log is local +07, and the dev box is UTC
printf '| #%s | %s | %s | pending | %s (#%s) |\n' \
  "$PR" "$(git -C "$MERGE_WT" rev-parse --short "$MERGE_SHA")" "$WHEN" "$TITLE" "$PR" >> "$MERGE_LOG"
echo "merge-pr: merge-log row written to $MERGE_LOG (status pending until CI on main is green)"
echo "merge-pr: $MERGE_SHA"
