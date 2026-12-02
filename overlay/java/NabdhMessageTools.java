package org.telegram.ui.Components;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.text.InputFilter;
import android.widget.EditText;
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
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.NabdhSwipeReminder;

/** Local productivity actions for messages and the existing unread dialog cache. */
public final class NabdhMessageTools {
    private static final int MAX_DIGEST_DIALOGS = 12;
    private static final int MAX_SCAN = 240;
    private static final int MAX_CACHED_MESSAGES_PER_CHAT = 8;
    private static final int MAX_VISIBLE_EXCERPTS_PER_CHAT = 3;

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

    public static boolean canUse(BaseFragment fragment, MessageObject message) {
        return message != null && message.messageOwner != null && message.getId() > 0
                && !message.isSponsored() && !message.isEphemeral() && !message.isExpiredStory()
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
                .setTitle(getString(R.string.NabdhV1MessageTools))
                .setItems(new String[] {
                        getString(R.string.NabdhV1FocusMessage),
                        getString(R.string.NabdhV1CreateLinkedNote),
                        getString(R.string.NabdhV1CreateLinkedTask),
                        getString(R.string.NabdhV1RemindMessage),
                        getString(R.string.NabdhV1CheckMessageSafety)
                }, (dialog, which) -> {
                    if (fragment.getCurrentAccount() != account ||
                            fragment.getUserConfig().getClientUserId() != ownerId || !canUse(fragment, source)) return;
                    if (which == 0) {
                        String text = NabdhV1Engine.focus(excerpt(source, 1600), isArabic());
                        if (source.type == MessageObject.TYPE_FILE) {
                            text += "\n\n" + LocaleController.formatString(R.string.NabdhV1AttachedFile,
                                    NabdhV1Engine.bounded(source.getFileName()));
                        }
                        new AlertDialog.Builder(context, fragment.getResourceProvider())
                                .setTitle(getString(R.string.NabdhHFocus))
                                .setMessage(text)
                                .setPositiveButton(getString(R.string.NabdhV1ReturnToMessage),
                                        (d, ignored) -> {
                                            if (fragment.getCurrentAccount() == account
                                                    && fragment.getUserConfig().getClientUserId() == ownerId
                                                    && canUse(fragment, source)) {
                                                fragment.scrollToMessageId(
                                                        source.getId(), 0, true, 0, true, 0);
                                            }
                                        }).show();
                    } else if (which == 3) {
                        remind(context, account, ownerId, dialogId, source.getId());
                    } else if (which == 4) {
                        String text = excerpt(source, 1600);
                        new AlertDialog.Builder(context, fragment.getResourceProvider())
                                .setTitle(getString(R.string.NabdhShieldTitle))
                                .setMessage(NabdhV1Engine.shield(text, isArabic()) + "\n\n"
                                        + NabdhV1Engine.scam(text, isArabic()))
                                .setPositiveButton(getString(R.string.NabdhV1Close), null)
                                .show();
                    } else {
                        composeLinkedNote(fragment, context, source, account, ownerId, which == 2);
                    }
                })
                .setNegativeButton(getString(R.string.NabdhV1Close), null)
                .show();
    }

