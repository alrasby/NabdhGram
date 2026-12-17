#!/usr/bin/env python3
"""Generated-native appearance acceptance checks; no fake packs or emoji choices."""
import re
import sys
from pathlib import Path
import xml.etree.ElementTree as ET
from nabdh_icon_pack import ICON_INVENTORY, verify_inventory

if len(sys.argv) != 2:
    raise SystemExit("Usage: check-nabdh-appearance-pack.py TELEGRAM_SOURCE")
root = Path(sys.argv[1]).resolve() / "TMessagesProj/src/main"
java = root / "java/org/telegram"
ui = java / "ui"
page = (ui / "NabdhGramFeatureCategoryActivity.java").read_text(encoding="utf-8")
picker = (ui / "NabdhAppearancePickerActivity.java").read_text(encoding="utf-8")
prefs = (ui / "Components/NabdhAppearancePrefs.java").read_text(encoding="utf-8")
renderer = (ui / "Components/NabdhCompactSettings.java").read_text(encoding="utf-8")
notifications = (java / "messenger/NotificationsController.java").read_text(encoding="utf-8")
manifest = (root / "AndroidManifest.xml").read_text(encoding="utf-8")

def check(condition, description):
    if not condition: raise SystemExit("FAIL: appearance " + description)

check('android:name="org.telegram.ui.NabdhAppearancePickerActivity"' in manifest and
      'android:exported="false"' in
      manifest.split('android:name="org.telegram.ui.NabdhAppearancePickerActivity"')[1].split("/>")[0],
      "native picker must remain an unexported internal screen")
check("nabdhAppearanceLanguageMenu(context, content);" in page and
      "titleRes == R.string.NabdhLanguageTitle" in page and
      "nabdhFeatureRow(context, content, 601);" in page and
      "nabdhFeatureRow(context, content, 602);" in page and
      "nabdhFeatureRow(context, content, 603);" in page,
      "Appearance/Language must group existing live fonts, themes and backup")
check("R.string.NabdhAppearanceLauncher" not in page and
      "R.string.NabdhAppearanceLanguageInfo" not in page and
      "if (id == 401)" in page and
      "new NabdhTranslationSettingsActivity()" in page and
      "presentFragment(translator);" in page,
      "hide redundant app icon/language rows and open the Translator directly")
check("NabdhAppearancePickerActivity.ICON_PACKS" in page and
      "NabdhAppearancePickerActivity.EMOJI_SETS" in page and
      "NabdhAppearancePickerActivity.NOTIFICATION_ICON" in page,
      "all three new selection screens must be reachable")
check("NabdhCompactSettings.header(context, content," in page and
      "NabdhAppearanceTextIcons" in page and "NabdhAppearanceThemesGroup" in page and
      "NabdhAppearanceLanguageGroup" in page and
      "NabdhAppearanceBackupGroup" in page,
      "visual section grouping is incomplete")
check("NabdhEmojiPacks" not in picker and
      "Twemoji" not in picker and "OpenMoji" not in picker and
      "SharedConfig.useSystemEmoji = useSystem;" in picker and
      "SharedConfig.saveConfig();" in picker and
      "Emoji.invalidateUiRunnable.run();" in picker and
      "Emoji.replaceEmoji(" in picker and
      "Build.MANUFACTURER" not in picker,
      "native Telegram/system emoji picker and preview; no obsolete packs")
check("NabdhAppearancePrefs.iconStyle(this)" in picker and
      all('NabdhAppearancePrefs.' + name + '.equals(style)' in picker
          for name in ("CLASSIC", "DUOTONE", "LINEAR", "NABDH_GLASS")) and
      all('NabdhAppearancePrefs.setIconStyle(this, NabdhAppearancePrefs.' + name + ')' in picker
          for name in ("CLASSIC", "DUOTONE", "LINEAR", "NABDH_GLASS")) and
      "NabdhAppearancePrefs.icon(context, icon)" in renderer and
      "onWindowVisibilityChanged(int visibility)" in renderer and
      '"nabdh_duotone"' in prefs and '"icon_style"' in prefs,
      "all four icon packs must apply, persist and refresh across existing settings")
