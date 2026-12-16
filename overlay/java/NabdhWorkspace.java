package org.telegram.ui.Components;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.NabdhStrings;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Explicitly user-saved, local-only encrypted notes and tasks.
 *
 * AndroidKeyStore AES-256-GCM. NO fallback to plaintext, no network, no
 * background message scanning, no fake Telegram synchronization. User must
 * choose to save. Not valid for secret-chat auto-capture; those chats are
 * excluded at the composer entrypoint. Keystore errors never silently wipe.
 */
public final class NabdhWorkspace {
    private static final String PERSONAL = "independent-personal-v1";
    private static final String FILE = "nabdh_workspace_encrypted_v1";
    private static final String DATA = "entries";
    private static final String ALIAS = "nabdhgram.workspace.v1.aesgcm";
    private static final int LIMIT = 40;
    static final int MAX_ENTRY = 1600;
    private static final int IV_LENGTH = 12;
    private static final int MAX_CHECKLIST = 20;
    private record ChecklistLine(String title, boolean done) {}

    public static final class Note {
        public final String text;
        public final String source;
        public final long createdAt;
        final String id;
        final int account;
        final long ownerId;
        final long dialogId;
        final int messageId;
        final boolean task;
        final boolean done;
        final long deadline;
        final List<ChecklistLine> checklist = new ArrayList<>();

        Note(JSONObject entry) {
            text = entry.optString("text");
            source = entry.optString("source");
            createdAt = entry.optLong("created");
            id = entry.optString("id");
            account = entry.optInt("account", -1);
            ownerId = entry.optLong("owner");
            dialogId = entry.optLong("dialog");
            messageId = entry.optInt("message");
            task = entry.optBoolean("task");
            done = entry.optBoolean("done");
            deadline = entry.optLong("deadline");
            JSONArray saved = entry.optJSONArray("checklist");
            if (saved != null) {
                for (int i = 0; i < Math.min(saved.length(), MAX_CHECKLIST); i++) {
                    JSONObject item = saved.optJSONObject(i);
                    if (item != null && !item.optString("title").isEmpty()) {
                        checklist.add(new ChecklistLine(item.optString("title"), item.optBoolean("done")));
                    }
                }
            }
        }
    }

    private NabdhWorkspace() { }

