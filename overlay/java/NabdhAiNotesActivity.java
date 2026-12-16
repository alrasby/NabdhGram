package org.telegram.ui.Components;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.text.InputFilter;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DispatchQueuePoolBackground;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.NabdhAiActivity;
import org.telegram.ui.NabdhAiCoreService;
import org.telegram.ui.NabdhStrings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class NabdhAiNotesActivity extends BaseFragment {
    private interface Result { void accept(Bundle response); }

    private static final int MODEL_PICKER = 6700;
    private static final long REQUEST_TIMEOUT = 180_000;
    private LinearLayout actions;
    private TextView status;
    private Button cancel;
    private Request active;
    private boolean importing;
    private NabdhAiNoteLogic.Language language;

    @Override public View createView(Context context) {
        actionBar.setTitle(text(R.string.NabdhPersonalAi));
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new org.telegram.ui.ActionBar.ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        ScrollView scroll = new ScrollView(context);
        actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.VERTICAL);
        int padding = AndroidUtilities.dp(18);
        actions.setPadding(padding, padding, padding, padding);
        scroll.addView(actions);
        label(text(R.string.NabdhPersonalOnly));
        status = label("");
        button(R.string.NabdhPersonalCreate, () -> edit(null));
        button(R.string.NabdhPersonalBrowse, this::browse);
        button(R.string.NabdhPersonalSearch, () -> searchPrompt(false));
        if (Build.VERSION.SDK_INT >= 26) {
            button(R.string.NabdhPersonalEngine, () -> context.startActivity(new Intent(context, NabdhAiActivity.class)));
            button(R.string.NabdhPersonalLanguage, this::chooseLanguage);
            button(R.string.NabdhPersonalEncoder, this::setupEncoder);
            button(R.string.NabdhPersonalEncoderRemove, this::confirmRemoveEncoder);
            button(R.string.NabdhPersonalBuildIndex, this::buildIndex);
            button(R.string.NabdhPersonalSemantic, () -> searchPrompt(true));
            button(R.string.NabdhPersonalReset, () -> dialog()
                    .setMessage(text(R.string.NabdhPersonalResetExplain))
                    .setNegativeButton(text(R.string.NabdhV1Cancel), null)
                    .setPositiveButton(text(R.string.NabdhPersonalReset), (d, which) -> {
                        cancelRequest();
                        NabdhAiNoteIndex.clear(context, getCurrentAccount(), owner());
                        state(R.string.NabdhPersonalIndexCleared);
                    }).show());
            cancel = button(R.string.NabdhPersonalCancelCompute, this::cancelRequest);
            cancel.setVisibility(View.GONE);
        }
        fragmentView = scroll;
        return fragmentView;
    }

    private String text(int res) { return NabdhStrings.get(getParentActivity(), res); }
    private long owner() { return getUserConfig().getClientUserId(); }
    private AlertDialog.Builder dialog() { return new AlertDialog.Builder(getParentActivity(), getResourceProvider()); }

    private Button button(int resource, Runnable action) {
        Button button = new Button(actions.getContext());
        button.setText(text(resource));
        button.setAllCaps(false);
        NabdhToolUi.styleButton(actions.getContext(), button);
        button.setOnClickListener(view -> action.run());
        actions.addView(button, new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    private TextView label(String message) {
        TextView label = new TextView(actions.getContext());
        label.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
        label.setTextSize(15);
        label.setText(message);
        actions.addView(label, new LinearLayout.LayoutParams(-1, -2));
        return label;
    }

    private void state(int message) {
        if (status != null && getParentActivity() != null) status.setText(message == 0 ? "" : text(message));
    }

    private EditText field(int size) {
        EditText field = new EditText(getParentActivity());
        NabdhToolUi.styleInput(getParentActivity(), field);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(size)});
        return field;
    }

    private void edit(NabdhWorkspace.Note note) {
        editText(note, note == null ? "" : note.text, false);
    }

    private void editText(NabdhWorkspace.Note note, String initial, boolean task) {
        Activity activity = getParentActivity();
        if (activity == null || owner() == 0) return;
        final long owner = owner();
        final int account = getCurrentAccount();
        EditText input = field(NabdhWorkspace.MAX_ENTRY);
        input.setText(initial);
        input.setMinLines(3);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), 0);
        body.addView(input);
        CheckBox provenance = new CheckBox(activity);
        provenance.setText(text(R.string.NabdhPersonalAttest));
        body.addView(provenance);
        AlertDialog editor = dialog()
                .setTitle(text(task ? R.string.NabdhPersonalReviewTask : R.string.NabdhPersonalCreate))
                .setView(body).setNegativeButton(text(R.string.NabdhV1Cancel), null)
                .setPositiveButton(text(R.string.NabdhV1SaveItem), null).create();
        if (showDialog(editor) == null) return;
        editor.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (owner() != owner || account != getCurrentAccount()) {
                editor.dismiss();
                return;
            }
            if (!provenance.isChecked() || input.getText().toString().trim().isEmpty()) {
                provenance.setError(text(R.string.NabdhPersonalAttest));
                return;
            }
            try {
                if (note == null) NabdhWorkspace.savePersonal(activity, input.getText().toString(), account, owner, task);
                else NabdhWorkspace.editPersonal(activity, note, input.getText().toString(), account, owner);
                editor.dismiss();
                state(R.string.NabdhPersonalSaved);
            } catch (Exception failure) {
                state(R.string.NabdhPersonalUnavailable);
            }
        });
    }

    private List<NabdhWorkspace.Note> notes() {
        try {
            return NabdhWorkspace.personal(getParentActivity(), getCurrentAccount(), owner());
        } catch (Exception unavailable) {
            state(R.string.NabdhPersonalUnavailable);
            return Collections.emptyList();
        }
    }

    private void browse() { results(notes(), R.string.NabdhPersonalBrowse); }

    private void results(List<NabdhWorkspace.Note> notes, int title) {
        if (notes.isEmpty()) {
            state(R.string.NabdhPersonalNoResults);
            return;
        }
        CharSequence[] rows = new CharSequence[notes.size()];
        for (int i = 0; i < rows.length; i++) {
            String line = notes.get(i).text.replace('\n', ' ');
            rows[i] = line.length() <= 85 ? line : line.substring(0, 85) + "…";
        }
        showDialog(dialog().setTitle(text(title)).setItems(rows, (d, which) ->
                        AndroidUtilities.runOnUIThread(() -> chooseNote(notes.get(which).id)))
                .setNegativeButton(text(R.string.NabdhV1Close), null).create());
    }

    private void chooseNote(String id) {
        if (getParentActivity() == null || !isLastFragment()) return;
        NabdhWorkspace.Note selected = null;
        for (NabdhWorkspace.Note note : notes()) if (id.equals(note.id)) selected = note;
        if (selected == null) return;
        NabdhWorkspace.Note note = selected;
        List<CharSequence> options = new ArrayList<>();
        options.add(text(R.string.NabdhPersonalOpen));
        options.add(text(R.string.NabdhPersonalEdit));
        if (Build.VERSION.SDK_INT >= 26) {
            options.add(text(R.string.NabdhPersonalSummary));
            options.add(text(R.string.NabdhPersonalDecisions));
            options.add(text(R.string.NabdhPersonalTasks));
            options.add(text(R.string.NabdhPersonalRewrite));
        }
        showDialog(dialog().setTitle(text(R.string.NabdhPersonalBrowse)).setMessage(note.text)
                .setItems(options.toArray(new CharSequence[0]), (d, which) ->
                        AndroidUtilities.runOnUIThread(() -> {
                            if (getParentActivity() == null || !isLastFragment()) return;
                            if (which == 0) {
                                try { NabdhWorkspace.openPersonal(this, id); }
                                catch (Exception e) { state(R.string.NabdhPersonalUnavailable); }
                            } else if (which == 1) edit(note);
                            else analyze(note, NabdhAiNoteLogic.Task.values()[which - 2]);
                        }))
                .setNegativeButton(text(R.string.NabdhV1Close), null).create());
    }

    private String languageName(NabdhAiNoteLogic.Language option) {
        String[] names = {"العربية", "English", "Français", "Español", "Türkçe", "اردو"};
        return names[option.ordinal()];
    }

    private NabdhAiNoteLogic.Language outputLanguage() {
        if (language != null) return language;
        String value = getParentActivity().getSharedPreferences("nabdh_ai_note_ui", Context.MODE_PRIVATE)
                .getString("output_" + owner(), "ENGLISH");
        try { return NabdhAiNoteLogic.Language.valueOf(value); }
        catch (IllegalArgumentException bad) { return NabdhAiNoteLogic.Language.ENGLISH; }
    }

    private void chooseLanguage() {
        NabdhAiNoteLogic.Language[] modes = NabdhAiNoteLogic.Language.values();
        CharSequence[] labels = new CharSequence[modes.length];
        for (int i = 0; i < modes.length; i++) {
            labels[i] = (modes[i] == outputLanguage() ? "✓ " : "") + languageName(modes[i]);
        }
        showDialog(dialog().setTitle(text(R.string.NabdhPersonalLanguage)).setItems(labels, (d, which) -> {
            language = modes[which];
            Activity activity = getParentActivity();
            if (activity != null) activity.getSharedPreferences("nabdh_ai_note_ui", Context.MODE_PRIVATE)
                    .edit().putString("output_" + owner(), language.name()).apply();
        }).setNegativeButton(text(R.string.NabdhV1Cancel), null).create());
    }

    private void analyze(NabdhWorkspace.Note note, NabdhAiNoteLogic.Task task) {
        if (!NabdhWorkspace.isPersonal(note, getCurrentAccount(), owner())) return;
        Bundle payload = new Bundle();
        payload.putString(NabdhAiCoreService.TEXT, note.text);
        payload.putString(NabdhAiCoreService.MODE, task.name());
        payload.putString(NabdhAiCoreService.LANGUAGE, outputLanguage().name());
        request(NabdhAiCoreService.PERSONAL_NOTE, payload, response -> {
            boolean current = false;
            for (NabdhWorkspace.Note row : notes()) {
                if (row.id.equals(note.id) && row.text.equals(note.text)) current = true;
            }
            if (!current) return;
            String generated = response.getString(NabdhAiCoreService.TEXT, "").trim();
            if (generated.isEmpty()) {
                state(R.string.NabdhPersonalUnavailable);
                return;
            }
            String provider = response.getString(NabdhAiCoreService.PROVIDER, "");
            if (task == NabdhAiNoteLogic.Task.SUMMARY || task == NabdhAiNoteLogic.Task.REWRITE) {
                showDialog(dialog().setTitle(text(R.string.NabdhPersonalReview) + " · " + provider)
                        .setMessage(generated)
                        .setPositiveButton(text(R.string.NabdhV1Close), null).create());
                return;
            }
            List<NabdhAiNoteLogic.Suggestion> matches = NabdhAiNoteLogic.grounded(note.text, generated);
            if (matches.isEmpty()) {
                state(R.string.NabdhPersonalUngrounded);
                return;
            }
            CharSequence[] rows = new CharSequence[matches.size()];
            for (int i = 0; i < rows.length; i++) {
                NabdhAiNoteLogic.Suggestion item = matches.get(i);
                rows[i] = item.text() + "\n«" + item.quote() + "»";
            }
            AlertDialog.Builder builder = dialog().setTitle(text(R.string.NabdhPersonalReview) + " · " + provider)
                    .setItems(rows, (d, which) -> {
                        if (task != NabdhAiNoteLogic.Task.TASKS) return;
                        AndroidUtilities.runOnUIThread(() -> {
                            if (getParentActivity() != null && isLastFragment()) {
                                editText(null, matches.get(which).text(), true);
                            }
                        });
                    }).setNegativeButton(text(R.string.NabdhV1Close), null);
            showDialog(builder.create());
        });
    }

    private void setupEncoder() {
        NabdhAiEmbeddingModel.Asset[] assets = NabdhAiEmbeddingModel.Asset.values();
        CharSequence[] rows = new CharSequence[assets.length + 1];
        for (int i = 0; i < assets.length; i++) rows[i] = assets[i].name;
        rows[assets.length] = text(R.string.NabdhPersonalModelSource);
        showDialog(dialog().setTitle(text(R.string.NabdhPersonalEncoder))
                .setMessage(text(R.string.NabdhPersonalEncoderInfo)).setItems(rows, (d, which) -> {
                    if (which == assets.length) {
                        try {
                            getParentActivity().startActivity(new Intent(Intent.ACTION_VIEW,
                                    Uri.parse(NabdhAiEmbeddingModel.REPOSITORY)));
                        } catch (RuntimeException unavailable) {
                            state(R.string.NabdhPersonalUnavailable);
                        }
                        return;
                    }
                    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    picker.addCategory(Intent.CATEGORY_OPENABLE);
                    picker.setType("*/*");
                    picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(picker, MODEL_PICKER + which);
                }).setNegativeButton(text(R.string.NabdhV1Close), null).create());
    }

    private void confirmRemoveEncoder() {
        Activity activity = getParentActivity();
        if (activity == null || importing || active != null) return;
        showDialog(dialog().setTitle(text(R.string.NabdhPersonalEncoderRemove))
                .setMessage(text(R.string.NabdhPersonalEncoderRemoveDetails))
                .setNegativeButton(text(R.string.NabdhV1Cancel), null)
                .setPositiveButton(text(R.string.NabdhPersonalEncoderRemove), (dialog, which) -> {
                    if (importing || active != null) return;
                    importing = true;
                    state(R.string.NabdhPersonalWorking);
                    DispatchQueuePoolBackground.execute(() -> {
                        int result;
                        try {
                            NabdhAiEmbeddingModel.remove(activity.getApplicationContext());
                            result = R.string.NabdhPersonalEncoderRemoved;
                        } catch (Exception failure) {
                            result = R.string.NabdhPersonalUnavailable;
                        }
                        int message = result;
                        AndroidUtilities.runOnUIThread(() -> {
                            importing = false;
                            if (getParentActivity() == activity) state(message);
                        });
                    });
                }).create());
    }

    @Override public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        int ordinal = requestCode - MODEL_PICKER;
        Activity activity = getParentActivity();
        if (activity == null || resultCode != Activity.RESULT_OK || data == null || data.getData() == null
                || Build.VERSION.SDK_INT < 26 || ordinal < 0 || ordinal >= NabdhAiEmbeddingModel.Asset.values().length
                || importing || active != null) return;
        importing = true;
        Uri uri = data.getData();
        state(R.string.NabdhPersonalWorking);
        DispatchQueuePoolBackground.execute(() -> {
            Context context = activity.getApplicationContext();
            int result;
            try {
                NabdhAiEmbeddingModel.install(context, uri, NabdhAiEmbeddingModel.Asset.values()[ordinal]);
                result = NabdhAiEmbeddingModel.installed(context)
                        ? R.string.NabdhPersonalEncoderReady : R.string.NabdhPersonalPartReady;
            } catch (Exception unavailable) {
                result = R.string.NabdhPersonalModelInvalid;
            }
            int message = result;
            AndroidUtilities.runOnUIThread(() -> {
                importing = false;
                if (getParentActivity() == activity) state(message);
            });
        });
    }

    private void buildIndex() {
        Activity activity = getParentActivity();
        if (activity == null || !NabdhAiEmbeddingModel.installed(activity)) {
            state(R.string.NabdhPersonalNeedModel);
            return;
        }
        List<NabdhWorkspace.Note> snapshot = notes();
        if (snapshot.isEmpty()) {
            state(R.string.NabdhPersonalNoResults);
            return;
        }
        request(NabdhAiCoreService.EMBED_NOTES, embedPayload(texts(snapshot)), response -> {
            try {
                if (!NabdhAiEmbeddingModel.installed(activity)) {
                    state(R.string.NabdhPersonalNeedModel);
                    return;
                }
                NabdhAiNoteIndex.save(activity, getCurrentAccount(), owner(), snapshot,
                        response.getFloatArray(NabdhAiCoreService.VECTOR));
                state(R.string.NabdhPersonalIndexed);
            } catch (Exception e) {
                state(R.string.NabdhPersonalUnavailable);
            }
        });
    }

    private static Bundle embedPayload(ArrayList<String> text) {
        Bundle payload = new Bundle();
        payload.putStringArrayList(NabdhAiCoreService.INPUTS, text);
        return payload;
    }

    private static ArrayList<String> texts(List<NabdhWorkspace.Note> notes) {
        ArrayList<String> values = new ArrayList<>();
        for (NabdhWorkspace.Note note : notes) values.add(note.text);
        return values;
    }

    private void searchPrompt(boolean semantic) {
        EditText query = field(240);
        showDialog(dialog().setTitle(text(semantic ? R.string.NabdhPersonalSemantic : R.string.NabdhPersonalSearch))
                .setView(query).setNegativeButton(text(R.string.NabdhV1Cancel), null)
                .setPositiveButton(text(R.string.NabdhPersonalSearch), (d, which) -> {
                    String value = query.getText().toString().trim();
                    if (!value.isEmpty()) AndroidUtilities.runOnUIThread(() -> search(value, semantic));
                }).create());
    }

    private void search(String query, boolean semantic) {
        Activity activity = getParentActivity();
        if (activity == null || !isLastFragment()) return;
        List<NabdhWorkspace.Note> snapshot = notes();
        if (semantic && NabdhAiEmbeddingModel.installed(activity)) {
            try {
                float[] indexed = NabdhAiNoteIndex.load(activity, getCurrentAccount(), owner(), snapshot);
                if (indexed != null) {
                    request(NabdhAiCoreService.EMBED_NOTES,
                            embedPayload(new ArrayList<>(Collections.singletonList(query))), response -> {
                                float[] vector = response.getFloatArray(NabdhAiCoreService.VECTOR);
                                try {
                                    if (NabdhAiNoteIndex.same(snapshot, notes())
                                            && NabdhAiNoteIndex.load(activity, getCurrentAccount(), owner(), snapshot) != null
                                            && NabdhAiNoteLogic.validVector(vector)) {
                                        showRanks(query, snapshot, indexed, vector);
                                    } else {
                                        showRanks(query, notes(), null, null);
                                        state(R.string.NabdhPersonalKeywordFallback);
                                    }
                                } catch (Exception unavailable) {
                                    state(R.string.NabdhPersonalUnavailable);
                                }
                            });
                    return;
                }
            } catch (Exception failure) {
                // Ordinary keyword search remains usable on every device.
            }
        }
        showRanks(query, snapshot, null, null);
        if (semantic) state(R.string.NabdhPersonalKeywordFallback);
    }

    private void showRanks(String query, List<NabdhWorkspace.Note> source, float[] vectors, float[] queryVector) {
        List<NabdhWorkspace.Note> ranked = new ArrayList<>();
        for (int index : NabdhAiNoteLogic.rank(query, texts(source), vectors, queryVector)) ranked.add(source.get(index));
        results(ranked, vectors == null ? R.string.NabdhPersonalSearch : R.string.NabdhPersonalSemantic);
    }

    private void request(int mode, Bundle payload, Result consume) {
        Activity activity = getParentActivity();
        if (activity == null || owner() == 0 || !isLastFragment()) return;
        if (active != null || importing) {
            state(R.string.NabdhPersonalWorking);
            return;
        }
        active = new Request(activity, getCurrentAccount(), owner(), mode, payload, consume);
        active.start();
    }

    private void cancelRequest() {
        if (active != null) active.stop(true);
        state(0);
    }

    @Override public void onPause() {
        cancelRequest();
        super.onPause();
    }

    @Override public void onFragmentDestroy() {
        cancelRequest();
        super.onFragmentDestroy();
    }

    private final class Request implements ServiceConnection {
        private final Activity activity;
        private final int account;
        private final long owner;
        private final int mode;
        private final Bundle payload;
        private final Result consume;
        private final Runnable timeout = this::fail;
        private final Messenger client;
        private Messenger service;
        private boolean bound;

        Request(Activity activity, int account, long owner, int mode, Bundle payload, Result consume) {
            this.activity = activity;
            this.account = account;
            this.owner = owner;
            this.mode = mode;
            this.payload = payload;
            this.consume = consume;
            client = new Messenger(new Handler(Looper.getMainLooper(), message -> {
                if (message.what != NabdhAiCoreService.RESPONSE || active != this) return true;
                stop(false);
                if (current()) {
                    state(0);
                    Bundle data = message.getData();
                    if (!data.getString(NabdhAiCoreService.ERROR, "").isEmpty()
                            && mode != NabdhAiCoreService.EMBED_NOTES) state(R.string.NabdhPersonalUnavailable);
                    else consume.accept(data);
                }
                return true;
            }));
        }

        private boolean current() {
            return getParentActivity() == activity && account == getCurrentAccount()
                    && owner == NabdhAiNotesActivity.this.owner() && isLastFragment();
        }

        void start() {
            try {
                bound = activity.bindService(new Intent(activity, NabdhAiCoreService.class), this, Context.BIND_AUTO_CREATE);
            } catch (RuntimeException unavailable) {
                bound = false;
            }
            if (!bound) {
                fail();
                return;
            }
            state(R.string.NabdhPersonalWorking);
            if (cancel != null) cancel.setVisibility(View.VISIBLE);
            AndroidUtilities.runOnUIThread(timeout, REQUEST_TIMEOUT);
        }

        @Override public void onServiceConnected(ComponentName name, IBinder endpoint) {
            if (active != this || !current()) {
                stop(false);
                return;
            }
            service = new Messenger(endpoint);
            Message message = Message.obtain(null, mode);
            message.replyTo = client;
            message.setData(payload);
            try { service.send(message); }
            catch (RemoteException e) { fail(); }
        }

        @Override public void onServiceDisconnected(ComponentName name) { fail(); }

        private void fail() {
            if (active != this) return;
            stop(true);
            state(R.string.NabdhPersonalUnavailable);
        }

        void stop(boolean sendCancel) {
            AndroidUtilities.cancelRunOnUIThread(timeout);
            if (sendCancel && service != null) {
                Message request = Message.obtain(null, NabdhAiCoreService.CANCEL);
                request.replyTo = client;
                try { service.send(request); } catch (RemoteException ignored) { }
            }
            if (bound) {
                bound = false;
                activity.unbindService(this);
            }
            service = null;
            if (active == this) {
                active = null;
                if (cancel != null) cancel.setVisibility(View.GONE);
            }
        }
    }
}
