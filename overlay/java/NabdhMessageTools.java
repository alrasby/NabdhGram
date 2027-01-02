package org.telegram.ui.Components;

import android.content.Context;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.TLGen_Chat;
import org.telegram.tlgen.TLGen_Dialog;
import org.telegram.tlgen.TLGen_Dialog_dialog;
import org.telegram.tlgen.TLGen_User;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.NabdhStrings;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.Forum.ForumUtilities;

/** Local productivity actions for messages and the existing unread dialog cache. */
public final class NabdhMessageTools {
    private static final int MAX_DIGEST_DIALOGS = 12;
    private static final int MAX_SCAN = 240;
    private static final int MAX_CACHED_MESSAGES_PER_CHAT = 8;
    private static final int MAX_VISIBLE_EXCERPTS_PER_CHAT = 3;

    private record CachedUnread(TLRPC.Message message, int topicId) {}
    private record DigestExcerpt(String text, int messageId, int topicId, int priority) {}
    private record DigestRow(CharSequence text, long dialogId, int messageId, int topicId, int priority) {}

    private NabdhMessageTools() {}

    public static boolean isArabic() {
        java.util.Locale locale = LocaleController.getInstance().getCurrentLocale();
        return locale != null && "ar".equals(locale.getLanguage());
    }

    static boolean canAccess(BaseFragment fragment, long dialogId) {
        Context context = fragment.getParentActivity();
        return context != null && dialogId != 0 && !DialogObject.isEncryptedDialog(dialogId)
                && !fragment.getMessagesController().isPeerNoForwards(dialogId)
                && !NabdhChatLock.isLocked(context, fragment.getCurrentAccount(), dialogId);
    }

    public static boolean hasTextSpoiler(TLRPC.Message message) {
        if (message.entities != null) {
            for (TLRPC.MessageEntity entity : message.entities) {
                if (entity instanceof TLRPC.TL_messageEntitySpoiler) return true;
            }
        }
        return false;
    }

    public static boolean canUse(BaseFragment fragment, MessageObject message) {
        return message != null && message.messageOwner != null && message.getId() > 0
                && !message.isRestrictedMessage && !message.isSponsored() && !message.isEphemeral() && !message.isExpiredStory()
                && !message.isSecretMedia() && !message.isHiddenSensitive()
                && !message.hasMediaSpoilers()
                && !message.messageOwner.noforwards && message.messageOwner.ttl_period == 0
                && message.type != MessageObject.TYPE_PAID_MEDIA
                && !(message.messageOwner instanceof TLRPC.TL_messageService)
                && canAccess(fragment, message.getDialogId());
    }

