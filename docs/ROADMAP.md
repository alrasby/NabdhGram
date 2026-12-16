# NabdhGram — Approved Product Roadmap

> Product principle: **Power inside, simplicity outside** (قوة في الداخل، بساطة في الخارج).
> Scope agreement: 2026-11-06. This is an approved product plan, **not** a claim that features have been implemented or tested.

## 2026-11-15 extension to the approved roadmap

The owner requested an ongoing optional on-device AI capability and additional
customization, privacy and media features. This is an **expanded product scope**,
not evidence of implementation, and must not silently weaken the existing
v1 acceptance gates. See [NabdhAI and feature rollout](NABDH_AI_ROLLOUT_AR.md).
NabdhGram's settings should follow the same **relative sequence** as the
matching native Telegram categories, avoiding duplicate Telegram screens.
The new AI integration is not shipped yet.

## Core principles
- Deliver real everyday user value; do not duplicate features simply because other Telegram clients offer them.
- Familiar, fast, uncluttered Telegram experience. Put features in contextual actions, not unnecessary tabs or buttons.
- Local processing by default where practical; opt-in for sending private content to external AI/security services.
- Never bypass Telegram server-side authentication, message deletion, read-receipt or platform rules.
- Maintain official Telegram upstream compatibility and Google Play / license / privacy compliance.
- Security checks are risk signals, **not** guarantees that files or links are safe.
- Freeze v1.0 scope. Future ideas belong in later releases unless explicitly re-approved.

## Foundation / pre-release build milestones
- [x] GitHub repository, source checkout workflow and pinned official Telegram Android revision.
- [x] Baseline upstream Android debug build succeeded in CI (unbranded Telegram).
- [ ] Successful independently packaged NabdhGram debug APK and real-device installation.
- [ ] Apply exact approved user-supplied icon (do not redraw), all required Android icon densities, and NabdhGram label.
- [ ] Distinct package identity (planned: `net.nabdhserv.nabdhgram`; debug `.beta`), safe API credentials and signing.
- [ ] Verify Telegram sign-in, messaging, notifications, media, calls, and Android compatibility.
- [ ] Security, performance, legal/licensing and Google Play compliance tests.

## v1.0 — First public release (approved scope)

### A. Authentication, onboarding and accessibility
- Email login code flow **when Telegram server offers it**, alongside supported code-to-existing-session, QR, passkey, SMS or calls as applicable. Email recovery is not necessarily login email.
- Explain SMS non-delivery, resend timers and official alternatives; cannot bypass Telegram's server-imposed SMS/Premium payments.
- **Multilingual by design from v1.0:** inherit Telegram's supported interface languages and language packs; follow system language by default, with an independent in-app language override. NabdhGram-specific strings are fully reviewed in Arabic and English at launch, with other translations added and tested progressively and English fallback for missing keys. RTL must be tested (Arabic, Persian, Urdu), and Arabic search/typography improved where technically feasible.
- Interface language and message translation target language must be independently configurable. See [Localization Architecture](LOCALIZATION.md).
- Clean, accessible onboarding and settings.

### B. Identity and personalization
- Exact approved NabdhGram icon and brand, with optional app icon switch when supported.
- Glass-style themes, light/dark/dynamic colors, in-app font selection, practical theme customization.
- Rich but **organized** customization, without cluttering the chat interface.

### C. Four integrated productivity and safety signatures
- **Focus Lens:** extract important messages, dates, questions, links, files, and decisions with links back to originals; start with transparent local rules.
- **Message Workspace:** turn messages into local notes, tasks, and reminders; link back to source messages.
- **Catch Me Up:** summarize missed conversations/group activity; basic local/rule-based capability first, with optional advanced AI later.
- **NabdhShield:** combine Safe Link Preview, downloaded-file checks before opening, and scam-warning signals. Detect misleading extensions vs file signatures, executable/APK masquerading as documents, suspicious domains, and common OTP/payment impersonation patterns. Known-bad hash lookup only with suitable trustworthy data. Local-first, consent for external lookups, false-positive controls, no blanket safety claims.

### D. Privacy and messaging
- **Smart Chat Preview:** modal chat preview with no unintended marking as read; optional explicit mark-as-read consistent with Telegram rules.
- **Privacy Screen:** blur sensitive content in Android recents/background previews.
- Local chat lock/passcode when technically feasible; never circumvent Telegram message deletion or self-destruct rules.
- Deleted-message handling only in compliant ways; no recovery of messages against server-side deletion intent.
- Built-in proxy support consistent with Telegram rules.

