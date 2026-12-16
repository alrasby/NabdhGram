package org.telegram.messenger;

import java.util.List;

import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;

/** Builds display text without modifying entities on the original message or translation. */
final class NabdhBilingualMessage {
    private NabdhBilingualMessage() {}

    static TLRPC.TL_textWithEntities combine(String original, List<TLRPC.MessageEntity> originalEntities,
                                             TLRPC.TL_textWithEntities translation) {
        String prefix = original + "\n\n";
        TLRPC.TL_textWithEntities result = new TLRPC.TL_textWithEntities();
        result.text = prefix + translation.text;
        appendEntities(result.entities, originalEntities, original.length(), 0);
        appendEntities(result.entities, translation.entities, translation.text.length(), prefix.length());
        return result;
    }

    private static void appendEntities(List<TLRPC.MessageEntity> output, List<TLRPC.MessageEntity> source,
                                       int textLength, int shift) {
        if (source == null) return;
        for (TLRPC.MessageEntity entity : source) {
            if (entity == null || entity.offset < 0 || entity.length <= 0
                    || entity.length > textLength - entity.offset) continue;
            // Telegram's serializer preserves the extra fields of each entity subtype.
            SerializedData encoded = new SerializedData();
            entity.serializeToStream(encoded);
            SerializedData input = new SerializedData(encoded.toByteArray());
            TLRPC.MessageEntity copy = TLRPC.MessageEntity.TLdeserialize(input, input.readInt32(false), false);
            if (copy != null) {
                copy.offset += shift;
                output.add(copy);
            }
        }
    }
}
