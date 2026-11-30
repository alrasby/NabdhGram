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

vectors = {
    # Original filled + stroke artwork; no external/restricted icon pack assets.
    "shield": ("M12,2 L21,6 L20,14 L12,22 L4,14 L3,6 Z", "M8,12 L11,15 L16,9"),
    "privacy": ("M12,3 C7,3 4,6 4,11 L4,17 L8,21 L16,21 L20,17 L20,11 C20,6 17,3 12,3 Z", "M9,12 L12,15 L16,10"),
    "productivity": ("M3,5 L10,5 L12,8 L21,8 L21,20 L3,20 Z", "M6,12 L18,12 M6,16 L15,16"),
    "language": ("M4,4 L20,4 L20,20 L4,20 Z", "M7,9 L17,9 M12,6 L12,18 M8,15 L16,15"),
    "network": ("M3,5 C8,2 16,2 21,5 L21,19 C16,22 8,22 3,19 Z", "M6,10 L18,10 M6,14 L18,14 M12,6 L12,18"),
    "ai": ("M12,2 L17,5 L20,10 L20,15 L16,20 L8,20 L4,15 L4,10 L7,5 Z", "M9,10 L15,10 M9,14 L15,14"),
    "browser": ("M12,2 C6,2 2,6 2,12 C2,18 6,22 12,22 C18,22 22,18 22,12 C22,6 18,2 12,2 Z", "M3,12 L21,12 M12,3 L12,21 M6,6 L18,18"),
    "camera": ("M4,7 L7,7 L9,4 L15,4 L17,7 L20,7 L20,20 L4,20 Z", "M8,13 C8,7 16,7 16,13 C16,19 8,19 8,13 Z"),
    "feed": ("M5,3 L19,3 L19,21 L5,21 Z", "M8,7 L16,7 M8,11 L16,11 M8,15 L16,15"),
    "lock": ("M5,11 L19,11 L19,21 L5,21 Z", "M8,11 L8,8 C8,1 16,1 16,8 L16,11 M12,14 L12,18"),
    "swipe": ("M3,9 L20,9 L16,5 M20,9 L16,13", "M21,16 L4,16 L8,12 M4,16 L8,20"),
}
drawables = root / "TMessagesProj/src/main/res/drawable"
for name, (filled, stroke) in vectors.items():
    file = drawables / ("nabdh_alt_" + name + ".xml")
    if file.exists():
        raise SystemExit("Appearance vector conflict: " + str(file))
    file.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" '
        'android:width="24dp" android:height="24dp" '
        'android:viewportWidth="24" android:viewportHeight="24">\n'
        '  <path android:pathData="' + filled + '" '
        'android:fillColor="#FFFFFFFF" android:fillAlpha="0.22" '
        'android:strokeColor="#FFFFFFFF" android:strokeWidth="1.2" '
        'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
        '  <path android:pathData="' + stroke + '" '
        'android:fillColor="@android:color/transparent" '
        'android:strokeColor="#FFFFFFFF" android:strokeWidth="1.8" '
        'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
        '</vector>\n', encoding="utf-8")

# Two additional original sets reuse the SAME 11 vetted glyph geometries,
# with distinctly rendered strokes. Vectors tint to the current Glass theme
# through NabdhCompactSettings, so they add only a few kilobytes to the APK.
for style, fill_alpha, outer_width, detail_width in (
    ("linear", "0.00", "1.65", "1.55"),   # airy rounded single-line glyphs
    ("bold", "0.48", "2.35", "2.55"),     # confident soft-filled glyphs
):
    for name, (shape, detail) in vectors.items():
        file = drawables / ("nabdh_" + style + "_" + name + ".xml")
        if file.exists():
            raise SystemExit("Appearance style conflict: " + str(file))
        file.write_text(
            '<?xml version="1.0" encoding="utf-8"?>\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android" '
            'android:width="24dp" android:height="24dp" '
            'android:viewportWidth="24" android:viewportHeight="24">\n'
            '  <path android:pathData="' + shape + '" '
            'android:fillColor="#FFFFFFFF" android:fillAlpha="' + fill_alpha + '" '
            'android:strokeColor="#FFFFFFFF" android:strokeWidth="' + outer_width + '" '
            'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
            '  <path android:pathData="' + detail + '" '
            'android:fillColor="@android:color/transparent" '
            'android:strokeColor="#FFFFFFFF" android:strokeWidth="' + detail_width + '" '
            'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
            '</vector>\n', encoding="utf-8")

