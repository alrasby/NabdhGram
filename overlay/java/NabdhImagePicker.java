package org.telegram.ui.Components;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Build;
import android.provider.MediaStore;

import org.telegram.messenger.FileLog;

/** Select one image through Android without requesting shared-library access. */
public final class NabdhImagePicker {
    private NabdhImagePicker() {
    }

    /** Returns false only when neither system picker is available. */
    public static boolean open(Activity activity, int requestCode) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                activity.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES)
                        .setType("image/*"), requestCode);
                return true;
            } catch (ActivityNotFoundException ignored) {
                // Some devices do not ship a Photo Picker activity.
            }
        }
        Intent documents = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            activity.startActivityForResult(documents, requestCode);
            return true;
        } catch (ActivityNotFoundException error) {
            FileLog.e(error);
            return false;
        }
    }
}
