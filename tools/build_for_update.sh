#!/usr/bin/env bash
# Builds what tools/update_test.py installs, all signed with the same throwaway key:
#
#   build/update/previous.apk   the last release, from its tag, which is checked out in build/previous
#   build/update/this.apk       this version, but it looks for updates on the computer that runs the test
#   build/update/later.apk      the same code as version 99.0.0
set -euo pipefail
cd "$(dirname "$0")/.."

this=$(sed -n 's/^versionName=//p' version.properties)
previous=$(git tag --list 'v[0-9]*' --sort=-version:refname | grep -vxF "v$this" | head -1)
echo "Updating from $previous to $this"

tools/signing_key.sh throwaway
rm -rf build/previous build/update
mkdir -p build/update
git worktree prune
git worktree add --detach build/previous "$previous"
cp calcounter.jks keystore.properties build/previous/

build() {
    (cd "$1" && ./gradlew :app:assembleRelease -PtestAbi=x86_64 "${@:3}")
    cp "$1/app/build/outputs/apk/release/app-release.apk" "build/update/$2.apk"
}
build build/previous previous
build . this -PtestReleases=http://localhost:8000/latest
build . later -PtestReleases=http://localhost:8000/latest -PtestLaterVersion=99.0.0
