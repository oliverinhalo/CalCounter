#!/usr/bin/env bash
# Says, as a GitHub step output, whether HEAD merges a branch that already passed this workflow with exactly the same files.
# Only a run since the last release counts, because updating from that release is one of the tests.
set -euo pipefail
cd "$(dirname "$0")/.."

runs="repos/$GITHUB_REPOSITORY/actions/workflows/build.yml/runs"

results_since() {
    gh api -X GET "$runs" -f head_sha="$branch" --jq ".workflow_runs[] | select(.created_at >= \"$1\") | .conclusion // \"none\""
}

tested=false
if branch=$(git rev-parse -q --verify "HEAD^2") && git diff --quiet "$branch" HEAD &&
    released=$(gh api "repos/$GITHUB_REPOSITORY/releases/latest" --jq .published_at); then
    # GitHub can take a while to list a run that has just ended as passed.
    for wait in 0 15 30; do
        sleep "$wait"
        results=$(results_since "$released") || break
        if grep -qx success <<< "$results"; then
            tested=true
            break
        fi
        grep -qx none <<< "$results" || break
    done
fi
echo "tested=$tested"
