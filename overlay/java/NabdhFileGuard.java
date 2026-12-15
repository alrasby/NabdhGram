package org.telegram.ui.Components;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * On-demand, offline, bounded file-signature checks. This is NOT an antivirus
 * engine or reputation system.
 * Inspect the header and, for small ZIP containers, Android manifest metadata.
 */
public final class NabdhFileGuard {
    private static final long MAX_ARCHIVE_BYTES = 16 * 1024 * 1024L;
    private static final int MAX_HASH_BYTES = 32 * 1024 * 1024;
    private static final Pattern MISLEADING_NAME = Pattern.compile(
            "[\\u202a-\\u202e\\u2066-\\u2069]|\\.(pdf|docx?|xlsx?|png|jpe?g|gif|txt)\\.(apk|exe|bat|cmd|msi|scr)$");
    private static final String APK_MIME = "application/vnd.android.package-archive";
    private NabdhFileGuard() { }

    private static boolean bytes(byte[] b, int... values) {
        if (b == null || b.length < values.length) return false;
        for (int i = 0; i < values.length; i++) {
            if ((b[i] & 0xff) != values[i]) return false;
        }
        return true;
    }

    public static String signature(byte[] b) {
        if (bytes(b, 0x25, 0x50, 0x44, 0x46, 0x2d)) return "PDF";
        if (bytes(b, 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) return "PNG";
        if (bytes(b, 0xff, 0xd8, 0xff)) return "JPEG";
        if (bytes(b, 0x47, 0x49, 0x46, 0x38, 0x37, 0x61)
                || bytes(b, 0x47, 0x49, 0x46, 0x38, 0x39, 0x61)) return "GIF";
        if (bytes(b, 0x50, 0x4b, 0x03, 0x04)
                || bytes(b, 0x50, 0x4b, 0x05, 0x06)
                || bytes(b, 0x50, 0x4b, 0x07, 0x08)) return "ZIP";
        if (bytes(b, 0x7f, 0x45, 0x4c, 0x46)) return "ELF";
        if (bytes(b, 0x4d, 0x5a)) return "MZ";
        return "UNKNOWN";
    }

    private static boolean isExecutable(String type) {
        return "ELF".equals(type) || "MZ".equals(type);
    }

    private static String declaredHeaderType(String lower) {
        if (lower.endsWith(".pdf")) return "PDF";
        if (lower.endsWith(".png")) return "PNG";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "JPEG";
        if (lower.endsWith(".gif")) return "GIF";
        if (lower.endsWith(".zip") || lower.endsWith(".apk")) return "ZIP";
        return null;
    }

    static boolean shouldWarn(String name, String mime, byte[] header) {
        String type = signature(header);
        String lower = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (MISLEADING_NAME.matcher(lower).find()) return true;
        if ("UNKNOWN".equals(type)) return false;
        String expected = declaredHeaderType(lower);
        return isExecutable(type) || (expected != null && !expected.equals(type))
                || ("application/pdf".equalsIgnoreCase(mime) && !"PDF".equals(type))
                || (APK_MIME.equalsIgnoreCase(mime) && !"ZIP".equals(type));
    }

    /** Returns a warning only for identified inconsistencies in a local regular file. */
    public static String warningBeforeOpen(File file, String name, String mime, boolean arabic) {
        if (file == null || !file.isFile()) return null;
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] prefix = readHeader(input);
            String lower = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
            boolean claimsApk = lower.endsWith(".apk") || (lower.isEmpty() && APK_MIME.equalsIgnoreCase(mime));
            if ("ZIP".equals(signature(prefix)) && !claimsApk && isAndroidArchive(file)) {
                return arabic
                        ? "⚠ يحتوي الملف على بيان تثبيت أندرويد، بينما يظهر كنوع مختلف. هذا مؤشر محلي ولا يتحقق من سلامة الملف."
                        : "⚠ This file contains an Android package manifest, but is presented as another file type. This local check does not verify its safety.";
            }
            return shouldWarn(name, mime, prefix) ? inspect(name, mime, prefix, arabic) : null;
        } catch (IOException | SecurityException unavailable) {
            return null;
        }
    }

    public static byte[] readHeader(InputStream input) throws IOException {
        byte[] header = new byte[16];
        int count = 0;
        while (count < header.length) {
            int read = input.read(header, count, header.length - count);
            if (read < 0) break;
            if (read == 0) {
                int next = input.read();
                if (next < 0) break;
                header[count++] = (byte) next;
            } else {
                count += read;
            }
        }
        return Arrays.copyOf(header, count);
    }

    public record LocalInspection(String report, String sha256) {}

    public static LocalInspection inspectSelectedStream(String name, String mime, InputStream input,
                                                        boolean arabic) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            return new LocalInspection(inspect(name, mime, readHeader(input), arabic), null);
        }
        DigestInputStream hashing = new DigestInputStream(input, digest);
        byte[] header = readHeader(hashing);
        String report = inspect(name, mime, header, arabic);
        byte[] buffer = new byte[8192];
        int remaining = MAX_HASH_BYTES - header.length;
        while (remaining > 0) {
            int read = hashing.read(buffer, 0, Math.min(buffer.length, remaining));
            if (read < 0) break;
            if (read == 0) {
                if (hashing.read() < 0) break;
                read = 1;
            }
            remaining -= read;
        }
        if (remaining == 0 && input.read() >= 0) {
            return new LocalInspection(report + (arabic
                    ? "\n\nحساب بصمة SHA-256 متاح للملفات حتى 32 ميبيبايت."
                    : "\n\nSHA-256 comparison is available for files up to 32 MiB."), null);
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte value : digest.digest()) {
            hex.append(Character.forDigit((value & 0xff) >>> 4, 16));
            hex.append(Character.forDigit(value & 0x0f, 16));
        }
        String sha256 = hex.toString();
        return new LocalInspection(report + "\n\nSHA-256: " + '\u2066' + sha256 + '\u2069', sha256);
    }

    public static boolean isSha256(String value) {
        return value != null && value.trim().matches("[0-9A-Fa-f]{64}");
    }

    public static boolean matchesSha256(String expected, String actual) {
        return isSha256(expected) && isSha256(actual)
                && MessageDigest.isEqual(expected.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII),
                        actual.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }

    private static boolean isAndroidArchive(File file) {
        if (file.length() > MAX_ARCHIVE_BYTES) return false;
        try (ZipFile archive = new ZipFile(file)) {
            ZipEntry entry = archive.getEntry("AndroidManifest.xml");
            if (entry == null || entry.isDirectory() || entry.getSize() < 8) return false;
            try (InputStream manifest = archive.getInputStream(entry)) {
                // Android's binary XML chunk header (RES_XML_TYPE and header size).
                return manifest.read() == 3 && manifest.read() == 0
                        && manifest.read() == 8 && manifest.read() == 0;
            }
        } catch (IOException | SecurityException unavailable) {
            return false;
        }
    }

    public static String inspect(String displayName, String mime, byte[] header, boolean arabic) {
        String name = displayName == null ? "" : displayName.trim();
        String lower = name.toLowerCase(Locale.ROOT);
        String type = signature(header);
        boolean recognized = !"UNKNOWN".equals(type);
        String expected = declaredHeaderType(lower);
        boolean mismatch = recognized && expected != null && !expected.equals(type);
        boolean executable = isExecutable(type);
        boolean pdfMime = "application/pdf".equalsIgnoreCase(mime);
        boolean apkClaim = lower.endsWith(".apk") || APK_MIME.equalsIgnoreCase(mime);
        boolean mimeMismatch = recognized && ((pdfMime && !"PDF".equals(type))
                || (APK_MIME.equalsIgnoreCase(mime) && !"ZIP".equals(type)));
        boolean misleadingName = MISLEADING_NAME.matcher(lower).find();
        StringBuilder out = new StringBuilder();
        if (!recognized) {
            out.append(arabic
                    ? "النتيجة غير حاسمة: توقيع غير معروف أو لم تتوفر بايتات كافية.\n"
                    : "Inconclusive: unrecognized signature or too few bytes.\n");
        } else {
            out.append(arabic ? "نوع بداية الملف: " : "File header: ").append(type).append('\n');
        }
        if (misleadingName) out.append(arabic
                ? "⚠ اسم الملف يحتوي على امتداد تنفيذي مزدوج أو محارف تغيّر اتجاه عرضه.\n"
                : "⚠ The filename has a disguised executable extension or text-direction controls.\n");
        if (mismatch) out.append(arabic
                ? "⚠ نوع الملف لا يطابق الامتداد الظاهر؛ تحقق قبل فتحه.\n"
                : "⚠ File header does not match its displayed extension; verify before opening.\n");
        if (executable) out.append(arabic
                ? "⚠ وُجد توقيع ملف تنفيذي. لا تشغّله من مصدر غير موثوق.\n"
                : "⚠ Executable header detected. Never run untrusted executables.\n");
        if (mimeMismatch) out.append(arabic
                ? "⚠ نوع الملف المُعلن لا يطابق توقيع البداية.\n"
                : pdfMime ? "⚠ Declared PDF MIME type conflicts with the file header.\n"
                : "⚠ Declared APK MIME type conflicts with the file header.\n");

        if ("ZIP".equals(type) && apkClaim) {
            out.append(arabic
                    ? "تبدأ حزم APK بتوقيع ZIP أيضًا. لم يُفحص محتوى الحزمة أو توقيع تثبيتها.\n"
                    : "APK files also start with a ZIP header. The package contents and signing certificate were not checked.\n");
        } else if (recognized && !mismatch && !executable && !mimeMismatch && !misleadingName) {
            if (expected != null || pdfMime) {
                out.append(arabic
                        ? "البداية تتوافق مع نوع الملف المُعلن.\n"
                        : "The header matches the declared file type.\n");
            } else {
                out.append(arabic
                        ? "لا يوجد امتداد مدعوم للمقارنة. النتيجة تستند إلى بداية الملف فقط.\n"
                        : "No supported extension to compare. The result describes the file header only.\n");
            }
        }
        out.append(arabic
                ? "\nهذا الفحص المحلي لا يتحقق من سلامة الملف أو خلوه من البرمجيات الضارة."
                : "\nThis local check does not scan for malware or verify file safety.");
        return out.toString();
    }
}
