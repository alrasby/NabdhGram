#!/usr/bin/env python3
"""Wire the optional personal-note AI workflow to Message Workspace."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

root = Path(sys.argv[1]) / "TMessagesProj"
sources = root / "src/main/java/org/telegram"
templates = Path(__file__).resolve().parents[1] / "overlay/java"


def inject(path, marker, value):
    text = path.read_text(encoding="utf-8")
    if text.count(marker) != 1:
        raise SystemExit(f"{path.name}: Batch 6 anchor changed: {marker[:100]}")
    path.write_text(text.replace(marker, value, 1), encoding="utf-8")


for name in ("NabdhAiEmbeddingModel", "NabdhAiNoteLogic", "NabdhAiNoteIndex", "NabdhAiNotesActivity"):
    filename = name + ".java"
    (sources / "ui/Components" / filename).write_bytes((templates / filename).read_bytes())

marker = "            if (featureId == 302) nabdhV1Button(context, content, R.string.NabdhV1OpenWorkspace, () ->"
inject(sources / "ui/NabdhGramFeatureCategoryActivity.java", marker, """            if (featureId == 302) nabdhV1Button(context, content, R.string.NabdhPersonalAi, () -> {
                org.telegram.ui.Components.NabdhAiNotesActivity page =
                        new org.telegram.ui.Components.NabdhAiNotesActivity();
                page.setCurrentAccount(getCurrentAccount());
                presentFragment(page);
            });
