# Project state — 2026-11-30

Baseline: signed Release #14, Debug #1165 and Foundation #1594 passed at bfb90be1. Physical-phone and Play acceptance not established. Active 1.5 integration: feat/v1-5-integration-20261130, draft PR #119; do not merge before all roadmap gates pass.

Roadmap: docs/ROADMAP.md. This documentation-only checkpoint changes no application behavior or version. For future sessions record baseline/branch, changed files, test evidence, blockers and next action here; verify newer GitHub runs before relying on historical status.

Selection toolbar regression (2026-11-30): user screenshots show white message-selection glyphs and count on pale Nabdh Glass. Existing DialogsActivity-only repair does not cover ChatActivity. Pinned native BaseFragment and ChatActivity bind the shared action-mode ink key; verified bundled archive includes white Soft Mint ink and dark ink in Dark Glass. Repair the four approved palette maps on load, preserving asset bytes and official/imported themes. Source guard added. Android build and physical-phone theme acceptance pending; use new same-source validation evidence before publishing phone APK.
