# Project state — 2026-11-30

## Telegram Android 13.5.0 source upgrade

- Pin official DrKLO/Telegram 6121048fa20114a8a44534ffad0758a5587be63d (7494). Direct APK 74949 and Play bundle 74951 are candidate codes. Keep 74369 as the signed upgrade baseline and certificate reference.
- Migrate overlays to the generated Telegram types, native transfer engine and profile rendering. Retain SMS sender authentication and redacted audio diagnostics. Android validation must use this tree. No new signed release or device acceptance is recorded here.

## Signing continuity — 74369

- Every Release must pass .github/VerifyReleaseKey.java before compilation. The certificate pin comes from release-checksums/74369.json (run 52447264777) and stays fixed across baseline upgrades. APK and AAB verification still checks the validated digest after compilation.
- For an independent check, the owner can dispatch verify-release-key.yml on main. It verifies an in-memory random challenge without Gradle, exports or changes to secrets.

## NREE phase 3 — proposed tooling checkpoint (2026-12-22)

Review-only proposal from main `9e6d3506627ba7beb02ad0d9e09fc1dd8957c7b5`: add offline measurement script, its tests, exact-attempt evidence and policy; see [NREE phase 3](.github/NREE-phase3.md). Existing identity debug main-push job consumed 679s by exact attempt-1 Jobs API; scoped to this debug run only. Earlier PR identity, overlay, foundation and retrieval checks are distinct gates and not a duration comparison. Local tooling: 20 tests passed, included records validated. No app/source release, workflow or signature changes; no new build. Next: naturally occurring matched runs and owner review before merge. Existing product acceptance status below is unchanged.


## Isolated Google Play review sandbox

- The optional Play reviewer entry connects to a separately configured HTTPS service. Two dedicated test accounts can exchange messages and accept voice calls. A test assistant supports independent text and audio loopback over the same transport. Production Telegram sign-in and data remain separate.
- The hosted Render service passed a two-account HTTPS/WebSocket probe for sign-in, bidirectional messages and PCM audio, call lifecycle and assistant loopback. Verify reviewer access, microphone behavior on two devices and a clean install of the intended Play bundle before entering credentials in Play Console. The service uses dedicated sandbox accounts and data.

## Settings search, Smart View and translation follow-up

- NabdhGram settings search opens matching feature pages in the active account. Removed shortcuts for native data, storage, proxy, notification, session and language settings. Smart View recognizes the active Chats tab in the pinned navigation host.
- Microsoft Translator, DeepL and Yandex Translate are optional editors for independently entered personal text. They require a provider API key held in the editor session. Chat posts and captions continue to use Telegram or installed ML Kit models.
- The Android probe covers localized settings search and provider navigation. Physical-device acceptance still covers Smart View interactions and translation of real scrolling posts and captions with downloaded models. Live external translators require valid provider credentials.

## Attachment and settings navigation follow-up

- The chat Files tab has a direct Android document-provider row for videos, documents and mixed multi-selection. Restricted flows still have their single-item constraints. Validate a real mixed attachment on a phone and in a slow-mode chat.
- Network and media places Location previews and Media Guardian after Downloads and transfers. Proxy banner has its own controls. Download Center keeps a visible back action and lets system Back close its standalone screen.
- Smart View opens the existing native floating ChatActivity preview with themed bubbles, media, and contextual actions. History can load from Telegram without marking the chat read. Locked and protected chats keep their privacy gate. Story Stealth Mode is on the settings home and uses Telegram's server eligibility and cooldown. Accounts without Premium can open Telegram's official eligibility screen.

- Appearance and Language are separate adjacent cards. Chat locks immediately follows Scheduled messages, and the system app permissions shortcut was removed.
- Smart View has a localized scheduling action for eligible chats. It opens a themed editor over the chat list, then Telegram's native date picker and scheduled send flow. Verify the gesture, unread count, media previews and date picker on a signed-in Android device.

- Quiet Stories is an opt-in device preference for published photo and video stories. It keeps navigation manual and starts videos with a Play button. Smart View can create an account-local reply reminder through the existing notification scheduler. Validate playback and notification delivery with a signed-in Android account.

- The scheduled-list empty state uses a themed card and a compose hint. The chat-translation options use the settings card renderer with separate titles and values for languages and bubble display.

- The signed 74349 smoke run reported no crash on API 35, with clean installation and upgrade from 74339. A phone crash was reported during chat and settings navigation, without a stack trace. The follow-up stops translation redraws during pause, guards malformed saved translation languages, and retains emulator crash evidence even when launch fails, including native crash process markers and Android exit reasons.

- A follow-up recording shows the exit after applying Emerald Night in Saved Messages, returning to Chats, and tapping Settings. Theme rebuilds now cancel the old settings header animation, skip callbacks for cleared views, and keep pages that are visible during a pager transition. The Android probe exercises callbacks on detached settings and tab views. The phone did not provide an exception trace.

