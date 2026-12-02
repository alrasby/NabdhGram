#!/usr/bin/env python3
"""Make the signed Play bundle newer than the corresponding direct APK."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: configure-release-versions.py TELEGRAM_SOURCE")

root = Path(sys.argv[1])
properties = (root / "gradle.properties").read_text(encoding="utf-8").splitlines()
if properties.count("APP_VERSION_CODE=7371") != 1 or properties.count("APP_VERSION_NAME=13.4.0") != 1:
    raise SystemExit("Pinned Telegram version changed; verify release version ordering")

plugin = root / "buildSrc/src/main/kotlin/org/telegram/plugin/TelegramBuildAppPlugin.kt"
source = plugin.read_text(encoding="utf-8")
old = 'val ABI_VERSION_CODES = mapOf("bundleAfat" to 1, "afat" to 9)'
if source.count(old) != 1 or source.count("baseVersionCode * 10 + abiVersionCode") != 1:
    raise SystemExit("Pinned APK/Play variant version calculation changed")
# Source 13.4.0 uses Gradle's variant API. Keep APK 73719 and give Play
# 73720 so the Play-signed app can upgrade a package with the same signing key.
source = source.replace(old, 'val ABI_VERSION_CODES = mapOf("bundleAfat" to 10, "afat" to 9)', 1)
source = source.replace('Last digit of the APK/AAB version code', 'Offset of the APK/AAB version code', 1)
plugin.write_text(source, encoding="utf-8")
print("PASS: next signed APK version code 73719; Play AAB version code 73720")