# Nabdh Pulse Glass: distinct glyph geometry, not a restyled copy of the
# original 11 paths. One rounded square uses a silver upper-left edge,
# turquoise lower-right edge and a small integrated pulse notch. Fixed
# signature colors are intentionally retained by the icon renderer.
pulse_glyphs = {
    "shield": "M12,5 L17.5,7.4 L17,12.7 Q16.6,15.5 12,18 Q7.4,15.5 7,12.7 L6.5,7.4 Z M9,11.8 L11.2,14 L15,9.5",
    "privacy": "M6,12 Q12,5.5 18,12 Q12,18.5 6,12 Z M10,12 A2,2 0 1,0 14,12 A2,2 0 1,0 10,12 M6,18 L18,6",
    "productivity": "M7,6 L15,6 L18,9 L18,18 L7,18 Z M15,6 L15,9 L18,9 M9.5,12 L11,13.5 L14,10.5 M9.5,16 L15.5,16",
    "language": "M6,7 L14,7 L14,14 L10,14 L7,17 L7,14 L6,14 Z M9,10 L11,10 M16,10 L19,10 L19,17 L16,17 L14,19 L14,16 M16,13 L17,13",
    "network": "M5.5,13 L8.5,13 L10,9 L13,16 L15,10 L18.5,10 M6,17 L6,17.1 M18,6 L18,6.1",
    "ai": "M12,5 L14.2,9.8 L19,12 L14.2,14.2 L12,19 L9.8,14.2 L5,12 L9.8,9.8 Z M16.5,5.5 L18.5,7.5 M18.5,5.5 L16.5,7.5",
    "browser": "M12,5 A7,7 0 1,0 12,19 A7,7 0 1,0 12,5 M15.5,8.5 L13.5,13.5 L8.5,15.5 L10.5,10.5 Z",
    "camera": "M5.5,9 L8.5,9 L10,6.5 L14,6.5 L15.5,9 L18.5,9 L18.5,17.5 L5.5,17.5 Z M9,13 A3,3 0 1,0 15,13 A3,3 0 1,0 9,13 M16.8,10.7 L16.8,10.8",
    "feed": "M6,6 L18,6 L18,18 L6,18 Z M8.5,9 L11,9 L11,12 L8.5,12 Z M13.5,9.5 L15.5,9.5 M13.5,12 L15.5,12 M8.5,15 L15.5,15",
    "lock": "M7,11 L17,11 L17,18 L7,18 Z M9,11 L9,8 A3,3 0 0,1 15,8 L15,11 M12,13.5 L12,16",
    "swipe": "M6,9 L15,9 L12,6 M15,9 L12,12 M18,15 L9,15 L12,12 M9,15 L12,18",
}
if set(pulse_glyphs) != set(vectors):
    raise SystemExit("Pulse Glass icon inventory mismatch")
pulse_surface = "M1.8,7 Q1.8,1.8 7,1.8 L17,1.8 Q22.2,1.8 22.2,7 L22.2,17 Q22.2,22.2 17,22.2 L7,22.2 Q1.8,22.2 1.8,17 Z"
pulse_silver_edge = "M1.8,12 L1.8,7 Q1.8,1.8 7,1.8 L13.5,1.8 L15,1.8 L16,3.5 L17,1.8 Q22.2,1.8 22.2,7 L22.2,8"
pulse_teal_edge = "M22.2,8 L22.2,17 Q22.2,22.2 17,22.2 L7,22.2 Q1.8,22.2 1.8,17 L1.8,12"
for name, glyph in pulse_glyphs.items():
    file = drawables / ("nabdh_pulse_glass_" + name + ".xml")
    if file.exists():
        raise SystemExit("Pulse Glass vector conflict: " + str(file))
    file.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" '
        'android:width="24dp" android:height="24dp" '
        'android:viewportWidth="24" android:viewportHeight="24">\n'
        '  <path android:pathData="' + pulse_surface + '" android:fillColor="#FF123E49"/>\n'
        '  <path android:pathData="' + pulse_silver_edge + '" android:fillColor="@android:color/transparent" '
        'android:strokeColor="#FFD5EFF1" android:strokeWidth="0.9" '
        'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
        '  <path android:pathData="' + pulse_teal_edge + '" android:fillColor="@android:color/transparent" '
        'android:strokeColor="#FF009AA6" android:strokeWidth="0.9" '
        'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
        '  <path android:pathData="' + glyph + '" android:fillColor="@android:color/transparent" '
        'android:strokeColor="#FFE5FCFF" android:strokeWidth="1.45" '
        'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
        '</vector>\n', encoding="utf-8")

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
        "NabdhAppearanceIconPacksInfo": "Classic, Duotone, Linear, Bold or Pulse Glass for NabdhGram tools",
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
        "NabdhAppearanceIconPacksInfo": "الكلاسيكية، ثنائية اللون، الخطية، المصمتة أو زجاج النبض لأدوات نبض جرام",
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
print("PASS: functional grouped appearance choices, five real icon styles, "
      "built-in app icons and dynamic notification icon")
