#!/usr/bin/env python3
"""Arrange existing NabdhGram V1 actions as category > feature > detail.

Runs AFTER apply-nabdh-v1-signatures.py. Does not fabricate working controls
for features that are not integrated yet. Preserves generated Glass/font/
Privacy Screen and native Telegram action implementations.
"""
import re
import sys
from pathlib import Path
from xml.sax.saxutils import escape

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-v1-hierarchy.py TELEGRAM_SOURCE")
root = Path(sys.argv[1]).resolve()
page = root / "TMessagesProj/src/main/java/org/telegram/ui/NabdhGramFeatureCategoryActivity.java"
s = page.read_text(encoding="utf-8")

def replace(old, new, label):
    global s
    if s.count(old) != 1:
        raise SystemExit(f"V1 hierarchy {label}: expected one anchor, got {s.count(old)}")
    s = s.replace(old, new, 1)

replace("    private final int descriptionRes;",
        """    private final int descriptionRes;
    // 0 = category index; nonzero = feature details.
    private final int featureId;""", "field")
replace("""        this.descriptionRes = descriptionRes;
    }""",
        """        this.descriptionRes = descriptionRes;
        this.featureId = 0;
    }

    public NabdhGramFeatureCategoryActivity(int titleRes, int descriptionRes, int featureId) {
        this.titleRes = titleRes;
        this.descriptionRes = descriptionRes;
        this.featureId = featureId;
    }""", "overloaded constructor")
# Earlier Glass/locale passes may change how the toolbar title is resolved.
# Match only the actual single actionBar title call, without assuming a helper.
toolbar = re.findall(r"actionBar\.setTitle\([^;\n]+\);", s)
if len(toolbar) != 1:
    raise SystemExit(f"V1 hierarchy: expected one native toolbar call, got {len(toolbar)}")
replace(toolbar[0],
        "actionBar.setTitle(NabdhStrings.get(context, featureId == 0 ? titleRes : nabdhDetailTitle(featureId)));",
        "detail toolbar")
# Match whichever localization wrapper the preceding theme pass generated.
description_calls = re.findall(r"explanation\.setText\([^;]+\);", s)
if len(description_calls) != 1:
    raise SystemExit(f"V1 hierarchy: expected one explanation setter, got {len(description_calls)}")
replace(description_calls[0],
        "explanation.setText(NabdhStrings.get(context, featureId == 0 ? nabdhCategoryDescription() : nabdhDetailDescription(featureId)));",
        "explanation")

# Font controls are already functional; move them behind Appearance > Fonts.
replace("if (titleRes == R.string.NabdhAppearanceTitle) {\n            // Dedicated static Glass surface:",
        "if (featureId == 601) {\n            // Dedicated static Glass surface:", "font detail routing")

# Liquid Glass was previously routed by the parent Appearance title. Because
# feature detail pages retain the parent titleRes, that condition leaked the
# same three style buttons into the Appearance index AND Fonts detail page.
# Only the Glass Themes detail (602) may render the preset controls.
replace("""if (titleRes == R.string.NabdhAppearanceTitle) {
            addNabdhGlassPresets(context, content);
        }""",
        """if (featureId == 602) {
            addNabdhGlassPresets(context, content);
        }""", "exclusive Glass presets detail routing")

# Existing Privacy Screen control stays exactly as created by Telegram overlay,
# but is no longer mixed with the scheduled-messages help page.
replace("if (titleRes == R.string.NabdhPrivacyTitle) {\n            addPrivacyControls(context, content);",
        "if (featureId == 201) {\n            addPrivacyControls(context, content);", "privacy detail routing")
schedule = re.search(r"\n\s*TextView scheduleTitle = new TextView\(context\);.*?\n\s*content.addView\(scheduleInfo\);", s, re.S)
if not schedule:
    raise SystemExit("V1 hierarchy: scheduled message help was not found")
original_schedule = schedule.group(0)
s = s.replace(original_schedule,
              "\n        }\n        if (featureId == 202) {" + original_schedule, 1)

