package org.telegram.messenger;

/** Per-account transfer preferences. The native scheduler still controls the queue. */
public final class NabdhTransferSpeed {
    public static final String DOWNLOAD_MODE = "nabdh_download_speed";
    public static final String UPLOAD_BOOST = "nabdh_upload_speed_boost";
    public static final int OFF = 0;
    public static final int FAST = 1;
    public static final int ULTRA = 2;
    public static final long MIN_DOWNLOAD_BYTES = 8L * 1024 * 1024;
    public static final int UPLOAD_BUDGET_KIB = 16 * 1024;

    private NabdhTransferSpeed() {}

    public static int downloadMode(int account) {
        int saved = MessagesController.getMainSettings(account).getInt(DOWNLOAD_MODE, OFF);
        return saved == FAST || saved == ULTRA ? saved : OFF;
    }

    public static boolean uploadEnabled(int account) {
        return MessagesController.getMainSettings(account).getBoolean(UPLOAD_BOOST, false);
    }
}