check("nbdh_" not in picker and "nabdh_appearance_packs_v1" in prefs,
      "appearance options must use local scoped persistence")
check("NabdhAppearancePrefs.notificationIcon(" in notifications and
      notifications.count("NabdhAppearancePrefs.notificationIcon(") == 3 and
      ".setSmallIcon(R.drawable.notification)" not in notifications and
      "nabdhRefreshLockedNotifications()" in picker,
      "status icon selection must modify all native builders without read receipts")
check("return useNabdhNotification(context)" in prefs and
      "R.drawable.notification;" in prefs,
      "default existing notification icon must remain unchanged")
check('local("Nabdh Glass",' in picker and 'Nabdh Pulse Glass' not in picker and
      'NABDH_GLASS = "pulse_glass"' in prefs,
      "Nabdh Glass display name and compatible preference key")
check("Telegram's own navigation icons remain unchanged" in picker,
      "scope of first-party icon pack must be disclosed")
verify_inventory(root)
hub = (ui / "NabdhGramSettingsActivity.java").read_text(encoding="utf-8")
# Discover actual source resources independently of the registry generator.
used = set(re.findall(r"R\.drawable\.((?:settings_|nabdh_alt_|nabdh_tool_)\w+)", hub + "\n" + page))
expected = {original for original, _ in ICON_INVENTORY}
check(used == expected, "settings source coverage mismatch: missing " + str(expected - used) +
      ", unregistered " + str(used - expected))
check("NabdhIconRegistry.resolve(iconStyle(context), original)" in prefs and
      "NabdhIconRegistry.isGlass(resource)" in prefs and
      "NabdhIconRegistry.originals()" in picker and
      "NabdhCompactSettings.rowFixedIcon(" in picker and "resolveStyle ?" in renderer and
      "NabdhAppearancePrefs.BOLD" not in picker and "Nabdh Bold" not in picker and
      'public static final String BOLD' not in prefs,
      "central registry, correct fixed picker samples, complete preview and removal of Bold")
check("image.clearColorFilter();" in prefs and "image.setColorFilter(accent);" in prefs and
      "NabdhAppearancePrefs.applyIconTint(this, current, accent);" in renderer and
      "NabdhAppearancePrefs.applyIconTint(image, current," in picker,
      "Nabdh Glass signature colors must survive initial render, refresh and preview")
notification_icon = root / "res/drawable/nabdh_notification_symbol.xml"
check(notification_icon.exists() and ET.parse(notification_icon).getroot().tag == "vector",
      "no valid local status-bar icon")
for language in ("values","values-ar"):
    f = root / "res" / language / "nabdh_appearance_pack.xml"
    check(f.exists(), "appearance strings absent in " + language)
    nodes = list(ET.parse(f).getroot())
    labels = {node.get("name"): node.text for node in nodes}
    expected = {
        "NabdhAppearance" + suffix for suffix in (
            "TextIcons", "IconPacks", "IconPacksInfo", "Emojis", "EmojisInfo",
            "Notification", "NotificationInfo", "ThemesGroup", "LanguageGroup", "BackupGroup",
        )
    }
    check(set(labels) == expected and len(nodes) == len(expected) and
          all(value for value in labels.values()), "incorrect " + language + " label list")
    check(all(not re.search(r"(?<!\\)'", value) for value in labels.values()),
          "Android AAPT requires escaped apostrophes in generated strings")
check("AlarmManager" not in picker and "READ_CONTACTS" not in picker and
      "sendMessage(" not in picker,
      "appearance screen cannot monitor chats or trigger send operations")
print("PASS: Appearance/Language, native Telegram/Android emoji, four icon styles "
      "(21 originals plus 63 real first-party vectors) and native notification variants")