- Alyamama is an opt-in Appearance font. The build fetches a single variable face and OFL license from Google Fonts at a pinned commit with verified hashes. The built-in font participates in previews, rendering and appearance backup. Appearance also accepts a local TTF or OTF via the Android document picker. Imported font files are validated and stored privately on this device. Appearance export substitutes the default font for a device-only import.
- Chat translation distinguishes a language unsupported by ML Kit from missing packs and translation failures. It never switches providers automatically. A manual ML Kit source bypasses language identification and still honors excluded languages. The Android probe validates Russian, Ukrainian and Belarusian model tags and the manual source exclusion path. ML Kit pack management refreshes the inventory after downloads and deletes, retries an unavailable inventory and ignores callbacks from discarded views. Final-package checks report per-ABI native symbols matched by ELF Build ID, require the Play R8 mapping, verify the exact packaged font and check both ELF and APK ZIP alignment. A stripped library without matching metadata is reported as missing coverage. AndroidX origin must be corroborated separately from the resolved dependency artifact.

- Native symbol provenance reference: all four `libdatastore_shared_counter.so` files in owner-signed APK 74279 are byte-identical to Google Maven's `androidx.datastore:datastore-core-android:1.1.7` AAR. The publisher's AAR ships these libraries stripped and contains no corresponding debug symbol files. The arm64 Build ID is `17db37bd6770ac00dd2d1d2828839fd23a7959a3`. The current Release checks verify provenance again on the actual package rather than carrying the old result forward.

## Android build reuse

- The owner-signed workflow verifies emulator evidence before dispatching Release. A version-code increase directly after a tested merge can reuse that evidence if the app source and build inputs are otherwise identical. The standalone phone-debug evidence option applies only to debug invocations. Signed candidates still run clean-install and signed-upgrade smoke tests before APK upload.
- Android jobs use ccache as the C/C++ compiler launcher for CMake. Verified main builds write the bounded object cache, and subsequent jobs can restore it. Cache statistics are recorded per compile. Measure the warm-cache saving across consecutive successful builds.

## Translator settings entry

- The Translator page obtains shared language labels from Telegram's language packs. NabdhGram labels continue to use the app's localized resources. The Language translation row opens the Translator directly. Its cards follow the active theme. The Android probe opens the page and taps the provider details in English and Arabic.

## Chat translation providers

- Translator settings choose Telegram or Google ML Kit per account. The latter runs eligible text and captions against explicitly downloaded language packs on the device. Protected content and ads remain excluded. In the absence of an eligible visible post the translation bar waits for scrolling instead of interrupting with an alert.
- The Android probe exercises provider selection, caption types, all five public settings destinations and direct access to Translator in Arabic and English. The shared settings string resolver falls back to Telegram language packs for native IDs stored outside Android resources. Validate installed Arabic and English packs, a GIF or document caption, excluded source languages, and failure with missing packs on a phone.

## Translator controls and manual models

- Translator exposes single-message display, original with translation, the default destination language, exclusions, automatic translation modes and a translated-text formatting switch. The whole-chat renderer remains on the existing Telegram route. Eligible messages can translate individually inside the bubble.
- Offline language packs can be downloaded individually on Wi-Fi and removed from the Translator page. Installed models are used by the existing on-device personal-text editor. Validate a real download, deletion, offline translation, mixed RTL/LTR bubbles and protected-channel behavior on a phone.

## Whole-chat translation and transfer speed

- Language and Translator expose the whole-chat switch where Telegram message translation is available. Chats retain source and destination choices per account, and an optional setting resumes previously enabled chats. The bar translates text and media captions during scrolling with original-only and bilingual display paths. The chat path uses Telegram; protected content controls remain active.
- The Wi-Fi and mobile downloads page groups the Off/Fast/Ultra slider and independent upload switch in a themed settings card. Large regular downloads can use 1.5× or 2.5× the standard per-DC in-flight byte window. Large completed uploads can use a 16 MiB operation window instead of 8 MiB. Slow connections, streaming and protected transfers retain their existing handling. Real throughput and phone behavior require device verification.

## Translator settings and channel visibility

- Language opens the Translator page for engine selection, the chat translation bar, bilingual display and Telegram's excluded-language picker. Eligible conversations and channels reuse the native translation bar with its centered icon and trailing options. The original language is shown when known. Inline translation includes eligible photo, video, audio and document captions. Language exclusions are enforced locally before requesting native translations.
- The Telegram route uses existing message IDs. The on-device engine is available for personal text. Protected chat and message restrictions still apply. Verify normal and protected channels on a physical device, including scrolling through captions and changing the excluded languages.

## Phone candidate with dictation and maps

