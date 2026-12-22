#!/usr/bin/env bash
# Turns the technical part of a problem report into exact source lines, with the names that were shortened in the release.
#
#     tools/read_report.sh <report.txt> [mapping.txt.gz]
#
# Without a mapping, it's taken from the release that the report names.
set -euo pipefail

report=$1
mapping=${2:-}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

if [[ -z $mapping ]]; then
    version=$(sed -n 's/^CalCounter \([0-9.]*\),.*/\1/p' "$report" | head -1)
    mapping=$work/mapping.txt.gz
    curl -fsSL -o "$mapping" "https://github.com/oliverinhalo/CalCounter/releases/download/v$version/CalCounter-$version-mapping.txt.gz"
fi
gzip -dc "$mapping" > "$work/mapping.txt"
"${ANDROID_HOME:?}/cmdline-tools/latest/bin/retrace" "$work/mapping.txt" "$report"
