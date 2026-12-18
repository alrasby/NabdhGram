#!/usr/bin/env python3
"""Restore avatar and long-press Smart View on the pinned dialogs list."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

root = Path(sys.argv[1]) / "TMessagesProj/src/main"
ui = root / "java/org/telegram/ui"


def edit(path, *changes):
    source = path.read_text(encoding="utf-8")
    for anchor, replacement in changes:
        if source.count(anchor) != 1:
            raise SystemExit(f"{path.name}: Smart View anchor changed: {anchor[:95]}")
        source = source.replace(anchor, replacement, 1)
    path.write_text(source, encoding="utf-8")


anchor = "    public boolean showChatPreview(DialogCell cell) {"
long_press = """        if (!actionBar.isActionModeShowed() && !AndroidUtilities.isTablet() && !onlySelect && view instanceof DialogCell && !getMessagesController().isForum(((DialogCell) view).getDialogId()) && !rightSlidingDialogContainer.hasFragment()) {
            DialogCell cell = (DialogCell) view;
            if (cell.isPointInsideAvatar(x, y)) {
                return showChatPreview(cell);
            }
        }"""
click = """                if (clickSelectsDialog()) {
                    onItemLongClick(viewPage.listView, view, position, 0, 0, viewPage.dialogsType, viewPage.dialogsAdapter);"""
delete_item = """        if (!isCommunityCell) {
            ActionBarMenuSubItem deleteItem = new ActionBarMenuSubItem(getParentActivity(), false, true);"""
edit(ui / "DialogsActivity.java",
     ("""            final ChatActivity chatActivity1 = new ChatActivity(args);""",
      """            final ChatActivity chatActivity1 = new ChatActivity(args);
            chatActivity1.setCurrentAccount(getCurrentAccount());"""),
     (long_press, """        if (view instanceof DialogCell cell && nabdhShowSmartView(cell)) return true;"""),
     (click, """                if (view instanceof DialogCell cell && cell.nabdhAvatarCenter(x, y)
                        && nabdhShowSmartView(cell)) return;
""" + click),
     (delete_item, """        if (!isCommunityCell && org.telegram.ui.Components.NabdhSmartView.canComposeScheduled(this, dialogId)) {
            ActionBarMenuSubItem scheduledItem = new ActionBarMenuSubItem(getParentActivity(), false, false);
            scheduledItem.setTextAndIcon(NabdhStrings.get(getParentActivity(), R.string.NabdhSmartViewComposeScheduled),
                    R.drawable.msg_calendar2);
            scheduledItem.setMinimumWidth(160);
            final int previewAccount = getCurrentAccount();
            final long previewOwner = getUserConfig().getClientUserId();
            scheduledItem.setOnClickListener(view -> {
                finishPreviewFragment();
                AndroidUtilities.runOnUIThread(() -> {
                    if (getCurrentAccount() == previewAccount && getUserConfig().getClientUserId() == previewOwner
                            && nabdhIsSmartViewHost()) {
                        org.telegram.ui.Components.NabdhSmartView.openScheduledComposer(this, dialogId);
                    }
                }, 350);
            });
            previewMenu[0].addView(scheduledItem);
        }

        if (!isCommunityCell && nabdhCanShowSmartView(cell)
                && org.telegram.ui.Components.NabdhSmartView.canShowHistory(this, dialogId)) {
            ActionBarMenuSubItem reminderItem = new ActionBarMenuSubItem(getParentActivity(), false, false);
            reminderItem.setTextAndIcon(NabdhStrings.get(getParentActivity(), R.string.NabdhSmartViewRemindReply),
                    R.drawable.msg_calendar2);
            reminderItem.setMinimumWidth(160);
            final int previewAccount = getCurrentAccount();
            final long previewOwner = getUserConfig().getClientUserId();
            reminderItem.setOnClickListener(view -> {
                finishPreviewFragment();
                AndroidUtilities.runOnUIThread(() -> {
                    if (getCurrentAccount() == previewAccount && getUserConfig().getClientUserId() == previewOwner
                            && nabdhIsSmartViewHost()) {
                        org.telegram.ui.Components.NabdhReminderCenter.chooseTime(this, dialogId, 0);
                    }
                }, 350);
            });
            previewMenu[0].addView(reminderItem);
        }

        if (!isCommunityCell && nabdhCanShowSmartView(cell)) {
            ActionBarMenuSubItem lockItem = new ActionBarMenuSubItem(getParentActivity(), false, false);
            lockItem.setTextAndIcon(NabdhStrings.get(getParentActivity(), R.string.NabdhSmartViewLock),
                    R.drawable.nabdh_tool_lock);
            lockItem.setMinimumWidth(160);
            final int previewAccount = getCurrentAccount();
            final long previewOwner = getUserConfig().getClientUserId();
            lockItem.setOnClickListener(view -> {
                finishPreviewFragment();
                AndroidUtilities.runOnUIThread(() -> {
                    if (getCurrentAccount() == previewAccount && getUserConfig().getClientUserId() == previewOwner
                            && nabdhIsSmartViewHost()) {
                        org.telegram.ui.Components.NabdhSmartView.requestLock(this, dialogId);
                    }
                }, 350);
            });
            previewMenu[0].addView(lockItem);
        }

""" + delete_item),
     (anchor, """    public boolean nabdhIsSmartViewHost() {
        if (getParentLayout() == null) return false;
        BaseFragment top = getParentLayout().getLastFragment();
        return top == this || top instanceof MainTabsActivity tabs && tabs.nabdhShowsDialogs(this);
    }

    public boolean nabdhCanShowSmartView(DialogCell cell) {
        long id = cell.getDialogId();
        return getParentActivity() != null && nabdhIsSmartViewHost() && searchString == null
                && !onlySelect && !actionBar.isActionModeShowed() && !clickSelectsDialog()
                && !cell.isDialogFolder() && !cell.isDialogCommunity() && !cell.isBlocked()
                && id != 0 && !DialogObject.isEncryptedDialog(id)
                && (rightSlidingDialogContainer == null || !rightSlidingDialogContainer.hasFragment())
                && getMessagesController().dialogs_dict.get(id) != null;
    }

    private boolean nabdhShowSmartView(DialogCell cell) {
        if (!nabdhCanShowSmartView(cell)) return false;
        return showChatPreview(cell);
    }

""" + anchor + """
        long id = cell.getDialogId();
        if (!cell.isDialogFolder() && !cell.isDialogCommunity() && !DialogObject.isEncryptedDialog(id)
                && !org.telegram.ui.Components.NabdhSmartView.canShowHistory(this, id)) {
            return nabdhCanShowSmartView(cell) && org.telegram.ui.Components.NabdhSmartView.showProtected(this, id, () -> {
                if (cell.getDialogId() == id && nabdhCanShowSmartView(cell)) showOrUpdateActionMode(id, cell);
            }, cell.getHasUnread() ? () -> markAsRead(id) : null);
        }"""))

anchor = "    public DialogsActivity getDialogsActivity() {"
edit(ui / "MainTabsActivity.java", (anchor, """    boolean nabdhShowsDialogs(DialogsActivity dialogs) {
        return dialogsActivity == dialogs && viewPager != null
                && viewPager.getCurrentPosition() == positionChats();
    }

""" + anchor))

anchor = "    public boolean isPointInsideAvatar(float x, float y) {"
stories = "        if (rightFragmentOpenedProgress == 0 && !isTopic && !isShareToStoryCell && storyParams.checkOnTouchEvent(event, this)) {"
edit(ui / "Cells/DialogCell.java",
     ("""            parentFragment.showChatPreview(this);
            return true;""", """            return parentFragment.showChatPreview(this);"""),
     (anchor, """    public boolean nabdhAvatarCenter(float x, float y) {
        android.graphics.RectF bounds = storyParams.originalAvatarRect;
        float radius = Math.min(bounds.width(), bounds.height()) * .37f;
        float dx = x - bounds.centerX();
        float dy = y - bounds.centerY();
        return dx * dx + dy * dy < radius * radius;
    }

""" + anchor),
     (stories, """        boolean smartViewCenterDown = event.getActionMasked() == MotionEvent.ACTION_DOWN
                && parentFragment != null && nabdhAvatarCenter(event.getX(), event.getY())
                && parentFragment.nabdhCanShowSmartView(this);
        if (!smartViewCenterDown && rightFragmentOpenedProgress == 0 && !isTopic && !isShareToStoryCell
                && storyParams.checkOnTouchEvent(event, this)) {"""))

anchor = """                    emptyViewContainer.addView(emptyView, new FrameLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));"""
edit(ui / "ChatActivity.java", (anchor, """                    if (chatMode == MODE_SCHEDULED) {
                        LinearLayout scheduledCard = new LinearLayout(getContext());
                        scheduledCard.setOrientation(LinearLayout.VERTICAL);
                        scheduledCard.setGravity(Gravity.CENTER);
                        scheduledCard.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(16),
                                AndroidUtilities.dp(20), AndroidUtilities.dp(16));
                        scheduledCard.setBackground(org.telegram.ui.Components.NabdhGlassRowDecoration.newCardBackground());
                        emptyView.setBackground(null);
                        emptyView.setPadding(0, 0, 0, 0);
                        ThemeBind.textColor(emptyView, Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
                        scheduledCard.addView(emptyView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                        TextView tip = new TextView(getContext());
                        tip.setText(NabdhStrings.get(getContext(), R.string.NabdhScheduledEmptyHint));
                        tip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                        tip.setGravity(Gravity.CENTER);
                        tip.setPadding(0, AndroidUtilities.dp(6), 0, 0);
                        ThemeBind.textColor(tip, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
                        scheduledCard.addView(tip, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                        emptyViewContainer.addView(scheduledCard, LayoutHelper.createFrame(
                                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 0, 24, 0));
                    } else {
    """ + anchor + """
                    }"""))

template = Path(__file__).resolve().parents[1] / "overlay/java/NabdhSmartView.java"
(ui / "Components" / template.name).write_bytes(template.read_bytes())

strings = {
    "NabdhSmartViewTitle": ("Smart View", "المعاينة الذكية"),
    "NabdhSmartViewProtected": ("This chat is locked.", "هذه المحادثة مقفلة."),
    "NabdhSmartViewUnavailable": ("Preview is unavailable for this chat.", "المعاينة غير متاحة لهذه المحادثة."),
    "NabdhSmartViewOpen": ("Open chat", "فتح المحادثة"),
    "NabdhSmartViewRemindReply": ("Remind me to reply", "ذكّرني بالرد"),
    "NabdhSmartViewComposeScheduled": ("Schedule a message", "إرسال رسالة مجدولة"),
    "NabdhSmartViewScheduleBody": ("Write a message", "اكتب رسالة"),
    "NabdhSmartViewScheduleChooseDate": ("Choose date and time", "اختيار التاريخ والوقت"),
    "NabdhSmartViewScheduleUnavailable": ("Scheduling is unavailable in this chat.", "الجدولة غير متاحة في هذه المحادثة."),
    "NabdhSmartViewScheduleSubmitted": ("Scheduling request sent to Telegram.", "أُرسل طلب الجدولة إلى تيليجرام."),
    "NabdhScheduledEmptyHint": ("Write a message below to choose when it will be sent.", "اكتب رسالة أدناه لاختيار موعد إرسالها."),
    "NabdhSmartViewSchedule": ("Scheduled messages", "الرسائل المجدولة"),
    "NabdhSmartViewSelect": ("Select", "تحديد"),
    "NabdhSmartViewRead": ("Mark as read", "تحديد كمقروء"),
    "NabdhSmartViewLock": ("Lock chat", "قفل المحادثة"),
    "NabdhSmartViewUnlock": ("Remove chat lock", "إلغاء قفل المحادثة"),
    "NabdhSmartViewPin": ("Chat lock PIN", "رمز قفل المحادثات"),
    "NabdhSmartViewConfirm": ("Confirm", "تأكيد"),
    "NabdhSmartViewLocked": ("Chat locked.", "قُفلت المحادثة."),
    "NabdhSmartViewUnlocked": ("Chat lock removed.", "أُلغي قفل المحادثة."),
    "NabdhSmartViewInvalidPin": ("Incorrect PIN or temporarily locked.", "الرمز غير صحيح أو أن إدخاله مقيد مؤقتًا."),
    "NabdhSmartViewLockFailed": ("Could not save the chat lock.", "تعذّر حفظ قفل المحادثة."),
}
for idx, locale in enumerate(("values", "values-ar")):
    rows = "\n".join(f'    <string name="{name}">{escape(labels[idx])}</string>'
                     for name, labels in strings.items())
    (root / "res" / locale / "nabdh_smart_view.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + rows + "\n</resources>\n", encoding="utf-8")
print("PASS: Smart View avatar and long-press routes")
