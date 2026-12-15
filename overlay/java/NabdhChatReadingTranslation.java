package org.telegram.ui;

import android.text.TextUtils;
import android.view.View;

import java.util.ArrayList;
import java.util.LinkedHashSet;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.TranslateController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.TranslateAlert2;

/** Explicit, foreground translation of a limited batch of visible message IDs. */
final class NabdhChatReadingTranslation {
    private static final int MAX_MESSAGES = 20;
    private record VisibleMessage(int id, int screenTop) {}

    private NabdhChatReadingTranslation() {}

    private static String label(ChatActivity chat, int resource) {
        return NabdhStrings.get(chat.getContext(), resource);
    }

    static boolean available(ChatActivity chat) {
        if (chat.getParentActivity() == null || chat.getChatMode() != ChatActivity.MODE_DEFAULT
                || chat.isSecretChat() || chat.isPeerNoForwards() || chat.getChatListView() == null) {
            return false;
        }
        return MessagesController.getInstance(chat.getCurrentAccount()).isTranslationsManualEnabled();
    }

    static void show(ChatActivity chat) {
        if (!available(chat)) return;
        ArrayList<Integer> ids = visibleIds(chat);
        if (ids.isEmpty()) {
            message(chat, R.string.NabdhReadTranslationEmpty);
            return;
        }
        String language = TranslateAlert2.getToLanguage();
        if (TextUtils.isEmpty(TranslateAlert2.languageName(language))) {
            language = "en";
        }
        confirm(chat, ids, language);
    }

    private static ArrayList<Integer> visibleIds(ChatActivity chat) {
        ArrayList<VisibleMessage> found = new ArrayList<>();
        RecyclerListView list = chat.getChatListView();
        for (int i = 0; i < list.getChildCount(); i++) {
            View view = list.getChildAt(i);
            if (!(view instanceof ChatMessageCell cell) || !view.isShown()
                    || view.getBottom() <= list.getPaddingTop()
                    || view.getTop() >= list.getHeight() - list.getPaddingBottom()) continue;
            MessageObject message = cell.getMessageObject();
            if (message == null || message.messageOwner == null || message.getId() <= 0
                    || message.getDialogId() != chat.getDialogId() || !message.isSent()
                    || message.isEphemeral() || message.isSponsored() || message.isRestrictedMessage
                    || message.messageOwner.noforwards || message.type == MessageObject.TYPE_PAID_MEDIA
                    || message.messageOwner.action != null || TextUtils.isEmpty(message.messageOwner.message)) continue;
            found.add(new VisibleMessage(message.getId(), view.getTop()));
        }
        found.sort(java.util.Comparator.comparingInt(VisibleMessage::screenTop));
        LinkedHashSet<Integer> ids = new LinkedHashSet<>();
        for (VisibleMessage item : found) {
            if (ids.size() == MAX_MESSAGES) break;
            ids.add(item.id());
        }
        return new ArrayList<>(ids);
    }

    private static void confirm(ChatActivity chat, ArrayList<Integer> ids, String target) {
        if (!available(chat) || chat.isPaused()) return;
        chat.showDialog(new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(label(chat, R.string.NabdhReadTranslation))
                .setMessage(NabdhStrings.format(chat.getContext(), R.string.NabdhReadTranslationConfirm,
                        ids.size(), TranslateAlert2.languageName(target)))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setNeutralButton(label(chat, R.string.NabdhDraftLanguage),
                        (dialog, which) -> AndroidUtilities.runOnUIThread(() -> chooseLanguage(chat, ids)))
                .setPositiveButton(LocaleController.getString(R.string.TranslateMessage),
                        (dialog, which) -> AndroidUtilities.runOnUIThread(() -> request(chat, ids, target)))
                .create());
    }

    private static void chooseLanguage(ChatActivity chat, ArrayList<Integer> ids) {
        if (!available(chat) || chat.isPaused()) return;
        ArrayList<TranslateController.Language> languages = TranslateController.getLanguages();
        CharSequence[] labels = new CharSequence[languages.size()];
        for (int i = 0; i < languages.size(); i++) labels[i] = languages.get(i).displayName;
        chat.showDialog(new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(label(chat, R.string.NabdhDraftLanguage))
                .setItems(labels, (dialog, which) -> AndroidUtilities.runOnUIThread(
                        () -> confirm(chat, ids, languages.get(which).code)))
                .create());
    }

    private static void request(ChatActivity chat, ArrayList<Integer> ids, String target) {
        if (!available(chat) || chat.isPaused()) return;
        if (!visibleIds(chat).containsAll(ids)) {
            message(chat, R.string.NabdhReadTranslationChanged);
            return;
        }
        int account = chat.getCurrentAccount();
        long dialogId = chat.getDialogId();
        TLRPC.InputPeer peer = MessagesController.getInstance(account).getInputPeer(dialogId);
        if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty) return;
        TLRPC.TL_messages_translateText req = new TLRPC.TL_messages_translateText();
        req.flags |= 1;
        req.peer = peer;
        req.id.addAll(ids);
        req.to_lang = TranslateController.normalizeLanguage(target);
        AlertDialog progress = new AlertDialog(chat.getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER,
                chat.getResourceProvider());
        ConnectionsManager manager = ConnectionsManager.getInstance(account);
        int[] requestId = {0};
        if (chat.showDialog(progress, ignored -> {
            if (requestId[0] != 0) manager.cancelRequest(requestId[0], true);
        }) == null) return;
        requestId[0] = manager.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            requestId[0] = 0;
            if (!progress.isShowing()) return;
            progress.dismiss();
            if (!available(chat) || chat.isPaused()
                    || chat.getCurrentAccount() != account || chat.getDialogId() != dialogId) return;
            if (response instanceof TLRPC.TL_messages_translateResult result
                    && result.result.size() == ids.size()) {
                showResult(chat, result.result, target);
            } else {
                message(chat, R.string.TranslationFailedAlert2);
            }
        }));
    }

    private static void showResult(ChatActivity chat, ArrayList<TLRPC.TL_textWithEntities> items, String target) {
        StringBuilder translated = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            TLRPC.TL_textWithEntities item = items.get(i);
            if (translated.length() > 0) translated.append("\n\n");
            translated.append(i + 1).append(". ").append(item == null || TextUtils.isEmpty(item.text)
                    ? label(chat, R.string.NabdhReadTranslationUnavailable) : item.text);
        }
        chat.showDialog(new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(TranslateAlert2.languageName(target)).setMessage(translated)
                .setPositiveButton(LocaleController.getString(R.string.OK), null).create());
    }

    private static void message(ChatActivity chat, int resource) {
        chat.showDialog(new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider())
                .setTitle(label(chat, R.string.NabdhReadTranslation)).setMessage(label(chat, resource))
                .setPositiveButton(LocaleController.getString(R.string.OK), null).create());
    }
}
