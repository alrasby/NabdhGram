# NabdhAI V1 acceptance

## Runtime and content

Open Message Workspace → NabdhAI V1 → Write a personal note. An item is eligible only when created through this route with an independent-authorship confirmation. Existing notes, drafts and message-linked entries have no eligible provenance marker. Test with two signed-in accounts, a locked Telegram chat, an old local draft and one manually authored note in each account.

Generation uses the existing user-set-up AICore Gemini Nano or verified MediaPipe Gemma path in the optional AI process. The model performs one explicit request at a time. Each task or decision suggestion must carry a matching source quotation. A task can enter the local workspace after review and editing, with dates and owners left unset. Rewrites and summaries are displayed for review. The original stays in the workspace.

The [DistilUSE v2 source and licence](https://huggingface.co/sentence-transformers/distiluse-base-multilingual-cased-v2/tree/bfe45d0732ca50787611c0fe107ba278c7f3f889) identify Apache-2.0. The full-precision encoder, vocabulary and dense projection total about 542 MB and are imported separately with exact SHA-256 checks. The app does not distribute weights. ONNX Runtime is pinned to 1.22.0. The CPU path applies cased WordPiece tokenization, mean pooling over each 128-token sequence, a 768-to-512 tanh projection and L2 normalization. Search mixes lexical token overlap with cosine similarity. Explicit indexing can process at most 40 workspace items. The encrypted snapshot belongs to one account and its current text and IDs.

## Host retrieval

The repository fixture contains synthetic notes and cross-language queries in Arabic, English, French, Spanish, Turkish and Urdu. The benchmark reports Recall@3, MRR and Top1 for lexical, semantic and hybrid rankings with two CPU threads. It verifies all input file hashes, then runs locally without a model server. Use scripts/evaluate-nabdh-ai-retrieval.py with an asset cache directory and the dependencies pinned by the host retrieval workflow.

Before tuning, the smoke thresholds are hybrid cross-language Recall@3 of at least 0.75, a Recall@3 improvement of at least 0.25 over lexical ranking on those queries, and exact-query hybrid Top1 of at least 5/6. The small fixture is a regression gate. Language coverage requires a larger held-out set with labeled relevance and realistic personal notes.

## Combined Android candidate

- Qualify the local generation runtime on at least two manufacturers and Android API levels, including one lower-memory device. After model setup, repeat all four note workflows in airplane mode. Record package and model sizes separately, time to first output, total latency, peak memory and battery cost. Verify the native app remains usable after unsupported hardware, storage failure, process death and cancellation.
- Freeze a rule-based baseline and human labels before prompt changes. Record task and decision precision and recall against the baseline for Arabic, English, French, Spanish, Turkish, Urdu and mixed Arabic/English. Require at least 0.85 precision and 0.75 recall per supported extraction task/language, no accepted fabricated source quotations, and no automatic dates or owners. Score rewriting and summaries separately for factual preservation, omissions, unfaithful additions and language. Require at least 90% factual preservation, zero critical invented facts, and publish all unsupported combinations explicitly.
- Run the held-out retrieval evaluation with the installed Android model and verify edit, delete, reset, restart and account-switch behavior. Measure indexing time, peak memory, offline query latency and actual encrypted storage for 40 notes. Confirm tabs, typing and ordinary Workspace search remain responsive while indexing. The Android quality, resource and licensing evidence gates remain open until actual device results are recorded.