replace("""        if (titleRes == R.string.NabdhShieldTitle ||
                titleRes == R.string.NabdhProductivityTitle) {
            addNabdhV1Tools(context, content);
        }
        if (titleRes == R.string.NabdhNetworkTitle) {
            addNabdhNetworkTools(context, content);
        }""",
        """        if (featureId == 0) {
            addNabdhFeatureMenu(context, content);
        } else if (featureId == 101 || featureId == 103 || featureId == 301 ||
                   featureId == 302 || featureId == 303) {
            addNabdhV1Tools(context, content);
        } else if (featureId == 501 || featureId == 503) {
            addNabdhNetworkTools(context, content);
        }""", "category-to-detail routing")

# Local analysis is never automatic. Each feature screen exposes only its own
# controls; Workspace keeps both its save and open actions together.
replace("""        TextView note = new TextView(context);
        note.setText(nabdhText(context,
            titleRes == R.string.NabdhShieldTitle
                ? R.string.NabdhV1ShieldDisclosure : R.string.NabdhV1ManualDisclosure));
        note.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        note.setTextSize(13);
        content.addView(note);

""", "", "use each tool's existing dedicated description")
replace("""if (titleRes == R.string.NabdhShieldTitle) {
            nabdhV1Button""",
        """if (featureId == 101) {
            nabdhV1Button""", "shield tool")
replace("            nabdhV1Button(context, content, R.string.NabdhV1Scam,",
        "            if (featureId == 103) nabdhV1Button(context, content, R.string.NabdhV1Scam,", "scam")
replace("            nabdhV1Button(context, content, R.string.NabdhV1Focus,",
        "            if (featureId == 301) nabdhV1Button(context, content, R.string.NabdhV1Focus,", "focus")
replace("            nabdhV1Button(context, content, R.string.NabdhV1CatchUp,",
        "            if (featureId == 303) nabdhV1Button(context, content, R.string.NabdhV1CatchUp,", "recap")
replace("            nabdhV1Button(context, content, R.string.NabdhV1Save,",
        "            if (featureId == 302) nabdhV1Button(context, content, R.string.NabdhV1Save,", "save note")
replace("            nabdhV1Button(context, content, R.string.NabdhV1OpenWorkspace,",
        "            if (featureId == 302) nabdhV1Button(context, content, R.string.NabdhV1OpenWorkspace,", "open notes")
for symbol, destination in [("NabdhV1DataSettings", "DataSettingsActivity"),
                            ("NabdhV1CacheSettings", "CacheControlActivity"),
                            ("NabdhV1ProxySettings", "ProxyListActivity")]:
    replace(f"""        nabdhV1Button(context, content, R.string.{symbol},
            () -> presentFragment(new {destination}()));
""", "", symbol)

replace("        fragmentView = scroll;",
        """        if (featureId == 102) {
            nabdhV1Button(context, content, R.string.NabdhHChooseFile,
                    () -> nabdhPickFile());
        }
        fragmentView = scroll;""", "manual file picker")

