package org.telegram.ui.Components;

import android.app.Activity;
import android.content.ClipData;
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
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.concurrent.atomic.AtomicReference;

/** Select one image through Android without requesting shared-library access. */
public final class NabdhImagePicker {
    public static final int CHAT_MEDIA_REQUEST = 19845;
    public static final int AVATAR_MEDIA_REQUEST = 19846;
    public static final int CHAT_MEDIA_DOCUMENT_REQUEST = 19847;

    private NabdhImagePicker() {
    }

    /** Returns false only when neither system picker is available. */
    public static boolean open(Activity activity, int requestCode) {
        return open(activity, intent -> activity.startActivityForResult(intent, requestCode));
    }

    public static boolean open(BaseFragment fragment, int requestCode) {
        return open(fragment.getParentActivity(), intent -> fragment.startActivityForResult(intent, requestCode));
    }

    public static boolean openChatMedia(BaseFragment fragment, boolean photos, boolean videos, int maxItems) {
        return openFragmentMedia(fragment, CHAT_MEDIA_REQUEST, photos, videos, maxItems);
    }

    public static boolean openFragmentMedia(BaseFragment fragment, int requestCode,
                                            boolean photos, boolean videos, int maxItems) {
        String type = photos && videos ? null : photos ? "image/*" : "video/*";
        return open(fragment.getParentActivity(),
                intent -> fragment.startActivityForResult(intent, requestCode), type, maxItems);
    }

    public static boolean openDocuments(BaseFragment fragment, int requestCode, boolean multiple) {
        if (fragment.getParentActivity() == null) return false;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple);
        try {
            fragment.startActivityForResult(intent, requestCode);
            return true;
        } catch (ActivityNotFoundException missingProvider) {
            return false;
        }
    }

    /** Standardize providers that return a primary URI together with the rest of the selection. */
    public static Intent normalizeDocuments(Intent result, int limit) {
        ArrayList<Uri> uris = selectedUris(result, limit);
        if (uris == null || uris.isEmpty()) return null;
        Intent normalized = new Intent(result);
        if (uris.size() == 1) {
            normalized.setClipData(null);
            normalized.setData(uris.get(0));
        } else {
            ClipData selection = ClipData.newRawUri(null, uris.get(0));
            for (int i = 1; i < uris.size(); i++) selection.addItem(new ClipData.Item(uris.get(i)));
            normalized.setData(null);
            normalized.setClipData(selection);
        }
        return normalized;
    }

    /** Returns a single granted URI, scoped to the activity that launched the picker. */
    public static boolean openForResult(Activity activity, Utilities.Callback<Uri> callback) {
        return openMediaForResult(activity, true, false, callback);
    }

    public static boolean openMediaForResult(Activity activity, boolean photos, boolean videos,
                                             Utilities.Callback<Uri> callback) {
        return openSelectionForResult(activity, photos, videos, 1,
                selected -> callback.run(selected == null || selected.isEmpty() ? null : selected.get(0)));
    }

    public static boolean openSelectionForResult(Activity activity, boolean photos, boolean videos, int maxItems,
                                                  Utilities.Callback<ArrayList<Uri>> callback) {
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
                    callback.run(result.getResultCode() == Activity.RESULT_OK
                            ? selectedUris(result.getData(), maxItems) : new ArrayList<>());
                }));
        boolean launched = false;
        try {
            String type = photos && videos ? null : photos ? "image/*" : "video/*";
            launched = open(activity, intent -> selection.get().launch(intent), type, maxItems);
            return launched;
        } finally {
            if (!launched) {
                selection.getAndSet(null).unregister();
            }
        }
    }

    private static boolean open(Activity activity, Utilities.Callback<Intent> launch) {
        return open(activity, launch, "image/*", 1);
    }

    public static ArrayList<Uri> selectedUris(Intent result, int limit) {
        LinkedHashSet<Uri> unique = new LinkedHashSet<>();
        if (result != null) {
            if (result.getData() != null) {
                unique.add(result.getData());
            }
            ClipData clip = result.getClipData();
            if (clip != null) {
                for (int index = 0; index < clip.getItemCount(); index++) {
                    Uri uri = clip.getItemAt(index).getUri();
                    if (uri != null) {
                        unique.add(uri);
                    }
                    if (unique.size() > limit) {
                        return null;
                    }
                }
            }
        }
        return new ArrayList<>(unique);
    }

    private static boolean open(Activity activity, Utilities.Callback<Intent> launch, String type, int maxItems) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                Intent picker = new Intent(MediaStore.ACTION_PICK_IMAGES);
                if (type != null) {
                    picker.setType(type);
                }
                if (maxItems > 1) {
                    picker.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX,
                            Math.min(maxItems, MediaStore.getPickImagesMaxLimit()));
                }
                launch.run(picker);
                return true;
            } catch (ActivityNotFoundException ignored) {
                // Some devices do not ship a Photo Picker activity.
            }
        }
        Intent documents = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(type == null ? "*/*" : type);
        if (type == null) {
            documents.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        }
        if (maxItems > 1) {
            documents.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        try {
            launch.run(documents);
            return true;
        } catch (ActivityNotFoundException ignored) {
            documents.setAction(Intent.ACTION_GET_CONTENT);
        }
        try {
            launch.run(documents);
            return true;
        } catch (ActivityNotFoundException error) {
            FileLog.e(error);
            return false;
        }
    }
}
