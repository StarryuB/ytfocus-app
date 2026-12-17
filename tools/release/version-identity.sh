#!/bin/sh
# version-identity.sh <versionName> <versionCode> <owner/repo>
#
# One versionName, one versionCode. If the tag v<versionName> already carries an APK asset named
# ytfocus-<versionName>-vc<other>.apk with other != <versionCode>, this build would be a second
# artifact under the same name with a different code: the release it belongs to is ambiguous and a
# user cannot tell which file is "the" release. Print why, exit 1.
#
#   exit 0  no other versionCode exists for this versionName
#   exit 1  another versionCode is already published under this versionName
#   exit 2  the published side could not be read (no gh, no token, network). The caller fails the
#           gate on it: at release time "could not check" is RED, not a skip. This gate passes only
#           by reading the release and finding no other versionCode under this versionName.
set -u
name=$1
code=$2
repo=$3
command -v gh > /dev/null 2>&1 || { printf 'gh is not installed, so the published releases were not read\n'; exit 2; }
[ -n "${GITHUB_TOKEN:-}${GH_TOKEN:-}" ] || { printf 'no gh token, so the published releases were not read\n'; exit 2; }
assets=$(gh api "repos/$repo/releases/tags/v$name" --jq '.assets[].name' 2>/dev/null)
rc=$?
if [ $rc -ne 0 ]; then
  # a tag with no release yet is the normal first-release case, not an error
  if gh api "repos/$repo/releases/tags/v$name" > /dev/null 2>&1; then
    printf 'the release v%s could not be read\n' "$name"
    exit 2
  fi
  printf 'v%s has no release yet, so no other versionCode exists for it: this build is vc%s\n' "$name" "$code"
  exit 0
fi
for asset in $assets; do
  case "$asset" in
    ytfocus-"$name"-vc*.apk)
      other=$(printf '%s' "$asset" | sed -n "s/^ytfocus-$name-vc\([0-9]*\)\.apk$/\1/p")
      if [ -n "$other" ] && [ "$other" != "$code" ]; then
        printf 'tag v%s already carries %s; this build is vc%s\n' "$name" "$asset" "$code"
        exit 1
      fi ;;
  esac
done
printf 'v%s carries vc%s and no other versionCode for that versionName\n' "$name" "$code"
exit 0