methods = r'''    private int nabdhCategoryDescription() {
        if (titleRes == R.string.NabdhShieldTitle) return R.string.NabdhHShieldOverview;
        if (titleRes == R.string.NabdhPrivacyTitle) return R.string.NabdhHPrivacyOverview;
        if (titleRes == R.string.NabdhProductivityTitle) return R.string.NabdhHProductivityOverview;
        if (titleRes == R.string.NabdhLanguageTitle) return R.string.NabdhHLanguageOverview;
        if (titleRes == R.string.NabdhNetworkTitle) return R.string.NabdhHNetworkOverview;
        return R.string.NabdhHAppearanceOverview;
    }

    private static int nabdhDetailTitle(int id) {
        switch (id) {
            case 101: return R.string.NabdhHLinks;
            case 102: return R.string.NabdhHFiles;
            case 103: return R.string.NabdhHScam;
            case 201: return R.string.NabdhHPrivacyScreen;
            case 202: return R.string.NabdhHScheduled;
            case 203: return R.string.NabdhHPreview;
            case 301: return R.string.NabdhHFocus;
            case 302: return R.string.NabdhHWorkspace;
            case 303: return R.string.NabdhHCatchUp;
            case 401: return R.string.NabdhHTranslation;
            case 402: return R.string.NabdhHVoice;
            case 501: return R.string.NabdhHData;
            case 503: return R.string.NabdhHProxy;
            case 601: return R.string.NabdhHFonts;
            case 602: return R.string.NabdhHThemes;
            default: throw new IllegalArgumentException("Unknown NabdhGram detail " + id);
        }
    }

    private static int nabdhDetailDescription(int id) {
        switch (id) {
            case 101: return R.string.NabdhHLinksDescription;
            case 102: return R.string.NabdhHFilesDescription;
            case 103: return R.string.NabdhHScamDescription;
            case 201: return R.string.NabdhHPrivacyScreenDescription;
            case 202: return R.string.NabdhHScheduledDescription;
            case 203: return R.string.NabdhHPreviewDescription;
            case 301: return R.string.NabdhHFocusDescription;
            case 302: return R.string.NabdhHWorkspaceDescription;
            case 303: return R.string.NabdhHCatchUpDescription;
            case 401: return R.string.NabdhHTranslationDescription;
            case 402: return R.string.NabdhHVoiceDescription;
            case 501: return R.string.NabdhHDataDescription;
            case 503: return R.string.NabdhHProxyDescription;
            case 601: return R.string.NabdhHFontsDescription;
            case 602: return R.string.NabdhHThemesDescription;
            default: throw new IllegalArgumentException("Unknown NabdhGram detail " + id);
        }
    }

    private void addNabdhFeatureMenu(Context context, LinearLayout content) {
        if (titleRes == R.string.NabdhShieldTitle) {
            nabdhFeatureRow(context, content, 101);
            nabdhFeatureRow(context, content, 102);
            nabdhFeatureRow(context, content, 103);
        } else if (titleRes == R.string.NabdhPrivacyTitle) {
            nabdhFeatureRow(context, content, 201);
            nabdhFeatureRow(context, content, 203);
            nabdhFeatureRow(context, content, 202);
        } else if (titleRes == R.string.NabdhProductivityTitle) {
            nabdhFeatureRow(context, content, 301);
            nabdhFeatureRow(context, content, 302);
            nabdhFeatureRow(context, content, 303);
        } else if (titleRes == R.string.NabdhLanguageTitle) {
            nabdhFeatureRow(context, content, 401);
            nabdhFeatureRow(context, content, 402);
        } else if (titleRes == R.string.NabdhNetworkTitle) {
            nabdhFeatureRow(context, content, 501);
            nabdhFeatureRow(context, content, 503);
        } else if (titleRes == R.string.NabdhAppearanceTitle) {
            nabdhFeatureRow(context, content, 601);
            nabdhFeatureRow(context, content, 602);
        }
    }

    private void nabdhFeatureRow(Context context, LinearLayout content, int id) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        card.setLayoutDirection(org.telegram.messenger.LocaleController.isRTL
                ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        int h = nabdhDp(context, 16);
        card.setPadding(h, nabdhDp(context, 12), h, nabdhDp(context, 12));
        card.setMinimumHeight(nabdhDp(context, 68));
        card.setBackground(org.telegram.ui.Components.NabdhGlassRowDecoration.newCardBackground());
        card.setClipToOutline(true);
        card.setClickable(true);
        card.setFocusable(true);

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(context);
        name.setText(nabdhText(context, nabdhDetailTitle(id)));
        name.setTextSize(16);
        name.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        labels.addView(name);
        TextView status = new TextView(context);
        status.setText(nabdhText(context, (id == 402)
                ? R.string.NabdhHStatusPartial : R.string.NabdhHStatusDetails));
        status.setTextSize(12);
        status.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        labels.addView(status);
        card.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView chevron = new TextView(context);
        chevron.setText(org.telegram.messenger.LocaleController.isRTL ? "‹" : "›");
        chevron.setTextSize(24);
        chevron.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        card.addView(chevron, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(-1, -2);
        row.topMargin = nabdhDp(context, 10);
        content.addView(card, row);
        card.setContentDescription(nabdhText(context, nabdhDetailTitle(id)));
        card.setOnClickListener(v -> presentFragment(
                new NabdhGramFeatureCategoryActivity(titleRes, descriptionRes, id)));
    }

    private java.util.function.Consumer<android.graphics.Typeface> nabdhFontImported;
    private boolean nabdhFontImportPending;

    private void nabdhPickFont() {
        if (nabdhFontImportPending) return;
        android.content.Intent picker = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(android.content.Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(picker, org.telegram.messenger.NabdhImportedFont.PICK_REQUEST);
        } catch (android.content.ActivityNotFoundException error) {
            Context context = getParentActivity();
            if (context != null) android.widget.Toast.makeText(context,
                    nabdhText(context, R.string.NabdhFontImportError), android.widget.Toast.LENGTH_LONG).show();
        }
    }

    // Inspect the header and compute a bounded checksum for a user-selected URI.
    private boolean nabdhFileInspectionPending;

    private void nabdhPickFile() {
        if (nabdhFileInspectionPending) return;
        android.content.Intent intent =
                new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, 6102);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode,
                                         android.content.Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode == org.telegram.messenger.NabdhImportedFont.PICK_REQUEST) {
            Context context = getParentActivity();
            if (context == null || nabdhFontImported == null || nabdhFontImportPending
                    || resultCode != android.app.Activity.RESULT_OK || data == null || data.getData() == null) return;
            nabdhFontImportPending = true;
            android.net.Uri uri = data.getData();
            Context app = context.getApplicationContext();
            org.telegram.messenger.DispatchQueuePoolBackground.execute(() -> {
                android.graphics.Typeface loaded = null;
                try {
                    loaded = org.telegram.messenger.NabdhImportedFont.install(app, uri);
                } catch (java.io.IOException | RuntimeException invalid) {
                    // Keep the current font when the selected document cannot be imported.
                }
                android.graphics.Typeface font = loaded;
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                    nabdhFontImportPending = false;
                    Context parent = getParentActivity();
                    if (parent == null || isFinished || !isLastFragment()) return;
                    if (font != null && nabdhFontImported != null) {
                        nabdhFontImported.accept(font);
                    } else {
                        android.widget.Toast.makeText(parent, nabdhText(parent, R.string.NabdhFontImportError),
                                android.widget.Toast.LENGTH_LONG).show();
                    }
                });
            });
            return;
        }
        if (featureId != 102 || requestCode != 6102
                || resultCode != android.app.Activity.RESULT_OK
                || data == null || data.getData() == null || getParentActivity() == null) {
            return;
        }
        if (nabdhFileInspectionPending) return;
        nabdhFileInspectionPending = true;
        android.content.ContentResolver resolver = getParentActivity().getContentResolver();
        android.net.Uri uri = data.getData();
        boolean arabic = org.telegram.ui.Components.NabdhMessageTools.isArabic();
        org.telegram.messenger.DispatchQueuePoolBackground.execute(() -> {
            org.telegram.ui.Components.NabdhFileGuard.LocalInspection result =
                    nabdhInspectSelectedFile(resolver, uri, arabic);
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                nabdhFileInspectionPending = false;
                Context context = getParentActivity();
                if (context == null || isFinished || !isLastFragment()) return;
                if (result == null) {
                    android.widget.Toast.makeText(context,
                            nabdhText(context, R.string.NabdhHFileError),
                            android.widget.Toast.LENGTH_LONG).show();
                    return;
                }
                org.telegram.ui.ActionBar.AlertDialog.Builder builder =
                        new org.telegram.ui.ActionBar.AlertDialog.Builder(context, getResourceProvider())
                                .setTitle(nabdhText(context, R.string.NabdhHFiles))
                                .setMessage(result.report())
                                .setPositiveButton(nabdhText(context, R.string.NabdhV1Close), null);
                if (result.sha256() != null) {
                    builder.setNeutralButton(nabdhText(context, R.string.NabdhShieldCompareChecksum),
                            (dialog, which) -> org.telegram.messenger.AndroidUtilities.runOnUIThread(
                                    () -> nabdhCompareFileChecksum(result.sha256())));
                }
                showDialog(builder.create());
            });
        });
    }

    private void nabdhCompareFileChecksum(String actual) {
        Context context = getParentActivity();
        if (context == null || isFinished || !isLastFragment()) return;
        android.widget.EditText input = new android.widget.EditText(context);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        input.setHint(nabdhText(context, R.string.NabdhShieldChecksumHint));
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        input.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(context, getResourceProvider())
                .setTitle(nabdhText(context, R.string.NabdhShieldCompareChecksum))
                .setView(input)
                .setNegativeButton(nabdhText(context, R.string.NabdhV1Cancel), null)
                .setPositiveButton(nabdhText(context, R.string.NabdhShieldCompareChecksum), (dialog, which) -> {
                    String expected = input.getText().toString();
                    int result = !org.telegram.ui.Components.NabdhFileGuard.isSha256(expected)
                            ? R.string.NabdhShieldChecksumInvalid
                            : org.telegram.ui.Components.NabdhFileGuard.matchesSha256(expected, actual)
                                    ? R.string.NabdhShieldChecksumMatch : R.string.NabdhShieldChecksumMismatch;
                    org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                        if (getParentActivity() != context || isFinished || !isLastFragment()) return;
                        showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(context, getResourceProvider())
                                .setTitle(nabdhText(context, R.string.NabdhShieldCompareChecksum))
                                .setMessage(nabdhText(context, result))
                                .setPositiveButton(nabdhText(context, R.string.NabdhV1Close), null)
                                .create());
                    });
                })
                .create());
    }

    private static org.telegram.ui.Components.NabdhFileGuard.LocalInspection nabdhInspectSelectedFile(
            android.content.ContentResolver resolver, android.net.Uri uri, boolean arabic) {
        String name = "";
        String mime = null;
        try (android.database.Cursor cursor = resolver.query(
                uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                name = cursor.getString(0);
            }
        } catch (RuntimeException ignored) {
            // Metadata is optional for a SAF provider.
        }
        try {
            mime = resolver.getType(uri);
        } catch (RuntimeException ignored) {
            // The header check also works without a declared MIME type.
        }
        try (java.io.InputStream input = resolver.openInputStream(uri)) {
            if (input == null) return null;
            return org.telegram.ui.Components.NabdhFileGuard.inspectSelectedStream(name, mime, input, arabic);
        } catch (java.io.IOException | RuntimeException error) {
            return null;
        }
    }

'''
replace("    private void addPrivacyControls(Context context, LinearLayout content) {",
        methods + "    private void addPrivacyControls(Context context, LinearLayout content) {",
        "hierarchy menu")

