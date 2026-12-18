package org.telegram.ui.Components;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.NabdhChatLockActivity;
import org.telegram.ui.NabdhStrings;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.List;

/** Read-only preview of locally cached messages, with explicit navigation actions. */
public final class NabdhSmartView {
    private final DialogsActivity parent;
    private final Activity activity;
    private final int account;
    private final long owner;
    private final long dialogId;
    private final Runnable select;
    private final Runnable markRead;
    private BottomSheet sheet;

    private NabdhSmartView(DialogsActivity parent, long dialogId, Runnable select, Runnable markRead) {
        this.parent = parent;
        activity = parent.getParentActivity();
        account = parent.getCurrentAccount();
        owner = parent.getUserConfig().getClientUserId();
        this.dialogId = dialogId;
        this.select = select;
        this.markRead = markRead;
    }

    public static boolean show(DialogsActivity parent, long dialogId, Runnable select, Runnable markRead) {
        if (parent.getParentActivity() == null || dialogId == 0
                || DialogObject.isEncryptedDialog(dialogId)
                || (!DialogObject.isUserDialog(dialogId) && !DialogObject.isChatDialog(dialogId))) return false;
        return new NabdhSmartView(parent, dialogId, select, markRead).open();
    }

    private boolean current() {
        return parent.getParentActivity() == activity && !activity.isFinishing()
                && parent.getCurrentAccount() == account && parent.getUserConfig().getClientUserId() == owner
                && parent.nabdhIsSmartViewHost();
    }

