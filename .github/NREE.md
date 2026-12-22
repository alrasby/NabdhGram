# Nabdh Resource-Efficient Engineering (NREE)

Owner-approved engineering standard (2026-12-22).

## Mandatory safeguards

- Diagnose first; inspect relevant files, exact revision and evidence, make minimal maintainable changes, and record test results and blockers. No unverified success claims.
- Run targeted checks before expensive integration builds; retain every applicable security, privacy, lint, unit, instrumentation, compatibility, real-device, signing, certificate-lineage and upgrade/release gate. Never substitute a debug signature or a stale/unverified artifact for a release.
- Deduplicate only overlapping verification of the same development update. Preserve default-branch, required tag/release and manual execution. Cancel superseded verification only within the same pull request and workflow; isolate non-PR runs and do not cancel unrelated/manual/signing/release/physical-device/publisher jobs. Check caller/reusable workflow identity before editing concurrency.
- Use exact commit/tree, checksums, toolchain and dependency locks for artifact/cache reuse. Never cache signing material or user data; keep the published artifact, proven upgrade baseline, provenance and current retention policies intact. Never weaken verification to save minutes.
- Diagnose failed jobs before a targeted retry; do not repeat entire successful matrices or repeatedly rerun an unexplained failure. Keep failures visible and block merge/release when a necessary gate fails.
- Measure total runner-seconds per job/matrix and comparable complete workflows, not just elapsed wall time. Separate estimates, canceled work and actual billed usage. Do not alter billing, budget, runner tiers, branch protection, deployment or release settings without owner approval.
- Apply changes incrementally, per repository, in a distinct branch/PR; retain a safe revert path. Explicit approval for merge/release remains required where applicable. Keep project-specific instructions and acceptance criteria.

## Project-specific phase 1

Existing identity build already avoids duplicate feature-branch pushes and main builds have their own path filter. Add same-PR stale-run isolation to foundation, pinned overlay preflight and NabdhAI retrieval checks only. The expensive identity/NDK build, reusable production-signed workflow, owner release requests and upgrade gates remain unchanged pending separate review of their caller concurrency. Stage branch without opening a PR solely to trigger an unrelated expensive build; validate during the next planned PR cycle.


## Phase 2 — reusable identity workflow concurrency (2026-12-22)

The previous concurrency key already scoped by caller workflow, event, mode and branch, but unconditional cancellation could stop an independent main or manual run. Existing canceled main-push runs [50046729298](https://github.com/alrasby/NabdhGram/actions/runs/50046729298) and [49971891317](https://github.com/alrasby/NabdhGram/actions/runs/49971891317) consumed 13 and 889 job runner-seconds respectively; cancellation cause was not independently established, so this is historical waste evidence, not a saving attributable to the patch. Keep mandatory main-push verification rather than suppress it.

The identity workflow is called by `upstream-overlay-preflight.yml` (source-only), `nabdhgram-verified-debug.yml` (validation/phone APK) and `nabdhgram-signed-release.yml` (validation/private signing). Keep the existing caller/mode prefixes. Only PR events use a shared PR-number key with cancellation; other events use a unique run-ID suffix and never cancel in progress. This also isolates pending non-PR runs. Caller signing serialization, all native unit/renderer/overlay/security gates, exact-source reuse, signing/upgrade baseline verification, inputs, triggers and permissions remain unchanged.

Existing verified phase 1 baseline: identity full [50966466615](https://github.com/alrasby/NabdhGram/actions/runs/50966466615) 927s, pinned source preflight [50966466629](https://github.com/alrasby/NabdhGram/actions/runs/50966466629) 69s, foundation [50966466704](https://github.com/alrasby/NabdhGram/actions/runs/50966466704) 15s, retrieval [50966466637](https://github.com/alrasby/NabdhGram/actions/runs/50966466637) 22s: 1,033 summed runner-seconds on the existing successful PR. YAML structural comparison passed (only the two concurrency fields changed), and ten local policy scenario assertions passed (same PR supersession, separate PRs/callers/modes, unique main/manual runs, both reusable signing/debug caller phases). These are local model checks, not GitHub runtime execution. No new build was dispatched. The branch is staged without a PR to avoid triggering an additional full native build; review and integrate with the next explicitly authorized PR cycle, verifying all relevant gates before merge. No measured savings, billing change, release, or main update; protecting independent required runs can increase completed verification resource use relative to an improperly canceled run.

## Phase 3 — reviewed measurement proposal

See [phase 3 policy and offline evidence](NREE-phase3.md). This advisory proposal preserves all existing workflow, security, signing, upgrade and release gates; no workflow dispatch or merge is authorized by the measurement.
