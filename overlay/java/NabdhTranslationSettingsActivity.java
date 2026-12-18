package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.regex.Pattern;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.TranslateController;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.NabdhCompactSettings;
import org.telegram.ui.Components.NabdhGlassRowDecoration;
import org.telegram.ui.Components.NabdhOfflineTranslationActivity;
import org.telegram.ui.Components.NabdhTranslationPacksActivity;
import org.telegram.ui.Components.NabdhOfflineTranslationActivity.Provider;
import org.telegram.ui.Components.TranslateAlert2;

public final class NabdhTranslationSettingsActivity extends BaseFragment {
    static final String DISPLAY_ORIGINAL = "nabdh_chat_translate_show_original";
    static final String SHOW_SHORTCUT = "nabdh_chat_translate_show_shortcut";
    static final String ENTIRE_CHAT = "nabdh_translate_entire_chat";
    static final String REMEMBER_CHAT = "nabdh_translate_remember_chat";
    static final String AUTO_MODE = "nabdh_chat_translate_auto_mode";
    static final String DEFAULT_TARGET = "nabdh_chat_translate_default_target";
    static final String KEEP_FORMATTING = "nabdh_chat_translate_keep_formatting";
    static final String SINGLE_INLINE = "nabdh_translate_single_inline";
    static final int AUTO_OFF = 0;
    static final int AUTO_RESUME = 1;
    static final int AUTO_ELIGIBLE = 2;
    static final String DEVICE_CHAT_PROVIDER = "nabdh_chat_translate_on_device";
    static final String LOCAL_ENGINE = "nabdh_translation_personal_offline_default";

