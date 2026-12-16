#!/usr/bin/env python3
"""Route supported single-image flows through Android's pickers."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-system-image-picker.py TELEGRAM_SOURCE")

repo = Path(__file__).resolve().parents[1]
ui = Path(sys.argv[1]) / "TMessagesProj/src/main/java/org/telegram/ui"
target = ui / "Components/NabdhImagePicker.java"
if target.exists():
    raise SystemExit("Unexpected existing NabdhImagePicker")
target.write_bytes((repo / "overlay/java/NabdhImagePicker.java").read_bytes())


def insert_after(source, anchor, extra):
    if source.count(anchor) != 1:
        raise SystemExit("Pinned image picker anchor changed: " + anchor.strip())
    return source.replace(anchor, anchor + extra, 1)


def replace_once(source, old, new):
    if source.count(old) != 1:
        raise SystemExit("Pinned image picker anchor changed: " + old.strip())
    return source.replace(old, new, 1)


wallpaper = ui / "Components/WallpaperUpdater.java"
source = wallpaper.read_text(encoding="utf-8")
source = insert_after(source, "    public void openGallery() {\n", """        Activity pickerActivity = parentFragment == null ? parentActivity : parentFragment.getParentActivity();
        if (NabdhImagePicker.open(pickerActivity, 11)) {
            return;
        }
""")
old = """                    Bitmap bitmap = ImageLoader.loadBitmap(null, data.getData(), screenSize.x, screenSize.y, true);
                    FileOutputStream stream = new FileOutputStream(currentWallpaperPath);
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 87, stream);
                    delegate.didSelectWallpaper(currentWallpaperPath, bitmap, false);"""
new = """                    Bitmap bitmap = ImageLoader.loadBitmap(null, data.getData(), screenSize.x, screenSize.y, true);
                    if (bitmap == null) {
                        return;
                    }
                    try (FileOutputStream stream = new FileOutputStream(currentWallpaperPath)) {
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 87, stream)) {
                            return;
                        }
                    }
                    delegate.didSelectWallpaper(currentWallpaperPath, bitmap, false);"""
if source.count(old) != 1:
    raise SystemExit("Pinned wallpaper URI callback changed")
wallpaper.write_text(source.replace(old, new, 1), encoding="utf-8")

camera = ui / "CameraScanActivity.java"
source = camera.read_text(encoding="utf-8")
source = insert_after(source, "                    final Activity activity = getParentActivity();\n",
                      """                    if (org.telegram.ui.Components.NabdhImagePicker.open(activity, 11)) {
                        return;
                    }
