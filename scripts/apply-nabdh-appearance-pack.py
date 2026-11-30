#!/usr/bin/env python3
"""Install functional Appearance/Language groups and licensed original icon variants.

This late overlay reuses Telegram theme and emoji paths;
the only new native integration is a safe notification smallIcon drawable swap.
"""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-appearance-pack.py TELEGRAM_SOURCE")
root = Path(sys.argv[1]).resolve()
ui = root / "TMessagesProj/src/main/java/org/telegram/ui"
source = Path(__file__).resolve().parents[1] / "overlay/java"

def once(body, old, replacement, label):
    if body.count(old) != 1:
        raise SystemExit(f"Appearance {label}: expected exactly one anchor, got {body.count(old)}")
    return body.replace(old, replacement, 1)

for src, dest in (
    ("NabdhAppearancePrefs.java", "Components/NabdhAppearancePrefs.java"),
    ("NabdhAppearancePickerActivity.java", "NabdhAppearancePickerActivity.java"),
):
    target = ui / dest
    if target.exists():
        raise SystemExit("Appearance overlay class collision: " + str(target))
    target.write_bytes((source / src).read_bytes())

manifest = root / "TMessagesProj/src/main/AndroidManifest.xml"
m = manifest.read_text(encoding="utf-8")
anchor = '        <activity android:name="org.telegram.ui.NabdhBrowserActivity"'
m = once(m, anchor,
    '''        <activity android:name="org.telegram.ui.NabdhAppearancePickerActivity"
                  android:exported="false"
                  android:theme="@android:style/Theme.Material.NoActionBar" />
''' + anchor, "private appearance picker activity")
manifest.write_text(m, encoding="utf-8")

from nabdh_icon_pack import install_icons
install_icons(root)
drawables = root / "TMessagesProj/src/main/res/drawable"

status = drawables / "nabdh_notification_symbol.xml"
if status.exists():
    raise SystemExit("Appearance status icon conflict")
status.write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<vector xmlns:android="http://schemas.android.com/apk/res/android" '
    'android:width="24dp" android:height="24dp" '
    'android:viewportWidth="24" android:viewportHeight="24">\n'
    '  <path android:pathData="M3,5 L21,5 L21,16 L16,16 L12,21 L8,16 L3,16 Z" '
    'android:fillColor="@android:color/transparent" '
    'android:strokeColor="#FFFFFFFF" android:strokeWidth="1.8" '
    'android:strokeLineJoin="round"/>\n'
    '  <path android:pathData="M7,13 L7,8 L10,13 L10,8 '
    'M17,9 C15,7 13,9 13,11 C13,14 17,14 17,11 L15,11" '
    'android:fillColor="@android:color/transparent" '
    'android:strokeColor="#FFFFFFFF" android:strokeWidth="1.7" '
    'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
    '</vector>\n', encoding="utf-8")

page = ui / "NabdhGramFeatureCategoryActivity.java"
s = page.read_text(encoding="utf-8")
entry = """        if (featureId == 0) {
            addNabdhFeatureMenu(context, content);
        }"""
replacement = """        if (featureId == 0 && titleRes == R.string.NabdhLanguageTitle) {
            nabdhAppearanceLanguageMenu(context, content);
        } else if (featureId == 0) {
            addNabdhFeatureMenu(context, content);
        }"""
