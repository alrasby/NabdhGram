package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;

import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.BiConsumer;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LanguageDetector;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.TranslateController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.TLGen_InputPeer;
import org.telegram.tlgen.TLGen_InputPeer_inputPeerEmpty;
import org.telegram.tlgen.TLGen_messages_TranslatedText;
import org.telegram.tlgen.TLMethod_messages_translateText;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Components.NabdhChatLock;
import org.telegram.ui.Components.NabdhCompactSettings;
import org.telegram.ui.Components.NabdhMessageTools;
import org.telegram.ui.Components.NabdhOfflineTranslationActivity;
import org.telegram.ui.Components.NabdhTranslationPacksActivity;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.TranslateAlert2;

/** Foreground translations stay in this ChatActivity and are never written to storage. */
final class NabdhChatReadingTranslation {
    private static final int MAX_MESSAGES = 20;
    private static final int MAX_RESULTS = 120;
    private record Entry(String original, TLRPC.TL_textWithEntities translation) {}

    private final ChatActivity chat;
    private final Map<Integer, Entry> results = new LinkedHashMap<>();
    private final Map<Integer, String> attempted = new LinkedHashMap<>();
    private final Runnable nextVisible = () -> translateVisible(false);
    private final Map<MessageObject, Boolean> applied = new WeakHashMap<>();
    private String source;
    private String target;
    private String localSource;
    private String localTarget;
    private boolean localEngine;
    private boolean deviceProvider;
    private boolean showOriginal;
    private int generation;
    private int requestId;
    private int singleRequestId;
    private int singleGeneration;
    private boolean keepFormatting;
    private AlertDialog progress;
    private boolean followScroll;
    private boolean activeBatch;
    private boolean refreshAfterPause;

    NabdhChatReadingTranslation(ChatActivity chat) { this.chat = chat; }

    private String label(int resource) { return NabdhStrings.get(chat.getContext(), resource); }

    boolean canShow() {
        return chat.getParentActivity() != null && chat.getChatMode() == ChatActivity.MODE_DEFAULT
                && !chat.isInPreviewMode() && !chat.isSecretChat() && !chat.isPeerNoForwards()
                && !NabdhChatLock.isLocked(chat.getContext(), chat.getCurrentAccount(), chat.getDialogId());
    }

    private boolean chatProviderAvailable() {
        return NabdhTranslationSettingsActivity.hasChatReadingProvider(chat.getCurrentAccount());
    }

    private boolean onDeviceSelected() {
        return preferences().getBoolean(NabdhTranslationSettingsActivity.DEVICE_CHAT_PROVIDER, false);
    }

    private boolean chooserVisible() { return canShow() && !chat.isPaused() && chat.isLastFragment(); }

    boolean shortcutVisible() {
        return canShow() && chatProviderAvailable() && entireChatEnabled() && shortcutEnabled();
    }

    private boolean shortcutEnabled() {
        return MessagesController.getMainSettings(chat.getCurrentAccount())
                .getBoolean(NabdhTranslationSettingsActivity.SHOW_SHORTCUT, true);
    }

    private SharedPreferences preferences() {
        return MessagesController.getMainSettings(chat.getCurrentAccount());
    }

    private boolean entireChatEnabled() {
        return preferences().getBoolean(NabdhTranslationSettingsActivity.ENTIRE_CHAT, true);
    }

    private String dialogKey(String option) {
        return "nabdh_chat_translate_" + option + "_" + chat.getDialogId();
    }

    private void stopTranslation() {
        preferences().edit().putBoolean(dialogKey("enabled"), false).apply();
        clear();
    }

    boolean isFollowing() { return followScroll; }

    CharSequence barLabel() {
        if (followScroll) {
            if (results.isEmpty()) return label(R.string.NabdhTranslatorWaitingForPosts);
            String original = source != null ? source : MessagesController.getInstance(chat.getCurrentAccount())
                    .getTranslateController().getDialogDetectedLanguage(chat.getDialogId());
            String language = original == null ? null : TranslateAlert2.languageName(original);
            return TextUtils.isEmpty(language) ? LocaleController.getString(R.string.ShowOriginalButton)
                    : LocaleController.formatString(R.string.ShowOriginalButtonLanguage, language);
        }
        String destination = translationTarget();
        boolean[] accusative = new boolean[1];
        String language = destination == null ? null : TranslateAlert2.languageName(destination, accusative);
        return TextUtils.isEmpty(language) ? label(R.string.NabdhReadTitle)
                : LocaleController.formatString(accusative[0] ? R.string.TranslateToButton
                        : R.string.TranslateToButtonOther, language);
    }

