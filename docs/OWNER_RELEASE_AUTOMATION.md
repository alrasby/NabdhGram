# Owner release automation

This is an artifact-only release bridge. It never uploads to Google Play or publishes a GitHub Release. The existing signing workflow, credentials, signing verification and test gates remain authoritative.

From the authenticated repository owner account, approve the exact current `main` commit after all required automated gates pass. Use the signed device-test candidate request when an APK with the existing production certificate is required to perform physical-device upgrade QA. The candidate is not approval for public distribution. The final-release request remains contingent on successful physical-device QA.

- Dry run title: `Release dry-run <40-character main SHA>`
- Dry run body: `DRY RUN ONLY`
- Device-test candidate title: `Release candidate <40-character main SHA>`
- Device-test candidate body: `APPROVED: SIGNED DEVICE TEST CANDIDATE ONLY`
- Actual release title: `Release approved <40-character main SHA>`
- Actual release body: `APPROVED: SIGNED ARTIFACTS ONLY`

Do not create a release request without explicit approval. No secrets or personal information in issues. Requests from non-owners or with stale SHA are rejected/skipped. The bridge requests the existing `nabdhgram-signed-release.yml` workflow using the short-lived repository Actions token scoped to actions:write; the target independently checks the requested revision. Manual workflow dispatch still works. A successful bridge is not proof of a successful release: check the final target workflow conclusion, verified artifacts, and device acceptance. Do not rerun a completed signing request just to recover an artifact.

Both signing paths run the full existing Android validation and signing verification. The device-test path passes `candidate_only=true` to record its purpose; it never waives a build/test gate or changes the production key. The existing final-distribution QA requirement remains in force. GitHub artifacts are not a private storage guarantee for a public repository; do not publish releases or upload to Play without separate owner approval.
