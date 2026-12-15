package org.telegram.ui;

import java.util.Calendar;

final class NabdhReminderCadence {
    private NabdhReminderCadence() {}

    static long next(long previous, long now, int days) {
        if (days != 1 && days != 7) return 0L;
        Calendar next = Calendar.getInstance();
        next.setTimeInMillis(previous);
        long elapsedDays = Math.max(0, (now - previous) / 86_400_000L);
        long skip = Math.min(Integer.MAX_VALUE - 7L, Math.max(1L, elapsedDays / days - 1) * days);
        next.add(Calendar.DATE, (int) skip);
        while (next.getTimeInMillis() <= now) next.add(Calendar.DATE, days);
        return next.getTimeInMillis();
    }
}