    private static void composeLinkedNote(ChatActivity fragment, Context context,
                                          MessageObject source, int account, long ownerId, boolean task) {
        EditText input = new EditText(context);
        input.setHint(task ? getString(R.string.NabdhV1TaskHint) : getString(R.string.NabdhV1NoteHint));
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(NabdhWorkspace.MAX_ENTRY)});
        input.setTextDirection(android.view.View.TEXT_DIRECTION_FIRST_STRONG);
        Theme.ResourcesProvider colors = fragment.getResourceProvider();
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, colors));
        input.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, colors));
        new AlertDialog.Builder(context, fragment.getResourceProvider())
                .setTitle(task ? getString(R.string.NabdhV1LinkedTask) : getString(R.string.NabdhV1LinkedNote))
                .setView(input)
                .setNegativeButton(getString(R.string.NabdhV1Cancel), null)
                .setPositiveButton(getString(R.string.NabdhV1SaveItem), (dialog, ignored) -> {
                    if (fragment.getCurrentAccount() != account
                            || fragment.getUserConfig().getClientUserId() != ownerId || !canUse(fragment, source)) return;
                    String text = NabdhV1Engine.bounded(input.getText());
                    if (text.isEmpty()) return;
                    try {
                        NabdhWorkspace.save(context, text, "linked-note",
                                account, ownerId, source.getDialogId(), source.getId(), task);
                        Toast.makeText(context, getString(R.string.NabdhV1SavedItem), Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(context, getString(R.string.NabdhV1SaveItemFailed),
                                Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private static String excerpt(MessageObject message, int limit) {
        String value = NabdhV1Engine.bounded(message.messageOwner.message);
        if (value.isEmpty()) value = NabdhV1Engine.bounded(message.messageText);
        if (value.isEmpty()) return getString(R.string.NabdhV1MediaMessage);
        if (value.length() <= limit) return value;
        int end = Character.isHighSurrogate(value.charAt(limit - 1)) ? limit - 1 : limit;
        return value.substring(0, end);
    }

    private static void remind(Context context, int account, long ownerId, long dialogId, int messageId) {
        long now = System.currentTimeMillis();
        if (NabdhSwipeReminder.getScheduledTime(context, account, dialogId) > now) {
            Toast.makeText(context, getString(R.string.NabdhV1ReminderAlreadySet), Toast.LENGTH_SHORT).show();
            return;
        }
        if (!androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Toast.makeText(context, getString(R.string.NabdhV1ReminderEnableNotifications), Toast.LENGTH_SHORT).show();
            return;
        }
        boolean scheduled = NabdhSwipeReminder.scheduleMessage(
                context, account, ownerId, dialogId, messageId, now + 3600000L);
        Toast.makeText(context, scheduled
                ? getString(R.string.NabdhV1ReminderScheduled)
                : getString(R.string.NabdhV1ReminderFailed), Toast.LENGTH_SHORT).show();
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
        List<TLRPC.Dialog> dialogs = controller.getAllDialogs();
        for (int i = 0; i < Math.min(dialogs.size(), MAX_SCAN)
                && summaries.size() < MAX_DIGEST_DIALOGS; i++) {
            TLRPC.Dialog dialog = dialogs.get(i);
            if (!(dialog instanceof TLRPC.TL_dialog) || dialog.unread_count <= 0
                    || !canAccess(fragment, dialog.id)) continue;
            String title;
            if (dialog.id > 0) {
                TLRPC.User user = controller.getUser(dialog.id);
                if (user == null) continue;
                title = UserObject.getUserName(user);
            } else {
                TLRPC.Chat chat = controller.getChat(-dialog.id);
                if (chat == null) continue;
                title = chat.title;
            }
            String summary = LocaleController.formatString(
                    R.string.NabdhV1UnreadDigestRow, title, dialog.unread_count);
            summaries.add(summary);
            sources.add(dialog.id);
        }
        if (sources.isEmpty()) {
            showDigest(fragment, account, ownerId, summaries, sources, new ArrayList<>());
            return;
        }
        MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            List<List<TLRPC.Message>> cache = new ArrayList<>(sources.size());
            for (long dialogId : sources) {
                cache.add(readCachedUnread(storage, dialogId));
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (!digestContextValid(fragment, account, ownerId)) return;
                List<String> visibleSummaries = new ArrayList<>();
                List<Long> visibleSources = new ArrayList<>();
                List<Integer> visibleTargets = new ArrayList<>();
                for (int i = 0; i < sources.size(); i++) {
                    long dialogId = sources.get(i);
                    if (!canAccess(fragment, dialogId)) continue;
                    StringBuilder summary = new StringBuilder(summaries.get(i));
                    int target = 0;
                    int count = 0;
                    for (TLRPC.Message cached : cache.get(i)) {
                        MessageObject message = new MessageObject(account, cached, false, false);
                        if (!canUse(fragment, message) || message.getDialogId() != dialogId) continue;
                        String line = excerpt(message, 150);
                        if (line.isEmpty()) continue;
                        if (count == 0 && (dialogId > 0 || !controller.isForum(dialogId))) {
                            target = message.getId();
                        }
                        summary.append("\n• ").append(line);
                        if (++count >= MAX_VISIBLE_EXCERPTS_PER_CHAT) break;
                    }
                    visibleSummaries.add(summary.toString());
                    visibleSources.add(dialogId);
                    visibleTargets.add(target);
                }
                showDigest(fragment, account, ownerId, visibleSummaries, visibleSources, visibleTargets);
            });
        });
    }

    private static List<TLRPC.Message> readCachedUnread(MessagesStorage storage, long dialogId) {
        List<TLRPC.Message> result = new ArrayList<>();
        SQLiteCursor cursor = null;
        try {
            // Use the same unread-state flags as Telegram. This is a bounded, read-only
            // snapshot from the existing account database; no server request or read receipt.
            cursor = storage.getDatabase().queryFinalized(
                    "SELECT mid, date, read_state, data FROM messages_v2 WHERE uid = " + dialogId
                            + " AND out = 0 AND mid > 0 AND ttl = 0 AND read_state IN (0,2)"
                            + " ORDER BY mid DESC LIMIT " + MAX_CACHED_MESSAGES_PER_CHAT);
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
                    result.add(message);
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
        return !fragment.isFinished && fragment.getParentActivity() != null
                && fragment.getCurrentAccount() == account
                && fragment.getUserConfig().getClientUserId() == ownerId;
    }

    private static void showDigest(BaseFragment fragment, int account, long ownerId,
                                   List<String> summaries, List<Long> sources, List<Integer> targets) {
        if (!digestContextValid(fragment, account, ownerId)) return;
        Context context = fragment.getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context, fragment.getResourceProvider())
                .setTitle(getString(R.string.NabdhV1UnreadDigestTitle))
                .setNegativeButton(getString(R.string.NabdhV1Close), null);
        if (summaries.isEmpty()) {
            builder.setMessage(getString(R.string.NabdhV1UnreadDigestEmpty));
        } else {
            builder.setMessage(getString(R.string.NabdhV1UnreadDigestScope));
            builder.setItems(summaries.toArray(new String[0]), (dialog, which) -> {
                if (digestContextValid(fragment, account, ownerId) && canAccess(fragment, sources.get(which))) {
                    openMessage(fragment, sources.get(which), targets.get(which));
                }
            });
        }
        builder.show();
    }
}