page.write_text(s, encoding="utf-8")

locales = {
    "values": {
        "NabdhHShieldOverview": "Local link and scam signals, manual file inspection, and limited checks when opening downloaded chat documents.",
        "NabdhHPrivacyOverview": "Privacy controls, native chat preview and Telegram scheduled messages.",
        "NabdhHProductivityOverview": "Use Message tools in a chat to review a message or save linked items. Catch Me Up uses unread messages already cached on this device.",
        "NabdhHLanguageOverview": "Telegram translation and an optional voice-message boost are available; advanced speech processing is still in development.",
        "NabdhHNetworkOverview": "Manage downloads, storage and proxy connections.",
        "NabdhHAppearanceOverview": "Personalize fonts and use Telegram's existing theme management.",
        "NabdhHStatusPending": "In development — not enabled",
        "NabdhHStatusDetails": "Open feature options",
        "NabdhHStatusPartial": "Gentle gain available · advanced processing pending",
        "NabdhHLinks": "Safe Link Preview",
        "NabdhHLinksDescription": "Paste a link or text to check local warning signs. A lack of warnings never guarantees safety.",
        "NabdhHFiles": "File Guardian",
        "NabdhHChooseFile": "Choose a file to inspect locally",
        "NabdhHFileError": "Could not read selected file; review its permissions.",
        "NabdhHFilesDescription": "Inspect a file manually. When you open a downloaded chat document, a recognized file header that conflicts with its extension may trigger a warning.",
        "NabdhHScam": "Scam warnings",
        "NabdhHScamDescription": "Paste text for local urgency, OTP, payment and support-impersonation indicators. No chats are read automatically.",
        "NabdhHPrivacyScreen": "Privacy Screen",
        "NabdhHPrivacyScreenDescription": "Control Android 13+ recent-app snapshots. Ordinary screenshots are unaffected.",
        "NabdhHScheduled": "Scheduled messages",
        "NabdhHScheduledDescription": "Use Telegram's native long-press Send menu to schedule messages.",
        "NabdhHPreview": "Smart Chat Preview",
        "NabdhHPreviewDescription": "Native Telegram chat preview: long-press a chat. Use the separate Mark as Read action explicitly; final server read-receipt behavior still requires device validation.",
        "NabdhHFocus": "Focus Lens",
        "NabdhHFocusDescription": "Extract tasks, dates, questions, decisions and links. Open Message tools on an eligible chat message to inspect its content and return to it.",
        "NabdhHWorkspace": "Message Workspace",
        "NabdhHWorkspaceDescription": "Create encrypted local notes and tasks. Message tools can link a new item or reminder to the original message.",
        "NabdhHCatchUp": "Catch Me Up",
        "NabdhHCatchUpDescription": "Review pasted text or tap to summarize unread messages already stored on this device, from up to 12 chats.",
        "NabdhHTranslation": "Translation",
        "NabdhHTranslationDescription": "Enable the Translate menu in language settings, then press and hold a message and choose Translate. Whole-chat translation depends on your Telegram account.",
        "NabdhHVoice": "Voice Clarity",
        "NabdhHVoiceDescription": "Optional gentle boost for voice messages is available below. Noise removal and advanced clarity DSP remain in development.",
        "NabdhHData": "Downloads and transfers",
        "NabdhHDataDescription": "Open the download tools and adjust large-file transfer speed.",
        "NabdhHProxy": "Proxy banner",
        "NabdhHProxyDescription": "Choose whether to show the proxy sponsor banner.",
        "NabdhHFonts": "Fonts, size and weight",
        "NabdhHFontsDescription": "Choose fonts and tune user-interface and chat text using existing NabdhGram typography controls.",
        "NabdhHThemes": "Glass themes and colors",
        "NabdhHThemesDescription": "Telegram's native theme manager supports built-in and .attheme themes. Use Telegram Appearance settings to change them; no duplicate theme engine is added.",
    },
    "values-ar": {
        "NabdhHShieldOverview": "مؤشرات محلية للروابط والاحتيال، وفحص يدوي للملفات، وفحص محدود عند فتح مستندات المحادثات المنزّلة.",
        "NabdhHPrivacyOverview": "إعدادات الخصوصية ومعاينة المحادثات الأصلية والرسائل المجدولة في Telegram.",
        "NabdhHProductivityOverview": "افتح أدوات الرسالة داخل المحادثة لتحليل رسالة أو حفظ عنصر مرتبط بها. يستخدم ملخص غير المقروء الرسائل المتاحة محليًا.",
        "NabdhHLanguageOverview": "ترجمة Telegram وتعزيز خفيف اختياري لصوت الرسائل متاحان؛ معالجة الصوت المتقدمة قيد التطوير.",
        "NabdhHNetworkOverview": "إدارة التنزيل والتخزين واتصالات الخادم الوسيط.",
        "NabdhHAppearanceOverview": "تخصيص الخطوط مع إدارة الثيمات الأصلية في Telegram.",
        "NabdhHStatusPending": "قيد التطوير — غير مفعّل",
        "NabdhHStatusDetails": "فتح خيارات الميزة",
        "NabdhHStatusPartial": "تعزيز خفيف متاح · المعالجة المتقدمة قيد التطوير",
        "NabdhHLinks": "معاينة الروابط الآمنة",
        "NabdhHLinksDescription": "ألصق رابطًا أو نصًا لفحص مؤشرات خطورة محلية؛ عدم وجود تحذير لا يعني أن الرابط آمن.",
        "NabdhHFiles": "حارس الملفات",
        "NabdhHChooseFile": "اختيار ملف لفحصه محليًا",
        "NabdhHFileError": "تعذر قراءة الملف المختار؛ تحقق من الأذونات.",
        "NabdhHFilesDescription": "يمكنك فحص ملف يدويًا. عند فتح مستند منزّل من محادثة، قد يظهر تحذير إذا تعارض توقيعُ الملف المعروف مع امتداده.",
        "NabdhHScam": "تحذيرات الاحتيال",
        "NabdhHScamDescription": "ألصق نصًا لاكتشاف مؤشرات استعجال وطلبات رموز التحقق والتحويلات وانتحال الدعم محليًا. لا تُقرأ المحادثات تلقائيًا.",
        "NabdhHPrivacyScreen": "شاشة الخصوصية",
        "NabdhHPrivacyScreenDescription": "التحكم في معاينات التطبيقات الأخيرة على Android 13 والأحدث دون تعطيل لقطات الشاشة العادية.",
        "NabdhHScheduled": "الرسائل المجدولة",
        "NabdhHScheduledDescription": "استخدم الضغط المطوّل على زر الإرسال لجدولة الرسائل من Telegram الأصلي.",
        "NabdhHPreview": "المعاينة الذكية للمحادثات",
        "NabdhHPreviewDescription": "معاينة Telegram الأصلية: اضغط مطولًا على المحادثة. خيار اعتبارها مقروءة مستقل، ولا تزال إيصالات القراءة بحاجة لاختبار نهائي على الجهاز.",
        "NabdhHFocus": "عدسة التركيز",
        "NabdhHFocusDescription": "استخرج المهام والتواريخ والأسئلة والقرارات والروابط. افتح أدوات الرسالة على رسالة مدعومة لتحليلها والعودة إليها.",
        "NabdhHWorkspace": "مساحة عمل الرسائل",
        "NabdhHWorkspaceDescription": "أنشئ ملاحظات ومهام محلية مشفّرة. من أدوات الرسالة يمكنك ربط عنصر أو تذكير بالرسالة الأصلية.",
        "NabdhHCatchUp": "ملخص ما فاتك",
        "NabdhHCatchUpDescription": "راجع النص الذي تلصقه أو اضغط لتلخيص الرسائل غير المقروءة المخزّنة على الجهاز في ما يصل إلى 12 محادثة.",
        "NabdhHTranslation": "الترجمة",
        "NabdhHTranslationDescription": "فعّل خيار إظهار الترجمة من إعدادات اللغة، ثم اضغط مطولًا على رسالة واختر ترجمة. إتاحة ترجمة المحادثة كاملة تعتمد على حساب Telegram.",
        "NabdhHVoice": "وضوح الصوت",
        "NabdhHVoiceDescription": "يتوفر أدناه تعزيز اختياري خفيف لصوت الرسائل. إزالة الضوضاء ومعالجة الوضوح المتقدمة قيد التطوير.",
        "NabdhHData": "التنزيل ونقل الملفات",
        "NabdhHDataDescription": "افتح أدوات التنزيل واضبط سرعة نقل الملفات الكبيرة.",
        "NabdhHProxy": "لافتة البروكسي",
        "NabdhHProxyDescription": "اختر ما إذا كنت تريد إظهار لافتة راعي البروكسي.",
        "NabdhHFonts": "الخطوط والحجم والوزن",
        "NabdhHFontsDescription": "اختيار الخطوط وتعديل حجم نصوص التطبيق والمحادثات عبر خيارات نبض جرام القائمة.",
        "NabdhHThemes": "ثيمات Glass والألوان",
        "NabdhHThemesDescription": "مدير ثيمات Telegram الأصلي يدعم الثيمات المدمجة وملفات .attheme. غيّرها من إعدادات المظهر، دون إنشاء محرك مكرر.",
    }
}

for locale, translations in locales.items():
    dest = root / "TMessagesProj/src/main/res" / locale / "nabdh_v1_hierarchy.xml"
    if dest.exists():
        raise SystemExit("V1 hierarchy resource already exists: " + str(dest))
    lines = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
    for key, value in translations.items():
        lines.append('    <string name="' + key + '">' +
                     escape(value).replace("'", "\\'") + '</string>')
    lines.append("</resources>")
    dest.write_text("\n".join(lines) + "\n", encoding="utf-8")
print("PASS: hierarchical NabdhGram settings, preserved Glass/privacy/fonts/opt-in V1 tools")
