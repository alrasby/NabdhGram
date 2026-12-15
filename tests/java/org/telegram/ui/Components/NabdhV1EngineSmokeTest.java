package org.telegram.ui.Components;

/** Pure-Java offline regression checks, runnable with host JDK (no Android SDK). */
public final class NabdhV1EngineSmokeTest {
    private static void check(boolean pass, String why) {
        if (!pass) throw new AssertionError(why);
    }
    public static void main(String[] args) {
        String input = "يجب إغلاق المهمة 2026-11-15. هل نتفق على ذلك؟ تم الاتفاق اليوم.";
        String focus = NabdhV1Engine.focus(input, true);
        check(focus.contains("2026-11-15"), "date extraction");
        check(focus.contains("يجب إغلاق"), "task extraction");
        check(focus.contains("هل نتفق"), "Arabic question");
        check(focus.contains("تم الاتفاق"), "decision extraction");
        String recap = NabdhV1Engine.catchUp(input, true);
        check(recap.contains("عدد المقاطع"), "manual source scope");
        check(recap.contains("تم الاتفاق"), "recap decisions");
        String security = NabdhV1Engine.shield(
            "http://127.0.0.1/login and https://example.com/pay.pdf.exe", false);
        check(security.contains("Unencrypted HTTP"), "http warning");
        check(security.contains("Direct IP"), "IP host warning");
        check(security.contains("double extension"), "executable disguise warning");
        check(NabdhV1Engine.shield("hello", true).contains("لم تُكتشف"), "no url case");
        check(NabdhV1Engine.bounded(null).isEmpty(), "null safe");
        check(NabdhV1Engine.bounded("x".repeat(12000)).length() == 8000, "length cap");
        String edge = "x".repeat(7999) + "😀" + "abc";
        check(NabdhV1Engine.bounded(edge).length() == 7999, "surrogate-safe bound");
        check(!NabdhV1Engine.shield("https://example.com", false).contains("Verified safe"),
              "no unconditional URL safety guarantee");
        String preview = NabdhV1Engine.shield("Click here", java.util.Arrays.asList(
                "https://login.example:secret@destination.example:8443/path?token=private#fragment",
                "https://bücher.example/",
                "https://[::1]/",
                "javascript:alert(1)"), false);
        check(preview.contains("https://destination.example:8443"), "actual hidden-link destination and port");
        check(preview.contains("Embedded username/password"), "embedded credentials warning");
        check(!preview.contains("login.example") && !preview.contains("secret")
                && !preview.contains("private") && !preview.contains("fragment")
                && !preview.contains("javascript"), "preview excludes credentials, tokens and non-web links");
        check(preview.contains("xn--bcher-kva.example") && preview.contains("Punycode"),
                "international domain is normalized and flagged");
        check(preview.contains("[::1]") && preview.contains("Direct IP"), "IPv6 destination is flagged");
        check(NabdhV1Engine.digestPriority("متابعة عادية", true) >
                NabdhV1Engine.digestPriority("تم الاتفاق اليوم", false), "direct mention before decision");
        check(NabdhV1Engine.digestPriority("تم الاتفاق اليوم", false) >
                NabdhV1Engine.digestPriority("hello", false), "Arabic decision before routine chatter");
        String arabicFocus = NabdhV1Engine.focus("راجع تقرير.pdf يوم ١٥ ديسمبر ٢٠٢٦.\nما القرار؟", true);
        check(arabicFocus.contains("١٥ ديسمبر ٢٠٢٦") && arabicFocus.contains("ملفات مذكورة:")
                && arabicFocus.contains("تقرير.pdf"), "Arabic dates and filename references");
        check(NabdhV1Engine.digestPriority("reply", false, true) >
                NabdhV1Engine.digestPriority("approved", false), "replies before ordinary decisions");
        String scam = NabdhV1Engine.scam("Urgent: give me your OTP to the official support team", false);
        check(scam.contains("Verification/login code"), "English OTP signal");
        check(scam.contains("urgency"), "English urgency signal");
        check(scam.contains("support/admin"), "English impersonation signal");
        check(NabdhV1Engine.scam("أرسل رمز التحقق فورا", true).contains("رمز دخول"),
                "Arabic OTP pressure");
        check(NabdhV1Engine.scam("Ordinary friendly message", false)
                .contains("does not mean the message is safe"), "scam no-safety disclaimer");

        byte[] pdf = "%PDF-1.7".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        byte[] zip = new byte[]{'P', 'K', 3, 4, 0, 0};
        byte[] executable = new byte[]{0x7f, 'E', 'L', 'F', 0, 0};
        check("PDF".equals(NabdhFileGuard.signature(pdf)), "PDF magic bytes");
        check("ZIP".equals(NabdhFileGuard.signature(zip)), "ZIP magic bytes");
        check(NabdhFileGuard.inspect("report.pdf", "application/pdf", zip, false)
                .contains("does not match"), "ZIP disguised as PDF detected");
        check(NabdhFileGuard.inspect("report.pdf", "application/pdf", pdf, false)
                .contains("does not scan for malware"), "matching header never certifies safety");
        check(NabdhFileGuard.inspect("photo.png", "image/png", executable, false)
                .contains("Executable header"), "ELF executable detected");
        check(NabdhFileGuard.inspect("photo.png", null, new byte[0], true)
                .contains("نوع الملف لا يطابق"), "unknown signature not accepted as PNG");
        System.out.println("PASS: local Focus Lens, manual catch-up, Shield, scam/file signals, bounds");
    }
}
