#!/usr/bin/env python3
"""Regression gate for truly grouped, native-locale NabdhGram settings."""
from pathlib import Path
import xml.etree.ElementTree as ET
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: check-nabdh-compact-settings.py TELEGRAM_SOURCE")
root = Path(sys.argv[1]) / "TMessagesProj/src/main"
ui = root / "java/org/telegram/ui"
hub = (ui / "NabdhGramSettingsActivity.java").read_text(encoding="utf-8")
page = (ui / "NabdhGramFeatureCategoryActivity.java").read_text(encoding="utf-8")
renderer = (ui / "Components/NabdhCompactSettings.java").read_text(encoding="utf-8")
def check(ok, reason):
    if not ok: raise SystemExit("FAIL: compact UI " + reason)

check(hub.count("section(context, content, R.string.") == 7,
      "native seven category source routes were lost")
check("NabdhCompactSettings.row(context, parent" in hub and
      "NabdhDynamicAccent.accent(" in hub and
      "NabdhStrings.get(context, titleRes)" in hub,
      "main settings lost native grouped cards / Monet / app language")
route_checks = {
    "grouped_renderer": "NabdhCompactSettings.row(" in page,
    "browser": "NabdhExpandedBrowser" in page,
    "channel_feed": "NabdhExpandedChannelFeed" in page,
    "chat_lock": "NabdhChatLockTitle" in page,
    "locale": "NabdhStrings.get(context, label)" in page,
}
check(all(route_checks.values()),
      "grouped tool route missing: " + repr(route_checks))
appearance = "section(context, content, R.string.NabdhAppearanceTitle, R.string.NabdhAppearanceExplanation);"
language = "section(context, content, R.string.NabdhLanguageTitle, R.string.NabdhLanguageExplanation);"
check(appearance + "\n        " + language in hub and
      "if (titleRes == R.string.NabdhAppearanceTitle) return;" not in hub and
      "nabdhAppearanceMenu(context, content);" in page,
      "Appearance and Language must have consecutive, separate cards")
check("nabdhFeatureRow(context, content, 202);\n            nabdhExpandedButton(context, content, R.string.NabdhChatLockTitle," in page,
      "Chat locks must immediately follow Scheduled messages")
check("nabdhExpandedButton(context, content, R.string.NabdhExpandedSwipes" not in page,
      "duplicate Swipe Actions option must not be shown in NabdhGram settings")
check("setIsSearchField(true)" in hub and "NabdhSearchText.normalize(query)" in hub and
      "presentFragment(NabdhGramFeatureCategoryActivity.nabdhFeatureDestination(" in hub,
      "the settings search must open live feature destinations")
for duplicate in ("NabdhV1DataSettings", "NabdhV1CacheSettings", "NabdhV1ProxySettings",
                  "NabdhPrivacyNotifications", "NabdhPrivacySessions", "NabdhPrivacyPermissions"):
    check("R.string." + duplicate not in page, "native settings shortcut shown twice: " + duplicate)
check(page.count("NabdhToolUi.styleToggle(context, ") >= 6 and
      "NabdhToolUi.styleInput(context, " in page,
      "custom native switches and input fields must share Telegram theme")
check("choices.setVisibility(View.GONE);" in page and
      "choices.setOnCheckedChangeListener(" in page and
      "fontTitle.setOnClickListener(" in page and
      'prefs.edit().putString("font_family", family).commit();' in page,
      "font selector must collapse without losing the existing persisted option action")
check("LocaleController.getString(R.string.NabdhExpandedTitle)" not in page and
      "LocaleController.getString(label)" not in page,
      "custom Android resources must not go through Telegram's string registry")
check("content.addView(explanation);" in page and
      "explanation.setBackground(null);" in page and
      "explanation.setTextSize(12);" in page,
      "category intro is still a large saturated card")
check('GROUP_TAG = "nabdh:compact-setting-group:v1"' in renderer and
      "group.setBackground(null);" in renderer and
      "group.setClipChildren(false);" in renderer and
      "NabdhGlassRowDecoration.newCardBackground()" in renderer and
      "row.setClipToOutline(true)" in renderer and
      "rowParams.bottomMargin = dp(context, 3)" in renderer and
      "setMinimumHeight(dp(context" in renderer and
      "TextUtils.isEmpty(subtitle)" in renderer and
      "LocaleController.isRTL" in renderer and
      "new RippleDrawable(" not in renderer and
      "surface.setColor(blended)" not in renderer,
      "each row must own a theme-live Glass surface and bounded ripple; no pale parent or giant press circle")
check("row.addView(text, rtl ? 0 : row.getChildCount()" in renderer and
      "row.addView(arrow, rtl ? 0 : row.getChildCount()" in renderer and
      "setMaxLines(" not in renderer and "setEllipsize(" not in renderer,
      "Arabic row order and wrapping of settings labels")
check("getTypeface(\"fonts/rmedium.ttf\")" in renderer and
      "R.drawable.nabdh_alt_shield" in page and
      "R.drawable.nabdh_alt_lock" in page and
      "R.drawable.nabdh_alt_language" in page and
      "R.drawable.nabdh_alt_network" in page and
      "NabdhToolUi.styleSlider(context, uiScale)" in page and
      "NabdhToolUi.styleSlider(context, chatScale)" in page,
      "all feature sections need icons and material-style sliders")
check("getTypeface(\"fonts/rmedium.ttf\")" in renderer,
      "selected Telegram typography bridge lost")
check("getCurrentLocale()" in (ui / "NabdhStrings.java").read_text(),
      "must respect Telegram language independent of Android device locale")
for lang in ("values", "values-ar"):
    res = root / "res" / lang / "nabdh_compact_settings.xml"
    check(res.is_file(), "missing " + lang + " summaries")
    nodes = list(ET.parse(res).getroot())
    keys = [n.get("name") for n in nodes]
    required = {"NabdhCompact" + suffix for suffix in (
        "Shield", "Privacy", "Productivity", "Language", "Network", "Appearance",
        "PreferencesGroup", "ToolsGroup", "Intelligence", "Search", "NoResults")}
    check(required.issubset(keys) and len(set(keys)) == len(keys) and
          all((n.text or "").strip() for n in nodes),
          "incomplete " + lang + " summaries or search labels")
check("markDialogAsRead(" not in renderer and
      "MessagesController" not in renderer and
      "NabdhAiCoreService" not in renderer,
      "renderer must not touch Telegram or AI logic")
print("PASS: grouped settings with independent Appearance and Language, original tool routes, no duplicate Swipe Actions")
