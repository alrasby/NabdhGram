#!/usr/bin/env bash
set -euo pipefail

[[ "$VALIDATION_RUN" =~ ^[0-9]+$ ]]
test "$(git rev-parse HEAD)" = "$GITHUB_SHA"
run=$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$VALIDATION_RUN")
jq -e --arg repo "$GITHUB_REPOSITORY" '
    .head_repository.full_name == $repo
    and .path == ".github/workflows/nabdhgram-identity-build.yml"
    and .event == "pull_request"
    and .status == "completed"
    and .conclusion == "success"
' <<< "$run" >/dev/null || { echo "::error::Expected a successful Android pull-request run from this repository"; exit 1; }

# Actions removes the pull_requests association after some merged branches
# are deleted. Resolve the merged PR from the tested head commit instead.
head=$(jq -er '.head_sha | select(test("^[0-9a-f]{40}$"))' <<< "$run")
gh api --paginate "repos/$GITHUB_REPOSITORY/commits/$head/pulls" |
    jq -es --arg repo "$GITHUB_REPOSITORY" --arg head "$head" --arg merge "$GITHUB_SHA" '
        flatten | any(
            .base.repo.full_name == $repo and .base.ref == "main"
            and .head.repo.full_name == $repo and .head.sha == $head
            and .merged_at != null and .merge_commit_sha == $merge
        )
    ' >/dev/null || { echo "::error::Android run does not match the PR merged at the approved revision"; exit 1; }

evidence=$(mktemp -d)
trap 'rm -rf -- "$evidence"' EXIT
gh run download "$VALIDATION_RUN" --repo "$GITHUB_REPOSITORY" --name nabdh-card-android-evidence --dir "$evidence"
test "$(cat "$evidence/validated-source-tree.txt")" = "$(git rev-parse 'HEAD^{tree}')" ||
    { echo "::error::Android validation and signing use different source trees"; exit 1; }
grep -Fq 'DIALOG_CELL_PASS' "$evidence/dialog-android.log"
grep -Fq 'THEME_RESTART_PASS: save-theme' "$evidence/save-theme.log"
grep -Fq 'THEME_RESTART_PASS: verify-theme' "$evidence/verify-theme.log"
test -s "$evidence/dialog-rest.png"
test -s "$evidence/dialog-pixel-comparison.log"
printf 'Reused Android validation for the identical source tree. %s/%s/actions/runs/%s\n' \
    "$GITHUB_SERVER_URL" "$GITHUB_REPOSITORY" "$VALIDATION_RUN" >> "$GITHUB_STEP_SUMMARY"
