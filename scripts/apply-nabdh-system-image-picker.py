#!/usr/bin/env python3
"""Route wallpaper and camera QR image selection through Android's pickers."""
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


def replace_region(source, start, end, replacement):
    if source.count(start) != 1 or source.count(end) != 1:
        raise SystemExit("Pinned image picker anchors changed: " + start)
    first = source.index(start)
    last = source.index(end, first)
    return source[:first] + replacement + source[last:]


wallpaper = ui / "Components/WallpaperUpdater.java"
source = wallpaper.read_text(encoding="utf-8")
source = replace_region(source, "    public void openGallery() {", "    public void cleanup() {", """    public void openGallery() {
        Activity activity = parentFragment == null ? parentActivity : parentFragment.getParentActivity();
        NabdhImagePicker.open(activity, 11);
    }

""")
for import_line in ("android.Manifest", "android.content.pm.PackageManager",
                    "org.telegram.messenger.SendMessagesHelper", "org.telegram.ui.BasePermissionsActivity",
                    "org.telegram.ui.PhotoAlbumPickerActivity", "java.util.ArrayList"):
    source = source.replace(f"import {import_line};\n", "", 1)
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
source = replace_region(source, "                galleryButton.setOnClickListener(currentImage -> {",
                        "            flashButton = new ImageView(context);", """                galleryButton.setOnClickListener(view ->
                        org.telegram.ui.Components.NabdhImagePicker.open(getParentActivity(), 11));
            }

""")
for import_line in ("android.Manifest", "android.content.pm.PackageManager",
                    "org.telegram.messenger.SendMessagesHelper"):
    source = source.replace(f"import {import_line};\n", "", 1)
if "requestCode == 11 && data != null && data.getData() != null" not in source:
    raise SystemExit("Pinned camera QR URI callback changed")
camera.write_text(source, encoding="utf-8")
print("PASS: wallpaper and camera QR use the system image picker with native URI callbacks")
