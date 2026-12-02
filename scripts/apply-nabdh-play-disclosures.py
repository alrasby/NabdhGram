#!/usr/bin/env python3
"""Expose the published policy and Telegram account deletion in app settings."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-play-disclosures.py TELEGRAM_SOURCE")

main = Path(sys.argv[1]) / "TMessagesProj/src/main"
hub = main / "java/org/telegram/ui/NabdhGramSettingsActivity.java"
source = hub.read_text(encoding="utf-8")
anchor = "        fragmentView = scroll;"
if source.count(anchor) != 1:
    raise SystemExit("Nabdh settings privacy links: expected one hub footer")

rows = """        org.telegram.ui.Components.NabdhCompactSettings.row(context, content,
                NabdhStrings.get(context, R.string.NabdhPolicyLink),
                NabdhStrings.get(context, R.string.NabdhPolicyLinkDetail),
                R.drawable.settings_privacy,
                () -> org.telegram.messenger.browser.Browser.openUrlInSystemBrowser(
                        context, "https://nabdhserv.net/nabdhgram-privacy.html", false));
        org.telegram.ui.Components.NabdhCompactSettings.row(context, content,
                NabdhStrings.get(context, R.string.NabdhAccountDeletionLink),
                NabdhStrings.get(context, R.string.NabdhAccountDeletionLinkDetail),
                R.drawable.settings_privacy,
                () -> org.telegram.messenger.browser.Browser.openUrlInSystemBrowser(
                        context, "https://my.telegram.org/auth?to=deactivate", false));
"""
hub.write_text(source.replace(anchor, rows + anchor, 1), encoding="utf-8")

labels = (
    "NabdhPolicyLink", "NabdhPolicyLinkDetail",
    "NabdhAccountDeletionLink", "NabdhAccountDeletionLinkDetail",
)
translations = {
    "values": (
        "Privacy policy",
        "How NabdhGram and Telegram handle your data",
        "Delete Telegram account",
        "Open the official Telegram page to request account deletion",
    ),
    "values-ar": (
        "سياسة الخصوصية",
        "كيف يتعامل نبض جرام وتيليجرام مع بياناتك",
        "حذف حساب تيليجرام",
        "افتح صفحة تيليجرام الرسمية لطلب حذف الحساب",
    ),
}
for locale, texts in translations.items():
    path = main / f"res/{locale}/nabdh_play_disclosures.xml"
    entries = [f'    <string name="{key}">{escape(value)}</string>' for key, value in zip(labels, texts)]
    path.write_text('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
                    + "\n".join(entries) + "\n</resources>\n", encoding="utf-8")
print("PASS: Nabdh settings link to the public privacy policy and Telegram account deletion")
