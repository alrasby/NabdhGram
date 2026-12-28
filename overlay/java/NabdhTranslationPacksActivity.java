package org.telegram.ui.Components;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.NabdhStrings;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class NabdhTranslationPacksActivity extends BaseFragment {
    private final Map<String, TextSettingsCell> rows = new LinkedHashMap<>();
    private final Set<String> installed = new LinkedHashSet<>();
    private TextView status;
    private TextSettingsCell retry;
    private boolean busy;
    private int generation;

    @Override
    public View createView(Context context) {
        actionBar.setTitle(NabdhStrings.get(context, R.string.NabdhTranslatorLanguagePacks));
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite, getResourceProvider()));
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        status = new TextView(context);
        status.setTextSize(14);
        status.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, getResourceProvider()));
        int padding = AndroidUtilities.dp(16);
        status.setPadding(padding, padding, padding, padding);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        list.addView(status);
        retry = new TextSettingsCell(context);
        retry.setText(NabdhStrings.get(context, R.string.NabdhPackRetry), false);
        retry.setOnClickListener(view -> loadInstalled());
        retry.setVisibility(View.GONE);
        list.addView(retry, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        rows.clear();
        for (String language : NabdhOfflineTranslationActivity.languages()) {
            TextSettingsCell row = new TextSettingsCell(context);
            row.setOnClickListener(view -> select(language));
            rows.put(language, row);
            list.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        fragmentView = scroll;
        status.setText(label(R.string.NabdhPackChecking));
        render(false);
        return scroll;
    }

    private String label(int id) {
        return NabdhStrings.get(status.getContext(), id);
    }

    private void render(boolean available) {
        for (var entry : rows.entrySet()) {
            String language = entry.getKey();
            TextSettingsCell row = entry.getValue();
            boolean builtIn = TranslateLanguage.ENGLISH.equals(language);
            int state = builtIn ? R.string.NabdhPackBuiltIn : !available ? R.string.NabdhPackUnavailable
                    : installed.contains(language) ? R.string.NabdhPackInstalled : R.string.NabdhPackDownload;
            row.setTextAndValue(NabdhOfflineTranslationActivity.languageName(language), label(state), true);
            row.setEnabled(!busy && !builtIn && available);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (status != null && !busy) loadInstalled();
    }

    private void loadInstalled() {
        if (status == null || busy) return;
        readInstalled(null, false, true);
    }

    private void readInstalled(String changed, boolean remove, boolean operationSucceeded) {
        int token = ++generation;
        busy = true;
        retry.setVisibility(View.GONE);
        status.setText(label(R.string.NabdhPackChecking));
        render(false);
        try {
            RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class)
                    .addOnCompleteListener(task -> {
                        if (token != generation || status == null) return;
                        if (!task.isSuccessful() || task.getResult() == null) {
                            showReadFailure();
                            return;
                        }
                        installed.clear();
                        for (TranslateRemoteModel model : task.getResult()) installed.add(model.getLanguage());
                        busy = false;
                        int result = R.string.NabdhPackInstructions;
                        if (changed != null) {
                            boolean verified = operationSucceeded && installed.contains(changed) != remove;
                            result = verified ? (remove ? R.string.NabdhOfflineDeleted : R.string.NabdhPackInstalled)
                                    : (remove ? R.string.NabdhOfflineFailed : R.string.NabdhOfflineDownloadFailed);
                        }
                        status.setText(label(result));
                        render(true);
                    });
        } catch (RuntimeException unavailable) {
            showReadFailure();
        }
    }

    private void showReadFailure() {
        busy = false;
        status.setText(label(R.string.NabdhOfflineFailed));
        retry.setVisibility(View.VISIBLE);
        render(false);
    }

    public static boolean hasInstalledModel(Set<TranslateRemoteModel> models, String language) {
        return TranslateLanguage.ENGLISH.equals(language) || language != null && models != null
                && models.stream().anyMatch(model -> language.equals(model.getLanguage()));
    }

    private void select(String language) {
        Context context = getParentActivity();
        if (context == null || busy) return;
        boolean remove = installed.contains(language);
        int action = remove ? R.string.NabdhOfflineDelete : R.string.NabdhPackDownload;
        showDialog(new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(NabdhOfflineTranslationActivity.languageName(language))
                .setMessage(label(remove ? R.string.NabdhOfflineDelete : R.string.NabdhOfflineDownloadConsent))
                .setNegativeButton(label(R.string.NabdhV1Close), null)
                .setPositiveButton(label(action), (dialog, which) -> change(language, remove))
                .create());
    }

    private void change(String language, boolean remove) {
        if (status == null || busy || !rows.containsKey(language)
                || TranslateLanguage.ENGLISH.equals(language)) return;
        int token = ++generation;
        busy = true;
        status.setText(label(remove ? R.string.NabdhOfflineDelete : R.string.NabdhOfflineDownloading));
        render(true);
        try {
            TranslateRemoteModel model = new TranslateRemoteModel.Builder(language).build();
            RemoteModelManager manager = RemoteModelManager.getInstance();
            var pending = remove ? manager.deleteDownloadedModel(model)
                    : manager.download(model, new DownloadConditions.Builder().requireWifi().build());
            pending.addOnCompleteListener(task -> {
                if (token == generation && status != null) {
                    readInstalled(language, remove, task.isSuccessful());
                }
            });
        } catch (RuntimeException unavailable) {
            readInstalled(language, remove, false);
        }
    }

    @Override
    public void clearViews() {
        generation++;
        busy = false;
        rows.clear();
        status = null;
        retry = null;
        super.clearViews();
    }

    @Override
    public void onFragmentDestroy() {
        generation++;
        rows.clear();
        super.onFragmentDestroy();
    }
}
