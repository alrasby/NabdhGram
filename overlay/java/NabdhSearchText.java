package org.telegram.messenger;

import java.util.Locale;

/** Local Arabic matching only. The original query is still sent to Telegram search. */
public final class NabdhSearchText {
    private NabdhSearchText() {}

    public static String normalize(String text) {
        if (text == null) return "";
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u0640' || c >= '\u064B' && c <= '\u065F' || c == '\u0670') continue;
            switch (c) {
                case 'أ', 'إ', 'آ', 'ٱ' -> result.append('ا');
                case 'ى', 'ی' -> result.append('ي');
                case 'ک' -> result.append('ك');
                default -> {
                    if (c >= '٠' && c <= '٩') result.append((char) ('0' + c - '٠'));
                    else if (c >= '۰' && c <= '۹') result.append((char) ('0' + c - '۰'));
                    else result.append(c);
                }
            }
        }
        return result.toString().toLowerCase(Locale.ROOT).trim();
    }

    public static boolean wordStartsWith(String value, String query) {
        if (value == null || query == null) return false;
        int metadata = value.indexOf(";;;");
        String text = normalize(metadata < 0 ? value : value.substring(0, metadata));
        String term = normalize(query);
        return !term.isEmpty() && (text.startsWith(term) || text.contains(" " + term));
    }

    public static boolean contains(String value, String query) {
        String term = normalize(query);
        return !term.isEmpty() && normalize(value).contains(term);
    }
}
