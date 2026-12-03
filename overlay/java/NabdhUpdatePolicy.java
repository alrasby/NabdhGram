package org.telegram.ui;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bounded release metadata, plain text only; no account data or remote links. */
public final class NabdhUpdatePolicy {
    public static final int MAX_BYTES = 4096;
    public static final int MAX_CHANNEL_BYTES = 512 * 1024;
    public static final int MAX_NOTES = 8;
    private static final int MAX_NOTE_LENGTH = 140;
    private static final Pattern CODE = Pattern.compile("0|[1-9][0-9]{0,9}");
    private static final Pattern LABEL = Pattern.compile("[0-9][A-Za-z0-9._+-]{0,39}");
    public static final String CHANNEL = "https://t.me/nabdhgram";
    public static final String CHANNEL_FEED = "https://t.me/s/nabdhgram";
    private static final String RELEASE_MARKER = "NABDHGRAM-RELEASE\n";
    private static final String WIDGET = "<div class=\"tgme_widget_message_wrap js-widget_message_wrap\">";
    private static final Pattern POST = Pattern.compile("<div class=\"tgme_widget_message [^\"<>]*\" data-post=\"nabdhgram/([1-9][0-9]{0,9})\"");
    private static final Pattern APK = Pattern.compile("<div class=\"tgme_widget_message_document_title[^\"<>]*\"[^<>]*>nabdhgram-release-v([1-9][0-9]{0,9})-([0-9][A-Za-z0-9._+-]{0,39})\\.apk</div>");
    private static final Pattern CAPTION = Pattern.compile("<div class=\"tgme_widget_message_text js-message_text\"[^<>]*>(.*?)</div>", Pattern.DOTALL);
    private static final Pattern BREAK = Pattern.compile("<br\\s*/?>");
    private NabdhUpdatePolicy() {}
    public static final class Release {
        public final int code;
        public final String label;
        public final long postId;
        private final List<String> english;
        private final List<String> arabic;
        private Release(int code, String label, List<String> english, List<String> arabic) {
            this(code, label, english, arabic, 0);
        }
        private Release(int code, String label, List<String> english, List<String> arabic, long postId) {
            this.code = code;
            this.label = label;
            this.postId = postId;
            this.english = Collections.unmodifiableList(new ArrayList<>(english));
            this.arabic = Collections.unmodifiableList(new ArrayList<>(arabic));
        }
        public boolean newerThan(int installed) { return code > 0 && code > installed; }
        public List<String> notes(boolean preferArabic) {
            List<String> preferred = preferArabic ? arabic : english;
            return !preferred.isEmpty() ? preferred : (preferArabic ? english : arabic);
        }
    }
    public static Release parseChannel(String html) {
        if (html == null || html.length() > MAX_CHANNEL_BYTES ||
                html.getBytes(StandardCharsets.UTF_8).length > MAX_CHANNEL_BYTES)
            throw new IllegalArgumentException("channel size");
        Release latest = new Release(0, "", Collections.emptyList(), Collections.emptyList());
        boolean recognized = false;
        for (int start = html.indexOf(WIDGET); start >= 0; ) {
            int next = html.indexOf(WIDGET, start + WIDGET.length());
            String widget = html.substring(start + WIDGET.length(), next < 0 ? html.length() : next);
            start = next;
            Matcher post = POST.matcher(widget);
            if (!post.lookingAt()) continue;
            recognized = true;
            Matcher apk = APK.matcher(widget);
            if (widget.contains("tgme_widget_message_forwarded_from") || !apk.find()) continue;
            String version = apk.group(1) + "\n" + apk.group(2);
            Matcher caption = CAPTION.matcher(widget);
            try {
                long postId = Long.parseLong(post.group(1));
                Release release = parse(version);
                if (release.code < latest.code || (release.code == latest.code && postId <= latest.postId)) continue;
                if (caption.find()) release = withChannelNotes(release, caption.group(1));
                latest = new Release(release.code, release.label, release.english, release.arabic, postId);
            } catch (IllegalArgumentException ignored) {
                // A malformed announcement must not hide other valid releases.
            }
        }
        if (!recognized) throw new IllegalArgumentException("unrecognized channel feed");
        return latest;
    }
    private static Release withChannelNotes(Release release, String html) {
        String caption = BREAK.matcher(html).replaceAll("\n");
        if (!caption.startsWith(RELEASE_MARKER) || caption.indexOf('<') >= 0) return release;
        try {
            Release described = parse(caption.substring(RELEASE_MARKER.length())
                .replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&"));
            if (described.code == release.code && described.label.equals(release.label)) return described;
        } catch (IllegalArgumentException ignored) {
            // The attachment identifies the release even without valid notes.
        }
        return release;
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
