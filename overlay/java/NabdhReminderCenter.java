package org.telegram.ui.Components;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.text.format.DateFormat;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tlgen.TLGen_Chat;
import org.telegram.tlgen.TLGen_User;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.NabdhStrings;
import org.telegram.ui.NabdhSwipeReminder;

public final class NabdhReminderCenter {
    private static final long MINUTE = 60_000L;

    private NabdhReminderCenter() {}

    private static String text(BaseFragment page, int resource) {
        return NabdhStrings.get(page.getParentActivity(), resource);
    }

    private static boolean current(BaseFragment page, int account, long owner, long dialog) {
        return page.getParentActivity() != null && !page.isPaused() && owner != 0
                && page.getCurrentAccount() == account && page.getUserConfig().getClientUserId() == owner
                && (dialog == 0 || NabdhMessageTools.canAccess(page, dialog));
    }

    public static void show(BaseFragment page) {
        Context context = page.getParentActivity();
        if (context == null) return;
        int account = page.getCurrentAccount();
        long owner = page.getUserConfig().getClientUserId();
        List<NabdhSwipeReminder.Entry> entries = new ArrayList<>();
        for (NabdhSwipeReminder.Entry item : NabdhSwipeReminder.entries(context, account, owner)) {
            if (NabdhMessageTools.canAccess(page, item.dialogId())) entries.add(item);
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(context, page.getResourceProvider())
                .setTitle(text(page, R.string.NabdhReminderCenter))
                .setNegativeButton(LocaleController.getString(R.string.Close), null);
        if (entries.isEmpty()) {
            dialog.setMessage(text(page, R.string.NabdhReminderEmpty));
        } else {
            String[] labels = new String[entries.size()];
            for (int i = 0; i < entries.size(); i++) {
                NabdhSwipeReminder.Entry item = entries.get(i);
                labels[i] = chatLabel(page, item.dialogId()) + "\n"
                        + java.text.DateFormat.getDateTimeInstance().format(new Date(item.when()))
                        + " · " + text(page, recurrenceLabel(item.recurrence()));
            }
            dialog.setItems(labels, (d, i) -> AndroidUtilities.runOnUIThread(() ->
                    actions(page, account, owner, entries.get(i))));
        }
        page.showDialog(dialog.create());
    }

    private static int recurrenceLabel(int value) {
        return switch (value) {
            case NabdhSwipeReminder.DAILY -> R.string.NabdhReminderDaily;
            case NabdhSwipeReminder.WEEKLY -> R.string.NabdhReminderWeekly;
            default -> R.string.NabdhReminderOnce;
        };
    }

    private static String chatLabel(BaseFragment page, long id) {
        if (id > 0 && !DialogObject.isEncryptedDialog(id)) {
            TLGen_User user = page.getMessagesController().getUser(id);
            if (user != null) return UserObject.getUserName(user);
        } else if (id < 0) {
            TLGen_Chat chat = page.getMessagesController().getChat(-id);
            if (chat != null) return chat.title;
        }
        return text(page, R.string.NabdhV1MessageReminderTitle);
    }

    private static void actions(BaseFragment page, int account, long owner, NabdhSwipeReminder.Entry entry) {
        if (!current(page, account, owner, entry.dialogId())) return;
        Context context = page.getParentActivity();
        String[] options = {
                text(page, R.string.NabdhReminderOpen),
                text(page, R.string.NabdhReminderPostpone),
                LocaleController.getString(R.string.Edit),
                text(page, R.string.NabdhReminderCancel)
        };
        page.showDialog(new AlertDialog.Builder(context, page.getResourceProvider())
                .setTitle(chatLabel(page, entry.dialogId())).setItems(options, (d, i) ->
                        AndroidUtilities.runOnUIThread(() -> {
                            if (!current(page, account, owner, entry.dialogId())) return;
                            switch (i) {
                                case 0 -> NabdhMessageTools.openMessage(page, entry.dialogId(), entry.messageId());
                                case 1 -> save(page, account, owner, entry.dialogId(), entry.messageId(),
                                        Math.max(entry.when(), System.currentTimeMillis()) + 15 * MINUTE, entry.recurrence());
                                case 2 -> chooseTime(page, entry.dialogId(), entry.messageId(), entry.recurrence());
                                case 3 -> cancel(page, account, owner, entry.dialogId());
                            }
                        })).create());
    }

    private static void cancel(BaseFragment page, int account, long owner, long dialogId) {
        page.showDialog(new AlertDialog.Builder(page.getParentActivity(), page.getResourceProvider())
                .setTitle(text(page, R.string.NabdhReminderCancel))
                .setNegativeButton(LocaleController.getString(R.string.Close), null)
                .setPositiveButton(LocaleController.getString(R.string.OK), (d, which) -> {
                    if (!current(page, account, owner, dialogId)) return;
                    NabdhSwipeReminder.cancel(page.getParentActivity(), account, dialogId);
                    AndroidUtilities.runOnUIThread(() -> show(page));
                }).create());
    }

    public static void chooseTime(BaseFragment page, long dialog, int messageId) {
        chooseTime(page, dialog, messageId, NabdhSwipeReminder.ONCE);
    }

    private static void chooseTime(BaseFragment page, long dialog, int messageId, int recurrence) {
        int account = page.getCurrentAccount();
        long owner = page.getUserConfig().getClientUserId();
        if (!current(page, account, owner, dialog)) return;
        Context context = page.getParentActivity();
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            feedback(page, R.string.NabdhV1ReminderEnableNotifications);
            return;
        }
        String[] options = {text(page, R.string.NabdhReminderThirty), text(page, R.string.NabdhReminderTwoHours),
                text(page, R.string.NabdhReminderDate)};
        page.showDialog(new AlertDialog.Builder(context, page.getResourceProvider())
                .setTitle(text(page, R.string.NabdhReminderCenter)).setItems(options, (d, i) ->
                        AndroidUtilities.runOnUIThread(() -> {
                            if (!current(page, account, owner, dialog)) return;
                            if (i < 2) chooseRepeat(page, account, owner, dialog, messageId,
                                    System.currentTimeMillis() + (i == 0 ? 30 : 120) * MINUTE, recurrence);
                            else chooseDate(page, account, owner, dialog, messageId, recurrence);
                        })).create());
    }