- Language and Voice opens Telegram's existing speech-model and dictation settings. Native model availability and device support still apply. Test Arabic and English models, airplane-mode dictation and review in the composer before sending.
- Eligible static shared locations can open an interactive MapLibre view using OpenFreeMap. A separate per-account preference controls regular-message previews. Secret-chat previews retain their independent policy. Check map gestures, the pin, provider selection and no-preview behavior on a phone.
- Direct signing can reuse a successful main-target Android pull-request run only if the evidence records the identical Git tree and contains the renderer and theme checks. The signed candidate still runs its own emulator clean-install and upgrade checks before upload.
- Telegram-sourced chat translation continues through Telegram. Local translation of personal text remains available, and processing chat content with other engines requires separately established permissions. Telegram passkeys require a relying-party association for the production app signing identity. Reviewer access remains a separate Play Console requirement.

## Bilingual chat translation follow-up

- The chat menu opens translation even when its header shortcut is hidden. The display preference is saved per account. During translation, the same bubble can show either the translation or the original followed by the translation. Both texts keep their formatting and link metadata. Switching display modes reuses existing results, and changing languages restarts active translation on visible messages.
- The conversation still uses the native Telegram translation route. Physical-phone acceptance covers Arabic and English mixed with emoji and links, fast scrolling, changing languages and display modes, account switching, and protected chats.
- Deliver future verified phone-test APKs through the owner's Google Drive using private sharing.

## v1.5 signed phone candidate

- The Smart View sheet and Telegram's native chat-preview menu share the scheduled-message entry and eligibility checks. Settings credits show the product version from release/product-version.txt alongside the pinned Telegram version.
- Draft #138 integrates the pending translations, Smart View, and scoped media work. Target direct version is Telegram Android 13.4.6 (74249). Android validation, signing and physical-phone acceptance apply to their own revision. The NabdhTools roadmap records the owner-approved additions for 2.0 and 2.5.
- Android run 49747951223 compiled the app and passed the renderer pixel and gesture checks. The emulator picker probe treated Photo Picker and DocumentsUI as the only system handlers. It now verifies the image-only GET_CONTENT fallback, then verifies the return to the native path when all three handlers are absent.

## Scoped gallery permissions

- The Files tab opens without photo/video permission. Its Gallery row opens the system picker, preserves selected media file names, and sends them as documents after review. Specialized attachment delegates keep their native review path with only the selected items. The story album offers the system picker alongside drafts and app-owned media.
- The pinned application source manifest no longer declares READ_MEDIA_IMAGES or READ_MEDIA_VIDEO. The direct and Play merged-manifest verifiers reject either permission. READ_EXTERNAL_STORAGE remains capped at Android API 32 for legacy storage and audio paths, and READ_MEDIA_AUDIO and CAMERA remain independent. Legacy folder migration no longer prompts for modern photo/video access.
- Source checks cover the permission declarations and scoped picker paths. Device acceptance should exercise a clean install and an upgrade with old grants, media sent as files, picker cancellation, rejected chat capabilities, profile video, story albums, and older Android Files providers. No packaged bundle or APK was produced in this pass.

## Scoped selection for stories, profile video and chat albums

- Stories open Android Photo Picker or Files for a photo/video from the camera screen and for an image inserted in the editor. The existing story editor, collage and drafts flows remain available. The profile gallery opens the same picker for an optional video and passes the staged file to Telegram's avatar editor.
- Chat selection supports a mixed album of up to ten items, or one item when editing, posting a suggestion, or under the applicable slow-mode restriction. The editor displays the selected files before submission. A failed import clears the partial batch. Locked chats require the existing PIN before importing a pending selection. The viewer protects locked and secret chat previews. Sending rechecks chat permissions and the active account.
- Source permission audit retains READ_MEDIA_IMAGES, READ_MEDIA_VIDEO and legacy READ_EXTERNAL_STORAGE through API 32. Remaining native album and document-gallery entry points still use MediaStore and request media access. The scoped picker routes themselves use selected URI access. Phone acceptance should cover denied permissions, mixed albums, secret and re-locked chats, account switching, story collage/drafts and video avatar trim/upload.

## v1.0 scoped chat photo and video selection

- Regular and scheduled chats use Android Photo Picker or the system Files picker from the gallery's no-access screen and the external picker menu. Android grants one selected URI. The app stages it in private cache off the UI thread within the account's size limit, opens the native editor, and removes canceled or failed imports. Chat permissions and account identity are checked before sending.
- Phone acceptance should cover denied gallery permissions, camera access, cloud/local photo and video providers, a rotated image, canceling the picker and preview, scheduling, and switching accounts or leaving the chat during import. Existing locked/secret chat, profile video, Stories, and in-app multi-select modes still use native gallery paths. Broad manifest permission removal remains pending.

## v1.0 scoped attachments and v1.5 semantic search cancellation