### E. Communication, media and network
- In-chat translation and optional live translation subject to available engines and privacy choices.
- **Voice Clarity:** useful voice playback clarity/level controls, evaluated for quality and battery impact.
- **Network Intelligence:** configurable Wi-Fi/mobile auto-download, caching, media and storage controls.
- Faster media transfers only through allowed client-side improvements, not bypassing Premium limits.
- Smart Alerts and Media Guardian are candidates for small scoped enhancements if v1.0 schedule permits; no uncontrolled scope expansion.

### F. Optional AI and user trust
- Any external AI processing must be opt-in and explicit about what data is shared.
- Clear user-facing explanations for security warnings and automation actions.
- Test stability, privacy, resource consumption, Arabic usability, and performance before release.

## First post-v1 update — Smart View contextual chat lock (planned, not shipped)

- **Owner request (2026-11-17):** Add **«قفل المحادثة»** as an action in the
  **Smart View** context menu opened by **long-pressing a conversation** in the
  chat list, alongside the existing folder, read/unread, pin, mute and delete
  actions. Do not add a new persistent button or clutter the chat list.
- For an already locked chat, show **«إلغاء قفل المحادثة»** in the same position,
  with a clear lock/unlock icon and accessible Arabic/English labels.
- Reuse **NabdhChatLock** and its existing PIN verification, protected-list
  storage, notification-content suppression and secure-window handling.
  Unlocking must require authenticated authorization; a long-press must
  never bypass the PIN or reveal private message content.
- Keep Telegram's native Smart View/chat-list behavior, gestures, RTL, themes,
  navigation, unread counters, pin/mute/delete controls and secret-chat
  limitations intact. A long press alone must not mark the chat as read.
- **Acceptance before shipping:** test long press → lock → PIN protection →
  notification redaction → long press → authenticated unlock, after app restart
  and when switching accounts. Check Arabic/English, light/dark Glass themes,
  talkback/accessible touch targets, and regression of all existing menu actions.
- **Scope:** This is a roadmap item for the **next update after first release**.
  It is not implemented by this document and must not delay the current
  owner-signed v1 / Google Play internal-testing gate.

## v1.5 — Advanced Intelligence & Productivity (approved 2026-11-24)

Owner approved all fifteen workstreams below. This is planned scope, not implementation or test evidence. Preserve v1.0 acceptance gates and existing functionality; extend native Telegram capabilities rather than duplicate them.

| # | Workstream | Approved scope |
|---|---|---|
| 1 | Nabdh Translate | Incoming/outgoing and conversation translation, language detection, independent target language, optional offline engines where permitted. |
| 2 | Nabdh Forward Pro | Multi-recipient forwarding, permitted source hiding, caption editing and scheduled forwarding; respect protected content. |
| 3 | Nabdh Download Center | Pause/resume, priorities, categories, duplicates, storage and history. |
| 4 | Nabdh Smart Contacts | Favorites, encrypted local notes, categories and follow-up shortcuts. |
| 5 | Nabdh Smart Search | Arabic-aware search, date/sender/file filters, in-chat search and richer File Finder; semantic retrieval subject to compliance review. |
| 6 | Nabdh Smart Reminders | Reply/chat reminders, snooze, recurrence, unified center and contextual chat-card actions. |
| 7 | Nabdh Privacy Center | Locked chats, notification previews, sessions, permissions, recents protection and Visibility Privacy for stories and chats. |
| 8 | Nabdh Smart Replies | Custom quick replies, templates, text shortcuts and categories without mandatory AI. |
| 9 | Focus Lens 2.0 | Local rule-based extraction of dates, questions, links, files, tasks and decisions with source navigation. |
| 10 | Message Workspace | Notes, tasks, checklists, deadlines and source-message links. |
| 11 | Catch Me Up | Local rule-based unread activity digest, mentions, replies and important updates. |
| 12 | NabdhShield 2.0 | Suspicious links, pre-open file checks, misleading extensions, scam signals, trustworthy permitted hash sources and reduced false positives. |
| 13 | Voice Clarity | Playback clarity, leveling, noise reduction, speech enhancement and speed controls. |
| 14 | Media Guardian | Metadata privacy, optional location removal on sharing, cache and duplicate management, local media privacy. |
| 15 | Network Intelligence | Client-side download and upload optimization within Telegram limits, data controls, connection-aware transfers, caching and background battery efficiency. |

