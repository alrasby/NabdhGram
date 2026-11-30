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

# Nabdh Glass: only the functional glyph, with no backing tile, surrounding
# frame, pulse ribbon or ornament. Real gradients on API 24+; API 23 gets
# a lightweight two-tone vector fallback. Stable resource IDs keep upgrades safe.
glass_glyphs = {
    "shield": [("fill", "M12,2.5 L21,6 L20,13 Q19,18 12,22 Q5,18 4,13 L3,6 Z", 0),
               ("detail", "M7.8,12 L10.7,15 L16.5,8.8", 2.0)],
    "privacy": [("stroke", "M2.8,12 Q12,1.2 21.2,12 Q12,22.8 2.8,12 Z", 2.7),
                ("fill", "M12,8 A4,4 0 1,0 12,16 A4,4 0 1,0 12,8 Z", 0),
                ("detail", "M4,20 L20,4", 1.8)],
    "productivity": [("fill", "M5.5,2.5 L15,2.5 L20,7.5 L20,19.5 Q20,21 18.5,21 L5.5,21 Q4,21 4,19.5 L4,4 Q4,2.5 5.5,2.5 Z", 0),
                     ("detail", "M15,3.8 L15,8 L19,8 M7.5,12 L10,14.5 L15,10 M7.5,17.5 L16.5,17.5", 1.5)],
    "language": [("fill", "M3,3 L15,3 Q17,3 17,5 L17,12 Q17,14 15,14 L8,14 L4,17 L4,14 Q2,14 2,12 L2,5 Q2,3 3,3 Z", 0),
                 ("stroke", "M19,8 L20,8 Q22,8 22,10 L22,17 Q22,19 20,19 L19,19 L19,21 L15,18 L11,18 Q10,18 10,16", 2.1),
                 ("detail", "M6,10 L9,6 L12,10 M7,9 L11,9", 1.3)],
    "network": [("stroke", "M3,15 L7,15 L10,6 L14,19 L17,10 L21,10", 2.9),
                ("fill", "M3,13 A2,2 0 1,0 3,17 A2,2 0 1,0 3,13 Z M21,8 A2,2 0 1,0 21,12 A2,2 0 1,0 21,8 Z", 0)],
    "ai": [("fill", "M12,2 L15.1,8.9 L22,12 L15.1,15.1 L12,22 L8.9,15.1 L2,12 L8.9,8.9 Z", 0),
           ("detail", "M12,7 L12,17 M7,12 L17,12", 1.5)],
    "browser": [("stroke", "M12,2.8 A9.2,9.2 0 1,0 12,21.2 A9.2,9.2 0 1,0 12,2.8 Z", 2.7),
                ("fill", "M17,7 L14.5,14.5 L7,17 L9.5,9.5 Z", 0),
                ("detail", "M10,14 L14,10", 1.2)],
    "camera": [("fill", "M4,7 L7,7 L9,4 L15,4 L17,7 L20,7 Q22,7 22,9 L22,19 Q22,21 20,21 L4,21 Q2,21 2,19 L2,9 Q2,7 4,7 Z", 0),
               ("detail", "M12,9 A4.5,4.5 0 1,0 12,18 A4.5,4.5 0 1,0 12,9 Z M18.5,10 L19,10", 1.7)],
    "feed": [("fill", "M5,2.5 L19,2.5 Q20.5,2.5 20.5,4 L20.5,20 Q20.5,21.5 19,21.5 L5,21.5 Q3.5,21.5 3.5,20 L3.5,4 Q3.5,2.5 5,2.5 Z", 0),
             ("detail", "M7,6.5 L11,6.5 L11,11 L7,11 Z M14,7 L17,7 M14,10.5 L17,10.5 M7,14.5 L17,14.5 M7,18 L17,18", 1.45)],
    "lock": [("stroke", "M6.5,10 L6.5,7.5 A5.5,5.5 0 0,1 17.5,7.5 L17.5,10", 3.0),
             ("fill", "M6,10 L18,10 Q20.5,10 20.5,12.5 L20.5,19 Q20.5,21.5 18,21.5 L6,21.5 Q3.5,21.5 3.5,19 L3.5,12.5 Q3.5,10 6,10 Z", 0),
             ("detail", "M12,14 L12,17.5", 2.5)],
    "swipe": [("stroke", "M3.5,8 L19.5,8 M15.5,4 L19.5,8 L15.5,12 M20.5,16 L4.5,16 M8.5,12 L4.5,16 L8.5,20", 2.8),
              ("detail", "M5,8 L8,8 M16,16 L19,16", 1.0)],
}
if set(glass_glyphs) != set(vectors):
    raise SystemExit("Nabdh Glass icon inventory mismatch")
glass_header = ('<?xml version="1.0" encoding="utf-8"?>\n'
    '<vector xmlns:android="http://schemas.android.com/apk/res/android" '
    'xmlns:aapt="http://schemas.android.com/aapt" android:width="24dp" android:height="24dp" '
    'android:viewportWidth="24" android:viewportHeight="24">\n')
# Medium teal endpoints retain legibility on both light and dark backgrounds.
glass_colors = ("#FFB8E3E6", "#FF69BFC5", "#FF237F8B")
glass_v24 = drawables.parent / "drawable-v24"
glass_v24.mkdir(exist_ok=True)
for name, parts in glass_glyphs.items():
    for gradient, folder in ((False, drawables), (True, glass_v24)):
        file = folder / ("nabdh_pulse_glass_" + name + ".xml")
        if file.exists():
            raise SystemExit("Nabdh Glass vector conflict: " + str(file))
        lines = [glass_header]
        for role, path, width in parts:
            attrs = '  <path android:pathData="' + path + '"'
            if role != "fill":
                attrs += (' android:fillColor="@android:color/transparent"'
                          ' android:strokeWidth="' + str(width) + '"'
                          ' android:strokeLineCap="round" android:strokeLineJoin="round"')
            color_attr = "fillColor" if role == "fill" else "strokeColor"
            if role == "detail":
                lines.append(attrs + ' android:strokeColor="#FFF2FCFC"/>\n')
            elif gradient:
                lines.append(attrs + '>\n'
                    '    <aapt:attr name="android:' + color_attr + '">\n'
                    '      <gradient android:type="linear" android:startX="2" android:startY="2"'
                    ' android:endX="21" android:endY="22">\n'
                    '        <item android:offset="0.0" android:color="' + glass_colors[0] + '"/>\n'
                    '        <item android:offset="0.48" android:color="' + glass_colors[1] + '"/>\n'
                    '        <item android:offset="1.0" android:color="' + glass_colors[2] + '"/>\n'
                    '      </gradient>\n    </aapt:attr>\n  </path>\n')
            else:
                lines.append(attrs + ' android:' + color_attr + '="#FF469DA8"/>\n')
        file.write_text("".join(lines) + '</vector>\n', encoding="utf-8")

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
        "NabdhAppearanceIconPacksInfo": "Classic, Duotone, Linear, Bold or Nabdh Glass for NabdhGram tools",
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
        "NabdhAppearanceIconPacksInfo": "الكلاسيكية، ثنائية اللون، الخطية، المصمتة أو نبض الزجاجية لأدوات نبض جرام",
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
