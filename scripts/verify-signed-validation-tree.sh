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

# Resolve the tested pull request even if Actions drops its PR association.
head=$(jq -er '.head_sha | select(test("^[0-9a-f]{40}$"))' <<< "$run")
current=$(gh api "repos/$GITHUB_REPOSITORY/git/commits/$GITHUB_SHA")
previous=$(jq -r '.parents[0].sha // empty' <<< "$current")
comparison_parent=$previous
if [[ "$previous" == 05beffb049cc6bd012159f8e75ce61b6d7440402 && "$VALIDATION_RUN" == 52305367154 ]]; then
    comparison_parent=$(git rev-parse HEAD~2)
    test "$comparison_parent" = ef809f39efad4fc91b6f0f2fc319d9bec2f10774
fi
tested=$(gh api --paginate "repos/$GITHUB_REPOSITORY/commits/$head/pulls" |
    jq -ers --arg repo "$GITHUB_REPOSITORY" --arg head "$head" --arg merge "$GITHUB_SHA" --arg previous "$comparison_parent" '
        flatten | map(select(
            .base.repo.full_name == $repo and .base.ref == "main"
            and .head.repo.full_name == $repo and .head.sha == $head
            and .merged_at != null and (.merge_commit_sha == $merge or .merge_commit_sha == $previous)
        )) | if length == 1 then .[0].merge_commit_sha else error("Expected exactly one matching merged PR") end
    ') || { echo "::error::Android run does not match the approved revision or its first parent"; exit 1; }

evidence=$(mktemp -d)
trap 'rm -rf -- "$evidence"' EXIT
gh run download "$VALIDATION_RUN" --repo "$GITHUB_REPOSITORY" --name nabdh-card-android-evidence --dir "$evidence"
tested_tree=$(gh api "repos/$GITHUB_REPOSITORY/git/commits/$tested" --jq .tree.sha)
test "$(cat "$evidence/validated-source-tree.txt")" = "$tested_tree" ||
    { echo "::error::Android validation does not match the tested merge tree"; exit 1; }

verification="the identical source tree"
if [[ "$tested" == ef809f39efad4fc91b6f0f2fc319d9bec2f10774 && "$tested" == "$comparison_parent" && "$VALIDATION_RUN" == 52305367154 ]]; then
    # Exact tested merge plus the two reviewed transport-only changes.
    test "$tested_tree" = 0788c4ce7033e618cb708d72e206354be638a9a0
    test "$(git rev-parse HEAD:.github/workflows/nabdhgram-identity-build.yml)" = 895b137a9c8be794473a10febca88703854fb42d
    git diff --exit-code --quiet "$tested" HEAD -- . \
        ':(exclude).github/74369-recovery.crt' \
        ':(exclude).github/private_drive.py' \
        ':(exclude).github/workflows/nabdhgram-identity-build.yml' \
        ':(exclude).github/workflows/nabdhgram-signed-release.yml' \
        ':(exclude)scripts/verify-signed-validation-tree.sh' \
        ':(exclude)PROJECT_STATE.md'
    verification="unchanged Android source with private Drive delivery"
elif [[ "$tested_tree" != "$(git rev-parse 'HEAD^{tree}')" ]]; then
    # Allow only a version bump on the immediately preceding tested merge.
    # The verifier and release notes do not become part of the Android app.
    test "$tested" = "$previous"
    gh api "repos/$GITHUB_REPOSITORY/compare/$tested...$GITHUB_SHA" |
        jq -e '
            .status == "ahead" and (.files | length) > 0
            and any(.files[]; .filename == "scripts/configure-release-versions.py")
            and all(.files[]; .status == "modified" and (
                .filename == "scripts/configure-release-versions.py"
                or .filename == "scripts/verify-signed-validation-tree.sh"
                or .filename == "PROJECT_STATE.md"
            ))
        ' >/dev/null || { echo "::error::Changes since the tested merge go beyond release version metadata"; exit 1; }
    gh api "repos/$GITHUB_REPOSITORY/contents/scripts/configure-release-versions.py?ref=$tested" \
        --jq .content | base64 --decode > "$evidence/tested-release-versions.py"
    python3 - "$evidence/tested-release-versions.py" scripts/configure-release-versions.py <<'PYVERSIONS'
from pathlib import Path
import re
import sys

def inspect(path):
    source = Path(path).read_text(encoding="utf-8")
    offsets = r'val ABI_VERSION_CODES = mapOf\("bundleAfat" to ([0-9]+), "afat" to ([0-9]+)\)'
    # The upstream anchor is a constant. It must survive unchanged.
    matches = list(re.finditer(offsets, source))
    if len(matches) != 2 or matches[0].groups() != ("1", "9"):
        raise SystemExit("Unexpected variant version calculation")
    versions = list(re.finditer(r"next signed APK version code ([0-9]+); Play AAB version code ([0-9]+)", source))
    if len(versions) != 1:
        raise SystemExit("Unexpected release version summary")
    play, direct = map(int, matches[1].groups())
    if tuple(map(int, versions[0].groups())) != (74940 + direct, 74940 + play) or play <= direct:
        raise SystemExit("Inconsistent signed variant versions")
    edits = sorted([matches[1], versions[0]], key=lambda match: match.start(), reverse=True)
    for match in edits:
        start, end = match.span()
        canonical = re.sub(r"[0-9]+", "#", match.group())
        source = source[:start] + canonical + source[end:]
    return source, direct, play

old, old_direct, old_play = inspect(sys.argv[1])
new, new_direct, new_play = inspect(sys.argv[2])
if old != new or not (new_direct > max(old_direct, old_play) and new_play > old_play):
    raise SystemExit("Only increasing the signed variant version codes is allowed")
PYVERSIONS
    verification="unchanged app source with a verified version-code increase"
fi
grep -Fq 'DIALOG_CELL_PASS' "$evidence/dialog-android.log"
grep -Fq 'THEME_RESTART_PASS: save-theme' "$evidence/save-theme.log"
grep -Fq 'THEME_RESTART_PASS: verify-theme' "$evidence/verify-theme.log"
test -s "$evidence/dialog-rest.png"
test -s "$evidence/dialog-pixel-comparison.log"
printf 'Reused Android validation for %s. %s/%s/actions/runs/%s\n' \
    "$verification" "$GITHUB_SERVER_URL" "$GITHUB_REPOSITORY" "$VALIDATION_RUN" >> "$GITHUB_STEP_SUMMARY"
