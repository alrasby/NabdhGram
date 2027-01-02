package org.telegram.ui.Components;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tlgen.TLGen_Chat;
import org.telegram.tlgen.TLGen_Dialog;
import org.telegram.tlgen.TLGen_User;
import org.telegram.tlgen.TLGen_UserFull;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.NabdhChatLockActivity;
import org.telegram.ui.NabdhStrings;

/** Privacy gate and local actions for the native floating conversation preview. */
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

    public static boolean canShowHistory(DialogsActivity parent, long dialogId) {
        return NabdhMessageTools.canAccess(parent, dialogId);
    }

    public static void requestLock(DialogsActivity parent, long dialogId) {
        if (parent.getParentActivity() != null && canShowHistory(parent, dialogId)) {
            new NabdhSmartView(parent, dialogId, null, null).changeLock(false);
        }
    }

    public static boolean showProtected(DialogsActivity parent, long dialogId, Runnable select, Runnable markRead) {
        if (parent.getParentActivity() == null || dialogId == 0
                || DialogObject.isEncryptedDialog(dialogId)
                || (!DialogObject.isUserDialog(dialogId) && !DialogObject.isChatDialog(dialogId))) return false;
        return new NabdhSmartView(parent, dialogId, select, markRead).open();
    }

    private boolean current() {
        return parent.getParentActivity() == activity && !activity.isFinishing() && !activity.isDestroyed()
                && parent.getCurrentAccount() == account && parent.getUserConfig().getClientUserId() == owner
                && parent.nabdhIsSmartViewHost();
    }

    private boolean open() {
        if (!current()) return false;
        boolean locked = NabdhChatLock.isLocked(activity, account, dialogId);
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
        if (peer instanceof TLGen_User user) avatar.setInfo(account, user);
        else if (peer instanceof TLGen_Chat chat) avatar.setInfo(account, chat);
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
        TLGen_Dialog dialog = controller.dialogs_dict.get(dialogId);
        int unread = dialog == null ? 0 : dialog.unread_count;
        title.addView(text(unread > 0 ? LocaleController.formatPluralString("NewMessages", unread)
                : label(R.string.NabdhSmartViewTitle), 13, Theme.key_dialogTextGray));
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(heading);

        TextView status = text(label(locked ? R.string.NabdhSmartViewProtected : R.string.NabdhSmartViewUnavailable),
                14, Theme.key_dialogTextGray);
        status.setPadding(dp(12), dp(12), dp(12), dp(12));
        status.setBackground(Theme.createRoundRectDrawable(dp(16), color(Theme.key_windowBackgroundGray)));
        LinearLayout.LayoutParams notice = new LinearLayout.LayoutParams(-1, -2);
        notice.topMargin = dp(12);
        root.addView(status, notice);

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
        return true;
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
            TLGen_User user = controller.getUser(dialogId);
            return user != null && !user.deleted;
        }
        TLGen_Chat chat = controller.getChat(-dialogId);
        return chat != null && !ChatObject.isNotInChat(chat) && ChatObject.canSendMessages(chat)
                && (!ChatObject.isChannel(chat) || chat.megagroup || ChatObject.canPost(chat));
    }

    public static boolean canComposeScheduled(DialogsActivity parent, long dialogId) {
        if (!canShowHistory(parent, dialogId) || !canSchedule(parent, dialogId)) return false;
        MessagesController controller = parent.getMessagesController();
        if (controller.blockePeers.indexOfKey(dialogId) >= 0) return false;
        if (dialogId < 0) return ChatObject.canSendPlain(controller.getChat(-dialogId));

        TLGen_User user = controller.getUser(dialogId);
        TLGen_UserFull full = controller.getUserFull(dialogId);
        return dialogId == parent.getUserConfig().getClientUserId() || parent.getUserConfig().isPremium()
                || (!user.contact_require_premium && (full == null || !full.contact_require_premium));
    }

    public static void openScheduledComposer(DialogsActivity parent, long dialogId) {
        if (canComposeScheduled(parent, dialogId)) {
            new NabdhSmartView(parent, dialogId, null, null).composeScheduled("");
        }
    }

    private boolean canSubmitScheduled() {
        return current() && owner != 0 && account == org.telegram.messenger.UserConfig.selectedAccount
                && canComposeScheduled(parent, dialogId);
    }

    private void composeScheduled(String draft) {
        if (!canSubmitScheduled()) return;

        LinearLayout content = column();
        content.setPadding(dp(20), dp(4), dp(20), dp(4));
        TextView recipient = text(DialogObject.getName(account, dialogId), 14, Theme.key_dialogTextGray);
        recipient.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        recipient.setPadding(dp(4), 0, dp(4), dp(8));
        content.addView(recipient);

        EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setGravity(Gravity.TOP | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT));
        input.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        input.setMinLines(3);
        input.setMaxLines(6);
        input.setTextSize(16);
        input.setTextColor(color(Theme.key_dialogTextBlack));
        input.setHintTextColor(color(Theme.key_dialogTextGray));
        input.setHint(label(R.string.NabdhSmartViewScheduleBody));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackground(Theme.createRoundRectDrawable(dp(16), color(Theme.key_windowBackgroundGray)));
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(parent.getMessagesController().getMaxMessageLength())});
        input.setText(draft);
        input.setSelection(input.length());
        content.addView(input, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog compose = new AlertDialog.Builder(activity, parent.getResourceProvider())
                .setTitle(label(R.string.NabdhSmartViewComposeScheduled))
                .setView(content)
                .setNegativeButton(LocaleController.getString(R.string.Cancel), (dialog, which) -> dialog.dismiss())
                .setPositiveButton(label(R.string.NabdhSmartViewScheduleChooseDate), (dialog, which) -> {
                    if (!canSubmitScheduled()) {
                        dialog.dismiss();
                        notice(R.string.NabdhSmartViewScheduleUnavailable);
                        return;
                    }
                    String body = SendMessagesHelper.getTrimmedString(input.getText().toString());
                    if (TextUtils.isEmpty(body)) {
                        input.setError(label(R.string.NabdhSmartViewScheduleBody));
                        input.requestFocus();
                        return;
                    }
                    AndroidUtilities.hideKeyboard(input);
                    dialog.dismiss();
                    AndroidUtilities.runOnUIThread(() -> chooseScheduledDate(body));
                }).create();
        compose.setDismissDialogByButtons(false);
        parent.showDialog(compose);
    }

    private void chooseScheduledDate(String body) {
        if (!canSubmitScheduled()) return;
        AlertsCreator.createScheduleDatePickerDialog(activity, dialogId,
                (notify, date, repeat) -> {
                    if (!canSubmitScheduled() || date <= ConnectionsManager.getInstance(account).getCurrentTime()) {
                        notice(R.string.NabdhSmartViewScheduleUnavailable);
                        return;
                    }
                    SendMessagesHelper.prepareSendingText(parent.getAccountInstance(), body, dialogId,
                            notify, date, repeat, 0);
                    notice(R.string.NabdhSmartViewScheduleSubmitted);
                },
                () -> AndroidUtilities.runOnUIThread(() -> composeScheduled(body)),
                parent.getResourceProvider());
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
