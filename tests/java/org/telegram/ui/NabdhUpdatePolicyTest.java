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
        invalid("7310\n1.5 ".repeat(60));
        System.out.println("PASS: update manifest bounds, version comparison, fail-closed parsing");
    }
}