""")
if "requestCode == 11 && data != null && data.getData() != null" not in source:
    raise SystemExit("Pinned camera QR URI callback changed")
camera.write_text(source, encoding="utf-8")

inline_qr = ui / "QrShare/QrScanOverlay.java"
source = inline_qr.read_text(encoding="utf-8")
source = replace_once(source, """            if (!checkGalleryPermission(fragment.getParentActivity())) {
                return;
            }
            // the scanner shrinks back and the picker opens; a picked code goes the same way as a scanned one
            overlay.close();
            pickFromGallery(fragment, accept, onScanned);""",
"""            pickFromGallery(fragment, accept, onScanned, overlay::close);""")
source = insert_after(source,
    "    public static void pickFromGallery(BaseFragment fragment, Utilities.CallbackReturn<String, Boolean> accept, Utilities.Callback<String> onScanned) {\n",
"""        pickFromGallery(fragment, accept, onScanned, () -> {});
    }

    public static void pickFromGallery(BaseFragment fragment, Utilities.CallbackReturn<String, Boolean> accept,
                                       Utilities.Callback<String> onScanned, Runnable onPickerOpened) {
        if (org.telegram.ui.Components.NabdhImagePicker.openForResult(fragment.getParentActivity(), uri -> {
            if (uri != null && !fragment.isFinished) {
                readGalleryQr(fragment, null, uri, accept, onScanned);
            }
        })) {
            onPickerOpened.run();
            return;
        }
        if (!checkGalleryPermission(fragment.getParentActivity())) {
            return;
        }
        onPickerOpened.run();
""")
old_start = "                Utilities.globalQueue.postRunnable(() -> {\n"
old_end = "                });\n            }\n"
start = source.index(old_start, source.index("public static void pickFromGallery"))
end = source.index(old_end, start) + len("                });")
decoder = source[start:end]
decoder = replace_once(decoder, "ImageLoader.loadBitmap(path, null,", "ImageLoader.loadBitmap(path, uri,")
decoder = replace_once(decoder, """                            text = readQr(bitmap, accept);
                            bitmap.recycle();""",
"""                            try {
                                text = readQr(bitmap, accept);
                            } finally {
                                bitmap.recycle();
                            }""")
source = source[:start] + "                readGalleryQr(fragment, path, null, accept, onScanned);" + source[end:]
source = insert_after(source, "        fragment.presentFragment(picker);\n    }\n", """
    private static void readGalleryQr(BaseFragment fragment, String path, android.net.Uri uri,
                                      Utilities.CallbackReturn<String, Boolean> accept,
                                      Utilities.Callback<String> onScanned) {
""" + "\n".join(line[8:] for line in decoder.splitlines()) + "\n    }\n")
inline_qr.write_text(source, encoding="utf-8")

qr_share = ui / "QrShare/QrShareActivity.java"
source = replace_once(qr_share.read_text(encoding="utf-8"), """            if (!QrScanOverlay.checkGalleryPermission(getParentActivity())) {
                return;
            }
            overlay.close();
            QrScanOverlay.pickFromGallery(this, QrScanOverlay::isTelegramLink, link -> {
                if (getParentActivity() != null) {
                    Browser.openUrl(getParentActivity(), link);
                }
            });""", """            QrScanOverlay.pickFromGallery(this, QrScanOverlay::isTelegramLink, link -> {
                if (getParentActivity() != null) {
                    Browser.openUrl(getParentActivity(), link);
                }
            }, overlay::close);""")
qr_share.write_text(source, encoding="utf-8")

dialogs = ui / "DialogsActivity.java"
source = replace_once(dialogs.read_text(encoding="utf-8"), """        if (Build.VERSION.SDK_INT >= 33) {
            if (activity.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                permissons.add(Manifest.permission.READ_MEDIA_IMAGES);
            }
            if (activity.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
                permissons.add(Manifest.permission.READ_MEDIA_VIDEO);
            }
            if (activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permissons.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            }
        } else if ((Build.VERSION.SDK_INT <= 28 || BuildVars.NO_SCOPED_STORAGE) && activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {""",
"""        // On Android 13+ native gallery features request access when the user opens them.
        if (Build.VERSION.SDK_INT < 33 && (Build.VERSION.SDK_INT <= 28 || BuildVars.NO_SCOPED_STORAGE)
                && activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {""")
dialogs.write_text(source, encoding="utf-8")
# Photo-only avatar selection can reuse ImageUpdater's existing URI crop route.
# Keep the combined attachment/video chooser and its native editor.
avatar = ui / "Components/ImageUpdater.java"
source = avatar.read_text(encoding="utf-8")
anchor = "    public void openGallery() {\n        if (parentFragment == null) {\n            return;\n        }\n        final Activity activity = parentFragment.getParentActivity();\n"
source = insert_after(source, anchor, """        if (!canSelectVideo && NabdhImagePicker.open(activity, 14)) {
            return;
        }
""")
if "startCrop(null, data.getData());" not in source:
    raise SystemExit("Pinned avatar URI crop callback changed")
avatar.write_text(source, encoding="utf-8")

attachment = ui / "Components/ChatAttachAlertPhotoLayout.java"
source = replace_once(attachment.read_text(encoding="utf-8"), """                } else {
                    Intent photoPickerIntent = new Intent(Intent.ACTION_PICK);
                    photoPickerIntent.setType("image/*");
                    if (parentAlert.avatarPicker != 0) {
                        parentAlert.baseFragment.startActivityForResult(photoPickerIntent, 14);
                    } else {
                        parentAlert.baseFragment.startActivityForResult(photoPickerIntent, 1);
                    }
                }
                parentAlert.dismiss(true);""",
"""                } else {
                    int requestCode = parentAlert.avatarPicker != 0 ? 14 : 1;
                    if (!NabdhImagePicker.open(parentAlert.baseFragment, requestCode)) {
                        Intent photoPickerIntent = new Intent(Intent.ACTION_PICK);
                        photoPickerIntent.setType("image/*");
                        parentAlert.baseFragment.startActivityForResult(photoPickerIntent, requestCode);
                    }
                }
                parentAlert.dismiss(true);""")
attachment.write_text(source, encoding="utf-8")

chat = ui / "ChatActivity.java"
source = replace_once(chat.read_text(encoding="utf-8"), """                Uri uri = data.getData();
                if (uri.toString().contains("video")) {""",
"""                Uri uri = data.getData();
                String mimeType = null;
                try {
                    mimeType = ApplicationLoader.applicationContext.getContentResolver().getType(uri);
                } catch (RuntimeException error) {
                    FileLog.e(error);
                }
                boolean isVideo = mimeType == null || mimeType.equals("application/octet-stream")
                        ? uri.toString().contains("video") : mimeType.startsWith("video/");
                if (isVideo) {""")
chat.write_text(source, encoding="utf-8")

print("PASS: scoped wallpaper, QR, avatar and photo-only attachment pickers; no eager Android 13+ media permission")