### Delivery sequence
1. Translate, Forward Pro, Smart Replies.
2. Download Center, Smart Search, Smart Contacts.
3. Smart Reminders, Focus Lens, Message Workspace, Catch Me Up.
4. Privacy Center, NabdhShield.
5. Voice Clarity, Media Guardian, Network Intelligence.
6. NabdhAI V1: isolated local inference, multilingual personal-note workflows, provider compatibility, accuracy and language improvements, and semantic retrieval over eligible local content (development may proceed alongside batches 2 and 3). Both foundation and refinement stages must pass the mandatory AI acceptance gate below before v1.5 release.
7. Regression, security, performance, physical-device testing and signed release, including NabdhAI V1 acceptance.

Smart Alerts remains in scope through contextual notifications and reminders. Preserve Arabic/English and RTL, native UI integration, accessibility, local-first privacy, and no mandatory paid services. Hide unfinished features. Verify existing native capabilities before implementation; respect Telegram API, licensing and Google Play rules. Measure memory, battery, responsiveness and false positives where applicable. No feature is shipped until tested in a downloadable build.

### Approved v1.5 refinements — 2026-11-29

**Visibility Privacy (Nabdh Privacy Center, batch 4)**

- Provide a dedicated entry in the Privacy Center, independent of Smart View. Expose Telegram's existing last-seen/online rules and exact read-time privacy for eligible private chats. Preserve normal read receipts, typing indicators and auto-delete behavior.
- Expose [Telegram's official Story Stealth Mode](https://core.telegram.org/api/stories#stealth-mode) for eligible Premium accounts. Activate it only on explicit user action. Display the remaining duration and cooldown from the server and explain that story replies and reactions reveal the viewer. Follow the [Telegram API Terms](https://core.telegram.org/api/terms).
- Verify with two accounts that the story viewer list follows Telegram's rules during the active window and after it expires, that Premium eligibility and cooldown are respected, and that normal chat receipts and typing still work.

**Network Intelligence (batch 5)**

- Improve the native file transfer pipeline for downloads and uploads. Prioritize user-requested transfers, adapt concurrency to connection quality and Telegram configuration, and reuse completed parts where the protocol allows. Observe Premium entitlements, file limits and server retry delays in both directions. See [Telegram file transfer documentation](https://core.telegram.org/api/files).
- Compare download and upload completion times before and after on the same files and comparable account and network conditions, using Wi-Fi and mobile data. Cover weak connections and reconnects across multiple Android versions and device manufacturers. Verify successful completion, file integrity, and absence of material regressions in battery or data use before claiming a speed improvement.

### NabdhAI V1 — mandatory v1.5 release workstream (owner approved 2026-11-29)

The owner superseded the 2026-11-24 deferral and the earlier optional-inclusion decision on 2026-11-29: NabdhAI V1 is now an approved, mandatory cross-cutting v1.5 deliverable, in addition to the fifteen existing workstreams. The stable v1.5 release cannot pass its product acceptance gate without a real, tested first edition. This is a release requirement, not forced AI activation: use remains opt-in, unsupported devices retain all ordinary messaging and workspace functionality, and unfinished/unsupported workflows must not be advertised as available. Do not delay independent Telegram security or compatibility patches. The earlier [research and rollout proposal](NABDH_AI_ROLLOUT_AR.md) is retained as historical research; this section governs current v1.5 scope, supersedes conflicting dates or chat-processing proposals there, and does not alter the v1.0 release gates.

**Unified V1 scope (foundation + refinement):** The owner explicitly consolidated the previously proposed v1.5/NabdhAI V1 and v1.6/NabdhAI V1.1 scopes into a single v1.5 release on 2026-11-29. Ship them together under the public name NabdhAI V1; no separate v1.6 or V1.1 milestone is needed for this scope. Improve accuracy and supported languages and deliver real semantic search over permitted content as mandatory deliverables, not deferred research. Internal stages may be developed and tested incrementally, but both are required for the stable release.

**Foundation: multilingual personal notes in Message Workspace**

- On an explicit request, summarize a note created in the local workspace from user-authored material independent of Telegram, extract decisions and proposed tasks, or improve its wording. Use one real on-device model with no mandatory subscription. Compare Gemini Nano on eligible devices with a suitable LiteRT-LM model such as Gemma 4 E2B. Select one runtime for the first edition after testing device coverage, distribution licensing and resource costs.
- Make output language independent of the app language. Qualify support per task and language, including Arabic and mixed-language inputs in the evaluation set. Keep ordinary notes, tasks, reminders and text search available on unsupported devices and for unsupported languages.
- Show the exact source passage for each suggested task or decision. Keep absent fields, such as due date or assignee, unset. Let the user review or edit the result before creating a task or reminder. Keep the user's original note intact when suggesting wording changes.
- Separate the local model's inputs from Telegram chats, channels, files, snapshots and model-related indexing of Telegram data. Direct selection or local processing does not establish permission to use Telegram-derived data. Review any future Telegram-content workflow separately under the [Telegram API terms](https://core.telegram.org/api/terms) and [content licensing terms](https://telegram.org/tos/content-licensing). Keep Telegram's own supported AI features under its documented flows. Free cloud quotas may be used in development with synthetic or otherwise authorized non-sensitive test inputs. The first edition has no automatic cloud fallback.

**Refinement: accuracy, languages and semantic search (mandatory in v1.5)**

- Evaluate and refine prompts, structured outputs and source grounding against a frozen baseline on held-out authorized multilingual notes. Track unsupported assertions, omitted tasks/decisions, false extractions and meaning preservation in rewriting. Select measurable acceptance thresholds before tuning; publish per-task and per-language results. Require demonstrated improvement without material regressions in previously supported languages or core workflows.
- Treat all NabdhGram-supported interface languages as candidates, not Arabic-only scope. Expand verified model-language coverage beyond the foundation baseline wherever quality and resource budgets permit; include Arabic, English, RTL and mixed-language inputs, and representative scripts. Keep output language independently selectable. Expose unsupported tasks/languages honestly, with ordinary non-AI tools available.
- Implement real local semantic retrieval using a suitably licensed multilingual embedding model over eligible, user-authored personal notes and tasks independent of Telegram. Support conceptual queries, synonyms and evaluated cross-language retrieval, source-linked results, and keyword fallback; evaluate hybrid retrieval against both lexical-only and semantic-only baselines. Do not advertise keyword matching as semantic AI.
- Enforce source eligibility at indexing and query time. Exclude Telegram-derived chats, channels, files, copied excerpts and linked message content unless separate permission is established; uncertain provenance is ineligible. Keep the index local and account-isolated, protect it according to workspace privacy requirements, update it on edits and remove stale entries on deletion, account removal or AI-data reset. No cloud fallback, background Telegram-content ingestion or training on user content.
- Make index creation explicit and cancellable, bound CPU, memory, storage and background work, and keep normal messaging/search responsive. Unsupported devices retain ordinary keyword search without a misleading semantic mode.

**Official Telegram AI integration track:** Evaluate the documented [Telegram AI APIs](https://core.telegram.org/api/ai), including `messages.composeMessageWithAI` (proofreading, translation, tone, emojis) and `messages.summarizeText` (individual-message summaries). Use only documented native flows, check the pinned upstream schema, account eligibility, server quotas and supported languages, and respect all service limits. Keep these separate from NabdhAI's own local model and label the provider accurately. Availability and free quotas must be verified before claiming support; unavailable server-dependent features do not replace or waive the mandatory local V1 deliverable. Do not transmit Telegram-derived content to an independent model or index it for AI without separately established permission.

**Mandatory v1.5 acceptance gate:** Demonstrate real offline inference after model setup. Use a held-out set of authorized multilingual notes with expected tasks, decisions and source passages, and compare extraction to the existing rule-based baseline. Check that the model leaves unstated dates and owners empty. Verify that inputs and outputs stay on device in the feature's operation. Record language coverage, download size, memory, latency and battery results on multiple manufacturers and Android versions. Require graceful fallback without affecting the core app.

Semantic retrieval is an additional mandatory acceptance gate: demonstrate real embeddings and end-to-end retrieval on a held-out authorized multilingual relevance benchmark; measure Recall@k, MRR or nDCG, query latency, index build/update cost and storage against lexical and hybrid baselines. Set numerical targets before tuning; demonstrate a measurable relevance benefit on semantic queries and no material regression in exact-match workflows. Test account isolation, ineligible-source exclusion, edit/delete/reset consistency, restart persistence and safe cancellation. Require documented accuracy and language refinements against the foundation baseline, including physical-device tests across representative manufacturers and resource tiers. Foundation alone cannot satisfy v1.5 acceptance.

The release gate also requires verified model redistribution rights, isolated optional runtime setup, model integrity verification, explicit user initiation, cancellation and safe failure, account separation, deletion of local AI data, and non-regression of messaging on devices that cannot run the model. Local AI must have no mandatory paid dependency. Keep interface localization aligned with NabdhGram and publish a tested per-task language/device support matrix; do not claim equal model quality or full language coverage without evidence. Record reproducible test results and signed-build evidence; if the required first edition fails, v1.5 remains unapproved unless the owner explicitly revises scope.

**Follow-up research:** Evaluate local translation separately and retain wider-source advanced summaries, contextual retrieval, and task and decision extraction as research subject to source permissions and independent approval. The eligible-note/task semantic search and foundation accuracy/language refinements above are already mandatory in v1.5 and must not be deferred to this research track.

## v2.0 — NabdhTools (future; **not v1.0**)
- Extract still images from video; trim and compress video; extract audio.
- Merge, split, reorder PDF pages; combine images into PDF.
- Resize/compress/convert images and remove sensitive metadata before sharing.
- Contextual actions within media/document menus; process on-device where practical.
- Preview Word (.docx), Excel (.xlsx), and PowerPoint (.pptx) files. Let users open a separate copy in an installed Office-compatible editor and share the edited copy. Check representative documents, spreadsheets, and presentations before advertising format support.
- Generate searchable PDFs from scanned pages and permanently redact selected text or images in the exported copy. Verify that removed content is absent from text extraction and embedded objects.
- Extract text from a selected video frame. Transcribe spoken Arabic and English with timestamps and export text or SRT, subject to language accuracy, device performance, and permission to process the input. Keep the initial scope to explicitly selected, independently supplied or otherwise authorized media.

## v2.5 — Professional productivity and media tools (future)
- More capable video editing and joining, audio editing/combining, advanced file management.
- Unified File Finder across permitted locally available content and chats.
- Add in-app Office editing in stages: Word text, Excel cell values and supported formulas, then PowerPoint slide text. Verify formatting, formulas, and slide layout after saving and reopening. Keep original documents available.
- Search on-screen text across authorized video clips if frame sampling meets device performance and accuracy targets.
- Additional document/asset workflows chosen from real user demand.

## v3.0 — Next generation (exploratory)
- Optional personal assistant for organizing permitted chat information and tasks.
- Useful local automations and deeper integration between NabdhShield, productivity and media.
- Final scope driven by user feedback; no premature commitments.

## Release conventions
- Major versions: substantial, tested user value.
- Minor versions: complete smaller improvements.
- Patch versions: fixes, security and stability.
- Telegram upstream security/compatibility updates are not held back for a major release.
- No feature is called shipped until implemented, tested and included in a downloadable build.

## Development sequence
1. Independent identity APK and working Telegram login.
2. Exact icon, localization, themes and baseline privacy.
3. NabdhShield local-first protections.
4. Focus Lens, Message Workspace, Catch Me Up, Smart Chat Preview.
5. Translation, voice, network and storage refinements.
6. Security/performance/regression tests, beta feedback, stable release.

## v1.0 acceptance snapshot

The [owner-signed Release run #11](https://github.com/alrasby/NabdhGram/actions/runs/46065138487)
produced the signed APK and the Google Play upload AAB from
`235681903985f077dc2a9da24d22df54262a5fe4`. That run includes Android
validation for its own revision. Google Play acceptance and physical-device
QA require separate evidence.

| Scope | Implementation evidence | Open acceptance checks |
|---|---|---|
| A — Sign-in and languages | Pinned Telegram login and language settings, separate translation preference, NabdhGram Arabic and English resources | Server-offered login routes, native QR and session recovery on a phone, Persian and Urdu RTL, TalkBack, system/app language selection, independent translation target |
| B — Identity and personalization | Verified app identity and launcher resources in Release, four bundled themes, native theme and font controls | OEM launcher variations, user theme restoration on device, large text and contrast across themes |
| C — Productivity and safety | [V1 integration branch](https://github.com/alrasby/NabdhGram/pull/115) with contextual Focus, linked notes/tasks/reminders, on-demand cached unread digest, and local header warnings in the external-viewer path for downloaded chat documents | Source-message navigation, task round trip and account isolation, reminder delivery, unread counters, warnings and actual viewer handoff on Android |
| D — Privacy and messaging | Native chat preview and proxies, NabdhGram local PIN and recents controls | Verify read receipts from a second session, protected content during app switching, notifications, deletion and self-destruct behavior |
| E — Media and network | Native translation, download, cache and proxy controls, opt-in voice gain | Phone tests for calls, media and audio quality, battery, Wi-Fi/mobile transitions and background delivery |
| F — User trust and Release | Signed APK/AAB tooling and evidence in Actions, NabdhAI is outside V1 acceptance | Compare memory, battery and stability against the prior Release on a physical device. Review Play declarations and licensing before distribution |

The first Android acceptance pass should cover a fresh install and a signed
upgrade, with the device/Android version and the exact commit recorded in
the results. See the [device acceptance cases](V1_RELEASE_QA_2026-11-16_AR.md)
and [Play Console acceptance requirements](V1_PLAY_INTERNAL_TESTING_AR.md).