- v1.0 opens Android Photo Picker or SAF from the photo-only attachment menu. The existing fragment callback receives the selected URI. Chat attachment handling checks the provider MIME type before falling back to Telegram's legacy URI heuristic. Test selecting and canceling with media permissions denied, including an image provider URI and a scheduled photo. Mixed media, video and the in-app galleries still need a separate migration and permission review.
- v1.5 gives each semantic embedding batch its own ONNX Runtime cancellation options. Cancel or service shutdown can terminate active inference without returning a partial index. On a phone, cancel a running batch, then confirm the next search works, the existing index remains readable, and account switching cannot surface canceled results.
- Draft #138 runs source checks only. The pending acceptance also includes two-account testing, representative phone performance and Google Play reviewer access.

## v1.0 accessibility and v1.5 reminder lifecycle

- v1.0 gives Smart View a TalkBack pane title, a chat-name heading and explicit button roles. The list accessibility command reports whether opening a preview succeeded.
- v1.5 restores local reminder alarms after reboot and app updates, filters invalid stored alarm identities, and removes pending alarms and delivered reminder notifications when an account slot is cleared. The linked action still uses the saved account and chat.
- Draft #138 keeps Telegram conversation translation in the bubbles, with source and target controls. The remaining phone checks cover TalkBack, reboot, signed upgrade, logout/account switching, and live translation. These changes have source checks only.

## Translation engine selection and remaining source acceptance

- The chat-header translation control offers Telegram or local translation and separate language selectors for each. The local option opens a personal-text sheet with only the selected language codes. Telegram is the conversation-message translation provider.
- v1.0 native passive previews suppress all four read acknowledgement calls in the locked-chat overlay, including the acknowledgement during pause. Explicit mark-as-read in Smart View remains available.
- v1.5 adds explicit removal of the separately downloaded semantic-search model while keeping the separate encrypted-index reset. Verify model removal, keyword fallback and chat-engine switching on the next phone candidate.

## v1.0 and v1.5 source follow-up

- v1.0 routes the photo-only avatar gallery through Android Photo Picker or SAF and then the existing granted-URI crop flow. The combined photo/video picker remains native. Phone acceptance still needs a profile-photo selection on Android with broad access denied, then cancel, crop and save.
- v1.5 adds Language and Voice → Offline translation for independently authored text. ML Kit 17.0.3 downloads the selected language models explicitly over Wi-Fi, translates with installed models and allows model removal. The tool neither reads chats nor stores entered text. The app keeps Telegram's translation endpoint for conversation content.
- Verify on a phone after model setup: airplane-mode translation, direction and expected language output, model deletion and missing-model feedback. Live Telegram reviewer access, full gallery migration and the remaining v1.0/v1.5 device acceptance checks are still open. This follow-up runs source checks only.

## Chat translation and Smart View follow-up

- Draft #138 includes the unified 74239 baseline. An explicit chat-header action selects source and target languages and displays translations in the conversation as eligible text comes into view. The Telegram endpoint receives existing message IDs and the target, while selecting a source filters locally by detected language. Leaving the screen or showing original text clears manual translations.
- Smart View opens from the avatar centre or a long press. It uses cached text without marking it read, preserves story-ring gestures, and offers direct scheduled messages where native scheduling is eligible. Lock changes require the existing PIN. Locked, protected and spoiler content remain hidden in the preview.
- Source-only validation is required. Live translation, story and chat gestures, unread acknowledgements, PIN flows and scheduled messaging need phone tests when the owner resumes APK builds.

## v1.5 seventh roadmap batch

- One direct phone-test candidate combines the batch-one/two main baseline and the stacked changes through batch six. The original batch drafts and unrelated translation and Play reviewer drafts remain independently reviewable.
- Candidate version is Telegram Android 13.4.6 / direct 74239. The prior 74229 signing run stopped before APK upload. Compare same-emulator cold start and process memory against signed 74219, and verify upgrade, clean install, permissions, offline/reconnect, lifecycle and signature on the exact candidate.
- The candidate workflow requires the approved main revision and the verified previous APK checksum. It produces the direct APK only. Real-device transfer, voice, multiple-account visibility and AI language/runtime acceptance still precede stable distribution.

## v1.5 sixth roadmap batch

- NabdhAI V1 adds account-owned personal notes and tasks in Message Workspace. Indexed notes require explicit independent authorship confirmation. Existing manual drafts and Telegram-linked notes never enter the personal index.
- Notes use isolated local inference with a separate output-language setting, exact quotation checks for proposed tasks and decisions, and review before creating an undated, unassigned task. Summaries and rewrites are review-only.
- Optional multilingual search uses the pinned Apache-2.0 DistilUSE v2 encoder with SHA-256-verified user imports and CPU ONNX Runtime in the AI process. The account-local AES-GCM index is invalidated on note changes, reset or logout. Keyword search is available without model setup.
- Source validation and the host retrieval smoke evaluation are independent of the combined Android build. Device, offline inference, per-language generation quality, performance and signed-build acceptance remain open. See [NabdhAI V1 acceptance](docs/NABDH_AI_V1_ACCEPTANCE.md).

## v1.5 fifth roadmap batch

