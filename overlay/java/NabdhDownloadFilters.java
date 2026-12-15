package org.telegram.ui.Components;

import android.content.Context;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NabdhSearchText;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.NabdhStrings;

import java.util.HashSet;
import java.util.Locale;

final class NabdhDownloadFilters {
    static final int ALL = 0, DOCUMENTS = 1, VIDEO = 2, AUDIO = 3, IMAGES = 4, UNIQUE = 5;

    private NabdhDownloadFilters() {}

    static CharSequence[] labels(Context context) {
        return new CharSequence[]{
                NabdhStrings.get(context, R.string.NabdhDownloadsAll),
                NabdhStrings.get(context, R.string.NabdhDownloadsDocuments),
                NabdhStrings.get(context, R.string.NabdhDownloadsVideo),
                NabdhStrings.get(context, R.string.NabdhDownloadsAudio),
                NabdhStrings.get(context, R.string.NabdhDownloadsImages),
                NabdhStrings.get(context, R.string.NabdhDownloadsUnique),
                NabdhStrings.get(context, R.string.NabdhDownloadsStorage)
        };
    }

    static boolean matches(MessageObject item, String query, int category, HashSet<String> seen) {
        TLRPC.Document document = item.getDocument();
        if (document == null) return false;
        String mime = document.mime_type == null ? "" : document.mime_type.toLowerCase(Locale.ROOT);
        if (!query.trim().isEmpty() && !NabdhSearchText.contains(FileLoader.getDocumentFileName(document), query)
                && !NabdhSearchText.contains(mime, query)) return false;
        return switch (category) {
            case DOCUMENTS -> !mime.startsWith("video/") && !mime.startsWith("audio/") && !mime.startsWith("image/");
            case VIDEO -> mime.startsWith("video/") || item.isVideo();
            case AUDIO -> mime.startsWith("audio/") || item.isMusic();
            case IMAGES -> mime.startsWith("image/");
            case UNIQUE -> seen.add(document.dc_id + ":" + document.id);
            default -> true;
        };
    }
}