    private boolean visible() { return chooserVisible() && readingEnabled(); }

    private boolean readingEnabled() {
        return !localEngine && chatProviderAvailable() && deviceProvider == onDeviceSelected() && entireChatEnabled();
    }

    private void initPreferences() {
        var preferences = preferences();
        deviceProvider = onDeviceSelected();
        source = deviceProvider || LanguageDetector.hasSupport()
                ? NabdhTranslationSettingsActivity.storedLanguage(preferences, dialogKey("source")) : null;
        target = savedTarget(preferences);
        localEngine = !chatProviderAvailable() || preferences.getBoolean(NabdhTranslationSettingsActivity.LOCAL_ENGINE, false);
        keepFormatting = preferences.getBoolean(NabdhTranslationSettingsActivity.KEEP_FORMATTING, true);
        showOriginal = preferences.getBoolean(NabdhTranslationSettingsActivity.DISPLAY_ORIGINAL, false);
    }

    String translationTarget() {
        return target != null ? target : savedTarget(preferences());
    }

    private String savedTarget(SharedPreferences preferences) {
        String language = NabdhTranslationSettingsActivity.storedLanguage(preferences, dialogKey("target"));
        if (language == null) {
            language = NabdhTranslationSettingsActivity.storedLanguage(preferences,
                    NabdhTranslationSettingsActivity.DEFAULT_TARGET);
        }
        if (language == null) {
            language = NabdhTranslationSettingsActivity.validLanguage(TranslateAlert2.getToLanguage());
        }
        return TextUtils.isEmpty(TranslateAlert2.languageName(language)) ? "en" : language;
    }

    void onResume() {
        if (deviceProvider != onDeviceSelected()) clear();
        initPreferences();
        int mode = NabdhTranslationSettingsActivity.autoMode(preferences());
        if (canShow() && chatProviderAvailable() && entireChatEnabled()
                && mode != NabdhTranslationSettingsActivity.AUTO_OFF
                && preferences().getBoolean(dialogKey("enabled"), mode == NabdhTranslationSettingsActivity.AUTO_ELIGIBLE)) {
            localEngine = false;
            followScroll = true;
        }
        if (refreshAfterPause) {
            refreshAfterPause = false;
            refresh();
        }
        chat.nabdhUpdateReadingShortcut();
        onScrollIdle();
    }

    void onPause() {
        refreshAfterPause |= reset();
    }

    void toggleReading() {
        if (!chooserVisible() || !chatProviderAvailable()) return;
        if (followScroll) {
            stopTranslation();
            return;
        }
        if (!entireChatEnabled()) {
            message(R.string.NabdhTranslatorEntireChatDisabled);
            return;
        }
        initPreferences();
        localEngine = false;
        if (source != null && sameLanguage(source, target)) {
            message(R.string.NabdhReadSameLanguage);
            return;
        }
        preferences().edit().putBoolean(dialogKey("enabled"), true).apply();
        followScroll = true;
        chat.nabdhUpdateReadingShortcut();
        translateVisible(true);
    }

    void show() {
        if (!chooserVisible()) return;
        if (target == null) initPreferences();
        if (localSource == null) localSource = NabdhOfflineTranslationActivity.defaultSource();
        if (localTarget == null) localTarget = NabdhOfflineTranslationActivity.defaultTarget(localSource);

        Context context = chat.getParentActivity();
        if (context == null) return;
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0);
        AlertDialog chooser = dialog().setTitle(label(R.string.NabdhReadTitle))
                .setMessage(label(localEngine ? R.string.NabdhReadLocalScope
                        : deviceProvider ? R.string.NabdhTranslatorDeviceInfo : R.string.NabdhReadExplain))
                .setView(content)
                .setNegativeButton(label(R.string.NabdhV1Close), null).create();

        NabdhCompactSettings.header(context, content, label(R.string.NabdhTranslatorProvider));
        translationRow(context, content, chooser, 0,
                (!localEngine ? "✓  " : "") + label(deviceProvider
                        ? R.string.NabdhTranslatorDeviceProvider : R.string.NabdhReadEngineTelegram),
                null, R.drawable.msg_translate);
        translationRow(context, content, chooser, 1, (localEngine ? "✓  " : "")
                + label(R.string.NabdhReadEngineLocal), null, R.drawable.msg_translate);