""" + marker)

marker = "    public void clearConfig() {"
inject(sources / "messenger/UserConfig.java", marker, marker + """
        org.telegram.ui.Components.NabdhAiNoteIndex.clear(
                ApplicationLoader.applicationContext, currentAccount, clientUserId);""")

# ONNX Runtime 1.22.0 declares minSdk 24. Its only entry point is the
# optional encoder request, which the service refuses below API 26.
marker = 'com.google.mlkit.genai.common"/>'
inject(root / "src/main/AndroidManifest.xml", marker, 'com.google.mlkit.genai.common,ai.onnxruntime"/>')

marker = "    implementation 'com.google.mediapipe:tasks-genai:0.10.27'"
inject(root / "build.gradle", marker, marker + """
    // Encoder assets are imported separately. CPU inference runs in :nabdh_ai.
    implementation 'com.microsoft.onnxruntime:onnxruntime-android:1.22.0'""")

strings = {
    "NabdhPersonalAi": ("NabdhAI V1 · Personal notes", "نبض للذكاء الاصطناعي V1 · ملاحظات شخصية"),
    "NabdhPersonalOnly": (
        "Use only personal material you authored independently of Telegram. Notes are encrypted on this device. AI runs only on request, and output needs review.",
        "استخدم فقط مواد شخصية ألّفتها بصورة مستقلة عن تيليجرام. تُشفّر الملاحظات على هذا الجهاز. يعمل الذكاء المحلي عند الطلب وتحتاج نتائجه إلى مراجعة."),
    "NabdhPersonalCreate": ("Write a personal note", "كتابة ملاحظة شخصية"),
    "NabdhPersonalAttest": ("This item comes only from material I authored independently of Telegram.", "يستند هذا العنصر حصراً إلى مواد ألّفتها بصورة مستقلة عن تيليجرام."),
    "NabdhPersonalBrowse": ("Browse personal notes", "تصفّح الملاحظات الشخصية"),
    "NabdhPersonalOpen": ("Open in Message Workspace", "فتح في مساحة عمل الرسائل"),
    "NabdhPersonalEdit": ("Edit personal note", "تعديل الملاحظة الشخصية"),
    "NabdhPersonalSearch": ("Keyword search", "البحث بالكلمات"),
    "NabdhPersonalSemantic": ("Local semantic search", "البحث الدلالي المحلي"),
    "NabdhPersonalKeywordFallback": ("Showing keyword results. Import the encoder and build a current index to search by meaning.",
                                    "هذه نتائج البحث بالكلمات. استورد نموذج التضمين وابنِ فهرسًا حديثًا للبحث حسب المعنى."),
    "NabdhPersonalSummary": ("Summarize note", "تلخيص الملاحظة"),
    "NabdhPersonalDecisions": ("Extract decisions", "استخراج القرارات"),
    "NabdhPersonalTasks": ("Suggest tasks", "اقتراح المهام"),
    "NabdhPersonalRewrite": ("Suggest a clearer version", "اقتراح صياغة أوضح"),
    "NabdhPersonalLanguage": ("AI output language", "لغة نتائج الذكاء الاصطناعي"),
    "NabdhPersonalEngine": ("Set up local generation model", "إعداد نموذج التوليد المحلي"),
    "NabdhPersonalReview": ("Review AI suggestion", "مراجعة اقتراح الذكاء الاصطناعي"),
    "NabdhPersonalReviewTask": ("Review task before saving", "مراجعة المهمة قبل الحفظ"),
    "NabdhPersonalUngrounded": ("No suggestions with a matching source quotation were returned.",
                                "لم يُرجع النموذج اقتراحًا يستند إلى اقتباس مطابق من الملاحظة."),
    "NabdhPersonalEncoder": ("Set up multilingual encoder", "إعداد نموذج التضمين متعدد اللغات"),
    "NabdhPersonalEncoderInfo": (
        "On the publisher page, review the Apache 2.0 licence. Download onnx/model.onnx, vocab.txt and 2_Dense/model.safetensors, then import each file here. The files total about 542 MB.",
        "راجع ترخيص Apache 2.0 لدى الناشر. نزّل الملفات onnx/model.onnx وvocab.txt و2_Dense/model.safetensors ثم استورد كل ملف هنا. حجمها الإجمالي نحو ٥٤٢ ميغابايت."),
    "NabdhPersonalModelSource": ("Open publisher page", "فتح صفحة الناشر"),
    "NabdhPersonalNeedModel": ("Import the three verified encoder files first.", "استورد ملفات نموذج التضمين الثلاثة الموثّقة أولًا."),
    "NabdhPersonalPartReady": ("File verified. Import the remaining encoder files.", "تم التحقق من الملف. استورد بقية ملفات نموذج التضمين."),
    "NabdhPersonalEncoderReady": ("Encoder files verified and installed.", "تم التحقق من ملفات نموذج التضمين وتثبيتها."),
    "NabdhPersonalModelInvalid": ("Import failed. Check the file, publisher revision and free space.",
                                 "تعذر الاستيراد. تحقّق من الملف وإصدار الناشر والمساحة المتاحة."),
    "NabdhPersonalEncoderRemove": ("Remove semantic search model", "حذف نموذج البحث الدلالي"),
    "NabdhPersonalEncoderRemoveDetails": (
        "Remove the downloaded search model from this device. Keyword search remains available. The encrypted index can be cleared from its own setting.",
        "احذف نموذج البحث المنزّل من هذا الجهاز. يبقى البحث بالكلمات متاحًا. يمكنك مسح الفهرس المشفّر من إعداده المخصّص."),
    "NabdhPersonalEncoderRemoved": ("Search model removed.", "حُذف نموذج البحث."),
    "NabdhPersonalBuildIndex": ("Build encrypted semantic index", "إنشاء فهرس دلالي مشفّر"),
    "NabdhPersonalIndexed": ("Semantic index saved on this device for this account.", "حُفظ الفهرس الدلالي على هذا الجهاز لهذا الحساب."),
    "NabdhPersonalReset": ("Clear local AI index", "مسح فهرس الذكاء المحلي"),
    "NabdhPersonalResetExplain": ("Clear this account’s semantic vectors. Your personal notes are kept.",
                                  "تُحذف متجهات الفهرس الدلالي لهذا الحساب وتبقى ملاحظاتك الشخصية."),
    "NabdhPersonalIndexCleared": ("Local AI index cleared.", "مُسح فهرس الذكاء المحلي."),
    "NabdhPersonalSaved": ("Personal item saved. Rebuild the semantic index to include changes.",
                           "حُفظ العنصر الشخصي. أعد بناء الفهرس الدلالي لتضمين التغييرات."),
    "NabdhPersonalWorking": ("Working on this device…", "جارٍ التنفيذ على هذا الجهاز…"),
    "NabdhPersonalCancelCompute": ("Cancel local request", "إلغاء العملية المحلية"),
    "NabdhPersonalUnavailable": ("The local operation could not finish. Check model setup or use ordinary Workspace tools.",
                                 "تعذر إكمال العملية المحلية. تحقّق من إعداد النموذج أو استخدم أدوات مساحة العمل العادية."),
    "NabdhPersonalNoResults": ("No matching personal notes.", "لا توجد ملاحظات شخصية مطابقة."),
}
for index, locale in enumerate(("values", "values-ar")):
    rows = "\n".join(f'    <string name="{key}">{escape(value[index])}</string>' for key, value in strings.items())
    (root / "src/main/res" / locale / "nabdh_roadmap_batch_six.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + rows + "\n</resources>\n", encoding="utf-8")
print("PASS: personal note workflows, isolated multilingual embeddings, and encrypted index lifecycle")
