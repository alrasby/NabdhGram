#!/usr/bin/env python3
"""Limit the pinned Telegram AFAT debug build to arm64-v8a for phone testing."""
from pathlib import Path
import sys

flags = sys.argv[2:]
if len(sys.argv) < 2 or flags not in ([], ["--emulator"], ["--emulator", "--play-review"]):
    raise SystemExit("Usage: apply-arm64-debug.py TELEGRAM_SOURCE [--emulator [--play-review]]")
p = Path(sys.argv[1]) / "TMessagesProj_App/build.gradle"
s = p.read_text(encoding="utf-8")
anchor = '''        afat {
            ndk {
                abiFilters "armeabi-v7a", "arm64-v8a", "x86", "x86_64"
            }'''
replacement = '''        afat {
            ndk {
                abiFilters "arm64-v8a"
            }'''
abi = "x86_64" if "--emulator" in flags else "arm64-v8a"
replacement = replacement.replace("arm64-v8a", abi)
if s.count(anchor) != 1:
    raise SystemExit(f"Expected one pinned afat flavor ABI declaration, found {s.count(anchor)}")
s = s.replace(anchor, replacement, 1)
if "--play-review" in flags:
    anchor = anchor.replace("afat {", "bundleAfat {")
    replacement = replacement.replace("afat {", "bundleAfat {")
    if s.count(anchor) != 1:
        raise SystemExit("Expected one pinned Play emulator ABI declaration")
    s = s.replace(anchor, replacement, 1)
    plugin = p.parents[1] / "buildSrc/src/main/kotlin/org/telegram/plugin/TelegramBuildAppPlugin.kt"
    rules = plugin.read_text(encoding="utf-8")
    guard = '            if (variant.buildType != "release" && "afat" !in flavors) {'
    if rules.count(guard) != 1:
        raise SystemExit("Expected one pinned release-only variant guard")
    rules = rules.replace(guard,
        '            val playReviewDebug = variant.buildType == "debug" && "bundleAfat" in flavors\n'
        '            if (variant.buildType != "release" && "afat" !in flavors && !playReviewDebug) {', 1)
    plugin.write_text(rules, encoding="utf-8")
p.write_text(s, encoding="utf-8")
print(f"Experimental afat build limited to {abi}.")