    public static void show(ChatActivity fragment, MessageObject source) {
        if (!canUse(fragment, source)) return;
        Context context = fragment.getParentActivity();
        int account = fragment.getCurrentAccount();
        long ownerId = fragment.getUserConfig().getClientUserId();
        if (ownerId == 0) return;
        long dialogId = source.getDialogId();
        new AlertDialog.Builder(context, fragment.getResourceProvider())
                .setTitle(NabdhStrings.get(context, R.string.NabdhV1MessageTools))
                .setItems(new String[] {
                        NabdhStrings.get(context, R.string.NabdhV1FocusMessage),
                        NabdhStrings.get(context, R.string.NabdhV1CreateLinkedNote),
                        NabdhStrings.get(context, R.string.NabdhV1CreateLinkedTask),
                        NabdhStrings.get(context, R.string.NabdhV1RemindMessage),
                        NabdhStrings.get(context, R.string.NabdhV1CheckMessageSafety)
                }, (dialog, which) -> {
                    if (fragment.getCurrentAccount() != account ||
                            fragment.getUserConfig().getClientUserId() != ownerId || !canUse(fragment, source)) return;
                    if (which == 0) {
                        String text = NabdhV1Engine.focus(excerpt(context, source, 1600), isArabic());
                        if (source.type == MessageObject.TYPE_FILE) {
                            text += "\n\n" + NabdhStrings.format(context, R.string.NabdhV1AttachedFile,
                                    NabdhV1Engine.bounded(source.getDocumentName()));
                        }
                        new AlertDialog.Builder(context, fragment.getResourceProvider())
                                .setTitle(NabdhStrings.get(context, R.string.NabdhHFocus))
                                .setMessage(text)
                                .setNeutralButton(NabdhStrings.get(context, R.string.NabdhV1CreateLinkedTask),
                                        (d, ignored) -> {
                                            if (fragment.getCurrentAccount() == account
                                                    && fragment.getUserConfig().getClientUserId() == ownerId
                                                    && canUse(fragment, source)) {
                                                AndroidUtilities.runOnUIThread(() -> composeLinkedNote(
                                                        fragment, context, source, account, ownerId, true));
                                            }
                                        })
                                .setPositiveButton(NabdhStrings.get(context, R.string.NabdhV1ReturnToMessage),
                                        (d, ignored) -> {
                                            if (fragment.getCurrentAccount() == account
                                                    && fragment.getUserConfig().getClientUserId() == ownerId
                                                    && canUse(fragment, source)) {
                                                fragment.scrollToMessageId(
                                                        source.getId(), 0, true, 0, true, 0);
                                            }
                                        }).show();
                    } else if (which == 3) {
                        AndroidUtilities.runOnUIThread(() -> NabdhReminderCenter.chooseTime(fragment, dialogId, source.getId()));
                    } else if (which == 4) {
                        String text = excerpt(context, source, 1600);
                        boolean arabic = isArabic();
                        List<String> destinations = linkDestinations(source);
                        String caution = hasMisleadingLink(source)
                                ? (arabic ? "⚠ اسم الموقع في النص يختلف عن وجهة الرابط.\n\n"
                                          : "⚠ The site shown in the text differs from the link destination.\n\n")
                                : "";
                        new AlertDialog.Builder(context, fragment.getResourceProvider())
                                .setTitle(NabdhStrings.get(context, R.string.NabdhShieldTitle))
                                .setMessage(caution + NabdhV1Engine.shield(text, destinations, arabic) + "\n\n"
                                        + NabdhV1Engine.scam(text, arabic))
                                .setPositiveButton(NabdhStrings.get(context, R.string.NabdhV1Close), null)
                                .show();
                    } else {
                        composeLinkedNote(fragment, context, source, account, ownerId, which == 2);
                    }
                })
                .setNegativeButton(NabdhStrings.get(context, R.string.NabdhV1Close), null)
                .show();
    }

    private static List<String> linkDestinations(MessageObject source) {
        List<String> destinations = new ArrayList<>();
        if (source.messageOwner.entities == null) return destinations;
        for (TLRPC.MessageEntity entity : source.messageOwner.entities) {
            if (entity instanceof TLRPC.TL_messageEntityTextUrl link) {
                destinations.add(link.url);
                if (destinations.size() == 32) break;
            }
        }
        return destinations;
    }

