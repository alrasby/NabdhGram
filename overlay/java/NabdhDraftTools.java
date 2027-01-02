package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LanguageDetector;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.TranslateController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.TLGen_messages_TranslatedText;
import org.telegram.tlgen.TLMethod_messages_translateText;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.ChatActivityEnterView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.TranslateAlert2;

final class NabdhDraftTools {
    private static final int MAX_TEMPLATES = 40;
    private static final int MAX_SHORTCUT = 32;
    private static final int MAX_CATEGORY = 40;
    private static final String DRAFT_LANGUAGE = "draft_language";

    private NabdhDraftTools() {}

    private static String label(ChatActivity chat, int id) {
        return NabdhStrings.get(chat.getContext(), id);
    }

    private static SharedPreferences preferences(int account) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        return ApplicationLoader.applicationContext.getSharedPreferences("nabdh_draft_tools_" + userId, Context.MODE_PRIVATE);
    }

    private static boolean canEdit(ChatActivity chat, ChatActivityEnterView editor) {
        return chat.getParentActivity() != null && chat.getChatMode() == ChatActivity.MODE_DEFAULT
                && !chat.isSecretChat() && chat.canSendMessage() && editor != null
                && editor.getEditField() != null && editor.sendPlainEnabled && !editor.isEditingMessage()
                && !editor.isRecordingAudioVideo() && !editor.isEphemeralMessageVisible();
    }

    static boolean available(ChatActivity chat) {
        return canEdit(chat, chat.getChatActivityEnterView());
    }

    static void translate(ChatActivity chat) {
        ChatActivityEnterView editor = chat.getChatActivityEnterView();
        if (!canEdit(chat, editor)) return;
        CharSequence field = editor.getFieldText();
        if (TextUtils.isEmpty(field) || TextUtils.isEmpty(field.toString().trim())) {
            showMessage(chat, R.string.NabdhDraftTranslate, R.string.NabdhDraftEmpty);
            return;
        }
        CharSequence[] text = {new android.text.SpannableString(field)};
        int account = chat.getCurrentAccount();
        TLRPC.TL_textWithEntities source = new TLRPC.TL_textWithEntities();
        ArrayList<TLRPC.MessageEntity> entities = MediaDataController.getInstance(account).getEntities(text, true);
        source.text = text[0].toString();
        if (entities != null) source.entities = entities;
        String original = field.toString();
        SharedPreferences prefs = preferences(account);
        String target = prefs.getString(DRAFT_LANGUAGE, TranslateAlert2.getToLanguage());
        new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(label(chat, R.string.NabdhDraftTranslate))
                .setMessage(NabdhStrings.format(chat.getContext(), R.string.NabdhDraftDisclosure,
                        TranslateAlert2.languageName(target)))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setNeutralButton(label(chat, R.string.NabdhDraftLanguage), (d, which) -> chooseLanguage(chat, prefs))
                .setPositiveButton(LocaleController.getString(R.string.TranslateMessage),
                        (d, which) -> request(chat, editor, original, source, account, target))
                .show();
    }

    private static void chooseLanguage(ChatActivity chat, SharedPreferences prefs) {
        ArrayList<TranslateController.Language> languages = TranslateController.getLanguages();
        CharSequence[] labels = new CharSequence[languages.size()];
        for (int i = 0; i < languages.size(); i++) labels[i] = languages.get(i).displayName;
        new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(label(chat, R.string.NabdhDraftLanguage))
                .setItems(labels, (d, which) -> {
                    prefs.edit().putString(DRAFT_LANGUAGE, languages.get(which).code).apply();
                    AndroidUtilities.runOnUIThread(() -> translate(chat));
                }).show();
    }

    private static boolean sameDraft(ChatActivity chat, ChatActivityEnterView editor, String original) {
        return !chat.isPaused() && chat.getChatActivityEnterView() == editor && canEdit(chat, editor)
                && TextUtils.equals(original, editor.getEditField().getText());
    }

    private static void request(ChatActivity chat, ChatActivityEnterView editor, String original,
                                TLRPC.TL_textWithEntities source, int account, String target) {
        if (!sameDraft(chat, editor, original)) return;
        TLMethod_messages_translateText request = new TLMethod_messages_translateText();
        request.flags |= 2;
        request.text.add(source);
        request.to_lang = TranslateController.normalizeLanguage(target);
        AlertDialog progress = new AlertDialog(chat.getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER,
                chat.getResourceProvider());
        if (chat.showDialog(progress) == null) return;
        ConnectionsManager manager = ConnectionsManager.getInstance(account);
        int requestId = manager.sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!progress.isShowing()) return;
            progress.dismiss();
            if (!sameDraft(chat, editor, original)) return;
            if (response instanceof TLGen_messages_TranslatedText result && !result.result.isEmpty()
                    && result.result.get(0) != null && !TextUtils.isEmpty(result.result.get(0).text)) {
                TLRPC.TL_textWithEntities translated = result.result.get(0);
                preview(chat, editor, original, translated, target);
            } else {
                showMessage(chat, R.string.NabdhDraftTranslate, R.string.TranslationFailedAlert2);
            }
        }));
        progress.setOnCancelListener(dialog -> manager.cancelRequest(requestId, true));
    }

    private static void preview(ChatActivity chat, ChatActivityEnterView editor, String original,
                                TLRPC.TL_textWithEntities translated, String target) {
        SpannableStringBuilder text = new SpannableStringBuilder(translated.text);
        if (translated.entities != null) {
            MessageObject.addEntitiesToText(text, translated.entities, false, true, false, false);
        }
        AlertDialog preview = new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(TranslateAlert2.languageName(target))
                .setMessage(text)
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(label(chat, R.string.NabdhDraftUse), (d, which) -> {
                    if (!sameDraft(chat, editor, original)) return;
                    if (text.length() <= maxMessageLength(chat)) editor.setFieldText(text);
                    else showMessage(chat, R.string.NabdhDraftTranslate, R.string.NabdhDraftTooLong);
                }).create();
        chat.showDialog(preview);
        if (LanguageDetector.hasSupport()) {
            LanguageDetector.detectLanguage(original, language -> AndroidUtilities.runOnUIThread(() -> {
                String sourceName = TranslateAlert2.languageName(language);
                if (preview.isShowing() && !TextUtils.isEmpty(sourceName) && !"und".equals(language)) {
                    preview.setTitle(NabdhStrings.format(chat.getContext(), R.string.NabdhDraftLanguagePair,
                            sourceName, TranslateAlert2.languageName(target)));
                }
            }), error -> {});
        }
    }

    private static void showMessage(ChatActivity chat, int title, int message) {
        new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(label(chat, title)).setMessage(label(chat, message))
                .setPositiveButton(LocaleController.getString(R.string.OK), null).show();
    }

    private record Template(String shortcut, String category, String text) {}

    private static List<Template> templates(SharedPreferences prefs) {
        List<Template> templates = new ArrayList<>();
        for (String key : prefs.getAll().keySet()) {
            if (!key.startsWith("reply.")) continue;
            String shortcut = key.substring(6);
            templates.add(new Template(shortcut, prefs.getString("category." + shortcut, ""),
                    prefs.getString(key, "")));
        }
        templates.sort(java.util.Comparator.comparing(Template::category, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Template::shortcut));
        return templates;
    }

    static void smartReplies(ChatActivity chat) {
        ChatActivityEnterView editor = chat.getChatActivityEnterView();
        if (!canEdit(chat, editor)) return;
        SharedPreferences prefs = preferences(chat.getCurrentAccount());
        String initial = editor.getEditField().getText().toString();
        List<Template> items = templates(prefs);
        String shortcut = initial.trim().toLowerCase(Locale.ROOT);
        if (shortcut.startsWith("/")) {
            items.sort(java.util.Comparator.comparing(item -> !shortcut.equals("/" + item.shortcut())));
        }
        CharSequence[] labels = new CharSequence[items.size() + 1];
        for (int i = 0; i < items.size(); i++) {
            Template item = items.get(i);
            labels[i] = "/" + item.shortcut() + (item.category().isEmpty() ? "" : " · " + item.category());
        }
        labels[items.size()] = label(chat, R.string.NabdhReplyAdd);
        new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(label(chat, R.string.NabdhQuickReplies))
                .setItems(labels, (d, which) -> AndroidUtilities.runOnUIThread(() -> {
                    if (which == items.size()) editTemplate(chat, prefs, null);
                    else chooseTemplate(chat, editor, prefs, items.get(which), initial);
                })).show();
    }

    private static void chooseTemplate(ChatActivity chat, ChatActivityEnterView editor, SharedPreferences prefs,
                                       Template item, String initial) {
        new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle("/" + item.shortcut()).setMessage(item.text())
                .setNeutralButton(LocaleController.getString(R.string.Edit),
                        (d, which) -> AndroidUtilities.runOnUIThread(() -> editTemplate(chat, prefs, item)))
                .setPositiveButton(label(chat, R.string.NabdhDraftUse), (d, which) -> {
                    if (!sameDraft(chat, editor, initial)) return;
                    boolean replace = initial.trim().equalsIgnoreCase("/" + item.shortcut());
                    CharSequence draft = editor.getEditField().getText();
                    SpannableStringBuilder updated = new SpannableStringBuilder();
                    if (!replace && draft.length() > 0) updated.append(draft).append('\n');
                    updated.append(item.text());
                    if (updated.length() <= maxMessageLength(chat)) editor.setFieldText(updated);
                    else showMessage(chat, R.string.NabdhQuickReplies, R.string.NabdhReplyTooLong);
                }).show();
    }

    private static int maxMessageLength(ChatActivity chat) {
        return MessagesController.getInstance(chat.getCurrentAccount()).getMaxMessageLength();
    }

    private static void editTemplate(ChatActivity chat, SharedPreferences prefs, Template item) {
        if (chat.getParentActivity() == null) return;
        if (item == null && templates(prefs).size() >= MAX_TEMPLATES) {
            showMessage(chat, R.string.NabdhQuickReplies, R.string.NabdhReplyLimit);
            return;
        }
        LinearLayout form = new LinearLayout(chat.getParentActivity());
        form.setOrientation(LinearLayout.VERTICAL);
        form.setLayoutDirection(LocaleController.isRTL ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        form.setPadding(AndroidUtilities.dp(24), 0, AndroidUtilities.dp(24), 0);
        EditTextBoldCursor shortcut = field(chat, form, R.string.NabdhReplyShortcut, MAX_SHORTCUT,
                item == null ? "" : item.shortcut(), true);
        EditTextBoldCursor category = field(chat, form, R.string.NabdhReplyCategory, MAX_CATEGORY,
                item == null ? "" : item.category(), true);
        EditTextBoldCursor body = field(chat, form, R.string.NabdhReplyText, maxMessageLength(chat),
                item == null ? "" : item.text(), false);
        AlertDialog.Builder builder = new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(label(chat, item == null ? R.string.NabdhReplyAdd : R.string.NabdhReplyEdit))
                .setView(form).setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(LocaleController.getString(R.string.Save), null);
        if (item != null) {
            builder.setNeutralButton(LocaleController.getString(R.string.Delete),
                    (d, which) -> prefs.edit().remove("reply." + item.shortcut())
                            .remove("category." + item.shortcut()).apply());
        }
        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = shortcut.getText().toString().trim().toLowerCase(Locale.ROOT);
            String contents = body.getText().toString().trim();
            if (!name.matches("[\\p{L}\\p{N}_-]{1,32}") ||
                    prefs.contains("reply." + name) && (item == null || !item.shortcut().equals(name))) {
                shortcut.setError(label(chat, R.string.NabdhReplyShortcutError));
                return;
            }
            if (contents.isEmpty()) {
                body.setError(label(chat, R.string.NabdhReplyText));
                return;
            }
            SharedPreferences.Editor changes = prefs.edit();
            if (item != null && !item.shortcut().equals(name)) {
                changes.remove("reply." + item.shortcut()).remove("category." + item.shortcut());
            }
            changes.putString("reply." + name, contents)
                    .putString("category." + name, category.getText().toString().trim()).apply();
            dialog.dismiss();
        });
    }

    private static EditTextBoldCursor field(ChatActivity chat, LinearLayout form, int hint, int limit,
                                           String value, boolean singleLine) {
        EditTextBoldCursor input = new EditTextBoldCursor(chat.getParentActivity());
        input.setSingleLine(singleLine);
        if (!singleLine) input.setMaxLines(6);
        input.setTextColor(org.telegram.ui.ActionBar.Theme.getColor(
                org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteBlackText, chat.getResourceProvider()));
        input.setHintTextColor(org.telegram.ui.ActionBar.Theme.getColor(
                org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteHintText, chat.getResourceProvider()));
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(limit)});
        input.setHint(label(chat, hint));
        input.setText(value);
        form.addView(input, new LinearLayout.LayoutParams(-1, -2));
        return input;
    }
}
