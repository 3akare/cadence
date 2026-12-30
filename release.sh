#!/usr/bin/env bash
# Publish a successful Android tag run using the existing local signing identity.
set -euo pipefail
cd "$(dirname "$0")"
repo=3akare/cadence
tag=${1:?Usage: ./release.sh v0.3 RUN_ID}
run=${2:?Specify the successful tag workflow run ID}
[[ $tag =~ ^v[0-9]+(\.[0-9]+){1,2}$ && $run =~ ^[0-9]+$ ]] || exit 2
bt=${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}
key="$HOME/.android/cadence-debug.jks"
test -s "$key" || { echo "Missing original signing key" >&2; exit 1; }
sha=$(git rev-parse "refs/tags/$tag^{commit}")
gh api "repos/$repo/actions/runs/$run" | jq -e --arg sha "$sha" --arg tag "$tag" '
  .path == ".github/workflows/android.yml" and .event == "push" and
  .head_branch == $tag and .head_sha == $sha and .conclusion == "success"' >/dev/null
gh release view "$tag" -R "$repo" --json isDraft,isPrerelease |
  jq -e '.isDraft and .isPrerelease' >/dev/null

dir=$(mktemp -d)
trap 'rm -r -- "$dir"' EXIT
if [[ -n ${3:-} ]]; then
  # The GitHub UI or connector can supply the ZIP if CLI redirects fail.
  digest=$(gh api "repos/$repo/actions/runs/$run/artifacts" |
    jq -er '.artifacts[] | select(.name=="cadence-arm64-unsigned" and (.expired|not)) | .digest')
  [[ $digest == "sha256:$(sha256sum < "$3" | cut -d' ' -f1)" ]] || {
    echo "Archive does not match the GitHub Actions digest" >&2
    exit 1
  }
  unzip -p "$3" aligned.apk > "$dir/aligned.apk"
else
  gh run download "$run" -R "$repo" -n cadence-arm64-unsigned -D "$dir"
fi
cd "$dir"
apk="Cadence-${tag#v}.apk"
"$bt/aapt" dump badging aligned.apk > badging.txt
grep -F "package: name='local.cadence'" badging.txt | grep -F "versionName='${tag#v}'"
"$bt/zipalign" -c -P 16 4 aligned.apk
"$bt/apksigner" sign --ks "$key" --ks-pass pass:android --out "$apk" aligned.apk
"$bt/apksigner" verify --print-certs "$apk" > cert.txt
grep -Fx 'Signer #1 certificate SHA-256 digest: 3f6911728470565f6ad605e34360adcd43f8247ca53f918f7dcdbf62ad6310ed' cert.txt
sha256sum "$apk" > SHA256SUMS.txt
gh release upload "$tag" -R "$repo" "$apk" SHA256SUMS.txt --clobber
gh release edit "$tag" -R "$repo" --verify-tag --draft=false --prerelease
