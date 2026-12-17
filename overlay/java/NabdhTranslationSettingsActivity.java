package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.NabdhOfflineTranslationActivity;

public final class NabdhTranslationSettingsActivity extends BaseFragment {
    static final String DISPLAY_ORIGINAL = "nabdh_chat_translate_show_original";
    static final String SHOW_SHORTCUT = "nabdh_chat_translate_show_shortcut";
    static final String ENTIRE_CHAT = "nabdh_translate_entire_chat";
    static final String REMEMBER_CHAT = "nabdh_translate_remember_chat";
    static final String LOCAL_ENGINE = "nabdh_translation_personal_offline_default";

    private SharedPreferences preferences() { return MessagesController.getMainSettings(currentAccount); }
    private String label(int id) { return NabdhStrings.get(getContext(), id); }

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
        scroll.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        fragmentView = scroll;
        LinearLayout rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0));

        TextSettingsCell engine = addRow(rows, R.string.NabdhTranslatorEngine, () -> {});
        updateEngine(engine, context);
        engine.setOnClickListener(view -> {
            boolean local = preferences().getBoolean(LOCAL_ENGINE, false);
            CharSequence[] choices = {
                    (local ? "" : "✓  ") + label(R.string.NabdhReadEngineTelegram),
                    (local ? "✓  " : "") + label(R.string.NabdhTranslatorLocalPersonal)
            };
            showDialog(new AlertDialog.Builder(context, getResourceProvider())
                    .setTitle(label(R.string.NabdhTranslatorEngine))
                    .setMessage(label(R.string.NabdhReadLocalScope))
                    .setItems(choices, (dialog, which) -> {
                        preferences().edit().putBoolean(LOCAL_ENGINE, which == 1).apply();
                        updateEngine(engine, context);
                    }).create());
        });
        addToggle(rows, R.string.NabdhTranslatorShortcut, SHOW_SHORTCUT, true);
        if (MessagesController.getInstance(currentAccount).isTranslationsManualEnabled()) {
            addToggle(rows, R.string.ShowTranslateChatButton, ENTIRE_CHAT, true);
        }
        addToggle(rows, R.string.NabdhTranslatorRememberChat, REMEMBER_CHAT, false);
        addToggle(rows, R.string.NabdhReadDisplayBoth, DISPLAY_ORIGINAL, false);
        addRow(rows, R.string.DoNotTranslate, () -> {
            RestrictedLanguagesSelectActivity picker = new RestrictedLanguagesSelectActivity();
            picker.setCurrentAccount(currentAccount);
            presentFragment(picker);
        });
        addRow(rows, R.string.NabdhOfflineTitle, () -> {
            NabdhOfflineTranslationActivity editor = new NabdhOfflineTranslationActivity();
            editor.setCurrentAccount(currentAccount);
            presentFragment(editor);
        });
        TextView explanation = new TextView(context);
        explanation.setText(NabdhStrings.get(context, R.string.NabdhTranslatorDescription));
        explanation.setTextSize(14);
        explanation.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        explanation.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(12),
                AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        rows.addView(explanation, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return scroll;
    }

    private void updateEngine(TextSettingsCell row, Context context) {
        boolean local = preferences().getBoolean(LOCAL_ENGINE, false);
        row.setTextAndValue(NabdhStrings.get(context, R.string.NabdhTranslatorEngine),
                NabdhStrings.get(context, local ? R.string.NabdhReadEngineLocal : R.string.NabdhReadEngineTelegram),
                true);
    }

    private TextSettingsCell addRow(LinearLayout rows, int label, Runnable action) {
        TextSettingsCell row = new TextSettingsCell(rows.getContext());
        row.setText(NabdhStrings.get(rows.getContext(), label), true);
        row.setOnClickListener(view -> action.run());
        rows.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return row;
    }

    static void setEntireChatEnabled(int account, boolean enabled) {
        MessagesController.getMainSettings(account).edit().putBoolean(ENTIRE_CHAT, enabled).apply();
        MessagesController controller = MessagesController.getInstance(account);
        if (org.telegram.messenger.UserConfig.getInstance(account).isPremium() && controller.isTranslationsAutoEnabled()) {
            controller.getTranslateController().setChatTranslateEnabled(enabled);
        }
    }

    private void addToggle(LinearLayout rows, int label, String key, boolean defaultValue) {
        TextCheckCell row = new TextCheckCell(rows.getContext());
        row.setTextAndCheck(NabdhStrings.get(rows.getContext(), label), preferences().getBoolean(key, defaultValue), true);
        row.setOnClickListener(view -> {
            boolean value = !preferences().getBoolean(key, defaultValue);
            if (ENTIRE_CHAT.equals(key)) {
                setEntireChatEnabled(currentAccount, value);
            } else {
                preferences().edit().putBoolean(key, value).apply();
            }
            row.setChecked(value);
        });
        rows.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }
}
