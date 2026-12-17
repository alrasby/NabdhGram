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
        rows.clear();
        for (String language : NabdhOfflineTranslationActivity.languages()) {
            TextSettingsCell row = new TextSettingsCell(context);
            row.setOnClickListener(view -> select(language));
            rows.put(language, row);
            list.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        fragmentView = scroll;
        loadInstalled();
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

    private void loadInstalled() {
        int token = ++generation;
        busy = true;
        status.setText(label(R.string.NabdhOfflineDownloading));
        render(false);
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class)
                .addOnCompleteListener(task -> {
                    if (token != generation) return;
                    busy = false;
                    if (task.isSuccessful()) {
                        installed.clear();
                        for (TranslateRemoteModel model : task.getResult()) installed.add(model.getLanguage());
                    }
                    status.setText(label(task.isSuccessful()
                            ? R.string.NabdhPackInstructions : R.string.NabdhOfflineFailed));
                    render(task.isSuccessful());
                });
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
        if (busy) return;
        int token = ++generation;
        busy = true;
        status.setText(label(remove ? R.string.NabdhOfflineDelete : R.string.NabdhOfflineDownloading));
        render(true);
        TranslateRemoteModel model = new TranslateRemoteModel.Builder(language).build();
        RemoteModelManager manager = RemoteModelManager.getInstance();
        var pending = remove ? manager.deleteDownloadedModel(model)
                : manager.download(model, new DownloadConditions.Builder().requireWifi().build());
        pending.addOnCompleteListener(task -> {
            if (token != generation) return;
            busy = false;
            if (task.isSuccessful()) {
                if (remove) installed.remove(language);
                else installed.add(language);
            }
            status.setText(label(task.isSuccessful()
                    ? remove ? R.string.NabdhOfflineDeleted : R.string.NabdhPackInstalled
                    : remove ? R.string.NabdhOfflineFailed : R.string.NabdhOfflineDownloadFailed));
            render(true);
        });
    }

    @Override public void onFragmentDestroy() {
        generation++;
        rows.clear();
        super.onFragmentDestroy();
    }
}
