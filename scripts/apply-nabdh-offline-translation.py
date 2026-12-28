#!/usr/bin/env python3
"""Add an optional on-device translator for separately entered personal text."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

root = Path(sys.argv[1]) / "TMessagesProj"
ui = root / "src/main/java/org/telegram/ui"
repo = Path(__file__).resolve().parents[1]


def add_after(path, anchor, addition):
    source = path.read_text(encoding="utf-8")
    if source.count(anchor) != 1:
        raise SystemExit(f"{path.name}: local translation anchor changed")
    path.write_text(source.replace(anchor, anchor + addition, 1), encoding="utf-8")


for name in ("NabdhOfflineTranslationActivity.java", "NabdhTranslationPacksActivity.java"):
    (ui / "Components" / name).write_bytes((repo / "overlay/java" / name).read_bytes())
add_after(root / "build.gradle", "    implementation 'com.google.mlkit:language-id:17.0.6'",
          """
    implementation 'com.google.mlkit:translate:17.0.3'
    // Use the binary-compatible maintained OkHttp line for model downloads.
    implementation 'com.squareup.okhttp3:okhttp:4.12.0'""")

strings = {
    "NabdhMicrosoftTranslator": ("Microsoft Translator", "مترجم Microsoft"),
    "NabdhMicrosoftIntro": ("Translate personal text with Microsoft Translator. The text is sent to Microsoft when you tap Translate. Enter your own Azure Translator key.",
                            "ترجم نصك الشخصي بمترجم Microsoft. يُرسل النص إلى Microsoft عند الضغط على ترجمة. أدخل مفتاح Azure Translator الخاص بك."),
    "NabdhMicrosoftKey": ("Azure Translator key", "مفتاح Azure Translator"),
    "NabdhMicrosoftRegion": ("Azure region, if required", "منطقة Azure، إن كانت مطلوبة"),
    "NabdhMicrosoftNeedKey": ("Enter a valid Azure key and region.", "أدخل مفتاح Azure صالحًا والمنطقة إن كانت مطلوبة."),
    "NabdhMicrosoftFailed": ("Microsoft Translator could not complete the request. Check your key, region and connection.",
                            "تعذّر إكمال الترجمة لدى Microsoft. تحقّق من المفتاح والمنطقة والاتصال."),
    "NabdhMicrosoftTranslate": ("Translate with Microsoft", "ترجمة عبر Microsoft"),
    "NabdhDeepLTranslator": ("DeepL Translator", "مترجم DeepL"),
    "NabdhDeepLIntro": ("Translate personal text with DeepL. The text is sent to DeepL when you tap Translate. Enter your own DeepL API key.",
                        "ترجم نصك الشخصي عبر DeepL. يُرسل النص إلى DeepL عند الضغط على ترجمة. أدخل مفتاح DeepL API الخاص بك."),
    "NabdhDeepLKey": ("DeepL API key", "مفتاح DeepL API"),
    "NabdhDeepLNeedKey": ("Enter a valid DeepL API key.", "أدخل مفتاح DeepL API صالحًا."),
    "NabdhDeepLFailed": ("DeepL could not complete the request. Check your key and connection.",
                         "تعذّر إكمال الترجمة لدى DeepL. تحقّق من المفتاح والاتصال."),
    "NabdhDeepLTranslate": ("Translate with DeepL", "ترجمة عبر DeepL"),
    "NabdhYandexTranslator": ("Yandex Translate", "ترجمة Yandex"),
    "NabdhYandexIntro": ("Translate personal text with Yandex Cloud. The text is sent to Yandex when you tap Translate. Enter a service account API key with Translate access.",
                         "ترجم نصك الشخصي عبر Yandex Cloud. يُرسل النص إلى Yandex عند الضغط على ترجمة. أدخل مفتاح API لحساب خدمة لديه صلاحية الترجمة."),
    "NabdhYandexKey": ("Yandex Cloud API key", "مفتاح Yandex Cloud API"),
    "NabdhYandexNeedKey": ("Enter a valid Yandex Cloud API key.", "أدخل مفتاح Yandex Cloud API صالحًا."),
    "NabdhYandexFailed": ("Yandex could not complete the request. Check your key, Translate access and connection.",
                          "تعذّر إكمال الترجمة لدى Yandex. تحقّق من المفتاح وصلاحية الترجمة والاتصال."),
    "NabdhYandexTranslate": ("Translate with Yandex", "ترجمة عبر Yandex"),
    "NabdhTranslatorChatBehavior": ("In chats", "داخل المحادثات"),
    "NabdhTranslatorPersonalText": ("Online personal translation", "ترجمة النص الشخصي عبر الإنترنت"),
    "NabdhTranslatorLanguagePacks": ("Translation on this device", "الترجمة على هذا الجهاز"),
    "NabdhTranslatorManagePacks": ("Manage language downloads", "إدارة تنزيل اللغات"),
    "NabdhPackRetry": ("Retry checking language packs", "إعادة التحقق من حزم اللغات"),
    "NabdhPackChecking": ("Checking installed language packs…", "جارٍ التحقق من حزم اللغات المثبتة…"),
    "NabdhPackBuiltIn": ("Built in", "مدمجة"),
    "NabdhPackUnavailable": ("Status unavailable", "الحالة غير متاحة"),
    "NabdhPackInstalled": ("Downloaded", "تم التنزيل"),
    "NabdhPackDownload": ("Download", "تنزيل"),
    "NabdhPackInstructions": ("Choose a language to download or remove its model. The on-device provider uses these packs for eligible chat messages and personal text.",
                               "اختر لغة لتنزيل نموذجها أو حذفه. يستخدم مزوّد الترجمة على الجهاز هذه الحزم لرسائل المحادثة المؤهلة والنص الشخصي."),

    "NabdhOfflineTitle": ("Offline translation", "الترجمة دون اتصال"),
    "NabdhOfflineIntro": (
        "Translate personal text you wrote independently of Telegram. After downloading the language models, translation runs on this device.",
        "ترجم نصًا شخصيًا كتبته بصورة مستقلة عن تيليجرام. بعد تنزيل نماذج اللغات، تُجرى الترجمة على هذا الجهاز."),
    "NabdhOfflineInput": ("Enter personal text", "أدخل نصًا شخصيًا"),
    "NabdhOfflineTranslate": ("Translate on this device", "ترجمة على هذا الجهاز"),
    "NabdhOfflineDownload": ("Download language models", "تنزيل نماذج اللغات"),
    "NabdhOfflineDownloadConsent": (
        "Download Google ML Kit models for the selected languages over Wi-Fi. Each model may take around 30 MB.",
        "نزّل نماذج Google ML Kit للغات المختارة عبر Wi-Fi. قد يبلغ حجم كل نموذج نحو ٣٠ ميغابايت."),
    "NabdhOfflineModels": ("Downloaded languages", "اللغات المنزّلة"),
    "NabdhOfflineDownloading": ("Preparing language models…", "جارٍ إعداد نماذج اللغات…"),
    "NabdhOfflineReady": ("The selected languages are ready.", "اللغات المختارة جاهزة."),
    "NabdhOfflineDownloadFailed": ("Could not prepare the models. Check Wi-Fi and free storage.",
                                   "تعذّر إعداد النماذج. تحقّق من Wi-Fi والمساحة المتاحة."),
    "NabdhOfflineNeedModels": ("Download the models for this language pair first.",
                               "نزّل نماذج اللغتين أولًا."),
    "NabdhOfflineConfirmInput": ("Enter text and confirm that you wrote it independently of Telegram.",
                                 "أدخل النص وأكّد أنك كتبته بصورة مستقلة عن تيليجرام."),
    "NabdhOfflineFailed": ("The local operation could not finish.", "تعذّر إكمال العملية على هذا الجهاز."),
    "NabdhOfflineNoModels": ("There are no downloaded language models.", "لا توجد نماذج لغات منزّلة."),
    "NabdhOfflineDelete": ("Remove language model", "حذف نموذج اللغة"),
    "NabdhOfflineDeleted": ("Language model removed.", "حُذف نموذج اللغة."),
}
for index, locale in enumerate(("values", "values-ar")):
    rows = "\n".join(f'    <string name="{key}">{escape(value[index])}</string>'
                     for key, value in strings.items())
    (root / "src/main/res" / locale / "nabdh_offline_translation.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + rows + "\n</resources>\n", encoding="utf-8")
print("PASS: optional on-device translator with explicit model management")
