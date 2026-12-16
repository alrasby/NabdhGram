package org.telegram.ui.Components;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.FragmentActivity;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/** Select one image through Android without requesting shared-library access. */
public final class NabdhImagePicker {
    private NabdhImagePicker() {
    }

    /** Returns false only when neither system picker is available. */
    public static boolean open(Activity activity, int requestCode) {
        return open(activity, intent -> activity.startActivityForResult(intent, requestCode));
    }

    public static boolean open(BaseFragment fragment, int requestCode) {
        return open(fragment.getParentActivity(), intent -> fragment.startActivityForResult(intent, requestCode));
    }

    /** Returns a single granted URI, scoped to the activity that launched the picker. */
    public static boolean openForResult(Activity activity, Utilities.Callback<Uri> callback) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return true;
        }
        if (!(activity instanceof FragmentActivity)) {
            return false;
        }
        FragmentActivity pickerActivity = (FragmentActivity) activity;
        AtomicReference<ActivityResultLauncher<Intent>> selection = new AtomicReference<>();
        selection.set(pickerActivity.getActivityResultRegistry().register(
                "nabdh-image-picker:" + UUID.randomUUID(),
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    selection.getAndSet(null).unregister();
                    Uri uri = result.getResultCode() == Activity.RESULT_OK && result.getData() != null
                            ? result.getData().getData() : null;
                    callback.run(uri);
                }));
        boolean launched = false;
        try {
            launched = open(activity, intent -> selection.get().launch(intent));
            return launched;
        } finally {
            if (!launched) {
                selection.getAndSet(null).unregister();
            }
        }
    }

    private static boolean open(Activity activity, Utilities.Callback<Intent> launch) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                launch.run(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"));
                return true;
            } catch (ActivityNotFoundException ignored) {
                // Some devices do not ship a Photo Picker activity.
            }
        }
        Intent documents = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            launch.run(documents);
            return true;
        } catch (ActivityNotFoundException error) {
            FileLog.e(error);
            return false;
        }
    }
}