    private static void chooseDate(BaseFragment page, int account, long owner, long dialog,
                                   int messageId, int recurrence) {
        Calendar date = Calendar.getInstance();
        Context context = page.getParentActivity();
        new DatePickerDialog(context, (picker, year, month, day) -> {
            if (!current(page, account, owner, dialog)) return;
            new TimePickerDialog(context, (clock, hour, minute) -> {
                date.set(year, month, day, hour, minute, 0);
                date.set(Calendar.MILLISECOND, 0);
                if (date.getTimeInMillis() <= System.currentTimeMillis()) {
                    feedback(page, R.string.NabdhReminderFuture);
                    return;
                }
                chooseRepeat(page, account, owner, dialog, messageId, date.getTimeInMillis(), recurrence);
            }, date.get(Calendar.HOUR_OF_DAY), date.get(Calendar.MINUTE), DateFormat.is24HourFormat(context)).show();
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH)).show();
    }

    private static void chooseRepeat(BaseFragment page, int account, long owner, long dialog,
                                     int messageId, long when, int recurrence) {
        if (!current(page, account, owner, dialog)) return;
        int[] cadence = {NabdhSwipeReminder.ONCE, NabdhSwipeReminder.DAILY, NabdhSwipeReminder.WEEKLY};
        String[] labels = new String[cadence.length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = (cadence[i] == recurrence ? "✓ " : "") + text(page, recurrenceLabel(cadence[i]));
        }
        page.showDialog(new AlertDialog.Builder(page.getParentActivity(), page.getResourceProvider())
                .setTitle(text(page, R.string.NabdhReminderRepeat))
                .setItems(labels, (d, i) -> save(page, account, owner, dialog, messageId, when, cadence[i]))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null).create());
    }

    private static void save(BaseFragment page, int account, long owner, long dialog,
                             int messageId, long when, int repeat) {
        if (!current(page, account, owner, dialog)) return;
        if (when <= System.currentTimeMillis()) {
            feedback(page, R.string.NabdhReminderFuture);
            return;
        }
        boolean scheduled = NabdhSwipeReminder.schedule(page.getParentActivity(), account, owner, dialog,
                messageId, when, repeat);
        feedback(page, scheduled ? R.string.NabdhReminderSaved : R.string.NabdhV1ReminderFailed);
    }

    private static void feedback(BaseFragment page, int resource) {
        Context context = page.getParentActivity();
        if (context != null) Toast.makeText(context, text(page, resource), Toast.LENGTH_SHORT).show();
    }
}
