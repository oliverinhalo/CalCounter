#!/usr/bin/env bash
# Builds the signed APK and publishes it with this version's section of CHANGELOG.md as the notes.
set -euo pipefail
cd "$(dirname "$0")/.."

version=$1
out=build/release
apk=$out/CalCounter-$version.apk
mkdir -p "$out"

./gradlew :app:assembleRelease
cp app/build/outputs/apk/release/app-release.apk "$apk"

# For tools/read_report.sh. Only this very build's own one fits.
mapping=$out/CalCounter-$version-mapping.txt.gz
gzip -9 -c app/build/outputs/mapping/release/mapping.txt > "$mapping"

apksigner=$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -1)
certificate=$("$apksigner" verify --print-certs "$apk" | sed -n 's/.*certificate SHA-256 digest: //p')
[[ -n $certificate ]]

{
    awk -v heading="## $version" '$0 == heading { on = 1; next } /^## / { on = 0 } on' CHANGELOG.md
    echo
    echo "**Install:** download \`CalCounter-$version.apk\` on the phone and open it. It installs over the version you have and keeps your diary."
    echo
    echo "<sub>For Android 14 or later on 64-bit Arm. SHA-256 $(sha256sum "$apk" | cut -d' ' -f1). Signing certificate $certificate.</sub>"
} > "$out/notes.md"

# An older version that finishes after a newer one must not take its place as the latest.
current=$(gh api "repos/$GITHUB_REPOSITORY/releases/latest" --jq .tag_name 2> /dev/null) || current=v0
newest=$(printf '%s\n' "$current" "v$version" | sort -V | tail -1)

gh release create "v$version" "$apk" "$mapping" --repo "$GITHUB_REPOSITORY" --target "$GITHUB_SHA" --title "CalCounter $version" --notes-file "$out/notes.md" --latest="$([[ $newest == "v$version" ]] && echo true || echo false)"
