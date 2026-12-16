package org.telegram.ui.Components;

import android.app.ActivityManager;
import android.content.Context;
import android.net.Uri;
import android.util.AtomicFile;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class NabdhAiEmbeddingModel implements AutoCloseable {
    public static final String RELEASE = "distiluse-base-multilingual-cased-v2@bfe45d0-fp32";
    public static final String REPOSITORY = "https://huggingface.co/sentence-transformers/"
            + "distiluse-base-multilingual-cased-v2/tree/bfe45d0732ca50787611c0fe107ba278c7f3f889";

    public enum Asset {
        ENCODER("model.onnx", 539049415L,
                "698b5efe2a2ec26e6ec492906c0efa168659994e9838a131f88994fb6f637520"),
        VOCAB("vocab.txt", 995526L,
                "fe0fda7c425b48c516fc8f160d594c8022a0808447475c1a7c6d6479763f310c"),
        PROJECTION("model.safetensors", 1575104L,
                "0a21b1ce908e772ebf09f93c20ca09524c32706e9918d9c0169a3f0663b191ed");

        public final String name;
        final long length;
        final String sha;

        Asset(String name, long length, String sha) {
            this.name = name;
            this.length = length;
            this.sha = sha;
        }
    }

    private static final int HIDDEN = 768;
    private final Map<String, Integer> vocabulary = new HashMap<>();
    private final float[] bias = new float[NabdhAiNoteLogic.DIMENSIONS];
    private final float[] weights = new float[NabdhAiNoteLogic.DIMENSIONS * HIDDEN];
    private final OrtEnvironment environment;
    private final OrtSession model;

    private static File file(Context context, Asset asset) {
        return new File(new File(context.getNoBackupFilesDir(), "nabdh_distiluse_bfe45d0_fp32"), asset.name);
    }

    public static boolean installed(Context context) {
        for (Asset asset : Asset.values()) {
            if (file(context, asset).length() != asset.length) return false;
        }
        return true;
    }

    public static synchronized void install(Context context, Uri uri, Asset asset) throws Exception {
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("Document required");
        AtomicFile target = new AtomicFile(file(context, asset));
        FileOutputStream writer = target.startWrite();
        boolean complete = false;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null || !asset.sha.equals(hash(input, writer, asset.length))) {
                throw new IOException("Asset checksum mismatch");
            }
            complete = true;
        } finally {
            if (complete) target.finishWrite(writer);
            else target.failWrite(writer);
        }
    }

    public static synchronized void remove(Context context) throws IOException {
        for (Asset asset : Asset.values()) {
            File file = file(context, asset);
            new AtomicFile(file).delete();
            if (file.exists() || new File(file.getPath() + ".new").exists()
                    || new File(file.getPath() + ".bak").exists()) {
                throw new IOException("Encoder asset could not be removed");
            }
        }
    }

    private static String hash(InputStream input, FileOutputStream output, long size) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] bytes = new byte[65536];
        for (long left = size; left > 0;) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            int read = input.read(bytes, 0, (int) Math.min(left, bytes.length));
            if (read <= 0) throw new IOException("Incomplete model asset");
            digest.update(bytes, 0, read);
            if (output != null) output.write(bytes, 0, read);
            left -= read;
        }
        if (input.read() != -1) throw new IOException("Unexpected asset length");
        StringBuilder hex = new StringBuilder(64);
        for (byte value : digest.digest()) hex.append(String.format(Locale.ROOT, "%02x", value & 255));
        return hex.toString();
    }

    public NabdhAiEmbeddingModel(Context context) throws Exception {
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null || manager.isLowRamDevice()) throw new IOException("Encoder requires more memory");
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(memory);
        if (memory.lowMemory || memory.availMem < 1400L * 1024 * 1024) {
            throw new IOException("Insufficient available memory for encoder");
        }
        for (Asset asset : Asset.values()) {
            try (InputStream input = new AtomicFile(file(context, asset)).openRead()) {
                if (!asset.sha.equals(hash(input, null, asset.length))) {
                    throw new IOException("Unverified encoder asset");
                }
            }
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file(context, Asset.VOCAB)), StandardCharsets.UTF_8))) {
            String token;
            int index = 0;
            while ((token = reader.readLine()) != null) vocabulary.put(token, index++);
        }
        byte[] dense = new byte[(int) Asset.PROJECTION.length];
        try (java.io.DataInputStream input =
                     new java.io.DataInputStream(new FileInputStream(file(context, Asset.PROJECTION)))) {
            input.readFully(dense);
        }
        // Fixed format of the pinned, SHA-256-checked safetensors artifact.
        ByteBuffer table = ByteBuffer.wrap(dense).order(ByteOrder.LITTLE_ENDIAN);
        table.position(Math.toIntExact(8 + table.getLong()));
        for (int i = 0; i < bias.length; i++) bias[i] = table.getFloat();
        for (int i = 0; i < weights.length; i++) weights[i] = table.getFloat();

        environment = OrtEnvironment.getEnvironment();
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);
            options.setInterOpNumThreads(1);
            model = environment.createSession(file(context, Asset.ENCODER).getAbsolutePath(), options);
        }
    }

    public float[] embed(String text, OrtSession.RunOptions options) throws Exception {
        long[] tokens = NabdhAiNoteLogic.wordPieces(text, vocabulary);
        long[] mask = new long[tokens.length];
        java.util.Arrays.fill(mask, 1L);
        float[] pooled = new float[HIDDEN];
        try (OnnxTensor ids = OnnxTensor.createTensor(environment, new long[][]{tokens});
             OnnxTensor attention = OnnxTensor.createTensor(environment, new long[][]{mask})) {
            Map<String, OnnxTensor> inputs = new HashMap<>();
            inputs.put("input_ids", ids);
            inputs.put("attention_mask", attention);
            try (OrtSession.Result inference = model.run(inputs, options)) {
                float[][] steps = ((float[][][]) inference.get(0).getValue())[0];
                if (steps.length != tokens.length) throw new IOException("Unexpected encoder shape");
                for (float[] step : steps) {
                    if (step.length != HIDDEN) throw new IOException("Unexpected hidden dimension");
                    for (int i = 0; i < HIDDEN; i++) pooled[i] += step[i] / steps.length;
                }
            }
        }
        float[] vector = new float[bias.length];
        float squaredNorm = 0;
        for (int i = 0; i < vector.length; i++) {
            float sum = bias[i];
            for (int j = 0; j < HIDDEN; j++) sum += weights[i * HIDDEN + j] * pooled[j];
            vector[i] = (float) Math.tanh(sum);
            squaredNorm += vector[i] * vector[i];
        }
        float norm = (float) Math.sqrt(squaredNorm);
        for (int i = 0; i < vector.length; i++) vector[i] /= norm;
        if (!NabdhAiNoteLogic.validVector(vector)) throw new IOException("Invalid encoder output");
        return vector;
    }

    @Override public void close() throws Exception {
        model.close();
    }
}
