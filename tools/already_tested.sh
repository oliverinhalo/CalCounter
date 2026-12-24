#!/usr/bin/env bash
# Says, as a GitHub step output, whether HEAD merges a branch that already passed this workflow with exactly the same files.
# Only a run since the last release counts, because updating from that release is one of the tests.
set -euo pipefail
cd "$(dirname "$0")/.."

passed=0
if branch=$(git rev-parse -q --verify "HEAD^2") && git diff --quiet "$branch" HEAD; then
    released=$(gh api "repos/$GITHUB_REPOSITORY/releases/latest" --jq .published_at) &&
        passed=$(gh api -X GET "repos/$GITHUB_REPOSITORY/actions/workflows/build.yml/runs" -f head_sha="$branch" -f status=success -f created=">=$released" --jq .total_count) ||
        passed=0
fi
[[ $passed -gt 0 ]] && echo "tested=true" || echo "tested=false"
