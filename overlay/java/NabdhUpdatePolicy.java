package org.telegram.ui;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** Bounded release metadata, plain text only; no account data or remote links. */
public final class NabdhUpdatePolicy {
    public static final int MAX_BYTES = 4096;
    public static final int MAX_NOTES = 8;
    private static final int MAX_NOTE_LENGTH = 140;
    private static final Pattern CODE = Pattern.compile("0|[1-9][0-9]{0,9}");
    private static final Pattern LABEL = Pattern.compile("[0-9][A-Za-z0-9._+-]{0,39}");
    private NabdhUpdatePolicy() {}
    public static final class Release {
        public final int code;
        public final String label;
        private final List<String> english;
        private final List<String> arabic;
        private Release(int code, String label, List<String> english, List<String> arabic) {
            this.code = code;
            this.label = label;
            this.english = Collections.unmodifiableList(new ArrayList<>(english));
            this.arabic = Collections.unmodifiableList(new ArrayList<>(arabic));
        }
        public boolean newerThan(int installed) { return code > 0 && code > installed; }
        public List<String> notes(boolean preferArabic) {
            List<String> preferred = preferArabic ? arabic : english;
            return !preferred.isEmpty() ? preferred : (preferArabic ? english : arabic);
        }
    }
    public static Release parse(String body) {
        if (body == null || body.length() > MAX_BYTES ||
                body.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IllegalArgumentException("size");
        String[] lines = body.replace("\r\n", "\n").split("\n", -1);
        int n = lines.length;
        if (n > 1 && lines[n - 1].isEmpty()) n--;
        if (n < 1 || n > 2 + 2 * MAX_NOTES || !CODE.matcher(lines[0]).matches())
            throw new IllegalArgumentException("version code");
        long code = Long.parseLong(lines[0]);
        if (code > 2100000000L) throw new IllegalArgumentException("version range");
        List<String> en = new ArrayList<>(), ar = new ArrayList<>();
        if (code == 0 && n == 1) return new Release(0, "", en, ar);
        if (code == 0 || n < 2 || !LABEL.matcher(lines[1]).matches())
            throw new IllegalArgumentException("version label");
        for (int i = 2; i < n; i++) {
            String line = lines[i];
            List<String> dest;
            if (line.startsWith("en:")) dest = en;
            else if (line.startsWith("ar:")) dest = ar;
            else throw new IllegalArgumentException("note language");
            String note = line.substring(3).trim();
            if (note.isEmpty() || note.length() > MAX_NOTE_LENGTH ||
                    dest.size() >= MAX_NOTES || note.contains("://"))
                throw new IllegalArgumentException("note");
            for (int j = 0; j < note.length(); j++) {
                char ch = note.charAt(j);
                if (Character.isISOControl(ch) || Character.getType(ch) == Character.FORMAT)
                    throw new IllegalArgumentException("note control character");
            }
            dest.add(note);
        }
        return new Release((int) code, lines[1], en, ar);
    }
}