s = once(s, entry, replacement, "appearance nested category routing")
anchor = "    private int nabdhCategoryDescription() {"
methods = r'''    private void nabdhAppearancePicker(Context context, String kind) {
        android.content.Intent intent = new android.content.Intent(context,
                NabdhAppearancePickerActivity.class);
        intent.putExtra(NabdhAppearancePickerActivity.EXTRA_KIND, kind);
        context.startActivity(intent);
    }

    private void nabdhAppearanceLanguageMenu(Context context, LinearLayout content) {
        org.telegram.ui.Components.NabdhCompactSettings.header(context, content,
                NabdhStrings.get(context, R.string.NabdhAppearanceTextIcons));
        nabdhFeatureRow(context, content, 601);
        org.telegram.ui.Components.NabdhCompactSettings.row(context, content,
                NabdhStrings.get(context, R.string.NabdhAppearanceIconPacks),
                NabdhStrings.get(context, R.string.NabdhAppearanceIconPacksInfo),
                R.drawable.nabdh_tool_browser,
                () -> nabdhAppearancePicker(context, NabdhAppearancePickerActivity.ICON_PACKS));
        org.telegram.ui.Components.NabdhCompactSettings.row(context, content,
                NabdhStrings.get(context, R.string.NabdhAppearanceEmojis),
                NabdhStrings.get(context, R.string.NabdhAppearanceEmojisInfo),
                R.drawable.settings_chat,
                () -> nabdhAppearancePicker(context, NabdhAppearancePickerActivity.EMOJI_SETS));
        org.telegram.ui.Components.NabdhCompactSettings.row(context, content,
                NabdhStrings.get(context, R.string.NabdhAppearanceNotification),
                NabdhStrings.get(context, R.string.NabdhAppearanceNotificationInfo),
                R.drawable.nabdh_alt_ai,
                () -> nabdhAppearancePicker(context,
                        NabdhAppearancePickerActivity.NOTIFICATION_ICON));

        org.telegram.ui.Components.NabdhCompactSettings.header(context, content,
                NabdhStrings.get(context, R.string.NabdhAppearanceThemesGroup));
        nabdhFeatureRow(context, content, 602);

        org.telegram.ui.Components.NabdhCompactSettings.header(context, content,
                NabdhStrings.get(context, R.string.NabdhAppearanceLanguageGroup));
        nabdhFeatureRow(context, content, 401);
        nabdhFeatureRow(context, content, 402);

        org.telegram.ui.Components.NabdhCompactSettings.header(context, content,
                NabdhStrings.get(context, R.string.NabdhAppearanceBackupGroup));
        nabdhFeatureRow(context, content, 603);
    }

'''
s = once(s, anchor, methods + anchor, "grouped appearance layout")
page.write_text(s, encoding="utf-8")

messages = {
    "values": {
        "NabdhAppearanceTextIcons": "Text and icons",
        "NabdhAppearanceIconPacks": "Icon style",
        "NabdhAppearanceIconPacksInfo": "Classic, Duotone, Linear or Nabdh Glass for all 21 NabdhGram settings and tool icons",
        "NabdhAppearanceEmojis": "Emoji set",
        "NabdhAppearanceEmojisInfo": "Original Telegram or Android system emojis",
        "NabdhAppearanceNotification": "Notification icon",
        "NabdhAppearanceNotificationInfo": "Independent monochrome status icon",
        "NabdhAppearanceThemesGroup": "Themes and colors",
        "NabdhAppearanceLanguageGroup": "Translation and voice",
        "NabdhAppearanceBackupGroup": "Settings backup",
    },
    "values-ar": {
        "NabdhAppearanceTextIcons": "النصوص والأيقونات",
        "NabdhAppearanceIconPacks": "حزم الأيقونات",
        "NabdhAppearanceIconPacksInfo": "الكلاسيكية، ثنائية اللون، الخطية أو نبض الزجاجية لجميع أيقونات الإعدادات والأدوات",
        "NabdhAppearanceEmojis": "حزم الإيموجي",
        "NabdhAppearanceEmojisInfo": "إيموجي Telegram الأصلي أو نظام Android",
        "NabdhAppearanceNotification": "أيقونة الإشعارات",
        "NabdhAppearanceNotificationInfo": "أيقونة مستقلة وأحادية اللون لشريط الحالة",
        "NabdhAppearanceThemesGroup": "الثيمات والألوان",
        "NabdhAppearanceLanguageGroup": "الترجمة والصوت",
        "NabdhAppearanceBackupGroup": "نسخ الإعدادات",
    }
}
for locale, names in messages.items():
    resource = root / "TMessagesProj/src/main/res" / locale / "nabdh_appearance_pack.xml"
    if resource.exists():
        raise SystemExit("Appearance resource already exists: " + str(resource))
    lines = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
    for name, value in names.items():
        # AAPT parses apostrophes/backslashes after XML parsing; xml.sax.escape
        # alone leaves Telegram's... invalid in Android string resources.
        android_value = value.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"')
        lines.append(f'    <string name="{name}">{escape(android_value)}</string>')
    resource.write_text("\n".join(lines + ["</resources>", ""]), encoding="utf-8")

notification = root / "TMessagesProj/src/main/java/org/telegram/messenger/NotificationsController.java"
n = notification.read_text(encoding="utf-8")
old = ".setSmallIcon(R.drawable.notification)"
if n.count(old) != 3:
    raise SystemExit(f"Appearance notification builders: expected 3, got {n.count(old)}")
n = n.replace(old,
    ".setSmallIcon(org.telegram.ui.Components.NabdhAppearancePrefs.notificationIcon("
    "ApplicationLoader.applicationContext))")
notification.write_text(n, encoding="utf-8")
print("PASS: functional grouped appearance choices, four complete icon styles, "
      "built-in app icons and dynamic notification icon")
