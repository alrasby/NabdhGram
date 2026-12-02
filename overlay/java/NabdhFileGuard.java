package org.telegram.ui.Components;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Arrays;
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

    private static boolean extensionMismatch(String lower, String type) {
        return (lower.endsWith(".pdf") && !"PDF".equals(type))
                || (lower.endsWith(".png") && !"PNG".equals(type))
                || ((lower.endsWith(".jpg") || lower.endsWith(".jpeg")) && !"JPEG".equals(type))
                || (lower.endsWith(".gif") && !"GIF".equals(type))
                || (lower.endsWith(".zip") && !"ZIP".equals(type))
                || (lower.endsWith(".apk") && !"ZIP".equals(type));
    }

    static boolean shouldWarn(String name, String mime, byte[] header) {
        String type = signature(header);
        if ("UNKNOWN".equals(type)) return false;
        String lower = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        return isExecutable(type) || extensionMismatch(lower, type)
                || ("application/pdf".equalsIgnoreCase(mime) && !"PDF".equals(type));
    }

    /** Returns a warning only for identified inconsistencies in a local regular file. */
    public static String warningBeforeOpen(File file, String name, String mime, boolean arabic) {
        if (file == null || !file.isFile()) return null;
        byte[] header = new byte[16];
        try (FileInputStream input = new FileInputStream(file)) {
            int size = 0;
            while (size < header.length) {
                int read = input.read(header, size, header.length - size);
                if (read <= 0) break;
                size += read;
            }
            byte[] prefix = Arrays.copyOf(header, size);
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

    private static boolean isAndroidArchive(File file) {
        if (file.length() > MAX_ARCHIVE_BYTES) return false;
        try (ZipFile archive = new ZipFile(file)) {
            ZipEntry entry = archive.getEntry("AndroidManifest.xml");
            if (entry == null || entry.isDirectory() || entry.getSize() < 8) return false;
            try (java.io.InputStream manifest = archive.getInputStream(entry)) {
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
        StringBuilder out = new StringBuilder(arabic
                ? "تحليل محلي لأول بايتات الملف فقط. لا يتحقق من سلامة الملف أو خلوه من البرمجيات الضارة.\n"
                : "Offline header check only. This does not verify the file is safe or malware-free.\n");
        out.append(arabic ? "توقيع البداية: " : "Header signature: ").append(type).append('\n');
        boolean mismatch = extensionMismatch(lower, type);
        boolean executable = isExecutable(type);
        boolean mimeMismatch = "application/pdf".equalsIgnoreCase(mime) && !"PDF".equals(type);
        if (mismatch) out.append(arabic
                ? "⚠ نوع الملف لا يطابق الامتداد الظاهر؛ تحقق قبل فتحه.\n"
                : "⚠ File header does not match its displayed extension; verify before opening.\n");
        if (executable) out.append(arabic
                ? "⚠ وُجد توقيع ملف تنفيذي. لا تشغّله من مصدر غير موثوق.\n"
                : "⚠ Executable header detected. Never run untrusted executables.\n");
        if ("ZIP".equals(type) && (lower.endsWith(".pdf") || lower.endsWith(".png")
                || lower.endsWith(".jpg") || lower.endsWith(".jpeg"))) {
            out.append(arabic
                    ? "⚠ قد تكون حزمة ZIP أو APK متنكرة بمظهر مستند أو صورة.\n"
                    : "⚠ This could be a ZIP/APK package disguised as a document or image.\n");
        }
        if (mimeMismatch) {
            out.append(arabic
                    ? "⚠ نوع MIME المُعلن PDF لا يطابق توقيع البداية.\n"
                    : "⚠ Declared PDF MIME type conflicts with file signature.\n");
        }
        if (!mismatch && !executable && !mimeMismatch) {
            out.append(arabic
                    ? "لم يظهر تعارض معروف في هذا الفحص المحدود؛ هذا ليس إثبات أمان.\n"
                    : "No known mismatch found by this limited check; NOT a safety certification.\n");
        }
        if ("UNKNOWN".equals(type)) out.append(arabic
                ? "توقيع غير معروف؛ يجب التحقق يدويًا.\n"
                : "Unrecognized signature; review manually.\n");
        return out.toString().trim();
    }
}
