#!/usr/bin/env python3
"""Keep the Play candidate newer than the corresponding direct APK."""
from pathlib import Path
import re
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: configure-release-versions.py TELEGRAM_SOURCE")

root = Path(sys.argv[1])
properties = root / "gradle.properties"
data = properties.read_text(encoding="utf-8")
if data.count("APP_VERSION_CODE=7303\n") != 1:
    raise SystemExit("Pinned Telegram version code changed; verify new release version ordering")
app = root / "TMessagesProj_App/build.gradle"
app_source = app.read_text(encoding="utf-8")
pattern = r"(        bundleAfat \{\n[^{}]+\{[^{}]+\}\s+ext \{\n\s+abiVersionCode = )1(\n)"
app_source, edits = re.subn(pattern, r"\g<1>10\2", app_source)
if edits != 1 or app_source.count("abiVersionCode = 9\n") != 1:
    raise SystemExit("Pinned APK/Play flavor version overrides changed")

# Direct #16 was 73069. The new direct APK is 73079 and Play is
# 73080, so upgrades from #16 and from the new direct APK remain possible
# when the installed app and Google Play use the same app signing key.
properties.write_text(data.replace("APP_VERSION_CODE=7303\n", "APP_VERSION_CODE=7307\n", 1),
                      encoding="utf-8")
app.write_text(app_source, encoding="utf-8")
print("PASS: next signed APK version code 73079; Play AAB version code 73080")
