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
    public static void main(String[] args) {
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
        System.out.println("PASS: update manifest bounds, version comparison, fail-closed parsing");
    }
}
