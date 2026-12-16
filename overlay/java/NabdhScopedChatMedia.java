package org.telegram.ui.Components;

import android.content.ContentResolver;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.webkit.MimeTypeMap;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Imports one selected URI into app cache for Telegram's path-based media editor. */
public final class NabdhScopedChatMedia {
    private static final DispatchQueue importQueue = new DispatchQueue("nabdhChatMediaImport");

    private NabdhScopedChatMedia() { }

    public static void load(Uri uri, long maxBytes, boolean photos, boolean videos,
                            CancellationSignal cancellation, Utilities.Callback<MediaController.PhotoEntry> callback) {
        importQueue.postRunnable(() -> {
            MediaController.PhotoEntry entry = read(uri, maxBytes, photos, videos, cancellation);
            AndroidUtilities.runOnUIThread(() -> callback.run(entry));
        });
    }

    private static MediaController.PhotoEntry read(Uri uri, long maxBytes, boolean photos, boolean videos,
                                                  CancellationSignal cancellation) {
        File staged = null;
        boolean ready = false;
        ContentResolver resolver = ApplicationLoader.applicationContext.getContentResolver();
        try {
            cancellation.throwIfCanceled();
            if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()) || AndroidUtilities.isInternalUri(uri)) {
                return null;
            }
            String mime = resolver.getType(uri);
            boolean video = mime != null && mime.startsWith("video/");
            boolean photo = mime != null && mime.startsWith("image/");
            if (!(video && videos || photo && photos)) {
                return null;
            }
            MediaController.PhotoEntry entry;
            try (AssetFileDescriptor source = resolver.openAssetFileDescriptor(uri, "r", cancellation)) {
                if (source == null || source.getLength() > maxBytes
                        || AndroidUtilities.isInternalUri(source.getParcelFileDescriptor().getFd())) {
                    return null;
                }
                String extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                staged = File.createTempFile("nabdh-attachment-", extension == null ? ".tmp" : "." + extension,
                        ApplicationLoader.applicationContext.getCacheDir());
                long size = 0;
                try (InputStream input = source.createInputStream(); FileOutputStream output = new FileOutputStream(staged)) {
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        cancellation.throwIfCanceled();
                        if (count > maxBytes - size) {
                            return null;
                        }
                        output.write(buffer, 0, count);
                        size += count;
                    }
                }
                cancellation.throwIfCanceled();
                if (size == 0) {
                    return null;
                }
                entry = new MediaController.PhotoEntry(
                        0, 0, 0, staged.getAbsolutePath(), 0, video, 0, 0, size);
                if (!video) {
                    entry.setOrientation(AndroidUtilities.getImageOrientation(entry.path));
                }
            }
            ready = true;
            return entry;
        } catch (IOException | RuntimeException ignored) {
            return null;
        } finally {
            if (!ready && staged != null) {
                staged.delete();
            }
        }
    }

    public static void discard(MediaController.PhotoEntry entry) {
        if (entry != null) {
            new File(entry.path).delete();
        }
    }
}
