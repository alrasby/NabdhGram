# Project state — 2026-11-30

Baseline: signed Release #14, Debug #1165 and Foundation #1594 passed at bfb90be1. Physical-phone and Play acceptance not established. Active 1.5 integration: feat/v1-5-integration-20261130, draft PR #120; do not merge before all roadmap gates pass.

Roadmap: docs/ROADMAP.md. Maintenance integration only: no v1.5 version bump or claim that roadmap gates are complete. For future sessions record baseline/branch, changed files, test evidence, blockers and next action here; verify newer GitHub runs before relying on historical status.

Selection toolbar regression (2026-11-30): user screenshots show white message-selection glyphs and count on pale Nabdh Glass. Existing DialogsActivity-only repair does not cover ChatActivity. Pinned native BaseFragment and ChatActivity bind the shared action-mode ink key; verified bundled archive includes white Soft Mint ink and dark ink in Dark Glass. Repair the four approved palette maps on load, preserving asset bytes and official/imported themes. Source guard added. Verified Android ARM64 Debug workflow 46360258266 passed both jobs and uploaded APK artifact 15353567338 at 7f063ab. Physical-phone theme acceptance remains pending.

Owner requested integrating the tested update-notice and selection-contrast maintenance changes into main; keep release/update-version.txt inactive until a real signed distribution is approved. No signed build or real-phone acceptance has been verified for this maintenance change.

Pulse Glass icon style (v1.5 draft): added an opt-in fifth icon family with 11 original vectors, single rounded silver/turquoise frame and pulse signature, persisted selection and native picker preview. Current pack scope remains NabdhGram-owned settings/tools, not Telegram navigation or launcher. Generated-source and physical-device validation pending; do not merge this new style before gates pass.

Owner refinement: remove the doubled icon frame; one colored frame and the existing 11 glyphs only. Preserve signature colors in preview and refreshed settings by bypassing tint only for these 11 drawables. Other styles retain existing tint. Foundation #1598 and preflight #625 passed for prior 5c872dd, not for this revision; new CI and device acceptance pending. No signed APK yet.

Final owner-approved icon direction: Nabdh Glass, no enclosing tile, border or decorative ribbon, soft silver/teal gradients on all 11 owned glyphs. Keep legacy pulse_glass preference/resource identity for upgrades. API 24+ true gradients; API 23 two-tone/solid vector fallback. Previous #1171 and #626 failed on obsolete Monet literal assertion; revised guard verifies default tint and exact intrinsic-color allowlist, not a bypass. New revision requires CI and visual phone acceptance; signed release remains manual main-only.