- Based on draft #140. Voice Clarity adds a voice-specific speed preset and an optional low-frequency cut on supported Android audio sessions, alongside the existing gain option.
- Media Guardian adds a JPEG picker and shares a separate private cache copy re-encoded from oriented pixels. This removes embedded metadata while leaving original files untouched. Native cache and download management remain accessible. The tool accepts JPEG input up to 32 MiB and resizes the copy to fit 2048 pixels per side.
- Network Intelligence preserves native Telegram transfer limits and prioritization. On slow links it leaves more download slots for requested files than background transfers, and reduces upload concurrency without restarting initialized uploads. Upload checkpoints use confirmed byte offsets and verify the stored chunk layout and source modification time before resuming.
- Android compilation, phone tests and comparable before/after transfers are deferred to the combined validation run. Check voice quality and audio-session lifecycle, JPEG orientation and exported metadata, Wi-Fi/mobile transitions and file integrity on standard and Premium accounts. No APK build or signing is requested for this batch.

## v1.5 fourth roadmap batch

- This branch builds on draft #139. Privacy Center links to account-specific last seen, online and exact read-time controls, notifications, sessions and Android app permissions alongside the existing chat lock and recents options. Story Stealth Mode requires Telegram Premium and explicit activation. Its active duration and cooldown use Telegram server state.
- NabdhShield checks whether a visible URL in a message points to another host, flags disguised executable filenames and treats unsupported file headers as inconclusive. The file picker calculates and compares SHA-256 locally for files up to 32 MiB against a reference the user supplies. No remote reputation lookup is configured.
- Phone acceptance needs two Telegram accounts for chat visibility and story tests, plus an Android device for notification previews, sessions, app permissions and pre-open warnings. Hold signed APK delivery per owner request.

## v1.5 third roadmap batch

- Base is the merged work from batches one and two, `91f8761bce19e391f6f166a58fdf7bd05b879593`. The separate on-demand chat-translation follow-up stays in its draft.
- Smart Reminders reuse the local alarm receiver and expose an account-specific center, recurring schedules, inexact snooze and links back to an eligible chat or message. Message tools offer actual dates and recurrence instead of a fixed one-hour reminder.
- Focus Lens recognizes Arabic dates and file references and can turn an eligible source message into a linked task. Workspace stores per-entry checklists and deadline dates in the existing authenticated encrypted envelope.
- Catch Me Up ranks cached mentions, replies and follow-ups, and each excerpt opens the exact accessible source message. Existing SQL bounds and privacy checks remain in force.
- Device testing still covers permission changes, reboot and snooze delivery, workspace upgrade, and two-account source links. No signed candidate for batch three is included in the earlier 74229 signing run.

## v1.5 second roadmap batch

- Includes draft #136 at `53fa13ca4b61dc311fe9290f4fd4376ee9d44cca` on top of signed 13.4.6 / 74219. The first batch passed Foundation, pinned source and Android regression checks. This batch targets direct `74229` and Play `74231` for a later signed device-test candidate.
- Download Center links to native pause/resume, priority ordering, history and storage. Adds category and MIME/name filtering and hides repeated references by Telegram document ID on request. The filter is display-only and does not remove downloaded files.
- Smart Search keeps native chat/sender/date/document filters and adds Arabic-aware matching to local chat/contact/filename searches. File Finder starts in Telegram's global Files tab. In-chat message content search and the server query remain native. Semantic retrieval is outside this batch and still subject to compliance review.
- Smart Contacts records favorites, categories and notes using encrypted local storage keyed to the Telegram account. Follow-up opens the contact's native chat. Native whole-chat translation stays available on eligible conversations when enabled.
- Phone acceptance remains open for live whole-chat translation, the account-specific forward and reply flows, download priority and storage, local search and contact encryption.

## v1.5 first roadmap batch

- Base: signed direct APK 13.4.6 / 74219 at `c2b8f456bd224fd7167aee651f81a2f6801f8d87` (run 49480471664). The clean install and upgrade from 73769 passed on the emulator. Physical-device acceptance is open.
- Add user-initiated Telegram draft translation with target language and review before draft replacement. Keep native message and conversation translation, language detection, and account eligibility. Drafts go only to Telegram after confirmation.
- Add account-local Smart Replies with templates, categories, shortcut lookup and explicit draft insertion. Extend the native multi-recipient forward sheet with scheduled forwarding, caption hiding and new captions for eligible single photos authored by the sender. Preserve native protected-content, payment, topic and slow-mode checks. Other media and protected or ephemeral photos do not use the photo-copy path.
- Android and two-account smoke testing remain acceptance gates for this batch. Offline translation is optional roadmap scope and is not part of this change.

## Telegram Android 13.4.6 direct APK upgrade

