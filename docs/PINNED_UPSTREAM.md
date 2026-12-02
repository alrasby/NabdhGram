# Pinned Telegram Android source

The build reads the exact commit from [upstream/TELEGRAM_COMMIT](../upstream/TELEGRAM_COMMIT).

- Official repository: https://github.com/TelegramMessenger/Telegram-Android
- Source baseline for this batch: **13.4.0 (7371)**, commit
  [378037ad3c81fe838d8e16fbf3af0b4b58e9f0df](https://github.com/TelegramMessenger/Telegram-Android/commit/378037ad3c81fe838d8e16fbf3af0b4b58e9f0df).
- This batch uses upstream Gradle 9.9.2 and its version calculation in `TelegramBuildAppPlugin`. Signed distribution codes are 73719 (direct) and 73720 (Play).
- The previous signed device-test candidate #16 used Telegram 13.2.2 (7303).

## Reproduce the public source checkout

```bash
git clone --filter=blob:none https://github.com/TelegramMessenger/Telegram-Android.git Telegram-upstream
git -C Telegram-upstream checkout --detach "$(cat upstream/TELEGRAM_COMMIT)"
git -C Telegram-upstream submodule update --init --recursive --jobs=4
bash scripts/verify-upstream.sh Telegram-upstream
```

Reproduce the complete Android build with the overlay sequence in
[GitHub Actions](../.github/workflows/nabdhgram-identity-build.yml). The public
checkout and the source gate are separate from native compilation, emulator tests,
physical-device acceptance, and signing. Keep the project-owned key and API
credentials in their existing CI secret storage.
