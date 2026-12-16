package org.telegram.messenger;

/** Overrides previews in regular chats while leaving secret-chat preferences independent. */
public final class NabdhMapPreviews {
    private static final String KEY = "nabdh_map_preview_provider";
    private NabdhMapPreviews() {}

    public static int preference(int account) {
        return MessagesController.getMainSettings(account).getInt(KEY, 0);
    }

    public static void setPreference(int account, int value) {
        MessagesController.getMainSettings(account).edit().putInt(KEY, value).apply();
    }

    public static int provider(MessageObject message, int fallback) {
        if ((int) message.getDialogId() == 0) return fallback;
        int option = preference(message.currentAccount);
        if (option == 4) return -1;
        if (option == 1) return 2;
        if (!message.canForwardMessage()) return fallback;
        return switch (option) {
            case 2 -> 0; // Google static maps
            case 3 -> 1; // Yandex static maps
            default -> fallback;
        };
    }
}