- Baseline signed build #24 used Telegram 13.4.0 at `378037ad3c81fe838d8e16fbf3af0b4b58e9f0df`. Repin to upstream 13.4.6 / 7421 at `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7` for the next direct APK.
- Signed package targets are direct `74219` and Play `74221`. Pinned overlay checks, Android runtime validation, signing and upgrade verification remain release gates.

## Google Play closed test with live sign-in — 2026-12-08

- Signed candidate #23 (run 48021340456) remains the offline review demo (Play 73761). The next signed candidate defaults to the regular Telegram welcome and login (Play 73771, direct 73769). Its Play bundle excludes the demo entry, code and sample. An explicit signing input retains the option to build a future offline demo.
- The Play emulator checks that a clean live-mode install opens Telegram sign-in from welcome. Actual phone verification still requires a Telegram test account. Keep internal and closed-test eligibility separate in Play Console.

## Google Play reviewer access — 2026-12-08

- PR #132 replaces the Telegram Test DC prototype with a Play-only offline demo on the welcome screen. The Test DC rejected its documented code in Android and in an independent API test. The demo uses a bundled sample conversation and ZIP and calls the existing Catch Me Up and File Guardian engines without an account. Live Telegram messaging and calls still require sign-in.
- Candidate version codes are direct 73759 and Play 73761, with minSdk 24. The Play-flavor emulator gate uses a fresh install with networking disabled and checks demo entry, navigation, sample recap, both file verdicts, and return to sign-in. Android run 47997328903 verified the packaged ZIP, opened the demo and displayed the chat and recap but timed out returning to the File Guardian entry. Keep all three actions visible on one demo screen and re-test the complete route.

## Signed build #21 follow-up — 2026-12-04

