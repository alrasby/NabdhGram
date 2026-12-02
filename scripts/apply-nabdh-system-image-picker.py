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


def insert_after(source, anchor, extra):
    if source.count(anchor) != 1:
        raise SystemExit("Pinned image picker anchor changed: " + anchor.strip())
    return source.replace(anchor, anchor + extra, 1)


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
print("PASS: wallpaper and camera QR use the system image picker with native URI callbacks")
