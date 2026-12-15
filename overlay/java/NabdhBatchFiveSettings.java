package org.telegram.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DispatchQueuePoolBackground;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

public final class NabdhBatchFiveSettings {
    public static final int SELECT_PHOTO = 6103;
    private static final float[] VOICE_SPEEDS = {0.8f, 1f, 1.2f, 1.5f, 2f};

    private NabdhBatchFiveSettings() {}

    public static void chooseVoiceSpeed(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        MediaController media = MediaController.getInstance();
        CharSequence[] labels = new CharSequence[VOICE_SPEEDS.length];
        float current = media.nabdhVoiceSpeed();
        for (int i = 0; i < labels.length; i++) {
            String label = String.format(Locale.getDefault(), "%.1f×", VOICE_SPEEDS[i]);
            labels[i] = Math.abs(current - VOICE_SPEEDS[i]) < .01f ? "✓ " + label : label;
        }
        fragment.showDialog(new AlertDialog.Builder(activity, fragment.getResourceProvider())
                .setTitle(NabdhStrings.get(activity, R.string.NabdhVoiceSpeed))
                .setItems(labels, (dialog, index) -> media.nabdhSetNextVoiceSpeed(VOICE_SPEEDS[index]))
                .setNegativeButton(NabdhStrings.get(activity, R.string.NabdhV1Close), null)
                .create());
    }

    public static void showMediaGuardian(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        fragment.showDialog(new AlertDialog.Builder(activity, fragment.getResourceProvider())
                .setTitle(NabdhStrings.get(activity, R.string.NabdhMediaGuardian))
                .setMessage(NabdhStrings.get(activity, R.string.NabdhMediaGuardianInfo))
                .setPositiveButton(NabdhStrings.get(activity, R.string.NabdhMediaPickPhoto), (dialog, which) -> {
                    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    picker.setType("image/jpeg");
                    picker.addCategory(Intent.CATEGORY_OPENABLE);
                    picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    fragment.startActivityForResult(picker, SELECT_PHOTO);
                })
                .setNegativeButton(NabdhStrings.get(activity, R.string.NabdhV1Close), null)
                .create());
    }

    public static void shareSelectedPhoto(BaseFragment fragment, Uri selected, Runnable finished) {
        Activity activity = fragment.getParentActivity();
        if (activity == null || !"content".equals(selected.getScheme())) {
            finished.run();
            return;
        }
        int account = fragment.getCurrentAccount();
        long owner = fragment.getUserConfig().getClientUserId();
        DispatchQueuePoolBackground.execute(() -> {
            File copy = null;
            try {
                copy = NabdhCameraFiles.cleanSelectedPhoto(activity.getApplicationContext(), selected);
            } catch (IOException | RuntimeException ignored) {
                // A failed conversion never hands the selected URI to another app.
            }
            File cleaned = copy;
            AndroidUtilities.runOnUIThread(() -> {
                finished.run();
                if (fragment.getParentActivity() != activity || !fragment.isLastFragment()
                        || fragment.getCurrentAccount() != account
                        || fragment.getUserConfig().getClientUserId() != owner) {
                    if (cleaned != null) cleaned.delete();
                    return;
                }
                if (cleaned != null) {
                    try {
                        Uri safe = NabdhCameraFiles.uri(activity, cleaned);
                        Intent share = new Intent(Intent.ACTION_SEND).setType("image/jpeg");
                        share.putExtra(Intent.EXTRA_STREAM, safe);
                        share.setClipData(ClipData.newUri(activity.getContentResolver(), "JPEG", safe));
                        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        activity.startActivity(Intent.createChooser(share,
                                NabdhStrings.get(activity, R.string.NabdhMediaCleanShare)));
                        return;
                    } catch (RuntimeException unavailable) {
                        cleaned.delete();
                    }
                }
                Toast.makeText(activity, NabdhStrings.get(activity, R.string.NabdhMediaCleanFailure),
                        Toast.LENGTH_LONG).show();
            });
        });
    }
}
