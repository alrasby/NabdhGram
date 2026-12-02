package org.telegram.ui.Components;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Build;
import android.provider.MediaStore;
import android.widget.Toast;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

/** Select one image through Android without requesting shared-library access. */
public final class NabdhImagePicker {
    private NabdhImagePicker() {
    }

    public static void open(Activity activity, int requestCode) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                activity.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES)
                        .setType("image/*"), requestCode);
                return;
            } catch (ActivityNotFoundException ignored) {
                // Some devices do not ship a Photo Picker activity.
            }
        }
        Intent documents = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            activity.startActivityForResult(documents, requestCode);
        } catch (ActivityNotFoundException error) {
            FileLog.e(error);
            Toast.makeText(activity, LocaleController.getString(R.string.ErrorOccurred),
                    Toast.LENGTH_SHORT).show();
        }
    }
}
