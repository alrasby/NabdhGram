package org.telegram.ui;

import java.util.regex.Pattern;

/** Bounded, pure release-manifest parser. No network or account state. */
public final class NabdhUpdatePolicy {
    public static final int MAX_BYTES = 256;
    private static final Pattern CODE = Pattern.compile("0|[1-9][0-9]{0,9}");
    private static final Pattern LABEL = Pattern.compile("[0-9][A-Za-z0-9._+-]{0,39}");
    private NabdhUpdatePolicy() {}
    public static final class Release {
        public final int code;
        public final String label;
        private Release(int code, String label) { this.code = code; this.label = label; }
        public boolean newerThan(int installed) { return code > 0 && code > installed; }
    }
    public static Release parse(String body) {
        if (body == null || body.length() > MAX_BYTES) throw new IllegalArgumentException("size");
        String[] lines = body.replace("\r\n", "\n").split("\n", -1);
        int n = lines.length;
        if (n > 1 && lines[n - 1].isEmpty()) n--;
        if (n < 1 || n > 2 || !CODE.matcher(lines[0]).matches())
            throw new IllegalArgumentException("version code");
        long code = Long.parseLong(lines[0]);
        if (code > 2100000000L) throw new IllegalArgumentException("version range");
        if (code == 0 && n == 1) return new Release(0, "");
        if (code == 0 || n != 2 || !LABEL.matcher(lines[1]).matches())
            throw new IllegalArgumentException("version label");
        return new Release((int) code, lines[1]);
    }
}