- PR #131 passed Foundation, pinned-source preflight and the Android emulator at `ec75cc4` (47281008156). Advance the signed candidate to direct 73749 and Play 73751 so it can update from #21. Keep API 24 as the minimum for both.
- Baseline `3078b86` (signed #21). Inset the Fonts, Voice Clarity and wallpaper accent card contents and let Message Scheduler controls wrap to fit. Added an Android probe for the detail cards in English and Arabic.
- File Guardian now reads the full bounded header on a background worker, reports unsupported signatures as inconclusive and identifies the ZIP header of an APK without verifying the APK. The local smoke test and all 46 Shield assertions pass. Automatic chat-document checks remain bounded.
- Catch Me Up now renders multiline excerpts and dismisses the dialog before validating and opening the conversation or forum topic on the same account. The intermittent phone exit has not been reproduced here. Signed-device verification with cached unread chats and Android CI are pending.

## Android release audit — 2026-12-03

- Start from owner-signed #19 at `79931a2`. Require API 24 for both channels and version codes `73739` / `73741`. Audit evidence and outstanding phone checks are in `docs/ANDROID_RELEASE_AUDIT_AR.md`. Exact signed APK emulator install/upgrade and comparison are release gates for this audit candidate.

## Release stability review — 2026-12-03

- Baseline main `b71ae2a4a75cdde0a5112c6c5539c32f09603778`, signed build #18. New direct update notices read the public `@nabdhgram` channel and open the exact post. The release job names the direct APK from the verified package metadata, so publishing the attachment in the channel triggers the new client without a separate manifest edit. Play continues through the store. Next package codes are direct `73729` and Play `73731`, with the existing API 23 and API 24 minimums respectively.
- Host parser tests passed on a captured public channel page and release fixtures. The compressed phone recording shows untranslated Workspace and Catch Me Up dialogs (1:48 and 1:53), contradictory digest guidance, clipped camera timer text (0:23) and settings scroll reset after changing UI style (0:54). The branch fixes those paths, corrects the default-font guidance, selects system bar contrast for standalone tools and covers the locale and timer in the Android emulator gate. Pinned source preflight and targeted source checks passed locally. Android build, real-channel publication and signed device acceptance are pending. The privacy and website deletion pages returned HTTP 503 from this environment; Telegram's official deletion login returned 200.

Baseline: signed Release #14, Debug #1165 and Foundation #1594 passed at bfb90be1. Physical-phone and Play acceptance not established. Active 1.5 integration: feat/v1-5-integration-20261130, draft PR #120; do not merge before all roadmap gates pass.

Roadmap: docs/ROADMAP.md. Maintenance integration only: no v1.5 version bump or claim that roadmap gates are complete. For future sessions record baseline/branch, changed files, test evidence, blockers and next action here; verify newer GitHub runs before relying on historical status.

Selection toolbar regression (2026-11-30): user screenshots show white message-selection glyphs and count on pale Nabdh Glass. Existing DialogsActivity-only repair does not cover ChatActivity. Pinned native BaseFragment and ChatActivity bind the shared action-mode ink key; verified bundled archive includes white Soft Mint ink and dark ink in Dark Glass. Repair the four approved palette maps on load, preserving asset bytes and official/imported themes. Source guard added. Verified Android ARM64 Debug workflow 46360258266 passed both jobs and uploaded APK artifact 15353567338 at 7f063ab. Physical-phone theme acceptance remains pending.

Owner requested integrating the tested update-notice and selection-contrast maintenance changes into main; keep release/update-version.txt inactive until a real signed distribution is approved. No signed build or real-phone acceptance has been verified for this maintenance change.

Pulse Glass icon style (v1.5 draft): added an opt-in fifth icon family with 11 original vectors, single rounded silver/turquoise frame and pulse signature, persisted selection and native picker preview. Current pack scope remains NabdhGram-owned settings/tools, not Telegram navigation or launcher. Generated-source and physical-device validation pending; do not merge this new style before gates pass.

Owner refinement: remove the doubled icon frame; one colored frame and the existing 11 glyphs only. Preserve signature colors in preview and refreshed settings by bypassing tint only for these 11 drawables. Other styles retain existing tint. Foundation #1598 and preflight #625 passed for prior 5c872dd, not for this revision; new CI and device acceptance pending. No signed APK yet.

Final owner-approved icon direction: Nabdh Glass, no enclosing tile, border or decorative ribbon, soft silver/teal gradients on all 11 owned glyphs. Keep legacy pulse_glass preference/resource identity for upgrades. API 24+ true gradients; API 23 two-tone/solid vector fallback. Previous #1171 and #626 failed on obsolete Monet literal assertion; revised guard verifies default tint and exact intrinsic-color allowlist, not a bypass. New revision requires CI and visual phone acceptance; signed release remains manual main-only.

Owner approved complete icon-style maintenance (not full v1.5): 21 original settings/tool resources, 21 each Duotone/Linear/Glass, no Bold; Glass default for unset values, preserve explicit Classic/Linear/Duotone, migrate removed/invalid values to Glass. Preserve the approved 11 Glass designs and add 10 matching frameless symbols. Central generated registry drives all 21 rows, tint and picker preview. Independent generated-source coverage and Java runtime/migration tests gate CI. Release #15 (2e4e975) signed APK and AAB passed; device acceptance unverified. Advance release version base from 7305 to 7306; preserve signing certificate and package identity. Branch fix/icon-style-complete-20261130; verify CI before merge and signed candidate; no claim of actual upgrade until tested.

## Google Play readiness checkpoint — 2026-12-02

- Android #1176 passed at `e0add4ac`, merged in main via PR #122. The newest signed build #16 passed its exact-revision Android validation and packaging at `589de4b`. Emulator artifact 15408168348 records 500 gesture/render cycles, header and proxy, installer intent, WebView, Camera2, and theme persistence across restart. Owner request #123 approved a physical-device test candidate only. Production/device acceptance and Play Console state are unverified.
- Independently validated AAB artifact 15413033850 using bundletool, JAR signing and the SHA-256 from the release output: `adb73894d1697df95bfb65d8b81948b5abf63df1777706fc2fdb0ff7b2a48ef2`. Package `net.nabdhserv.nabdhgram`, Play versionCode `73061`, production-signed direct APK versionCode `73069`, compile/target API 36, min API 23. Verified 16 KB bundle alignment and 12 aligned 64-bit ELF libraries.
- Inspected compiled Play manifest: no install-packages, call-log or all-files permission. Broad photos/videos access remains and needs an approved core-use declaration or a Photo Picker/SAF migration. Document the declared foreground-service types, calling-only full-screen access, and actual sensitive data handling. Request-install-based external update notices are disabled for Play distribution.
- Before public submission verify privacy URL in-app and in Console, Data safety and deletion flows, reusable reviewer access despite Telegram OTP, report/block/moderation and child-safety applicability, corresponding source/notices, and Play signing/upgrade path. Bundletool's estimated compressed ARM64 download (Android 16, Arabic + English) is 54,447,014 bytes; Play Console's device-specific size is authoritative. No Play upload performed.

Play follow-up (2026-12-02): verified the live bilingual privacy policy and Telegram's official deletion endpoint (HTTP 200); policy still needs push, local feature, proxy and retention details. Added native English/Arabic policy and deletion links and adjusted next signed direct/Play version codes to 73079/73080 in source. Play image/video permissions remain while native photo attachment, Story, profile, wallpaper, and QR routes require a verified migration. No site deployment, Play submission or physical-test approval.

Play media migration increment (2026-12-02): WallpaperUpdater and CameraScanActivity use the system Photo Picker for a single image with Storage Access Framework fallback and their existing URI callbacks. Added Android gate coverage for picker intent and fallback; upstream overlay and local Java compile passed. The separate inline QR overlay, chat attachment, profile and Story paths still depend on broad access, so Play manifest permissions remain. Prepared an updated owner-site privacy HTML and ZIP without deploying it.

V1.0 acceptance re-audit (2026-12-02): exact main `589de4b` / signed device-test build #16 contain the four baseline local signature tools. Catch Me Up covers at most 12 pre-cached unread dialogs and an eligible latest message, not a whole missed group history; Shield uses bounded header/link/text signals. Native preview/read-receipt behavior, login variants and RTL accessibility, voice/battery, signed physical-device upgrade and Play acceptance still require evidence. NabdhAI V1 remains a v1.5 requirement. Official Telegram Android master is `378037ad3c81fe838d8e16fbf3af0b4b58e9f0df` (13.4.0/7371, 1 Dec); current NabdhGram pin remains 13.2.2/7303, no repin performed. PR #124 at `1c3db80` failed API-preservation checks; system-picker-first change now leaves all CameraScanActivity and WallpaperUpdater native declarations and fallback paths intact, verified locally against the unchanged gate.

Unified V1.0 / 13.4.0 batch (2026-12-02): branch `release/v1-telegram-13.4-play` carries PR #124 changes and pins Telegram 13.4.0 at `378037ad3c81fe838d8e16fbf3af0b4b58e9f0df`. Ported native chat-lock and playback teardown anchors and the new Gradle version-code plugin (direct 73719 / Play 73720). Expanded Catch Me Up to a bounded, read-only scan of previously cached unread messages and Shield to detect binary Android manifest metadata in small archives with misleading names. APK/AAB compilation, emulator validation, phone QA, broader photo-picker migration and Play Console acceptance remain separate gates.

Android #1180 at `22cff3f` failed before compilation during manifest configuration. AGP 9.5.2 rejects upstream's leftover global `android.defaults.buildfeatures.buildconfig`. The identity overlay removes the obsolete flag for AGP 9 only, after verifying explicit BuildConfig enablement for all six Telegram Android modules. Verified against clean upstream 13.4.0 build files; re-run required on CI.

Verified Android #1181 on `1b18790a50bd0b198d6db3e65aeb97b2d3bec194`: manifest, compilation/identity, real DialogCell emulator test (500 gesture and 500 rendering cycles, unchanged resting alpha), themes across process restart, header/proxy and installer intent passed. Evidence artifact 15615990979. Same-revision internal ARM64 #1182 (46905831506) passed compilation, identity and the card renderer gate. The workflow did not upload an APK.

Play permission follow-up: on Android 13+, the dialogs permission flow leaves photo/video requests to the relevant native feature. The inline QR scanner now selects one image with Android Photo Picker or SAF and decodes its granted URI with Telegram's existing QR filters. The Android workflow additionally checks the merged Play Release manifest before native compilation, including on test builds. Broad media access remains required by the current in-app chat, profile and story galleries; Play approval of that access or migration of those paths remains outstanding. Same-revision Android and physical-device validation remain required.

V1 feature follow-up: Catch Me Up reads cached forum topics against Telegram's unread watermark, labels the topic, prioritizes mentions and follow-up signals, and links the first excerpt into the native topic. NabdhShield previews actual web destinations from text and Telegram hyperlink entities without connection or credential disclosure; both document open overloads share the same warning path. Host Java fixtures, the SQL query fixture, and full pinned overlay/API preflight passed locally. Android/phone acceptance and signed AAB verification remain outstanding. See the Telegram 13.4.0 section in the Play testing guide.

## Private 74369 delivery
The direct candidate can select `upgrade_baseline_run=drive` with the 74349 APK checksum and PR validation 52305367154 (tree 0788c4ce7033e618cb708d72e206354be638a9a0). Set temporary Actions secrets NABDH_DRIVE_TOKEN (Google OAuth access with read/write permission through delivery) and NABDH_DRIVE_BASELINE_ID. The runner checks private My Drive ownership, downloads and hashes the baseline, and delivers the APK and checksum only after signed smoke and packaging gates. No APK artifact is uploaded for this mode. Remove temporary credentials after the run. Local YAML, shell syntax and mock transfer checks passed. Signing, live Drive transfer and device testing are pending.

### 74369 recovery transport
Run 52437649224 passed signed smoke (74349 upgrade, fresh 74369) and both 16 KB checks but failed on Drive HTTP delivery. For the replacement candidate, reserve both resumable sessions before building. Verify final server checksums and private ownership. Preserve only CMS ciphertext in Actions for 14 days, encrypted to a separate recovery certificate, before transfer. Local transport fixtures with the bearer removed and CMS round-trip passed. The previous run's digest does not identify the replacement.

### Private upgrade baseline 74369
Verified run 52447264777, main 8d70eb816167c22e4b51095c2fcb64c97a863fd9. The private Drive APK matched the run checksum. Signed clean installation, upgrade from 74349 and ELF/ZIP checks passed on the prior run. Baseline and certificate are pinned in .github/drive-baseline.json and archived on release-checksums at bbd2907. Direct candidates use a dedicated drive.file OAuth client, reserve sessions, and preserve a per-version checksum and provenance record. One-time operator consent and the live connection check are pending. See [.github/DRIVE-SETUP.md](.github/DRIVE-SETUP.md). No new app build or key change.
