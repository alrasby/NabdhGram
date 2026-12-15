package org.telegram.ui.Components;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;
import org.telegram.messenger.UserConfig;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

public final class NabdhAiNoteIndex {
    private NabdhAiNoteIndex() {}

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("nabdh_encrypted_note_vectors", Context.MODE_PRIVATE);
    }

    private static String key(int account, long owner) {
        return "index_" + account + "_" + owner;
    }

    public static void clear(Context context, int account, long owner) {
        if (account >= 0 && owner != 0) preferences(context).edit().remove(key(account, owner)).apply();
    }

    private static String snapshot(List<NabdhWorkspace.Note> notes) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (NabdhWorkspace.Note note : notes) {
            byte[] text = note.text.getBytes(StandardCharsets.UTF_8);
            digest.update(note.id.getBytes(StandardCharsets.UTF_8));
            digest.update(ByteBuffer.allocate(4).putInt(text.length).array());
            digest.update(text);
        }
        return Base64.encodeToString(digest.digest(), Base64.NO_WRAP);
    }

    static boolean same(List<NabdhWorkspace.Note> a, List<NabdhWorkspace.Note> b) throws Exception {
        return snapshot(a).equals(snapshot(b));
    }

    public static void save(Context context, int account, long owner,
                            List<NabdhWorkspace.Note> notes, float[] vectors) throws Exception {
        if (account < 0 || owner == 0 || UserConfig.getInstance(account).getClientUserId() != owner
                || notes.isEmpty() || vectors == null
                || vectors.length != notes.size() * NabdhAiNoteLogic.DIMENSIONS
                || !same(notes, NabdhWorkspace.personal(context, account, owner))) {
            throw new IllegalStateException("Invalid or stale index");
        }
        ByteBuffer bytes = ByteBuffer.allocate(vectors.length * Float.BYTES);
        for (float value : vectors) bytes.putFloat(value);
        JSONObject document = new JSONObject()
                .put("profile", key(account, owner))
                .put("model", NabdhAiEmbeddingModel.RELEASE)
                .put("snapshot", snapshot(notes))
                .put("vectors", Base64.encodeToString(bytes.array(), Base64.NO_WRAP));
        if (!preferences(context).edit().putString(key(account, owner),
                NabdhWorkspace.encryptAiIndex(document.toString())).commit()) {
            throw new java.io.IOException("Index save failed");
        }
    }

    public static float[] load(Context context, int account, long owner,
                               List<NabdhWorkspace.Note> notes) throws Exception {
        if (account < 0 || owner == 0 || UserConfig.getInstance(account).getClientUserId() != owner
                || notes.isEmpty()) return null;
        String envelope = preferences(context).getString(key(account, owner), null);
        if (envelope == null) return null;
        JSONObject index = new JSONObject(NabdhWorkspace.decryptAiIndex(envelope));
        if (!key(account, owner).equals(index.optString("profile"))
                || !NabdhAiEmbeddingModel.RELEASE.equals(index.optString("model"))
                || !snapshot(notes).equals(index.optString("snapshot"))) return null;
        ByteBuffer bytes = ByteBuffer.wrap(Base64.decode(index.getString("vectors"), Base64.NO_WRAP));
        if (bytes.remaining() != notes.size() * NabdhAiNoteLogic.DIMENSIONS * Float.BYTES) return null;
        float[] values = new float[bytes.remaining() / Float.BYTES];
        bytes.asFloatBuffer().get(values);
        return values;
    }
}
