package org.telegram.messenger;

import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class NabdhImportedFont {
    public static final int PICK_REQUEST = 6307;
    private static final int MAX_BYTES = 16 * 1024 * 1024;
    private static volatile int revision;
    private static Typeface cached;

    private NabdhImportedFont() {}

    public static int revision() {
        return revision;
    }

    public static synchronized Typeface get(Context context) {
        if (cached != null) return cached;
        File font = file(context);
        if (font.isFile()) {
            try {
                cached = load(font);
            } catch (RuntimeException ignored) {
                // Fall back to the built-in typeface if the private font cannot be read.
            }
        }
        return cached;
    }

    public static Typeface install(Context context, Uri uri) throws IOException {
        if (!"content".equals(uri.getScheme())) throw new IOException("Invalid font URI");
        File temp = File.createTempFile("nabdh-font-", ".tmp", context.getFilesDir());
        try {
            InputStream stream = context.getContentResolver().openInputStream(uri);
            if (stream == null) throw new IOException("Font unavailable");
            try (DataInputStream input = new DataInputStream(stream);
                 DataOutputStream output = new DataOutputStream(new FileOutputStream(temp))) {
                copyFont(input, output);
            }
            Typeface font = load(temp);
            if (font == null) throw new IOException("Invalid font");
            synchronized (NabdhImportedFont.class) {
                if (!temp.renameTo(file(context))) throw new IOException("Could not save font");
                cached = font;
                revision++;
            }
            return font;
        } finally {
            temp.delete();
        }
    }

    private static void copyFont(DataInputStream input, DataOutputStream output) throws IOException {
        int magic = input.readInt();
        if (magic != 0x00010000 && magic != 0x4f54544f) {
            throw new IOException("Expected TrueType or OpenType");
        }
        output.writeInt(magic);
        byte[] buffer = new byte[8192];
        int total = Integer.BYTES;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > MAX_BYTES) throw new IOException("Font too large");
            output.write(buffer, 0, count);
        }
    }

    private static File file(Context context) {
        return new File(context.getFilesDir(), "nabdh-imported-font");
    }

    private static Typeface load(File file) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return new Typeface.Builder(file).build();
        }
        return Typeface.createFromFile(file);
    }
}