    private static SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) {
            java.security.Key existing = store.getKey(ALIAS, null);
            if (!(existing instanceof SecretKey)) {
                throw new java.security.GeneralSecurityException("Workspace key is not a secret key");
            }
            return (SecretKey) existing;
        }
        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }

    private static String encode(String plaintext) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = cipher.getIV();
        if (iv == null || iv.length != IV_LENGTH) {
            throw new java.security.GeneralSecurityException("Unexpected AES-GCM IV");
        }
        byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(iv, Base64.NO_WRAP) + "."
                + Base64.encodeToString(encrypted, Base64.NO_WRAP);
    }

    private static String decode(String stored) throws Exception {
        int dot = stored.indexOf('.');
        if (dot < 0) throw new java.security.GeneralSecurityException("Encrypted workspace envelope missing");
        byte[] iv = Base64.decode(stored.substring(0, dot), Base64.NO_WRAP);
        byte[] ciphertext = Base64.decode(stored.substring(dot + 1), Base64.NO_WRAP);
        if (iv.length != IV_LENGTH || ciphertext.length < 16) {
            throw new java.security.GeneralSecurityException("Encrypted workspace data malformed");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    }

    public static synchronized String sealLocalRecord(String text) throws Exception {
        return encode(text);
    }

    public static synchronized String openLocalRecord(String envelope) throws Exception {
        return decode(envelope);
    }

    private static JSONArray readJson(Context context) throws Exception {
        SharedPreferences prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        String stored = prefs.getString(DATA, null);
        if (stored == null) return new JSONArray();
        return new JSONArray(decode(stored));
    }

    private static void write(Context context, JSONArray notes) throws Exception {
        String envelope = encode(notes.toString());
        boolean saved = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .edit().putString(DATA, envelope).commit();
        if (!saved) throw new java.io.IOException("Workspace persistence failed");
    }

    public static int save(Context context, CharSequence text, String source) throws Exception {
        return save(context, text, source, -1, 0, 0, 0, false);
    }

    static synchronized int save(Context context, CharSequence text, String source,
                                 int account, long ownerId, long dialogId, int messageId, boolean task)
            throws Exception {
        String value = NabdhV1Engine.bounded(text);
        if (value.isEmpty()) throw new IllegalArgumentException("Empty note");
        if (value.length() > MAX_ENTRY) value = value.substring(0, MAX_ENTRY);
        JSONArray old = readJson(context);
        JSONArray next = new JSONArray();
        JSONObject fresh = new JSONObject();
        fresh.put("text", value);
        fresh.put("source", source == null ? "manual" : source);
        fresh.put("created", System.currentTimeMillis());
        fresh.put("id", UUID.randomUUID().toString());
        if (account >= 0) {
            fresh.put("account", account);
            fresh.put("owner", ownerId);
            fresh.put("dialog", dialogId);
            fresh.put("message", messageId);
            fresh.put("task", task);
        }
        next.put(fresh);
        for (int i = 0; i < old.length() && i < LIMIT - 1; i++) {
            JSONObject entry = old.optJSONObject(i);
            if (entry != null) next.put(entry);
        }
        if (account >= 0 && PERSONAL.equals(source)) NabdhAiNoteIndex.clear(context, account, ownerId);
        for (int i = LIMIT - 1; i < old.length(); i++) {
            JSONObject evicted = old.optJSONObject(i);
            if (evicted != null && PERSONAL.equals(evicted.optString("source"))) {
                NabdhAiNoteIndex.clear(context, evicted.optInt("account", -1), evicted.optLong("owner"));
            }
        }
        write(context, next);
        return next.length();
    }

    public static synchronized void savePersonal(Context context, String text, int account, long owner,
                                                 boolean task) throws Exception {
        if (account < 0 || owner == 0) throw new IllegalArgumentException("Signed-in account required");
        save(context, text, PERSONAL, account, owner, 0, 0, task);
    }

    static boolean isPersonal(Note note, int account, long owner) {
        return account >= 0 && owner != 0 && note.account == account && note.ownerId == owner
                && note.dialogId == 0 && note.messageId == 0 && PERSONAL.equals(note.source)
                && !note.id.isEmpty();
    }

    public static List<Note> personal(Context context, int account, long owner) throws Exception {
        List<Note> result = new ArrayList<>();
        for (Note note : list(context)) {
            if (isPersonal(note, account, owner)) result.add(note);
        }
        return result;
    }

    public static void openPersonal(BaseFragment fragment, String id) throws Exception {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        for (Note note : personal(context, fragment.getCurrentAccount(), fragment.getUserConfig().getClientUserId())) {
            if (id.equals(note.id)) {
                showNote(context, NabdhMessageTools.isArabic(), fragment, note);
                break;
            }
        }
    }

    public static synchronized void editPersonal(Context context, Note note, String text, int account, long owner)
            throws Exception {
        if (!isPersonal(note, account, owner) || text.trim().isEmpty() || text.length() > MAX_ENTRY) {
            throw new IllegalArgumentException("Invalid personal note");
        }
        JSONArray entries = readJson(context);
        JSONObject entry = entries.getJSONObject(indexOf(entries, note));
        NabdhAiNoteIndex.clear(context, account, owner);
        entry.put("text", text.trim());
        write(context, entries);
    }

    // Store derived local vectors under the same authenticated workspace key.
    static String encryptAiIndex(String data) throws Exception { return encode(data); }
    static String decryptAiIndex(String envelope) throws Exception { return decode(envelope); }

    public static List<Note> list(Context context) throws Exception {
        JSONArray notes = readJson(context);
        List<Note> out = new ArrayList<>();
        for (int i = 0; i < Math.min(notes.length(), LIMIT); i++) {
            JSONObject entry = notes.optJSONObject(i);
            if (entry != null) {
                out.add(new Note(entry));
            }
        }
        return out;
    }

    private static int indexOf(JSONArray entries, Note note) throws Exception {
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            boolean matches = note.id.isEmpty()
                    ? entry.optString("id").isEmpty() && entry.optLong("created") == note.createdAt
                        && note.text.equals(entry.optString("text")) && note.source.equals(entry.optString("source"))
                    : note.id.equals(entry.optString("id"));
            if (matches) return i;
        }
        throw new IllegalStateException("Workspace entry is no longer available");
    }

    private static synchronized void update(Context context, Note note, boolean delete)
            throws Exception {
        JSONArray entries = readJson(context);
        int index = indexOf(entries, note);
        JSONObject entry = entries.getJSONObject(index);
        if (delete) {
            if (isPersonal(note, note.account, note.ownerId)) {
                NabdhAiNoteIndex.clear(context, note.account, note.ownerId);
            }
            entries.remove(index);
        } else entry.put("done", !entry.optBoolean("done"));
        write(context, entries);
    }

    private static synchronized void updatePlan(Context context, Note note, long deadline, String[] lines)
            throws Exception {
        JSONArray entries = readJson(context);
        JSONObject entry = entries.getJSONObject(indexOf(entries, note));
        Note current = new Note(entry);
        JSONArray items = new JSONArray();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || !seen.add(line)) continue;
            if (items.length() >= MAX_CHECKLIST) throw new IllegalArgumentException("Checklist limit");
            boolean done = current.checklist.stream().anyMatch(item -> item.title().equals(line) && item.done());
            items.put(new JSONObject().put("title", line).put("done", done));
        }
        entry.put("deadline", deadline).put("checklist", items);
        write(context, entries);
    }

    private static synchronized Note toggleChecklist(Context context, Note note, String title) throws Exception {
        JSONArray entries = readJson(context);
        JSONObject entry = entries.getJSONObject(indexOf(entries, note));
        JSONArray items = entry.optJSONArray("checklist");
        if (items == null) throw new IllegalStateException("Checklist is no longer available");
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            if (title.equals(item.optString("title"))) {
                item.put("done", !item.optBoolean("done"));
                write(context, entries);
                return new Note(entry);
            }
        }
        throw new IllegalStateException("Checklist item is no longer available");
    }

    private static void editPlan(Context context, boolean ar, BaseFragment fragment, Note note) {
        if (!visible(fragment, note)) return;
        android.widget.LinearLayout layout = new android.widget.LinearLayout(context);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(24), 0, AndroidUtilities.dp(24), 0);
        layout.setLayoutDirection(LocaleController.isRTL
                ? android.view.View.LAYOUT_DIRECTION_RTL : android.view.View.LAYOUT_DIRECTION_LTR);
        EditTextBoldCursor input = new EditTextBoldCursor(context);
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        input.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        input.setHint(NabdhStrings.get(context, R.string.NabdhWorkspaceChecklistHint));
        input.setMaxLines(8);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(MAX_ENTRY)});
        List<String> lines = new ArrayList<>();
        for (ChecklistLine item : note.checklist) lines.add(item.title());
        input.setText(android.text.TextUtils.join("\n", lines));
        layout.addView(input, new android.widget.LinearLayout.LayoutParams(-1, -2));
        long[] deadline = {note.deadline};
        android.widget.Button date = new android.widget.Button(context);
        date.setText(deadlineLabel(context, deadline[0]));
        date.setOnClickListener(v -> {
            java.util.Calendar day = java.util.Calendar.getInstance();
            if (deadline[0] != 0) day.setTimeInMillis(deadline[0]);
            new android.app.DatePickerDialog(context, (picker, year, month, value) -> {
                day.set(year, month, value, 12, 0, 0);
                day.set(java.util.Calendar.MILLISECOND, 0);
                deadline[0] = day.getTimeInMillis();
                date.setText(deadlineLabel(context, deadline[0]));
            }, day.get(java.util.Calendar.YEAR), day.get(java.util.Calendar.MONTH),
                    day.get(java.util.Calendar.DAY_OF_MONTH)).show();
        });
        layout.addView(date);
        android.widget.Button clearDate = new android.widget.Button(context);
        clearDate.setText(NabdhStrings.get(context, R.string.NabdhWorkspaceClearDeadline));
        clearDate.setOnClickListener(v -> {
            deadline[0] = 0L;
            date.setText(deadlineLabel(context, 0L));
        });
        layout.addView(clearDate);
        AlertDialog editor = new AlertDialog.Builder(context)
                .setTitle(NabdhStrings.get(context, R.string.NabdhWorkspaceEditPlan))
                .setView(layout)
                .setNegativeButton(NabdhStrings.get(context, R.string.NabdhV1Cancel), null)
                .setPositiveButton(NabdhStrings.get(context, R.string.NabdhV1SaveItem), null).create();
        editor.show();
        editor.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!visible(fragment, note)) return;
            try {
                updatePlan(context, note, deadline[0], input.getText().toString().split("\r?\n"));
                editor.dismiss();
                AndroidUtilities.runOnUIThread(() -> show(context, ar, fragment));
            } catch (IllegalArgumentException limit) {
                input.setError(NabdhStrings.format(context, R.string.NabdhWorkspaceChecklistLimit, MAX_CHECKLIST));
            } catch (Exception failure) {
                editor.dismiss();
                error(context, ar);
            }
        });
    }

    private static String deadlineLabel(Context context, long deadline) {
        return deadline == 0 ? NabdhStrings.get(context, R.string.NabdhWorkspaceChooseDeadline)
                : NabdhStrings.format(context, R.string.NabdhWorkspaceDeadline,
                        java.text.DateFormat.getDateInstance().format(new java.util.Date(deadline)));
    }

    private static String label(boolean ar, String arText, String enText) {
        return ar ? arText : enText;
    }

    private static void error(Context context, boolean ar) {
        new org.telegram.ui.ActionBar.AlertDialog.Builder(context)
                .setTitle(label(ar, "تعذر فتح المساحة المحلية", "Local workspace unavailable"))
                .setMessage(label(ar,
                        "تعذر فك تشفير الملاحظات أو حفظها بأمان. لم تُحذف البيانات أو تُرسل.",
                        "Encrypted notes could not be opened or saved. No data was cleared or uploaded."))
                .setPositiveButton(label(ar, "موافق", "OK"), null).show();
    }

    public static boolean saveWithFeedback(Context context, CharSequence text, boolean ar) {
        try {
            int n = save(context, text, "manual-draft");
            new org.telegram.ui.ActionBar.AlertDialog.Builder(context)
                    .setTitle(label(ar, "حُفظت الملاحظة محليًا", "Note saved locally"))
                    .setMessage(label(ar, "الملاحظات مشفرة على هذا الجهاز. العدد: ",
                            "Encrypted on this device. Notes: ") + n)
                    .setPositiveButton(label(ar, "موافق", "OK"), null).show();
            return true;
        } catch (Exception error) {
            error(context, ar);
            return false;
        }
    }

    public static void show(Context context, boolean ar) {
        show(context, ar, null);
    }

    public static void show(Context context, boolean ar, BaseFragment fragment) {
        final List<Note> notes = new ArrayList<>();
        try {
            for (Note note : list(context)) {
                if (visible(fragment, note)) {
                    notes.add(note);
                }
            }
        } catch (Exception e) {
            error(context, ar);
            return;
        }
        if (notes.isEmpty()) {
            new org.telegram.ui.ActionBar.AlertDialog.Builder(context)
                .setTitle(label(ar, "مساحة الرسائل", "Message Workspace"))
                .setMessage(label(ar, "لا توجد ملاحظات محفوظة محليًا.",
                        "No locally saved notes yet."))
                .setPositiveButton(NabdhStrings.get(context, R.string.NabdhV1Close), null).show();
            return;
        }
        String[] titles = new String[notes.size()];
        for (int i = 0; i < notes.size(); i++) {
            String v = notes.get(i).text.replace('\n', ' ').trim();
            Note note = notes.get(i);
            titles[i] = (note.task ? (note.done ? "✓ " : "□ ") : "")
                    + (v.length() > 65 ? v.substring(0, 65) + "…" : v);
        }
        new org.telegram.ui.ActionBar.AlertDialog.Builder(context)
            .setTitle(label(ar, "ملاحظات محلية مشفرة", "Encrypted local notes"))
            .setItems(titles, (dialog, selected) -> {
                Note note = notes.get(selected);
                showNote(context, ar, fragment, note);
            })
            .setNegativeButton(NabdhStrings.get(context, R.string.NabdhV1Close), null)
            .show();
    }

    private static boolean visible(BaseFragment fragment, Note note) {
        if (PERSONAL.equals(note.source)) {
            return fragment != null && isPersonal(note, fragment.getCurrentAccount(),
                    fragment.getUserConfig().getClientUserId());
        }
        return note.account < 0 || (fragment != null && note.ownerId != 0
                && note.account == fragment.getCurrentAccount()
                && note.ownerId == fragment.getUserConfig().getClientUserId()
                && NabdhMessageTools.canAccess(fragment, note.dialogId));
    }

    private static void showNote(Context context, boolean ar, BaseFragment fragment, Note note) {
        if (!visible(fragment, note)) return;
        List<String> titles = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (fragment != null && note.messageId > 0) {
            titles.add(NabdhStrings.get(context, R.string.NabdhV1ReturnToMessage));
            actions.add(() -> NabdhMessageTools.openMessage(fragment, note.dialogId, note.messageId));
        }
        if (note.task) {
            titles.add(note.done ? NabdhStrings.get(context, R.string.NabdhV1ReopenTask)
                    : NabdhStrings.get(context, R.string.NabdhV1CompleteTask));
            actions.add(() -> {
                try {
                    update(context, note, false);
                    show(context, ar, fragment);
                } catch (Exception error) {
                    error(context, ar);
                }
            });
        }
        for (ChecklistLine item : note.checklist) {
            titles.add((item.done() ? "✓ " : "□ ") + item.title());
            actions.add(() -> {
                try {
                    Note updated = toggleChecklist(context, note, item.title());
                    AndroidUtilities.runOnUIThread(() -> showNote(context, ar, fragment, updated));
                } catch (Exception failure) {
                    error(context, ar);
                }
            });
        }
        titles.add(NabdhStrings.get(context, R.string.NabdhWorkspaceEditPlan));
        actions.add(() -> AndroidUtilities.runOnUIThread(() -> editPlan(context, ar, fragment, note)));
        titles.add(NabdhStrings.get(context, R.string.NabdhV1CopyItem));
        actions.add(() -> {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("Nabdh local note", note.text));
        });
        titles.add(NabdhStrings.get(context, R.string.NabdhV1DeleteItem));
        actions.add(() -> new AlertDialog.Builder(context)
                .setTitle(NabdhStrings.get(context, R.string.NabdhV1ConfirmDeleteItem))
                .setNegativeButton(NabdhStrings.get(context, R.string.NabdhV1Cancel), null)
                .setPositiveButton(NabdhStrings.get(context, R.string.NabdhV1DeleteItem), (dialog, which) -> {
                    try {
                        update(context, note, true);
                    } catch (Exception error) {
                        error(context, ar);
                    }
                }).show());
        new AlertDialog.Builder(context)
                .setTitle(note.task ? NabdhStrings.get(context, R.string.NabdhV1SavedTaskTitle) : NabdhStrings.get(context, R.string.NabdhV1SavedNoteTitle))
                .setMessage(note.deadline == 0 ? note.text : note.text + "\n\n" + deadlineLabel(context, note.deadline))
                .setItems(titles.toArray(new String[0]), (dialog, which) -> {
                    if (visible(fragment, note)) actions.get(which).run();
                })
                .setNegativeButton(NabdhStrings.get(context, R.string.NabdhV1Close), null)
                .show();
    }

}