        translationRow(context, content, chooser, 2, label(R.string.NabdhReadFrom),
                localEngine ? NabdhOfflineTranslationActivity.languageName(localSource)
                        : source == null ? label(R.string.NabdhReadAuto) : TranslateAlert2.languageName(source),
                R.drawable.msg_language);
        translationRow(context, content, chooser, 3, label(R.string.NabdhReadTo),
                localEngine ? NabdhOfflineTranslationActivity.languageName(localTarget)
                        : TranslateAlert2.languageName(target), R.drawable.msg_language);

        translationRow(context, content, chooser, 4, label(localEngine ? R.string.NabdhReadOpenLocal
                : followScroll ? R.string.NabdhReadFollowing : R.string.NabdhReadTranslation),
                null, R.drawable.msg_translate);
        translationRow(context, content, chooser, 5,
                label(shortcutEnabled() ? R.string.NabdhReadHideShortcut : R.string.NabdhReadShowShortcut),
                null, R.drawable.msg_settings_old);
        if (!localEngine) {
            translationRow(context, content, chooser, 6, label(R.string.NabdhReadDisplay),
                    label(showOriginal ? R.string.NabdhReadDisplayBoth : R.string.NabdhReadDisplayTranslation), 0);
            if (followScroll || !results.isEmpty()) {
                translationRow(context, content, chooser, 7, label(R.string.NabdhReadOriginal), null, 0);
            }
        }
        chat.showDialog(chooser);
    }

    private void translationRow(Context context, LinearLayout content, AlertDialog chooser,
                                int item, String title, String subtitle, int icon) {
        NabdhCompactSettings.row(context, content, title, subtitle, icon, () -> {
            chooser.dismiss();
            AndroidUtilities.runOnUIThread(() -> selectTranslationOption(item));
        });
    }

    private void selectTranslationOption(int item) {
        if (!chooserVisible()) return;
        switch (item) {
            case 0, 1 -> {
                if (item == 0 && !chatProviderAvailable()) {
                    message(R.string.NabdhReadTelegramUnavailable);
                    return;
                }
                if (localEngine != (item == 1)) {
                    clear();
                    localEngine = item == 1;
                    MessagesController.getMainSettings(chat.getCurrentAccount()).edit()
                            .putBoolean(NabdhTranslationSettingsActivity.LOCAL_ENGINE, localEngine).apply();
                    chat.nabdhUpdateReadingShortcut();
                }
                show();
            }
            case 2, 3 -> {
                if (localEngine) chooseLocal(item == 2);
                else if (chatProviderAvailable()) choose(item == 2);
                else message(R.string.NabdhReadTelegramUnavailable);
            }
            case 4 -> {
                if (localEngine) openLocal();
                else if (chatProviderAvailable()) {
                    if (followScroll) translateVisible(true);
                    else toggleReading();
                } else message(R.string.NabdhReadTelegramUnavailable);
            }
            case 5 -> {
                boolean visible = !shortcutEnabled();
                MessagesController.getMainSettings(chat.getCurrentAccount()).edit()
                        .putBoolean(NabdhTranslationSettingsActivity.SHOW_SHORTCUT, visible).apply();
                chat.nabdhUpdateReadingShortcut();
                show();
            }
            case 6 -> chooseDisplay();
            case 7 -> stopTranslation();
        }
    }

    private void chooseDisplay() {
        CharSequence[] modes = {
                (showOriginal ? "" : "✓  ") + label(R.string.NabdhReadDisplayTranslation),
                (showOriginal ? "✓  " : "") + label(R.string.NabdhReadDisplayBoth)
        };
        chat.showDialog(dialog().setTitle(label(R.string.NabdhReadDisplay))
                .setItems(modes, (d, which) -> AndroidUtilities.runOnUIThread(() -> {
                    if (!chooserVisible() || localEngine) return;
                    showOriginal = which == 1;
                    MessagesController.getMainSettings(chat.getCurrentAccount()).edit()
                            .putBoolean(NabdhTranslationSettingsActivity.DISPLAY_ORIGINAL, showOriginal).apply();
                    refresh();
                })).create());
    }

    private void chooseLocal(boolean from) {
        ArrayList<String> languages = NabdhOfflineTranslationActivity.languages();
        CharSequence[] names = new CharSequence[languages.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = NabdhOfflineTranslationActivity.languageName(languages.get(i));
        }
        chat.showDialog(dialog().setTitle(label(from ? R.string.NabdhReadFrom : R.string.NabdhReadTo))
                .setItems(names, (d, which) -> AndroidUtilities.runOnUIThread(() -> {
                    if (!chooserVisible() || !localEngine) return;
                    if (from) localSource = languages.get(which);
                    else localTarget = languages.get(which);
                    show();
                })).create());
    }

    private void openLocal() {
        if (TextUtils.equals(localSource, localTarget)) {
            message(R.string.NabdhReadSameLanguage);
            return;
        }
        // Only the chosen language codes cross into the personal-text editor.
        var editor = new NabdhOfflineTranslationActivity(localSource, localTarget);
        editor.setCurrentAccount(chat.getCurrentAccount());
        if (chat.showAsSheet(editor) == null) show();
    }

    private void choose(boolean from) {
        if (from && !deviceProvider && !LanguageDetector.hasSupport()) {
            message(R.string.NabdhReadDetectorUnavailable);
            return;
        }
        ArrayList<TranslateController.Language> languages = TranslateController.getLanguages();
        int offset = from ? 1 : 0;
        CharSequence[] choices = new CharSequence[languages.size() + offset];
        if (from) choices[0] = label(R.string.NabdhReadAuto);
        for (int i = 0; i < languages.size(); i++) choices[i + offset] = languages.get(i).displayName;
        chat.showDialog(dialog().setTitle(label(from ? R.string.NabdhReadFrom : R.string.NabdhReadTo))
                .setItems(choices, (d, which) -> AndroidUtilities.runOnUIThread(() -> {
                    if (!chooserVisible() || localEngine || !chatProviderAvailable()) return;
                    String selected = which < offset ? null : languages.get(which - offset).code;
                    if (TextUtils.equals(selected, from ? source : target)) return;
                    String other = from ? target : source;
                    if (selected != null && other != null && sameLanguage(selected, other)) {
                        message(R.string.NabdhReadSameLanguage);
                        return;
                    }
                    boolean resumeTranslation = followScroll;
                    clear();
                    preferences().edit().putString(dialogKey(from ? "source" : "target"), selected).apply();
                    if (from) source = selected;
                    else target = selected;
                    if (resumeTranslation) {
                        followScroll = true;
                        chat.nabdhUpdateReadingShortcut();
                        translateVisible(true);
                    } else {
                        show();
                    }
                })).create());
    }

    private boolean eligible(MessageObject message) {
        return message != null && message.messageOwner != null && message.getId() > 0
                && message.currentAccount == chat.getCurrentAccount() && message.getDialogId() == chat.getDialogId()
                && message.isSent() && isTextOrCaptionType(message.type)
                && NabdhMessageTools.canUse(chat, message)
                && !NabdhMessageTools.hasTextSpoiler(message.messageOwner)
                && message.messageOwner.action == null && !TextUtils.isEmpty(message.messageOwner.message);
    }

    static boolean isTextOrCaptionType(int type) {
        return switch (type) {
            case MessageObject.TYPE_TEXT, MessageObject.TYPE_EMOJIS, MessageObject.TYPE_PHOTO,
                    MessageObject.TYPE_VIDEO, MessageObject.TYPE_FILE, MessageObject.TYPE_MUSIC,
                    MessageObject.TYPE_GIF, MessageObject.TYPE_VOICE, MessageObject.TYPE_ROUND_VIDEO -> true;
            default -> false;
        };
    }

    private Map<Integer, MessageObject> visibleMessages() {
        Map<Integer, MessageObject> items = new LinkedHashMap<>();
        RecyclerListView list = chat.getChatListView();
        if (list == null) return items;
        Rect visible = new Rect();
        for (int i = 0; i < list.getChildCount() && items.size() < MAX_MESSAGES; i++) {
            View view = list.getChildAt(i);
            if (view instanceof ChatMessageCell cell && view.isShown()
                    && view.getLocalVisibleRect(visible)) {
                MessageObject message = cell.getMessageObject();
                if (eligible(message)) items.put(message.getId(), message);
            }
        }
        return items;
    }

    void onScrollIdle() {
        if (!followScroll || activeBatch) return;
        AndroidUtilities.cancelRunOnUIThread(nextVisible);
        AndroidUtilities.runOnUIThread(nextVisible, 650);
    }

    private void translateVisible(boolean explicit) {
        if (!visible() || !followScroll || activeBatch) return;
        RecyclerListView list = chat.getChatListView();
        if (!explicit && (list == null || list.getScrollState() != RecyclerListView.SCROLL_STATE_IDLE)) return;
        var messages = visibleMessages();
        // The bar can be enabled while an ad or a partially laid-out list is visible.
        // A later bind or scroll will retry when an eligible post enters the viewport.
        if (messages.isEmpty()) return;
        if (source != null && sameLanguage(source, target)) {
            followScroll = false;
            chat.nabdhUpdateReadingShortcut();
            message(R.string.NabdhReadSameLanguage);
            return;
        }
        messages.entrySet().removeIf(entry -> (!explicit || results.containsKey(entry.getKey()))
                && TextUtils.equals(attempted.get(entry.getKey()), entry.getValue().messageOwner.message));
        if (messages.isEmpty()) return;
        int token = ++generation;
        activeBatch = true;
        if (explicit) {
            progress = new AlertDialog(chat.getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER, chat.getResourceProvider());
            if (chat.showDialog(progress, ignored -> {
                if (token == generation) {
                    stopTranslation();
                }
            }) == null) {
                progress = null;
                stopTranslation();
                return;
            }
        }
        Set<String> excluded = restrictedLanguages();
        if (deviceProvider) {
            translateDeviceBatch(token, new ArrayList<>(messages.values()), excluded, 0, 0);
        } else if (source == null && excluded.isEmpty()) {
            request(token, messages);
        } else {
            detect(token, new ArrayList<>(messages.values()), new LinkedHashMap<>(), excluded, 0);
        }
    }

    private void translateDeviceBatch(int token, ArrayList<MessageObject> items, Set<String> excluded,
                                      int index, int failure) {
        if (!running(token)) return;
        if (index == items.size()) {
            boolean explicit = progress != null;
            finish();
            refresh();
            chat.nabdhUpdateReadingShortcut();
            onScrollIdle();
            if (explicit && items.stream().noneMatch(item -> results.containsKey(item.getId()))) {
                message(failure == 0 ? R.string.NabdhTranslatorDeviceSkipped : failure);
            }
            return;
        }
        MessageObject item = items.get(index);
        if (visibleMessages().get(item.getId()) != item) {
            translateDeviceBatch(token, items, excluded, index + 1, failure);
            return;
        }
        String original = item.messageOwner.message;
        translateDevice(original, source, target, excluded, () -> running(token), (result, reason) -> {
            if (!running(token)) return;
            // A recycled cell can hold another post while ML Kit is working.
            if (visibleMessages().get(item.getId()) == item
                    && TextUtils.equals(original, item.messageOwner.message)) {
                rememberAttempt(item.getId(), original);
                if (!TextUtils.isEmpty(result)) saveDeviceResult(item.getId(), original, result);
            }
            translateDeviceBatch(token, items, excluded, index + 1, failure == 0 ? reason : failure);
        });
    }

    private void saveDeviceResult(int id, String original, String result) {
        TLRPC.TL_textWithEntities translated = new TLRPC.TL_textWithEntities();
        translated.text = result;
        results.put(id, new Entry(original, translated));
        if (results.size() > MAX_RESULTS) {
            int oldest = results.keySet().iterator().next();
            results.remove(oldest);
            attempted.remove(oldest);
        }
    }

    static String deviceModelLanguage(String tag) {
        return TextUtils.isEmpty(tag) ? null : TranslateLanguage.fromLanguageTag(
                tag.split("[-_]", 2)[0].toLowerCase(java.util.Locale.ROOT));
    }

    private static void translateDevice(String original, String from, String to, Set<String> excluded,
                                        BooleanSupplier current, BiConsumer<String, Integer> callback) {
        // Both language identification and model inference run on the device.
        String targetModel = deviceModelLanguage(to);
        if (!current.getAsBoolean()) return;
        if (targetModel == null) {
            callback.accept(null, R.string.NabdhTranslatorDeviceUnsupported);
            return;
        }
        // A manually selected source does not depend on the language detector.
        if (from != null) {
            translateDeviceSource(original, from, targetModel, excluded, current, callback);
            return;
        }
        if (!LanguageDetector.hasSupport()) {
            if (current.getAsBoolean()) callback.accept(null, R.string.NabdhTranslatorDeviceDetectionFailed);
            return;
        }
        LanguageDetector.detectLanguage(original, detected -> AndroidUtilities.runOnUIThread(() -> {
            if (!current.getAsBoolean()) return;
            if (detected == null || "und".equals(detected)) {
                callback.accept(null, R.string.NabdhTranslatorDeviceDetectionFailed);
                return;
            }
            translateDeviceSource(original, detected, targetModel, excluded, current, callback);
        }), error -> AndroidUtilities.runOnUIThread(() -> {
            if (current.getAsBoolean()) callback.accept(null, R.string.NabdhTranslatorDeviceDetectionFailed);
        }));
    }

    private static void translateDeviceSource(String text, String source, String target,
                                              Set<String> excluded, BooleanSupplier current,
                                              BiConsumer<String, Integer> callback) {
        String sourceModel = deviceModelLanguage(source);
        if (sourceModel == null) {
            callback.accept(null, R.string.NabdhTranslatorDeviceUnsupported);
        } else if (sourceModel.equals(target) || excluded.stream().anyMatch(code -> sameLanguage(code, source))) {
            callback.accept(null, 0);
        } else {
            translateDevicePair(text, sourceModel, target, current, callback);
        }
    }

    private static void translateDevicePair(String text, String source, String target,
                                            BooleanSupplier current, BiConsumer<String, Integer> callback) {
        try {
            RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class).addOnCompleteListener(models -> {
                if (!current.getAsBoolean()) return;
                if (!models.isSuccessful()) {
                    callback.accept(null, R.string.NabdhTranslatorDeviceFailed);
                    return;
                }
                if (!NabdhTranslationPacksActivity.hasInstalledModel(models.getResult(), source)
                        || !NabdhTranslationPacksActivity.hasInstalledModel(models.getResult(), target)) {
                    callback.accept(null, R.string.NabdhTranslatorDevicePacksMissing);
                    return;
                }
                Translator translator;
                try {
                    translator = Translation.getClient(new TranslatorOptions.Builder()
                            .setSourceLanguage(source).setTargetLanguage(target).build());
                } catch (RuntimeException unavailable) {
                    callback.accept(null, R.string.NabdhTranslatorDeviceFailed);
                    return;
                }
                try {
                    translator.translate(text).addOnCompleteListener(translation -> {
                        translator.close();
                        if (current.getAsBoolean()) {
                            if (translation.isSuccessful() && !TextUtils.isEmpty(translation.getResult())) {
                                callback.accept(translation.getResult(), 0);
                            } else {
                                callback.accept(null, R.string.NabdhTranslatorDeviceFailed);
                            }
                        }
                    });
                } catch (RuntimeException unavailable) {
                    translator.close();
                    callback.accept(null, R.string.NabdhTranslatorDeviceFailed);
                }
            });
        } catch (RuntimeException unavailable) {
            callback.accept(null, R.string.NabdhTranslatorDeviceFailed);
        }
    }

    private void rememberAttempt(int id, String original) {
        attempted.put(id, original);
        while (attempted.size() > MAX_RESULTS) {
            int oldest = attempted.keySet().iterator().next();
            attempted.remove(oldest);
            results.remove(oldest);
        }
    }

    private void detect(int token, ArrayList<MessageObject> pending, Map<Integer, MessageObject> matches,
                        Set<String> excluded, int index) {
        if (!running(token)) return;
        if (index == pending.size()) {
            request(token, matches);
            return;
        }
        MessageObject item = pending.get(index);
        String original = item.messageOwner.message;
        LanguageDetector.detectLanguage(original, lang -> AndroidUtilities.runOnUIThread(() -> {
            if (!running(token)) return;
            if (original.equals(item.messageOwner.message)) {
                boolean excludedOrUnknown = lang == null || "und".equals(lang)
                        || excluded.stream().anyMatch(code -> sameLanguage(code, lang));
                if (!excludedOrUnknown && !sameLanguage(target, lang) && (source == null || sameLanguage(source, lang))) {
                    matches.put(item.getId(), item);
                } else {
                    rememberAttempt(item.getId(), original);
                }
            }
            detect(token, pending, matches, excluded, index + 1);
        }), error -> AndroidUtilities.runOnUIThread(() -> {
            if (running(token)) rememberAttempt(item.getId(), original);
            detect(token, pending, matches, excluded, index + 1);
        }));
    }

    private static Set<String> restrictedLanguages() {
        Set<String> excluded = new HashSet<>(RestrictedLanguagesSelectActivity.getRestrictedLanguages());
        excluded.removeIf(code -> NabdhTranslationSettingsActivity.validLanguage(code) == null);
        return excluded;
    }

    private static boolean sameLanguage(String a, String b) {
        return NabdhTranslationSettingsActivity.validLanguage(a) != null
                && NabdhTranslationSettingsActivity.validLanguage(b) != null
                && a.split("[-_]", 2)[0].equalsIgnoreCase(b.split("[-_]", 2)[0]);
    }

    private boolean running(int token) {
        return token == generation && activeBatch && visible();
    }

    private void request(int token, Map<Integer, MessageObject> messages) {
        if (!running(token) || deviceProvider || onDeviceSelected()) return;
        if (messages.isEmpty()) {
            boolean explicit = progress != null;
            finish();
            if (explicit) message(R.string.NabdhReadNoSource);
            onScrollIdle();
            return;
        }
        Map<Integer, MessageObject> current = visibleMessages();
        LinkedHashMap<Integer, String> originals = new LinkedHashMap<>();
        messages.forEach((id, item) -> {
            if (current.get(id) == item) originals.put(id, item.messageOwner.message);
        });
        if (originals.isEmpty()) {
            boolean explicit = progress != null;
            finish();
            if (explicit) message(R.string.NabdhReadTranslationChanged);
            onScrollIdle();
            return;
        }
        int account = chat.getCurrentAccount();
        TLGen_InputPeer peer = MessagesController.getInstance(account).getInputPeer(chat.getDialogId());
        if (peer == null || peer instanceof TLGen_InputPeer_inputPeerEmpty) {
            finish();
            return;
        }
        TLMethod_messages_translateText req = new TLMethod_messages_translateText();
        req.flags = 1;
        req.peer = peer;
        req.id.addAll(originals.keySet());
        req.to_lang = TranslateController.normalizeLanguage(target);
        requestId = ConnectionsManager.getInstance(account).sendRequest(req, (response, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (token != generation) return;
                    requestId = 0;
                    boolean explicit = progress != null;
                    boolean mayApply = running(token);
                    finish();
                    if (!mayApply) return;
                    if (!(response instanceof TLGen_messages_TranslatedText result)
                            || result.result.size() != originals.size()) {
                        followScroll = false;
                        chat.nabdhUpdateReadingShortcut();
                        if (explicit) showMessage(LocaleController.getString(R.string.TranslationFailedAlert2));
                        return;
                    }
                    int i = 0;
                    for (var entry : originals.entrySet()) {
                        TLRPC.TL_textWithEntities text = result.result.get(i++);
                        rememberAttempt(entry.getKey(), entry.getValue());
                        if (text != null && !TextUtils.isEmpty(text.text)) {
                            results.put(entry.getKey(), new Entry(entry.getValue(), format(text)));
                        }
                    }
                    refresh();
                    chat.nabdhUpdateReadingShortcut();
                    onScrollIdle();
                }));
    }

    private TLRPC.TL_textWithEntities format(TLRPC.TL_textWithEntities text) {
        if (keepFormatting || text.entities == null) return text;
        TLRPC.TL_textWithEntities plain = new TLRPC.TL_textWithEntities();
        plain.text = text.text;
        for (TLRPC.MessageEntity entity : text.entities) {
            if (!(entity instanceof TLRPC.TL_messageEntityBold
                    || entity instanceof TLRPC.TL_messageEntityItalic
                    || entity instanceof TLRPC.TL_messageEntityUnderline
                    || entity instanceof TLRPC.TL_messageEntityStrike
                    || entity instanceof TLRPC.TL_messageEntityCode
                    || entity instanceof TLRPC.TL_messageEntityPre
                    || entity instanceof TLRPC.TL_messageEntityBlockquote)) {
                plain.entities.add(entity);
            }
        }
        return plain;
    }

    boolean translateSingleInline(MessageObject item, int messageId) {
        boolean useDevice = onDeviceSelected();
        boolean inline = preferences().getBoolean(NabdhTranslationSettingsActivity.SINGLE_INLINE, false);
        if (!useDevice && !inline) return false;
        if (!chooserVisible() || !chatProviderAvailable() || !eligible(item) || item.getId() != messageId) {
            // A selected local provider must never fall back to a Telegram request.
            if (useDevice) message(R.string.NabdhTranslatorDeviceSkipped);
            return useDevice;
        }
        if (target == null) initPreferences();
        if (useDevice) {
            cancelSingle();
            int token = singleGeneration;
            String original = item.messageOwner.message;
            translateDevice(original, source, target, restrictedLanguages(),
                    () -> token == singleGeneration && onDeviceSelected() && chooserVisible(), (result, reason) -> {
                if (token != singleGeneration || !onDeviceSelected() || !chooserVisible()
                        || !eligible(item) || !TextUtils.equals(original, item.messageOwner.message)) return;
                if (TextUtils.isEmpty(result)) {
                    message(reason == 0 ? R.string.NabdhTranslatorDeviceSkipped : reason);
                } else if (inline) {
                    saveDeviceResult(item.getId(), original, result);
                    refresh();
                } else {
                    showMessage(result);
                }
            });
            return true;
        }
        int account = chat.getCurrentAccount();
        TLGen_InputPeer peer = MessagesController.getInstance(account).getInputPeer(chat.getDialogId());
        if (peer == null || peer instanceof TLGen_InputPeer_inputPeerEmpty) return false;
        cancelSingle();
        int token = singleGeneration;
        String original = item.messageOwner.message;
        TLMethod_messages_translateText request = new TLMethod_messages_translateText();
        request.flags = 1;
        request.peer = peer;
        request.id.add(messageId);
        request.to_lang = TranslateController.normalizeLanguage(target);
        singleRequestId = ConnectionsManager.getInstance(account).sendRequest(request, (response, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (token != singleGeneration) return;
                    singleRequestId = 0;
                    if (!chooserVisible() || onDeviceSelected() || !chatProviderAvailable() || !eligible(item)
                            || !TextUtils.equals(original, item.messageOwner.message)) return;
                    if (response instanceof TLGen_messages_TranslatedText result
                            && result.result.size() == 1 && result.result.get(0) != null
                            && !TextUtils.isEmpty(result.result.get(0).text)) {
                        rememberAttempt(messageId, original);
                        results.put(messageId, new Entry(original, format(result.result.get(0))));
                        refresh();
                    } else {
                        showMessage(LocaleController.getString(R.string.TranslationFailedAlert2));
                    }
                }));
        return true;
    }

    private void cancelSingle() {
        singleGeneration++;
        if (singleRequestId != 0) {
            ConnectionsManager.getInstance(chat.getCurrentAccount()).cancelRequest(singleRequestId, true);
            singleRequestId = 0;
        }
    }

    void bind(MessageObject item) {
        if (followScroll && eligible(item)
                && !TextUtils.equals(attempted.get(item.getId()), item.messageOwner.message)) {
            onScrollIdle();
        }
        Entry entry = !results.isEmpty() && eligible(item) && canShow() && chatProviderAvailable()
                ? results.get(item.getId()) : null;
        if (entry != null && entry.original().equals(item.messageOwner.message)) {
            applied.put(item, true);
            item.nabdhSetReadingTranslation(entry.translation(), showOriginal);
        } else if (item != null && applied.remove(item) != null) {
            item.nabdhSetReadingTranslation(null, false);
        }
    }

    private void refresh() {
        if (chat.getChatListView() == null) return;
        RecyclerListView list = chat.getChatListView();
        for (int i = 0; i < list.getChildCount(); i++) {
            if (list.getChildAt(i) instanceof ChatMessageCell cell) bind(cell.getMessageObject());
        }
        chat.updateVisibleRows();
    }

    void clear() {
        if (reset()) refresh();
        chat.nabdhUpdateReadingShortcut();
    }

    private boolean reset() {
        boolean hadAppliedTranslations = !applied.isEmpty();
        followScroll = false;
        AndroidUtilities.cancelRunOnUIThread(nextVisible);
        cancelSingle();
        finish();
        results.clear();
        attempted.clear();
        for (MessageObject item : new ArrayList<>(applied.keySet())) item.nabdhSetReadingTranslation(null, false);
        applied.clear();
        return hadAppliedTranslations;
    }

    private void cancelRequest() {
        generation++;
        activeBatch = false;
        if (requestId != 0) {
            ConnectionsManager.getInstance(chat.getCurrentAccount()).cancelRequest(requestId, true);
            requestId = 0;
        }
    }

    private void finish() {
        cancelRequest();
        if (progress != null) {
            AlertDialog active = progress;
            progress = null;
            active.dismiss();
        }
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider());
    }

    private void message(int resource) {
        showMessage(label(resource));
    }

    private void showMessage(CharSequence description) {
        if (!chooserVisible()) return;
        chat.showDialog(dialog().setTitle(label(R.string.NabdhReadTitle)).setMessage(description)
                .setPositiveButton(label(R.string.NabdhV1Close), null).create());
    }
}
