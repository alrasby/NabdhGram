#!/usr/bin/env python3
"""Expose native dictation settings and optional location display controls."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

project = Path(sys.argv[1]) / "TMessagesProj"
main = project / "src/main"
java = main / "java/org/telegram"
overlay = Path(__file__).resolve().parents[1] / "overlay/java"


def replace(path, anchor, replacement):
    text = path.read_text(encoding="utf-8")
    if text.count(anchor) != 1:
        raise SystemExit(f"{path.name}: expected one maps/speech anchor: {anchor[:90]}")
    path.write_text(text.replace(anchor, replacement, 1), encoding="utf-8")


for relative in ("ui/NabdhOpenMapActivity.java", "messenger/NabdhMapPreviews.java"):
    target = java / relative
    target.write_bytes((overlay / target.name).read_bytes())

replace(project / "build.gradle", "    implementation 'com.google.mlkit:language-id:17.0.6'",
        "    implementation 'org.maplibre.gl:android-sdk-opengl:13.1.0'\n"
        "    implementation 'com.google.mlkit:language-id:17.0.6'")

settings = java / "ui/NabdhGramFeatureCategoryActivity.java"
language = "        } else if (titleRes == R.string.NabdhLanguageTitle) {\n"
replace(settings, language, language + """            nabdhV1Button(context, content, R.string.NabdhSpeechTitle, () -> {
                org.telegram.ui.Dictation.SpeechSettingsActivity screen =
                        new org.telegram.ui.Dictation.SpeechSettingsActivity();
                screen.setCurrentAccount(getCurrentAccount());
                presentFragment(screen);
            });
""")
network = "            nabdhFeatureRow(context, content, 501);"
replace(settings, network, network + """
            nabdhV1Button(context, content, R.string.NabdhMapPreviewsTitle, () -> {
                int account = getCurrentAccount();
                int selected = org.telegram.messenger.NabdhMapPreviews.preference(account);
                String[] options = {
                        nabdhText(context, R.string.NabdhMapPreviewDefault), "Telegram", "Google", "Yandex",
                        nabdhText(context, R.string.NabdhMapPreviewOff)
                };
                CharSequence[] rows = new CharSequence[options.length];
                for (int i = 0; i < options.length; i++) rows[i] = (selected == i ? "✓  " : "") + options[i];
                showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(context, getResourceProvider())
                        .setTitle(nabdhText(context, R.string.NabdhMapPreviewsTitle))
                        .setMessage(nabdhText(context, R.string.NabdhMapPreviewsExplanation))
                        .setItems(rows, (dialog, which) ->
                                org.telegram.messenger.NabdhMapPreviews.setPreference(account, which))
                        .setNegativeButton(nabdhText(context, R.string.NabdhV1Close), null)
                        .create());
            });""")

location = java / "ui/LocationActivity.java"
hybrid = "    private final static int map_list_menu_hybrid = 4;"
replace(location, hybrid, hybrid + "\n    private static final int NABDH_OPEN_MAP = 11050;")
action = "                } else if (id == open_in) {"
replace(location, action, """                } else if (id == NABDH_OPEN_MAP && nabdhCanOpenMap()) {
                    TLGen_GeoPoint point = messageObject.messageOwner.media.geo;
                    NabdhOpenMapActivity fragment = new NabdhOpenMapActivity(point.lat, point._long);
                    fragment.setCurrentAccount(currentAccount);
                    presentFragment(fragment);
""" + action)
menu = "        mapTypeButton.setContentDescription(getString(R.string.AccDescrMoreOptions));"
replace(location, menu, """        if (nabdhCanOpenMap()) {
            mapTypeButton.addSubItem(NABDH_OPEN_MAP, R.drawable.msg_map,
                    NabdhStrings.get(context, R.string.NabdhOpenMapTitle));
        }
""" + menu)
anchor = "    private final static int open_in = 1;"
replace(location, anchor, """    private boolean nabdhCanOpenMap() {
        if (messageObject == null || (int) messageObject.getDialogId() == 0
                || !messageObject.canForwardMessage() || messageObject.isLiveLocation()
                || getContext() == null || messageObject.messageOwner.media == null
                || org.telegram.ui.Components.NabdhChatLock.isLocked(getContext(), currentAccount,
                        messageObject.getDialogId())) return false;
        TLGen_GeoPoint point = messageObject.messageOwner.media.geo;
        return point != null && !(point instanceof TLGen_GeoPoint_geoPointEmpty)
                && Math.abs(point.lat) <= 85.051129 && Math.abs(point._long) <= 180;
    }

""" + anchor)

cell = java / "ui/Cells/ChatMessageCell.java"
replace(cell, "            if (object.messageOwner.media instanceof TLRPC.TL_messageMediaGeoLive) {",
        """            if ((int) object.getDialogId() != 0) {
                int displayProvider = org.telegram.messenger.NabdhMapPreviews.provider(object,
                        MessagesController.getInstance(object.currentAccount).mapProvider);
                if (displayProvider != location.currentMapProvider) return true;
                provider = displayProvider;
            }
            if (object.messageOwner.media instanceof TLRPC.TL_messageMediaGeoLive) {""")
replace(cell, "                    } else {\n                        provider = -1;\n                    }\n\n"
              "                    if (MessageObject.getMedia(messageObject.messageOwner) instanceof TLRPC.TL_messageMediaGeoLive) {",
        """                    } else {
                        provider = org.telegram.messenger.NabdhMapPreviews.provider(messageObject, -1);
                    }

                    if (MessageObject.getMedia(messageObject.messageOwner) instanceof TLRPC.TL_messageMediaGeoLive) {""")
replace(cell, "location.currentMapProvider = MessagesController.getInstance(messageObject.currentAccount).mapProvider;",
        """location.currentMapProvider = org.telegram.messenger.NabdhMapPreviews.provider(messageObject,
                                MessagesController.getInstance(messageObject.currentAccount).mapProvider);""")

strings = {
    "NabdhSpeechTitle": ("Dictation and speech models", "الإملاء ونماذج التعرّف على الكلام"),
    "NabdhMapPreviewsTitle": ("Location previews in chats", "معاينات المواقع في المحادثات"),
    "NabdhMapPreviewsExplanation": (
        "External preview providers receive the coordinates of shared locations. Your secret-chat map setting is separate.",
        "يتلقى مزوّدو المعاينة الخارجيون إحداثيات المواقع المشتركة. إعداد خرائط المحادثات السرية مستقل."),
    "NabdhMapPreviewDefault": ("App default", "الإعداد الافتراضي للتطبيق"),
    "NabdhMapPreviewOff": ("Hide previews", "إخفاء المعاينات"),
    "NabdhOpenMapTitle": ("Open with OpenFreeMap", "فتح عبر OpenFreeMap"),
    "NabdhOpenMapUnavailable": ("Could not open the map. Go back to use the default map.", "تعذّر فتح الخريطة. ارجع لاستخدام الخريطة الافتراضية."),
}
for index, locale in enumerate(("values", "values-ar")):
    rows = "\n".join(f'    <string name="{key}">{escape(value[index])}</string>' for key, value in strings.items())
    (main / "res" / locale / "nabdh_maps_speech.xml").write_text(
        f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n{rows}\n</resources>\n', encoding="utf-8")
