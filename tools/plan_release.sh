#!/usr/bin/env bash
# Decides whether version.properties holds a version that hasn't been released yet, as GitHub step outputs.
# Fails when the app changed but the version didn't, because such a change would never reach the phone.
set -euo pipefail
cd "$(dirname "$0")/.."

shipped=(app/src/main app/build.gradle.kts app/proguard-rules.pro domain/src/main domain/build.gradle.kts gradle/libs.versions.toml)
value() { sed -n "s/^$1=//p"; }

version=$(value versionName < version.properties)
code=$(value versionCode < version.properties)
[[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "::error::versionName '$version' isn't like 1.2.3" >&2; exit 1; }

if git rev-parse -q --verify "refs/tags/v$version" > /dev/null; then
    if ! git diff --quiet "v$version" HEAD -- "${shipped[@]}"; then
        echo "::error::The app changed since v$version. Raise versionName and versionCode in version.properties." >&2
        exit 1
    fi
    echo "v$version is already released and the app hasn't changed since." >&2
    echo "publish=false"
    exit 0
fi

if previous=$(git describe --tags --abbrev=0 --match 'v[0-9]*' 2> /dev/null); then
    old=$(git show "$previous:version.properties" | value versionCode)
    ((code > old)) || { echo "::error::versionCode $code must be above $old, or phones will refuse the update." >&2; exit 1; }
fi
grep -q "^## $version\$" CHANGELOG.md || { echo "::error::CHANGELOG.md has no section for $version" >&2; exit 1; }
echo "publish=true"
echo "version=$version"
