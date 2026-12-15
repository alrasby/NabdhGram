package org.telegram.ui.Components;

/** Deterministic, synthetic regression fixtures; NOT a real-world accuracy study. */
public final class NabdhShieldVerificationTest {
    private static int count;
    private static void check(boolean ok, String id) {
        count++;
        if (!ok) throw new AssertionError("NabdhShield verification: " + id);
    }
    private static void contains(String actual, String value, String id) {
        check(actual.contains(value), id + " missing: " + value);
    }
    public static void main(String[] args) throws java.io.IOException {
        contains(NabdhV1Engine.shield("http://example.test/a", false),
                "Unencrypted HTTP", "http");
        contains(NabdhV1Engine.shield("https://user:pass@example.test/a", false),
                "Embedded username/password", "userinfo");
        contains(NabdhV1Engine.shield("https://xn--e1afmkfd.test/", false),
                "Punycode host", "punycode");
        contains(NabdhV1Engine.shield("https://192.0.2.2/test", false),
                "Direct IP-address host", "ip");
        contains(NabdhV1Engine.shield("https://files.test/photo.jpg.exe", false),
                "double extension", "double-extension");
        contains(NabdhV1Engine.shield("https://files.test/update.apk", false),
                "Executable download", "apk");
        contains(NabdhV1Engine.shield("https://ordinary.example/path", false),
                "does NOT mean safe", "https-is-not-proof");
        contains(NabdhV1Engine.shield("https://ordinary.example/path", true),
                "لا يثبت الأمان", "arabic-no-false-safety");
        contains(NabdhV1Engine.shield("just a friendly greeting", false),
                "No HTTP/HTTPS links", "empty-links");
        contains(NabdhV1Engine.scam("Urgent: send your OTP now", false),
                "Verification/login code", "otp");
        contains(NabdhV1Engine.scam("Urgent: send your OTP now", false),
                "urgency", "urgency");
        contains(NabdhV1Engine.scam("Send money by bank transfer", false),
                "payment or transfer", "payment");
        contains(NabdhV1Engine.scam("Official support team requests a code", false),
                "support/admin identity", "impersonation");
        contains(NabdhV1Engine.scam("أرسل رمز التحقق فورا", true),
                "رمز دخول", "arabic-otp");
        contains(NabdhV1Engine.scam("أرسل رمز التحقق فورا", true),
                "استعجال", "arabic-urgency");
        contains(NabdhV1Engine.scam("تحويل بنكي عاجل", true),
                "طلب مالي", "arabic-payment");
        contains(NabdhV1Engine.scam("رسالة عادية من صديق", true),
                "لا يعني أن الرسالة آمنة", "arabic-no-false-safety");
        contains(NabdhV1Engine.scam("Normal friendly message", false),
                "does not mean the message is safe", "en-no-false-safety");
        check(NabdhV1Engine.scam("Normal friendly message", false).equals(
                NabdhV1Engine.scam("Normal friendly message", false)),
                "deterministic-output");
        byte[] pdf = new byte[]{'%', 'P', 'D', 'F', '-'};
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
        byte[] zip = new byte[]{'P', 'K', 3, 4};
        byte[] elf = new byte[]{0x7f, 'E', 'L', 'F'};
        byte[] exe = new byte[]{'M', 'Z'};
        check("PDF".equals(NabdhFileGuard.signature(pdf)), "pdf-magic");
        check("PNG".equals(NabdhFileGuard.signature(png)), "png-magic");
        check("ZIP".equals(NabdhFileGuard.signature(zip)), "zip-magic");
        check("ELF".equals(NabdhFileGuard.signature(elf)), "elf-magic");
        check("MZ".equals(NabdhFileGuard.signature(exe)), "exe-magic");
        check(NabdhV1Engine.displayedDestinationMismatch("https://www.example.com/", "https://example.org"),
                "displayed link has a different destination");
        check(!NabdhV1Engine.displayedDestinationMismatch("https://www.Example.com./", "https://example.com"),
                "canonical spelling of the same host");
        check(!NabdhV1Engine.displayedDestinationMismatch("View document", "https://example.com"),
                "ordinary non-domain link label");
        String sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        NabdhFileGuard.LocalInspection selected = NabdhFileGuard.inspectSelectedStream(
                "sample.txt", "text/plain", new java.io.ByteArrayInputStream(new byte[]{'a', 'b', 'c'}), false);
        check(NabdhFileGuard.matchesSha256(" " + sha.toUpperCase(java.util.Locale.ROOT) + " ", selected.sha256()),
                "checksum reflects all bytes in a short stream");
        check(!NabdhFileGuard.matchesSha256(sha.substring(1), selected.sha256()), "truncated reference rejected");
        check(NabdhFileGuard.shouldWarn("report.pdf.exe", null, new byte[]{1}), "disguised executable name");
        check(NabdhFileGuard.shouldWarn("report\u202egnp.exe", null, new byte[]{1}), "bidirectional filename mask");
        check(!NabdhFileGuard.shouldWarn("archive.tar.gz", null, new byte[]{1}), "normal compound extension");
        check(!NabdhFileGuard.inspect("sample.pdf", "application/pdf", new byte[]{1}, false).contains("⚠"),
                "unrecognized content is inconclusive");
        check("UNKNOWN".equals(NabdhFileGuard.signature(new byte[0])), "empty-magic");
        contains(NabdhFileGuard.inspect("invoice.pdf", "application/pdf", zip, false),
                "does not match", "zip-masked-pdf");
        contains(NabdhFileGuard.inspect("image.png", "image/png", elf, false),
                "Executable header", "elf-masked-png");
        contains(NabdhFileGuard.inspect("invoice.pdf", "application/pdf", pdf, false),
                "does not scan for malware", "matching-magic-is-not-safety");
        contains(NabdhFileGuard.inspect("invoice.pdf", "application/pdf", png, false),
                "Declared PDF MIME type conflicts", "mime-mismatch");
        contains(NabdhFileGuard.inspect("image.png", null, new byte[0], true),
                "توقيع غير معروف", "arabic-unknown-file");
        contains(NabdhFileGuard.inspect("image.png", null, new byte[0], true),
                "لا يتحقق من سلامة الملف", "arabic-no-file-safety-cert");
        String unknown = NabdhFileGuard.inspect("unknown.bin", null, new byte[]{1}, false);
        contains(unknown, "Inconclusive", "unknown-header-is-inconclusive");
        check(!unknown.contains("matches"), "unknown-does-not-pass");
        contains(NabdhFileGuard.inspect("archive.zip", null, zip, false),
                "matches the declared file type", "matching-zip");
        String apk = NabdhFileGuard.inspect("update.apk", null, zip, false);
        contains(apk, "APK files also start with a ZIP header", "apk-container-explained");
        check(!apk.contains("matches"), "zip-header-alone-does-not-verify-apk");
        contains(NabdhFileGuard.inspect("attachment", "application/vnd.android.package-archive", pdf, false),
                "Declared APK MIME type conflicts", "apk-mime-mismatch");
        java.io.InputStream partialReads = new java.io.ByteArrayInputStream(new byte[32]) {
            @Override public synchronized int read(byte[] bytes, int offset, int length) {
                return super.read(bytes, offset, Math.min(1, length));
            }
        };
        check(NabdhFileGuard.readHeader(partialReads).length == 16 && partialReads.available() == 16,
                "short-provider-reads-fill-but-never-exceed-header-budget");
        java.nio.file.Path local = java.nio.file.Files.createTempFile("nabdh-shield-fixture", ".dat");
        try {
            java.nio.file.Files.write(local, zip);
            contains(NabdhFileGuard.warningBeforeOpen(local.toFile(), "INVOICE.PDF", null, false),
                    "does not match", "real-file-open-zip-as-pdf");
            check(NabdhFileGuard.warningBeforeOpen(local.toFile(), "archive.zip", null, false) == null,
                    "real-file-open-matching-zip");
            java.nio.file.Files.write(local, pdf);
            check(NabdhFileGuard.warningBeforeOpen(local.toFile(), "report.pdf", "application/pdf", false) == null,
                    "real-file-open-matching-pdf");
            java.nio.file.Files.write(local, elf);
            contains(NabdhFileGuard.warningBeforeOpen(local.toFile(), null, null, false),
                    "Executable header", "real-file-open-elf-without-extension");
            java.nio.file.Files.write(local, new byte[]{'P'});
            check(NabdhFileGuard.warningBeforeOpen(local.toFile(), "partial.pdf", null, false) == null,
                    "real-file-open-unknown-header");
            try (java.util.zip.ZipOutputStream archive = new java.util.zip.ZipOutputStream(
                    java.nio.file.Files.newOutputStream(local))) {
                archive.putNextEntry(new java.util.zip.ZipEntry("AndroidManifest.xml"));
                archive.write(new byte[]{3, 0, 8, 0, 8, 0, 0, 0});
                archive.closeEntry();
            }
            contains(NabdhFileGuard.warningBeforeOpen(local.toFile(), "invoice.docx", null, false),
                    "Android package manifest", "android-package-masked-as-office-document");
            check(NabdhFileGuard.warningBeforeOpen(local.toFile(), "update.apk", null, false) == null,
                    "declared-android-package-does-not-trigger-disguise-warning");
        } finally {
            java.nio.file.Files.deleteIfExists(local);
        }
        check(NabdhFileGuard.warningBeforeOpen(local.toFile(), "missing.pdf", null, false) == null,
                "real-file-open-missing-file");
        System.out.println("PASS: " + count + " synthetic NabdhShield assertions");
        System.out.println("NOTE: unit regressions are not real-world precision/recall");
    }
}