    private boolean open() {
        if (!current()) return false;
        boolean locked = NabdhChatLock.isLocked(activity, account, dialogId);
        boolean showMessages = !locked && NabdhMessageTools.canAccess(parent, dialogId);
        LinearLayout root = column();
        root.setPadding(dp(20), dp(8), dp(20), dp(16));
        root.setLayoutDirection(LocaleController.isRTL ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        androidx.core.view.ViewCompat.setAccessibilityPaneTitle(root, label(R.string.NabdhSmartViewTitle));

        LinearLayout heading = new LinearLayout(activity);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        BackupImageView image = new BackupImageView(activity);
        image.setRoundRadius(dp(22));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        MessagesController controller = MessagesController.getInstance(account);
        var peer = controller.getUserOrChat(dialogId);
        AvatarDrawable avatar = new AvatarDrawable();
        if (peer instanceof TLRPC.User user) avatar.setInfo(account, user);
        else if (peer instanceof TLRPC.Chat chat) avatar.setInfo(account, chat);
        if (peer != null) image.setForUserOrChat(peer, avatar);
        heading.addView(image, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout title = column();
        title.setPaddingRelative(dp(12), 0, 0, 0);
        TextView name = text(DialogObject.getName(account, dialogId), 19, Theme.key_dialogTextBlack);
        name.setTypeface(AndroidUtilities.bold());
        androidx.core.view.ViewCompat.setAccessibilityHeading(name, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        title.addView(name);
        TLRPC.Dialog dialog = controller.dialogs_dict.get(dialogId);
        int unread = dialog == null ? 0 : dialog.unread_count;
        title.addView(text(unread > 0 ? LocaleController.formatPluralString("NewMessages", unread)
                : label(R.string.NabdhSmartViewTitle), 13, Theme.key_dialogTextGray));
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(heading);

        LinearLayout messages = column();
        messages.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView status = text(label(showMessages ? R.string.NabdhSmartViewCached :
                locked ? R.string.NabdhSmartViewProtected : R.string.NabdhSmartViewUnavailable),
                14, Theme.key_dialogTextGray);
        messages.addView(status);
        ScrollView scroll = new ScrollView(activity) {
            @Override protected void onMeasure(int w, int h) {
                int limit = Math.min(dp(260), AndroidUtilities.displaySize.y / 3);
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
            }
        };
        scroll.addView(messages);
        scroll.setBackground(Theme.createRoundRectDrawable(dp(18), color(Theme.key_windowBackgroundGray)));
        LinearLayout.LayoutParams preview = new LinearLayout.LayoutParams(-1, -2);
        preview.topMargin = dp(12);
        preview.bottomMargin = dp(8);
        root.addView(scroll, preview);

        LinearLayout primary = new LinearLayout(activity);
        primary.addView(action(R.string.NabdhSmartViewOpen, () -> navigate(false)), new LinearLayout.LayoutParams(0, dp(48), 1f));
        if (canSchedule()) {
            primary.addView(action(R.string.NabdhSmartViewSchedule, () -> navigate(true)), new LinearLayout.LayoutParams(0, dp(48), 1f));
        }
        root.addView(primary);
        LinearLayout secondary = new LinearLayout(activity);
        secondary.addView(action(locked ? R.string.NabdhSmartViewUnlock : R.string.NabdhSmartViewLock,
                () -> changeLock(locked)), new LinearLayout.LayoutParams(0, dp(48), 1f));
        if (select != null) secondary.addView(action(R.string.NabdhSmartViewSelect, select), new LinearLayout.LayoutParams(0, dp(48), 1f));
        if (markRead != null && !locked) secondary.addView(action(R.string.NabdhSmartViewRead, markRead), new LinearLayout.LayoutParams(0, dp(48), 1f));
        root.addView(secondary);

        sheet = new BottomSheet.Builder(activity, false, parent.getResourceProvider()).setCustomView(root).create();
        if (parent.showDialog(sheet) == null) return false;
        if (showMessages) load(messages, status);
        return true;
    }

    private void load(LinearLayout container, TextView status) {
        ArrayList<TLRPC.Message> cachedDialogHeads = new ArrayList<>();
        var dialogHeads = MessagesController.getInstance(account).dialogMessage.get(dialogId);
        if (dialogHeads != null) {
            for (MessageObject head : dialogHeads) {
                if (head != null && head.messageOwner != null && head.getDialogId() == dialogId) {
                    cachedDialogHeads.add(head.messageOwner);
                }
            }
        }
        MessagesStorage storage = MessagesStorage.getInstance(account);
        boolean forum = MessagesController.getInstance(account).isForum(dialogId);
        storage.getStorageQueue().postRunnable(() -> {
            List<TLRPC.Message> data = new ArrayList<>();
            SQLiteCursor cursor = null;
            try {
                String table = forum ? "messages_topics m JOIN topics t ON t.did = m.uid AND t.topic_id = m.topic_id"
                        : "messages_v2 m";
                cursor = storage.getDatabase().queryFinalized("SELECT m.mid, m.date, m.data FROM " + table
                        + " WHERE m.uid = " + dialogId + " AND m.mid > 0 AND m.ttl = 0"
                        + (forum ? " AND t.hidden = 0" : "") + " ORDER BY m.date DESC, m.mid DESC LIMIT 16");
                while (cursor.next()) {
                    NativeByteBuffer bytes = cursor.byteBufferValue(2);
                    if (bytes == null) continue;
                    try {
                        TLRPC.Message message = TLRPC.Message.TLdeserialize(bytes, bytes.readInt32(false), false);
                        if (message == null) continue;
                        message.id = cursor.intValue(0);
                        message.date = cursor.intValue(1);
                        message.dialog_id = dialogId;
                        data.add(message);
                    } finally {
                        bytes.reuse();
                    }
                }
            } catch (Exception unavailable) {
                data.clear();
            } finally {
                if (cursor != null) cursor.dispose();
            }
            AndroidUtilities.runOnUIThread(() -> {
                LinkedHashMap<Integer, TLRPC.Message> candidates = new LinkedHashMap<>();
                for (TLRPC.Message head : cachedDialogHeads) candidates.put(head.id, head);
                for (TLRPC.Message stored : data) candidates.putIfAbsent(stored.id, stored);
                ArrayList<TLRPC.Message> ordered = new ArrayList<>(candidates.values());
                ordered.sort(Comparator.<TLRPC.Message>comparingInt(message -> message.date)
                        .thenComparingInt(message -> message.id).reversed());
                render(container, status, ordered);
            });
        });
    }

    private void render(LinearLayout container, TextView status, List<TLRPC.Message> data) {
        if (!current() || !sheet.isShowing()) return;
        if (!NabdhMessageTools.canAccess(parent, dialogId)) {
            status.setText(label(R.string.NabdhSmartViewProtected));
            return;
        }
        List<MessageObject> allowed = new ArrayList<>();
        for (TLRPC.Message raw : data) {
            if (NabdhMessageTools.hasTextSpoiler(raw)) continue;
            MessageObject message = new MessageObject(account, raw, false, false);
            if (message.getDialogId() == dialogId && NabdhMessageTools.canUse(parent, message)
                    && (!TextUtils.isEmpty(raw.message) || mediaLabel(message) != 0)) {
                allowed.add(message);
            }
            if (allowed.size() == 4) break;
        }
        if (allowed.isEmpty()) {
            status.setText(label(R.string.NabdhSmartViewEmpty));
            return;
        }
        status.setVisibility(View.GONE);
        Collections.reverse(allowed);
        for (MessageObject message : allowed) {
            TLRPC.Message raw = message.messageOwner;
            String excerpt = raw.message == null ? "" : raw.message.trim();
            if (excerpt.length() > 320) excerpt = excerpt.substring(0, 320) + "…";
            LinearLayout bubble = column();
            bubble.setPadding(dp(12), dp(7), dp(12), dp(8));
            bubble.setBackground(Theme.createRoundRectDrawable(dp(14),
                    color(raw.out ? Theme.key_chat_outBubble : Theme.key_chat_inBubble)));
            var media = cachedThumbnail(message);
            if (media != null) {
                BackupImageView thumbnail = new BackupImageView(activity);
                thumbnail.setRoundRadius(dp(10));
                thumbnail.setImage(media.getAbsolutePath(), "240_140", (android.graphics.drawable.Drawable) null);
                bubble.addView(thumbnail, new LinearLayout.LayoutParams(-1, dp(100)));
            }
            int mediaTitle = mediaLabel(message);
            if (mediaTitle != 0) {
                TextView kind = text(LocaleController.getString(mediaTitle), 13, Theme.key_dialogTextGray);
                kind.setTypeface(AndroidUtilities.bold());
                bubble.addView(kind);
            }
            if (!excerpt.isEmpty()) {
                TextView content = text(excerpt, 15, raw.out ? Theme.key_chat_messageTextOut : Theme.key_chat_messageTextIn);
                content.setMaxLines(4);
                content.setEllipsize(TextUtils.TruncateAt.END);
                bubble.addView(content);
            }
            var day = LocaleController.getInstance().getFormatterDay();
            TextView time = text(day.format((long) raw.date * 1000), 11,
                    raw.out ? Theme.key_chat_outTimeText : Theme.key_chat_inTimeText);
            time.setGravity(Gravity.END);
            bubble.addView(time);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.setMarginStart(dp(raw.out ? 22 : 0));
            params.setMarginEnd(dp(raw.out ? 0 : 22));
            params.topMargin = dp(5);
            container.addView(bubble, params);
        }
    }

    private static int mediaLabel(MessageObject message) {
        if (message.isPhoto()) return R.string.AttachPhoto;
        if (message.isVideo() || message.isRoundVideo()) return R.string.AttachVideo;
        if (message.getDocument() != null) return R.string.AttachDocument;
        return 0;
    }

    private File cachedThumbnail(MessageObject message) {
        var photo = message.getPhoto();
        var document = message.getDocument();
        if (!message.isPhoto() && !message.isVideo() && !message.isRoundVideo()) return null;
        var sizes = photo != null ? photo.sizes : document != null ? document.thumbs : null;
        if (sizes == null || sizes.isEmpty()) return null;
        var size = FileLoader.getClosestPhotoSizeWithSize(sizes, dp(240));
        if (size == null) return null;
        FileLoader loader = FileLoader.getInstance(account);
        File thumbnail = loader.getPathToAttach(size, null, true, false);
        if (thumbnail.isFile()) return thumbnail;
        if (message.isPhoto()) {
            File photoFile = loader.getPathToMessage(message.messageOwner, false);
            if (photoFile.isFile()) return photoFile;
        }
        return null;
    }

    private boolean canSchedule() {
        return canSchedule(parent, dialogId);
    }

    public static boolean canSchedule(DialogsActivity parent, long dialogId) {
        if (dialogId == 0 || DialogObject.isEncryptedDialog(dialogId)) return false;
        MessagesController controller = parent.getMessagesController();
        if (controller.isForum(dialogId) || controller.isMonoForum(dialogId)
                || controller.getSendPaidMessagesStars(dialogId) > 0) return false;
        if (dialogId > 0) {
            TLRPC.User user = controller.getUser(dialogId);
            return user != null && !user.deleted;
        }
        TLRPC.Chat chat = controller.getChat(-dialogId);
        return chat != null && !ChatObject.isNotInChat(chat) && ChatObject.canSendMessages(chat)
                && (!ChatObject.isChannel(chat) || chat.megagroup || ChatObject.canPost(chat));
    }

    private void navigate(boolean scheduled) {
        if (!current()) return;
        openChat(parent, dialogId, scheduled);
    }

    public static void openChat(DialogsActivity parent, long dialogId, boolean scheduled) {
        if (parent.getParentActivity() == null || parent.isFinished || scheduled && !canSchedule(parent, dialogId)) return;
        Bundle args = new Bundle();
        args.putLong(dialogId > 0 ? "user_id" : "chat_id", Math.abs(dialogId));
        if (!parent.getMessagesController().checkCanOpenChat(args, parent)) return;
        if (scheduled) args.putInt("chatMode", ChatActivity.MODE_SCHEDULED);
        ChatActivity page = new ChatActivity(args);
        page.setCurrentAccount(parent.getCurrentAccount());
        parent.presentFragment(page);
    }

    private void changeLock(boolean locked) {
        if (!current() || locked != NabdhChatLock.isLocked(activity, account, dialogId)) return;
        if (!NabdhChatLock.configured(activity)) {
            activity.startActivity(new android.content.Intent(activity, NabdhChatLockActivity.class));
            return;
        }
        EditText pin = new EditText(activity);
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pin.setSingleLine(true);
        pin.setHint(label(R.string.NabdhSmartViewPin));
        AlertDialog confirmation = new AlertDialog.Builder(activity, parent.getResourceProvider())
                .setTitle(label(locked ? R.string.NabdhSmartViewUnlock : R.string.NabdhSmartViewLock))
                .setView(pin).setNegativeButton(label(R.string.NabdhV1Close), null)
                .setPositiveButton(label(R.string.NabdhSmartViewConfirm), (d, which) -> {
                    String attempt = pin.getText().toString();
                    pin.getText().clear();
                    if (!current() || locked != NabdhChatLock.isLocked(activity, account, dialogId)) return;
                    if (!NabdhChatLock.verify(activity, attempt)) {
                        notice(R.string.NabdhSmartViewInvalidPin);
                        return;
                    }
                    try {
                        NabdhChatLock.setLocked(activity, account, dialogId, !locked);
                        notice(locked ? R.string.NabdhSmartViewUnlocked : R.string.NabdhSmartViewLocked);
                        // Rebind the list so its preview label reflects the new lock immediately.
                        parent.getNotificationCenter().postNotificationName(
                                org.telegram.messenger.NotificationCenter.updateInterfaces,
                                MessagesController.UPDATE_MASK_NEW_MESSAGE);
                    } catch (Exception failure) {
                        notice(R.string.NabdhSmartViewLockFailed);
                    }
                }).create();
        parent.showDialog(confirmation);
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private TextView text(CharSequence value, int size, int key) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color(key));
        view.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        return view;
    }

    private TextView action(int name, Runnable handler) {
        TextView view = text(label(name), 14, Theme.key_dialogTextBlue2);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(AndroidUtilities.bold());
        view.setBackground(Theme.getRoundRectSelectorDrawable(dp(14), color(Theme.key_listSelector)));
        view.setFocusable(true);
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        view.setOnClickListener(v -> {
            if (!current()) return;
            sheet.dismiss();
            AndroidUtilities.runOnUIThread(() -> { if (current()) handler.run(); });
        });
        return view;
    }

    private void notice(int res) { Toast.makeText(activity, label(res), Toast.LENGTH_SHORT).show(); }
    private String label(int res) { return NabdhStrings.get(activity, res); }
    private int color(int key) { return Theme.getColor(key, parent.getResourceProvider()); }
    private int dp(int value) { return AndroidUtilities.dp(value); }
}