    private SharedPreferences preferences() { return MessagesController.getMainSettings(currentAccount); }
    private String label(int id) { return NabdhStrings.get(fragmentView.getContext(), id); }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NabdhStrings.get(context, R.string.NabdhTranslatorTitle));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackground(NabdhGlassRowDecoration.newOpaquePageBackground());
        fragmentView = scroll;
        LinearLayout rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(4), AndroidUtilities.dp(12), AndroidUtilities.dp(24));
        scroll.setClipToPadding(false);
        scroll.addView(rows, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0));

        // Telegram bundles its labels in language packs, outside Android string resources.
        LinearLayout messages = addSection(rows, LocaleController.getString(R.string.TranslateMessages));
        addChoice(messages, R.string.NabdhTranslatorType, SINGLE_INLINE,
                R.string.NabdhTranslatorSheet, R.string.NabdhTranslatorInline);
        addToggle(messages, label(R.string.NabdhReadDisplayBoth), DISPLAY_ORIGINAL, false);
        addProviderRow(messages);
        LinearLayout chats = addSection(rows, label(R.string.NabdhTranslatorChatBehavior));
        addTargetRow(chats);
        addAutoModeRow(chats);
        addToggle(chats, label(R.string.NabdhTranslatorKeepFormatting), KEEP_FORMATTING, true);
        addToggle(chats, label(R.string.NabdhTranslatorShortcut), SHOW_SHORTCUT, true);

        LinearLayout packs = addSection(rows, label(R.string.NabdhTranslatorLanguagePacks));
        addRow(packs, R.string.NabdhTranslatorManagePacks, () -> {
            NabdhTranslationPacksActivity models = new NabdhTranslationPacksActivity();
            models.setCurrentAccount(currentAccount);
            presentFragment(models);
        });
        addRow(packs, R.string.NabdhOfflineTitle, () -> openPersonalTranslator(Provider.DEVICE));

        LinearLayout personal = addSection(rows, label(R.string.NabdhTranslatorPersonalText));
        addRow(personal, R.string.NabdhMicrosoftTranslator, () -> openPersonalTranslator(Provider.MICROSOFT));
        addRow(personal, R.string.NabdhDeepLTranslator, () -> openPersonalTranslator(Provider.DEEPL));
        addRow(personal, R.string.NabdhYandexTranslator, () -> openPersonalTranslator(Provider.YANDEX));
        return scroll;
    }

    private void openPersonalTranslator(Provider provider) {
        NabdhOfflineTranslationActivity editor = new NabdhOfflineTranslationActivity(provider);
        editor.setCurrentAccount(currentAccount);
        presentFragment(editor);
    }

    private LinearLayout addSection(LinearLayout rows, String title) {
        Context context = rows.getContext();
        NabdhCompactSettings.header(context, rows, title);
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutDirection(LocaleController.isRTL ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        card.setBackground(NabdhGlassRowDecoration.newCardBackground());
        NabdhGlassRowDecoration.padCardContent(card, 2, 4);
        rows.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return card;
    }

    private void addProviderRow(LinearLayout messages) {
        Context context = messages.getContext();
        LinearLayout details = new LinearLayout(context);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setVisibility(View.GONE);
        TextSettingsCell provider = addRow(messages, R.string.NabdhTranslatorProvider, () ->
                details.setVisibility(details.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        TextSettingsCell telegram = addRow(details, R.string.NabdhReadEngineTelegram, () -> {});
        TextSettingsCell onDevice = addRow(details, R.string.NabdhTranslatorDeviceProvider, () -> {});
        Runnable refresh = () -> {
            boolean local = preferences().getBoolean(DEVICE_CHAT_PROVIDER, false);
            provider.setTextAndValue(label(R.string.NabdhTranslatorProvider),
                    label(local ? R.string.NabdhTranslatorDeviceProvider : R.string.NabdhReadEngineTelegram), true);
            telegram.setTextAndValue(label(R.string.NabdhReadEngineTelegram), local ? null : "✓", true);
            onDevice.setTextAndValue(label(R.string.NabdhTranslatorDeviceProvider), local ? "✓" : null, true);
            telegram.setSelected(!local);
            onDevice.setSelected(local);
        };
        telegram.setOnClickListener(v -> {
            preferences().edit().putBoolean(DEVICE_CHAT_PROVIDER, false).apply();
            refresh.run();
        });
        onDevice.setOnClickListener(v -> {
            preferences().edit().putBoolean(DEVICE_CHAT_PROVIDER, true).apply();
            refresh.run();
        });
        refresh.run();

        TextView explanation = new TextView(context);
        explanation.setText(label(R.string.NabdhTranslatorDescription));
        explanation.setTextSize(14);
        explanation.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        explanation.setGravity(Gravity.START);
        explanation.setPadding(AndroidUtilities.dp(21), AndroidUtilities.dp(4),
                AndroidUtilities.dp(21), AndroidUtilities.dp(12));
        details.addView(explanation, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        messages.addView(details, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void addChoice(LinearLayout rows, int title, String key, int first, int second) {
        TextSettingsCell row = addRow(rows, title, () -> {});
        Runnable refresh = () -> row.setTextAndValue(label(title),
                label(preferences().getBoolean(key, false) ? second : first), true);
        row.setOnClickListener(view -> showDialog(new AlertDialog.Builder(rows.getContext(), getResourceProvider())
                .setTitle(label(title))
                .setItems(new CharSequence[]{label(first), label(second)}, (dialog, which) -> {
                    preferences().edit().putBoolean(key, which == 1).apply();
                    refresh.run();
                }).create()));
        refresh.run();
    }

    private static final Pattern LANGUAGE_TAG = Pattern.compile("[A-Za-z]{2,8}(?:[-_][A-Za-z0-9]{1,8})*");

    static String validLanguage(String code) {
        return code != null && LANGUAGE_TAG.matcher(code).matches()
                && !"auto".equalsIgnoreCase(code) && !"und".equalsIgnoreCase(code) ? code : null;
    }

    static String storedLanguage(SharedPreferences preferences, String key) {
        try {
            return validLanguage(preferences.getString(key, null));
        } catch (ClassCastException invalidPreference) {
            return null;
        }
    }

    static int autoMode(SharedPreferences preferences) {
        Object legacy = preferences.getAll().get(REMEMBER_CHAT);
        int fallback = Boolean.TRUE.equals(legacy) ? AUTO_RESUME : AUTO_OFF;
        try {
            return preferences.getInt(AUTO_MODE, fallback);
        } catch (ClassCastException invalidPreference) {
            return fallback;
        }
    }

    private void addAutoModeRow(LinearLayout rows) {
        int[] options = {R.string.NabdhTranslatorAutoOff, R.string.NabdhTranslatorRememberChat,
                R.string.NabdhTranslatorAutoEligible};
        TextSettingsCell row = addRow(rows, R.string.NabdhTranslatorAuto, () -> {});
        Runnable refresh = () -> row.setTextAndValue(label(R.string.NabdhTranslatorAuto),
                label(options[Math.max(0, Math.min(autoMode(preferences()), options.length - 1))]), true);
        row.setOnClickListener(view -> showDialog(new AlertDialog.Builder(rows.getContext(), getResourceProvider())
                .setTitle(label(R.string.NabdhTranslatorAuto))
                .setItems(new CharSequence[]{label(options[0]), label(options[1]), label(options[2])}, (dialog, which) -> {
                    preferences().edit().putInt(AUTO_MODE, which).apply();
                    refresh.run();
                }).create()));
        refresh.run();
    }

    private void addTargetRow(LinearLayout rows) {
        TextSettingsCell row = addRow(rows, R.string.NabdhTranslatorTarget, () -> {});
        Runnable refresh = () -> {
            String target = TranslateAlert2.languageName(storedLanguage(preferences(), DEFAULT_TARGET));
            row.setTextAndValue(label(R.string.NabdhTranslatorTarget),
                    target == null ? label(R.string.NabdhTranslatorDefault) : target, true);
        };
        row.setOnClickListener(view -> {
            var languages = TranslateController.getLanguages();
            CharSequence[] items = new CharSequence[languages.size() + 1];
            items[0] = label(R.string.NabdhTranslatorDefault);
            for (int i = 0; i < languages.size(); i++) items[i + 1] = languages.get(i).displayName;
            showDialog(new AlertDialog.Builder(rows.getContext(), getResourceProvider())
                    .setTitle(label(R.string.NabdhTranslatorTarget))
                    .setItems(items, (dialog, which) -> {
                        preferences().edit().putString(DEFAULT_TARGET, which == 0 ? null : languages.get(which - 1).code)
                                .apply();
                        refresh.run();
                    }).create());
        });
        refresh.run();
    }

    private TextSettingsCell addRow(LinearLayout rows, int title, Runnable action) {
        return addRow(rows, label(title), action);
    }

    private TextSettingsCell addRow(LinearLayout rows, CharSequence title, Runnable action) {
        TextSettingsCell row = new TextSettingsCell(rows.getContext());
        row.setText(title, true);
        row.setOnClickListener(view -> action.run());
        rows.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return row;
    }

    static boolean hasChatReadingProvider(int account) {
        return MessagesController.getMainSettings(account).getBoolean(DEVICE_CHAT_PROVIDER, false)
                || MessagesController.getInstance(account).isTranslationsManualEnabled();
    }

    static void setEntireChatEnabled(int account, boolean enabled) {
        MessagesController.getMainSettings(account).edit().putBoolean(ENTIRE_CHAT, enabled).apply();
        MessagesController controller = MessagesController.getInstance(account);
        if (org.telegram.messenger.UserConfig.getInstance(account).isPremium() && controller.isTranslationsAutoEnabled()) {
            controller.getTranslateController().setChatTranslateEnabled(enabled);
        }
    }

    private void addToggle(LinearLayout rows, CharSequence title, String key, boolean defaultValue) {
        TextCheckCell row = new TextCheckCell(rows.getContext());
        row.setTextAndCheck(title, preferences().getBoolean(key, defaultValue), true);
        row.setOnClickListener(view -> {
            boolean value = !preferences().getBoolean(key, defaultValue);
            preferences().edit().putBoolean(key, value).apply();
            row.setChecked(value);
        });
        rows.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }
}
