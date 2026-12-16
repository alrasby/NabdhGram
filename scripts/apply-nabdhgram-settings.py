#!/usr/bin/env python3
"""Brand pinned Telegram Settings without modifying login or Telegram protocols."""
from pathlib import Path
import sys

def once(s, old, new, label):
    if s.count(old) != 1:
        raise SystemExit(f"{label}: expected exactly one anchor, found {s.count(old)}")
    return s.replace(old, new, 1)

def main():
    if len(sys.argv) != 2:
        raise SystemExit("Usage: apply-nabdhgram-settings.py TELEGRAM_SOURCE")
    root = Path(sys.argv[1]).resolve()
    p = root / "TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java"
    s = p.read_text(encoding="utf-8")
    # Keep upstream version reporting available; add a branded, clickable credit.
    s = once(s, "versionView.setText(getVersionName());",
        'versionView.setText(getString(R.string.NabdhGramCredits));', "credits label")
    # Telegram 13.2.x removed openDebugMenu(), but exposes the same
    # DebugSettingsActivity through its native versionView click handler.
    # Reuse the real upstream action on a deliberate long press: no
    # invocation of an obsolete helper or changes to the debug screen.
    native_debug_action = "presentFragment(new DebugSettingsActivity());"
    if s.count(native_debug_action) != 1:
        raise SystemExit("Telegram native debug-menu action changed")
    start = s.index("        versionView.setOnClickListener(v -> {")
    end = s.index("\n\n        navigationBar = new View(context);", start)
    s = s[:start] + '''        versionView.setOnClickListener(v -> Browser.openUrl(getContext(), "https://nabdhserv.net"));
        // The native Telegram debug settings remain available by long press.
        versionView.setOnLongClickListener(v -> {
            presentFragment(new DebugSettingsActivity());
            return true;
        });''' + s[end:]
    # Put NabdhGram immediately AFTER the native Language row, before its
    # existing group separator. Do not inject a second item under "Help".
    # Native Telegram Settings item IDs and click routing are untouched.
    s = once(s,
        '        items.add(SettingCell.Factory.of(10, IconBackgroundColors.PURPLE.top, IconBackgroundColors.PURPLE.bottom, R.drawable.settings_language, getString(R.string.SettingsLanguage), LocaleController.getCurrentLanguageName()));',
        '''        items.add(SettingCell.Factory.of(10, IconBackgroundColors.PURPLE.top, IconBackgroundColors.PURPLE.bottom, R.drawable.settings_language, getString(R.string.SettingsLanguage), LocaleController.getCurrentLanguageName()));
        // NabdhGram Settings belongs immediately below Language, not in Help.
        items.add(SettingCell.Factory.of(80, IconBackgroundColors.CYAN.top,
                IconBackgroundColors.CYAN.bottom, R.drawable.settings_features,
                getString(R.string.NabdhGramSettingsTitle), getString(R.string.NabdhGramFeaturesStatus)));''',
        "NabdhGram immediately after native Language")
    s = once(s, '        switch (item.id) {\n            case 1:',
        '''        switch (item.id) {
            case 80:
                presentSettingFragment(new NabdhGramSettingsActivity());
                break;
            case 1:''', "settings click")
    # Telegram's LocaleController resolves only registered language-pack keys.
    # Custom resource IDs may return LOC_ERR:null even when R.string compiles.
    # Use Android Resources directly for NabdhGram-only strings.
    # Match the literal Java calls; do not double-escape regex metacharacters.
    import re
    pattern = r'getString\(R\.string\.(NabdhGram\w+|NabdhShield\w+)\)'
    s, count = re.subn(pattern,
                       lambda m: 'getParentActivity().getString(R.string.' + m.group(1) + ')', s)
    # The main SettingsActivity now has exactly three custom lookups:
    # credits, the NabdhGram Settings title, and its short description.
    # Feature-page labels are resolved separately in NabdhGramSettingsActivity.
    if count != 3:
        raise SystemExit(f"Expected 3 NabdhGram main-settings strings, found {count}")
    print(f"Patched {count} custom Settings string lookups")
    p.write_text(s, encoding="utf-8")
    # A real subpage for all current and future NabdhGram feature settings.
    feature_page = root / "TMessagesProj/src/main/java/org/telegram/ui/NabdhGramSettingsActivity.java"
    feature_page.write_text(r'''package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ActionBar;

public class NabdhGramSettingsActivity extends BaseFragment {
    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(context.getString(R.string.NabdhGramSettingsTitle));
        actionBar.setAllowOverlayTitle(true);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * context.getResources().getDisplayMetrics().density);
        content.setPadding(pad, pad, pad, pad);
        scroll.addView(content);
        section(context, content, R.string.NabdhShieldTitle, R.string.NabdhShieldExplanation);
        section(context, content, R.string.NabdhPrivacyTitle, R.string.NabdhPrivacyExplanation);
        section(context, content, R.string.NabdhProductivityTitle, R.string.NabdhProductivityExplanation);
        section(context, content, R.string.NabdhLanguageTitle, R.string.NabdhLanguageExplanation);
        section(context, content, R.string.NabdhNetworkTitle, R.string.NabdhNetworkExplanation);
        section(context, content, R.string.NabdhAppearanceTitle, R.string.NabdhAppearanceExplanation);
        fragmentView = scroll;
        return fragmentView;
    }

    private void section(Context context, LinearLayout parent, int titleRes, int descriptionRes) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        int d = (int) (16 * context.getResources().getDisplayMetrics().density);
        card.setPadding(d, d, d, d);
        card.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = d;
        parent.addView(card, lp);
        TextView heading = new TextView(context);
        heading.setText(context.getString(titleRes));
        heading.setTextSize(18);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        card.addView(heading);
        TextView description = new TextView(context);
        description.setText(context.getString(descriptionRes));
        description.setTextSize(14);
        description.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(-1, -2);
        textLp.topMargin = d / 2;
        card.addView(description, textLp);
    }
}
''', encoding="utf-8")

    # Credits must follow the PINNED official Telegram version from the
    # checked-out upstream. Never leave 13.1.1 hardcoded after an upgrade.
    import re
    gradle_props = (root / "gradle.properties").read_text(encoding="utf-8")
    version_name = re.findall(r"(?m)^APP_VERSION_NAME=([^\r\n]+)$", gradle_props)
    version_code = re.findall(r"(?m)^APP_VERSION_CODE=([0-9]+)$", gradle_props)
    if len(version_name) != 1 or len(version_code) != 1:
        raise SystemExit("Official Telegram version metadata missing or ambiguous")
    product_version = (Path(__file__).resolve().parents[1] / "release/product-version.txt").read_text(encoding="utf-8").strip()
    if not re.fullmatch(r"[0-9]+\.[0-9]+(?:\.[0-9]+)?", product_version):
        raise SystemExit("Invalid NabdhGram product version")
    branded_credits = (f"NabdhGram v{product_version} - Based on Telegram v"
                       + version_name[0] + " (" + version_code[0]
                       + ")\\nDesigned by @alrasby")

    # SettingsActivity compiles in :TMessagesProj, so its R.string symbols must
    # be generated by that module, not :TMessagesProj_App.
    values = root / "TMessagesProj/src/main/res"
    strings = {
        "values": {
            "NabdhGramCredits": branded_credits,
            "NabdhGramSettingsTitle": "NabdhGram Settings",
            "NabdhPrivacyTitle": "Privacy and messaging",
            "NabdhPrivacyExplanation": "Privacy Screen is available on Android 13+. Telegram scheduled messages are available in chats. Smart Chat Preview and local chat protection are in development.",
            "NabdhProductivityTitle": "Productivity",
            "NabdhProductivityExplanation": "Planned: Focus Lens, Message Workspace and Catch Me Up. Not enabled yet.",
            "NabdhLanguageTitle": "Language and voice",
            "NabdhLanguageExplanation": "Planned: in-chat translation, optional live translation and Voice Clarity. Not enabled yet.",
            "NabdhNetworkTitle": "Network and media",
            "NabdhNetworkExplanation": "Planned: Network Intelligence, download controls and media improvements. Not enabled yet.",
            "NabdhAppearanceTitle": "Appearance",
            "NabdhAppearanceExplanation": "Planned: Glass themes, fonts and personalization. Not enabled yet.",
            "NabdhShieldTitle": "NabdhShield",
            "NabdhShieldStatus": "Local link safety — in development",
            "NabdhGramFeaturesTitle": "NabdhGram Features",
            "NabdhGramFeaturesStatus": "Privacy, productivity, network and media",
            "NabdhShieldExplanation": "NabdhShield is being developed. URL risk signals are not a guarantee of safety. Link previews and download checks are not enabled yet.",
            "NabdhGramFeaturesExplanation": "Planned: Focus Lens, Message Workspace, Catch Me Up, Smart Chat Preview, Privacy Screen, translation, Voice Clarity and Network Intelligence. Email sign-in codes are available only when Telegram servers offer them. No independent email login is implemented."
        },
        "values-ar": {
            "NabdhGramCredits": branded_credits,
            "NabdhGramSettingsTitle": "إعدادات نبض جرام",
            "NabdhPrivacyTitle": "الخصوصية والمراسلة",
            "NabdhPrivacyExplanation": "شاشة الخصوصية متاحة على Android 13 والأحدث، والرسائل المجدولة متاحة من المحادثات. معاينة المحادثات الذكية وحماية المحادثات محليًا قيد التطوير.",
            "NabdhProductivityTitle": "الإنتاجية",
            "NabdhProductivityExplanation": "قيد التطوير: Focus Lens وMessage Workspace وCatch Me Up. لم تُفعّل بعد.",
            "NabdhLanguageTitle": "اللغات والصوت",
            "NabdhLanguageExplanation": "قيد التطوير: الترجمة داخل المحادثات والترجمة المباشرة الاختيارية وتحسين الصوت. لم تُفعّل بعد.",
            "NabdhNetworkTitle": "الشبكة والوسائط",
            "NabdhNetworkExplanation": "قيد التطوير: ذكاء الشبكة، التحكم في التنزيلات، وتحسين الوسائط. لم تُفعّل بعد.",
            "NabdhAppearanceTitle": "المظهر",
            "NabdhAppearanceExplanation": "قيد التطوير: ثيمات Glass والخطوط وخيارات التخصيص. لم تُفعّل بعد.",
            "NabdhShieldTitle": "NabdhShield — درع نبض",
            "NabdhShieldStatus": "فحص الروابط المحلي — قيد التطوير",
            "NabdhGramFeaturesTitle": "مميزات نبض جرام",
            "NabdhGramFeaturesStatus": "الخصوصية والإنتاجية والشبكة والوسائط",
            "NabdhShieldExplanation": "ميزة NabdhShield قيد التطوير. إشارات خطورة الروابط ليست ضمانًا للأمان. معاينة الروابط وفحص التنزيلات غير مفعّلين بعد.",
            "NabdhGramFeaturesExplanation": "المميزات المخططة: Focus Lens وMessage Workspace وCatch Me Up ومعاينة المحادثات وشاشة الخصوصية والترجمة وتحسين الصوت والشبكة. رمز الدخول بالبريد متاح فقط عندما يقدمه خادم Telegram، ولم نضف تسجيل دخول مستقلًا بالبريد."
        }
    }
    from xml.sax.saxutils import escape
    for folder, mapping in strings.items():
        dest = values / folder / "nabdhgram_settings.xml"
        dest.parent.mkdir(parents=True, exist_ok=True)
        lines = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
        for key, val in mapping.items():
            lines.append(f'    <string name="{key}">{escape(val)}</string>')
        lines.append('</resources>')
        dest.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("NabdhGram Settings hub and branded credits installed.")

if __name__ == "__main__":
    main()
