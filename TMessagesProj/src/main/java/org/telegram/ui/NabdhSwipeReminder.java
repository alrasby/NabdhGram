package org.telegram.ui;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import java.util.Map;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.Components.NabdhChatLock;

/**
 * Local-only, per-account chat reminder. No Telegram message is ever sent.
 * Inexact while-idle alarms avoid requiring SCHEDULE_EXACT_ALARM privileges.
 */
public final class NabdhSwipeReminder extends BroadcastReceiver {
    private static final String PREFS = "nabdh_smart_swipe_reminders";
    private static final String FIRE = "org.telegram.ui.NABDHSWIPE_REMIND";
    private static final String SNOOZE = "org.telegram.ui.NABDHSWIPE_SNOOZE";
    public static final int ONCE = 0;
    public static final int DAILY = 1;
    public static final int WEEKLY = 7;
    private static final long SNOOZE_DELAY = 15 * 60_000L;
    private static final String CHANNEL = "nabdh_smart_swipe_reminders";

    public record Entry(long dialogId, int messageId, long when, int recurrence) {}

    public static java.util.List<Entry> entries(Context context, int account, long owner) {
        java.util.List<Entry> entries = new java.util.ArrayList<>();
        if (owner == 0) return entries;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String prefix = account + ":";
        for (Map.Entry<String, ?> item : prefs.getAll().entrySet()) {
            String key = item.getKey();
            if (!key.startsWith(prefix) || !(item.getValue() instanceof Long when)
                    || prefs.getLong(key + ":owner", 0L) != owner) continue;
            try {
                long dialogId = Long.parseLong(key.substring(prefix.length()));
                if (dialogId != 0) entries.add(new Entry(dialogId, prefs.getInt(key + ":message", 0),
                        when, prefs.getInt(key + ":repeat", ONCE)));
            } catch (NumberFormatException ignored) {
                // Only primary reminder timestamps are entries.
            }
        }
        entries.sort(java.util.Comparator.comparingLong(Entry::when));
        return entries;
    }

    private static String key(int account, long dialogId) {
        return account + ":" + dialogId;
    }

