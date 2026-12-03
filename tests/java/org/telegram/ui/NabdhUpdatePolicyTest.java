package org.telegram.ui;

public final class NabdhUpdatePolicyTest {
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("update policy");
    }
    private static void invalid(String value) {
        try { NabdhUpdatePolicy.parse(value); }
        catch (IllegalArgumentException e) { return; }
        throw new AssertionError("accepted invalid manifest: " + value);
    }
    private static String post(String channel, int id, String filename, String caption, boolean forwarded) {
        return "<div class=\"tgme_widget_message_wrap js-widget_message_wrap\">" +
            "<div class=\"tgme_widget_message js-widget_message\" data-post=\"" + channel + "/" + id + "\">" +
            (forwarded ? "<div class=\"tgme_widget_message_forwarded_from\"></div>" : "") +
            (filename == null ? "" : "<div class=\"tgme_widget_message_document_title accent_color\" dir=\"auto\">" + filename + "</div>") +
            "<div class=\"tgme_widget_message_text js-message_text\" dir=\"auto\">" + caption + "</div></div></div>";
    }
    public static void main(String[] args) throws Exception {
        check(!NabdhUpdatePolicy.parse("0\n").newerThan(1));
        NabdhUpdatePolicy.Release r = NabdhUpdatePolicy.parse("7310\r\n1.5\r\n");
        check(r.code == 7310 && r.label.equals("1.5"));
        check(r.newerThan(7309) && !r.newerThan(7310) && !r.newerThan(7311));
        invalid(null); invalid(""); invalid("-1\n1.5"); invalid("00"); invalid("0\n1.5");
        invalid("7310"); invalid("7310\nhttps://evil.test"); invalid("7310\n1.5\nextra");
        invalid("2100000001\n1.5"); invalid("99999999999999999999\n1.5");
        invalid("7310\n1.5\n\n"); invalid("7310\n1.5<script>");
        NabdhUpdatePolicy.Release notes = NabdhUpdatePolicy.parse(
            "7310\n1.5\nen:Network fixes\nar:تحسين الشبكة\nen:New themes\nar:ثيمات جديدة\n");
        check(notes.notes(false).size() == 2 && notes.notes(false).get(0).equals("Network fixes"));
        check(notes.notes(true).get(1).equals("ثيمات جديدة"));
        check(r.notes(true).isEmpty());
        check(NabdhUpdatePolicy.parse("7310\n1.5\nen:Fix").notes(true).get(0).equals("Fix"));
        invalid("7310\n1.5\nfr:unexpected");
        invalid("7310\n1.5\nen:https://example.org");
        invalid("7310\n1.5\nar:bad\u202Etext");
        invalid("7310\n1.5\nen:");
        invalid("7310\n1.5\nen:" + "a".repeat(141));
        invalid("7310\n1.5\n" + "en:note\n".repeat(9));
        invalid("7310\n1.5\n" + "ar:" + "ع".repeat(2100));
        invalid("7310\n1.5 ".repeat(600));
        String apk = "nabdhgram-release-v73729-13.4.0.apk";
        String caption = "NABDHGRAM-RELEASE<br/>73729<br/>13.4.0<br/>en:Fix &amp; polish<br/>ar:تحسين الاستقرار";
        String ordinary = post("nabdhgram", 39, "nabdhgram-release.apk", caption, false);
        check(NabdhUpdatePolicy.parseChannel(ordinary).code == 0);
        check(NabdhUpdatePolicy.parseChannel(post("nabdhgram", 41, apk, "", false)).code == 73729);
        String feed = ordinary + post("nabdhgram", 41, apk, caption, false) +
            post("nabdhgram", 42, null, caption.replace("73729", "99999"), false) +
            post("other", 43, apk.replace("73729", "99999"), caption, false) +
            post("nabdhgram", 44, apk.replace("73729", "99999"), caption, true) +
            post("nabdhgram", 45, "something-else.apk", caption.replace("73729", "99999"), false) +
            post("nabdhgram", 46, apk.replace("73729", "73719"), caption, false) +
            post("nabdhgram", 47, apk.replace("73729", "2100000001"), caption, false);
        NabdhUpdatePolicy.Release channel = NabdhUpdatePolicy.parseChannel(feed);
        check(channel.postId == 41 && channel.code == 73729 && channel.newerThan(73719));
        check(!channel.newerThan(73729) && channel.notes(false).get(0).equals("Fix & polish"));
        check(channel.notes(true).get(0).equals("تحسين الاستقرار"));
        check(NabdhUpdatePolicy.parseChannel(post("nabdhgram", 49, apk,
            caption.replace("73729", "99999"), false)).notes(false).isEmpty());
        if (args.length == 1) {
            String live = java.nio.file.Files.readString(java.nio.file.Path.of(args[0]));
            NabdhUpdatePolicy.Release liveRelease = NabdhUpdatePolicy.parseChannel(live);
            System.out.println("Live channel snapshot recognized, release code " + liveRelease.code);
            check(NabdhUpdatePolicy.parseChannel(live + post("nabdhgram", 9876,
                apk.replace("73729", "2100000000"), caption, false)).postId == 9876);
        }
        System.out.println("PASS: update manifest bounds, version comparison, fail-closed parsing");
    }
}
