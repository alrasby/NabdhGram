package org.telegram.ui;

import java.util.Calendar;
import java.util.TimeZone;

public final class NabdhReminderCadenceTest {
    private static long local(int day, int hour) {
        Calendar time = Calendar.getInstance();
        time.clear();
        time.set(2026, Calendar.MARCH, day, hour, 0, 0);
        return time.getTimeInMillis();
    }

    private static void expect(long actual, long expected, String scenario) {
        if (actual != expected) throw new AssertionError(scenario);
    }

    public static void main(String[] args) {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            expect(NabdhReminderCadence.next(local(7, 9), local(7, 10), 0), 0L, "one shot");
            expect(NabdhReminderCadence.next(local(7, 9), local(7, 10), 1), local(8, 9),
                    "daylight saving transition preserves local hour");
            expect(NabdhReminderCadence.next(local(7, 9), local(9, 8), 1), local(9, 9),
                    "restart before the next slot");
            expect(NabdhReminderCadence.next(local(7, 9), local(15, 1), 7), local(21, 9),
                    "skip missed weeks without repeated notifications");
        } finally {
            TimeZone.setDefault(original);
        }
        System.out.println("PASS: one-shot, daily, weekly and delayed reminder cadence");
    }
}