    private static boolean hasMisleadingLink(MessageObject source) {
        String text = source.messageOwner.message;
        if (text == null || source.messageOwner.entities == null) return false;
        int links = 0;
        for (TLRPC.MessageEntity entity : source.messageOwner.entities) {
            if (entity instanceof TLRPC.TL_messageEntityTextUrl link) {
                if (++links > 32) break;
                int start = entity.offset;
                int length = entity.length;
                if (start >= 0 && length > 0 && length <= 2048 && length <= text.length() - start
                        && NabdhV1Engine.displayedDestinationMismatch(text.substring(start, start + length), link.url)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void composeLinkedNote(ChatActivity fragment, Context context,
                                          MessageObject source, int account, long ownerId, boolean task) {
        EditText input = new EditText(context);
        input.setHint(task ? NabdhStrings.get(context, R.string.NabdhV1TaskHint) : NabdhStrings.get(context, R.string.NabdhV1NoteHint));
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(NabdhWorkspace.MAX_ENTRY)});
        input.setTextDirection(android.view.View.TEXT_DIRECTION_FIRST_STRONG);
        Theme.ResourcesProvider colors = fragment.getResourceProvider();
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, colors));
        input.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, colors));
        new AlertDialog.Builder(context, fragment.getResourceProvider())
                .setTitle(task ? NabdhStrings.get(context, R.string.NabdhV1LinkedTask) : NabdhStrings.get(context, R.string.NabdhV1LinkedNote))
                .setView(input)
                .setNegativeButton(NabdhStrings.get(context, R.string.NabdhV1Cancel), null)
                .setPositiveButton(NabdhStrings.get(context, R.string.NabdhV1SaveItem), (dialog, ignored) -> {
                    if (fragment.getCurrentAccount() != account
                            || fragment.getUserConfig().getClientUserId() != ownerId || !canUse(fragment, source)) return;
                    String text = NabdhV1Engine.bounded(input.getText());
                    if (text.isEmpty()) return;
                    try {
                        NabdhWorkspace.save(context, text, "linked-note",
                                account, ownerId, source.getDialogId(), source.getId(), task);
                        Toast.makeText(context, NabdhStrings.get(context, R.string.NabdhV1SavedItem), Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(context, NabdhStrings.get(context, R.string.NabdhV1SaveItemFailed),
                                Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private static String excerpt(Context context, MessageObject message, int limit) {
        String value = NabdhV1Engine.bounded(message.messageOwner.message);
        if (value.isEmpty()) value = NabdhV1Engine.bounded(message.messageText);
        if (value.isEmpty()) return NabdhStrings.get(context, R.string.NabdhV1MediaMessage);
        if (value.length() <= limit) return value;
        int end = Character.isHighSurrogate(value.charAt(limit - 1)) ? limit - 1 : limit;
        return value.substring(0, end);
    }

    static void openMessage(BaseFragment fragment, long dialogId, int messageId) {
        if (!canAccess(fragment, dialogId)) return;
        Bundle args = new Bundle();
        args.putLong(dialogId > 0 ? "user_id" : "chat_id", Math.abs(dialogId));
        if (messageId > 0) args.putInt("message_id", messageId);
        if (fragment.getMessagesController().checkCanOpenChat(args, fragment)) {
            ChatActivity chat = new ChatActivity(args);
            chat.setCurrentAccount(fragment.getCurrentAccount());
            fragment.presentFragment(chat);
        }
    }

    public static void showUnreadDigest(BaseFragment fragment) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        int account = fragment.getCurrentAccount();
        long ownerId = fragment.getUserConfig().getClientUserId();
        if (ownerId == 0) return;
        MessagesController controller = fragment.getMessagesController();
        List<String> summaries = new ArrayList<>();
        List<Long> sources = new ArrayList<>();
        List<Boolean> forums = new ArrayList<>();
        List<TLGen_Dialog> dialogs = controller.getAllDialogs();
        for (int i = 0; i < Math.min(dialogs.size(), MAX_SCAN)
                && summaries.size() < MAX_DIGEST_DIALOGS; i++) {
            TLGen_Dialog dialog = dialogs.get(i);
            if (!(dialog instanceof TLGen_Dialog_dialog)) continue;
            boolean forum = controller.isForum(dialog.id);
            if (dialog.id > 0 && forum) continue;
            int unread = dialog.unread_count;
            if (unread <= 0 && forum) unread = controller.getTopicsController().getForumUnreadCount(-dialog.id)[3];
            if (unread <= 0 || !canAccess(fragment, dialog.id)) continue;
            String title;
            if (dialog.id > 0) {
                TLGen_User user = controller.getUser(dialog.id);
                if (user == null) continue;
                title = UserObject.getUserName(user);
            } else {
                TLGen_Chat chat = controller.getChat(-dialog.id);
                if (chat == null) continue;
                title = chat.title;
            }
            String summary = NabdhStrings.format(context,
                    R.string.NabdhV1UnreadDigestRow, title, unread);
            summaries.add(summary);
            sources.add(dialog.id);
            forums.add(forum);
        }
        if (sources.isEmpty()) {
            showDigest(fragment, account, ownerId, java.util.Collections.emptyList());
            return;
        }
        MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            List<List<CachedUnread>> cache = new ArrayList<>(sources.size());
            for (int i = 0; i < sources.size(); i++) {
                cache.add(readCachedUnread(storage, sources.get(i), forums.get(i)));
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (!digestContextValid(fragment, account, ownerId)) return;
                List<DigestRow> rows = new ArrayList<>();
                for (int i = 0; i < sources.size(); i++) {
                    long dialogId = sources.get(i);
                    if (!canAccess(fragment, dialogId)) continue;
                    String summary = summaries.get(i);
                    List<DigestExcerpt> excerpts = new ArrayList<>();
                    for (CachedUnread cached : cache.get(i)) {
                        TLRPC.TL_forumTopic topic = null;
                        if (cached.topicId() != 0) {
                            topic = controller.getTopicsController().findTopic(-dialogId, cached.topicId());
                            if (topic == null || topic.hidden || topic.unread_count <= 0
                                    || cached.message().id <= topic.read_inbox_max_id) continue;
                        }
                        MessageObject message = new MessageObject(account, cached.message(), false, false);
                        if (!canUse(fragment, message) || message.getDialogId() != dialogId) continue;
                        String line = excerpt(context, message, 150);
                        if (line.isEmpty()) continue;
                        String display = topic == null ? line : NabdhV1Engine.bounded(topic.title) + " — " + line;
                        boolean mentioned = cached.message().mentioned;
                        boolean reply = cached.message().reply_to instanceof TLRPC.TL_messageReplyHeader;
                        if (mentioned || reply) {
                            display = NabdhStrings.get(context, mentioned
                                    ? R.string.NabdhDigestMention : R.string.NabdhDigestReply) + " · " + display;
                        }
                        excerpts.add(new DigestExcerpt(display, message.getId(), cached.topicId(),
                                NabdhV1Engine.digestPriority(line, mentioned, reply)));
                    }
                    if (excerpts.isEmpty()) continue;
                    java.util.Collections.sort(excerpts, (a, b) -> Integer.compare(b.priority(), a.priority()));
                    for (int j = 0; j < Math.min(excerpts.size(), MAX_VISIBLE_EXCERPTS_PER_CHAT); j++) {
                        DigestExcerpt target = excerpts.get(j);
                        rows.add(new DigestRow(summary + "\n" + target.text(), dialogId,
                                target.messageId(), target.topicId(), target.priority()));
                    }
                }
                rows.sort((a, b) -> Integer.compare(b.priority(), a.priority()));
                showDigest(fragment, account, ownerId, rows);
            });
        });
    }

    private static List<CachedUnread> readCachedUnread(MessagesStorage storage, long dialogId, boolean forum) {
        List<CachedUnread> result = new ArrayList<>();
        SQLiteCursor cursor = null;
        try {
            // Use the same unread-state flags as Telegram. This is a bounded, read-only
            // snapshot from the existing account database; no server request or read receipt.
            String query = forum
                    ? "SELECT m.mid, m.date, m.read_state, m.data, m.topic_id FROM messages_topics m"
                            + " JOIN topics t ON t.did = m.uid AND t.topic_id = m.topic_id"
                            + " WHERE m.uid = " + dialogId + " AND t.hidden = 0 AND t.unread_count > 0"
                            + " AND m.mid > t.max_read_id"
                    : "SELECT m.mid, m.date, m.read_state, m.data, 0 FROM messages_v2 m WHERE m.uid = " + dialogId;
            cursor = storage.getDatabase().queryFinalized(query
                    + " AND m.out = 0 AND m.mid > 0 AND m.ttl = 0 AND m.read_state IN (0,2)"
                    + " ORDER BY m.mid DESC LIMIT " + MAX_CACHED_MESSAGES_PER_CHAT);
            while (cursor.next()) {
                NativeByteBuffer data = cursor.byteBufferValue(3);
                if (data == null) continue;
                try {
                    TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    if (message == null) continue;
                    message.id = cursor.intValue(0);
                    message.date = cursor.intValue(1);
                    message.dialog_id = dialogId;
                    MessageObject.setUnreadFlags(message, cursor.intValue(2));
                    result.add(new CachedUnread(message, cursor.intValue(4)));
                } finally {
                    data.reuse();
                }
            }
        } catch (Exception error) {
            FileLog.e(error);
        } finally {
            if (cursor != null) cursor.dispose();
        }
        return result;
    }

    private static boolean digestContextValid(BaseFragment fragment, int account, long ownerId) {
        return !fragment.isFinished && !fragment.isPaused() && fragment.isLastFragment()
                && fragment.getParentActivity() != null
                && fragment.getCurrentAccount() == account
                && fragment.getUserConfig().getClientUserId() == ownerId;
    }

    private static void showDigest(BaseFragment fragment, int account, long ownerId,
                                   List<DigestRow> rows) {
        if (!digestContextValid(fragment, account, ownerId)) return;
        Context context = fragment.getParentActivity();
        Theme.ResourcesProvider colors = fragment.getResourceProvider();
        AlertDialog.Builder builder = new AlertDialog.Builder(context, colors)
                .setTitle(NabdhStrings.get(context, R.string.NabdhV1UnreadDigestTitle))
                .setNegativeButton(NabdhStrings.get(context, R.string.NabdhV1Close), null)
                .setMessage(NabdhStrings.get(context, rows.isEmpty()
                        ? R.string.NabdhV1UnreadDigestEmpty : R.string.NabdhV1UnreadDigestScope));
        if (rows.isEmpty()) {
            fragment.showDialog(builder.create());
            return;
        }

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setLayoutDirection(LocaleController.isRTL
                ? LinearLayout.LAYOUT_DIRECTION_RTL : LinearLayout.LAYOUT_DIRECTION_LTR);
        builder.setView(list);
        AlertDialog dialog = builder.create();
        for (DigestRow row : rows) {
            TextView item = new TextView(context);
            item.setText(row.text());
            item.setTextSize(14);
            item.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, colors));
            item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            item.setMinHeight(AndroidUtilities.dp(48));
            item.setPaddingRelative(AndroidUtilities.dp(24), AndroidUtilities.dp(10),
                    AndroidUtilities.dp(24), AndroidUtilities.dp(10));
            item.setBackground(Theme.getSelectorDrawable(false, colors));
            item.setFocusable(true);
            item.setOnClickListener(view -> {
                if (!dialog.isShowing()) return;
                dialog.dismiss();
                AndroidUtilities.runOnUIThread(() -> openDigestRow(fragment, account, ownerId, row));
            });
            list.addView(item, new LinearLayout.LayoutParams(-1, -2));
        }
        fragment.showDialog(dialog);
    }

    private static void openDigestRow(BaseFragment fragment, int account, long ownerId, DigestRow row) {
        if (!digestContextValid(fragment, account, ownerId) || fragment.getVisibleDialog() != null) return;
        MessagesController controller = fragment.getMessagesController();
        long dialogId = row.dialogId();
        boolean forum = controller.isForum(dialogId);
        if (!canAccess(fragment, dialogId) || (dialogId > 0 && controller.getUser(dialogId) == null)
                || (dialogId < 0 && controller.getChat(-dialogId) == null)
                || forum != (row.topicId() > 0)) {
            digestUnavailable(fragment);
            return;
        }
        Bundle args = new Bundle();
        args.putLong(dialogId > 0 ? "user_id" : "chat_id", Math.abs(dialogId));
        args.putInt("message_id", row.messageId());
        if (!controller.checkCanOpenChat(args, fragment)) return;

        ChatActivity chat;
        if (forum) {
            TLRPC.TL_forumTopic topic = controller.getTopicsController().findTopic(-dialogId, row.topicId());
            chat = topic != null && !topic.hidden
                    ? ForumUtilities.getChatActivityForTopic(fragment, -dialogId, topic, row.messageId(), args)
                    : null;
        } else {
            chat = new ChatActivity(args);
        }
        if (chat != null) {
            chat.setCurrentAccount(account);
            if (fragment.presentFragment(chat)) return;
        }
        digestUnavailable(fragment);
    }

    private static void digestUnavailable(BaseFragment fragment) {
        Context context = fragment.getParentActivity();
        if (context != null) {
            Toast.makeText(context, NabdhStrings.get(context, R.string.NabdhV1UnreadDigestUnavailable),
                    Toast.LENGTH_SHORT).show();
        }
    }
}
