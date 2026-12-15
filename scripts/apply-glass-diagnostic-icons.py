#!/usr/bin/env python3
"""Give Telegram's Experimental/Debug settings rows native icon-backed alignment.

UI only. Preserve all UItem IDs, handlers, visibility conditions and localization.
"""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-glass-diagnostic-icons.py TELEGRAM_SOURCE")

root = Path(sys.argv[1]) / "TMessagesProj/src/main"
java = root / "java/org/telegram/ui/SettingsActivity.java"

# Distinct white vector pictograms for each native gradient icon background.
icons = {
    "video": '<path android:fillColor="#FFFFFFFF" android:pathData="M4,5h11c1.1,0 2,0.9 2,2v3l3,-2v8l-3,-2v3c0,1.1 -0.9,2 -2,2H4c-1.1,0 -2,-0.9 -2,-2V7c0,-1.1 0.9,-2 2,-2z"/>',
    "mic": '<path android:fillColor="#FFFFFFFF" android:pathData="M12,14a3,3 0,0 0,3 -3V5a3,3 0,0 0,-6 0v6a3,3 0,0 0,3 3zM17,11a5,5 0,0 1,-10 0H5a7,7 0,0 0,6 6.93V21h2v-3.07A7,7 0,0 0,19 11z"/>',
    # A top-header/window pictogram: a bright horizontal title bar above
    # two subtle content rows, within the existing Telegram blue icon tile.
    "header": ('<path android:fillColor="#00000000" android:strokeColor="#FFFFFFFF" '
               'android:strokeWidth="1.7" android:strokeLineJoin="round" '
               'android:pathData="M3,4h18v16H3z"/>'
               '<path android:fillColor="#FFFFFFFF" android:pathData="M4,5h16v5H4z"/>'
               '<path android:fillColor="#FFFFFFFF" android:pathData="M6,13h8v1.6H6zM6,16h12v1.6H6z"/>'),
    "logs": '<path android:fillColor="#FFFFFFFF" android:pathData="M6,3h9l4,4v13a1,1 0,0 1,-1 1H6a1,1 0,0 1,-1 -1V4a1,1 0,0 1,1 -1zM14,4v4h4M8,11h8v1.6H8zM8,15h8v1.6H8z"/>',
    "history": '<path android:fillColor="#FFFFFFFF" android:pathData="M12,3a9,9 0,1 1,-8.7 11.3h2.2A7,7 0,1 0,5 12H8l-4,4 -4,-4h3a9,9 0,0 1,9 -9zM11,7h2v5l3,2 -1,1.7 -4,-2.7z"/>',
    "trash": '<path android:fillColor="#FFFFFFFF" android:pathData="M8,4h8l1,2h4v2H3V6h4zM5,9h14l-1,12H6zM9,11v7h2v-7zM13,11v7h2v-7z"/>',
}
for name, path_data in icons.items():
    target = root / "res/drawable" / ("nabdh_settings_" + name + ".xml")
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text('''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    ''' + path_data + '''
</vector>
''', encoding="utf-8")

debug_rows = {
    "DebugSendLogs": "logs",
    "DebugSendLastLogs": "history",
    "DebugClearLogs": "trash",
}
source = java.read_text(encoding="utf-8")
for label, icon in debug_rows.items():
    original = f"0, getString(R.string.{label})))"
    if source.count(original) != 1:
        raise SystemExit(f"Diagnostic setting row anchor changed: {label}")
    source = source.replace(original, f"R.drawable.nabdh_settings_{icon}, getString(R.string.{label})))", 1)

experimental = java.with_name("DebugSettingsActivity.java")
debug_source = experimental.read_text(encoding="utf-8")
experimental_rows = (
    ("ID_ROUND_VIDEO_SETTINGS", "RoundVideoSettings", "video", "0xFFF45255", "0xFFDF3955"),
    ("ID_AUDIO_RECORDER_SETTINGS", "AudioRecorderSettings", "mic", "0xFF55CA47", "0xFF27B434"),
    ("ID_HEADER_SETTINGS", "HeaderSettings", "header", "0xFF3D8BEB", "0xFF2A6FD9"),
)
for row_id, label, icon, top, bottom in experimental_rows:
    title = f"getString(R.string.{label})"
    original = f"UItem.asButton({row_id}, {title})"
    if debug_source.count(original) != 1:
        raise SystemExit(f"Experimental setting row anchor changed: {label}")
    replacement = (
        f"SettingsActivity.SettingCell.Factory.of({row_id}, {top}, {bottom}, "
        f"R.drawable.nabdh_settings_{icon}, {title})"
    )
    debug_source = debug_source.replace(original, replacement, 1)

java.write_text(source, encoding="utf-8")
experimental.write_text(debug_source, encoding="utf-8")
print("Installed six native gradient-backed Experimental/Debug icons.")