    public static long getScheduledTime(Context context, int account, long dialogId) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(key(account, dialogId), 0L);
    }

    public static void schedule(Context context, int account, long dialogId, long when) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return;
        schedule(context, account, UserConfig.getInstance(account).getClientUserId(), dialogId, 0, when, ONCE);
    }

    public static boolean scheduleMessage(Context context, int account, long ownerId, long dialogId,
                                          int messageId, long when) {
        if (ownerId == 0 || messageId <= 0) return false;
        return schedule(context, account, ownerId, dialogId, messageId, when, ONCE);
    }

    public static boolean schedule(Context context, int account, long ownerId, long dialogId,
                                    int messageId, long when, int recurrence) {
        if (dialogId == 0L || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT
                || when <= System.currentTimeMillis() || messageId < 0
                || (recurrence != ONCE && recurrence != DAILY && recurrence != WEEKLY)
                || (messageId > 0 && ownerId == 0)
                || (ownerId != 0 && UserConfig.getInstance(account).getClientUserId() != ownerId)) return false;
        String key = key(account, dialogId);
        SharedPreferences.Editor edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(key, when).putLong(key + ":owner", ownerId)
                .putInt(key + ":message", messageId).putInt(key + ":repeat", recurrence)
                .remove(key + ":fired").remove(key + ":resume");
        try {
            if (!arm(context, account, dialogId, when)) return false;
            edit.apply();
            return true;
        } catch (SecurityException unavailable) {
            return false;
        }
    }

    public static void cancel(Context context, int account, long dialogId) {
        clear(context, key(account, dialogId));
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications != null) notifications.cancel(identity(account, dialogId).toString(), 1);
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pending = alarmIntent(context, account, dialogId, PendingIntent.FLAG_NO_CREATE);
        if (manager != null && pending != null) {
            manager.cancel(pending);
            pending.cancel();
        }
    }

    /** Remove both pending alarms and already delivered reminders before an account slot is reused. */
    public static void clearAccount(Context context, int account) {
        if (context == null || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return;
        String prefix = account + ":";
        java.util.Set<Long> dialogs = new java.util.HashSet<>();
        for (String stored : context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getAll().keySet()) {
            if (!stored.startsWith(prefix)) continue;
            int end = stored.indexOf(':', prefix.length());
            String dialog = end == -1 ? stored.substring(prefix.length()) : stored.substring(prefix.length(), end);
            try {
                long id = Long.parseLong(dialog);
                if (id != 0) dialogs.add(id);
            } catch (NumberFormatException ignored) {
                // An unrecognized preference does not identify an alarm.
            }
        }
        for (long dialogId : dialogs) cancel(context, account, dialogId);
    }

    private static void clear(Context context, String key) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(key).remove(key + ":owner").remove(key + ":message")
                .remove(key + ":repeat").remove(key + ":fired").remove(key + ":resume").apply();
    }

    private static Uri identity(int account, long dialogId) {
        return Uri.parse("nabdhgram://swipe-reminder/" + account + "/" + dialogId);
    }

    private static PendingIntent alarmIntent(Context context, int account, long dialogId, int flag) {
        Intent intent = new Intent(context, NabdhSwipeReminder.class).setAction(FIRE)
                .setData(identity(account, dialogId))
                .putExtra("account", account).putExtra("dialogId", dialogId);
        return PendingIntent.getBroadcast(context, 0, intent,
                flag | PendingIntent.FLAG_IMMUTABLE);
    }

    private static boolean arm(Context context, int account, long dialogId, long when) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return false;
        PendingIntent alarm = alarmIntent(context, account, dialogId, PendingIntent.FLAG_UPDATE_CURRENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, alarm);
        } else {
            manager.set(AlarmManager.RTC_WAKEUP, when, alarm);
        }
        return true;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                try {
                    String[] parts = entry.getKey().split(":");
                    if (parts.length != 2 || !(entry.getValue() instanceof Long)) {
                        continue;
                    }
                    int account = Integer.parseInt(parts[0]);
                    long dialogId = Long.parseLong(parts[1]);
                    long when = (Long) entry.getValue();
                    if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId == 0L || when <= 0L) {
                        continue;
                    }
                    arm(context, account, dialogId, Math.max(System.currentTimeMillis() + 2000L, when));
                } catch (NumberFormatException | SecurityException ignored) {
                    // A malformed or unavailable alarm must not block the other reminders.
                }
            }
            return;
        }
        boolean snooze = SNOOZE.equals(intent.getAction());
        if (!snooze && !FIRE.equals(intent.getAction())) return;
        int account = intent.getIntExtra("account", -1);
        long dialogId = intent.getLongExtra("dialogId", 0L);
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId == 0L) {
            return;
        }
        String key = key(account, dialogId);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long ownerId = prefs.getLong(key + ":owner", 0L);
        int messageId = prefs.getInt(key + ":message", 0);
        int recurrence = prefs.getInt(key + ":repeat", ONCE);
        long now = System.currentTimeMillis();
        long when = prefs.getLong(key, 0L);
        if (snooze) {
            if (ownerId == 0 || intent.getLongExtra("fired", 0L) != prefs.getLong(key + ":fired", -1L)) return;
            ApplicationLoader.postInitApplication();
            if (UserConfig.getInstance(account).getClientUserId() != ownerId
                    || NabdhChatLock.isLocked(context, account, dialogId)) return;
            if (schedule(context, account, ownerId, dialogId, messageId, now + SNOOZE_DELAY, recurrence)) {
                if (recurrence != ONCE && when > now) prefs.edit().putLong(key + ":resume", when).apply();
                NotificationManager notifications = context.getSystemService(NotificationManager.class);
                if (notifications != null) notifications.cancel(identity(account, dialogId).toString(), 1);
            }
            return;
        }
        if (when == 0L) return;
        if (when > now + 1500L) {
            arm(context, account, dialogId, when); // Older replacement alarm.
            return;
        }
        if (ownerId != 0 || messageId > 0) {
            ApplicationLoader.postInitApplication();
            if (ownerId == 0 || UserConfig.getInstance(account).getClientUserId() != ownerId) {
                clear(context, key);
                return;
            }
        }
        long resume = prefs.getLong(key + ":resume", 0L);
        long next = resume > now ? resume : NabdhReminderCadence.next(resume > 0L ? resume : when, now, recurrence);
        SharedPreferences.Editor edit = prefs.edit().putLong(key + ":fired", when).remove(key + ":resume");
        if (next == 0L || !arm(context, account, dialogId, next)) edit.remove(key);
        else edit.putLong(key, next);
        edit.apply();
        if (NabdhChatLock.isLocked(context, account, dialogId)) return;
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
            return; // Android blocks notifications; never bypass user settings.
        }
        NotificationManager manager = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    "NabdhGram chat reminders", NotificationManager.IMPORTANCE_DEFAULT);
            manager.createNotificationChannel(channel);
        }
        Intent open = new Intent(context, LaunchActivity.class)
                .setAction("com.tmessages.openchat")
                .setData(identity(account, dialogId))
                .putExtra("currentAccount", account)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (org.telegram.messenger.DialogObject.isEncryptedDialog(dialogId)) {
            open.putExtra("encId",
                    org.telegram.messenger.DialogObject.getEncryptedChatId(dialogId));
        } else if (dialogId > 0) {
            open.putExtra("userId", dialogId);
        } else {
            open.putExtra("chatId", -dialogId);
        }
        if (messageId > 0) open.putExtra("message_id", messageId);
        PendingIntent openPending = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean arabic = java.util.Locale.getDefault().getLanguage().equals("ar");
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL) : new Notification.Builder(context);
        Notification.Builder notification = builder
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(messageId > 0 ? LocaleController.getString(R.string.NabdhV1MessageReminderTitle)
                        : (arabic ? "تذكير بمحادثة" : "Chat reminder"))
                .setContentText(messageId > 0 ? LocaleController.getString(R.string.NabdhV1MessageReminderText)
                        : (arabic ? "اضغط للعودة إلى المحادثة" : "Tap to return to the conversation"))
                .setContentIntent(openPending).setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE);
        if (ownerId != 0) {
            Intent later = new Intent(context, NabdhSwipeReminder.class).setAction(SNOOZE)
                    .setData(identity(account, dialogId)).putExtra("account", account)
                    .putExtra("dialogId", dialogId).putExtra("fired", when);
            PendingIntent laterPending = PendingIntent.getBroadcast(context, 0, later,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            notification.addAction(new Notification.Action.Builder(null,
                    NabdhStrings.get(context, R.string.NabdhReminderSnooze), laterPending).build());
        }
        manager.notify(identity(account, dialogId).toString(), 1, notification.build());
    }
}
