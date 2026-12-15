#!/usr/bin/env python3
"""Expose native account privacy settings and add Batch 4 resources."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

root = Path(sys.argv[1]) / "TMessagesProj/src/main"
ui = root / "java/org/telegram/ui"
template = Path(__file__).resolve().parents[1] / "overlay/java/NabdhVisibilityPrivacy.java"
(ui / "Components" / template.name).write_bytes(template.read_bytes())

category = ui / "NabdhGramFeatureCategoryActivity.java"
source = category.read_text(encoding="utf-8")
anchor = "        } else if (titleRes == R.string.NabdhPrivacyTitle) {"
if source.count(anchor) != 1:
    raise SystemExit("Batch 4 privacy menu anchor changed")
category.write_text(source.replace(anchor, anchor + """
            nabdhV1Button(context, content, R.string.NabdhVisibilityPrivacy,
                    () -> org.telegram.ui.Components.NabdhVisibilityPrivacy.show(this));
            nabdhV1Button(context, content, R.string.NabdhPrivacyNotifications,
                    () -> org.telegram.ui.Components.NabdhVisibilityPrivacy.openNotifications(this));
            nabdhV1Button(context, content, R.string.NabdhPrivacySessions,
                    () -> org.telegram.ui.Components.NabdhVisibilityPrivacy.openSessions(this));
            nabdhV1Button(context, content, R.string.NabdhPrivacyPermissions,
                    () -> org.telegram.ui.Components.NabdhVisibilityPrivacy.openPermissions(this));"""),
    encoding="utf-8")

strings = {
    "NabdhVisibilityPrivacy": ("Visibility Privacy", "خصوصية الظهور"),
    "NabdhVisibilityLastSeen": ("Last seen, online and read time", "آخر ظهور وحالة الاتصال ووقت القراءة"),
    "NabdhVisibilityStealth": ("Story Stealth Mode", "وضع التخفي في القصص"),
    "NabdhVisibilityStoryWarning": (
        "Telegram can hide recent and upcoming story views when you activate Stealth Mode. Replies and reactions still reveal that you viewed the story.",
        "يمكن لتيليجرام إخفاء المشاهدات الأخيرة والقادمة للقصص عند تفعيل وضع التخفي. الرد على قصة أو التفاعل معها يكشف مشاهدتك لها."),
    "NabdhVisibilityPremium": ("This account needs Telegram Premium to activate Stealth Mode.",
                               "يتطلب تفعيل وضع التخفي اشتراك تيليجرام بريميوم لهذا الحساب."),
    "NabdhVisibilityActivate": ("Activate Stealth Mode", "تفعيل وضع التخفي"),
    "NabdhVisibilityTimeLeft": ("Active time left: %1$s", "المدة المتبقية للتخفي: %1$s"),
    "NabdhVisibilityCooldown": ("Time before next activation: %1$s", "الوقت المتبقي قبل إعادة التفعيل: %1$s"),
    "NabdhVisibilityConfirmed": ("Telegram confirmed activation of Stealth Mode.",
                                 "أكد تيليجرام تفعيل وضع التخفي."),
    "NabdhVisibilityUnconfirmed": ("Telegram did not confirm activation. Check your connection and reopen Stealth Mode.",
                                  "لم يؤكد تيليجرام التفعيل. تحقق من الاتصال وأعد فتح وضع التخفي."),
    "NabdhPrivacyNotifications": ("Notification previews", "معاينات الإشعارات"),
    "NabdhPrivacySessions": ("Devices and active sessions", "الأجهزة والجلسات النشطة"),
    "NabdhPrivacyPermissions": ("Android app permissions", "أذونات التطبيق في أندرويد"),
    "NabdhShieldCompareChecksum": ("Compare SHA-256", "مقارنة بصمة SHA-256"),
    "NabdhShieldChecksumHint": ("Expected SHA-256 from the publisher", "بصمة SHA-256 المتوقعة من الناشر"),
    "NabdhShieldChecksumInvalid": ("Enter a SHA-256 checksum of 64 hexadecimal characters.",
                                   "أدخل بصمة SHA-256 مكوّنة من ٦٤ خانة سداسية عشرية."),
    "NabdhShieldChecksumMatch": ("The checksums match. Confirm you obtained the reference from a trusted source.",
                                 "البصمتان متطابقتان. تأكد من أن البصمة المرجعية جاءت من مصدر موثوق."),
    "NabdhShieldChecksumMismatch": ("The file does not match the reference checksum. Check before opening it.",
                                    "بصمة الملف مختلفة عن البصمة المرجعية. تحقق قبل فتحه."),
}
for index, locale in enumerate(("values", "values-ar")):
    entries = "\n".join(f'    <string name="{key}">{escape(value[index])}</string>'
                        for key, value in strings.items())
    (root / "res" / locale / "nabdh_roadmap_batch_four.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + entries + '\n</resources>\n',
        encoding="utf-8")
print("PASS: batch four privacy entries and resources installed")
